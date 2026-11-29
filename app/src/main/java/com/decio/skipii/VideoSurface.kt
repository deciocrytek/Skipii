package com.decio.skipii

import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
 * The video, in a [SurfaceView] so SurfaceFlinger / Hardware Composer (HWC) can composite
 * decoded video frames directly as a hardware overlay without GPU-compositing every frame
 * into the app's UI window.
 */
@Composable
fun VideoSurface(player: Player?, modifier: Modifier = Modifier, visible: Boolean = true) {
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
                        val s = holder.surface
                        if (s.isValid) {
                            currentPlayer?.setVideoSurface(s)
                        }
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        hasSurface = false
                        val destroyed = holder.surface
                        PlaybackService.clearVideoSurfaceSync(destroyed)
                        currentPlayer?.clearVideoSurface(destroyed)
                    }
                })
            }
        },
        update = { view ->
            val targetVis = if (visible) View.VISIBLE else View.INVISIBLE
            if (view.visibility != targetVis) view.visibility = targetVis
        },
    )

    DisposableEffect(player) {
        val s = surfaceView?.holder?.surface
        if (player != null && hasSurface && s != null && s.isValid) {
            player.setVideoSurface(s)
        }
        onDispose {
            val disposedSurface = surfaceView?.holder?.surface
            if (player != null && disposedSurface != null) {
                player.clearVideoSurface(disposedSurface)
            }
        }
    }
}
