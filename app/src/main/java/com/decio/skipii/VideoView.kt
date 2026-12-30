package com.decio.skipii

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import kotlin.math.hypot
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.exp
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateZoom
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The video — shared by the portrait player and fullscreen. In fullscreen a tap toggles the
 * overlay controls; they auto-hide while playing. In portrait (0.5.34) the video normally has no
 * controls of its own: they all live in the player's bar (PlayerBar.kt); double-tap seek, the
 * loading spinner, the SponsorBlock Ask pill / skipped note and errors stay on the video.
 * With the controls on the video instead ([PlayerControls], 0.5.66) portrait gets the same
 * overlay as fullscreen, and its bottom edge is the playback head ([edge], drawn and grabbed by
 * VideoStage's [videoEdge]). The overlay's buttons are drawn like the playback pill's.
 * [controlsAlpha] lets the morph hold them back until the video has landed.
 */
@Composable
fun VideoContent(
    state: PlayerState,
    fullscreen: Boolean,
    onCollapse: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    controlsAlpha: () -> Float = { 1f },
    /** False while the player collapses: no controls, and a tap calls [onInactiveTap]. */
    interactive: Boolean = true,
    onInactiveTap: () -> Unit = {},
    /** Portrait with the controls on the video: the scrub on the video's bottom edge. */
    edge: EdgeScrub? = null,
    /** Fullscreen's screen lock (#63): the video takes no touches; a tap shows [LockPill], held it unlocks. */
    locked: Boolean = false,
    onLock: (() -> Unit)? = null,
    onUnlock: () -> Unit = {},
) {
    val overlay = fullscreen || !PlayerControls.inBar
    // Hidden until the video is tapped: opening the player (from the mini-player too) and
    // rotating in or out of fullscreen never pop the controls up.
    var controlsVisible by remember { mutableStateOf(false) }
    var touchedAt by remember { mutableLongStateOf(0L) }
    fun touched() { touchedAt = System.nanoTime() }
    // Fullscreen's quality and speed pickers (OverlayDrop, GitHub #25 / #31): the controls stay up while one is open.
    var drop by remember { mutableStateOf<DropKind?>(null) }
    /** The page the settings card opens on: its own rows, or (from the chapter name, #46) the chapter list. */
    var dropPage by remember { mutableStateOf<DropKind?>(null) }
    var scrubPreview by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(controlsVisible, interactive) { if (!controlsVisible || !interactive) scrubPreview = null }
    LaunchedEffect(controlsVisible, state.isPlaying, touchedAt, drop, scrubPreview != null) {
        if (controlsVisible && state.isPlaying && drop == null && scrubPreview == null) {
            delay(Motion.ControlsHideMs)
            controlsVisible = false
        }
    }
    val reduced = rememberReducedMotion()
    val visibleAlpha by animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = if (reduced) tween(0) else tween(240, easing = Motion.Emphasized),
        label = "controlsAlpha",
    )

    // Double-tap seek: a double tap on the left/right 40% starts a burst of -/+10 s; each
    // further tap on that side within SeekBurstWindowMs adds 10 s more (SeekBurstPill).
    var burstSide by remember { mutableIntStateOf(1) }
    var burstSeconds by remember { mutableIntStateOf(0) }
    var burstTaps by remember { mutableIntStateOf(0) }
    var burstActive by remember { mutableStateOf(false) }
    LaunchedEffect(burstTaps) {
        if (burstTaps == 0) return@LaunchedEffect
        delay(SeekBurstWindowMs)
        burstActive = false
    }
    // Each tap nudges the picture a few dp the way it seeks (scaled up so no edge shows).
    val nudge = remember { Animatable(0f) }
    LaunchedEffect(burstTaps) {
        if (burstTaps > 0 && !reduced) nudge.animateTo(0f, keyframes { durationMillis = 440; 1f at 130 })
    }
    val peekAlpha by animateFloatAsState(
        targetValue = if (burstActive) 1f else 0f,
        animationSpec = if (reduced) tween(0) else tween(200, easing = Motion.Emphasized),
        label = "seekPeek",
    )

    LaunchedEffect(interactive) { if (!interactive) { controlsVisible = false; burstActive = false } }
    LaunchedEffect(controlsVisible, fullscreen) { if (!controlsVisible || !fullscreen) drop = null }
    BackHandler(enabled = drop != null) { drop = null }
    val currentInteractive by androidx.compose.runtime.rememberUpdatedState(interactive)
    val currentLocked by androidx.compose.runtime.rememberUpdatedState(locked)
    // Locked: when the unlock pill was last asked for (a tap anywhere, or the lock itself); it shows for a while.
    var lockHintAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(locked) {
        if (locked) { controlsVisible = false; burstActive = false; drop = null; lockHintAt = System.nanoTime() }
    }
    val currentInactiveTap by androidx.compose.runtime.rememberUpdatedState(onInactiveTap)
    fun toggleControls() { if (overlay) { controlsVisible = !controlsVisible; touched() } }
    SideEffect { edge?.controlsShown = controlsVisible && interactive }
    // Scrubbing the bottom edge: the controls step aside for the landing frame, and the hide timer
    // starts over once it's let go.
    val scrubbing = edge?.fraction != null
    LaunchedEffect(scrubbing) { if (!scrubbing) touched() }
    val scrubFade by animateFloatAsState(
        if (scrubbing) 1f else 0f,
        if (reduced) tween(0) else tween(160, easing = Motion.Emphasized), label = "scrubFade",
    )
    fun seekStep(side: Int) {
        val moved = state.seekBy(side * SeekStep.ms)
        burstSeconds += ((abs(moved) + 500) / 1000).toInt()
        burstTaps++
    }
    // Zoom to fill, fullscreen only (FullscreenZoom): 0 = the whole picture, 1 = filling the screen.
    // The picture's own motion is the feedback (Derek picked "Rubber band", 2026-11-02): a pinch drives it 1:1
    // under the fingers, past either end it stretches on with resistance ([stretched]), and let go it springs
    // to the side the pinch went with one bounce past it (below 0 = a moment smaller than the whole picture).
    val zoomTarget = if (fullscreen && state.zoomedToFill) 1f else 0f
    val zoom = remember { Animatable(zoomTarget, visibilityThreshold = 0.0005f) }
    var pinching by remember { mutableStateOf(false) }
    // How fast the pinch was moving the zoom as it let go, so the spring carries on from it.
    val zoomFling = remember { floatArrayOf(0f) }
    LaunchedEffect(zoomTarget, pinching) {
        if (pinching) return@LaunchedEffect
        val velocity = zoomFling[0].also { zoomFling[0] = 0f }
        if (reduced) zoom.snapTo(zoomTarget)
        else zoom.animateTo(zoomTarget, spring(dampingRatio = 0.5f, stiffness = 380f, visibilityThreshold = 0.0005f), initialVelocity = velocity)
    }
    var stage by remember { mutableStateOf(IntSize.Zero) }
    val zoomScope = rememberCoroutineScope()
    val pip = LocalPictureInPicture.current
    val view = LocalView.current
    Box(
        modifier.background(Color.Black)
            .then(if (fullscreen) Modifier.clipToBounds() else Modifier)
            .onSizeChanged { stage = it }
            .onGloballyPositioned { pip?.videoBounds = it.boundsInWindow() }
            .then(if (!fullscreen) Modifier else Modifier.pointerInput(state) {
                // Initial pass: once two fingers have pinched past touch slop, every change is the pinch's
                // (the tap handler, the brightness / volume slides and swipe down all see them consumed and back off).
                // One finger is never taken.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var event = awaitPointerEvent(PointerEventPass.Initial)
                    while (event.changes.count { it.pressed } < 2) {
                        if (event.changes.none { it.pressed }) return@awaitEachGesture
                        event = awaitPointerEvent(PointerEventPass.Initial)
                    }
                    if (state.holdingFast || state.error != null || !currentInteractive || currentLocked) return@awaitEachGesture
                    val fill = fillScale(size.width.toFloat(), size.height.toFloat(), state.videoAspect)
                    val from = 1f + (fill - 1f) * zoom.value
                    var total = 1f
                    var started = false
                    val tracker = VelocityTracker1D(isDataDifferential = false)
                    try {
                        do {
                            total *= event.calculateZoom()
                            if (!started && abs(1f - total) * event.calculateCentroidSize(useCurrent = false) > viewConfiguration.touchSlop) {
                                started = true
                                pinching = true
                                controlsVisible = false
                                burstActive = false
                            }
                            if (started) {
                                event.changes.forEach { it.consume() }
                                if (fill > 1.005f) {
                                    val to = (stretched(from * total, fill) - 1f) / (fill - 1f)
                                    tracker.addDataPoint(event.changes.first().uptimeMillis, to)
                                    zoomScope.launch { zoom.snapTo(to) }
                                }
                            }
                            event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.count { it.pressed } >= 2)
                        if (!started) return@awaitEachGesture
                        // As YouTube: out = fill, in = the whole picture; a pinch that came back to where it began changes nothing.
                        val toFill = when {
                            total > 1f + ZoomDecide -> true
                            total < 1f - ZoomDecide -> false
                            else -> null
                        }
                        if (toFill != null && toFill != state.zoomedToFill) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        if (toFill != null) state.setZoomedToFill(toFill)
                        if (fill > 1.005f) zoomFling[0] = tracker.calculateVelocity().coerceIn(-ZoomFlingMax, ZoomFlingMax)
                    } finally {
                        pinching = false
                    }
                    // The finger left behind is the pinch's too, until it lifts.
                    while (event.changes.any { it.pressed }) {
                        event.changes.forEach { it.consume() }
                        event = awaitPointerEvent(PointerEventPass.Initial)
                    }
                }
            })
            .pointerInput(state) {
        val doubleTapMs = viewConfiguration.doubleTapTimeoutMillis
        coroutineScope {
            // A lone tap on a side waits out the double-tap timeout before toggling the controls.
            var pendingTap: Job? = null
            var pendingSide = 0
            var pendingAt = 0L
            awaitEachGesture {
                val down = awaitFirstDown()
                if (currentLocked) {
                    // Every touch is the lock's (nothing seeks, slides or pinches); a tap brings up the unlock pill.
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    lockHintAt = System.nanoTime()
                    return@awaitEachGesture
                }
                // Held still anywhere on the video: 2× until it lifts (GitHub #36, #51: both sides, as YouTube).
                // Moving first (a swipe, the brightness / volume slide, a scrub) takes the gesture away before the timeout.
                val holdable = currentInteractive && state.error == null && !burstActive
                val up = (if (!holdable) waitForUpOrCancellation() else try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
                } catch (_: PointerEventTimeoutCancellationException) {
                    pendingTap?.cancel()
                    if (state.startFastHold()) {
                        controlsVisible = false
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    try {
                        // Every move and the lift are the hold's: nothing slides, swipes or scrubs under it.
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        state.endFastHold()
                    }
                    return@awaitEachGesture
                }) ?: return@awaitEachGesture
                up.consume()
                if (!currentInteractive) { currentInactiveTap(); return@awaitEachGesture }
                val x = up.position.x / size.width
                val side = if (x < 0.4f) -1 else if (x > 0.6f) 1 else 0
                if (burstActive && side == burstSide) { seekStep(side); return@awaitEachGesture }
                burstActive = false
                val waiting = pendingTap?.isActive == true
                pendingTap?.cancel()
                if (side == 0 || state.error != null) {
                    toggleControls()
                } else if (waiting && side == pendingSide && up.uptimeMillis - pendingAt < doubleTapMs) {
                    controlsVisible = false
                    burstSide = side
                    burstSeconds = 0
                    burstActive = true
                    seekStep(side)
                } else {
                    pendingSide = side
                    pendingAt = up.uptimeMillis
                    pendingTap = launch { delay(doubleTapMs); toggleControls() }
                }
            }
        }
    }) {
        Box(
            Modifier
                // As large as fits in whatever box we're given. The portrait stage already has
                // the video's shape, so bars appear only past its limits (and in fullscreen).
                .fillMaxSize()
                .aspectFit(state.videoAspect),
        ) {
            // Zoomed, the picture (and its clip) grows past this box to cover the stage; the captions
            // and the burst line below stay on the unzoomed box.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = 1f + (fillScale(stage.width.toFloat(), stage.height.toFloat(), state.videoAspect) - 1f) * zoom.value
                        scaleX = s
                        scaleY = s
                    }
                    .clipToBounds(),
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val n = nudge.value
                        translationX = burstSide * 5.dp.toPx() * n
                        scaleX = 1f + 0.03f * n
                        scaleY = 1f + 0.03f * n
                    },
                ) {
                    // Under the surface, and on top while stale/audio-only so SurfaceView can stay
                    // View.VISIBLE to receive the first frame without showing a stale frame or hole.
                    Thumbnail(state.current?.thumbnail, Modifier.fillMaxSize(), radius = 0)
                    LocalVideoSurface.current(Modifier.fillMaxSize().hideStaleVideo(state))
                    if (state.coversPicture) {
                        Thumbnail(state.current?.thumbnail, Modifier.fillMaxSize(), radius = 0)
                    }
                }
            }
            // Captions on the picture, stepping up out of the controls' way while they show (and the Ask pill's).
            if (state.error == null) {
                val captionLift by androidx.compose.animation.core.animateDpAsState(
                    when {
                        overlay && controlsVisible && interactive -> if (fullscreen) 72.dp else 56.dp
                        state.askSegment != null -> 50.dp
                        else -> if (fullscreen) 22.dp else 12.dp
                    },
                    if (reduced) tween(0) else spring(dampingRatio = 0.9f, stiffness = 380f),
                    label = "captionLift",
                )
                CaptionLayer(state, bottom = captionLift, alpha = controlsAlpha)
            }
            // Fullscreen live chat (Derek: yes): a see-through column over the picture's right edge; touches pass through.
            if (fullscreen && state.fullscreenChat && state.liveChat.entry?.off == false) {
                LiveChatColumn(state.liveChat, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.34f))
            }
            // Where the burst has got to, while the controls (and their scrubber) are hidden. The
            // playback head on the edge (on-video controls) already shows it.
            if (edge == null && peekAlpha > 0f) Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).graphicsLayer { alpha = peekAlpha }) {
                drawRect(Color.White.copy(alpha = 0.28f))
                val played = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                drawRect(Color.White, size = Size(size.width * played, size.height))
            }
        }
        SeekBurstPill(burstSide, burstSeconds, burstTaps, burstActive, fullscreen)
        FastHoldPill(
            state.holdingFast, fullscreen,
            Modifier.align(Alignment.TopCenter)
                .then(if (fullscreen) Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(top = 20.dp) else Modifier.padding(top = 12.dp)),
        )

        val error = state.error
        if (error != null) {
            ErrorPanel(error, state, onCollapse = onCollapse)
            return@Box
        }

        val enabled = controlsVisible && interactive
        // With the controls hidden, loading still shows: a small spinner in the middle.
        if (!controlsVisible && (state.isBuffering || state.hidesStaleVideo || (state.loading && state.details == null))) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.align(Alignment.Center).size(36.dp))
        }
        SkippedNote(state, Modifier.align(Alignment.TopCenter).padding(top = 12.dp).graphicsLayer { alpha = controlsAlpha() })
        // The Ask pill stays reachable while the controls are hidden.
        if (!controlsVisible && !locked) {
            state.askSegment?.let { segment ->
                SkipSegmentPill(segment, enabled = true, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                    touched(); state.skipSegment(segment)
                }
            }
        }
        if (overlay && visibleAlpha > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = visibleAlpha * controlsAlpha() * (1f - scrubFade) }) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.5f),
                        0.32f to Color.Black.copy(alpha = 0.08f),
                        0.58f to Color.Black.copy(alpha = 0.08f),
                        1f to Color.Black.copy(alpha = 0.62f),
                    ),
                ),
            )
            // Drawn like the playback pill's buttons (0.5.67): the bar's tone for the round ones, a
            // full-primary circle, a size up, for play.
            val tool = if (fullscreen) 40.dp else 36.dp
            val inset = if (fullscreen) Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 12.dp, vertical = 8.dp) else Modifier
            // Fullscreen's quality, speed, captions and audio cards hang from their pills: measured where the tap happens.
            val dropAnchors = remember { arrayOfNulls<LayoutCoordinates>(5) }
            var dropAnchor by remember { mutableStateOf(Rect.Zero) }
            var dropRoom by remember { mutableFloatStateOf(0f) }
            /** Opens (or closes) [kind]'s card under the pill at [slot]; false if there's no card here (portrait). */
            fun toggleDrop(kind: DropKind, slot: Int): Boolean {
                val box = dropAnchors[0]
                val pill = dropAnchors[slot]
                if (!fullscreen || box == null || pill == null || !box.isAttached || !pill.isAttached) return false
                dropAnchor = box.localBoundingBoxOf(pill, clipBounds = false)
                dropRoom = box.size.height.toFloat()
                drop = if (drop == kind) null else kind
                return true
            }
            Box(Modifier.fillMaxSize().then(inset).onGloballyPositioned { dropAnchors[0] = it }) {
                // Top row: the lock + title (fullscreen) or audio only (portrait); picture-in-picture; the gear.
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // No minimize button: swipe the player down (or Back) instead.
                    if (fullscreen) {
                        if (onLock != null) {
                            OverlayTile(stringResource(R.string.video_lock), enabled, tool, onClick = { onLock() }) { ink ->
                                Icon(Icons.Rounded.Lock, null, tint = ink, modifier = Modifier.size(tool * 0.5f))
                            }
                        }
                        Text(
                            state.current?.title.orEmpty(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        // A stream's chat (live or replay) over the right edge, on and off.
                        if (state.liveChat.entry?.off == false) {
                            OverlayTile(
                                stringResource(if (state.fullscreenChat) R.string.live_chat_hide else R.string.live_chat_show), enabled, tool, filled = state.fullscreenChat,
                                onClick = { touched(); state.fullscreenChat = !state.fullscreenChat },
                            ) { ink -> Icon(Icons.Rounded.ChatBubble, null, tint = ink, modifier = Modifier.size(tool * 0.46f)) }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                        // Audio only has no fullscreen, so it's offered in portrait only.
                        OverlayTile(stringResource(R.string.video_audio_only), enabled, tool, filled = AudioOnly.enabled, onClick = { touched(); state.setAudioOnly(!AudioOnly.enabled) }) { ink ->
                            Icon(Icons.Outlined.Headphones, null, tint = ink, modifier = Modifier.size(tool * 0.5f))
                        }
                    }
                    // 0.6.0 (Derek approved section 5 of docs/design/skipii-2.html): speed, quality, captions, audio and
                    // chapters live behind one gear; a dot says one of them isn't at its default. Fullscreen hangs its card
                    // from the gear; portrait's video is too short for it, so there the gear opens a sheet (#93).
                    if (pip?.supported == true && (fullscreen || !state.audioOnlyDownload)) {
                        OverlayTile(stringResource(R.string.video_pip), enabled, tool, onClick = {
                            controlsVisible = false
                            if (!pip.enter(state.videoAspect)) state.actionMessage = str(R.string.video_pip_off)
                        }) { ink -> Icon(Icons.Rounded.PictureInPictureAlt, null, tint = ink, modifier = Modifier.size(tool * 0.5f)) }
                    }
                    val changed = !PlaybackSpeed.isNormal(state.speed) || state.captions.on || state.isDubbedAudio
                    Box {
                        OverlayTile(
                            stringResource(R.string.video_settings), enabled, tool, filled = drop == DropKind.Settings,
                            modifier = Modifier.onGloballyPositioned { dropAnchors[1] = it },
                            onClick = {
                                touched()
                                dropPage = null
                                if (!toggleDrop(DropKind.Settings, 1)) state.sheet = PlayerSheet.Settings
                            },
                        ) { ink -> Icon(Icons.Rounded.Settings, null, tint = ink, modifier = Modifier.size(tool * 0.52f)) }
                        if (changed && drop != DropKind.Settings) Box(
                            Modifier.align(Alignment.TopEnd).padding(5.dp).size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
                // −10 · play · +10, as on the pill; play a circle a size up from the skips.
                val seek = if (fullscreen) 60.dp else 51.dp
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (fullscreen) 32.dp else 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverlaySeek(-1, enabled, seek) { touched(); state.seekBy(-SeekStep.ms) }
                    OverlayPlay(
                        playing = state.isPlaying,
                        buffering = state.isBuffering || (state.loading && state.details == null),
                        size = if (fullscreen) 78.dp else 66.dp,
                        enabled = enabled,
                    ) { touched(); state.togglePlay() }
                    // Live at the edge: nothing ahead yet (dimmed).
                    val atEdge = state.isLive && state.atLiveEdge
                    Box(Modifier.graphicsLayer { alpha = if (atEdge) 0.4f else 1f }) {
                        OverlaySeek(1, enabled && !atEdge, seek) { touched(); state.seekBy(SeekStep.ms) }
                    }
                }
                // Times, the Ask pill, Next and fullscreen; under them the scrubber in fullscreen. In portrait
                // the video's own bottom edge is the scrubber (VideoStage), so the row sits just clear of it.
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, bottom = if (fullscreen) 6.dp else 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (state.isLive) Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            // LIVE (red at the edge, tap = go live), then how far behind and, scrubbing, when that aired.
                            LiveChip(state, enabled = enabled, onTap = { touched() })
                            val landing = scrubPreview
                            val behind = if (landing != null) (state.liveEdgeMs - landing).coerceAtLeast(0L) else state.liveBehindMs
                            if (behind >= LiveBehindMs) {
                                Text(
                                    "  " + behindText(behind), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                                )
                                val aired = if (landing != null) state.liveAiredAt(landing).takeIf { it > 0 }?.let(::airedAtText) else null
                                Text(
                                    " " + (aired?.let { "· $it" } ?: stringResource(R.string.live_behind_live)),
                                    color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            val shownMs = scrubPreview ?: state.positionMs
                            Text(formatDuration(shownMs), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(
                                " / " + formatDuration(state.durationMs),
                                color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            )
                            state.chapterAt(shownMs)?.let {
                                // A tap opens the chapter list (#46): fullscreen's card, portrait's sheet.
                                Text(
                                    " · $it", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.pressable(enabled = enabled, pressedScale = 0.96f) {
                                        touched()
                                        dropPage = DropKind.Chapters
                                        // Already open: SettingsDrop turns to the list itself.
                                        if (drop != DropKind.Settings && !toggleDrop(DropKind.Settings, 1)) state.sheet = PlayerSheet.Chapters
                                    },
                                )
                            }
                        }
                        state.askSegment?.let { segment ->
                            SkipSegmentPill(segment, enabled = true) { touched(); state.skipSegment(segment) }
                        }
                        if (state.queue.isNotEmpty()) {
                            OverlayTile(stringResource(R.string.video_next), enabled, 34.dp, onClick = { touched(); state.playNextUp() }) { ink ->
                                Icon(Icons.Rounded.SkipNext, null, tint = ink, modifier = Modifier.size(20.dp))
                            }
                        }
                        if (fullscreen || !state.audioOnlyDownload) {
                            OverlayTile(stringResource(if (fullscreen) R.string.video_exit_fullscreen else R.string.video_fullscreen), enabled, 34.dp, onClick = onToggleFullscreen) { ink ->
                                Icon(if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, null, tint = ink, modifier = Modifier.size(21.dp))
                            }
                        }
                    }
                    if (fullscreen) {
                        Scrubber(
                            segments = if (SponsorBlock.enabled) state.segments.filter { it.action != SponsorBlock.Action.Off } else emptyList(),
                            positionMs = state.shownPositionMs,
                            bufferedMs = state.bufferedMs.coerceAtMost(state.seekSpanMs),
                            // Live: the span ends at the live edge.
                            durationMs = state.seekSpanMs,
                            enabled = enabled,
                            onPreview = { scrubPreview = it; touched() },
                            onSeek = { scrubPreview = null; state.seekTo(it); touched() },
                            onCancel = { scrubPreview = null; touched() },
                            // As the portrait playback head draws it.
                            track = Color.White.copy(alpha = 0.32f),
                            buffered = Color.White.copy(alpha = 0.45f),
                            played = MaterialTheme.colorScheme.primary,
                            trackHeight = 3.dp,
                            chapters = state.details?.chapters.orEmpty().map { it.startMs },
                        )
                        // Live: the window's two ends (screen 5): how long ago it reaches back, and now.
                        if (state.isLive && state.durationMs > 0) Row(Modifier.fillMaxWidth().padding(top = 2.dp, end = 6.dp)) {
                            Text(windowStartText(state.durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(stringResource(R.string.live_now), color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (fullscreen) SettingsDrop(state, drop == DropKind.Settings, dropAnchor, dropRoom, startPage = dropPage, onClose = { drop = null })
            }
        }
        if (edge != null) EdgeScrubPreview(state, edge)
        if (fullscreen) LockPill(locked, lockHintAt, onUnlock, Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp))
    }
}

/**
 * Fullscreen's screen lock (#63, mockup docs/design/qol-batch.html): while locked, a tap anywhere shows this
 * pill for [LockHintMs]; holding it fills its ring over [UnlockHoldMs] and unlocks (Back unlocks too). Hidden,
 * it has no pointer input at all, so it never catches a touch meant for the lock.
 */
@Composable
private fun LockPill(locked: Boolean, hintAt: Long, onUnlock: () -> Unit, modifier: Modifier) {
    val reduced = rememberReducedMotion()
    var shown by remember { mutableStateOf(false) }
    val fill = remember { Animatable(0f) }
    LaunchedEffect(locked, hintAt) {
        shown = locked && hintAt != 0L
        if (!shown) return@LaunchedEffect
        delay(LockHintMs)
        // Not while a finger is still filling the ring.
        while (fill.value > 0f) delay(200)
        shown = false
    }
    val alpha by animateFloatAsState(
        if (shown) 1f else 0f,
        if (reduced) tween(0) else tween(220, easing = Motion.Emphasized), label = "lockPill",
    )
    if (alpha == 0f && !shown) return
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .graphicsLayer { this.alpha = alpha; val k = 0.92f + 0.08f * alpha; scaleX = k; scaleY = k }
            .clip(CircleShape)
            .background(Color(0xFF1E1E1E).copy(alpha = 0.78f))
            .then(
                if (!shown) Modifier else Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        val run = scope.launch {
                            fill.animateTo(1f, tween(UnlockHoldMs, easing = androidx.compose.animation.core.LinearEasing))
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            onUnlock()
                            fill.snapTo(0f)
                        }
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        if (run.isActive) {
                            run.cancel()
                            scope.launch { fill.animateTo(0f, tween(180)) }
                        }
                    }
                },
            )
            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 3.dp.toPx()
                val inset = stroke / 2f
                drawCircle(Color.White.copy(alpha = 0.18f), radius = size.minDimension / 2f - inset, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                drawArc(
                    c.primary, startAngle = -90f, sweepAngle = 360f * fill.value, useCenter = false,
                    topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
            Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.video_hold_to_unlock), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
    }
}

private const val LockHintMs = 2_500L
private const val UnlockHoldMs = 900

/**
 * The stage in audio only (Derek, 2026-10-13): no picture, just the playback controls, always
 * shown, on a tonal container the video's own shape. Every control sits exactly where the
 * video's overlay puts it (Derek, 2026-10-14): skips and play centred at the same sizes, the
 * times row and scrubber along the bottom, the skipped note at the top; only the look changes
 * (tonal buttons, primary play, thicker scrubber). The thumbnail sits underneath at the
 * stage's centred 16:9 window and shows through as it shrinks, so it lands as the mini-player,
 * which shows the thumbnail in audio only.
 *
 * Switching from or to video happens in place: [cover] fades the whole stage over the picture,
 * and [gather] brings the controls together (skips slide out from behind the play button,
 * the bottom row rises in), with a soft overshoot.
 *
 * With the playback pill the open player folds this stage away (the pill has the controls); with
 * the controls on the video ([PlayerControls]) it stays, and its top row turns audio only off again.
 */
@Composable
fun AudioOnlyStage(
    state: PlayerState,
    interactive: Boolean,
    onInactiveTap: () -> Unit,
    progress: () -> Float,
    controlsAlpha: () -> Float,
    modifier: Modifier = Modifier,
    cover: () -> Float = { 1f },
    gather: () -> Float = { 1f },
) {
    val c = MaterialTheme.colorScheme
    val currentInteractive by androidx.compose.runtime.rememberUpdatedState(interactive)
    val currentInactiveTap by androidx.compose.runtime.rememberUpdatedState(onInactiveTap)
    // While collapsing the controls are off (their taps fall through): a tap re-expands.
    Box(
        modifier
            .graphicsLayer { alpha = cover().coerceIn(0f, 1f) }
            .pointerInput(Unit) { detectTapGestures { if (!currentInteractive) currentInactiveTap() } },
    ) {
        Box(Modifier.fillMaxSize().aspectFit(16f / 9f)) {
            Thumbnail(state.current?.thumbnail, Modifier.fillMaxSize(), radius = 0)
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = ramp(progress(), 0.25f, 0.85f) }.background(c.surfaceContainer))
        val error = state.error
        if (error != null) {
            ErrorPanel(error, state, onCollapse = {})
            return@Box
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = controlsAlpha() * gather().coerceIn(0f, 1f) }) {
            SkippedNote(state, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
            // Where the video's overlay has them (on-video controls): audio only (on) and speed.
            if (!PlayerControls.inBar) {
                Row(
                    Modifier.align(Alignment.TopEnd).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tile = c.surfaceContainerHighest
                    OverlayTile(stringResource(R.string.video_audio_only_on), interactive, 36.dp, filled = true, onClick = { state.setAudioOnly(false) }) { ink ->
                        Icon(Icons.Rounded.Headphones, null, tint = ink, modifier = Modifier.size(18.dp))
                    }
                    val stickySpeed = PlaybackSpeed.remember && !PlaybackSpeed.isNormal(state.speed)
                    OverlayPill(PlaybackSpeed.label(state.speed) + "×", stringResource(R.string.video_playback_speed), interactive, 36.dp, filled = stickySpeed, tile = tile) {
                        state.sheet = PlayerSheet.Speed
                    }
                    // Audio only is where a dub matters most (podcasts, talks): the track picker stays here too.
                    if (state.audioTracks.size > 1) {
                        val dubbed = state.isDubbedAudio
                        OverlayAudioButton(
                            code = state.activeAudioTrack?.shortCode.takeIf { dubbed },
                            description = stringResource(R.string.video_audio_track),
                            enabled = interactive,
                            size = 36.dp,
                            filled = dubbed,
                            tile = tile,
                        ) { state.sheet = PlayerSheet.Audio }
                    }
                }
            }
            // Same row as the video's: 51 dp skips beside a 66 dp play, 18 dp apart.
            val gap = 18.dp
            val skip = 51.dp
            val play = 66.dp
            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Each skip starts tucked behind the play button and slides out to its place.
                fun Modifier.slide(side: Int) = graphicsLayer {
                    translationX = -side * (1f - gather()) * (gap + (play + skip) / 2).toPx()
                }
                val tile = c.surfaceContainerHighest
                Box(Modifier.slide(-1)) { OverlaySeek(-1, interactive, skip, tile) { state.seekBy(-SeekStep.ms) } }
                Box(Modifier.graphicsLayer { val k = lerpF(0.6f, 1f, gather()); scaleX = k; scaleY = k }) {
                    OverlayPlay(
                        playing = state.isPlaying,
                        buffering = state.isBuffering || (state.loading && state.details == null),
                        size = play,
                        enabled = interactive,
                    ) { state.togglePlay() }
                }
                Box(Modifier.slide(1)) { OverlaySeek(1, interactive, skip, tile) { state.seekBy(SeekStep.ms) } }
            }
            // Same place and padding as the video's bottom bar (its row is the fullscreen button's 34 dp).
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 8.dp, bottom = 6.dp)
                    .graphicsLayer { translationY = (1f - gather()) * 16.dp.toPx() },
            ) {
                var scrubPreview by remember { mutableStateOf<Long?>(null) }
                Row(Modifier.height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration(scrubPreview ?: state.positionMs), color = c.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        " / " + formatDuration(state.durationMs),
                        color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    state.askSegment?.let { ask -> SkipSegmentPill(ask, enabled = interactive) { state.skipSegment(ask) } }
                }
                Scrubber(
                    segments = if (SponsorBlock.enabled) state.segments.filter { it.action != SponsorBlock.Action.Off } else emptyList(),
                    positionMs = state.positionMs,
                    bufferedMs = state.bufferedMs,
                    durationMs = state.durationMs,
                    enabled = interactive,
                    onPreview = { scrubPreview = it },
                    onSeek = { scrubPreview = null; state.seekTo(it) },
                    track = c.surfaceContainerHighest,
                    buffered = c.primary.copy(alpha = 0.3f),
                    played = c.primary,
                    trackHeight = 6.dp,
                    knob = 8.dp,
                    knobDragging = 10.dp,
                )
            }
        }
    }
}

