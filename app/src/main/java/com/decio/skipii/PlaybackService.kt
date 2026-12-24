package com.decio.skipii

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.PlaybackException
import androidx.media3.common.StreamKey
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.upstream.ParsingLoadable
import androidx.media3.common.Timeline
import androidx.media3.common.Player
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.AdaptationSet
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.dash.manifest.Period
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.stream.Stream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors

/**
 * Owns the one ExoPlayer. Living in a service (not the activity) is what makes background
 * playback and the media notification work; the UI talks to it through a MediaController.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val resolver = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))

    companion object {
        /** The service while it runs (same process as the app). */
        private var running: PlaybackService? = null
        /** Counts [handOver]s: items asked for before the latest one are dropped ([SessionCallback.onAddMediaItems]). */
        @Volatile
        private var handOvers = 0
        private const val BUTTON_NOTE_ID = 7_301

        /** See [handOverNow]; nothing to do when the service isn't running. Main thread. */
        fun handOver() { running?.handOverNow() }

        /** Pauses the running engine directly on the main thread when the UI controller isn't connected yet. */
        fun pauseNow() { running?.session?.player?.pause() }

        /** Handles a picture-in-picture control tap on the main thread ([PipControlsReceiver]). */
        fun handlePipAction(action: String?) {
            val p = running?.session?.player ?: return
            when (action) {
                PipControlsReceiver.ACTION_PREV -> if (p.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)) p.seekToPrevious()
                PipControlsReceiver.ACTION_NEXT -> if (p.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)) p.seekToNext()
                PipControlsReceiver.ACTION_PLAY_PAUSE -> {
                    val active = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
                    if (active) p.pause() else {
                        if (p.playbackState == Player.STATE_ENDED) {
                            UpNextHold.setHold(false)
                            p.seekTo(0)
                        }
                        if (p.playbackState == Player.STATE_IDLE) p.prepare()
                        p.play()
                    }
                }
            }
        }

        /**
         * Lets go of [surface] on the engine itself, at once (main thread). A SurfaceView's surface is gone
         * when surfaceDestroyed returns; the MediaController's clear reaches the engine only later, and a
         * decoder still writing to the dead surface throws. Same process, so the engine is right here.
         */
        fun clearVideoSurfaceSync(surface: android.view.Surface) {
            (running?.session?.player as? ExoPlayer)?.clearVideoSurface(surface)
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = this
        // No AvSync shift here: on Android 13+ the picture is a SurfaceView, which shows each frame at its own
        // time; below 13 it's the old TextureView, where AvSync can't measure anyway (no expected-present
        // time). AvSync's offset is the Shorts players' (TextureViews); it must not move this one.
        val sources = YouTubeMediaSourceFactory(this, mainPlayer = true)
        setMediaNotificationProvider(SafeNotifications(this))
        val player = ExoPlayer.Builder(this, SyncedRenderersFactory(this, shifted = false))
            .setMediaSourceFactory(sources)
            // Auto quality climbs after 2 s of buffer instead of the default 10 s, so a
            // video that starts low reaches HD within a few seconds (YouTube-like).
            .setTrackSelector(
                DefaultTrackSelector(
                    this,
                    AdaptiveTrackSelection.Factory(
                        /* minDurationForQualityIncreaseMs = */ 2_000,
                        /* maxDurationForQualityDecreaseMs = */ 25_000,
                        /* minDurationToRetainAfterDiscardMs = */ 25_000,
                        /* bandwidthFraction = */ 0.75f,
                    ),
                ).apply {
                    // YouTube's 60 fps HD rungs can need a different decoder configuration
                    // than the 30 fps SD rungs; by default the player then drops them from
                    // the adaptive set and Auto is stuck at 480p. Allow switching across them.
                    setParameters(
                        buildUponParameters()
                            .setAllowVideoMixedDecoderSupportAdaptiveness(true)
                            .setAllowVideoNonSeamlessAdaptiveness(true),
                    )
                },
            )
            .setLoadControl(MemoryBudgetLoadControl())
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Keeps CPU and Wi-Fi awake while playing, so background audio isn't cut off
            // when the phone sleeps.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SeekStep.ms)
            .setSeekForwardIncrementMs(SeekStep.ms)
            .build()
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // What the engine does that it otherwise keeps to itself: retried loads, stalls, formats (Diagnostics.kt).
        diagnostics = PlaybackDiagnostics(player, sources::adaptiveFallback).also(player::addAnalyticsListener)
        player.addListener(SponsorSkipper(player))
        player.addListener(SpeedKeeper(player))
        liveGuard = LiveGuard(player).also(player::addListener)
        // Audio only is app-wide and kept; the UI applies it on connect, this covers a start
        // without one (e.g. resuming from the media notification).
        if (AudioOnly.enabled) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }
        // Before the session's own listener: the UI must see the recovery when the error reaches it.
        // DecoderStepDown first: it clears the flag of a step-down that failed in another way, and StreamRecoverer,
        // which may take that error on, then sets its own.
        player.addListener(DecoderStepDown(player, sources))
        recoverer = StreamRecoverer(player, sources).also(player::addListener)
        resumeSaver = ResumeSaver(player).also(player::addListener)
        player.addListener(SessionSaver())
        watchTime = WatchTimeReporter(player).also(player::addListener)
        live = LiveActivity(this, player, resolver)
        widgets = WidgetBridge(this, player)
        UpNextHold.bind(player)
        ChapterPlayback.bind(player)
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * A headset's or car's button starts the service "in the foreground" on Android 8–11, and Android then kills the
     * app unless a notification is up within seconds. With nothing loaded, or a button that plays nothing, Media3
     * never shows one ("did not then call Service.startForeground()", three crashes on one phone; bug digest
     * 2026-12-21). So one goes up and straight down again; if the button does start playback, Media3 shows its own.
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 26 && intent?.action == Intent.ACTION_MEDIA_BUTTON && session?.player?.isPlaying != true) {
            runCatching {
                val channel = androidx.media3.session.DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
                getSystemService(android.app.NotificationManager::class.java).createNotificationChannel(
                    android.app.NotificationChannel(
                        channel,
                        getString(androidx.media3.session.DefaultMediaNotificationProvider.DEFAULT_CHANNEL_NAME_RESOURCE_ID),
                        android.app.NotificationManager.IMPORTANCE_LOW,
                    ),
                )
                val note = androidx.core.app.NotificationCompat.Builder(this, channel)
                    .setSmallIcon(androidx.media3.session.R.drawable.media3_notification_small_icon)
                    .setSilent(true)
                    .build()
                androidx.core.app.ServiceCompat.startForeground(
                    this, BUTTON_NOTE_ID, note,
                    if (Build.VERSION.SDK_INT >= 29) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
                )
                androidx.core.app.ServiceCompat.stopForeground(this, androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE)
            }.onFailure { AppLog.w("Skipii", "media button: couldn't satisfy the foreground start", it) }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * People are switching (People.switchTo), main thread: the video pauses where it is, its spot and last watch
     * ping go to the person watching it, then the player is emptied without writing that over their saved session.
     * The next person's own session comes back through their window ([PlayerState.onConnected]).
     */
    private fun handOverNow() {
        handOvers++
        val player = session?.player ?: return
        player.pause()
        resumeSaver?.saveNow()
        watchTime?.finish()
        // Released by the saver itself once the next person's items are in (SessionSaver.hold).
        SessionSaver.hold = true
        player.stop()
        player.clearMediaItems()
    }

    /** A task's id. `TaskInfo.taskId` is Android 10+; before it the same number is RecentTaskInfo's `id`. */
    private fun taskIdOf(task: ActivityManager.AppTask): Int? = runCatching {
        val info = task.taskInfo // throws once the task is gone
        if (Build.VERSION.SDK_INT >= 29) info.taskId else @Suppress("DEPRECATION") info.id
    }.getOrNull()

    override fun onTaskRemoved(rootIntent: Intent?) {
        // A window the app has moved on from (a bubble left for the app opened from Home) gets its
        // task removed by System UI; the open window keeps playing. Its task is still listed, as
        // the removed one no longer is by now.
        val open = MainActivity.openTaskId()
        if (open != null && getSystemService(ActivityManager::class.java).appTasks.any { taskIdOf(it) == open }) {
            AppLog.i("Skipii", "an older window's task was removed; still open in task $open, playing on")
            return
        }
        // Swiping the app away from Recents pauses and ends the session, playing or not
        // (Derek, 2026-10-10; it used to keep playing). onDestroy saves the resume point.
        AppLog.i("Skipii", "task removed: pausing and stopping")
        pauseAllPlayersAndStopSelf()
    }

    private var diagnostics: PlaybackDiagnostics? = null
    private var recoverer: StreamRecoverer? = null
    private var resumeSaver: ResumeSaver? = null
    private var liveGuard: LiveGuard? = null
    private var watchTime: WatchTimeReporter? = null
    private var live: LiveActivity? = null
    private var widgets: WidgetBridge? = null

    override fun onDestroy() {
        if (running === this) running = null
        UpNextHold.unbind()
        ChapterPlayback.bind(null)
        recoverer?.cancel()
        diagnostics?.release()
        liveGuard?.release()
        resumeSaver?.saveNow()
        watchTime?.finish()
        live?.release()
        widgets?.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        resolver.shutdown()
        super.onDestroy()
    }

    /**
     * Controllers send items carrying only a video ID (Media3 strips URIs crossing the
     * controller boundary). Each one is resolved here into a playable item; the actual
     * streams come from [StreamCache] in [YouTubeMediaSourceFactory].
     */
    private inner class SessionCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            // Asked for before people switched (the last person's session, still resolving): never lands in the next
            // person's player. A failed lookup leaves the player as it is.
            val asOf = handOvers
            return resolver.submit<MutableList<MediaItem>> {
            val resolved = mediaItems.map { item ->
                // An opened video is already loaded (the player waited for it). A queued or restored one gets
                // its links when the player reaches it ([LinksLater]): nothing here asks YouTube.
                val info = if (Downloads.isReady(item.mediaId)) null else StreamCache.get(item.mediaId)
                item.buildUpon()
                    .setUri(YouTube.watchUrl(item.mediaId))
                    .setMediaMetadata(
                        item.mediaMetadata.buildUpon()
                            .setTitle(item.mediaMetadata.title ?: info?.name)
                            .setArtist(item.mediaMetadata.artist ?: info?.uploaderName)
                            // Kept with the saved session, so a restored queue shows lengths.
                            .setDurationMs(item.mediaMetadata.durationMs ?: info?.duration?.takeIf { it > 0 }?.times(1000))
                            .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
                            .build(),
                    )
                    .build()
            }.toMutableList()
            if (handOvers != asOf) {
                AppLog.i("Skipii", "people: dropped ${mediaItems.size} items asked for before the switch")
                throw java.util.concurrent.CancellationException("people switched")
            }
            resolved
            }
        }
    }
}

