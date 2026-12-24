package com.decio.skipii

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.StreamKey
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.LoadingInfo
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.source.CompositeMediaSource
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.source.WrappingMediaSource
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.FileNotFoundException

/**
 * YouTube serves some anonymous sessions only the first ~65 seconds of every direct link (HTTP 403 for any byte
 * after it; bug digest 2026-12-21: "YouTube refused the stream" at 0:59 in 45 of 65 reports). Probed that day:
 * it goes by the session's visitor id (one id was refused on every video asked, another on none), both VISIONOS
 * versions get it, about one id in five, and the HLS playlist in the very same answer plays whole.
 *
 * So each new set of links is asked for its last two bytes (~0.1 s, on the connection the player then uses): refused
 * = the video plays from HLS from the start ([StreamCache.playsHls]) and the visitor id is dropped.
 *
 * Debug builds: `adb shell setprop debug.skipii.cutoff 1` treats every video's links as cut off.
 */
internal object DirectLinks {
    /** Refused links still serve this much, so a video no longer than it plays whole either way. */
    private const val SERVED_SEC = 60L

    fun worthAsking(info: StreamInfo): Boolean = info.streamType == StreamType.VIDEO_STREAM && info.duration > SERVED_SEC

    private val forced: Boolean by lazy {
        BuildConfig.DEBUG && runCatching {
            Runtime.getRuntime().exec(arrayOf("getprop", "debug.skipii.cutoff")).inputStream.bufferedReader().use { it.readText().trim() == "1" }
        }.getOrDefault(false)
    }

    /** True only when YouTube says 403 for the end of the file; no answer (slow, offline) leaves the links alone. */
    fun cutOff(info: StreamInfo, picked: StreamSelection.Picked): Boolean {
        if (!worthAsking(info)) return false
        if (forced) return true
        val stream = picked.audio?.takeIf { it.isUrl } ?: return false
        val size = stream.itagItem?.contentLength ?: 0L
        if (size < 2) return false
        val request = okhttp3.Request.Builder().url(stream.content)
            .header("User-Agent", Net.USER_AGENT).header("Range", "bytes=${size - 2}-${size - 1}").build()
        return runCatching { Net.executeExtractor(request, Net.probeClient) { it.code } }.getOrNull() == 403
    }
}

/** What to keep of a video's HLS playlist: as [StreamSelection] picks from the direct links. */
internal object HlsChoice {
    data class Variant(val side: Int, val fps: Int, val avc: Boolean)

    /** Indices into [variants]: one codec, the picked [height] (or the nearest below), else every rung up to 1080p. */
    fun variants(variants: List<Variant>, height: Int?, allows: (Int, Int) -> Boolean, adapt: Boolean = false): List<Int> {
        val known = variants.indices.filter { variants[it].side > 0 }.ifEmpty { return variants.indices.toList() }
        val allowed = known.filter { allows(variants[it].side, variants[it].fps) }.ifEmpty { listOf(known.minBy { variants[it].side }) }
        val ceiling = height ?: 1080
        val under = allowed.filter { variants[it].side <= ceiling }.ifEmpty { listOf(allowed.minBy { variants[it].side }) }
        val wanted = if (height == null || adapt) under else under.maxOf { variants[it].side }.let { best -> under.filter { variants[it].side == best } }
        // H.264 first, as everywhere: every phone decodes it in hardware, and the player won't switch between codecs.
        return wanted.filter { variants[it].avc }.ifEmpty { wanted }
    }

    /**
     * Indices of the audio to keep out of [languages] and [names]: the picked track ([trackId], "es-419.3"), else the
     * original. YouTube lists dubs alphabetically with none marked as the default, so the player would take any.
     */
    fun audio(languages: List<String?>, names: List<String>, trackId: String?): List<Int> {
        val all = languages.indices.toList()
        val original = all.filter { names[it].endsWith("original") }
        val language = trackId?.substringBefore('.')?.takeIf { it.isNotBlank() } ?: return original.ifEmpty { all }
        val same = all.filter { languages[it].equals(language, ignoreCase = true) }
        if (same.isEmpty()) return original.ifEmpty { all }
        // Track ids end in 4 for the original, 3 for a creator's dub, 10 for an automatic one.
        val kind = when (trackId.substringAfter('.', "")) { "4" -> "original"; "3" -> "dubbed"; "10" -> "dubbed-auto"; else -> null }
        return same.filter { kind != null && names[it].endsWith("- $kind") }.ifEmpty { same }
    }