/**
 * A round control on the video, in the playback pill's look: the bar's tone ([tile]), or full
 * primary while [filled] (a mode that's on). [content] draws the glyph in the ink it's given.
 */
@Composable
private fun OverlayTile(
    description: String,
    enabled: Boolean,
    size: Dp,
    filled: Boolean = false,
    tile: Color = MaterialTheme.colorScheme.surfaceVariant,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable (ink: Color) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    Box(
        modifier
            .squishOn(filled)
            .size(size)
            .pressable(enabled = enabled) { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); onClick() }
            .clip(CircleShape)
            .background(if (filled) c.primary else tile)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content(if (filled) c.onPrimary else c.onSurface) }
}

/** A worded control on the video (speed, quality): a capsule [height] tall, otherwise [OverlayTile]'s look. */
@Composable
private fun OverlayPill(
    label: String,
    description: String,
    enabled: Boolean,
    height: Dp,
    filled: Boolean = false,
    tile: Color = MaterialTheme.colorScheme.surfaceVariant,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    Box(
        modifier
            .squishOn(filled)
            .height(height)
            .widthIn(min = height)
            .pressable(enabled = enabled) { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); onClick() }
            .clip(CircleShape)
            .background(if (filled) c.primary else tile)
            .padding(horizontal = 11.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (filled) c.onPrimary else c.onSurface, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

/** Audio track button on the video: round voice tile on original audio, filled capsule with language code while dubbed. */
@Composable
private fun OverlayAudioButton(
    code: String?,
    description: String,
    enabled: Boolean,
    size: Dp,
    filled: Boolean,
    tile: Color = MaterialTheme.colorScheme.surfaceVariant,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    val ink = if (filled) c.onPrimary else c.onSurface
    Row(
        modifier
            .squishOn(filled)
            .height(size)
            .widthIn(min = size)
            .pressable(enabled = enabled) { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); onClick() }
            .clip(CircleShape)
            .background(if (filled) c.primary else tile)
            .padding(horizontal = if (code != null) 10.dp else 0.dp)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.RecordVoiceOver, null, tint = ink, modifier = Modifier.size(size * 0.5f))
        if (code != null) {
            Spacer(Modifier.width(5.dp))
            Text(code, color = ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

/** −10 / +10 on the video, as on the pill: the arrow kicks the way it seeks. */
@Composable
private fun OverlaySeek(side: Int, enabled: Boolean, size: Dp, tile: Color = MaterialTheme.colorScheme.surfaceVariant, onSeek: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val spin = remember { Animatable(0f) }
    Box(
        Modifier
            .size(size)
            .pressable(enabled = enabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                onSeek()
                if (!reduced) scope.launch { spin.animateTo(0f, keyframes { durationMillis = 420; side * 50f at 150 }) }
            }
            .clip(CircleShape)
            .background(tile),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            seekIcon(forward = side > 0),
            contentDescription = seekLabel(side),
            tint = c.onSurface,
            modifier = Modifier.size(size * 0.51f).graphicsLayer { rotationZ = spin.value },
        )
    }
}

/** Play / pause on the video: a full-primary circle [size] across (Derek, 2026-10-31); a spinner while loading. */
@Composable
private fun OverlayPlay(playing: Boolean, buffering: Boolean, size: Dp, enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    Box(
        Modifier
            .size(size)
            .pressable(enabled = enabled) { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); onClick() }
            .clip(CircleShape)
            .background(c.primary),
        contentAlignment = Alignment.Center,
    ) {
        if (buffering) {
            CircularProgressIndicator(color = c.onPrimary, strokeWidth = 3.dp, modifier = Modifier.size(size * 0.4f))
        } else {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (playing) R.string.video_pause else R.string.video_play),
                tint = c.onPrimary,
                modifier = Modifier.size(size * 0.46f).squishOn(playing),
            )
        }
    }
}

