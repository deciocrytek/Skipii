package com.decio.skipii

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import okio.ByteString.Companion.encodeUtf8
import java.io.IOException
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

/** One upload in a channel's feed. */
internal data class FeedEntry(val id: String, val title: String, val publishedMs: Long, val short: Boolean)

/**
 * New videos from the channels whose bell is on (Bells): a notification for each, tap = play it.
 * YouTube's own pushes only reach the YouTube app, so Skipii looks for itself: every 15 minutes
 * (WorkManager; Android stretches that when the phone sleeps) it reads each belled channel's
 * public RSS feed, no cookies, only as far as the first video it has already seen. A channel's
 * first check only notes what's there; videos from before the bell went on are never announced.
 * The worker also runs the daily bell sync (Bells.syncIfDue). Logs "new videos: …".
 */
object NewVideos {
    private const val TAG = "Skipii"
    private const val WORK = "new-videos"
    private const val CHANNEL = "new_videos"
    private const val KEEP_SEEN = 30
    /** How far into a feed to read when nothing in it has been seen (its newest few entries). */
    private const val MAX_FEED_BYTES = 96 * 1024L
    /** Older than this = a feed hiccup or a late find, not news. */
    private const val FRESH_MS = 3 * 24 * 60 * 60 * 1000L
    private const val MAX_PER_CHANNEL = 4

    internal const val EXTRA_ID = "com.skipii.video.id"
    internal const val EXTRA_TITLE = "com.skipii.video.title"
    internal const val EXTRA_CHANNEL = "com.skipii.video.channel"
    private const val EXTRA_CHANNEL_ID = "com.skipii.video.channel_id"
    private const val EXTRA_AVATAR = "com.skipii.video.avatar"
    private const val EXTRA_PERSON = "com.skipii.video.person"
    internal const val EXTRA_PERSON_ID = EXTRA_PERSON

