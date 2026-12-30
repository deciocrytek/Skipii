package com.decio.skipii

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Where each video was left off. Written by the playback service (so it keeps saving in
 * the background and survives the app being killed), read when a video opens and by the
 * thumbnails' progress bars. Finished videos are forgotten, so they restart from 0.
 */
object ResumeStore {
    private const val MAX_ENTRIES = 500
    /** Closer than this to either end isn't worth resuming. */
    private const val EDGE_MS = 10_000L

    private var prefs: SharedPreferences? = null
    /** id → (positionMs, durationMs), also observable by the UI. */
    val positions = mutableStateMapOf<String, Pair<Long, Long>>()
    /** Watched spots learned from YouTube's History / feed cards (in-memory only; local [positions] wins). */
    val remotePositions = mutableStateMapOf<String, Pair<Long, Long>>()

    fun init(context: Context) {
        val p = People.prefs(context, "resume").also { prefs = it }
        // Also run on a switch between people (People.switchTo): only the new person's spots.
        positions.clear()
        remotePositions.clear()
        p.all.forEach { (id, value) ->
            val parts = (value as? String)?.split(',') ?: return@forEach
            val pos = parts.getOrNull(0)?.toLongOrNull() ?: return@forEach
            val dur = parts.getOrNull(1)?.toLongOrNull() ?: 0L
            positions[id] = pos to dur
        }
    }

    /** Records YouTube's reported resume positions for videos not yet tracked locally in Skipii. Main thread. */
    fun seedFromYouTube(videos: List<VideoItem>) {
        for (v in videos) {
            if (v.live || v.resumeSec <= 0L || positions.containsKey(v.id)) continue
            val posMs = v.resumeSec * 1000L
            val durMs = v.durationSec * 1000L
            if (posMs < EDGE_MS || (durMs > 0L && posMs > durMs - EDGE_MS)) continue
            remotePositions[v.id] = posMs to durMs
        }
    }

    private fun entry(id: String): Pair<Long, Long>? = positions[id] ?: remotePositions[id]

    /** Where to start [id], or 0. */
    fun startPosition(id: String): Long = entry(id)?.first ?: 0L

    /** Where to start [item]: local Skipii spot, else YouTube's reported spot on the card, else 0. */
    fun startPosition(item: VideoItem): Long = entry(item.id)?.first ?: (item.resumeSec * 1000L)

    /** The spot kept for [id], else the player's default position (a live stream's is its edge). */
    fun startPositionOrUnset(id: String): Long = entry(id)?.first ?: androidx.media3.common.C.TIME_UNSET

    /** 0..1 watched, or null if never started / finished. For thumbnail bars. */
    fun progress(id: String): Float? {
        val (pos, dur) = entry(id) ?: return null
        return if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else null
    }

    /** Unwatched time left in ms, or null if not partially watched. */
    fun remainingMs(id: String): Long? {
        val (pos, dur) = entry(id) ?: return null
        return if (dur > 0L) (dur - pos).coerceAtLeast(0L) else null
    }

    fun save(id: String, positionMs: Long, durationMs: Long) {
        if (id.isBlank() || durationMs <= 0 || durationMs == C.TIME_UNSET) return
        remotePositions.remove(id)
        if (positionMs < EDGE_MS || positionMs > durationMs - EDGE_MS) {
            // Barely started or essentially finished: nothing to resume.
            if (positions.remove(id) != null) prefs?.edit()?.remove(id)?.apply()
            return
        }
        positions[id] = positionMs to durationMs
        prefs?.edit()?.putString(id, "$positionMs,$durationMs")?.apply()
        if (positions.size > MAX_ENTRIES) trim()
    }

    private fun trim() {
        // Oldest-first isn't tracked; dropping arbitrary extras is fine at this size.
        val extra = positions.keys.take(positions.size - MAX_ENTRIES)
        val edit = prefs?.edit()
        extra.forEach { positions.remove(it); edit?.remove(it) }
        edit?.apply()
    }
}