/**
 * Hides the picture while the shared surface still holds the frame from before audio only
 * after video is turned back on ([PlayerState.hidesStaleVideo]); the thumbnail underneath shows
 * instead, and the fresh frame fades in.
 */
@Composable
fun Modifier.hideStaleVideo(state: PlayerState): Modifier {
    val hide = state.hidesStaleVideo || state.audioOnlyDownload
    val alpha by animateFloatAsState(
        targetValue = if (hide) 0f else 1f,
        animationSpec = if (hide || rememberReducedMotion()) tween(0) else tween(220, easing = Motion.Emphasized),
        label = "freshVideo",
    )
    return graphicsLayer { this.alpha = alpha }
}

/** The playback head on the portrait video's bottom edge (on-video controls, [PlayerControls]). */
private val EdgeLineHeight = 3.dp
private val EdgeLineScrubbing = 5.dp
private val EdgeKnob = 5.dp
private val EdgeKnobShown = 7.dp
private val EdgeKnobScrubbing = 9.dp
/** A grab starts from this strip along the video's bottom edge. */
private val EdgeGrabHeight = 36.dp
/** Within this of the knob a grab scrubs whichever way the finger first moves (elsewhere only sideways). */
private val EdgeKnobReach = 28.dp
/** The gap left in the line where a chapter starts. */
private val EdgeChapterGap = 2.dp

