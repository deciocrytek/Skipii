package com.decio.skipii

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/*
 * Live streams (0.6.8; Derek approved all four steps of docs/design/live-streams.html, 2026-11-27).
 *
 * Watching: a live stream plays from YouTube's own HLS playlist (`StreamInfo.hlsUrl`; the DASH manifest's links are
 * refused ~45 s in without a PO token, probed 2026-11-27) with a live offset of three segments
 * (YouTubeMediaSourceFactory.liveSource). Its rules (no resume spot, no SponsorBlock, 1×, start ping only)
 * live with each part of the service. Scheduled streams and premieres can't be extracted
 * (LIVE_STREAM_OFFLINE); [LiveSchedule] asks YouTube's `player` for their start time and [LiveReminders]
 * notifies when one starts. Chat is LiveChat.kt.
 */

/** Settings › Playback › Live streams (prefs "playback" `live_streams`, on by default). Off = left out of every feed, as before 0.6.8. */
object LiveSetting {
    private const val KEY = "live_streams"
    private var prefs: SharedPreferences? = null

    var show by mutableStateOf(true)
        private set

    fun init(context: Context) {
        prefs = People.prefs(context, "playback")
        show = prefs?.getBoolean(KEY, true) ?: true
    }

    fun set(on: Boolean) {
        show = on
        prefs?.edit()?.putBoolean(KEY, on)?.apply()
    }
}

/** Further behind the live edge than this, the player says how far and offers Go live; nearer, it's "at live" (+step dimmed). */
internal const val LiveBehindMs = 12_000L

/** What YouTube's player says about a stream that may not have begun. */
sealed interface LiveStatus {
    /** Still to come, at [startsAt] (epoch seconds, 0 = YouTube gave no time). */
    data class Scheduled(val startsAt: Long, val title: String, val channel: String, val channelId: String?) : LiveStatus
    /** It began (on air, or already over and playable as a video): open it as usual. */
    data object Started : LiveStatus
    /** Gone or broken (deleted, private, cancelled: YouTube's ERROR / UNPLAYABLE): nothing will start. */
    data object Gone : LiveStatus
}

object LiveSchedule {
    /** The extractor's answer for a stream that hasn't begun ("This live event will begin in 14 hours."). */
    fun isOffline(t: Throwable): Boolean =
        generateSequence(t) { it.cause.takeIf { c -> c !== it } }.any { it.message.orEmpty().contains("LIVE_STREAM_OFFLINE") }

    /** One anonymous `player` request (WEB): no streams are asked for, only the stream's state. */
    suspend fun status(id: String): LiveStatus = withContext(Dispatchers.IO) {
        parseStatus(InnerTube.post("player", JSONObject().put("videoId", id), anonymous = true))
    }

    /**
     * `playabilityStatus` LIVE_STREAM_OFFLINE with `liveStreamability…offlineSlate.liveStreamOfflineSlateRenderer.scheduledStartTime`
     * (and `videoDetails.isUpcoming`) = still to come. ERROR / UNPLAYABLE (deleted, private, cancelled) = [LiveStatus.Gone].
     * Anything else that names the video (OK, or the bot check's LOGIN_REQUIRED once it's no longer upcoming) has begun.
     * An answer with neither = no answer (an exception: try again later). Captured 2026-11-27 (live_player_upcoming.json).
     */
    internal fun parseStatus(root: JSONObject): LiveStatus {
        val details = root.optJSONObject("videoDetails")
        val playability = root.optJSONObject("playabilityStatus")
        val state = playability?.optString("status").orEmpty()
        val upcoming = details?.optBoolean("isUpcoming") == true || state == "LIVE_STREAM_OFFLINE"
        if (!upcoming) return when {
            state == "ERROR" || state == "UNPLAYABLE" -> LiveStatus.Gone
            // A begun stream names itself; a LOGIN_REQUIRED without the video's details (the bot check, or a stream made
            // private) says nothing about it: no answer, ask again later (Neon).
            details != null && details.optString("videoId").isNotBlank() -> LiveStatus.Started
            state == "OK" -> LiveStatus.Started
            else -> throw java.io.IOException("no stream state in YouTube's answer ($state)")
        }
        val slate = playability?.findObject("liveStreamOfflineSlateRenderer")
        val startsAt = slate?.optString("scheduledStartTime")?.toLongOrNull()
            ?: root.findObject("liveBroadcastDetails")?.optString("startTimestamp")?.let { runCatching { java.time.OffsetDateTime.parse(it).toEpochSecond() }.getOrNull() }
            ?: 0L
        return LiveStatus.Scheduled(
            startsAt = startsAt,
            title = details?.optString("title").orEmpty(),
            channel = details?.optString("author").orEmpty(),
            channelId = details?.optString("channelId")?.takeIf { it.startsWith("UC") },
        )
    }
}