/** Rounded hours & minutes for short human labels ("14m left", "1h 12m left", "47 min"). */
internal data class CompactDuration(val hours: Int, val minutes: Int, val underOneMinute: Boolean)

internal fun compactDurationFromMs(ms: Long): CompactDuration? {
    if (ms <= 0L) return null
    if (ms < 60_000L) return CompactDuration(0, 0, underOneMinute = true)
    val totalMin = ((ms + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
    return CompactDuration(totalMin / 60, totalMin % 60, underOneMinute = false)
}

/**
 * What was loaded when the app last went away: the current video and the queue behind it.
 * Written by the service on every playlist change, so a crash, force stop or swipe from
 * Recents leaves it in place; closing the mini-player empties the playlist and so clears it.
 * On the next launch the UI puts it back, paused, at the video's [ResumeStore] position.
 */
object SavedSession {
    class Entry(val id: String, val title: String, val channel: String, val thumbnail: String?, val durationSec: Long, val chapter: ChapterRange? = null)

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = People.prefs(context, "session")
    }

    // Keep only a restriction on the saved player, never a list of failed lookups or account data.
    internal fun rememberConfirmation(id: String, reason: PlaybackFailure) {
        if (load().firstOrNull()?.id == id) {
            prefs?.edit()?.putString("confirmationId", id)?.putBoolean("bot", reason == PlaybackFailure.Bot)?.apply()
        }
    }

    internal fun confirmation(id: String): PlaybackFailure? {
        val p = prefs ?: return null
        if (p.getString("confirmationId", null) != id) return null
        return if (p.getBoolean("bot", false)) PlaybackFailure.Bot else PlaybackFailure.Login
    }

    internal fun clearConfirmation(id: String) {
        if (confirmation(id) != null) prefs?.edit()?.remove("confirmationId")?.remove("bot")?.apply()
    }

    /** Current video first, then the queue; empty when nothing was left open. */
    fun load(): List<Entry> {
        val raw = prefs?.getString("items", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                Entry(o.getString("id"), o.optString("title"), o.optString("channel"), o.optString("thumbnail").ifBlank { null }, o.optLong("duration"),
                    ChapterRange.from(o.optString("chapter"), o.optLong("start"), o.optLong("end")))
            }
        } catch (e: JSONException) {
            // Unreadable (older format, partial write): start clean rather than fail every launch.
            AppLog.w("Skipii", "saved session unreadable, dropped", e)
            prefs?.edit()?.remove("items")?.apply()
            emptyList()
        }
    }

    fun save(items: List<Entry>) {
        val edit = prefs?.edit() ?: return
        if (items.firstOrNull()?.id != prefs?.getString("confirmationId", null)) edit.remove("confirmationId").remove("bot")
        if (items.isEmpty()) { edit.remove("items").apply(); return }
        val array = JSONArray()
        items.forEach {
            array.put(
                JSONObject().put("id", it.id).put("title", it.title).put("channel", it.channel)
                    .put("thumbnail", it.thumbnail.orEmpty()).put("duration", it.durationSec)
                    .apply { it.chapter?.let { part -> put("chapter", part.title).put("start", part.startMs).put("end", part.endMs) } },
            )
        }
        edit.putString("items", array.toString()).apply()
    }
}

