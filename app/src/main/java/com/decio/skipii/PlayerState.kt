package com.decio.skipii

import android.content.ComponentName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The UI's view of playback. Holds the MediaController plus everything the player
 * screens render, as snapshot state so only readers recompose.
 */
@Stable
class PlayerState(private val scope: CoroutineScope) {
    var controller by mutableStateOf<MediaController?>(null)
        internal set

    /** What's loaded (or loading). Null means nothing — no mini-player. */
    var current by mutableStateOf<VideoItem?>(null)
        private set
    var details by mutableStateOf<VideoDetails?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var failure by mutableStateOf<PlaybackFailure?>(null)
    val botCheck get() = failure == PlaybackFailure.Bot
    val offerYouTube get() = failure?.external == true

    var isPlaying by mutableStateOf(false)
        private set
    var playWhenReady by mutableStateOf(false)
        private set
    var canSkipPrevious by mutableStateOf(false)
        private set
    var canSkipNext by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var bufferedMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    /** The player's playback speed (see [PlaybackSpeed]). */
    var speed by mutableFloatStateOf(1f)
        private set

    // ── Live (Live.kt) ──
    /**
     * The open video is on air: [durationMs] is its rewind window, [positionMs] a spot in it. The details decide once
     * they're in (Neon: a stale LIVE card for a stream that has since ended stayed "live" for good); the card until then.
     */
    val isLive: Boolean get() = details?.live ?: (current?.live == true)
    /** How far behind the live edge the player is ([liveBehindMs] of the player); 0 when not live. */
    var liveBehindMs by mutableLongStateOf(0L)
        private set
    /** At (or within [LiveBehindMs] of) the live edge: +step is dimmed, no Go live. */
    val atLiveEdge: Boolean get() = liveBehindMs < LiveBehindMs
    /** When [positionMs] (or another spot) went out, epoch ms; 0 if unknown. */
    fun liveAiredAt(positionMs: Long): Long = controller?.takeIf { !engineOnOther(it) }?.liveAiredAtMs(positionMs) ?: 0L

    /** Back to the live edge, playing ([play] false: a scrub that landed there keeps play / pause as it was). */
    fun goLive(play: Boolean = true) {
        val player = controller ?: return
        if (engineOnOther(player)) return
        AppLog.i(TAG, "live: back to the edge from ${liveBehindMs / 1000}s behind")
        player.seekToDefaultPosition()
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (play) player.play()
        syncFromPlayer()
    }

    /**
     * What a live stream's bar and scrubber span: from the window's start to the live edge (not the window's end,
     * which lies the target offset past it — Neon: on a ~35 s window that put the edge at the bar's middle).
     */
    val seekSpanMs: Long get() = if (isLive) liveEdgeMs.coerceIn(1L, durationMs.coerceAtLeast(1L)) else durationMs

    /**
     * Where the live edge is in the window (the player's default position), read straight from the window (Neon:
     * position + behind broke once a pause outlasted a short window and the position pinned at 0).
     */
    var liveEdgeMs by mutableLongStateOf(0L)
        private set

    /**
     * Where the bars draw "now": a live stream at the live edge is drawn AT it (a few seconds behind is a quarter of a
     * short ~35 s window, and the line read as far behind while +step was dimmed and the dot red).
     */
    val shownPositionMs: Long get() = if (isLive && atLiveEdge) seekSpanMs else positionMs

    /** A scheduled stream or premiere waiting to begin: the page counts down ([waitForStart]). */
    var upcoming by mutableStateOf<Upcoming?>(null)
        private set

    /** Fullscreen shows the chat over the picture's right edge (the overlay's chat tile). */
    var fullscreenChat by mutableStateOf(false)

    /** The live chat (or its replay) of the open video, if it has one (LiveChat.kt). */
    val liveChat = LiveChatState(scope) { controller?.currentPosition ?: positionMs }

    init {
        // The service's stream recovery has no player event for its outcome: follow its state.
        scope.launch {
            snapshotFlow { StreamRecovery.recovering to StreamRecovery.failed }.collect { (_, failed) ->
                syncFromPlayer()
                if (failed != null && failed.first == current?.id) {
                    fail(failed.second)
                    isBuffering = false
                }
            }
        }
    }
    /**
     * The open video has shown the spinner for [StuckAfterMs] without starting or failing (GitHub #102: it can
     * sit there for good, no error). The player then offers a problem report (Diagnostics.kt).
     */
    var stuck by mutableStateOf(false)
        private set
    private var waitingSince = 0L
    /** How long the spinner has been up (0 = it isn't), for the report. */
    val stuckForMs: Long get() = if (waitingSince > 0L) android.os.SystemClock.elapsedRealtime() - waitingSince else 0L

    init {
        scope.launch {
            snapshotFlow { Triple(current?.id, isBuffering || (loading && details == null), error == null) }
                .collectLatest { (id, waiting, noError) ->
                    stuck = false
                    if (id == null || !waiting || !noError) { waitingSince = 0L; return@collectLatest }
                    waitingSince = android.os.SystemClock.elapsedRealtime()
                    delay(StuckAfterMs)
                    stuck = true
                    AppLog.w(
                        TAG,
                        "player: $id still on the spinner after ${StuckAfterMs / 1000} s (details ${if (details != null) "in" else "not yet"}, " +
                            "engine ${controller?.playbackState}, playWhenReady ${controller?.playWhenReady}, at ${positionMs / 1000}s, loaded to ${bufferedMs / 1000}s)",
                    )
                }
        }
    }

    var videoAspect by mutableFloatStateOf(16f / 9f)
        private set
    /** Set once real frames have reported their size; the stream's own numbers no longer apply. */
    private var aspectFromFrames = false

    /**
     * The portrait player's shape: the video's own, within [StageMinAspect]..[StageMaxAspect].
     * Audio only keeps it too (Derek, 2026-10-14), so switching never moves the page.
     */
    val stageAspect: Float get() = videoAspect.coerceIn(StageMinAspect, StageMaxAspect).coerceAtLeast(stageFloor)
    /**
     * The flattest the stage may be for the window, so it stays within [StageMaxHeightShare]
     * of its height (a short split-screen pane); set by the shell from the window's size.
     */
    var stageFloor by mutableFloatStateOf(StageMinAspect)
    var firstFrameRendered by mutableStateOf(false)
        private set
    /**
     * The shared video surface still holds the frame from when audio only began. Turning video
     * back on switches straight away, so the picture stays hidden (thumbnail + spinner) until
     * the renderer draws a fresh frame, instead of showing that frozen one. Starting in audio
     * only, the surface has no frame of this video yet either.
     */
    var videoStale by mutableStateOf(AudioOnly.enabled)
        private set
    /** Only once video is wanted again: going into audio only, the last frame stays as the audio stage fades over it. */
    val hidesStaleVideo: Boolean get() = videoStale && !AudioOnly.enabled
    /**
     * Whether the thumbnail is drawn OVER the picture. A SurfaceView (Android 13+, VideoSurface.kt) can't be faded
     * and shows black until it has a frame, so it's covered until this video's first frame (a restored, unprepared
     * video never has one) and until a moved surface has one again (an ended video never redraws), while the old
     * frame is stale, and for a sound-only download.
     */
    val coversPicture: Boolean get() = hidesStaleVideo || audioOnlyDownload ||
        (VideoViews.surfaceView && current != null && (!firstFrameRendered || !VideoFrames.surfaceHasFrame))