/**
 * Media3's own notification, with one gap closed: a cover picture that finishes loading once the app is in the
 * background puts the notification up again, which Android 12+ may forbid, and Media3 doesn't catch that one
 * (ForegroundServiceStartNotAllowedException crashed the app; bug digest 2026-12-21, R53). The old one stays up.
 */
@OptIn(UnstableApi::class)
internal class SafeNotifications(
    context: Context,
    private val inner: androidx.media3.session.MediaNotification.Provider =
        androidx.media3.session.DefaultMediaNotificationProvider.Builder(context.applicationContext).build(),
) : androidx.media3.session.MediaNotification.Provider {
    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtonPreferences: com.google.common.collect.ImmutableList<androidx.media3.session.CommandButton>,
        actionFactory: androidx.media3.session.MediaNotification.ActionFactory,
        onNotificationChangedCallback: androidx.media3.session.MediaNotification.Provider.Callback,
    ) = inner.createNotification(mediaSession, mediaButtonPreferences, actionFactory) { changed ->
        try {
            onNotificationChangedCallback.onNotificationChanged(changed)
        } catch (e: IllegalStateException) {
            AppLog.w("Skipii", "notification not updated from the background (${e.javaClass.simpleName})")
        }
    }

    override fun handleCustomCommand(session: MediaSession, action: String, extras: android.os.Bundle) = inner.handleCustomCommand(session, action, extras)

    override fun getNotificationChannelInfo() = inner.notificationChannelInfo
}

/** [StreamRecoverer]'s progress, for the UI (same process, so plain Compose state). */
object StreamRecovery {
    /** Video whose links are being refetched: the player shows its spinner, not the error. */
    var recovering by mutableStateOf<String?>(null)
        internal set

    /** Refetching failed: video ID and why, shown in the error panel. */
    var failed by mutableStateOf<Pair<String, Throwable>?>(null)
        internal set
}

/**
 * Cancelling the "Up Next" countdown holds playback at the end of the current video instead
 * of auto-advancing into the queue (without deleting the user's queue).
 */
@OptIn(UnstableApi::class)
object UpNextHold {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var player: ExoPlayer? = null
    @Volatile private var held = false

    internal fun bind(exo: ExoPlayer) {
        player = exo
        exo.pauseAtEndOfMediaItems = held
    }

    internal fun unbind() {
        player = null
        held = false
    }

    val isHeld: Boolean get() = held

    fun setHold(hold: Boolean) {
        held = hold
        main.post { player?.pauseAtEndOfMediaItems = hold }
    }
}

/**
 * YouTube refuses a stream URL (HTTP 403) once it expires or the phone's address changes —
 * mobile data does that mid-video without the default network changing. Fetches fresh
 * links and resumes at the same spot; in the service, so background audio recovers too.
 * Again only after 30 seconds more of the video: a stream refused twice at the same
 * spot is really refused, and the error stands.
 */