/** Service-side: keeps [SavedSession] equal to the player's [current, ...queue]. */
@OptIn(UnstableApi::class)
class SessionSaver : Player.Listener {
    companion object {
        /**
         * Set by a switch between people (PlaybackService.handOver): emptying the player isn't closing anyone's
         * session. Held until the player has items again (the next person's session or video): the engine reports
         * the emptied player again a moment later, by then into the next person's files.
         */
        var hold = false

        fun saveQueue(player: Player) {
            if (hold) return
            // Without the UI connected nothing trims finished items off the front: start at the current one.
            val from = player.currentMediaItemIndex.takeIf { player.mediaItemCount > 0 } ?: 0
            SavedSession.save(
                (from until player.mediaItemCount).map { i ->
                    val media = player.getMediaItemAt(i)
                    val meta = media.mediaMetadata
                    SavedSession.Entry(
                        id = media.mediaId,
                        title = meta.title?.toString().orEmpty(),
                        channel = meta.artist?.toString().orEmpty(),
                        thumbnail = meta.artworkUri?.toString(),
                        durationSec = (meta.durationMs ?: 0L) / 1000,
                        chapter = if (i == from) ChapterPlayback.range?.takeUnless { ChapterPlayback.looping } else ChapterRange.read(media),
                    )
                }.filter { it.id.isNotBlank() },
            )
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (hold) {
            if (player.mediaItemCount == 0) return
            hold = false
        }
        if (!events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_MEDIA_METADATA_CHANGED)) return
        saveQueue(player)
    }
}

/**
 * Service-side saver: every 5 s while playing, and on pause, seek, item change and stop.
 * Runs on the player's (main) looper.
 */
class ResumeSaver(private val player: Player) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private var lastId: String? = null
    private var lastDuration = 0L
    private val tick = object : Runnable {
        override fun run() {
            if (player.isCurrentMediaItemLive) liveSeconds += 5
            saveNow()
            if (player.isPlaying) handler.postDelayed(this, 5_000)
        }
    }

    /** Seconds of a live stream played, counted by the 5 s tick: a minute marks it watched (it has no end). */
    private var liveSeconds = 0

    private fun recordCurrentDuration() {
        val id = player.currentMediaItem?.mediaId ?: return
        if (lastId != id) {
            liveSeconds = 0
            lastDuration = 0L
            lastId = id
        }
        val duration = player.duration
        if (duration > 0 && duration != C.TIME_UNSET) lastDuration = duration
    }

    fun saveNow() {
        val id = player.currentMediaItem?.mediaId ?: return
        recordCurrentDuration()
        // A live stream's spot is in a window that moves with the stream: nothing to come back to (Live.kt).
        if (player.isCurrentMediaItemLive || StreamCache.isLive(id)) {
            if (liveSeconds >= 60) WatchedStore.mark(id)
            return
        }
        ResumeStore.save(id, player.currentPosition, player.duration)
        val duration = player.duration
        if (duration > 0 && duration != C.TIME_UNSET && player.currentPosition >= duration * WatchedStore.Share) WatchedStore.mark(id)
    }

    /** The video already in the history for this viewing: a pause and play doesn't put a removed one back. */
    private var countedId: String? = null

    /** The current video is playing: into the history ([RecentVideos]), once per viewing. */
    private fun countWatched() {
        val item = player.currentMediaItem ?: return
        if (item.mediaId == countedId) return
        countedId = item.mediaId
        RecentVideos.add(item)
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (mediaItem?.mediaId != countedId) countedId = null
        if (player.isPlaying) countWatched()
        Downloads.playingId = mediaItem?.mediaId
        // Automatic downloads already watched go now that the player has moved off them (Downloads.deleteWatched).
        Downloads.clearWatched(currentId = mediaItem?.mediaId)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        handler.removeCallbacks(tick)
        if (isPlaying) countWatched()
        if (isPlaying) handler.postDelayed(tick, 5_000) else saveNow()
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        // Leaving a video (auto-advance, skip): record where the old one ended.
        val oldId = oldPosition.mediaItem?.mediaId
        if (oldId != null && oldId != newPosition.mediaItem?.mediaId) {
            val timeline = player.currentTimeline
            val windowDuration = if (oldPosition.mediaItemIndex in 0 until timeline.windowCount) {
                val window = timeline.getWindow(oldPosition.mediaItemIndex, androidx.media3.common.Timeline.Window())
                window.durationMs.takeIf { window.mediaItem.mediaId == oldId }
            } else null
            val duration = resolveDiscontinuityDuration(
                oldId = oldId,
                lastId = lastId,
                lastDuration = lastDuration,
                oldItemDurationMs = oldPosition.mediaItem?.mediaMetadata?.durationMs,
                timelineWindowDurationMs = windowDuration,
            )
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) { ResumeStore.save(oldId, Long.MAX_VALUE, Long.MAX_VALUE); WatchedStore.mark(oldId) }
            else if (duration > 0) {
                ResumeStore.save(oldId, oldPosition.positionMs, duration)
                if (oldPosition.positionMs >= duration * WatchedStore.Share) WatchedStore.mark(oldId)
            }
            recordCurrentDuration()
        } else saveNow()
    }

    override fun onPlaybackStateChanged(state: Int) {
        if (state == Player.STATE_READY) recordCurrentDuration()
        if (state == Player.STATE_ENDED) player.currentMediaItem?.mediaId?.let { ResumeStore.save(it, Long.MAX_VALUE, Long.MAX_VALUE); WatchedStore.mark(it) }
    }

    companion object {
        /**
         * Duration of the video being left on an item transition. `player.duration` already reflects the NEW
         * item by the time `onPositionDiscontinuity` fires, so we never read it for [oldId].
         */
        internal fun resolveDiscontinuityDuration(
            oldId: String,
            lastId: String?,
            lastDuration: Long,
            oldItemDurationMs: Long?,
            timelineWindowDurationMs: Long?,
        ): Long {
            if (StreamCache.isLive(oldId)) return 0L
            if (lastId == oldId && lastDuration > 0L && lastDuration != C.TIME_UNSET) return lastDuration
            if (timelineWindowDurationMs != null && timelineWindowDurationMs > 0L && timelineWindowDurationMs != C.TIME_UNSET) return timelineWindowDurationMs
            if (oldItemDurationMs != null && oldItemDurationMs > 0L && oldItemDurationMs != C.TIME_UNSET) return oldItemDurationMs
            return 0L
        }
    }
}