    /**
     * The open video plays from a sound-only download (Downloads.kt): no frame ever comes, so the picture stays
     * hidden over its thumbnail (the shared surface would keep the last video's frame), and there's no fullscreen
     * or picture-in-picture for it, as in audio only.
     */
    val audioOnlyDownload: Boolean get() = current?.id?.let { id -> Downloads.entry(id)?.let { it.ready && it.audioOnly } } == true
    /** What the decoder is really producing, e.g. "1920×1080 · H.264 · itag 299". */
    var playingFormat by mutableStateOf<String?>(null)
        private set
    /** Height of the frames actually decoded; the quality label shows this when known. */
    var decodedHeight by mutableStateOf<Int?>(null)
        private set

    var expanded by mutableStateOf(false)
    /** Fullscreen: requested (button, swipe up; upright for a vertical video) or entered (rotation). */
    var fullscreen by mutableStateOf(false)
    /** Which bottom sheet is open over the player, if any. */
    var sheet by mutableStateOf<PlayerSheet?>(null)

    val comments = CommentsState(scope).apply {
        // NewPipe only knows chapters typed into the description; YouTube's auto chapters come
        // from the watch page the comments load from.
        onChapters = { id, chapters ->
            val d = details
            if (d != null && d.item.id == id && d.chapters.isEmpty()) details = d.copy(chapters = chapters)
        }
        onSortFailed = { actionMessage = it }
        onLiveChat = { id, chat, watching -> liveChat.use(id, chat, watching) }
    }

    /** The open video's captions (Captions.kt). */
    val captions = CaptionsState(scope) { controller?.currentPosition ?: positionMs }

    // ── Signed-in account state for the open video (full sync) ──
    /** Like/subscribe state from the account; null while loading or signed out. */
    var accountState by mutableStateOf<VideoAccountState?>(null)
        private set
    private var originalLike = LikeStatus.None
    /** A short message after an account action fails (shown briefly over the player). */
    var actionMessage by mutableStateOf<String?>(null)
    /** An Undo offered with the message it belongs to (shown only while that message is). */
    var actionUndo by mutableStateOf<Pair<String, () -> Unit>?>(null)

    private var loadJob: Job? = null
    /** A video picked before the service connection finished; started on connect. */
    private var pendingStart: VideoItem? = null
    private var resumePaused = false

    // ── Queue ──
    // The player's playlist is always [current, ...queue]: opening a video swaps the
    // current item, auto-advancing drops the finished one. Items carry only an id across
    // the controller boundary, so the full VideoItems are remembered here.
    private val known = HashMap<String, VideoItem>()
    /** Videos after the current one, in play order. */
    var queue by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    /** The video ID for which the user cancelled the "Up Next" auto-advance countdown. */
    var upNextCancelledFor by mutableStateOf<String?>(null)
        private set

    /**
     * Autoplay (#92, the words beside More videos): with nothing queued, the first of More videos plays when this one
     * ends — one not watched yet when there is one, never a live, scheduled or short one.
     */
    val autoplayNext: VideoItem?
        get() {
            if (!Autoplay.on || queue.isNotEmpty() || isLive) return null
            val id = current?.id ?: return null
            val d = details?.takeIf { it.item.id == id } ?: return null
            val playable = d.related.filter { it.id != id && !it.live && !it.upcoming && (it.durationSec == 0L || it.durationSec > 60L) }
            return playable.firstOrNull { !WatchedStore.watched(it.id) } ?: playable.firstOrNull()
        }

    /** What plays after this one: the queue's first, else autoplay's pick. */
    val upNext: VideoItem? get() = queue.firstOrNull() ?: autoplayNext

    val upNextCountdown: UpNextCountdown?
        get() = upNextCountdown(
            positionMs = positionMs,
            durationMs = ChapterPlayback.range?.endMs ?: durationMs,
            // A live stream has no end to count down to (its window's end is the live edge).
            hasNext = upNext != null && !isLive && !ChapterPlayback.looping && (ChapterPlayback.range == null || queue.isNotEmpty()),
            isPlaying = isPlaying,
            cancelled = upNextCancelledFor != null && upNextCancelledFor == current?.id,
        )

    fun cancelUpNext() {
        upNextCancelledFor = current?.id
        UpNextHold.setHold(true)
    }

    fun open(item: VideoItem, expand: Boolean = true, startAtMs: Long? = null) {
        leaveShortsIfAside()
        if (expand) expanded = true
        if (current?.id == item.id && error == null) {
            if (startAtMs != null) {
                ChapterPlayback.clear()
                seekTo(startAtMs)
                if (controller?.playWhenReady == false) togglePlay()
            }
            return
        }
        known[item.id] = item
        startAt = startAtMs?.let { item.id to it }
        show(item, startPlayback = true)
    }

    /** A link's t= for the video being opened (IncomingLinks): wins over the resume position. */
    private var startAt: Pair<String, Long>? = null

    /**
     * Shows [item] as the current video: details, comments and account state load; with
     * [startPlayback] it also becomes the playing item (otherwise the player already moved
     * to it, e.g. the queue advanced).
     */
    private var openedAt = 0L
    /** A scheduled stream waitForStart just opened because YouTube's player said it had begun. */
    private var startedOpen: String? = null

    private fun show(item: VideoItem, startPlayback: Boolean) {
        openedAt = android.os.SystemClock.elapsedRealtime()
        AppLog.i("SkipiiTime", "open ${item.id}")
        if (startPlayback) {
            Net.prewarmMediaConnection()
            // The video that was playing stops now, not once this one's links are in: it played on under the new
            // video's spinner — and under its error when the links never came (bot check: two minutes in a
            // problem report, 2026-11-26), its own errors landing on the new video. Stopping also frees the
            // connection for this load. Its queue stays; startPlayback swaps the current slot.
            controller?.takeIf { it.currentMediaItem != null && it.currentMediaItem?.mediaId != item.id }?.let { player ->
                player.pause()
                player.stop()
                // The shared surface keeps the stopped video's last frame: hidden (this video's thumbnail shows) until
                // this one draws its own.
                videoStale = true
            }
        }
        pendingStart = null
        networkCameBack = false
        resumePaused = false
        retryOnNetwork = false
        upNextCancelledFor = null
        UpNextHold.setHold(false)
        current = item
        upcoming = null
        liveBehindMs = 0L
        liveChat.clearFor(item.id)
        details = null
        error = null
        failure = null
        firstFrameRendered = false
        videoAspect = 16f / 9f
        aspectFromFrames = false
        decodedHeight = null
        playingFormat = null
        loading = true
        sheet = null
        comments.clearFor(item.id)
        captions.clear()
        accountState = null
        loadAccountState(item.id)
        loadJob?.cancel()
        // Hasn't begun: nothing to extract yet (YouTube answers LIVE_STREAM_OFFLINE); count down to it instead.
        if (item.upcoming) { waitForStart(item); return }
        loadJob = scope.launch {
            runCatching { YouTube.details(item.id) }
                .onSuccess { d ->
                    AppLog.i("SkipiiTime", "details +${android.os.SystemClock.elapsedRealtime() - openedAt}ms")
                    details = d
                    startedOpen = null
                    // The card's live / scheduled marks give way to what the details say.
                    if (current?.id == d.item.id && (current?.live != d.live || current?.upcoming == true)) current = current?.copy(live = d.live, upcoming = false, startsAt = 0)
                    // The player takes the video's shape before its first frame arrives.
                    if (!aspectFromFrames) d.aspect?.let { videoAspect = it }
                    // Comments wait for the stream data: their request duplicates the video
                    // page fetch and only slowed down the critical path.
                    comments.load(item.id)
                    known[item.id] = d.item
                    // Opened from a bare id (a description link): the details fill in the title, channel, etc.
                    if (current?.id == d.item.id && current?.title.isNullOrBlank()) current = d.item
                    captions.useTracks(d.captions, d.item.id)
                    if (!d.playable) fail(NoPlayableStream(formatsOffered = true))
                    else if (startPlayback) startPlayback(d.item.copy(chapter = item.chapter))
                }
                .onFailure {
                    // Cancelled by the next open: this
                    // video's outcome no longer matters, and the new load owns the state.
                    if (it is CancellationException) throw it
                    // A link to a stream that hasn't begun (opened from a description, a notification, another app).
                    if (LiveSchedule.isOffline(it)) {
                        AppLog.i(TAG, "${item.id} hasn't begun; counting down to it")
                        // From waitForStart's "it has begun" (opened with startsAt cleared): ask again in 15 s, not at once.
                        waitForStart(item.copy(upcoming = true, live = false), firstDelayMs = if (startedOpen == item.id) 15_000L else 0L)
                        return@launch
                    }
                    AppLog.w(TAG, "details failed for ${item.id}", it)
                    fail(it)
                    // Comments wait for details; without this their spinner never stopped.
                    comments.load(item.id)
                }
            loading = false
            if (details != null && error == null) {
                YouTube.refreshDownload(item.id)?.let { fresh ->
                    details = fresh
                    captions.useTracks(fresh.captions, item.id)
                    if (Account.signedIn && accountState == null && current?.id == item.id) loadAccountState(item.id)
                }
            }
        }
    }