@OptIn(UnstableApi::class)
internal class StreamRecoverer(
    private val player: ExoPlayer,
    private val sources: MediaSource.Factory,
    private val resolve: suspend (String) -> Unit = { StreamCache.resolve(it) },
) : Player.Listener {
    private val scope = CoroutineScope(Dispatchers.Main)
    private var recovery: Job? = null
    private val budget = RecoveryBudget()
    private val missingBudget = RecoveryBudget()
    private var replacing = false

    fun cancel() {
        recovery?.cancel()
        if (recovery != null) StreamRecovery.recovering = null
        recovery = null
        StreamRecovery.failed = null
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (!replacing) {
            cancel()
            budget.reset()
            missingBudget.reset()
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        val item = player.currentMediaItem ?: return
        val id = item.mediaId
        // A live stream's spot moves with the stream (a full 4-hour window slides along, so the same position comes
        // back hours later): "again" means within 30 seconds of the last recovery, and it resumes at the live edge
        // when it was there. Its manifest's links last ~6 h, so a stream left on in the background needs this.
        val live = player.isCurrentMediaItemLive || StreamCache.isLive(id)
        // At the edge = how far behind it was while it last PLAYED (Media3 retries a refused load for a while before giving
        // up, and the edge runs on meanwhile; Neon), paused = not at the edge. Elsewhere, the same moment of the stream
        // (the new window starts elsewhere).
        val atEdge = live && player.playWhenReady && (LiveEdgeWatch.recent(id) ?: player.liveBehindMs()) < LiveBehindMs
        val aired = if (live && !atEdge) player.liveAiredAtMs() else 0L
        val now = android.os.SystemClock.elapsedRealtime()
        if (Downloads.isReady(id)) return
        // A queued lookup already has its own retry and deadline. Preserve its actual failure across
        // the controller boundary, where Media3 can lose the cause of a custom IOException.
        val missing = error.cause as? MissingLinks
        val unresolved = missing != null && !error.shouldRefreshLinks()
        if (unresolved && missing?.cause != null) {
            val cause = checkNotNull(missing.cause)
            val reason = playbackFailure(cause)
            if (reason.needsConfirmation) SavedSession.rememberConfirmation(id, reason)
            StreamRecovery.failed = id to cause
            return
        }
        if (!unresolved && !error.shouldRefreshLinks()) {
            if (error.errorCode in listOf(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)) StreamRecovery.failed = id to error
            return
        }
        val position = player.currentPosition
        // A previously empty queue slot isn't a refusal. Filling it must not spend the one
        // refresh that can recover a real 403 just after the resume position.
        val allowance = if (unresolved) missingBudget else budget
        if (!allowance.tryAgain(id, position, live, now)) {
            StreamRecovery.failed = id to error
            StreamCache.invalidate(id)
            val why = if (unresolved) "still missing links" else "stream refused again"
            AppLog.w("Skipii", "$why for $id at ${position / 1000}s; giving up")
            return
        }
        val window = player.windowUidAt(player.currentMediaItemIndex)
        cancel()
        StreamRecovery.recovering = id
        // From now on this video plays from HLS, on a new visitor id ([DirectLinks]).
        if (!unresolved) StreamCache.noteRefusedInPlay(id)
        AppLog.i("Skipii", if (unresolved) "no links yet for $id (queued unresolved); extracting" else "stream refused for $id; re-extracting and resuming at ${position / 1000}s")
        recovery = scope.launch {
            val result = runCatching { resolve(id) }
            if (!isActive) return@launch
            recovery = null
            StreamRecovery.recovering = null
            // The same video can have been reopened, moved to another slot or retried.
            if (player.playerError !== error || player.currentMediaItem?.mediaId != id ||
                player.windowUidAt(player.currentMediaItemIndex) != window) return@launch
            result.onSuccess {
                replacing = true
                try {
                    if (live || StreamCache.isLive(id)) resumeLive(item, aired) else resume(item, position)
                } finally {
                    replacing = false
                }
            }.onFailure {
                AppLog.w("Skipii", "re-extracting $id failed", it)
                StreamRecovery.failed = id to it
            }
        }
    }

    /**
     * A fresh source for the same item: added behind the refused one, which is then dropped
     * so the new one takes its index (no transient jump the UI's queue trimming could see).
     */
    private fun resume(item: MediaItem, positionMs: Long) {
        val index = player.currentMediaItemIndex
        player.addMediaSource(index + 1, sources.createMediaSource(item))
        player.removeMediaItem(index)
        player.seekTo(index, positionMs)
        player.prepare()
    }

    /** A live stream with fresh links: at the edge, or the same moment it was at ([aired], epoch ms). */
    private fun resumeLive(item: MediaItem, aired: Long) {
        val index = player.currentMediaItemIndex
        val stale = player.windowUidAt(index)
        player.addMediaSource(index + 1, sources.createMediaSource(item))
        player.removeMediaItem(index)
        player.reopenLiveAt(index, aired, item.mediaId, stale)
        player.prepare()
    }

}

/** One replacement per stalled position. Reopening deliberately starts a new budget. */
internal class RecoveryBudget {
    private var lastId: String? = null
    private var nextAllowed = 0L

    fun reset() { lastId = null }

    fun tryAgain(id: String, position: Long, live: Boolean, now: Long): Boolean {
        val progress = if (live) now else position
        if (id == lastId && progress < nextAllowed) return false
        lastId = id
        nextAllowed = progress + 30_000L
        return true
    }
}

/** The service can replace a denied URL. Repeating the identical range first just delays that decision. */
@OptIn(UnstableApi::class)
internal object MediaLoadPolicy : DefaultLoadErrorHandlingPolicy() {
    // DASH and HLS ask about track exclusion before asking about retry delays. A refusal
    // applies to the links, so hand it to StreamRecoverer without exhausting every quality.
    override fun isEligibleForFallback(exception: java.io.IOException): Boolean =
        exception.httpStatus() !in listOf(403, 410) && super.isEligibleForFallback(exception)

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val error = loadErrorInfo.exception
        if (error.httpStatus() in listOf(403, 410)) return C.TIME_UNSET
        val limit = when (playbackFailure(error)) {
            PlaybackFailure.ConnectTimeout -> 1
            PlaybackFailure.Timeout -> 2
            else -> return super.getRetryDelayMsFor(loadErrorInfo)
        }
        return if (loadErrorInfo.errorCount > limit) C.TIME_UNSET else 500L * loadErrorInfo.errorCount
    }
}

/**
 * The phone's video decoder wouldn't start for a format it claims to support (a Redmi with Qualcomm's H.264
 * decoder: every 1080p 60 fps stream failed, 720p 60 played; problem report 2026-11-26). [DecoderLimits] leaves
 * that format out and the same video is rebuilt at the same spot: a pinned quality gets the nearest playable
 * height, Auto's ladder loses the top rung. The UI keeps its spinner meanwhile ([StreamRecovery.recovering]).
 * Nothing new left to leave out (the smallest format failed too) = the error stands.
 */