/**
 * Videos watched to the end, or past [Share] of their length (0.6.0): "Hide videos I've watched" on Home and
 * Subscriptions, Watch later's "Hide watched", Subscriptions' "Unwatched only", and Downloads' "Delete after
 * watching". [ResumeStore] forgets a finished video (so it restarts from 0), so it can't answer this. Only what
 * Skipii played counts. Written by the service (main looper), read by the UI.
 */
object WatchedStore {
    const val Share = 0.9f
    private const val MAX = 2_000
    private var prefs: SharedPreferences? = null
    /** Oldest first (for trimming). */
    private val order = ArrayList<String>()
    val ids = mutableStateMapOf<String, Unit>()

    fun init(context: Context) {
        val p = People.prefs(context, "watched").also { prefs = it }
        order.clear()
        ids.clear()
        p.getString("ids", null)?.split(',')?.filter { it.isNotBlank() }?.forEach { order += it; ids[it] = Unit }
    }

    fun watched(id: String) = id in ids

    fun mark(id: String) {
        if (id.isBlank() || id in ids) return
        order += id
        ids[id] = Unit
        while (order.size > MAX) ids.remove(order.removeAt(0))
        prefs?.edit()?.putString("ids", order.joinToString(","))?.apply()
    }
}

/**
 * What this person watched in Skipii, newest first, kept on the phone (0.6.0 for the home-screen widget; since 0.6.33
 * also Library's History while signed out, GitHub #115 — signed in, History is the YouTube account's own). A video
 * joins it once it PLAYS, not when it's merely opened or restored. Written by the service ([ResumeSaver], so background
 * audio and the queue count), read by the UI. Main thread.
 */
object RecentVideos {
    /** Read whole at start, so not endless. */
    internal const val MAX = 300
    private var prefs: SharedPreferences? = null
    private var app: Context? = null
    val items = mutableStateListOf<VideoItem>()