    /**
     * [item] hasn't begun: the page shows its countdown (Live.kt). YouTube's `player` is asked for its start time now,
     * then again a minute before it and every 15 s from then on; once it has begun it opens as usual and plays.
     */
    private fun waitForStart(item: VideoItem, firstDelayMs: Long = 0L) {
        current = item
        upcoming = Upcoming(item.id, item.startsAt)
        loading = false
        loadJob = scope.launch {
            // Back from an open that found it not begun after all (YouTube's player said it had): wait before asking
            // again, or the two would bounce off each other with no pause (Neon).
            if (firstDelayMs > 0) delay(firstDelayMs)
            while (isActive && current?.id == item.id) {
                val status = try { LiveSchedule.status(item.id) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    AppLog.w(TAG, "live: couldn't ask about ${item.id} (${e.javaClass.simpleName})")
                    null
                }
                if (current?.id != item.id) return@launch
                when (status) {
                    is LiveStatus.Scheduled -> {
                        if (status.startsAt > 0) upcoming = Upcoming(item.id, status.startsAt)
                        // Opened from a bare id: the answer fills in the page.
                        if (current?.title.isNullOrBlank() && status.title.isNotBlank()) current = item.copy(
                            title = status.title, channel = status.channel,
                            channelUrl = item.channelUrl ?: status.channelId?.let { "https://www.youtube.com/channel/$it" },
                            thumbnail = item.thumbnail ?: "https://i.ytimg.com/vi/${item.id}/hqdefault.jpg",
                        ).also { known[it.id] = it }
                    }
                    LiveStatus.Started -> {
                        AppLog.i(TAG, "live: ${item.id} has begun; opening it")
                        StreamCache.invalidate(item.id)
                        startedOpen = item.id
                        // Its details decide whether it's live or already a video ([isLive]).
                        show((current ?: item).copy(upcoming = false, startsAt = 0), startPlayback = true)
                        return@launch
                    }
                    LiveStatus.Gone -> {
                        upcoming = null
                        error = str(R.string.player_error_unavailable)
                        return@launch
                    }
                    null -> Unit
                }
                val until = (upcoming?.startsAt ?: 0L) * 1000 - System.currentTimeMillis()
                delay(if (until > 2 * 60_000L) (until - 60_000L).coerceAtMost(10 * 60_000L) else 15_000L)
            }
        }
    }

    private var accountStateJob: Job? = null
    private var accountStateFor: String? = null

    private fun loadAccountState(id: String) {
        if (!Account.signedIn) return
        if (accountStateJob?.isActive == true && accountStateFor == id) return
        accountStateJob?.cancel()
        accountStateFor = id
        accountStateJob = scope.launch {
            suspend fun fetch() = runCatching { InnerTube.videoState(id) }
            val first = fetch()
            val result = if (first.isFailure) {
                val err = first.exceptionOrNull()
                if (err is CancellationException) throw err
                AppLog.w(TAG, "account state for $id", err)
                if (current?.id == id && Downloads.online) {
                    delay(1_500)
                    fetch().onFailure { retryErr ->
                        if (retryErr is CancellationException) throw retryErr
                        AppLog.w(TAG, "account state retry for $id", retryErr)
                    }
                } else first
            } else first
            result.onSuccess { if (current?.id == id) { accountState = it; originalLike = it.like } }
        }
    }

    fun toggleQueuedChapter(video: VideoItem, part: ChapterRange) {
        val index = queue.indexOfFirst { it.id == video.id && it.chapter?.startMs == part.startMs }
        if (index >= 0) removeQueued(index) else addToQueue(video.copy(chapter = part))
    }

    private fun mediaItemFor(item: VideoItem) = MediaItem.Builder()
        .setMediaId(item.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(item.title)
                .setExtras(item.chapter?.extras())
                // MediaMetadata equality ignores extras. Keep adjacent sections distinct for controllers.
                .setSubtitle(item.chapter?.let { "${formatDuration(it.startMs)} · ${it.title}" })
                .setArtist(item.channel)
                .setArtworkUri(item.thumbnail?.toUri())
                .apply { if (item.durationSec > 0) setDurationMs(item.durationSec * 1000L) }
                .build(),
        )
        .build()

    private fun startPlayback(item: VideoItem) {
        val player = controller ?: run { pendingStart = item; return }
        // Pick up where this video was left off (ResumeStore; written by the service).
        val linked = startAt?.takeIf { it.first == item.id }?.second
        startAt = null
        // A live stream opens at the live edge (its default position).
        replaceCurrent(player, item, positionMs = linked ?: item.chapter?.startMs ?: if (item.live) C.TIME_UNSET else ResumeStore.startPosition(item))
        pendingList?.takeIf { it.first == item.id }?.let { (_, rest) ->
            pendingList = null
            clearQueue()
            rest.forEach { known[it.id] = it }
            player.addMediaItems(rest.map(::mediaItemFor))
        }
        if (resumePaused) player.pause()
        else if (!wantBackground || !BackgroundPlay.shouldPauseOffScreen()) player.play()
        resumePaused = false
    }

    /** Play all / Shuffle's videos after the first, queued once the first is in the current slot. */
    private var pendingList: Pair<String, List<VideoItem>>? = null