@OptIn(UnstableApi::class)
private class DecoderStepDown(
    private val player: ExoPlayer,
    private val sources: MediaSource.Factory,
) : Player.Listener {
    private var stepping: String? = null
    /** The video Shorts' players were let go for: once each. */
    private var freedFor: String? = null

    override fun onPlayerError(error: PlaybackException) {
        // A rebuilt video that failed again: its spinner flag goes (StreamRecoverer, after this, sets its own if it takes over).
        stepping?.let { if (StreamRecovery.recovering == it) StreamRecovery.recovering = null }
        stepping = null
        if (error.errorCode != PlaybackException.ERROR_CODE_DECODER_INIT_FAILED &&
            error.errorCode != PlaybackException.ERROR_CODE_DECODING_FAILED
        ) return
        val format = ((error as? androidx.media3.exoplayer.ExoPlaybackException)?.rendererFormat
            ?.takeIf { it.sampleMimeType?.startsWith("video/") == true })
            ?: player.videoFormat
            ?: return
        if (format.sampleMimeType?.startsWith("video/") != true) return
        val item = player.currentMediaItem ?: return
        // A download plays its one kept stream; without links (expired, network switch) a rebuild would be the bare
        // watch page — StreamRecoverer fetches those first, and the next failure steps down.
        if (Downloads.isReady(item.mediaId) || StreamCache.get(item.mediaId) == null) return
        val fps = format.frameRate.takeIf { it > 0 }?.let { kotlin.math.round(it).toInt() } ?: 30
        val side = if (format.width > 0 && format.height > 0) minOf(format.width, format.height) else format.height
        // Shorts' players may hold the phone's decoders: those go first, and the same quality is tried again.
        val freed = freedFor != item.mediaId && DecoderSlots.release()
        if (freed) {
            freedFor = item.mediaId
            AppLog.w("Skipii", "decoder wouldn't start for ${item.mediaId}; let go of Shorts' players, trying again")
        } else if (!DecoderLimits.noteFailed(side, fps)) {
            // Not even the smallest: no decoder was free, whatever the format. The next video starts afresh.
            AppLog.w("Skipii", "decoder wouldn't start ${format.height}p$fps for ${item.mediaId}; nothing smaller left to try")
            DecoderLimits.forget()
            return
        }
        val position = player.currentPosition
        // A live stream: the edge, or the same moment of it (positions are the window's).
        val live = player.isCurrentMediaItemLive || StreamCache.isLive(item.mediaId)
        val aired = if (live && player.liveBehindMs() >= LiveBehindMs) player.liveAiredAtMs() else 0L
        if (!freed) AppLog.w("Skipii", "decoder wouldn't start ${format.height}p$fps (${format.codecs}) for ${item.mediaId}; stepping down at ${position / 1000}s")
        stepping = item.mediaId
        StreamRecovery.failed = null
        StreamRecovery.recovering = item.mediaId
        val index = player.currentMediaItemIndex
        val stale = player.windowUidAt(index)
        player.addMediaSource(index + 1, sources.createMediaSource(item))
        player.removeMediaItem(index)
        if (live) player.reopenLiveAt(index, aired, item.mediaId, stale) else player.seekTo(index, position)
        player.prepare()
    }

    override fun onPlaybackStateChanged(state: Int) {
        // Ready, or stopped (idle with no error: the user moved on, closed the player).
        if (state == Player.STATE_READY || state == Player.STATE_ENDED || (state == Player.STATE_IDLE && player.playerError == null)) done()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (mediaItem?.mediaId != stepping) done()
    }

    private fun done() {
        val id = stepping ?: return
        stepping = null
        if (StreamRecovery.recovering == id) StreamRecovery.recovering = null
    }
}

/**
 * Tells the signed-in account what was actually watched, as the web player does: when a
 * video starts, the playback ping (it joins watch history); while it plays, watch-time pings
 * at 10, 20 and 30 s and then every 40 s, plus on pause, seek and moving on, each carrying
 * the stretches played since the last one. YouTube builds its recommendations on watch time;
 * with only the start ping, every video looked abandoned at 0 s (Derek, 2026-10-10: Home's
 * suggestions were worse than the app's). In the service, so background audio counts too.
 */
@OptIn(UnstableApi::class)
private class WatchTimeReporter(private val player: ExoPlayer) : Player.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var videoId: String? = null
    /** Per-viewing session holder written on [io] by `startWatch`, read by subsequent pings on the same thread. */
    private var sessionRef: java.util.concurrent.atomic.AtomicReference<InnerTube.WatchSession?>? = null
    private var startedAt = 0L
    /** Stretches played since the last ping, in seconds of the video. */
    private val starts = ArrayList<Double>()
    private val ends = ArrayList<Double>()
    /** Where the stretch being played began (ms); null while not playing. */
    private var stretchFrom: Long? = null
    private var pings = 0
    private val tick = Runnable { onTick() }
    /**
     * A live stream: only the start ping (it joins watch history). The web player's live watch-time pings carry
     * other fields, and positions in a moving rewind window would read as nonsense (Live.kt).
     */
    private var live = false

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.ifBlank { null }
        // Fresh links for the same video (StreamRecoverer) are the same viewing.
        if (id == videoId) return
        finish()
        videoId = id
        if (id == null) return
        live = StreamCache.isLive(id)
        // Wait until playback actually starts so a restored paused session or failed load isn't marked watched;
        // seamless queue advances are already playing here.
        if (player.isPlaying) beginWatch()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        // Queued unresolved, it only turns out to be live once its links are in (StreamRecoverer): from then on, start ping only.
        if (!live && player.isCurrentMediaItemLive && player.currentMediaItem?.mediaId == videoId) {
            live = true
            stretchFrom = null
            starts.clear(); ends.clear()
            main.removeCallbacks(tick)
        }
        if (videoId == null) return
        if (isPlaying) {
            if (sessionRef == null) beginWatch()
            else if (!live && Account.signedIn) startStretch()
        } else if (!live && sessionRef != null) {
            endStretch(player.currentPosition)
            send(playing = false, final = false)
        }
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (stretchFrom == null) return
        endStretch(oldPosition.positionMs)
        // A seek within the video starts a new stretch; moving to another video waits for it.
        if (oldPosition.mediaItemIndex == newPosition.mediaItemIndex && player.isPlaying) stretchFrom = newPosition.positionMs
    }

    /** The video is over for this session (moved on, closed, service ending): last ping. */
    fun finish() {
        main.removeCallbacks(tick)
        if (stretchFrom != null && player.currentMediaItem?.mediaId == videoId) endStretch(player.currentPosition)
        stretchFrom = null
        send(playing = false, final = true)
        videoId = null
        sessionRef = null
        starts.clear(); ends.clear()
        pings = 0
        live = false
    }

    private fun beginWatch() {
        val id = videoId ?: return
        if (sessionRef != null || !Account.signedIn) return
        startedAt = android.os.SystemClock.elapsedRealtime()
        if (!live) startStretch()
        // The account of whoever is watching now, even if people switch before this runs (People.kt).
        val jar = Account.jar
        val ref = java.util.concurrent.atomic.AtomicReference<InnerTube.WatchSession?>(null)
        sessionRef = ref
        io.execute {
            val started = runCatching { InnerTube.startWatch(id, jar) }
                .onFailure { AppLog.w("Skipii", "watch start for $id", it) }.getOrNull()
            ref.set(started)
        }
    }

    private fun startStretch() {
        stretchFrom = player.currentPosition
        schedule()
    }

    private fun endStretch(atMs: Long) {
        val from = stretchFrom ?: return
        stretchFrom = null
        main.removeCallbacks(tick)
        if (atMs > from + 250) { starts += from / 1000.0; ends += atMs / 1000.0 }
    }

    private fun schedule() {
        main.removeCallbacks(tick)
        main.postDelayed(tick, PING_DELAYS_MS.getOrElse(pings) { PING_DELAYS_MS.last() })
    }

    private fun onTick() {
        if (!player.isPlaying) return
        val now = player.currentPosition
        endStretch(now)
        stretchFrom = now
        send(playing = true, final = false)
        schedule()
    }

    /** Sends what has been played since the last ping (runs after `startWatch` on the same [io] thread). */
    private fun send(playing: Boolean, final: Boolean) {
        if (live) return
        val ref = sessionRef ?: return
        if (starts.isEmpty() && !final) return
        pings++
        val position = player.currentPosition.coerceAtLeast(0L) / 1000.0
        val elapsed = (android.os.SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L) / 1000.0
        val st = starts.toList()
        val et = ends.toList()
        starts.clear(); ends.clear()
        io.execute {
            val s = ref.get() ?: return@execute
            runCatching { InnerTube.pingWatchtime(s, position, st, et, playing, elapsed, final) }
                .onFailure { AppLog.w("Skipii", "watch time for ${s.videoId}", it) }
        }
    }

    private companion object {
        val PING_DELAYS_MS = longArrayOf(10_000, 10_000, 10_000, 40_000).toList()
    }
}

