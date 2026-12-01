package com.decio.skipii

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.view.Surface
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/**
 * Big screens (Derek picked "Rail 3", with the Fold's pages swapped — option B — on 2026-11-02;
 * docs/design/large-screens-rail.html and large-screens-rail3-fold.html). A window [wide] enough
 * gets the tab rail on the left, grids, and the two-pane player. On an open book-style foldable
 * the player splits at the fold ([foldX]); half open on a table ([tabletopY]) the video takes the
 * top half and the controls the bottom half.
 */
@Immutable
data class WindowLayout(
    /** At least [WideWindow] across: the rail, grids, the two-pane player. */
    val wide: Boolean = false,
    /** A fold running top to bottom through a wide window, px from its left edge. */
    val foldX: Float? = null,
    /** Half open with the fold running across the window (tabletop): the fold's top and bottom, px. */
    val tabletopY: ClosedFloatingPointRange<Float>? = null,
    /** An Android TV / Google TV: driven by a remote's D-pad, never touched ([TvPlayer], Tv.kt). */
    val tv: Boolean = false,
)

/** Medium width and up (Material's window size classes): the phone layout stops here. */
val WideWindow: Dp = 600.dp

val LocalWindowLayout = compositionLocalOf { WindowLayout() }

@Composable
fun rememberWindowLayout(activity: Activity): WindowLayout {
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp >= WideWindow.value
    val flow = remember(activity) { WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity) }
    val info by flow.collectAsState(initial = null)
    val fold = info?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull()
    val tv = remember(activity) { activity.isTv() }
    return remember(wide, fold, tv) {
        val b = fold?.bounds
        WindowLayout(
            wide = wide,
            foldX = if (wide && fold?.orientation == FoldingFeature.Orientation.VERTICAL && b != null) b.exactCenterX() else null,
            tabletopY = if (fold?.state == FoldingFeature.State.HALF_OPENED && fold.orientation == FoldingFeature.Orientation.HORIZONTAL && b != null) {
                b.top.toFloat()..b.bottom.toFloat()
            } else null,
            tv = tv,
        )
    }
}

/** A television (leanback): Android TV and Google TV both say so in their UI mode. */
fun Context.isTv(): Boolean =
    (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

/** The whole screen the window is on, (short side, long side) in px: the same either way round. */
fun Activity.screenSides(): Pair<Int, Int> {
    val (w, h) = if (Build.VERSION.SDK_INT >= 30) {
        windowManager.maximumWindowMetrics.bounds.let { it.width() to it.height() }
    } else {
        android.graphics.Point().also { @Suppress("DEPRECATION") windowManager.defaultDisplay.getRealSize(it) }.let { it.x to it.y }
    }
    return minOf(w, h) to maxOf(w, h)
}

/** The screen is turned a quarter from its natural way up (the phone held sideways). */
fun Activity.turnedSideways(): Boolean {
    val rotation = if (Build.VERSION.SDK_INT >= 30) display?.rotation else @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation
    return rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
}

/**
 * A tablet or an open foldable (the screen's short side is wide-window size) or a TV (540 dp tall, but it
 * never turns): nothing is held portrait. A TV held portrait was pillarboxed to a phone-shaped strip.
 */
fun Activity.onLargeScreen(): Boolean = isTv() || screenSides().first / resources.displayMetrics.density >= WideWindow.value

/** No more than 4:3 either way round (the Titan 2 Elite is 1080 × 1200, the Ikko Mind One about 1.15): fullscreen keeps the phone upright. */
val SquareScreenRatio = 4f / 3f

/**
 * A near-square phone (Unihertz Titan, keyboard phones; GitHub #38): turning it sideways gains the
 * video almost nothing, so fullscreen stays upright. The whole screen, so the bars don't count.
 */
fun Activity.onSquareScreen(): Boolean = screenSides().let { (short, long) -> short > 0 && long <= short * SquareScreenRatio + 0.5f }

/**
 * The configuration the window's content reads, corrected to the window's real shape when the system's is
 * stale (GitHub #109 / #110). Only while the window runs in a language-wrapped context ([AppLanguage.wrapsWindow],
 * below Android 13 with a language picked in Skipii): a Lenovo K6 Note on Android 7 kept reporting portrait
 * there after the phone turned sideways, so the open player never went fullscreen, while the layout itself
 * (measured from the window) had already turned. The window's own size is the truth: when its shape clearly
 * contradicts the configuration's orientation, the orientation flips and the width and height swap (a near
 * enough stand-in for the turned app area, bars included as before). Never on a near-square screen or in
 * split screen, where the shape says little about how the phone is held.
 */
@Composable
fun WindowShapedConfiguration(activity: Activity, content: @Composable () -> Unit) {
    if (!AppLanguage.wrapsWindow) { content(); return }
    val config = LocalConfiguration.current
    val root = LocalView.current.rootView
    var size by remember(root) { mutableStateOf(root.width to root.height) }
    DisposableEffect(root) {
        val listener = View.OnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ -> size = (right - left) to (bottom - top) }
        root.addOnLayoutChangeListener(listener)
        size = root.width to root.height
        onDispose { root.removeOnLayoutChangeListener(listener) }
    }
    // Only a window that turned AFTER the configuration last changed can prove it stale. On a healthy phone
    // the new configuration lands a moment before the new size (measured on the emulator: every turn), and
    // "correcting" it back to the old shape for that moment would hold fullscreen off.
    val sizeWhenConfigChanged = remember(config) { size }
    val shaped = remember(config, size) {
        if (size == sizeWhenConfigChanged) config else shapedConfiguration(activity, config, size.first, size.second)
    }
    // Always through the provider (even when nothing needs correcting), so a correction coming or going never
    // changes the composition's shape: that would start the whole window over, the player included.
    CompositionLocalProvider(LocalConfiguration provides shaped, content = content)
}

/** How much longer one side must be before the window's shape overrules the configuration. */
private const val ClearlyTurned = 1.2f

private fun shapedConfiguration(activity: Activity, config: Configuration, width: Int, height: Int): Configuration {
    if (width <= 0 || height <= 0 || activity.isInMultiWindowMode || activity.onSquareScreen()) return config
    val shape = when {
        width >= height * ClearlyTurned -> Configuration.ORIENTATION_LANDSCAPE
        height >= width * ClearlyTurned -> Configuration.ORIENTATION_PORTRAIT
        else -> return config
    }
    val said = config.orientation
    if (said == shape || (said != Configuration.ORIENTATION_PORTRAIT && said != Configuration.ORIENTATION_LANDSCAPE)) return config
    AppLog.w("Skipii", "window config stale: says ${if (said == Configuration.ORIENTATION_PORTRAIT) "portrait" else "landscape"} " +
        "(${config.screenWidthDp}x${config.screenHeightDp} dp), window is ${width}x$height px: using the window's shape")
    return Configuration(config).apply {
        orientation = shape
        screenWidthDp = config.screenHeightDp
        screenHeightDp = config.screenWidthDp
    }
}