    /** A video a notification asked to play; the shell opens it and clears this. */
    var opening by mutableStateOf<VideoItem?>(null)
    /** Whose bell [opening] came from (People.kt): the shell switches to them first. Null: whoever is using Skipii. */
    var openingFor by mutableStateOf<String?>(null)

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<NewVideoWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Notifications allowed for the app and not blocked for "New videos". */
    fun canNotify(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (android.os.Build.VERSION.SDK_INT < 26) return true // no channels on Android 7
        val channel = ensureChannel(context) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Android's page for what [canNotify] found off: the app's notifications, or just "New videos". */
    fun openSettings(context: Context) {
        val appOff = !NotificationManagerCompat.from(context).areNotificationsEnabled()
        val intent = notificationSettingsIntent(context, if (appOff) null else CHANNEL)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure { AppLog.w(TAG, "new videos: no notification settings page (${it.message})") }
    }

    private fun ensureChannel(context: Context): NotificationChannel? {
        if (android.os.Build.VERSION.SDK_INT < 26) return null // no channels on Android 7
        val manager = context.getSystemService(NotificationManager::class.java) ?: return null
        // Created again every time: that only renames an existing channel (to the app's current language),
        // the importance the person chose stays.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, str(R.string.app_new_videos_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = str(R.string.app_new_videos_channel_description)
            },
        )
        return manager.getNotificationChannel(CHANNEL)
    }

    /**
     * One pass over every belled channel, 4 at a time. YouTube's RSS feeds fail on and off (HTTP
     * 404 for hours at a time, widely reported since December 2025; 4 of 5 channels on
     * 2026-11-01), so the channels whose feed failed are filled in from the account's own
     * Subscriptions feed: one signed-in request, only in a pass where a feed failed.
     */
    suspend fun check(context: Context) {
        // Everyone's bells on a shared phone (Settings › People), or only the person using Skipii's. Never the guest's.
        val people = (if (People.notifyEveryone) People.list else listOf(People.active)).filterNot { it.guest }
        people.forEach { person -> checkPerson(context, person) }
    }

    private suspend fun checkPerson(context: Context, person: Person) {
        val prefs = People.prefsOf(context, person.id, "bells")
        val isActive = { person.id == People.activeId }
        val channels = (if (isActive()) Bells.on.toMap() else Bells.readSaved(prefs)).values.toList()
        if (channels.isEmpty()) return
        // Still on when a video is announced: the active person's live copy, else what's saved for them.
        val stillOn = { id: String -> if (isActive()) Bells.isOn(id) else Bells.readSaved(prefs).containsKey(id) }
        val label = person.takeIf { People.shared }
        val gate = Semaphore(4)
        val results = coroutineScope {
            channels.map { ch ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        ch to runCatching { checkChannel(context, prefs, ch, stillOn, label) }
                            .onFailure { AppLog.w(TAG, "new videos: ${ch.id} feed failed (${it.message})") }
                            .getOrNull()
                    }
                }
            }.awaitAll()
        }
        var found = results.sumOf { it.second ?: 0 }
        val failed = results.filter { it.second == null }.map { it.first }
        // The Subscriptions feed needs the person's own session: only for the person using Skipii.
        if (failed.isNotEmpty() && isActive() && Account.signedIn) {
            runCatching { fromSubscriptions(context, prefs, failed, stillOn, label) }
                .onSuccess { found += it; AppLog.i(TAG, "new videos: ${failed.size} channels from the Subscriptions feed instead") }
                .onFailure { AppLog.w(TAG, "new videos: Subscriptions feed failed too (${it.message})") }
        }
        AppLog.i(TAG, "new videos: checked ${channels.size} channels for ${person.id}, $found new")
    }

    private fun checkChannel(context: Context, prefs: android.content.SharedPreferences, ch: BellChannel, stillOn: (String) -> Boolean, person: Person?): Int {
        val seen = prefs.getString("seen:${ch.id}", null)?.split(',')?.filter { it.isNotBlank() }
        val (feedName, entries) = fetchFeed(ch.id, seen.orEmpty().toHashSet())
        return record(context, prefs, ch, feedName, entries, stillOn, person)
    }

    /** The failed channels' uploads from the first page of the account's Subscriptions feed (no Shorts there). */
    private suspend fun fromSubscriptions(context: Context, prefs: android.content.SharedPreferences, channels: List<BellChannel>, stillOn: (String) -> Boolean, person: Person?): Int {
        val now = System.currentTimeMillis()
        val byChannel = InnerTube.subscriptionsFeed().videos.groupBy { it.channelUrl?.substringAfter("/channel/", "") }
        return channels.sumOf { ch ->
            val entries = byChannel[ch.id].orEmpty().mapNotNull { v ->
                ageMs(v.uploaded)?.let { FeedEntry(v.id, v.title, now - it, short = false) }
            }
            if (entries.isEmpty()) 0 else record(context, prefs, ch, byChannel[ch.id]?.firstOrNull()?.channel?.ifBlank { null }, entries, stillOn, person)
        }
    }

    private val AGE = Regex("(\\d+)\\s*(second|minute|hour|day|week|month|year)s?\\s+ago")

    /** "3 hours ago", "Streamed 2 days ago" → how long ago in ms; null if it doesn't say. */
    internal fun ageMs(text: String?): Long? {
        val m = AGE.find(text?.lowercase() ?: return null) ?: return null
        val n = m.groupValues[1].toLong()
        val unit = when (m.groupValues[2]) {
            "second" -> 1_000L
            "minute" -> 60_000L
            "hour" -> 3_600_000L
            "day" -> 86_400_000L
            "week" -> 7 * 86_400_000L
            "month" -> 30 * 86_400_000L
            else -> 365 * 86_400_000L
        }
        return n * unit
    }

    /**
     * Announces what's new in [entries] (newest first) and remembers them as seen. A channel's
     * first look only announces what went up after its bell did.
     */
    private fun record(
        context: Context, prefs: android.content.SharedPreferences, ch: BellChannel, feedName: String?, entries: List<FeedEntry>,
        stillOn: (String) -> Boolean, person: Person?,
    ): Int {
        val key = "seen:${ch.id}"
        val stored = prefs.getString(key, null)
        val seen = stored?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        if (!stillOn(ch.id)) return 0 // turned off meanwhile
        val now = System.currentTimeMillis()
        val fresh = entries.filter { it.id !in seen && now - it.publishedMs < FRESH_MS }
            // A channel's first look: only what went up after the bell did.
            .filter { stored != null || it.publishedMs > ch.since }
        val announce = fresh.filter { !it.short || ShortsSetting.enabled }.take(MAX_PER_CHANNEL).reversed()
        val name = ch.name ?: feedName ?: str(R.string.app_new_video_unnamed)
        announce.forEach { notify(context, ch, name, it, person) }
        val newSeen = (entries.map { it.id } + seen).distinct().take(KEEP_SEEN)
        if (newSeen != seen) prefs.edit().putString(key, newSeen.joinToString(",")).apply()
        return announce.size
    }

    /**
     * The feed's title and entries, newest first, read only up to the first entry in [seen] (all
     * of it, up to [MAX_FEED_BYTES], the first time). Closing early drops the rest unread.
     */
    private fun fetchFeed(channelId: String, seen: Set<String>): Pair<String?, List<FeedEntry>> {
        val request = Request.Builder()
            .url("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId")
            .header("User-Agent", Net.USER_AGENT)
            .build()
        Net.client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("feed ${r.code}")
            val source = r.body?.source() ?: return null to emptyList()
            val bytes = okio.Buffer()
            val marks = seen.map { "<yt:videoId>$it</yt:videoId>".encodeUtf8() }
            while (bytes.size < MAX_FEED_BYTES && source.read(bytes, 8192) != -1L) {
                // Stop once an entry we already know has shown up: everything newer is above it.
                if (marks.any { bytes.indexOf(it) >= 0 }) break
            }
            return parseFeed(bytes.readUtf8())
        }
    }

    private val VIDEO_ID = Regex("<yt:videoId>([^<]+)</yt:videoId>")
    private val TITLE = Regex("<title>([^<]*)</title>")
    private val PUBLISHED = Regex("<published>([^<]+)</published>")

    /** A (possibly cut short) feed: its title and every entry complete enough to announce. */
    internal fun parseFeed(xml: String): Pair<String?, List<FeedEntry>> {
        val parts = xml.split("<entry>")
        val feedTitle = TITLE.find(parts.first())?.groupValues?.get(1)?.let(::unescape)?.trim()?.ifBlank { null }
        val entries = parts.drop(1).mapNotNull { e ->
            val id = VIDEO_ID.find(e)?.groupValues?.get(1)?.trim() ?: return@mapNotNull null
            val title = TITLE.find(e)?.groupValues?.get(1)?.let(::unescape)?.trim() ?: return@mapNotNull null
            val published = PUBLISHED.find(e)?.groupValues?.get(1)?.let { runCatching { OffsetDateTime.parse(it.trim()).toInstant().toEpochMilli() }.getOrNull() }
                ?: return@mapNotNull null
            FeedEntry(id, title, published, short = e.contains("youtube.com/shorts/"))
        }
        return feedTitle to entries
    }

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")

    /** [person]: whose bell it is, on a shared phone (said on the notification; the tap switches to them). */
    private fun notify(context: Context, ch: BellChannel, channelName: String, entry: FeedEntry, person: Person?) {
        if (!canNotify(context)) return
        val thumbnail = runCatching { fetchBitmap("https://i.ytimg.com/vi/${entry.id}/mqdefault.jpg") }.getOrNull()
        val open = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_ID, entry.id)
            .putExtra(EXTRA_TITLE, entry.title)
            .putExtra(EXTRA_CHANNEL, channelName)
            .putExtra(EXTRA_CHANNEL_ID, ch.id)
            .putExtra(EXTRA_AVATAR, ch.avatar)
            .apply { if (person != null) putExtra(EXTRA_PERSON, person.id) }
        // Two people with the same channel belled each get theirs.
        val tag = (person?.id.orEmpty() + entry.id).hashCode()
        // Watch later (#90): into the Watch later of whoever the bell belongs to, signed in.
        val owner = person?.id ?: People.activeId
        val watchLater = if (Account.jarOf(context, owner).authorization() == null) null else PendingIntent.getBroadcast(
            context, tag,
            Intent(context, WatchLaterReceiver::class.java)
                .putExtra(EXTRA_ID, entry.id).putExtra(EXTRA_PERSON, owner).putExtra(WatchLaterReceiver.EXTRA_TAG, tag),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_skipii)
            .setContentTitle(channelName)
            .setContentText(entry.title)
            .setWhen(entry.publishedMs)
            .setShowWhen(true)
            .apply { if (person != null) setSubText(str(R.string.people_notification_for, person.displayName)) }
            .apply {
                if (thumbnail != null) {
                    setLargeIcon(thumbnail)
                    setStyle(NotificationCompat.BigPictureStyle().bigPicture(thumbnail).bigLargeIcon(null as Bitmap?))
                }
            }
            .setGroup(WORK)
            .setAutoCancel(true)
            .apply { if (watchLater != null) addAction(R.drawable.ic_stat_skipii, str(R.string.ui_watch_later), watchLater) }
            .setContentIntent(
                PendingIntent.getActivity(context, tag, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(tag, notification) }
            .onSuccess { AppLog.i(TAG, "new videos: ${entry.id} from ${ch.id} \"${entry.title}\"") }
            .onFailure { AppLog.w(TAG, "new videos: couldn't post ${entry.id} (${it.message})") }
    }

    private fun fetchBitmap(url: String): Bitmap? {
        val request = Request.Builder().url(url).header("User-Agent", Net.USER_AGENT).build()
        Net.client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) return null
            return r.body?.byteStream()?.use(BitmapFactory::decodeStream)
        }
    }

    /** The video a notification's tap carries, or null. Clears it so a re-created window doesn't replay it. */
    fun takeVideo(intent: Intent?): VideoItem? {
        val id = intent?.getStringExtra(EXTRA_ID) ?: return null
        val item = VideoItem(
            id = id,
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            channel = intent.getStringExtra(EXTRA_CHANNEL).orEmpty(),
            channelUrl = intent.getStringExtra(EXTRA_CHANNEL_ID)?.let { "https://www.youtube.com/channel/$it" },
            thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            avatar = intent.getStringExtra(EXTRA_AVATAR),
            durationSec = 0, views = 0, uploaded = null,
        )
        openingFor = intent.getStringExtra(EXTRA_PERSON)
        intent.removeExtra(EXTRA_ID)
        intent.removeExtra(EXTRA_PERSON)
        return item
    }
}