/**
 * Keeps the last 3 minutes of the video in memory (rewinds and replays within them are
 * instant) and loads ahead as far as a memory budget allows, topping up continuously.
 *
 * The budget covers the back buffer too (the allocator counts both), so it is 45% of the
 * app's heap (largeHeap is on): ~230 MB on a Pixel (60% until 0.6.32, which left too little for the rest). At 1080p
 * (~7 Mbps) that is 3 min behind + over a minute ahead; far more ahead at lower qualities, the whole video in audio
 * only. However full the budget, the player always loads [MIN_AHEAD_MS] ahead, so a full back
 * buffer can never starve playback; what's behind then gives way instead ([BackBufferTrim]).
 * Starting needs 1 s of media (2 s after a stall): at 1080p60 that halves what must download
 * before the first frame.
 */
@OptIn(UnstableApi::class)
internal class MemoryBudgetLoadControl(
    private val budgetBytes: Long = BUDGET_BYTES,
    private val inner: DefaultLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(MIN_AHEAD_MS, Int.MAX_VALUE, 1_000, 2_000)
        .setBackBuffer(BACK_BUFFER_MS, /* retainBackBufferFromKeyframe = */ true)
        .setTargetBufferBytes(budgetBytes.toInt())
        .build(),
) : LoadControl {
    // Forwarded one by one: Kotlin's `by` delegation skips Java default methods, and every
    // method the player calls is one (the old defaults throw "not implemented").
    override fun onPrepared(playerId: PlayerId) = inner.onPrepared(playerId)
    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>,
    ) = inner.onTracksSelected(parameters, trackGroups, trackSelections)
    override fun onStopped(playerId: PlayerId) = inner.onStopped(playerId)
    override fun onReleased(playerId: PlayerId) = inner.onReleased(playerId)
    override fun getAllocator(playerId: PlayerId): Allocator = inner.getAllocator(playerId).also { allocator = it }
    @Volatile private var allocator: Allocator? = null
    /** Bytes the player holds now. */
    internal val held: Int get() = allocator?.totalBytesAllocated ?: 0
    override fun getBackBufferDurationUs(playerId: PlayerId) = inner.getBackBufferDurationUs(playerId)
    override fun retainBackBufferFromKeyframe(playerId: PlayerId) =
        inner.retainBackBufferFromKeyframe(playerId)
    override fun shouldStartPlayback(parameters: LoadControl.Parameters) =
        inner.shouldStartPlayback(parameters)
    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        bufferedDurationUs: Long,
    ) = inner.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        // A queued video (the playhead is still before it) waits until the one playing is nearly over: its links are in
        // and it's ready to go, but loading it whole would send the player on to the next, and the next, looking up a
        // whole audio playlist one after the other.
        if (parameters.playbackPositionUs < 0 && parameters.bufferedDurationUs > NEXT_AHEAD_US * maxOf(1f, parameters.playbackSpeed)) return false
        // Media time drains faster at higher speeds; keep the same wall-clock cushion.
        val minAheadUs = (MIN_AHEAD_MS * 1_000L * maxOf(1f, parameters.playbackSpeed)).toLong()
        if (parameters.bufferedDurationUs < minAheadUs) return true
        return inner.getAllocator(parameters.playerId).totalBytesAllocated < budgetBytes
    }

    companion object {
        const val MIN_AHEAD_MS = 15_000
        const val BACK_BUFFER_MS = 3 * 60_000
        const val NEXT_AHEAD_US = 60_000_000L
        val BUDGET_BYTES = Runtime.getRuntime().maxMemory() * 45 / 100
    }
}

/**
 * Each video starts at 1×, or at the remembered speed ([PlaybackSpeed]). Only a new video
 * resets it: fresh links (StreamRecoverer) or a quality switch reload the same video and keep
 * the speed it was playing at.
 */
private class SpeedKeeper(private val player: ExoPlayer) : Player.Listener {
    private var videoId: String? = null

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.ifBlank { null } ?: return
        if (id == videoId) return
        videoId = id
        // Resolved before it was added (onAddMediaItems), so its details are in the cache by now.
        val music = StreamCache.get(id)?.let(YouTube::isMusic) ?: Downloads.isMusic(id) ?: false
        // A live stream starts at 1×: at the live edge there's nothing ahead to play faster (LiveGuard keeps it there).
        val speed = if (StreamCache.isLive(id)) 1f else PlaybackSpeed.forNewVideo(music)
        player.setPlaybackSpeed(speed)
        if (music) AppLog.i("Skipii", "speed for $id: ${speed}× (music)")
        unknown = if (StreamCache.get(id) == null && !Downloads.isReady(id)) id else null
    }

    /** Started from the queue before its links were in ([LinksLater]): whether it's music is only known now. */
    private var unknown: String? = null

    override fun onPlaybackStateChanged(playbackState: Int) {
        val id = unknown?.takeIf { playbackState == Player.STATE_READY && it == videoId } ?: return
        unknown = null
        val music = StreamCache.get(id)?.let(YouTube::isMusic) == true
        if (music || StreamCache.isLive(id)) player.setPlaybackSpeed(if (music) PlaybackSpeed.forNewVideo(true) else 1f)
    }
}

/**
 * Schedules SponsorBlock auto-skips for each video as it becomes current. Runs in the
 * service, so skips happen in background and audio-only playback too.
 *
 * Each auto-skip segment gets a PlayerMessage at its start (delivered once, so seeking
 * back into a segment plays it — the user's choice wins). On delivery the audio fades out
 * (300 ms), the player jumps to the segment end, and fades back in (450 ms): never a hard cut.
 */