/** Where a scrub on the video's bottom edge would land (0..1 of the video), or null; and whether the controls show. */
@Stable
class EdgeScrub {
    var fraction by mutableStateOf<Float?>(null)
    var controlsShown by mutableStateOf(false)
}

/**
 * The portrait video's bottom edge as its playback head (Derek, 2026-10-31; on-video controls): a line
 * flush with the edge — played in primary, buffered paler, SponsorBlock marks in their colours, a gap at
 * each chapter — and a primary knob centred on it, which overhangs the edge (this sits outside the
 * stage's clip). Grabbed from the strip along the edge: sideways anywhere, any way on the knob; the knob
 * follows the finger, the video seeks on release, and each chapter edge crossed ticks. [shown] fades it
 * with the morph; [scale] is the stage's rubber-band swell (grows down from the top edge).
 */
@Composable
fun Modifier.videoEdge(state: PlayerState, edge: EdgeScrub, enabled: Boolean, shown: () -> Float, scale: () -> Float): Modifier {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    val reduced = rememberReducedMotion()
    val scrubbing = edge.fraction != null
    val spec = if (reduced) snap<Float>() else spring(dampingRatio = 0.7f, stiffness = 700f)
    val knob by animateFloatAsState(
        (if (scrubbing) EdgeKnobScrubbing else if (edge.controlsShown) EdgeKnobShown else EdgeKnob).value, spec, label = "edgeKnob",
    )
    val line by animateFloatAsState((if (scrubbing) EdgeLineScrubbing else EdgeLineHeight).value, spec, label = "edgeLine")
    val segments = if (SponsorBlock.enabled) state.segments.filter { it.action != SponsorBlock.Action.Off } else emptyList()
    val chapters = state.details?.chapters.orEmpty()
    val gestures = if (!enabled) Modifier else Modifier.pointerInput(state, edge) {
        // Seen first (Initial pass): once this takes a gesture, the stage's drag and the video's taps see it consumed.
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val duration = state.seekSpanMs
            if (duration <= 0L || down.position.y < size.height - EdgeGrabHeight.toPx()) return@awaitEachGesture
            val knobX = size.width * (state.shownPositionMs.toFloat() / duration).coerceIn(0f, 1f)
            val onKnob = abs(down.position.x - knobX) < EdgeKnobReach.toPx()
            var moved = Offset.Zero
            var chapter: String? = null
            fun follow(x: Float) {
                val f = (x / size.width).coerceIn(0f, 1f)
                edge.fraction = f
                val now = state.chapterAt((f * duration).toLong())
                if (now != chapter) { chapter = now; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            }
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (edge.fraction == null) {
                        // Held at 2× (VideoContent): the finger belongs to the hold, even sliding along the edge.
                        if (!change.pressed || state.holdingFast) break
                        moved += change.position - change.previousPosition
                        if (hypot(moved.x, moved.y) <= viewConfiguration.touchSlop) continue
                        // Not ours: a swipe up / down on the video (minimize, fullscreen) carries on.
                        if (!onKnob && abs(moved.x) <= abs(moved.y)) break
                        chapter = state.chapterAt(state.positionMs)
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    }
                    change.consume()
                    if (!change.pressed) {
                        edge.fraction?.let { state.seekTo((it * duration).toLong()) }
                        edge.fraction = null
                        break
                    }
                    follow(change.position.x)
                }
            } finally {
                // A grab whose pointer vanished (the page went away mid-scrub) is dropped, no seek.
                edge.fraction = null
            }
        }
    }
    return this.then(gestures).drawWithContent {
        drawContent()
        val a = shown().coerceIn(0f, 1f)
        val duration = state.seekSpanMs
        if (a <= 0f || duration <= 0L) return@drawWithContent
        val k = scale()
        scale(k, k, pivot = Offset(size.width / 2f, 0f)) {
            val w = size.width
            val h = line.dp.toPx()
            val top = size.height - h
            fun at(ms: Long) = w * (ms.toFloat() / duration).coerceIn(0f, 1f)
            val played = edge.fraction?.let { it * w } ?: at(state.shownPositionMs)
            val cuts = chapters.map { at(it.startMs) }.filter { it > 0f && it < w }.sorted()
            val gap = EdgeChapterGap.toPx()
            // One stretch of the line, from x0 to x1, with the chapter gaps left open.
            fun span(color: Color, x0: Float, x1: Float) {
                var from = x0
                for (cut in cuts) {
                    if (cut >= x1) break
                    if (cut - gap / 2f > from) drawRect(color, Offset(from, top), Size(cut - gap / 2f - from, h), alpha = a)
                    from = maxOf(from, cut + gap / 2f)
                }
                if (x1 > from) drawRect(color, Offset(from, top), Size(x1 - from, h), alpha = a)
            }
            span(Color.White.copy(alpha = 0.32f), 0f, w)
            span(Color.White.copy(alpha = 0.45f), 0f, at(state.bufferedMs.coerceAtMost(duration)))
            span(c.primary, 0f, played)
            segments.forEach { seg ->
                val x0 = at(seg.startMs)
                val x1 = at(seg.endMs)
                if (x1 > x0) drawRect(seg.category.color, Offset(x0, top), Size(x1 - x0, h), alpha = a)
            }
            drawCircle(c.primary, radius = knob.dp.toPx(), center = Offset(played, top + h / 2f), alpha = a)
        }
    }
}