/** The 15-minute pass: the daily bell sync (signed in), then the feeds. Signing out clears the bells. */
class NewVideoWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { Bells.syncIfDue() }.onFailure { AppLog.w("Skipii", "bells: sync failed (${it.message})") }
        withContext(Dispatchers.IO) { NewVideos.check(applicationContext) }
        return Result.success()
    }
}

/**
 * A new-video notification's Watch later button (#90): saves the video to the Watch later of the person whose bell it
 * was (their own session, even when someone else is using Skipii), then clears the notification. A failure says so and
 * leaves the notification, so it can be tried again or opened.
 */
class WatchLaterReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(NewVideos.EXTRA_ID) ?: return
        val person = intent.getStringExtra(NewVideos.EXTRA_PERSON_ID) ?: People.activeId
        val tag = intent.getIntExtra(EXTRA_TAG, 0)
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            val result = runCatching { InnerTube.setInPlaylist("WL", id, add = true, jar = Account.jarOf(context, person)) }
            withContext(Dispatchers.Main) {
                result
                    .onSuccess {
                        AppLog.i("Skipii", "new videos: $id saved to Watch later")
                        NotificationManagerCompat.from(context).cancel(tag)
                        android.widget.Toast.makeText(context, str(R.string.player_saved_watch_later), android.widget.Toast.LENGTH_SHORT).show()
                    }
                    .onFailure {
                        AppLog.w("Skipii", "new videos: couldn't save $id to Watch later", it)
                        android.widget.Toast.makeText(context, str(R.string.player_watch_later_failed), android.widget.Toast.LENGTH_SHORT).show()
                    }
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_TAG = "com.skipii.video.tag"
    }
}