@OptIn(UnstableApi::class)
private class SponsorSkipper(private val player: ExoPlayer) : Player.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: return
        // Nobody has marked segments in a stream still on air (the video it becomes later gets them as usual).
        if (StreamCache.isLive(id)) return
        io.execute {
            val segments = SponsorBlock.fetch(id)
            main.post {
                SponsorBlock.forUi[id] = segments
                // Still the same item? (The user may have moved on during the lookup.)
                if (player.currentMediaItem?.mediaId != id) return@post
                val index = player.currentMediaItemIndex
                segments.forEach { segment ->
                    player.createMessage { _, _ -> skip(id, segment) }
                        .setLooper(Looper.getMainLooper())
                        .setPosition(index, segment.startMs)
                        .send()
                }
            }
        }
    }

    private fun skip(videoId: String, segment: SponsorBlock.Segment) {
        // Settings are read at the moment of the skip, so changing them applies immediately.
        if (!SponsorBlock.enabled || segment.action != SponsorBlock.Action.Auto) return
        if (player.currentMediaItem?.mediaId != videoId) return
        if (player.currentPosition > segment.endMs - 500) return
        AppLog.i("Skipii", "SponsorBlock: skipping ${segment.category.key} ${segment.startMs}-${segment.endMs} in $videoId")
        ramp(from = 1f, to = 0f, durationMs = 300) {
            player.seekTo(segment.endMs)
            SponsorBlock.lastSkip = SponsorBlock.Skip(videoId, segment)
            ramp(from = 0f, to = 1f, durationMs = 450) {}
        }
    }

    private fun ramp(from: Float, to: Float, durationMs: Long, then: () -> Unit) {
        val start = android.os.SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                val t = ((android.os.SystemClock.uptimeMillis() - start).toFloat() / durationMs).coerceIn(0f, 1f)
                player.volume = from + (to - from) * t
                if (t < 1f) main.postDelayed(this, 16) else then()
            }
        }
        main.post(step)
    }
}

/**
 * Builds the media source for a video ID. YouTube serves video and audio as separate
 * streams, so they're merged. Each is wrapped in a generated DASH manifest — the same
 * technique NewPipe uses — which makes ExoPlayer fetch in ranged chunks; requesting a
 * whole stream in one go gets throttled to a crawl. The Shorts players (Shorts.kt) use it too.
 */
@OptIn(UnstableApi::class)
internal class YouTubeMediaSourceFactory(context: Context, private val mainPlayer: Boolean = false) : MediaSource.Factory {
    private val dataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(
        context,
        OkHttpDataSource.Factory(Net.mediaClient).setUserAgent(Net.USER_AGENT).setContentTypePredicate(::acceptsMediaType),
    )
    private val fallback = DefaultMediaSourceFactory(dataSourceFactory)
    private val unresolved = ProgressiveMediaSource.Factory(
        androidx.media3.datasource.ResolvingDataSource.Factory(dataSourceFactory) { throw MissingLinks() },
    )

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory =
        apply { fallback.setDrmSessionManagerProvider(provider) }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory =
        apply { fallback.setLoadErrorHandlingPolicy(policy) }