    @OptIn(UnstableApi::class)
    fun keep(p: HlsMultivariantPlaylist, height: Int?, trackId: String?, adapt: Boolean = false): HlsMultivariantPlaylist {
        val kept = variants(
            p.variants.map { v ->
                val f = v.format
                Variant(
                    side = if (f.width > 0 && f.height > 0) minOf(f.width, f.height) else f.height,
                    fps = f.frameRate.takeIf { it > 0 }?.let { kotlin.math.round(it).toInt() } ?: 30,
                    avc = f.codecs?.startsWith("avc") == true,
                )
            },
            height, DecoderLimits::allows, adapt,
        )
        // The same sound comes in two groups, low and high; the best picture's is the high one.
        val group = kept.maxByOrNull { p.variants[it].format.bitrate }?.let { p.variants[it].audioGroupId }
        val audios = p.audios.indices.filter { group == null || p.audios[it].groupId == group }.ifEmpty { p.audios.indices.toList() }
        val wanted = trackId?.let { id -> Util.normalizeLanguageCode(id.substringBefore('.')) + "." + id.substringAfter('.', "") }
        val sound = audio(audios.map { p.audios[it].format.language }, audios.map { p.audios[it].name }, wanted).map { audios[it] }
        return p.copy(
            kept.map { StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_VARIANT, it) } +
                sound.map { StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_AUDIO, it) },
        )
    }
}

/** A queued video without links. Preserve an actual lookup failure so recovery can show it directly. */
internal class MissingLinks(cause: Throwable? = null) : FileNotFoundException("Unresolved queue item") {
    init { if (cause != null) initCause(cause) }
}

/**
 * A queued or restored video: its links are fetched when the player gets to it (it prepares the next video once the
 * current one is loaded), not when it's added. Every item used to be looked up first, so a restored queue of 52
 * kept its first video on the spinner for 76 s, and the burst of requests invited YouTube's bot check.
 */
@OptIn(UnstableApi::class)
internal class LinksLater(
    private val item: MediaItem,
    private val resolve: suspend (String) -> Unit,
    private val make: (MediaItem) -> MediaSource,
) : CompositeMediaSource<Unit>() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var child: MediaSource? = null
    private var failure: MissingLinks? = null

    override fun getMediaItem(): MediaItem = item

    override fun prepareSourceInternal(mediaTransferListener: TransferListener?) {
        super.prepareSourceInternal(mediaTransferListener)
        failure = null
        val player = Handler(checkNotNull(Looper.myLooper()))
        var mine: Job? = null
        mine = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val result = runCatching { resolve(item.mediaId) }
            player.post {
                if (job !== mine) return@post // released meanwhile
                result.onSuccess { make(item).let { child = it; prepareChildSource(Unit, it) } }
                    .onFailure {
                        AppLog.w("Skipii", "queued ${item.mediaId}: no links (${it.javaClass.simpleName})")
                        failure = MissingLinks(it)
                    }
            }
        }
        job = mine
        mine.start()
    }

    override fun maybeThrowSourceInfoRefreshError() {
        failure?.let { throw it }
        super.maybeThrowSourceInfoRefreshError()
    }

    override fun onChildSourceInfoRefreshed(childSourceId: Unit, mediaSource: MediaSource, newTimeline: Timeline) = refreshSourceInfo(newTimeline)

    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
        checkNotNull(child).createPeriod(id, allocator, startPositionUs)

    override fun releasePeriod(mediaPeriod: MediaPeriod) { child?.releasePeriod(mediaPeriod) }

    override fun releaseSourceInternal() {
        val old = job
        job = null
        old?.cancel()
        super.releaseSourceInternal()
        child = null
    }
}

/**
 * How much of what has been played stays in memory: [maxUs], less once the player holds more than [budget] bytes.
 * The player always loads 15 s ahead, and its back buffer is a fixed length of time, so at 2160p (~25 Mbps) three
 * minutes behind alone were ~560 MB: the heap (512 MB) was full 2–3 minutes in and the app crashed.
 */
internal class BackBufferTrim(private val budget: Long, private val maxUs: Long) {
    private var keepUs = maxUs