// ── Wording ─────────────────────────────────────────────────────────────────

/** "1.4K watching" / "11 waiting" in the app's language. */
fun watchingLine(count: Long): String = plural(R.plurals.live_watching, compactQuantity(count), formatCount(count))
fun waitingLine(count: Long): String = plural(R.plurals.live_waiting, compactQuantity(count), formatCount(count))

/** When a scheduled stream starts, short: "9:00 PM" today, "Tomorrow 9:00 AM", else "Nov 28, 9:00 AM". */
fun startsAtLabel(epochSec: Long, now: Long = System.currentTimeMillis()): String {
    val locale = AppLanguage.locale
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochSecond(epochSec).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val time = android.icu.text.DateFormat.getPatternInstance(android.icu.text.DateFormat.HOUR_MINUTE, latinDigitsLocale(locale))
        .format(java.util.Date(epochSec * 1000))
    return when (ChronoUnit.DAYS.between(today, at.toLocalDate())) {
        0L -> time
        1L -> android.icu.text.RelativeDateTimeFormatter.getInstance(
            latinDigitsLocale(locale), null, android.icu.text.RelativeDateTimeFormatter.Style.LONG,
            android.icu.text.DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE,
        ).format(android.icu.text.RelativeDateTimeFormatter.Direction.NEXT, android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit.DAY) + " " + time
        else -> android.icu.text.DateFormat.getPatternInstance(android.icu.text.DateFormat.ABBR_MONTH_DAY, latinDigitsLocale(locale))
            .format(java.util.Date(epochSec * 1000)) + ", " + time
    }
}

/** "Started 11 hours ago". */
fun liveSinceLine(epochMs: Long, now: Long = System.currentTimeMillis()): String? {
    if (epochMs <= 0L) return null
    return str(R.string.live_started, displayAge(YouTube.relativeTime(Instant.ofEpochMilli(epochMs), Instant.ofEpochMilli(now))) ?: return null)
}

/** "14:02:11" until a scheduled start (days shown as "2d 03:14:00"), or null once it's due. */
fun countdownText(startsAt: Long, now: Long = System.currentTimeMillis()): String? {
    val left = startsAt * 1000 - now
    if (startsAt <= 0 || left <= 0) return null
    val s = left / 1000
    val days = s / 86_400
    val clock = String.format(java.util.Locale.US, "%02d:%02d:%02d", (s % 86_400) / 3600, (s % 3600) / 60, s % 60)
    return if (days > 0) str(R.string.live_countdown_days, wholeCount(days.toInt()), clock) else clock
}

/** "−2:14" — how far behind the live edge. */
fun behindText(ms: Long): String = "−" + formatDuration(ms.coerceAtLeast(0L))

/** "4 hr. ago" for the rewind window's far end, in the app's language. */
fun windowStartText(windowMs: Long): String {
    val minutes = (windowMs / 60_000L).coerceAtLeast(1L)
    val (amount, unit) = if (minutes >= 60) minutes / 60.0 to android.icu.text.RelativeDateTimeFormatter.RelativeUnit.HOURS
    else minutes.toDouble() to android.icu.text.RelativeDateTimeFormatter.RelativeUnit.MINUTES
    return android.icu.text.RelativeDateTimeFormatter.getInstance(
        latinDigitsLocale(AppLanguage.locale), android.icu.text.NumberFormat.getInstance(latinDigitsLocale(AppLanguage.locale)).apply { maximumFractionDigits = 0 },
        android.icu.text.RelativeDateTimeFormatter.Style.SHORT, android.icu.text.DisplayContext.CAPITALIZATION_NONE,
    ).format(kotlin.math.floor(amount), android.icu.text.RelativeDateTimeFormatter.Direction.LAST, unit)
}

/** The wall-clock time a spot in the rewind window went out ("9:29 PM"). */
fun airedAtText(epochMs: Long): String =
    android.icu.text.DateFormat.getPatternInstance(android.icu.text.DateFormat.HOUR_MINUTE, latinDigitsLocale(AppLanguage.locale)).format(java.util.Date(epochMs))