    fun init(context: Context) {
        val p = People.prefs(context, "recent").also { prefs = it }
        app = context.applicationContext
        items.clear()
        val raw = p.getString("items", null) ?: return
        runCatching { items += read(raw) }.onFailure {
            AppLog.w("Skipii", "watched videos unreadable, starting over", it)
            p.edit().remove("items").apply()
        }
    }

    /** [media] is playing: it goes to the top of the history. */
    fun add(media: MediaItem) {
        val id = media.mediaId.ifBlank { return }
        val m = media.mediaMetadata
        // The channel's address and picture aren't in the player's item; the links lookup that just played it has them.
        val info = StreamCache.get(id)
        val before = items.firstOrNull { it.id == id }
        val title = m.title?.toString()?.ifBlank { null } ?: info?.name?.ifBlank { null } ?: return
        val item = VideoItem(
            id = id, title = title,
            channel = m.artist?.toString()?.ifBlank { null } ?: info?.uploaderName.orEmpty(),
            channelUrl = info?.uploaderUrl?.ifBlank { null } ?: before?.channelUrl,
            // A download's own picture goes when the download does: keep the web one ([Downloads.withLocalThumb] shows the file).
            thumbnail = m.artworkUri?.toString()?.takeIf { it.startsWith("http") } ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            avatar = info?.uploaderAvatars?.let { with(YouTube) { it.bestUrl(targetWidth = 96) } } ?: before?.avatar,
            durationSec = ((m.durationMs ?: 0L) / 1000L).takeIf { it > 0 } ?: info?.duration?.coerceAtLeast(0L) ?: 0L,
            views = -1, uploaded = null,
        )
        items.removeAll { it.id == id }
        items.add(0, item)
        while (items.size > MAX) items.removeAt(items.lastIndex)
        save()
    }

    /** Takes [id] out of the history; where it was, or -1. */
    fun remove(id: String): Int {
        val at = items.indexOfFirst { it.id == id }
        if (at >= 0) { items.removeAt(at); save() }
        return at
    }

    /** Undo of [remove] (watched again meanwhile: it stays where that put it). */
    fun putBack(at: Int, video: VideoItem) {
        if (items.any { it.id == video.id }) return
        items.add(at.coerceIn(0, items.size), video)
        save()
    }

    /** Empties the history; what was in it, for [restore]. */
    fun clear(): List<VideoItem> {
        val gone = items.toList()
        items.clear()
        save()
        return gone
    }

    /** Undo of [clear]: behind anything watched since. */
    fun restore(gone: List<VideoItem>) {
        val now = items.mapTo(HashSet()) { it.id }
        items += gone.filter { it.id !in now }.take(MAX - items.size)
        save()
    }

    private fun save() {
        prefs?.edit()?.putString("items", write(items))?.apply()
        app?.let(WidgetUpdater::update)
    }

    internal fun write(items: List<VideoItem>): String {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("title", it.title).put("channel", it.channel).put("channelUrl", it.channelUrl)
                    .put("thumbnail", it.thumbnail).put("avatar", it.avatar).put("durationSec", it.durationSec),
            )
        }
        return arr.toString()
    }

    internal fun read(raw: String): List<VideoItem> {
        val arr = JSONArray(raw)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            VideoItem(
                id = o.getString("id"), title = o.optString("title"), channel = o.optString("channel"),
                channelUrl = o.optString("channelUrl").ifBlank { null }, thumbnail = o.optString("thumbnail").ifBlank { null },
                avatar = o.optString("avatar").ifBlank { null }, durationSec = o.optLong("durationSec"), views = -1, uploaded = null,
            )
        }
    }

    /** Started but not finished, newest first: Continue watching. */
    fun unfinished(): List<VideoItem> = items.filter { ResumeStore.progress(it.id) != null }.map(Downloads::withLocalThumb)
}