/**
 * While the bottom edge is scrubbed: the frame it would land on (YouTube's storyboard) over a time pill,
 * centred over the knob and kept inside the video. Without a storyboard just the time.
 */
@Composable
private fun EdgeScrubPreview(state: PlayerState, edge: EdgeScrub) {
    val c = MaterialTheme.colorScheme
    val sheets = rememberStoryboardSheets(state)
    val fraction = edge.fraction ?: return
    val duration = state.seekSpanMs.coerceAtLeast(1L)
    val ms = (fraction * duration).toLong()
    val board = state.details?.storyboards?.lastOrNull()
    Column(
        Modifier.layout { measurable, constraints ->
            val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = (constraints.maxHeight - 24.dp.roundToPx()).coerceAtLeast(0)))
            layout(constraints.maxWidth, constraints.maxHeight) {
                val margin = 8.dp.toPx()
                val x = (constraints.maxWidth * fraction - p.width / 2f).coerceIn(margin, (constraints.maxWidth - p.width - margin).coerceAtLeast(margin))
                p.place(x.roundToInt(), constraints.maxHeight - p.height - 18.dp.roundToPx())
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (board != null) {
            val aspect = board.frameWidth.toFloat() / board.frameHeight
            StoryboardThumb(
                sheets, state.details?.storyboards.orEmpty(), ms, duration,
                Modifier
                    // Up to 160 × 90, smaller on a short stage; the time pill keeps its room under it.
                    .layout { measurable, constraints ->
                        val hMax = minOf(90.dp.toPx(), (constraints.maxHeight - 40.dp.toPx()) * 0.9f).coerceAtLeast(0f)
                        val w = minOf(160.dp.toPx(), hMax * aspect)
                        val p = measurable.measure(Constraints.fixed(w.roundToInt(), (w / aspect).roundToInt()))
                        layout(p.width, p.height) { p.place(0, 0) }
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceVariant),
            )
            Spacer(Modifier.height(6.dp))
        }
        Row(
            Modifier.clip(CircleShape).background(c.surfaceVariant).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(formatDuration(ms), color = c.onSurface, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            state.chapterAt(ms)?.let {
                Text(
                    " · $it", color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp),
                )
            }
        }
    }
}

/**
 * Lays the content out at [aspect], centred: as large as fits inside the incoming box, or
 * with [cover] as small as covers it (the overflow is for the caller to clip).
 */
fun Modifier.aspectFit(aspect: Float, cover: Boolean = false) = layout { measurable, constraints ->
    val boxW = constraints.maxWidth.toFloat()
    val boxH = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else boxW / aspect
    // Height decides when the box is wider than the content (fit) or narrower (cover).
    val byHeight = (boxW / boxH > aspect) != cover
    val w = (if (byHeight) boxH * aspect else boxW).roundToInt()
    val h = (if (byHeight) boxH else boxW / aspect).roundToInt()
    val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
    layout(boxW.roundToInt(), boxH.roundToInt()) {
        placeable.place(((boxW - w) / 2f).roundToInt(), ((boxH - h) / 2f).roundToInt())
    }
}

/**
 * Fullscreen (landscape, or upright for a vertical video or on a near-square phone). Swipe down (or Back, or the exit button) returns to portrait.
 * System bars are hidden by the caller while this is shown.
 */
@Composable
fun FullscreenPlayer(state: PlayerState, onExit: () -> Unit) {
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    // How far the middle swipe has pulled down (px). The picture shrinks in place over black as it
    // grows (GitHub #94: it used to slide down and show the page behind, Home's header included) —
    // the swipe-up swell into fullscreen played backwards.
    val pull = remember { Animatable(0f) }
    val shrinkRange = with(LocalDensity.current) { ExitShrinkRange.toPx() }
    // Up/down on the left = brightness, on the right = volume; the middle swipes down to exit.
    val sliders = rememberFullscreenSliders()
    // Screen lock (#63): for this stay in fullscreen only; Back unlocks before it leaves.
    var locked by remember { mutableStateOf(false) }
    BackHandler(enabled = locked) { locked = false }
    // The swipe-up drawer (0.6.0): 0 hidden … 1 up. It follows the finger, then springs open or slides away.
    val drawer = remember { Animatable(0f, visibilityThreshold = 0.0005f) }
    var drawerOpen by remember { mutableStateOf(false) }
    var drawerPx by remember { mutableFloatStateOf(1f) }
    fun settleDrawer(open: Boolean) {
        drawerOpen = open
        scope.launch {
            drawer.animateTo(
                if (open) 1f else 0f,
                when {
                    reduced -> snap()
                    open -> spring(dampingRatio = 0.84f, stiffness = 520f, visibilityThreshold = 0.0005f)
                    else -> tween(220, easing = Motion.Exit)
                },
            )
        }
    }
    // A video picked from it, or the player going elsewhere: the drawer goes too.
    LaunchedEffect(state.current?.id) { if (drawerOpen) settleDrawer(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val drawerHeight = minOf(196.dp, maxHeight * 0.56f)
        val density = LocalDensity.current
        drawerPx = with(density) { drawerHeight.toPx() }
        VideoContent(
            state = state,
            fullscreen = true,
            onCollapse = onExit,
            onToggleFullscreen = onExit,
            locked = locked,
            onLock = { locked = true },
            onUnlock = { locked = false },
            // The overlay fades as the drawer comes up.
            controlsAlpha = { 1f - drawer.value },
            modifier = Modifier
                .fillMaxSize()
                .then(
                    // Off while the drawer is up: a drag there is the drawer's, never the exit's.
                    if (locked || drawerOpen) Modifier
                    else Modifier.fullscreenGestures(
                        sliders,
                        onPull = { px -> scope.launch(start = CoroutineStart.UNDISPATCHED) { pull.snapTo(px) } },
                        onRelease = { exit ->
                            // Leaving keeps the shrunk picture while the screen turns (no grow-back first).
                            if (exit) onExit()
                            else scope.launch { pull.animateTo(0f, if (reduced) snap() else spring(dampingRatio = 0.8f, stiffness = 500f)) }
                        },
                        onDrawerPull = { px -> scope.launch(start = CoroutineStart.UNDISPATCHED) { drawer.snapTo((px / drawerPx).coerceIn(0f, 1f)) } },
                        onDrawerRelease = ::settleDrawer,
                    ),
                )
                .graphicsLayer {
                    // Rubber band: up to ExitShrink smaller, ever more slowly, around the middle.
                    val k = if (reduced) 1f else 1f - ExitShrink * (1f - exp(-pull.value / shrinkRange))
                    scaleX = k
                    scaleY = k
                },
        )
        LevelStack(sliders)
        if (drawerOpen || drawer.value > 0f) {
            // Above the drawer: a tap on the picture closes it (and does nothing else).
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        settleDrawer(false)
                    }
                },
            )
            FullscreenDrawer(
                state,
                onDrag = { dy -> scope.launch(start = CoroutineStart.UNDISPATCHED) { drawer.snapTo((drawer.value - dy / drawerPx).coerceIn(0f, 1f)) } },
                onDragEnd = { velocity -> settleDrawer(drawer.value > 0.6f && velocity < 1200f) },
                onPicked = { settleDrawer(false) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .heightIn(max = drawerHeight)
                    .graphicsLayer { translationY = (1f - drawer.value) * size.height },
            )
        }
        // Registered after the video's own: Back closes the drawer first.
        BackHandler(enabled = drawerOpen) { settleDrawer(false) }
    }
}

/** Fullscreen's swipe down shrinks the picture by at most this much (#94)… */
private const val ExitShrink = 0.12f
/** …approaching it as the pull goes on: about two thirds of the way at this distance. */
private val ExitShrinkRange = 140.dp

/** "Skip sponsor ›" — shown while playback is inside a segment set to Ask. */
@Composable
internal fun SkipSegmentPill(segment: SponsorBlock.Segment, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .height(32.dp)
            .pressable(enabled = enabled, onClick = onClick)
            .clip(CircleShape)
            .background(segment.category.color.copy(alpha = 0.92f))
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (segment.category.color.luminance() > 0.45f) Color(0xFF151515) else Color.White
        Text(stringResource(R.string.video_skip_segment, segment.category.short), color = ink, fontSize = 12.sp, fontWeight = FontWeight.Black)
        Icon(Icons.Rounded.SkipNext, null, tint = ink, modifier = Modifier.size(18.dp))
    }
}