    /**
     * A whole list (a playlist's Play all / Shuffle, GitHub #81): the first plays now, the rest
     * becomes the queue, replacing what was queued.
     */
    fun playAll(items: List<VideoItem>, shuffle: Boolean = false) {
        leaveShortsIfAside()
        val list = (if (shuffle) items.shuffled() else items).distinctBy { it.id }
        val first = list.firstOrNull() ?: return
        pendingList = first.id to list.drop(1)
        if (current?.id == first.id && error == null) {
            // Already the current video: open() wouldn't restart it, so queue the rest here.
            expanded = true
            controller?.let { player ->
                pendingList = null
                clearQueue()
                list.drop(1).forEach { known[it.id] = it }
                player.addMediaItems(list.drop(1).map(::mediaItemFor))
                player.seekTo(player.currentMediaItemIndex, 0L)
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
            return
        }
        // Something in the player already: queue the rest now, behind it, so they're there (and Next works) even if the
        // first one fails to load; opening it then swaps the current slot and keeps the queue. An empty player has no
        // slot to queue behind, so the rest waits for the first to start (startPlayback).
        controller?.takeIf { it.mediaItemCount > 0 }?.let { player ->
            pendingList = null
            clearQueue()
            list.drop(1).forEach { known[it.id] = it }
            player.addMediaItems(list.drop(1).map(::mediaItemFor))
        }
        open(first)
    }

    /**
     * Puts [item] in the current slot, keeping the queue behind it: insert after, jump to
     * it, drop the old one. (setMediaItem would wipe the queue; replaceMediaItem with the
     * same id would keep the old media source, so a quality change wouldn't apply.)
     */
    private fun replaceCurrent(player: MediaController, item: VideoItem, positionMs: Long) {
        if (player.mediaItemCount == 0) {
            player.setMediaItem(mediaItemFor(item), positionMs)
        } else {
            // The controller reports the transition synchronously inside seekTo; the flag
            // stops onPlayerMovedTo from trimming while this swap is half done.
            swapping = true
            try {
                val index = player.currentMediaItemIndex
                player.addMediaItem(index + 1, mediaItemFor(item))
                player.seekTo(index + 1, positionMs)
                player.removeMediaItem(index)
            } finally {
                swapping = false
            }
        }
        player.prepare()
    }

    /** Plays right after the current video. Nothing playing: starts it in the mini-player. */
    fun playNext(item: VideoItem) {
        // A scheduled stream has nothing to play yet: its card offers Notify me instead (Live.kt).
        if (item.upcoming) return
        val player = controller ?: return
        known[item.id] = item
        if (current == null || player.mediaItemCount == 0) { open(item, expand = false); return }
        player.addMediaItem(player.currentMediaItemIndex + 1, mediaItemFor(item))
        actionMessage = str(R.string.player_playing_next)
        continueIfEnded(player)
    }

    /** Queued after the current video already finished: carry on into it, as YouTube does. */
    private fun continueIfEnded(player: MediaController) {
        if (player.playbackState == Player.STATE_ENDED && player.currentMediaItemIndex + 1 < player.mediaItemCount) {
            player.seekTo(player.currentMediaItemIndex + 1, 0L)
            player.play()
        }
    }

    fun addToQueue(item: VideoItem) {
        // A scheduled stream has nothing to play yet: its card offers Notify me instead (Live.kt).
        if (item.upcoming) return
        val player = controller ?: return
        known[item.id] = item
        if (current == null || player.mediaItemCount == 0) { open(item, expand = false); return }
        player.addMediaItem(mediaItemFor(item))
        actionMessage = str(R.string.player_added_to_queue)
        continueIfEnded(player)
    }

    /** The bar's Next and Up next's play-now: the queue's first video, else autoplay's pick. */
    fun playNextUp() {
        if (queue.isNotEmpty()) playFromQueue(0) else autoplayNext?.let { open(it, expand = false) }
    }

    /** The video ended with nothing queued: autoplay's pick, unless its countdown was cancelled. */
    private fun autoplayAtEnd(player: Player) {
        if (player.playbackState != Player.STATE_ENDED || player.currentMediaItemIndex + 1 < player.mediaItemCount) return
        if (upNextCancelledFor != null && upNextCancelledFor == current?.id) return
        val next = autoplayNext ?: return
        AppLog.i(TAG, "autoplay: ${current?.id} ended, playing ${next.id}")
        open(next, expand = false)
    }

    /** Index of the chapter playing now (0 with none). */
    fun currentChapterIndex(): Int =
        details?.chapters.orEmpty().indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)

    /** The chapter playing at [ms], or null when the video has none. */
    fun chapterAt(ms: Long): String? =
        details?.chapters?.lastOrNull { it.startMs <= ms }?.title?.takeIf { it.isNotBlank() }