private fun latinDigitsLocale(locale: java.util.Locale): android.icu.util.ULocale =
    android.icu.util.ULocale.forLocale(locale).setKeywordValue("numbers", "latn")

// ── Reminders ───────────────────────────────────────────────────────────────

/**
 * "Notify me" on a scheduled stream (Derek: Skipii's own reminder, signed in or not). Kept in prefs "live_reminders"
 * (id → JSON) and fired by WorkManager at the start time ([LiveReminderWorker], unique work "live-reminder-<id>",
 * network required). At the time it asks YouTube ([LiveSchedule]): begun = a notification ("… is live"); moved later =
 * wait for the new time; not begun yet = look again every 90 s for up to 30 min, then say it's starting anyway.
 * The tap opens the stream like a new-video notification ([NewVideos.takeVideo]).
 */
object LiveReminders {
    private const val CHANNEL = "live_reminders"
    private const val TAG = "Skipii"
    private const val RECHECK_MS = 90_000L
    private const val LATE_GIVE_UP_MS = 30 * 60_000L
    private var prefs: SharedPreferences? = null

    /** id → start (epoch seconds) of every reminder set. */
    val set = mutableStateMapOf<String, Long>()

    fun init(context: Context) {
        val p = context.getSharedPreferences("live_reminders", Context.MODE_PRIVATE).also { prefs = it }
        p.all.forEach { (id, v) -> runCatching { set[id] = JSONObject(v as String).optLong("startsAt") } }
    }

    fun isSet(id: String) = id in set

    /** Sets (or removes) the reminder for [item]; [startsAt] 0 = unknown yet (looked up right away). */
    fun toggle(context: Context, item: VideoItem, startsAt: Long): Boolean {
        if (isSet(item.id)) { remove(context, item.id); return false }
        val json = JSONObject()
            .put("title", item.title).put("channel", item.channel)
            .put("channelUrl", item.channelUrl).put("thumbnail", item.thumbnail)
            .put("startsAt", startsAt)
        prefs?.edit()?.putString(item.id, json.toString())?.apply()
        set[item.id] = startsAt
        schedule(context, item.id, delayMs = (startsAt * 1000 - System.currentTimeMillis()).coerceAtLeast(0L))
        AppLog.i(TAG, "live reminder set for ${item.id} at $startsAt")
        return true
    }

    fun remove(context: Context, id: String) {
        prefs?.edit()?.remove(id)?.apply()
        set.remove(id)
        WorkManager.getInstance(context).cancelUniqueWork("live-reminder-$id")
    }

    /**
     * [fromWorker]: the reminder's own worker scheduling its next look. Appended after the running one: REPLACE from
     * inside it would cancel the very worker doing the scheduling.
     */
    private fun schedule(context: Context, id: String, delayMs: Long, fromWorker: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<LiveReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf("id" to id))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("live-reminder-$id", if (fromWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, request)
    }

