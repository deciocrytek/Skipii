package com.decio.skipii

import android.graphics.SurfaceTexture
import android.os.Build
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player

/** The app's single shared video surface (see SkipiiApp). */
val LocalVideoSurface = androidx.compose.runtime.staticCompositionLocalOf<@Composable (Modifier) -> Unit> { { m -> VideoSurface(null, m) } }

/** Draws nothing: where the video must not show (picture-in-picture shows it elsewhere). */
val NoVideoSurface: @Composable (Modifier) -> Unit = {}

/**
 * Which view the main player's picture goes into (PR #106, 2026-11-29).
 *
 * Android 13+: a [SurfaceView]. The display hardware shows the frames itself (a hardware overlay), so the
 * app no longer redraws its window for every video frame: measured 4–15× fewer screen redraws and a large
 * drop in CPU while playing. Its rounded corners, scale and fades follow the app's own drawing reliably
 * only from 13 on. Android 12 and older keep the TextureView the app used before (Derek), which copies
 * every frame through the app's own drawing but always matches the morph exactly.
 *
 * Debug builds: `adb shell setprop debug.skipii.texture 1` (then restart the app) uses the TextureView on
 * any Android, to test the older phones' path on a new emulator.
 */
object VideoViews {
    val surfaceView: Boolean by lazy { Build.VERSION.SDK_INT >= 33 && !forcedTexture() }

    private fun forcedTexture(): Boolean = BuildConfig.DEBUG && runCatching {
        Runtime.getRuntime().exec(arrayOf("getprop", "debug.skipii.texture")).inputStream.bufferedReader().use { it.readText().trim() == "1" }
    }.getOrDefault(false)
}

/** What the SurfaceView shows (Android 13+). Main thread only. */
object VideoFrames {
    /**
     * False from the moment a SurfaceView gets a new (empty) surface until the player draws into it: moved while
     * the video is ended or not yet prepared, nothing ever comes, and the thumbnail covers the black instead
     * ([PlayerState.coversPicture]). Set by the player's first-frame event.
     */
    var surfaceHasFrame by mutableStateOf(true)
}

/** The main video. [visible] false (audio only) hides it; only the SurfaceView needs that (see [VideoViews]). */
@Composable
fun VideoSurface(player: Player?, modifier: Modifier = Modifier, visible: Boolean = true) {
    if (VideoViews.surfaceView) SurfaceVideo(player, modifier, visible) else TextureVideo(player, modifier)
}

/**
 * The video in a [SurfaceView] (Android 13+). Moving it between player / fullscreen / mini-player detaches it,
 * which destroys its surface: [SurfaceHolder.Callback.surfaceCreated] points the player at the new one at once
 * (the decoder switches output without restarting), and [SurfaceHolder.Callback.surfaceDestroyed] lets go of the
 * old one on the engine itself before returning ([PlaybackService.clearVideoSurfaceSync]): the controller's own
 * clear only arrives later, and a decoder still writing to a dead surface throws.
 * It stays VISIBLE while the picture is stale (a thumbnail covers it, VideoContent / MiniPlayer), or the first
 * new frame would never render and the stale flag never clear; INVISIBLE only for audio only.
 */
@Composable
private fun SurfaceVideo(player: Player?, modifier: Modifier, visible: Boolean) {
    val currentPlayer by rememberUpdatedState(player)
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var hasSurface by remember { mutableStateOf(false) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).apply {
                clipToOutline = true
                surfaceView = this
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        hasSurface = true
                        VideoFrames.surfaceHasFrame = false
                        val s = holder.surface
                        if (s.isValid) currentPlayer?.setVideoSurface(s)
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        hasSurface = false
                        val destroyed = holder.surface
                        PlaybackService.clearVideoSurfaceSync(destroyed)
                        currentPlayer?.clearVideoSurface(destroyed)
                    }
                })
                // The surface must follow the view's size. Moved by movableContentOf without leaving the window (the
                // window rebuilt with the player open: the video lands in the mini-player first, then the player
                // snaps open), a SurfaceView kept the size its surface was made at, and every frame after that
                // was drawn at the mini-player's size in the stage's corner (found 2026-11-29: dark mode switch).
                // Asking for the view's own size each time it changes puts the surface right.
                addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or, ob ->
                    val w = r - l; val h = b - t
                    if (w > 0 && h > 0 && (w != or - ol || h != ob - ot)) (v as SurfaceView).holder.setFixedSize(w, h)
                }
            }
        },
        update = { view ->
            val targetVis = if (visible) View.VISIBLE else View.INVISIBLE
            if (view.visibility != targetVis) view.visibility = targetVis
        },
    )

    DisposableEffect(player) {
        val s = surfaceView?.holder?.surface
        if (player != null && hasSurface && s != null && s.isValid) player.setVideoSurface(s)
        onDispose {
            val disposedSurface = surfaceView?.holder?.surface
            if (player != null && disposedSurface != null) player.clearVideoSurface(disposedSurface)
        }
    }
}

/**
 * The one surface the decoder draws into on Android 12 and older, kept alive for the whole process.
 *
 * Why: a TextureView destroys its SurfaceTexture whenever it leaves the window (moving it
 * from the full player to the mini-player does exactly that). The decoder then loses its
 * output, is rebuilt, and waits for the next keyframe — seconds of frozen picture, the
 * "flash" when minimizing. Here the SurfaceTexture is never released (the destroy callback
 * returns false) and is handed back to whichever TextureView shows the video next, so the
 * player's surface never changes and playback never notices a move.
 */
object SharedVideoTexture {
    var texture: SurfaceTexture? = null
        private set
    var surface: Surface? = null
        private set
    /** Bumped when the surface first exists, so players can be pointed at it. */
    var version by mutableIntStateOf(0)
        private set

    fun adopt(view: TextureView, fresh: SurfaceTexture) {
        val kept = texture
        if (kept == null) {
            texture = fresh
            surface = Surface(fresh)
            version++
        } else if (kept !== fresh) {
            // The view made a new one on re-attach: swap ours back in (releases the new one).
            runCatching { view.setSurfaceTexture(kept) }
                .onFailure { AppLog.w("Skipii", "couldn't re-attach the video texture", it) }
        }
    }
}

/**
 * The video in a TextureView this app owns (Android 12 and older, see [VideoViews]). All TextureViews show
 * [SharedVideoTexture]; the player's output surface is set once and never cleared while the app runs.
 */
@Composable
private fun TextureVideo(player: Player?, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            TextureView(context).apply {
                // A view created after the texture exists shows it straight away.
                SharedVideoTexture.texture?.let { runCatching { setSurfaceTexture(it) } }
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) = SharedVideoTexture.adopt(this@apply, st)
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
                    // Never let the view release it: the next view (or this one, re-attached) reuses it.
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = st !== SharedVideoTexture.texture
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        // Before the hardware layer is built, so it adopts the kept texture.
                        val kept = SharedVideoTexture.texture ?: return
                        if (surfaceTexture !== kept) runCatching { setSurfaceTexture(kept) }
                    }
                    override fun onViewDetachedFromWindow(v: View) {}
                })
            }
        },
    )
    val version = SharedVideoTexture.version
    LaunchedEffect(player, version) {
        val surface = SharedVideoTexture.surface ?: return@LaunchedEffect
        player?.setVideoSurface(surface)
    }
}