/** "Skipped 1:12 sponsor · Undo" after an automatic skip; fades after a few seconds. */
@Composable
internal fun SkippedNote(state: PlayerState, modifier: Modifier) {
    val skip = SponsorBlock.lastSkip?.takeIf { it.videoId == state.current?.id } ?: return
    LaunchedEffect(skip) {
        delay(4_000)
        if (SponsorBlock.lastSkip == skip) SponsorBlock.lastSkip = null
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.video_skipped_segment, formatDuration(skip.segment.lengthMs), skip.segment.category.short),
            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(R.string.video_undo),
            color = skip.segment.category.color, fontSize = 12.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.pressable { state.undoSkip(skip) }.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualitySheet(state: PlayerState, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val details = state.details ?: return
    val chosen = QualityPreference.height
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
    ) {
        // Scrolls: in fullscreen (landscape) only the first few rows fit (GitHub issue #1).
        Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(
            stringResource(R.string.video_quality),
            fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        state.playingFormat?.let {
            Text(
                stringResource(R.string.video_quality_playing, it),
                color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
        }
        val playingNow = (state.decodedHeight?.let { "${it}p" } ?: details.quality)?.let { " · " + stringResource(R.string.video_quality_auto_playing, it) }.orEmpty()
        QualityRow(stringResource(R.string.video_quality_auto), stringResource(R.string.video_quality_auto_best) + playingNow, chosen == null) {
            state.setQuality(null); onDismiss()
        }
        details.qualities.forEach { h ->
            QualityRow("${h}p", qualityTag(h), chosen == h) { state.setQuality(h); onDismiss() }
        }
        Spacer(Modifier.height(28.dp))
        }
    }
}

/**
 * Portrait's gear (#93, controls on the video): fullscreen's card as a sheet, since the upright video is too short to
 * hang it from the gear. Each row says what it's set to and opens that picker's own sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSettingsSheet(state: PlayerState, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text(
                stringResource(R.string.video_settings),
                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            )
            val quality = (state.decodedHeight?.let { "${it}p" } ?: state.details?.quality).orEmpty()
            if (state.details != null) SettingsSheetRow(
                Icons.Rounded.Tune, stringResource(R.string.video_quality),
                when {
                    state.current?.id?.let { Downloads.isReady(it) } == true -> listOf(stringResource(R.string.dl_offline), quality).filter { it.isNotBlank() }.joinDots()
                    QualityPreference.height == null -> listOf(stringResource(R.string.video_quality_auto), quality).filter { it.isNotBlank() }.joinDots()
                    else -> quality
                },
            ) { state.sheet = PlayerSheet.Quality }
            SettingsSheetRow(
                Icons.Rounded.Speed, stringResource(R.string.video_playback_speed),
                if (PlaybackSpeed.isNormal(state.speed)) stringResource(R.string.video_speed_normal) else PlaybackSpeed.label(state.speed) + "×",
            ) { state.sheet = PlayerSheet.Speed }
            if (state.captions.tracks.isNotEmpty()) SettingsSheetRow(
                Icons.Rounded.ClosedCaption, stringResource(R.string.video_captions),
                if (state.captions.on) state.captions.choice?.label.orEmpty() else stringResource(R.string.video_captions_off),
            ) { state.sheet = PlayerSheet.Captions }
            if (state.audioTracks.size > 1) SettingsSheetRow(
                Icons.Rounded.RecordVoiceOver, stringResource(R.string.video_audio_track),
                state.activeAudioTrack?.title(state.audioTracks).orEmpty(),
            ) { state.sheet = PlayerSheet.Audio }
            if (state.details?.chapters.orEmpty().isNotEmpty()) SettingsSheetRow(
                Icons.AutoMirrored.Rounded.List, stringResource(R.string.bar_chapters),
                state.chapterAt(state.positionMs).orEmpty(),
            ) { state.sheet = PlayerSheet.Chapters }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSheetRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressable(pressedScale = 0.97f, onClick = onClick)
            .clip(RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(12.dp))
        Text(
            value, color = c.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Right, modifier = Modifier.weight(1f),
        )
        Icon(Icons.Rounded.ChevronRight, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/**
 * The chapter list as a sheet (#46), for the controls on the video in portrait: a storyboard frame per chapter, its title
 * whole and its start; the one playing filled. A tap seeks there and closes it, unless chapters stay open (Settings › Playback).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChaptersSheet(state: PlayerState, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val details = state.details ?: return
    val chapters = details.chapters
    val sheets = rememberStoryboardSheets(state)
    val current = state.currentChapterIndex()
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (current - 1).coerceAtLeast(0))
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
    ) {
        Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.bar_chapters), fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.bar_chapter_position, current + 1, chapters.size), color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(
            state = list,
            modifier = Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(chapters) { index, chapter ->
                val selected = index == current
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressable(pressedScale = 0.97f) {
                            state.seekTo(chapter.startMs)
                            if (!ChaptersStayOpen.on) onDismiss()
                        }
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) c.primary else c.primary.copy(alpha = 0f))
                        .padding(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StoryboardThumb(
                        sheets, details.storyboards, chapter.startMs, state.durationMs,
                        Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceContainerHigh),
                    )
                    Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
                        Text(
                            chapter.title.ifBlank { stringResource(R.string.bar_chapter_untitled, index + 1) },
                            color = if (selected) c.onPrimary else c.onSurface, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            formatDuration(chapter.startMs), color = if (selected) c.onPrimary.copy(alpha = 0.8f) else c.onSurfaceVariant,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Audio track picker sheet, for portrait "on the video" controls and Tabletop mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioSheet(state: PlayerState, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val tracks = state.audioTracks
    if (tracks.isEmpty()) return
    val active = state.activeAudioTrack
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.video_audio_track),
                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            tracks.forEach { track ->
                QualityRow(
                    title = track.title(tracks),
                    subtitle = track.tagText(),
                    selected = active?.id == track.id,
                ) {
                    state.setAudioTrack(track)
                    onDismiss()
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Which of fullscreen's overlay cards is open. */
private enum class DropKind { Settings, Quality, Speed, Audio, Captions, Chapters }

/**
 * Fullscreen's one card (0.6.0; Neon's spec): Quality, Speed, Captions and Audio track with what each is set to; a row
 * slides its list in, in the same card (shared axis X), with a back row on top. A pick lands its check and the card
 * folds after 420 ms (Speed's "Every video" stays). Back: a list goes back to the rows, then the card closes. Its
 * width is fixed per opening (wide enough for language names when the video has audio tracks), so its right edge
 * never moves under the gear.
 */
@Composable
private fun BoxScope.SettingsDrop(state: PlayerState, open: Boolean, anchor: Rect, boxHeight: Float, startPage: DropKind?, onClose: () -> Unit) {
    val shown = dropShown(open)
    if (shown <= 0f || anchor == Rect.Zero) return
    val currentClose by androidx.compose.runtime.rememberUpdatedState(onClose)
    var page by remember { mutableStateOf(startPage) }
    LaunchedEffect(startPage) { page = startPage }
    BackHandler(enabled = open && page != null) { page = null }
    val reduced = rememberReducedMotion()
    val width = if (state.audioTracks.size > 1 || state.details?.chapters.orEmpty().isNotEmpty()) AudioDropWidth else HubWidth
    fun picked(scope: CoroutineScope) { scope.launch { delay(420); currentClose() } }
    OverlayDrop(
        open, shown, anchor, boxHeight,
        title = stringResource(
            when (page) {
                DropKind.Quality -> R.string.video_drop_quality
                DropKind.Speed -> R.string.video_drop_speed
                DropKind.Captions -> R.string.video_drop_captions
                DropKind.Audio -> R.string.video_drop_audio
                DropKind.Chapters -> R.string.bar_chapters
                else -> R.string.video_settings
            },
        ).let { if (page == null) it.uppercase(AppLanguage.locale) else it },
        openAt = { openRow(state, page) },
        onClose = onClose,
        cardWidth = width,
        page = page,
        onBack = if (page != null) ({ page = null }) else null,
    ) { scope ->
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val dir = if (targetState != null) 1 else -1
                if (reduced) fadeIn(snap()) togetherWith fadeOut(snap())
                else (slideInHorizontally(tween(240, easing = Motion.Emphasized)) { dir * it / 4 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(180, easing = Motion.Exit)) { -dir * it / 5 } + fadeOut(tween(120)))
            },
            label = "settingsDrop",
        ) { p ->
            Column {
                when (p) {
                    null -> HubRows(state) { page = it }
                    DropKind.Quality -> QualityRows(state, open) { picked(scope) }
                    DropKind.Speed -> SpeedRows(state, open) { picked(scope) }
                    DropKind.Captions -> CaptionRows(state, open) { picked(scope) }
                    DropKind.Audio -> AudioRows(state, open) { picked(scope) }
                    // Picking a chapter keeps the card open when chapters stay open (Settings › Playback, #46).
                    DropKind.Chapters -> ChapterRows(state, open) { if (!ChaptersStayOpen.on) picked(scope) }
                    DropKind.Settings -> Unit
                }
            }
        }
    }
}

/** The row a list opens scrolled to (its chosen one, centred), or the top for the card's own rows. */
private fun openRow(state: PlayerState, page: DropKind?): Int = when (page) {
    DropKind.Quality -> (listOf<Int?>(null) + state.details?.qualities.orEmpty()).indexOf(QualityPreference.height)
    DropKind.Audio -> state.audioTracks.indexOfFirst { it.id == state.activeAudioTrack?.id }
    DropKind.Chapters -> state.currentChapterIndex()
    else -> 0
}

@Composable
private fun HubRows(state: PlayerState, onOpen: (DropKind) -> Unit) {
    val quality = (state.decodedHeight?.let { "${it}p" } ?: state.details?.quality).orEmpty()
    HubRow(
        Icons.Rounded.Tune, stringResource(R.string.video_quality),
        when {
            state.current?.id?.let { Downloads.isReady(it) } == true -> listOf(stringResource(R.string.dl_offline), quality).filter { it.isNotBlank() }.joinDots()
            QualityPreference.height == null -> listOf(stringResource(R.string.video_quality_auto), quality).filter { it.isNotBlank() }.joinDots()
            else -> quality
        },
    ) { onOpen(DropKind.Quality) }
    HubRow(
        Icons.Rounded.Speed, stringResource(R.string.video_playback_speed),
        if (PlaybackSpeed.isNormal(state.speed)) stringResource(R.string.video_speed_normal) else PlaybackSpeed.label(state.speed) + "×",
    ) { onOpen(DropKind.Speed) }
    if (state.captions.tracks.isNotEmpty()) HubRow(
        Icons.Rounded.ClosedCaption, stringResource(R.string.video_captions),
        if (state.captions.on) state.captions.choice?.label.orEmpty() else stringResource(R.string.video_captions_off),
    ) { onOpen(DropKind.Captions) }
    if (state.audioTracks.size > 1) HubRow(
        Icons.Rounded.RecordVoiceOver, stringResource(R.string.video_audio_track),
        state.activeAudioTrack?.title(state.audioTracks).orEmpty(),
    ) { onOpen(DropKind.Audio) }
    if (state.details?.chapters.orEmpty().isNotEmpty()) HubRow(
        Icons.AutoMirrored.Rounded.List, stringResource(R.string.bar_chapters),
        state.chapterAt(state.positionMs).orEmpty(),
    ) { onOpen(DropKind.Chapters) }
}

/** Every chapter with its start time; the one playing is checked. A tap seeks there. */
@Composable
private fun ChapterRows(state: PlayerState, open: Boolean, onPicked: () -> Unit) {
    val chapters = state.details?.chapters.orEmpty()
    val current = state.currentChapterIndex()
    chapters.forEachIndexed { index, chapter ->
        DropRow(
            title = chapter.title.ifBlank { stringResource(R.string.bar_chapter_untitled, index + 1) },
            tag = formatDuration(chapter.startMs),
            selected = index == current,
            tagFirst = true,
        ) {
            if (!open) return@DropRow
            state.seekTo(chapter.startMs)
            onPicked()
        }
    }
}