    override fun getSupportedTypes(): IntArray = fallback.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val source = if (Downloads.isReady(mediaItem.mediaId) || StreamCache.get(mediaItem.mediaId) != null) build(mediaItem)
        else LinksLater(mediaItem, { StreamCache.resolve(it) }, ::build)
        return if (mainPlayer) TrimmedSource(source, MemoryBudgetLoadControl.BUDGET_BYTES, MemoryBudgetLoadControl.BACK_BUFFER_MS * 1_000L) else source
    }

    /** One stalled VOD can adapt down without changing the quality preference for future videos. */
    fun adaptiveFallback(item: MediaItem): MediaSource? {
        val height = QualityPreference.height ?: return null
        val info = StreamCache.get(item.mediaId) ?: return null
        if (info.streamType != org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM) return null
        val audio = StreamSelection.pick(info, item.mediaId).audio ?: return null
        val adaptive = if (StreamCache.playsHls(item.mediaId)) {
            HlsMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(MediaLoadPolicy)
                .setPlaylistParserFactory(FilteredHlsParsers { HlsChoice.keep(it, height, audio.audioTrackId, adapt = true) })
                .createMediaSource(item.buildUpon().setUri(info.hlsUrl).setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8).build())
        } else {
            val video = adaptiveVideo(info, item, height) ?: return null
            MergingMediaSource(true, true, video, source(audio, info.duration, item))
        }
        return TrimmedSource(adaptive, MemoryBudgetLoadControl.BUDGET_BYTES, MemoryBudgetLoadControl.BACK_BUFFER_MS * 1_000L)
    }

    private fun build(mediaItem: MediaItem): MediaSource {
        // A downloaded video plays from the phone alone (Downloads.kt), with or without a connection.
        Downloads.mediaSource(mediaItem)?.let { return it }
        val info = StreamCache.get(mediaItem.mediaId) ?: return unresolved.createMediaSource(mediaItem)
        if (StreamSelection.isLive(info)) return liveSource(info, mediaItem)
        val postLive = info.streamType == org.schabi.newpipe.extractor.stream.StreamType.POST_LIVE_STREAM
        val picked = StreamSelection.pick(info, mediaItem.mediaId)
        val trackNote = picked.audio?.audioTrackId?.let { " [$it]" }.orEmpty()
        if (StreamCache.playsHls(mediaItem.mediaId)) {
            AppLog.i("Skipii", "media source ${mediaItem.mediaId}: YouTube's HLS playlist (direct links refused), ${QualityPreference.height?.let { "${it}p" } ?: "Auto"}$trackNote")
            return HlsMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(MediaLoadPolicy)
                .setPlaylistParserFactory(FilteredHlsParsers { HlsChoice.keep(it, QualityPreference.height, picked.audio?.audioTrackId) })
                .createMediaSource(mediaItem.buildUpon().setUri(info.hlsUrl).setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8).build())
        }
        // A live stream that just ended: its segments play from manifests made with the links (PostLiveManifests);
        // without them, YouTube's own manifest still plays, with a stall for fresh links every so often.
        if (postLive && info.dashMpdUrl.isNotBlank() &&
            (picked.video == null || picked.audio == null || PostLiveManifests.cached(picked.video) == null || PostLiveManifests.cached(picked.audio) == null)
        ) {
            AppLog.i("Skipii", "media source ${mediaItem.mediaId}: YouTube's manifest (live stream that just ended)")
            return DashMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(MediaLoadPolicy).createMediaSource(
                mediaItem.buildUpon().setUri(info.dashMpdUrl).setMimeType(androidx.media3.common.MimeTypes.APPLICATION_MPD).build(),
            )
        }
        // Auto: every quality as one adaptive set. A chosen quality stays pinned below.
        if (QualityPreference.height == null && picked.audio != null) {
            val adaptive = adaptiveVideo(info, mediaItem)
            if (adaptive != null) {
                AppLog.i("Skipii", "media source ${mediaItem.mediaId}: adaptive video ${StreamSelection.autoLadder(info).joinToString("/") { "${it.height}" }}p + audio itag ${picked.audio.itag}$trackNote")
                return MergingMediaSource(true, true, adaptive, source(picked.audio, info.duration, mediaItem))
            }
        }
        AppLog.i(
            "Skipii",
            "media source ${mediaItem.mediaId}: " + if (picked.usesSeparate) "video itag ${picked.video?.itag} (${picked.video?.height}p) + audio itag ${picked.audio?.itag}$trackNote"
            else "combined fallback itag ${picked.muxed?.itag} (${picked.muxed?.height}p); video=${picked.video != null} audio=${picked.audio != null}; " +
                "audio offered: " + info.audioStreams.joinToString { "${it.itag}/${it.format}/${it.deliveryMethod}/url=${it.isUrl}/${it.audioTrackType}" },
        )
        val video = picked.video
        val audio = picked.audio
        return when {
            video != null && audio != null -> MergingMediaSource(
                /* adjustPeriodTimeOffsets = */ true,
                /* clipDurations = */ true,
                source(video, info.duration, mediaItem),
                source(audio, info.duration, mediaItem),
            )
            picked.muxed != null -> source(picked.muxed, info.duration, mediaItem)
            else -> unresolved.createMediaSource(mediaItem)
        }
    }

    /**
     * A stream on air: YouTube's own HLS playlist, kept [LiveOffsetSegments] segments behind the newest (~16 s with
     * 5 s segments, ~4 s for ultra-low latency's 1 s ones). HLS, not the DASH manifest: signed out, the DASH
     * manifest's segment links are refused (HTTP 403) ~45 s after extraction (no PO token) while the HLS ones keep
     * working (probed 2026-11-27, CNN: DASH 403 from 49 s, HLS still 200 at 4 min). The price is the rewind window:
     * HLS reaches back as far as the stream's playlist does (~1 h on CNN / FOX, ~35 s on ABC), DASH 4 h. DASH only
     * when there's no HLS. Auto adapts over every quality; a picked one and the decoder's limits filter the
     * playlist as it's read ([LiveHlsParsers], [LiveQualityParser]).
     */
    private fun liveSource(info: org.schabi.newpipe.extractor.stream.StreamInfo, mediaItem: MediaItem): MediaSource {
        val segmentSec = (info.videoOnlyStreams + info.audioStreams).firstNotNullOfOrNull { it.itagItem?.targetDurationSec?.takeIf { s -> s > 0 } } ?: 5
        val config = MediaItem.LiveConfiguration.Builder()
            .setTargetOffsetMs(segmentSec * LiveOffsetSegments * 1000L + 1_000L)
            .build()
        val height = QualityPreference.height
        val quality = height?.let { "${it}p" } ?: "Auto"
        if (info.hlsUrl.isNotBlank()) {
            AppLog.i("Skipii", "media source ${mediaItem.mediaId}: live, YouTube's HLS playlist (${segmentSec}s segments, ${config.targetOffsetMs / 1000}s behind the edge, $quality)")
            return HlsMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(MediaLoadPolicy)
                .setPlaylistParserFactory(FilteredHlsParsers { keepLive(it, height) })
                .createMediaSource(
                    mediaItem.buildUpon().setUri(info.hlsUrl).setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8).setLiveConfiguration(config).build(),
                )
        }
        AppLog.i("Skipii", "media source ${mediaItem.mediaId}: live, YouTube's DASH manifest (no HLS; ${segmentSec}s segments, $quality)")
        return DashMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(MediaLoadPolicy)
            .setManifestParser(LiveQualityParser(height))
            .createMediaSource(
                mediaItem.buildUpon().setUri(info.dashMpdUrl).setMimeType(androidx.media3.common.MimeTypes.APPLICATION_MPD).setLiveConfiguration(config).build(),
            )
    }

    /**
     * One DASH adaptation set holding every rung of the Auto ladder. NewPipe generates a
     * manifest per stream; their single representations are lifted into one set so the
     * player can start low and switch up at segment boundaries.
     */
    private fun adaptiveVideo(info: org.schabi.newpipe.extractor.stream.StreamInfo, mediaItem: MediaItem, ceiling: Int = Int.MAX_VALUE): MediaSource? {
        val durationSec = info.duration.takeIf { it > 0 } ?: return null
        val manifests = StreamSelection.autoLadder(info).filter { StreamSelection.side(it) <= ceiling }.mapNotNull { stream ->
            runCatching {
                val xml = manifestXml(stream, durationSec) ?: return@mapNotNull null
                DashManifestParser().parse(Uri.parse(stream.content), ByteArrayInputStream(xml.toByteArray()))
            }.getOrNull()
        }
        if (manifests.size < 2) return null
        val representations = manifests.map { it.getPeriod(0).adaptationSets[0].representations[0] }
        val base = manifests.first()
        val manifest = DashManifest(
            base.availabilityStartTimeMs, base.durationMs, base.minBufferTimeMs, false,
            C.TIME_UNSET, C.TIME_UNSET, C.TIME_UNSET, C.TIME_UNSET, null, null, null, null,
            listOf(Period("0", 0, listOf(AdaptationSet(0, C.TRACK_TYPE_VIDEO, representations, emptyList(), emptyList(), emptyList())))),
        )
        return DashMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(MediaLoadPolicy).createMediaSource(manifest, mediaItem)
    }

    /** A one-stream DASH manifest: segments of a just-ended live stream (made ahead, [PostLiveManifests]) or byte ranges of a plain link. */
    private fun manifestXml(stream: Stream, durationSec: Long): String? =
        if (StreamSelection.isPostLive(stream)) PostLiveManifests.cached(stream)
        else YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(stream.content, stream.itagItem!!, durationSec)

    private fun source(stream: Stream, durationSec: Long, mediaItem: MediaItem): MediaSource {
        val url = stream.content
        val itag = stream.itagItem
        if (itag != null && durationSec > 0) {
            val dash = runCatching {
                val xml = manifestXml(stream, durationSec)!!
                val manifest = DashManifestParser().parse(Uri.parse(url), ByteArrayInputStream(xml.toByteArray()))
                DashMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(MediaLoadPolicy).createMediaSource(manifest, mediaItem)
            }.getOrNull()
            if (dash != null) return dash
        }
        // Manifest generation failed: plain progressive still plays, just less efficiently.
        return ProgressiveMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(MediaLoadPolicy)
            .createMediaSource(mediaItem.buildUpon().setUri(url).build())
    }
}

/** How many segments behind the newest a live stream plays (YouTube's own player sits about that far back). */
private const val LiveOffsetSegments = 3

/**
 * Reads a live manifest keeping, of the video, only the picked quality (the nearest below it, else the smallest)
 * and nothing the decoder refused ([DecoderLimits]); [height] null = Auto, every quality the decoder takes.
 * Audio is kept whole. Media3 reads the manifest again every few seconds, so this runs each time.
 */
@OptIn(UnstableApi::class)
private class LiveQualityParser(private val height: Int?) : ParsingLoadable.Parser<DashManifest> {
    private val inner = DashManifestParser()