    /** The worker's turn for [id]: notify, or wait some more. False = try again later (no answer from YouTube). */
    internal suspend fun fire(context: Context, id: String): Boolean {
        prefs?.getString(id, null) ?: return true
        val status = runCatching { LiveSchedule.status(id) }.onFailure { AppLog.w(TAG, "live reminder $id: no answer (${it.message})") }.getOrNull()
            ?: return false
        // Read again after the request: removed meanwhile (Notify me tapped off) = nothing more to do.
        val saved = prefs?.getString(id, null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return true
        val now = System.currentTimeMillis()
        when (status) {
            LiveStatus.Gone -> {
                AppLog.i(TAG, "live reminder $id: the stream is gone; dropped")
                forget(id)
                return true
            }
            is LiveStatus.Scheduled -> {
                val due = status.startsAt * 1000
                if (status.startsAt > 0 && due > now + 2 * 60_000L) {
                    // Moved later (or a time learnt for one set without): wait for it.
                    saved.put("startsAt", status.startsAt).remove("dueSince")
                    prefs?.edit()?.putString(id, saved.toString())?.apply()
                    withContext(Dispatchers.Main) { set[id] = status.startsAt }
                    schedule(context, id, due - now, fromWorker = true)
                    AppLog.i(TAG, "live reminder $id: waiting for ${status.startsAt}")
                    return true
                }
                // Due but not begun: since when it's been due (its time, or the first look that found it due).
                val dueSince = saved.optLong("startsAt").takeIf { it > 0 }?.times(1000) ?: saved.optLong("dueSince").takeIf { it > 0 } ?: now
                if (!saved.has("dueSince")) { saved.put("dueSince", dueSince); prefs?.edit()?.putString(id, saved.toString())?.apply() }
                if (now - dueSince < LATE_GIVE_UP_MS) {
                    schedule(context, id, RECHECK_MS, fromWorker = true)
                    return true
                }
            }
            LiveStatus.Started -> Unit
        }
        notify(context, id, saved, live = status == LiveStatus.Started)
        forget(id)
        return true
    }

    internal suspend fun forget(id: String) {
        prefs?.edit()?.remove(id)?.apply()
        withContext(Dispatchers.Main) { set.remove(id) }
    }

    private fun notify(context: Context, id: String, saved: JSONObject, live: Boolean) {
        if (!canNotify(context)) { AppLog.w(TAG, "live reminder $id: notifications are off"); return }
        val channel = saved.optString("channel")
        val title = saved.optString("title")
        val picture = runCatching { fetchBitmap("https://i.ytimg.com/vi/$id/mqdefault.jpg") }.getOrNull()
        val open = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(NewVideos.EXTRA_ID, id)
            .putExtra(NewVideos.EXTRA_TITLE, title)
            .putExtra(NewVideos.EXTRA_CHANNEL, channel)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_skipii)
            .setContentTitle(str(if (live) R.string.live_reminder_live else R.string.live_reminder_starting, channel.ifBlank { title }))
            .setContentText(title)
            .setShowWhen(true)
            .apply {
                if (picture != null) {
                    setLargeIcon(picture)
                    setStyle(NotificationCompat.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?))
                }
            }
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, ("live" + id).hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(("live" + id).hashCode(), notification) }
            .onSuccess { AppLog.i(TAG, "live reminder $id: notified (${if (live) "live" else "due"})") }
            .onFailure { AppLog.w(TAG, "live reminder $id: couldn't post (${it.message})") }
    }

    /** Notifications allowed for the app and not blocked for "Live reminders". */
    fun canNotify(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (android.os.Build.VERSION.SDK_INT < 26) return true // no channels on Android 7
        val manager = context.getSystemService(NotificationManager::class.java) ?: return true
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, str(R.string.live_reminder_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = str(R.string.live_reminder_channel_description)
            },
        )
        return manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun fetchBitmap(url: String): Bitmap? {
        val request = Request.Builder().url(url).header("User-Agent", Net.USER_AGENT).build()
        Net.client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) return null
            return r.body?.byteStream()?.use(BitmapFactory::decodeStream)
        }
    }
}

class LiveReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.success()
        if (LiveReminders.fire(applicationContext, id)) return Result.success()
        // No answer from YouTube (offline, the bot check): WorkManager tries again with its back-off, but not for ever.
        if (runAttemptCount < 12) return Result.retry()
        AppLog.w("Skipii", "live reminder $id: no answer after ${runAttemptCount + 1} tries; dropped")
        LiveReminders.forget(id)
        return Result.success()
    }
}

/** Ages a stream's start for "Scheduled for …" on the open page. */
internal fun scheduledLine(startsAt: Long): String? = if (startsAt > 0) str(R.string.live_scheduled_for, startsAtLabel(startsAt)) else null


/**
 * How far behind the live edge the player is (0 when not live): the window's default position (the edge, at the
 * offset liveSource aims for) less the position. Through a MediaController too (the session sends the window).
 */
fun androidx.media3.common.Player.liveBehindMs(): Long {
    if (!isCurrentMediaItemLive) return 0L
    val timeline = currentTimeline
    if (timeline.isEmpty) return 0L
    val window = timeline.getWindow(currentMediaItemIndex, androidx.media3.common.Timeline.Window())
    // The window's default position IS the live edge as the player aims for it (target offset included), and it moves
    // with every playlist refresh, paused too: no phone clock in it (Neon: a clock a few seconds off, or a stream whose
    // segments lag, kept "behind" up for good with the wall-clock offset). Paused until the window slid past the spot
    // (the position pinned at 0), only the wall-clock offset still says how far behind.
    val target = window.liveConfiguration?.targetOffsetMs?.takeIf { it != androidx.media3.common.C.TIME_UNSET } ?: 0L
    val offset = currentLiveOffset.takeIf { it != androidx.media3.common.C.TIME_UNSET }?.let { (it - target).coerceAtLeast(0L) }
    val edge = window.defaultPositionMs.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0 }
    val position = currentPosition
    return when {
        edge == null -> offset ?: 0L
        position <= 0L && offset != null -> maxOf(offset, edge)
        else -> (edge - position).coerceAtLeast(0L)
    }
}

