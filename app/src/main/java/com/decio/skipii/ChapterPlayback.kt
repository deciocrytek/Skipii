package com.decio.skipii

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player

/** Times stay in the video's original clock, shared by captions, SponsorBlock and resume. */
data class ChapterRange(val title: String, val startMs: Long, val endMs: Long) {
    val durationMs get() = endMs - startMs

    fun extras() = Bundle().apply {
        putLong("skipii.start", startMs)
        putLong("skipii.end", endMs)
        putString("skipii.chapter", title)
    }

    companion object {
        fun from(title: String?, start: Long, end: Long): ChapterRange? =
            if (title.isNullOrBlank() || start < 0 || end <= start) null else ChapterRange(title, start, end)

        fun read(item: MediaItem?) = item?.mediaMetadata?.extras?.let {
            from(it.getString("skipii.chapter"), it.getLong("skipii.start"), it.getLong("skipii.end"))
        }
    }
}

internal fun chapterRange(chapters: List<Chapter>, index: Int, durationMs: Long, fallback: String): ChapterRange? {
    val chapter = chapters.getOrNull(index) ?: return null
    val end = chapters.getOrNull(index + 1)?.startMs ?: durationMs
    return ChapterRange.from(chapter.title.ifBlank { fallback }, chapter.startMs,
        if (durationMs > 0) minOf(end, durationMs) else end)
}

/** Owned by the service so a queued chapter also works with the display off. No timer for ordinary playback. */
internal object ChapterPlayback : Player.Listener {
    private var engine: Player? = null
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val checkEnd = Runnable { schedule() }
    var range by mutableStateOf<ChapterRange?>(null)
        private set
    var looping by mutableStateOf(false)
        private set

    fun bind(player: Player?) {
        engine?.removeListener(this)
        reset()
        engine = player
        player?.addListener(this)
    }

    fun clear() {
        if (range == null) return
        reset()
        engine?.let { SessionSaver.saveQueue(it) }
    }

    private fun reset() {
        handler.removeCallbacks(checkEnd)
        range = null
        looping = false
    }

    fun repeat(id: String, part: ChapterRange) {
        val player = engine ?: return
        if (player.currentMediaItem?.mediaId != id) return
        if (range == part && looping) { clear(); return }
        clear()
        looping = true
        range = part
        player.seekTo(part.startMs)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
        schedule()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        reset()
        val part = ChapterRange.read(mediaItem) ?: return
        range = part
        // A new playlist entry starts at zero on automatic advance. Restored entries may be midway through it.
        val player = engine ?: return
        if (player.currentPosition !in part.startMs until part.endMs) {
            player.seekTo(player.currentMediaItemIndex, part.startMs)
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (range != null) schedule()
    }

    private fun schedule() {
        handler.removeCallbacks(checkEnd)
        val player = engine ?: return
        val part = range ?: return
        if (!player.isPlaying) return
        val end = player.duration.takeIf { it > 0 }?.coerceAtMost(part.endMs) ?: part.endMs
        if (end <= part.startMs) { clear(); return }
        val speed = player.playbackParameters.speed
        val delay = ((end - player.currentPosition) / speed).toLong()
        // On a last-chapter loop turn just before Media3 would automatically switch items.
        val lead = if (looping && end == player.duration) minOf(80L, ((end - part.startMs) / speed / 2).toLong()) else 0L
        if (delay > lead) {
            handler.postDelayed(checkEnd, delay - lead)
        } else if (looping) {
            player.seekTo(part.startMs)
        } else if (!UpNextHold.isHeld && player.hasNextMediaItem()) {
            reset()
            val next = player.nextMediaItemIndex
            player.seekTo(next, ChapterRange.read(player.getMediaItemAt(next))?.startMs ?: androidx.media3.common.C.TIME_UNSET)
        } else {
            clear()
            player.pause()
        }
    }
}