    /** [index] into [queue]. */
    fun playFromQueue(index: Int) {
        val player = controller ?: return
        upNextCancelledFor = null
        UpNextHold.setHold(false)
        player.seekTo(player.currentMediaItemIndex + 1 + index, queue.getOrNull(index)?.chapter?.startMs ?: 0L)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    /** Moves queued item at [from] to [to] (0-based indices into [queue]). */
    fun moveInQueue(from: Int, to: Int) {
        val player = controller ?: return
        val next = reorderList(queue, from, to) ?: return
        queue = next
        val base = player.currentMediaItemIndex + 1
        if (base + from < player.mediaItemCount && base + to < player.mediaItemCount) {
            player.moveMediaItem(base + from, base + to)
        }
    }

    fun removeFromQueue(index: Int) {
        val player = controller ?: return
        player.removeMediaItem(player.currentMediaItemIndex + 1 + index)
    }

    /** The long-press menu on a video already queued (#49): up to next, with the same note as Play next. */
    fun moveToNext(index: Int) {
        moveInQueue(index, 0)
        actionMessage = str(R.string.player_playing_next)
    }

    /** The long-press menu's Remove from queue, with Undo putting it back in the same place. */
    fun removeQueued(index: Int) {
        val item = queue.getOrNull(index) ?: return
        removeFromQueue(index)
        val message = str(R.string.player_removed_from_queue)
        actionMessage = message
        actionUndo = message to {
            controller?.let { p ->
                known[item.id] = item
                p.addMediaItem((p.currentMediaItemIndex + 1 + index).coerceAtMost(p.mediaItemCount), mediaItemFor(item))
            }
        }
    }

    fun clearQueue() {
        val player = controller ?: return
        val from = player.currentMediaItemIndex + 1
        if (from < player.mediaItemCount) player.removeMediaItems(from, player.mediaItemCount)
    }

    private fun rebuildQueue() {
        val player = controller ?: return
        val from = player.currentMediaItemIndex + 1
        queue = (from until player.mediaItemCount).map { i -> itemFor(player.getMediaItemAt(i)) }
        // "Download my queue" (Downloads.kt): what's queued downloads by itself on Wi-Fi.
        Downloads.syncQueue(queue)
    }

    private fun itemFor(media: MediaItem): VideoItem =
        baseItem(media).copy(chapter = ChapterRange.read(media))

    private fun baseItem(media: MediaItem): VideoItem = known[media.mediaId] ?: VideoItem(
        id = media.mediaId,
        title = media.mediaMetadata.title?.toString().orEmpty(),
        channel = media.mediaMetadata.artist?.toString().orEmpty(),
        channelUrl = null,
        thumbnail = media.mediaMetadata.artworkUri?.toString(),
        avatar = null,
        durationSec = (media.mediaMetadata.durationMs ?: 0L) / 1000L,
        views = -1,
        uploaded = null,
    ).also { known[media.mediaId] = it }

    /** The player moved on by itself (queue advanced, notification "next"): follow it. */
    private var swapping = false

    private fun onPlayerMovedTo(media: MediaItem) {
        val player = controller ?: return
        if (swapping || media.mediaId.isBlank()) return
        // Keep the playlist as [current, ...queue]: finished items fall off the front.
        if (player.currentMediaItemIndex > 0) player.removeMediaItems(0, player.currentMediaItemIndex)
        if (media.mediaId != current?.id) show(baseItem(media).copy(chapter = null), startPlayback = false)
    }

    // ── SponsorBlock (segments fetched by the service; read here for the UI) ──
    val segments: List<SponsorBlock.Segment>
        get() = current?.id?.let { SponsorBlock.forUi[it] }.orEmpty()

    /** The "Ask" segment playback is inside right now, if any — drives the Skip pill. */
    val askSegment: SponsorBlock.Segment?
        get() = if (!SponsorBlock.enabled) null else segments.firstOrNull {
            it.action == SponsorBlock.Action.Button && positionMs in it.startMs until it.endMs - 500
        }

    fun skipSegment(segment: SponsorBlock.Segment) = seekTo(segment.endMs)

    fun undoSkip(skip: SponsorBlock.Skip) {
        if (skip.videoId == current?.id) seekTo(skip.segment.startMs)
        SponsorBlock.lastSkip = null
    }

    /** After sign-in or sign-out: reload (or drop) the open video's account state. */
    fun refreshAccountState() {
        val item = current ?: return
        accountState = null
        if (!Account.signedIn) return
        scope.launch {
            runCatching { InnerTube.videoState(item.id) }
                .onSuccess { if (current?.id == item.id) { accountState = it; originalLike = it.like } }
                .onFailure { AppLog.w(TAG, "account state for ${item.id}", it) }
        }
    }

    /** Like count adjusted for the user's own change since the video opened. */
    val displayLikes: Long
        get() {
            val base = details?.likes ?: return -1
            val now = accountState?.like ?: return base
            return base + when {
                now == LikeStatus.Like && originalLike != LikeStatus.Like -> 1
                now != LikeStatus.Like && originalLike == LikeStatus.Like -> -1
                else -> 0
            }
        }

    fun setLike(target: LikeStatus) {
        val id = current?.id ?: return
        val before = accountState ?: return
        val next = if (before.like == target) LikeStatus.None else target
        accountState = before.copy(like = next)
        scope.launch {
            runCatching { InnerTube.setLike(id, next) }
                .onFailure { accountState = before; actionMessage = str(R.string.player_like_failed) }
        }
    }

    fun toggleSubscribe() {
        val before = accountState ?: return
        val channelId = before.channelId
            ?: details?.item?.channelUrl?.substringAfter("/channel/", "")?.takeIf { it.startsWith("UC") }
            ?: return
        val subscribe = before.subscribed != true
        accountState = before.copy(subscribed = subscribe, channelId = channelId)
        scope.launch {
            runCatching { InnerTube.setSubscribed(channelId, subscribe) }
                .onSuccess { if (!subscribe) Bells.forget(channelId) }
                .onFailure { accountState = before; actionMessage = str(R.string.player_subscribe_failed) }
        }
    }

    /** Long-press Save. Runs here, not in the sheet: closing the sheet would cancel its scope mid-request. */
    fun saveToWatchLater(video: VideoItem) {
        scope.launch {
            runCatching { InnerTube.setInWatchLater(video.id, true) }
                .onSuccess { actionMessage = str(R.string.player_saved_watch_later) }
                .onFailure { actionMessage = str(R.string.player_watch_later_failed); AppLog.w(TAG, "watch later ${video.id}", it) }
        }
    }

    /** "Not interested" on a card (#16): it leaves the feeds now, and YouTube learns from it. */
    fun notInterested(video: VideoItem) = sendFeedback(video, video.feedback?.notInterested, channel = false)

    /** "Don't recommend channel" (#16): every card of that channel leaves the feeds. */
    fun dontRecommendChannel(video: VideoItem) = sendFeedback(video, video.feedback?.dontRecommend, channel = true)

    private fun sendFeedback(video: VideoItem, token: String?, channel: Boolean) {
        token ?: return
        Dismissed.hide(video, channel)
        scope.launch {
            runCatching { InnerTube.sendFeedback(token) }
                .onSuccess { actionMessage = str(if (channel) R.string.player_channel_not_recommended else R.string.player_not_interested_done) }
                .onFailure {
                    Dismissed.restore(video, channel)
                    actionMessage = str(R.string.player_feedback_failed)
                    AppLog.w(TAG, "feedback for ${video.id} (channel: $channel)", it)
                }
        }
    }

    // ── Save to playlist (GitHub issue #12) ──
    /** The video the "Save to playlist" sheet is open for; null = closed. */
    /** The video the Download sheet is open for (the action row's Download, a card's long-press); null = closed. */
    var downloadTarget by mutableStateOf<VideoItem?>(null)

    var playlistTarget by mutableStateOf<VideoItem?>(null)
        private set
    /** Its playlists (Watch later first); null while loading. */
    var playlistChoices by mutableStateOf<List<PlaylistChoice>?>(null)
        private set
    var playlistError by mutableStateOf<String?>(null)
        private set
    private var choicesJob: Job? = null

    fun openPlaylists(video: VideoItem) {
        playlistTarget = video
        playlistChoices = null
        playlistError = null
        choicesJob?.cancel()
        choicesJob = scope.launch {
            runCatching { InnerTube.saveChoices(video.id) }
                .onSuccess { choices -> if (playlistTarget?.id == video.id) playlistChoices = choices }
                .onFailure {
                    if (it is CancellationException) throw it
                    AppLog.w(TAG, "playlists for ${video.id}", it)
                    if (playlistTarget?.id == video.id) playlistError = YouTube.friendlyError(it)
                }
        }
    }

    fun closePlaylists() {
        choicesJob?.cancel()
        playlistTarget = null
    }

    /** Runs here, not in the sheet: closing the sheet mid-request would cancel it. */
    fun setInPlaylist(video: VideoItem, choice: PlaylistChoice, add: Boolean) {
        fun mark(value: Boolean?) {
            playlistChoices = playlistChoices?.map { if (it.id == choice.id) it.copy(contains = value) else it }
        }
        mark(add)
        scope.launch {
            runCatching { InnerTube.setInPlaylist(choice.id, video.id, add) }
                .onSuccess { actionMessage = if (add) str(R.string.player_saved_to, choice.title) else str(R.string.player_removed_from, choice.title) }
                .onFailure {
                    mark(choice.contains)
                    actionMessage = str(R.string.player_playlist_update_failed, choice.title)
                    AppLog.w(TAG, "playlist ${choice.id} ${video.id}", it)
                }
        }
    }

    fun createPlaylist(video: VideoItem, title: String, privacy: String) {
        scope.launch {
            runCatching { InnerTube.createPlaylist(title, privacy, video.id) }
                .onSuccess { id ->
                    val made = PlaylistChoice(id, title, contains = true, privacy = privacy)
                    playlistChoices = playlistChoices?.let { list ->
                        val wl = list.takeWhile { it.id == "WL" }
                        wl + made + list.drop(wl.size)
                    }
                    actionMessage = str(R.string.player_saved_to, title)
                }
                .onFailure { actionMessage = str(R.string.player_create_playlist_failed); AppLog.w(TAG, "create playlist", it) }
        }
    }

    /**
     * Switches quality (null = Auto). The media source is rebuilt from the cached stream
     * info at the same position, keeping play/pause as it was.
     */
    fun setQuality(height: Int?) {
        // A downloaded video plays its one kept stream: nothing to switch, and the everyday pick stays as it was.
        if (current?.id?.let(Downloads::isReady) == true) return
        QualityPreference.set(height)
        val player = controller ?: return
        val item = details?.item ?: current ?: return
        // Live: back at the edge, or the same moment of the stream (the rebuilt window is a new one).
        val live = isLive
        val aired = if (live && !atLiveEdge) liveAiredAt(player.currentPosition) else 0L
        val position = if (live) C.TIME_UNSET else player.currentPosition
        val playWhenReady = player.playWhenReady
        val stale = player.windowUidAt(player.currentMediaItemIndex)
        replaceCurrent(player, item, position)
        if (live && aired > 0L) player.reopenLiveAt(player.currentMediaItemIndex, aired, item.id, stale)
        player.playWhenReady = playWhenReady
        val info = StreamCache.get(item.id) ?: return
        details = details?.copy(quality = StreamSelection.pick(info, item.id).playedHeight?.let { "${it}p" })
    }

    /** Distinct audio tracks for the open video (empty when the video has only one). */
    val audioTracks: List<AudioTrack> get() = details?.audioTracks.orEmpty()

    /** The audio track currently playing (null when the video has only one track). */
    val activeAudioTrack: AudioTrack?
        get() {
            val d = details ?: return null
            if (d.audioTracks.size <= 1) return null
            return d.audioTracks.firstOrNull { it.id == d.audioTrackId } ?: d.audioTracks.firstOrNull { it.isOriginal }
        }

    /** True when the open multi-audio video is playing a dubbed / non-original track. */
    val isDubbedAudio: Boolean get() = activeAudioTrack?.let { !it.isOriginal } == true

    /**
     * Switches audio track for the current video, keeping the exact position, play/pause state,
     * and queue intact. Only affects this video unless Settings › Playback is set to "Last picked".
     */
    fun setAudioTrack(track: AudioTrack) {
        val item = details?.item ?: current ?: return
        val before = details?.audioTrackId
        AudioTrackPreference.setForVideo(item.id, track)
        details = details?.copy(audioTrackId = track.id)
        if (before == track.id) return
        val player = controller ?: return
        val position = player.currentPosition
        val playWhenReady = player.playWhenReady
        replaceCurrent(player, item, position)
        player.playWhenReady = playWhenReady
    }

    /** Called when the Settings › Playback audio default changes: applies immediately to the open video if it changed. */
    fun refreshAudioTrackForSetting() {
        val d = details ?: return
        if (d.audioTracks.size <= 1) return
        val item = d.item
        val nextId = AudioTrackPreference.resolveTrackId(d.audioTracks)
        if (nextId == null || nextId == d.audioTrackId) return
        details = d.copy(audioTrackId = nextId)
        val player = controller ?: return
        val position = player.currentPosition
        val playWhenReady = player.playWhenReady
        replaceCurrent(player, item, position)
        player.playWhenReady = playWhenReady
    }

    private fun fail(t: Throwable) {
        val reason = playbackFailure(t)
        if (reason.needsConfirmation) current?.let { SavedSession.rememberConfirmation(it.id, reason) }
        failure = reason
        error = str(reason.message)
        retryOnNetwork = reason.reconnect
    }

    /** Only retry transport failures when connectivity returns. */
    private var retryOnNetwork = false

    init {
        scope.launch {
            Net.networkUps.drop(1).collectLatest {
                // A network that just came up often can't look names up for a moment yet.
                delay(NetworkSettleMs)
                retryAfterNetwork()
            }
        }
    }

    /** A network came up while off screen or on Shorts: the retry waits for the screen (it would start playing). */
    private var networkCameBack = false

    private fun retryAfterNetwork() {
        val item = current ?: return
        if (Account.signedIn && accountState == null) loadAccountState(item.id)
        if (error == null || !retryOnNetwork) return
        if (wantBackground || wantAside) { networkCameBack = true; return }
        networkCameBack = false
        AppLog.i(TAG, "network back: trying ${item.id} again")
        val paused = controller?.let { it.currentMediaItem?.mediaId == item.id && !it.playWhenReady } == true
        retry(expand = false)
        resumePaused = paused
    }

    /** Fresh links too: the cached ones may be exactly what YouTube refused. */
    fun retry(expand: Boolean = true) = current?.let { item ->
        StreamCache.retryByUser(item.id)
        val resumeAt = controller?.takeIf { !isLive && it.currentMediaItem?.mediaId == item.id }
            ?.currentPosition?.takeIf { it > 0 } ?: startAt?.takeIf { it.first == item.id }?.second
        current = null
        open(item, expand = expand, startAtMs = resumeAt)
    }

    /**
     * The video in YouTube's own app (or the browser), from where it stopped: the way out when
     * YouTube's bot check refuses Skipii's requests ([botCheck]).
     */
    fun openInYouTube(context: android.content.Context) {
        val item = current ?: return
        val seconds = (startAt?.takeIf { it.first == item.id }?.second
            ?: controller?.takeIf { it.currentMediaItem?.mediaId == item.id }?.currentPosition
            ?: ResumeStore.startPosition(item)).coerceAtLeast(0L) / 1000
        val url = YouTube.watchUrl(item.id) + if (seconds > 0) "&t=${seconds}s" else ""
        if (!YouTubeLinks.openExternally(context, url)) {
            actionMessage = str(R.string.settings_no_app)
        }
    }

    fun pause() {
        controller?.pause() ?: PlaybackService.pauseNow()
    }

    fun togglePlay() {
        val player = controller ?: return
        if (error != null) { retry(expand = false); return }
        // Play under a video that hasn't loaded would resume the previous one: try this one again if it failed.
        if (engineOnOther(player)) return
        if (player.isPlaying) player.pause() else {
            val atEnd = player.playbackState == Player.STATE_ENDED ||
                (upNextCancelledFor == current?.id && durationMs > 0L && positionMs >= durationMs - 600L)
            if (atEnd) {
                upNextCancelledFor = null
                UpNextHold.setHold(false)
                player.seekTo(0)
            }
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    /** Seeks by [deltaMs], clamped to the video; returns how far it actually moved. */
    fun seekBy(deltaMs: Long): Long {
        val player = controller ?: return 0L
        val from = player.currentPosition
        // Live: forward past the edge is the edge.
        if (isLive && deltaMs > 0 && liveBehindMs <= deltaMs + 2_000L) { goLive(); return positionMs - from }
        seekTo(from + deltaMs)
        return positionMs - from
    }

    fun seekTo(ms: Long) {
        val player = controller ?: return
        if (engineOnOther(player)) return
        // Live: a seek forward to (or past) the edge is Go live: the player's own default position, not the window's very
        // end. Never a seek back (Neon: −5 s at the edge came out as Go live), and play / pause stays as it was.
        if (isLive && ms > positionMs && liveEdgeMs > 0 && ms >= liveEdgeMs - LiveBehindMs / 2) { goLive(play = false); return }
        val max = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val to = ms.coerceIn(0L, max)
        ChapterPlayback.range?.let { if (to !in it.startMs until it.endMs) ChapterPlayback.clear() }
        // A restored, not-yet-prepared item isn't known to be seekable, so Media3 drops a plain
        // seek (scrubs and chapter taps did nothing until play); seeking to the item itself is allowed.
        if (player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) player.seekTo(to)
        else player.seekTo(player.currentMediaItemIndex, to)
        positionMs = player.currentPosition
    }

    /** The ruler is moving: play at [value] now (remembering waits for [commitSpeed]). */
    fun previewSpeed(value: Float) {
        val player = controller ?: return
        val s = PlaybackSpeed.snap(value)
        if (player.playbackParameters.speed != s) player.setPlaybackSpeed(s)
        speed = s
    }

    /**
     * The ruler has landed on [value]. While remembering, it becomes the remembered speed —
     * unless it is 1× coming from another speed, which ends remembering (Derek: "until the
     * user resets it back to 1×").
     */
    fun commitSpeed(value: Float) {
        previewSpeed(value)
        val s = PlaybackSpeed.snap(value)
        if (!PlaybackSpeed.remember) return
        if (PlaybackSpeed.isNormal(s) && !PlaybackSpeed.isNormal(PlaybackSpeed.saved)) PlaybackSpeed.setRemember(false, 1f)
        else PlaybackSpeed.save(s)
    }

    fun toggleRememberSpeed() = PlaybackSpeed.setRemember(!PlaybackSpeed.remember, speed)

    /** A pinch in fullscreen, for one video: its id and whether it fills the screen. */
    private var zoomFor by mutableStateOf<Pair<String, Boolean>?>(null)

    /** Whether the current video fills the screen in fullscreen: its own pinch, else [FullscreenZoom.fill]. */
    val zoomedToFill: Boolean
        get() = zoomFor?.takeIf { it.first == current?.id }?.second ?: FullscreenZoom.fill

    /** A pinch out ([fill]) or in: for this video only; the next one starts from the setting again. */
    fun setZoomedToFill(fill: Boolean) {
        zoomFor = current?.id?.let { it to fill }
    }

    /** The setting changed: it wins over a pinch made before, the playing video's too. */
    fun setZoomFillSetting(on: Boolean) {
        FullscreenZoom.set(on)
        zoomFor = null
    }

    /** A finger is held on the video's right side (GitHub #11/#26/#32/#36): playing at [PlaybackSpeed.HOLD]. */
    var holdingFast by mutableStateOf(false)
        private set
    private var heldFrom: HeldSpeed? = null
    private class HeldSpeed(val videoId: String?, val speed: Float, val wasPlaying: Boolean)

    /** Starts the hold: [PlaybackSpeed.HOLD], playing (a paused video plays while held). Never saved or remembered. */
    fun startFastHold(): Boolean {
        val player = controller ?: return false
        if (holdingFast || player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) return false
        // At the live edge there's nothing ahead to play at 2× (the service would drop it back to 1× at once).
        if (isLive && atLiveEdge) return false
        heldFrom = HeldSpeed(current?.id, player.playbackParameters.speed, player.playWhenReady)
        player.setPlaybackSpeed(PlaybackSpeed.HOLD)
        if (!player.playWhenReady) player.play()
        holdingFast = true
        return true
    }

    /** Let go: the speed it had (and paused again if it was). */
    fun endFastHold() {
        val from = heldFrom ?: return
        heldFrom = null
        holdingFast = false
        val player = controller ?: return
        // The next video started mid-hold: SpeedKeeper already gave it its own speed.
        if (from.videoId != current?.id) return
        player.setPlaybackSpeed(from.speed)
        if (!from.wasPlaying) player.pause()
    }

    /** Audio only for the whole app: the video track goes off (or back on) right away. */
    fun setAudioOnly(on: Boolean) {
        AudioOnly.set(on)
        if (on) videoStale = true
        applyVideoTrack()
    }

    /**
     * App left the screen: stop fetching video and keep only audio (saves data and battery);
     * back on screen, video resumes. Done through the player's track selection, so the
     * video stream simply stops loading.
     */
    fun setBackground(background: Boolean) {
        wantBackground = background
        applyVideoTrack()
        if (!background && networkCameBack) retryAfterNetwork()
    }

    /**
     * What the screen wants, remembered even before the player connection exists. The
     * service keeps its track settings across screens, so a rebuilt screen (dark-mode switch,
     * process trim) that came back while disconnected left video off for good; the state is
     * now applied on every connect too.
     */
    private var wantBackground = false

    /** Leaves the Shorts tab when the main player starts a video from a channel/playlist opened over Shorts. */
    var onLeaveShorts: (() -> Unit)? = null

    private fun leaveShortsIfAside() {
        if (!wantAside) return
        setVideoAside(false)
        onLeaveShorts?.invoke()
    }

    /**
     * The Shorts tab is open: the paused video gives its decoder back (Shorts keeps four of
     * its own; with this one too the fourth failed to start on the emulator, 2026-10-28).
     */
    fun setVideoAside(aside: Boolean) {
        wantAside = aside
        applyVideoTrack()
        if (!aside && networkCameBack) retryAfterNetwork()
    }

    private var wantAside = false

    /** Video is off in the background, while Shorts is open and whenever audio only is on. */
    private fun applyVideoTrack() {
        val off = wantBackground || wantAside || AudioOnly.enabled
        val player = controller ?: return
        if (player.trackSelectionParameters.disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_VIDEO) == off) return
        AppLog.i(TAG, if (off) "video off (${if (AudioOnly.enabled) "audio only" else if (wantAside) "Shorts" else "background"})" else "video on")
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, off)
            .build()
    }

    fun close() {
        pendingStart = null
        loadJob?.cancel()
        controller?.run { stop(); clearMediaItems() }
        queue = emptyList()
        upNextCancelledFor = null
        UpNextHold.setHold(false)
        expanded = false
        fullscreen = false
        sheet = null
        current = null
        details = null
        upcoming = null
        liveBehindMs = 0L
        liveChat.clearFor(null)
        captions.clear()
        error = null
        failure = null
        loading = false
    }

    /**
     * Called once the MediaController connects. Starts anything picked while connecting,
     * and if the service was already playing (app reopened mid-video), rebuilds the
     * mini-player from the session's current item.
     */
    internal fun onConnected() {
        syncFromPlayer()
        applyVideoTrack()
        controller?.videoSize?.let(::takeVideoSize)
        pendingStart?.let { pendingStart = null; startPlayback(it); return }
        val player = controller ?: return
        if (player.mediaItemCount == 0 && current == null) { restoreSession(player); return }
        rebuildQueue()
        val playing = player.currentMediaItem ?: return
        if (current != null || playing.mediaId.isBlank()) return
        val meta = playing.mediaMetadata
        val item = VideoItem(
            id = playing.mediaId,
            title = meta.title?.toString().orEmpty(),
            channel = meta.artist?.toString().orEmpty(),
            channelUrl = null,
            thumbnail = meta.artworkUri?.toString(),
            avatar = null,
            durationSec = if (player.isCurrentMediaItemLive) 0L else player.duration.takeIf { it > 0 }?.div(1000) ?: 0L,
            views = -1,
            uploaded = null,
            live = player.isCurrentMediaItemLive,
        )
        current = item
        // The rest of what show() loads: a window rebuilt by a fold reopens this video's page,
        // which had no comments or like state before (or live chat: Neon).
        comments.clearFor(item.id)
        liveChat.clearFor(item.id)
        loadAccountState(item.id)
        loadJob = scope.launch {
            runCatching { YouTube.details(item.id) }.onSuccess { details = it; current = it.item; captions.useTracks(it.captions, it.item.id) }
                .onFailure { if (current?.id == item.id && playbackFailure(it).needsConfirmation && player.playbackState == Player.STATE_IDLE) fail(it) }
            comments.load(item.id)
        }
    }

    /**
     * Fresh service after a crash, force stop or swipe from Recents: put back what was open
     * ([SavedSession]) as the mini-player, paused where it was left. Not prepared, so nothing
     * downloads until play (togglePlay / playFromQueue prepare an idle player).
     */
    private fun restoreSession(player: MediaController) {
        val saved = SavedSession.load().takeIf { it.isNotEmpty() } ?: return
        val items = saved.map {
            VideoItem(
                id = it.id, title = it.title, channel = it.channel, channelUrl = null, thumbnail = it.thumbnail,
                avatar = null, durationSec = it.durationSec, views = -1, uploaded = null, chapter = it.chapter,
            ).also { item -> known[item.id] = item }
        }
        AppLog.i(TAG, "restoring ${items.first().id} + ${items.size - 1} queued")
        // A video with no spot kept (a live stream keeps none) starts at its default position: a live stream's edge.
        player.setMediaItems(items.map(::mediaItemFor), 0, ResumeStore.startPositionOrUnset(items.first().id))
        show(items.first(), startPlayback = false)
    }

    /**
     * The player still holds the previous video (stopped) while this one's links load or after they failed
     * ([show]): its position, play state and Play button aren't this video's.
     */
    private fun engineOnOther(player: Player): Boolean {
        val id = current?.id ?: return false
        val onId = player.currentMediaItem?.mediaId ?: return false
        return onId != id
    }

    internal fun syncFromPlayer() {
        val player = controller ?: return
        if (engineOnOther(player)) {
            isPlaying = false
            playWhenReady = false
            canSkipPrevious = false
            canSkipNext = false
            isBuffering = false
            positionMs = 0L
            bufferedMs = 0L
            durationMs = (current?.durationSec ?: 0L) * 1000L
            liveBehindMs = 0L
            liveEdgeMs = 0L
            return
        }
        isPlaying = player.isPlaying
        playWhenReady = player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE
        canSkipPrevious = player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)
        canSkipNext = player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)
        // While the service refetches refused links the player sits idle; show the spinner.
        // (current?.id null with nothing recovering is null == null: "loading" with nothing open, which also held
        // the Shorts bank back for good — it waits while the main video loads.)
        isBuffering = player.playbackState == Player.STATE_BUFFERING || (current != null && StreamRecovery.recovering == current?.id)
        positionMs = player.currentPosition.coerceAtLeast(0L)
        bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
        durationMs = player.duration.takeIf { it > 0 } ?: ((current?.durationSec ?: 0L) * 1000L)
        speed = player.playbackParameters.speed
        liveBehindMs = player.liveBehindMs()
        liveEdgeMs = player.liveEdgeMs()
    }

    internal val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer()
            // Media3 can report a seek between chapters with the same media id as a position change only.
            val advanced = !swapping && player.currentMediaItemIndex > 0
            if (advanced) player.currentMediaItem?.let(::onPlayerMovedTo)
            if (advanced || events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) rebuildQueue()
            if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) && !engineOnOther(player)) autoplayAtEnd(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem != null) onPlayerMovedTo(mediaItem)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) = takeVideoSize(videoSize)

        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            controller?.videoSize?.takeIf { it.height > 0 }?.let { describeFormat(it.height, it.width) }
        }

        override fun onRenderedFirstFrame() {
            AppLog.i("SkipiiTime", "first frame +${android.os.SystemClock.elapsedRealtime() - openedAt}ms")
            firstFrameRendered = true
            VideoFrames.surfaceHasFrame = true
            videoStale = false
        }

        override fun onPlayerError(e: PlaybackException) {
            val status = e.httpStatus()
            val failedId = controller?.currentMediaItem?.mediaId
            AppLog.w(TAG, "playback error ${e.errorCodeName}${status?.let { " (HTTP $it)" } ?: ""} for $failedId", e)
            // Another video's error (the one being replaced, still in the player while this one's links load): not this one's.
            if (current == null || (failedId != null && failedId != current?.id)) return
            // The service is on it: fresh links for a refused or expired stream URL (StreamRecoverer), or a step down
            // from a format the decoder wouldn't start (DecoderStepDown). Its outcome comes through StreamRecovery.
            if (current != null && StreamRecovery.recovering == current?.id) return
            fail(StreamRecovery.failed?.takeIf { it.first == failedId }?.second ?: e)
        }
    }

    private fun takeVideoSize(videoSize: VideoSize) {
        if (videoSize.width <= 0 || videoSize.height <= 0) return
        videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
        aspectFromFrames = true
        // Auto switches resolution mid-play; the label follows the real frames.
        describeFormat(videoSize.height, videoSize.width)
    }

    /** Fills the quality label and the "Playing …" line from the frames actually decoded. */
    private fun describeFormat(height: Int, width: Int = 0) {
        // Named by the short side, as the quality list names them (StreamSelection.side): an upright 1080×1920 is 1080p.
        val side = if (width > 0) minOf(width, height) else height
        if (decodedHeight != side) AppLog.i("SkipiiTime", "now ${side}p at +${android.os.SystemClock.elapsedRealtime() - openedAt}ms")
        decodedHeight = side
        val formats = controller?.currentTracks?.groups.orEmpty()
            .filter { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO }
            .flatMap { g -> (0 until g.length).map { g.getTrackFormat(it) } }
        val format = formats.firstOrNull { it.height == height }
        if (format == null) { playingFormat = "${height}p"; return }
        run {
            val codec = when {
                format.codecs?.startsWith("avc") == true -> "H.264"
                format.codecs?.startsWith("vp9") == true || format.codecs?.startsWith("vp09") == true -> "VP9"
                format.codecs?.startsWith("av01") == true -> "AV1"
                else -> format.codecs ?: format.sampleMimeType ?: "?"
            }
            val auto = if (formats.size > 1) str(R.string.player_quality_auto) else null
            playingFormat = listOfNotNull(auto, "${format.width}×${format.height}", codec, format.id?.substringAfterLast(":")?.let { "itag $it" }).joinToString(" · ")
        }
    }
}