/** A row of the card: its icon, what it is, what it's set to, a chevron. */
@Composable
private fun HubRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(bottom = DropRowGap)
            .fillMaxWidth()
            .height(HubRowHeight)
            .pressable(pressedScale = 0.97f, onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(11.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        Text(
            value, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Right, modifier = Modifier.weight(1f),
        )
        Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun AudioRows(state: PlayerState, open: Boolean, onPicked: () -> Unit) {
    val tracks = state.audioTracks
    var pickedId by remember(state.details?.item?.id, state.activeAudioTrack?.id) { mutableStateOf(state.activeAudioTrack?.id) }
    tracks.forEach { track ->
        DropRow(title = track.title(tracks), tag = track.tagText(), selected = pickedId == track.id) {
            if (!open) return@DropRow
            pickedId = track.id
            state.setAudioTrack(track)
            onPicked()
        }
    }
}

/** Off, every track, then the translations made on the phone; picking one that still has to download starts it. */
@Composable
private fun CaptionRows(state: PlayerState, open: Boolean, onPicked: () -> Unit) {
    val cap = state.captions
    // Fixed while the list is up, so a pick never reshuffles the rows under the finger.
    val options = remember { captionOptions(cap, all = false).filterIsInstance<CaptionOption.Pick>() }
    DropRow(title = stringResource(R.string.video_captions_off), tag = null, selected = !cap.on) {
        if (!open) return@DropRow
        cap.turn(false)
        onPicked()
    }
    options.forEach { option ->
        DropRow(
            title = option.title,
            tag = when {
                option.choice.translateTo == null -> if (option.choice.track.auto) stringResource(R.string.video_captions_tag_auto) else null
                option.busy -> stringResource(R.string.video_captions_tag_downloading)
                option.ready -> stringResource(R.string.video_captions_tag_translated)
                else -> stringResource(R.string.video_captions_tag_download)
            },
            selected = cap.shows(option),
        ) {
            if (!open) return@DropRow
            cap.pick(option.choice)
            onPicked()
        }
    }
}

/** Auto, then every height with its tag (a download plays at its own). */
@Composable
private fun QualityRows(state: PlayerState, open: Boolean, onPicked: () -> Unit) {
    val details = state.details ?: return
    val rows = remember(details) { listOf<Int?>(null) + details.qualities }
    var picked by remember { mutableStateOf(QualityPreference.height) }
    val playing = state.decodedHeight?.let { "${it}p" } ?: details.quality
    rows.forEach { h ->
        DropRow(
            title = if (h == null) stringResource(R.string.video_quality_auto) else "${h}p",
            tag = if (h == null) playing else qualityTag(h),
            selected = picked == h,
        ) {
            if (!open) return@DropRow
            picked = h
            if (h != QualityPreference.height) state.setQuality(h)
            onPicked()
        }
    }
}

/** Preset speeds (a ruler speed that isn't one gets its own Custom row), then "Every video" (it stays open on that one). */
@Composable
private fun SpeedRows(state: PlayerState, open: Boolean, onPicked: () -> Unit) {
    var picked by remember { mutableFloatStateOf(PlaybackSpeed.snap(state.speed)) }
    val rows = remember {
        val custom = picked.takeIf { s -> SpeedPresets.none { abs(it - s) < PlaybackSpeed.STEP / 2 } }
        (SpeedPresets + listOfNotNull(custom)).sorted()
    }
    fun same(a: Float, b: Float) = abs(a - b) < PlaybackSpeed.STEP / 2
    rows.forEach { s ->
        DropRow(
            title = PlaybackSpeed.label(s) + "×",
            tag = when {
                PlaybackSpeed.isNormal(s) -> stringResource(R.string.video_speed_normal)
                SpeedPresets.none { same(it, s) } -> stringResource(R.string.video_speed_custom)
                else -> null
            },
            selected = same(picked, s),
        ) {
            if (!open) return@DropRow
            picked = s
            state.commitSpeed(s)
            onPicked()
        }
    }
    Spacer(Modifier.height(5.dp))
    DropRow(title = stringResource(R.string.video_speed_every_video), tag = null, selected = PlaybackSpeed.remember) { if (open) state.toggleRememberSpeed() }
}

/** 0.5–3×, the ruler's range. */
internal val SpeedPresets = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

/**
 * The card both pickers share ([shown] from [dropShown]): the overlay's glass, hanging 8 dp under its pill ([anchor], in this box's pixels;
 * [boxHeight] = that box's), right edges aligned, popping out of the pill. It scrolls when the rows are taller than the
 * room above the scrubber, opening scrolled to row [openAt] (centred). A tap anywhere else (a layer BEHIND the card,
 * which keeps its own touches) closes it; Back too (VideoContent).
 */
/** How far a card is out (0 gone … 1 open); its state starts over each time it opens from 0. */
@Composable
private fun dropShown(open: Boolean): Float {
    val reduced = rememberReducedMotion()
    val shown by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = if (reduced) tween(0) else if (open) tween(420, easing = Motion.Pop) else tween(220, easing = Motion.Exit),
        label = "overlayDrop",
    )
    return shown
}

@Composable
private fun BoxScope.OverlayDrop(
    open: Boolean,
    shown: Float,
    anchor: Rect,
    boxHeight: Float,
    title: String,
    openAt: () -> Int,
    onClose: () -> Unit,
    cardWidth: Dp = DropWidth,
    /** What's shown inside (the settings card's list): a change scrolls to [openAt] again. */
    page: Any? = null,
    /** A list inside the card: the header is a back row. */
    onBack: (() -> Unit)? = null,
    rows: @Composable ColumnScope.(CoroutineScope) -> Unit,
) {
    val currentClose by androidx.compose.runtime.rememberUpdatedState(onClose)
    if (open) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    // Everything this touch does is taken, so a tap beside the card only closes it.
                    awaitFirstDown(requireUnconsumed = false).consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    currentClose()
                }
            },
        )
    }
    val density = LocalDensity.current
    val gap = with(density) { 8.dp.toPx() }
    val width = with(density) { cardWidth.toPx() }
    // Never over the time row and scrubber.
    val room = with(density) { (boxHeight - anchor.bottom - gap).toDp() } - DropBottomReserve
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    LaunchedEffect(page) {
        // Open scrolled to the chosen row, centred when the list scrolls.
        withFrameNanos { }
        val index = openAt().coerceAtLeast(0)
        val row = with(density) { (DropRowHeight + DropRowGap).toPx() }
        val top = with(density) { DropHeaderHeight.toPx() } + index * row
        scroll.scrollTo((top - (scroll.viewportSize - row) / 2f).roundToInt().coerceAtLeast(0))
    }
    Column(
        Modifier
            .offset { IntOffset((anchor.right - width).roundToInt(), (anchor.bottom + gap).roundToInt()) }
            .width(cardWidth)
            .heightIn(max = room.coerceAtLeast(DropHeaderHeight + DropRowHeight * 2))
            .graphicsLayer {
                val s = 0.4f + 0.6f * shown
                scaleX = s
                scaleY = s
                alpha = (shown * 3f).coerceIn(0f, 1f)
                // Grows out of the pill, from under its middle.
                transformOrigin = TransformOrigin(1f - anchor.width / 2f / size.width, -10.dp.toPx() / size.height)
                shape = RoundedCornerShape(22.dp)
                clip = true
            }
            .background(Color(0xFF121216).copy(alpha = 0.72f))
            .verticalScroll(scroll)
            .padding(6.dp),
    ) {
        if (onBack != null) {
            Row(
                Modifier.height(BackRowHeight).fillMaxWidth().pressable(pressedScale = 0.97f, onClick = onBack).padding(start = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.ui_back), tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(title, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.4.sp, maxLines = 1)
            }
        } else Text(
            title,
            color = Color.White.copy(alpha = 0.55f), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp,
            maxLines = 1,
            modifier = Modifier.height(DropHeaderHeight).padding(start = 12.dp, top = 6.dp),
        )
        rows(scope)
    }
}

@Composable
private fun DropRow(title: String, tag: String?, selected: Boolean, tagFirst: Boolean = false, onClick: () -> Unit) {
    val reduced = rememberReducedMotion()
    val check by animateFloatAsState(
        if (selected) 1f else 0f,
        if (reduced) tween(0) else if (selected) tween(380, easing = Motion.Pop) else tween(150),
        label = "dropCheck",
    )
    val fill by animateFloatAsState(if (selected) 0.16f else 0f, tween(if (reduced) 0 else 250), label = "dropFill")
    Row(
        Modifier
            .padding(bottom = DropRowGap)
            .fillMaxWidth()
            .height(DropRowHeight)
            .pressable(pressedScale = 0.97f, onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = fill))
            .padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tagFirst) {
            // The time first, then the title takes the rest (a chapter's title is the long part).
            Text(tag.orEmpty(), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.width(10.dp))
            Text(
                title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
        } else {
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Text(
            tag.orEmpty(),
            color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        }
        Icon(
            Icons.Rounded.Check, if (selected) stringResource(R.string.video_selected) else null, tint = Color.White,
            modifier = Modifier.size(18.dp).graphicsLayer {
                scaleX = 0.3f + 0.7f * check
                scaleY = 0.3f + 0.7f * check
                alpha = check.coerceIn(0f, 1f)
            },
        )
    }
}

private val DropWidth = 184.dp
/** The settings card: wide enough for "Quality  Auto · 1080p". */
private val HubWidth = 240.dp
private val HubRowHeight = 40.dp
/** A list's back row in the settings card: a proper touch target, unlike the plain title. */
private val BackRowHeight = 34.dp
private val AudioDropWidth = 264.dp
private val DropRowHeight = 38.dp
private val DropRowGap = 1.dp
private val DropHeaderHeight = 24.dp
/** Kept clear under the card: the time row and the scrubber. */
private val DropBottomReserve = 64.dp

/** The speed ruler as a sheet, for the controls on the video and fullscreen (the playback pill shows it inside the bar). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedSheet(state: PlayerState, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
    ) {
        // Scrolls: in fullscreen (landscape) the sheet is short.
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                stringResource(R.string.video_speed),
                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp),
            )
            SpeedPanelContent(state)
            Spacer(Modifier.height(28.dp))
        }
    }
}

internal fun qualityTag(height: Int): String? = when {
    height >= 2160 -> "4K"
    height >= 1440 -> "QHD"
    height >= 1080 -> str(R.string.video_quality_full_hd)
    height >= 720 -> "HD"
    height <= 240 -> str(R.string.video_quality_data_saver)
    else -> null
}

@Composable
internal fun QualityRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) c.primaryContainer else c.primaryContainer.copy(alpha = 0f))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if (selected) c.onPrimaryContainer else c.onSurface)
            if (subtitle != null) {
                Text(subtitle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (selected) c.onPrimaryContainer.copy(alpha = 0.75f) else c.onSurfaceVariant)
            }
        }
        if (selected) Icon(Icons.Rounded.Check, stringResource(R.string.video_selected), tint = c.onPrimaryContainer)
    }
}

/**
 * Keep the official handoff in reach even on a short stage.
 */