    /** Asked on every pass of the player's loop, with what it holds now. */
    fun keepUs(allocated: Long): Long {
        keepUs = when {
            // Loading ahead stops at the budget by itself and overshoots by a piece; past that, what's behind gives way.
            allocated > budget * 11 / 10 -> (keepUs * 4 / 5).coerceAtLeast(minOf(MIN_US, maxUs))
            allocated < budget * 9 / 10 -> (keepUs + STEP_US).coerceAtMost(maxUs)
            else -> keepUs
        }
        return keepUs
    }

    private companion object {
        const val MIN_US = 5_000_000L
        const val STEP_US = 250_000L
    }
}

/** [child] with its back buffer cut to what memory allows ([BackBufferTrim]); everything else passes through. */
@OptIn(UnstableApi::class)
internal class TrimmedSource(child: MediaSource, private val budget: Long, private val backBufferUs: Long) : WrappingMediaSource(child) {
    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
        TrimmedPeriod(super.createPeriod(id, allocator, startPositionUs), allocator, BackBufferTrim(budget, backBufferUs), backBufferUs)

    override fun releasePeriod(mediaPeriod: MediaPeriod) = super.releasePeriod((mediaPeriod as TrimmedPeriod).inner)
}

// Forwarded one by one: Kotlin's `by` skips Java default methods (setEndPositionUs).
@OptIn(UnstableApi::class)
private class TrimmedPeriod(
    val inner: MediaPeriod,
    private val allocator: Allocator,
    private val trim: BackBufferTrim,
    private val backBufferUs: Long,
) : MediaPeriod {
    override fun discardBuffer(positionUs: Long, toKeyframe: Boolean) {
        // The player asks for "everything before now − 3 min"; short of memory, more of it goes.
        val keep = trim.keepUs(allocator.totalBytesAllocated.toLong())
        inner.discardBuffer(positionUs + (backBufferUs - keep), toKeyframe)
    }

    override fun prepare(callback: MediaPeriod.Callback, positionUs: Long) = inner.prepare(
        object : MediaPeriod.Callback {
            override fun onPrepared(mediaPeriod: MediaPeriod) = callback.onPrepared(this@TrimmedPeriod)
            override fun onContinueLoadingRequested(source: MediaPeriod) = callback.onContinueLoadingRequested(this@TrimmedPeriod)
        },
        positionUs,
    )

    override fun maybeThrowPrepareError() = inner.maybeThrowPrepareError()
    override fun getTrackGroups(): TrackGroupArray = inner.trackGroups
    override fun getStreamKeys(trackSelections: MutableList<ExoTrackSelection>): MutableList<StreamKey> = inner.getStreamKeys(trackSelections)
    override fun selectTracks(
        selections: Array<out ExoTrackSelection?>,
        mayRetainStreamFlags: BooleanArray,
        streams: Array<SampleStream?>,
        streamResetFlags: BooleanArray,
        positionUs: Long,
    ): Long = inner.selectTracks(selections, mayRetainStreamFlags, streams, streamResetFlags, positionUs)
    override fun readDiscontinuity(): Long = inner.readDiscontinuity()
    override fun seekToUs(positionUs: Long): Long = inner.seekToUs(positionUs)
    override fun getAdjustedSeekPositionUs(positionUs: Long, seekParameters: SeekParameters): Long = inner.getAdjustedSeekPositionUs(positionUs, seekParameters)
    override fun getBufferedPositionUs(): Long = inner.bufferedPositionUs
    override fun getNextLoadPositionUs(): Long = inner.nextLoadPositionUs
    override fun continueLoading(loadingInfo: LoadingInfo): Boolean = inner.continueLoading(loadingInfo)
    override fun isLoading(): Boolean = inner.isLoading
    override fun reevaluateBuffer(positionUs: Long) = inner.reevaluateBuffer(positionUs)
    override fun setEndPositionUs(endPositionUs: Long): Long = inner.setEndPositionUs(endPositionUs)
}

/**
 * Lets the main player have a decoder the Shorts players hold: phones have few, and with none free the main player's
 * wouldn't start at any quality, 144p included (bug digest 2026-12-21, R64). [ShortsState] fills this in. Main thread.
 */
internal object DecoderSlots {
    /** Lets go of every Shorts player not on screen; true if there was one. */
    var release: () -> Boolean = { false }
}