@Composable
fun rememberPlayerState(): PlayerState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { PlayerState(scope) }
    DisposableEffect(context) {
        // Bound through the APPLICATION, never the window: Media3 unbinds a released controller later
        // (a posted message, up to 30 s while a command is pending), after Android has already dropped
        // a destroyed window's bindings ("leaked ServiceConnection"), and that late unbind crashed with
        // "Service not registered" — Back out of the app, open it again, crash.
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.getOrNull()?.let { controller ->
                state.controller = controller
                controller.addListener(state.listener)
                state.onConnected()
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            state.controller?.removeListener(state.listener)
            MediaController.releaseFuture(future)
            state.controller = null
        }
    }
    // Position isn't evented; poll it only while something is actually playing and the window is on screen
    // (STARTED: picture-in-picture and split screen count). A live stream paused still falls behind the edge,
    // once a second. (PR #106: nothing reads it off screen; the service keeps its own clock.)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var uiStarted by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
    }
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            uiStarted = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.isPlaying, state.isLive, uiStarted) {
        if (!uiStarted) return@LaunchedEffect
        state.syncFromPlayer()
        while (isActive && (state.isPlaying || state.isLive)) {
            delay(if (state.upNextCountdown != null) 80 else if (state.isPlaying) 250 else 1_000)
            state.syncFromPlayer()
        }
    }
    return state
}