    override fun parse(uri: Uri, inputStream: java.io.InputStream): DashManifest {
        val manifest = inner.parse(uri, inputStream)
        val keys = ArrayList<StreamKey>()
        for (p in 0 until manifest.periodCount) {
            manifest.getPeriod(p).adaptationSets.forEachIndexed { g, set ->
                val reps = set.representations
                if (reps.isEmpty()) return@forEachIndexed
                if (set.type != C.TRACK_TYPE_VIDEO) { reps.indices.forEach { keys += StreamKey(p, g, it) }; return@forEachIndexed }
                fun side(i: Int) = reps[i].format.let { f -> if (f.width > 0 && f.height > 0) minOf(f.width, f.height) else f.height }
                val allowed = reps.indices.filter { DecoderLimits.allows(side(it), reps[it].format.frameRate.takeIf { r -> r > 0 }?.let { r -> kotlin.math.round(r).toInt() } ?: 30) }
                    .ifEmpty { listOf(reps.indices.minBy { side(it) }) }
                val kept = if (height == null) allowed else {
                    val best = allowed.map(::side).filter { it <= height }.maxOrNull() ?: allowed.minOf(::side)
                    allowed.filter { side(it) == best }
                }
                kept.forEach { keys += StreamKey(p, g, it) }
            }
        }
        return manifest.copy(keys)
    }
}

/**
 * The live rules the player itself needs: a stream left paused until its spot fell out of the rewind window
 * (BEHIND_LIVE_WINDOW) goes back to live instead of failing — at most [MAX_RECOVERIES] times a minute, else the error
 * stands (Neon: a dead playlist would bounce forever); the UI keeps its spinner meanwhile ([StreamRecovery.recovering]).
 * And a speed above 1× that has caught up with the live edge drops to 1× (nothing ahead to play faster; it would stall).
 */
@OptIn(UnstableApi::class)
private class LiveGuard(private val player: ExoPlayer) : Player.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val recoveries = ArrayDeque<Long>()
    private var recovering: String? = null
    private val check = object : Runnable {
        override fun run() {
            if (!player.isPlaying) return
            if (player.isCurrentMediaItemLive) LiveEdgeWatch.note(player.currentMediaItem?.mediaId, player.liveBehindMs())
            if (player.isCurrentMediaItemLive && player.playbackParameters.speed > 1f && player.liveBehindMs() < 2_000L) {
                AppLog.i("Skipii", "live: caught up with the edge at ${player.playbackParameters.speed}×; back to 1×")
                player.setPlaybackSpeed(1f)
            }
            main.postDelayed(this, 1_000L)
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        recovering?.let { if (StreamRecovery.recovering == it) StreamRecovery.recovering = null }
        recovering = null
        if (error.errorCode != PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) return
        val id = player.currentMediaItem?.mediaId ?: return
        val now = android.os.SystemClock.elapsedRealtime()
        while (recoveries.isNotEmpty() && now - recoveries.first() > 60_000L) recoveries.removeFirst()
        if (recoveries.size >= MAX_RECOVERIES) {
            AppLog.w("Skipii", "live: $id keeps falling out of its rewind window; giving up")
            return
        }
        recoveries.addLast(now)
        AppLog.i("Skipii", "live: $id fell out of the rewind window; back to live")
        recovering = id
        StreamRecovery.failed = null
        StreamRecovery.recovering = id
        player.seekToDefaultPosition()
        player.prepare()
    }

    override fun onPlaybackStateChanged(state: Int) {
        if (state == Player.STATE_READY || state == Player.STATE_ENDED || (state == Player.STATE_IDLE && player.playerError == null)) clearRecovering()
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        // A seek moves the spot at once (a rewind into a refused segment errors before the next note).
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            if (player.isCurrentMediaItemLive) LiveEdgeWatch.note(player.currentMediaItem?.mediaId, player.liveBehindMs()) else LiveEdgeWatch.clear()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady) LiveEdgeWatch.clear()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        LiveEdgeWatch.clear()
        if (mediaItem?.mediaId != recovering) clearRecovering()
        recoveries.clear()
        main.removeCallbacks(check)
        if (player.isPlaying) main.postDelayed(check, 1_000L)
    }

    private fun clearRecovering() {
        recovering?.let { if (StreamRecovery.recovering == it) StreamRecovery.recovering = null }
        recovering = null
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        main.removeCallbacks(check)
        if (isPlaying) main.postDelayed(check, 1_000L)
    }

    fun release() {
        main.removeCallbacks(check)
    }

    private companion object {
        const val MAX_RECOVERIES = 3
    }
}

/** Reads an HLS multivariant playlist through [keep] ([keepLive], [HlsChoice.keep]); media playlists as they come. */
@OptIn(UnstableApi::class)
private class FilteredHlsParsers(
    private val keep: (androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist) -> androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist,
) : androidx.media3.exoplayer.hls.playlist.HlsPlaylistParserFactory {
    private val inner = androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistParserFactory()

    override fun createPlaylistParser(): ParsingLoadable.Parser<androidx.media3.exoplayer.hls.playlist.HlsPlaylist> = filtered(inner.createPlaylistParser())

    override fun createPlaylistParser(
        multivariantPlaylist: androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist,
        previousMediaPlaylist: androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist?,
    ): ParsingLoadable.Parser<androidx.media3.exoplayer.hls.playlist.HlsPlaylist> = inner.createPlaylistParser(multivariantPlaylist, previousMediaPlaylist)

    private fun filtered(parser: ParsingLoadable.Parser<androidx.media3.exoplayer.hls.playlist.HlsPlaylist>) =
        ParsingLoadable.Parser<androidx.media3.exoplayer.hls.playlist.HlsPlaylist> { uri, input ->
            val playlist = parser.parse(uri, input)
            if (playlist is androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist) keep(playlist) else playlist
        }
}

/**
 * Of a live playlist's variants, the picked quality (nearest below, else the smallest) and nothing the decoder
 * refused ([DecoderLimits]); [height] null = Auto. Every audio rendition stays; the subtitle group goes (YouTube's
 * live WebVTT segments came back empty, probed 2026-11-27).
 */
@OptIn(UnstableApi::class)
private fun keepLive(p: androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist, height: Int?): androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist {
        val variants = p.variants
        fun side(i: Int) = variants[i].format.let { f -> if (f.width > 0 && f.height > 0) minOf(f.width, f.height) else f.height }
        val allowed = variants.indices.filter { side(it) <= 0 || DecoderLimits.allows(side(it), variants[it].format.frameRate.takeIf { r -> r > 0 }?.let { r -> kotlin.math.round(r).toInt() } ?: 30) }
            .ifEmpty { variants.indices.toList() }
        val kept = if (height == null) allowed else {
            val sides = allowed.map(::side).filter { it > 0 }
            val best = sides.filter { it <= height }.maxOrNull() ?: sides.minOrNull()
            allowed.filter { side(it) == best }.ifEmpty { allowed }
        }
        val keys = ArrayList<StreamKey>()
        kept.forEach { keys += StreamKey(androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist.GROUP_INDEX_VARIANT, it) }
        p.audios.indices.forEach { keys += StreamKey(androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist.GROUP_INDEX_AUDIO, it) }
        return p.copy(keys)
}
