package com.decio.skipii

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.text.TextUtils
import android.util.Rational
import android.view.View
import androidx.activity.ComponentActivity
import androidx.core.app.MultiWindowModeChangedInfo
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.lifecycle.Lifecycle
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Decides the activity's orientation, YouTube-style:
 *  - Only the open player may rotate; tabs and the mini-player stay portrait.
 *  - With the player open, it follows the phone (and the system rotation lock), but never
 *    upside down: USER, not FULL_USER, which allowed reverse portrait (Derek, 2026-10-10).
 *  - The fullscreen button forces landscape even while the phone is upright, and lets go
 *    once the phone is physically turned, so turning it back later exits naturally. The
 *    exit button does the mirror image.
 *  - Split screen (any multi-window mode) gets a pane, not the phone: locking the orientation
 *    there only letterboxed the app into a grey-barred box when the pane was wider than tall
 *    (Derek, 2026-10-23). It asks for nothing and lays out in the pane's own shape, and
 *    fullscreen fills the pane: on by itself in a wide pane (as turning the phone does), and
 *    the button / swipe up / Back toggle it either way.
 *  - A vertical video (taller than wide; GitHub issues #20/#22) goes fullscreen UPRIGHT: the
 *    button / swipe up keep the phone portrait and fill the screen. Turning the phone sideways
 *    then makes it ordinary landscape fullscreen (and turning it back exits, as usual).
 *  - A near-square phone ([onSquareScreen]: keyboard phones like the Titan 2 Elite; GitHub #38)
 *    does the same for every video: there's next to nothing to gain from turning it, and its owners
 *    hold it upright. Turning it sideways still gives landscape fullscreen.
 *  - Folding or unfolding (another screen) starts over from how the phone is held: a landscape
 *    forced on the inner screen kept the cover screen sideways in fullscreen while it was held
 *    upright, and only turning the phone sideways and back (with auto-rotate on) let go
 *    (Z Fold 6 user, 2026-11-02).
 *  - A large screen (tablet, open foldable; Adaptive.kt) is never held portrait and is laid out for
 *    whichever way it's turned (the two-pane player, Rail 3). Turning it isn't fullscreen there:
 *    as in split screen, the button / swipe up / Back toggle it, and it carries on across a turn
 *    and from the cover screen to the open one.
 *  - Leaving landscape fullscreen (swipe down, the button, Back) holds the player upright for
 *    [ExitRotationHoldMs] whatever the phone does: the phone is still sideways at that moment, and
 *    it used to turn straight back into fullscreen before it could be turned upright (Derek,
 *    2026-11-26). Going fullscreen again on purpose (button / swipe up) ends the hold.
 */
@Stable
class OrientationController(private val activity: ComponentActivity) {
    private enum class Forced { Landscape, Portrait }

    private var forced by mutableStateOf<Forced?>(null)
    private var playerOpen = false

    var multiWindow by mutableStateOf(activity.isInMultiWindowMode)
        private set
    /** A tablet or an open foldable's inner screen ([onLargeScreen]). */
    var largeScreen by mutableStateOf(activity.onLargeScreen())
        private set
    /** The pane's or the large screen's own shape decides, not the phone's: fullscreen is a choice there. */
    private val free get() = multiWindow || largeScreen
    /** Split screen: fullscreen chosen with the button; null follows the pane's shape. */
    private var paneFullscreen by mutableStateOf<Boolean?>(null)
    /** A near-square phone ([onSquareScreen]): fullscreen stays upright for every video. */
    private var squareScreen by mutableStateOf(activity.onSquareScreen())
    /** Fullscreen in portrait, for a vertical video or a square screen; dropped once the window turns landscape. */
    private var portraitFullscreen by mutableStateOf(false)
    /** Until this uptime the open player stays portrait (left landscape fullscreen just now). */
    private var holdUntil = 0L
    private val holdHandler = Handler(Looper.getMainLooper())
    private val holdEnded = Runnable { apply() }
    private val holding get() = SystemClock.uptimeMillis() < holdUntil

    private val listener = object : OrientationEventListener(activity) {
        override fun onOrientationChanged(degrees: Int) {
            if (degrees == ORIENTATION_UNKNOWN) return
            val physicallyLandscape = degrees in 60..120 || degrees in 240..300
            val physicallyPortrait = degrees <= 30 || degrees >= 330
            when {
                // Only release a forced landscape when auto-rotate is on; with the rotation
                // lock on, releasing would snap straight back to portrait.
                forced == Forced.Landscape && physicallyLandscape && autoRotateOn() -> forced = null
                forced == Forced.Portrait && physicallyPortrait -> forced = null
            }
        }
    }

    private fun autoRotateOn() =
        Settings.System.getInt(activity.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

    /** Whether the open player shows fullscreen; [landscape] is the window's (pane's) shape. */
    fun showsFullscreen(playerOpen: Boolean, landscape: Boolean): Boolean = when {
        !playerOpen -> false
        // Audio only has no picture to fill the pane with.
        multiWindow -> !AudioOnly.enabled && (paneFullscreen ?: landscape)
        largeScreen -> !AudioOnly.enabled && paneFullscreen == true
        else -> landscape || (portraitFullscreen && !AudioOnly.enabled)
    }

    /** [vertical]: the video is taller than wide, so fullscreen stays portrait (as on a square screen). */
    fun enterFullscreen(vertical: Boolean) {
        endHold()
        when {
            free -> paneFullscreen = true
            vertical || squareScreen -> portraitFullscreen = true
            else -> forced = Forced.Landscape
        }
        // Asked for at once: left to Bind's effect, the turn waited for the next frame to be composed
        // and drawn first (35–145 ms after letting go of a swipe, GitHub #94).
        apply()
    }

    fun exitFullscreen() {
        when {
            free -> paneFullscreen = false
            portraitFullscreen -> portraitFullscreen = false
            else -> {
                forced = Forced.Portrait
                holdUntil = SystemClock.uptimeMillis() + ExitRotationHoldMs
                holdHandler.removeCallbacks(holdEnded)
                holdHandler.postDelayed(holdEnded, ExitRotationHoldMs)
            }
        }
        // The system bars come back BEFORE the turn is asked for (GitHub #94). Android freezes the
        // screen while it turns and waits for the portrait frame; bars shown only once that frame was
        // composed (SystemBarsHidden) changed the insets and cost it a second frame. Measured on the
        // release build: letting go → the turn starting ~510 ms before, ~375 ms with this and apply().
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).show(WindowInsetsCompat.Type.systemBars())
        apply()
    }

    fun setPlayerOpen(open: Boolean) {
        playerOpen = open
        if (!open) { forced = null; paneFullscreen = null; portraitFullscreen = false }
        apply()
    }

    fun apply() {
        activity.requestedOrientation = when {
            free -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            !playerOpen -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            holding -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            forced == Forced.Landscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            forced == Forced.Portrait -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_USER
        }
    }

    private fun endHold() {
        holdUntil = 0L
        holdHandler.removeCallbacks(holdEnded)
    }

    @Composable
    fun Bind(playerOpen: Boolean, landscape: Boolean) {
        DisposableEffect(Unit) {
            if (listener.canDetectOrientation()) listener.enable()
            val windowListener = Consumer<MultiWindowModeChangedInfo> { info ->
                multiWindow = info.isInMultiWindowMode
                forced = null
            }
            activity.addOnMultiWindowModeChangedListener(windowListener)
            onDispose {
                listener.disable()
                endHold()
                activity.removeOnMultiWindowModeChangedListener(windowListener)
            }
        }
        // A pane that changes shape (the divider dragged) starts over from its new shape. A large
        // screen just turned keeps what was chosen.
        LaunchedEffect(landscape, multiWindow) {
            if (multiWindow || !largeScreen) paneFullscreen = null
            // Turned sideways: from here it's landscape fullscreen, which turning back exits.
            if (landscape || multiWindow) portraitFullscreen = false
        }
        // Another screen (fold / unfold): no forced side. Not the smallest width: on the near-square
        // inner screen that changes with rotation too (the system bars come off it).
        val config = LocalConfiguration.current
        val screen = remember(config.screenWidthDp, config.screenHeightDp, config.densityDpi) { activity.screenSides() }
        // Fullscreen as it was just before the screen changed: the open screen carries it on.
        val wasFullscreen = remember { booleanArrayOf(false) }
        LaunchedEffect(screen) {
            forced = null
            val large = activity.onLargeScreen()
            if (large && !largeScreen) paneFullscreen = if (wasFullscreen[0]) true else null
            largeScreen = large
            squareScreen = activity.onSquareScreen()
        }
        SideEffect { wasFullscreen[0] = showsFullscreen(playerOpen, landscape) }
        LaunchedEffect(playerOpen, forced, multiWindow, largeScreen) { setPlayerOpen(playerOpen) }
    }
}

/** How long leaving landscape fullscreen keeps the player upright, so the phone can be turned without it coming back. */
const val ExitRotationHoldMs = 5_000L

@Composable
fun rememberOrientationController(activity: ComponentActivity) = remember(activity) { OrientationController(activity) }

/** Hides the status and navigation bars while [hidden]; a swipe from the edge peeks them. */
@Composable
fun SystemBarsHidden(hidden: Boolean) {
    val view = LocalView.current
    DisposableEffect(hidden) {
        val window = (view.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, view)
        if (hidden) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

internal enum class PipActionKind { Previous, PlayPause, Next }

/**
 * Action order to hand `PictureInPictureParams.Builder.setActions`: AOSP's `pip_menu.xml` puts
 * `actions_group` in a plain horizontal `LinearLayout` with no `layoutDirection="ltr"`, so on
 * RTL devices (Arabic, Hebrew, Persian, Urdu) System UI's own `[prev, play/pause, next]` list
 * lays out right-to-left as `▶| ▶ |◀`. Passing `[next, play/pause, prev]` restores `|◀ ▶ ▶|` (#117).
 */
internal fun pipActionOrder(systemRtl: Boolean): List<PipActionKind> =
    if (systemRtl) listOf(PipActionKind.Next, PipActionKind.PlayPause, PipActionKind.Previous)
    else listOf(PipActionKind.Previous, PipActionKind.PlayPause, PipActionKind.Next)

/**
 * Whether System UI lays out the PiP menu right-to-left: it follows the PHONE's language, never the one
 * picked for Skipii (an English phone with Skipii in Arabic must keep the usual order).
 */
internal fun systemLayoutIsRtl(): Boolean =
    TextUtils.getLayoutDirectionFromLocale(AppLanguage.phoneLocale) == View.LAYOUT_DIRECTION_RTL

/** Receives taps on Skipii's PiP control buttons ([PipController]) and forwards them to [PlaybackService]. */
class PipControlsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PlaybackService.handlePipAction(intent.action)
    }

    companion object {
        const val ACTION_PREV = "com.skipii.pip.PREV"
        const val ACTION_PLAY_PAUSE = "com.skipii.pip.PLAY_PAUSE"
        const val ACTION_NEXT = "com.skipii.pip.NEXT"
    }
}

/**
 * Picture-in-picture (Derek, 2026-10-10): the button beside the quality pill shrinks the app
 * into a floating window that shows only the video; its play/pause come from the media
 * session (or explicit [RemoteAction]s on RTL devices to work around System UI's RTL layout of
 * `actions_group`, GitHub #117). Expanding the window brings the player back; closing it pauses,
 * as YouTube does.
 */
@Stable
class PipController(private val activity: ComponentActivity) {
    var active by mutableStateOf(activity.isInPictureInPictureMode)
        private set
    // Android 7 has picture-in-picture on TVs only, without the window shapes Skipii asks for: off there.
    val supported = Build.VERSION.SDK_INT >= 26 &&
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    /** The video's bounds in the window, so the floating window grows out of it. */
    var videoBounds: Rect? = null

    private var playing = false
    private var canPrevious = false
    private var canNext = false
    private var autoEnter = false

    /** False when the system refused (PiP switched off for the app in Settings). */
    fun enter(videoAspect: Float): Boolean {
        if (!supported || Build.VERSION.SDK_INT < 26) return false
        val builder = params(videoAspect, systemLayoutIsRtl())
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(autoEnter)
        return activity.enterPictureInPictureMode(builder.build())
    }

    @androidx.annotation.RequiresApi(26)
    private fun params(videoAspect: Float, systemRtl: Boolean): PictureInPictureParams.Builder {
        // Android accepts 1:2.39 to 2.39:1; anything outside it would throw.
        val ratio = videoAspect.coerceIn(0.42f, 2.38f)
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
            .apply {
                videoBounds?.let { b -> setSourceRectHint(android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())) }
                if (systemRtl) setActions(buildActions(systemRtl = true))
            }
    }

    @androidx.annotation.RequiresApi(26)
    private fun buildActions(systemRtl: Boolean): List<RemoteAction> =
        pipActionOrder(systemRtl).map { kind ->
            when (kind) {
                PipActionKind.Previous -> remoteAction(
                    iconRes = R.drawable.ic_pip_previous,
                    label = str(androidx.media3.session.R.string.media3_controls_seek_to_previous_description),
                    action = PipControlsReceiver.ACTION_PREV,
                    requestCode = 1,
                    enabled = canPrevious,
                )
                PipActionKind.PlayPause -> remoteAction(
                    iconRes = if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
                    label = str(
                        if (playing) androidx.media3.session.R.string.media3_controls_pause_description
                        else androidx.media3.session.R.string.media3_controls_play_description,
                    ),
                    action = PipControlsReceiver.ACTION_PLAY_PAUSE,
                    requestCode = 2,
                    enabled = true,
                )
                PipActionKind.Next -> remoteAction(
                    iconRes = R.drawable.ic_pip_next,
                    label = str(androidx.media3.session.R.string.media3_controls_seek_to_next_description),
                    action = PipControlsReceiver.ACTION_NEXT,
                    requestCode = 3,
                    enabled = canNext,
                )
            }
        }

    @androidx.annotation.RequiresApi(26)
    private fun remoteAction(iconRes: Int, label: String, action: String, requestCode: Int, enabled: Boolean): RemoteAction {
        val pending = PendingIntent.getBroadcast(
            activity,
            requestCode,
            Intent(activity, PipControlsReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return RemoteAction(Icon.createWithResource(activity, iconRes), label, label, pending).apply {
            isEnabled = enabled
        }
    }

    /**
     * Picture-in-picture by itself (#42, [AutoPip]): while [wanted] (a video playing with its picture),
     * leaving the app turns it into the floating window. Android 12+ does it as part of the swipe home
     * (auto-enter); older versions on the user-leave hint (Home / Recents pressed). Also keeps the
     * RTL-corrected PiP buttons (#117) in sync with playback state.
     */
    @Composable
    fun AutoEnter(
        wanted: Boolean,
        videoAspect: Float,
        playing: Boolean = false,
        canPrevious: Boolean = false,
        canNext: Boolean = false,
    ) {
        if (!supported) return
        val currentWanted by rememberUpdatedState(wanted)
        val currentAspect by rememberUpdatedState(videoAspect)
        // Asked again only when the configuration changes (the phone's language with it): it's a call to the system.
        val configuration = LocalConfiguration.current
        val systemRtl = remember(configuration) { systemLayoutIsRtl() }
        this.playing = playing
        this.canPrevious = canPrevious
        this.canNext = canNext
        this.autoEnter = wanted
        val actionsKey = if (systemRtl) Triple(playing, canPrevious, canNext) else null
        if (Build.VERSION.SDK_INT >= 31) {
            LaunchedEffect(wanted, videoAspect, systemRtl, actionsKey) {
                activity.setPictureInPictureParams(params(videoAspect, systemRtl).setAutoEnterEnabled(wanted).build())
            }
        } else if (Build.VERSION.SDK_INT >= 26) {
            LaunchedEffect(videoAspect, systemRtl, actionsKey, active) {
                if (active) activity.setPictureInPictureParams(params(videoAspect, systemRtl).build())
            }
            DisposableEffect(activity) {
                val listener = Runnable { if (currentWanted && !active) enter(currentAspect) }
                activity.addOnUserLeaveHintListener(listener)
                onDispose { activity.removeOnUserLeaveHintListener(listener) }
            }
        }
    }

    @Composable
    fun Bind(onClosed: () -> Unit) {
        DisposableEffect(activity) {
            val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
                active = info.isInPictureInPictureMode
                // Closing the window stops the activity; expanding it doesn't.
                if (!info.isInPictureInPictureMode && !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) onClosed()
            }
            activity.addOnPictureInPictureModeChangedListener(listener)
            onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
        }
    }
}

/** The app's [PipController]; null where there's none (previews). */
val LocalPictureInPicture = staticCompositionLocalOf<PipController?> { null }