enum class PlayerSheet { Quality, Speed, Audio, Comments, Queue, Captions, Transcript, Chat, Settings, Chapters }

/** Comments, the transcript and the live chat open as a panel inside the player (PlayerScreen), not a sheet. */
val PlayerSheet?.isPanel: Boolean get() = this == PlayerSheet.Comments || this == PlayerSheet.Transcript || this == PlayerSheet.Chat

/** A scheduled stream waiting to begin at [startsAt] (epoch seconds, 0 = not known yet). */
@androidx.compose.runtime.Immutable
data class Upcoming(val id: String, val startsAt: Long)

/** A network that just came up gets this long before a failed video is tried again on it. */
private const val NetworkSettleMs = 1_500L

/** The spinner this long on the open video: the player offers a problem report ([PlayerState.stuck]). */
internal const val StuckAfterMs = 20_000L

internal const val UpNextWindowMs = 8_000L
internal const val UpNextMinVideoMs = 15_000L

data class UpNextCountdown(val remainingMs: Long, val secondsLeft: Int, val progress: Float)

internal fun upNextCountdown(
    positionMs: Long,
    durationMs: Long,
    hasNext: Boolean,
    isPlaying: Boolean,
    cancelled: Boolean,
): UpNextCountdown? {
    if (!hasNext || !isPlaying || cancelled || durationMs < UpNextMinVideoMs) return null
    val rem = durationMs - positionMs
    if (rem !in 1L..UpNextWindowMs) return null
    val secs = ((rem + 999L) / 1000L).toInt().coerceIn(1, (UpNextWindowMs / 1000L).toInt())
    return UpNextCountdown(rem, secs, (rem.toFloat() / UpNextWindowMs).coerceIn(0f, 1f))
}

internal fun <T> reorderList(items: List<T>, from: Int, to: Int): List<T>? {
    if (from == to || from !in items.indices || to !in items.indices) return null
    return items.toMutableList().apply { add(to, removeAt(from)) }
}

internal fun queueTotalDurationSec(items: List<VideoItem>): Long =
    items.sumOf { it.chapter?.durationMs?.div(1000) ?: it.durationSec.coerceAtLeast(0L) }

private const val TAG = "Skipii"