/** Where the live edge is in the window (its default position), 0 when not live / unknown. */
fun androidx.media3.common.Player.liveEdgeMs(): Long {
    if (!isCurrentMediaItemLive || currentTimeline.isEmpty) return 0L
    val window = currentTimeline.getWindow(currentMediaItemIndex, androidx.media3.common.Timeline.Window())
    return window.defaultPositionMs.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0 } ?: 0L
}

/** When the spot the player is at went out, epoch ms (0 if the window doesn't say). */
fun androidx.media3.common.Player.liveAiredAtMs(positionMs: Long = currentPosition): Long {
    if (!isCurrentMediaItemLive || currentTimeline.isEmpty) return 0L
    val window = currentTimeline.getWindow(currentMediaItemIndex, androidx.media3.common.Timeline.Window())
    return if (window.windowStartTimeMs != androidx.media3.common.C.TIME_UNSET) window.windowStartTimeMs + positionMs else 0L
}

/**
 * Puts a rebuilt live item (fresh links, another quality, a decoder step-down) back where it was: at the edge when
 * [airedAtMs] is 0, else at the same moment of the stream once the NEW window is known (positions are the window's,
 * and a new playlist's window starts elsewhere). Neon's guards: only the window of [mediaId] that isn't [staleUid]
 * (the item it replaced, still in a broadcast between the controller's commands) counts; moving to another item or
 * 15 s without a window drops it; a moment the window has slid past lands at the window's start, not at the edge.
 */
fun androidx.media3.common.Player.reopenLiveAt(index: Int, airedAtMs: Long, mediaId: String?, staleUid: Any?) {
    seekToDefaultPosition(index)
    if (airedAtMs <= 0L) return
    val player = this
    val main = android.os.Handler(android.os.Looper.getMainLooper())
    lateinit var giveUp: Runnable
    val listener = object : androidx.media3.common.Player.Listener {
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (timeline.isEmpty || index >= timeline.windowCount) return
            val window = timeline.getWindow(index, androidx.media3.common.Timeline.Window())
            if (window.uid == staleUid || (mediaId != null && window.mediaItem.mediaId != mediaId)) return
            if (!window.isLive() || window.windowStartTimeMs == androidx.media3.common.C.TIME_UNSET || window.defaultPositionMs <= 0) return
            done()
            val at = (airedAtMs - window.windowStartTimeMs).coerceAtLeast(0L)
            if (at < window.defaultPositionMs) player.seekTo(index, at)
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            if (mediaId != null && mediaItem?.mediaId != mediaId) done()
        }

        fun done() {
            player.removeListener(this)
            main.removeCallbacks(giveUp)
        }
    }
    giveUp = Runnable { player.removeListener(listener) }
    addListener(listener)
    // A window that never says when it starts: stay at the edge.
    main.postDelayed(giveUp, 15_000L)
}

/** The uid of the window at [index] now (before it's replaced), for [reopenLiveAt]. */
fun androidx.media3.common.Player.windowUidAt(index: Int): Any? =
    currentTimeline.takeIf { !it.isEmpty && index < it.windowCount }?.getWindow(index, androidx.media3.common.Timeline.Window())?.uid

/**
 * How far behind the edge a live stream was while it last played (LiveGuard notes it every second), so a failure's
 * recovery knows whether it was at live: by the time the error lands, Media3's retries have let the edge run on.
 */
object LiveEdgeWatch {
    @Volatile private var behind = 0L
    @Volatile private var at = 0L
    @Volatile private var id: String? = null

    fun note(mediaId: String?, behindMs: Long) { id = mediaId; behind = behindMs; at = android.os.SystemClock.elapsedRealtime() }

    /** Paused, or moved to another item: what it noted no longer says where the player is (Neon). */
    fun clear() { id = null; at = 0L }

    /** The last note for [mediaId] if it's under 30 s old, else null. */
    fun recent(mediaId: String): Long? = behind.takeIf { id == mediaId && android.os.SystemClock.elapsedRealtime() - at < 30_000L }
}