@Composable
internal fun BoxScope.ErrorPanel(message: String, state: PlayerState, onCollapse: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)))
    Column(
        Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.ErrorOutline, null, tint = Color.White, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(8.dp))
        if (state.botCheck && Account.signedIn) {
            Text(stringResource(R.string.player_error_bot_check), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.player_error_bot_check_signed_in), color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        } else {
            Text(message, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(12.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.offerYouTube) {
                Box(
                    Modifier.pressable(onClick = { state.openInYouTube(context) }).clip(CircleShape).background(Color.White).padding(horizontal = 18.dp, vertical = 9.dp),
                ) { Text(stringResource(R.string.video_open_in_youtube), color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
            }
            Box(
                Modifier.pressable(onClick = state::retry).clip(CircleShape).background(Color.White).padding(horizontal = 18.dp, vertical = 9.dp),
            ) { Text(stringResource(R.string.video_try_again), color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
            // GitHub #102: what Skipii noted on the way here, for an issue or an e-mail (Diagnostics.kt).
            val sendReport = rememberProblemReportSender(state)
            Box(
                Modifier.pressable(onClick = sendReport).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 18.dp, vertical = 9.dp),
            ) { Text(stringResource(R.string.report_send), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
        }
    }
}

/** A burst stays open this long after its last tap; further taps on that side add to it. */
private const val SeekBurstWindowMs = 600L

/**
 * Double-tap seek feedback: a glass pill at 22% / 78% across the video with the rewind /
 * fast-forward glyph and the burst's running total. Springs in; every tap ([taps] changes)
 * squishes it, dashes the glyph the way it seeks and throws sparks (the like Pop's burst).
 * Reduced motion: fade only.
 */
@Composable
private fun SeekBurstPill(side: Int, seconds: Int, taps: Int, active: Boolean, fullscreen: Boolean) {
    val reduced = rememberReducedMotion()
    val alpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(if (reduced) 0 else if (active) 140 else 200, easing = Motion.Emphasized),
        label = "seekPillAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (active || reduced) 1f else 0.4f,
        animationSpec = if (active) spring(dampingRatio = 0.5f, stiffness = 500f) else tween(200, easing = Motion.Emphasized),
        label = "seekPillScale",
    )
    val squishX = remember { Animatable(1f) }
    val squishY = remember { Animatable(1f) }
    val dash = remember { Animatable(0f) }
    val sparks = remember { Animatable(1f) } // 0→1 = sparks flying; 1 = none
    LaunchedEffect(taps) {
        if (taps == 0 || reduced) return@LaunchedEffect
        launch { squishX.animateTo(1f, keyframes { durationMillis = 440; 1.14f at 120; 0.96f at 270 }) }
        launch { squishY.animateTo(1f, keyframes { durationMillis = 440; 0.88f at 120; 1.04f at 270 }) }
        launch { dash.animateTo(0f, keyframes { durationMillis = 380; 1f at 115 }) }
        launch { sparks.snapTo(0f); sparks.animateTo(1f, tween(520, easing = Motion.Emphasized)) }
    }
    val sparkColor = MaterialTheme.colorScheme.primary
    val font = if (fullscreen) 20.sp else 16.sp
    Row(
        Modifier
            .layout { measurable, constraints ->
                val pill = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val centerX = constraints.maxWidth * (if (side < 0) 0.22f else 0.78f)
                    pill.place((centerX - pill.width / 2f).roundToInt(), (constraints.maxHeight - pill.height) / 2)
                }
            }
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale * squishX.value
                scaleY = scale * squishY.value
            }
            .drawBehind {
                val t = sparks.value
                if (t >= 1f) return@drawBehind
                // Eight sparks, from just inside the pill out past its edge, fading.
                val reach = size.width / 2f + 16.dp.toPx()
                for (i in 0 until 8) {
                    val a = (i / 8f + 1f / 16f) * 2f * PI.toFloat()
                    val from = Offset(cos(a) * size.width * 0.36f, sin(a) * 12.dp.toPx())
                    val to = Offset(cos(a) * reach, sin(a) * reach * 0.62f)
                    drawCircle(
                        (if (i % 2 == 0) sparkColor else Color.White).copy(alpha = 1f - t),
                        radius = 3.5.dp.toPx() * (1f - 0.65f * t),
                        center = center + from + (to - from) * t,
                    )
                }
            }
            .height(if (fullscreen) 48.dp else 40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(start = if (fullscreen) 14.dp else 11.dp, end = if (fullscreen) 18.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (side < 0) Icons.Rounded.FastRewind else Icons.Rounded.FastForward,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(if (fullscreen) 28.dp else 22.dp)
                .graphicsLayer { translationX = side * 6.dp.toPx() * dash.value },
        )
        Spacer(Modifier.width(8.dp))
        Text(if (side < 0) "−" else "+", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = font)
        RollingText("$seconds", Color.White, up = true, fontSize = font)
    }
}

/**
 * "2× ▸▸" at the top of the video while a finger holds it at [PlaybackSpeed.HOLD]: the double-tap
 * pill's glass, springing in; the glyph keeps dashing forward while held. Reduced motion: fade only.
 */
/** How much the picture grows to cover a [w]×[h] stage when it's laid out to fit it at [aspect]. */
private fun fillScale(w: Float, h: Float, aspect: Float): Float {
    if (w <= 0f || h <= 0f || aspect <= 0f) return 1f
    val stage = w / h
    return max(stage / aspect, aspect / stage)
}

/** A pinch must change the span by this share to switch zoom (less springs back). */
private const val ZoomDecide = 0.04f
/** Past fill (or under the whole picture) a pinch stretches the picture at most this share further. */
private const val ZoomStretch = 0.06f
/** The release speed handed to the spring is capped (zoom fractions per second), so a wild flick still lands softly. */
private const val ZoomFlingMax = 8f

/**
 * A pinch's scale [raw] (1 = the whole picture, [fill] = filling the stage), with a rubber band past either end:
 * at half the fingers' rate at first, easing off toward [ZoomStretch] more.
 */
private fun stretched(raw: Float, fill: Float): Float {
    fun give(over: Float) = ZoomStretch * (1f - exp(-over / (2f * ZoomStretch)))
    return when {
        raw > fill -> fill * (1f + give(raw / fill - 1f))
        raw < 1f -> 1f - give(1f - raw)
        else -> raw
    }
}

@Composable
private fun FastHoldPill(shown: Boolean, fullscreen: Boolean, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(if (reduced) 0 else if (shown) 140 else 200, easing = Motion.Emphasized),
        label = "holdPillAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (shown || reduced) 1f else 0.6f,
        animationSpec = if (shown) spring(dampingRatio = 0.5f, stiffness = 500f) else tween(200, easing = Motion.Emphasized),
        label = "holdPillScale",
    )
    if (alpha <= 0f) return
    val dash = remember { Animatable(0f) }
    LaunchedEffect(shown, reduced) {
        if (!shown || reduced) { dash.snapTo(0f); return@LaunchedEffect }
        while (true) dash.animateTo(0f, keyframes { durationMillis = 700; 1f at 220 })
    }
    val font = if (fullscreen) 20.sp else 16.sp
    Row(
        modifier
            .graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale }
            .height(if (fullscreen) 48.dp else 40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(start = if (fullscreen) 18.dp else 15.dp, end = if (fullscreen) 14.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${PlaybackSpeed.HOLD.roundToInt()}×", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = font)
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Rounded.FastForward,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(if (fullscreen) 28.dp else 22.dp)
                .graphicsLayer { translationX = 4.dp.toPx() * dash.value },
        )
    }
}

/**
 * Play/pause that changes shape with state: a squircle while playing, a circle when
 * paused (Material 3 Expressive shape morph). Shows a spinner while buffering.
 */
@Composable
fun MorphPlayButton(
    playing: Boolean,
    buffering: Boolean,
    size: Dp,
    container: Color,
    content: Color,
    enabled: Boolean = true,
    backdrop: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val reduced = rememberReducedMotion()
    val radius by animateDpAsState(
        targetValue = if (playing) size * 0.33f else size / 2,
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "playShape",
    )
    Box(
        modifier = Modifier
            .size(size)
            .pressable(enabled = enabled, onClick = onClick)
            .clip(RoundedCornerShape(radius))
            .then(backdrop)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        if (buffering) {
            CircularProgressIndicator(color = content, strokeWidth = 3.dp, modifier = Modifier.size(size * 0.42f))
        } else {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (playing) R.string.video_pause else R.string.video_play),
                tint = content,
                modifier = Modifier.size(size * 0.46f),
            )
        }
    }
}

/**
 * Scrubber: buffered and played tracks, a knob that grows while dragging. Thin and white on
 * the video; the audio-only stage passes its own colors and sizes. With [chapters] (start
 * times) the line has a gap at each chapter, as the portrait playback head does.
 */
@Composable
private fun Scrubber(
    segments: List<SponsorBlock.Segment>,
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onPreview: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    track: Color = Color.White.copy(alpha = 0.3f),
    buffered: Color = Color.White.copy(alpha = 0.5f),
    played: Color = Color.White,
    trackHeight: Dp = 4.dp,
    knob: Dp = 7.dp,
    knobDragging: Dp = 9.dp,
    chapters: List<Long> = emptyList(),
    onCancel: () -> Unit = {},
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val latestDurationMs by androidx.compose.runtime.rememberUpdatedState(durationMs)
    val latestOnPreview by androidx.compose.runtime.rememberUpdatedState(onPreview)
    val latestOnSeek by androidx.compose.runtime.rememberUpdatedState(onSeek)
    val latestOnCancel by androidx.compose.runtime.rememberUpdatedState(onCancel)
    LaunchedEffect(enabled) {
        if (!enabled && dragFraction != null) {
            dragFraction = null
            latestOnCancel()
        }
    }
    val duration = durationMs.coerceAtLeast(1L)
    val playedFraction = dragFraction ?: (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedMs.toFloat() / duration).coerceIn(0f, 1f)
    val knobRadius by animateDpAsState(if (dragFraction != null) knobDragging else knob, label = "knob")
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            // Its own layer, so the chapter gaps can be cut out of the line.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val d = latestDurationMs
                    if (d > 0) latestOnSeek((offset.x / size.width * d).toLong())
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val d = latestDurationMs
                        if (d <= 0) return@detectHorizontalDragGestures
                        dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        latestOnPreview((dragFraction!! * d).toLong())
                    },
                    onDragEnd = {
                        val d = latestDurationMs
                        val frac = dragFraction
                        dragFraction = null
                        if (frac != null && d > 0) latestOnSeek((frac * d).toLong()) else latestOnCancel()
                    },
                    onDragCancel = {
                        dragFraction = null
                        latestOnCancel()
                    },
                ) { change, _ ->
                    val d = latestDurationMs
                    if (d <= 0) return@detectHorizontalDragGestures
                    change.consume()
                    dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    latestOnPreview((dragFraction!! * d).toLong())
                }
            },
    ) {
        val trackH = trackHeight.toPx()
        val y = size.height / 2f - trackH / 2f
        val r = CornerRadius(trackH / 2f)
        drawRoundRect(track, Offset(0f, y), Size(size.width, trackH), r)
        drawRoundRect(buffered, Offset(0f, y), Size(size.width * bufferedFraction, trackH), r)
        drawRoundRect(played, Offset(0f, y), Size(size.width * playedFraction, trackH), r)
        // SponsorBlock segments, in their category colors, over the track.
        segments.forEach { seg ->
            val x0 = size.width * (seg.startMs.toFloat() / duration).coerceIn(0f, 1f)
            val x1 = size.width * (seg.endMs.toFloat() / duration).coerceIn(0f, 1f)
            if (x1 > x0) drawRect(seg.category.color, Offset(x0, y), Size(x1 - x0, trackH))
        }
        val gap = EdgeChapterGap.toPx()
        chapters.forEach { start ->
            val x = size.width * (start.toFloat() / duration)
            if (x > 0f && x < size.width) drawRect(Color.Black, Offset(x - gap / 2f, y), Size(gap, trackH), blendMode = BlendMode.Clear)
        }
        drawCircle(played, radius = knobRadius.toPx(), center = Offset(size.width * playedFraction, size.height / 2f))
    }
}

