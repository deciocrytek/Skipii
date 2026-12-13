package com.decio.skipii

import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.exp
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW

// ── Geometry shared with the morph (MainActivity builds MorphGeometry from these) ──

// The video runs edge to edge as a plain rectangle, right under the status bar (Derek).
internal val StageTopGap = 0.dp
/** A longer title folds to one line with a chevron (#34). */
private const val TitleMaxLines = 3
/** How far up the screen (share of its height) the video's top edge gets before the status bar starts turning black. */
private const val StatusBlackFromUp = 0.25f
/** Morph progress by which the status bar over the video is fully black. */
private const val StatusBlackEnd = 0.9f
internal val StageSideGap = 0.dp
internal val StageRadius = 0.dp
internal val MiniHeight = 70.dp
internal val MiniRadius = 24.dp
internal val MiniThumbStart = 7.dp
internal val MiniThumbWidth = 92.dp
internal val MiniThumbHeight = 52.dp
internal val MiniThumbRadius = 17.dp
/**
 * The portrait video takes the video's own shape (Derek, 2026-10-10: no black bars), from
 * 4:5 for tall videos to 2.4:1 for wide ones; anything beyond fits inside with bars.
 */
internal const val StageMinAspect = 0.8f
internal const val StageMaxAspect = 2.4f
/**
 * The stage never takes more than this share of the window's height: in a short split-screen
 * pane a tall video would otherwise push the details (and half the video) off the bottom.
 * On a full phone screen 4:5 stays under it, so nothing changes there.
 */
internal const val StageMaxHeightShare = 0.6f
/** Morph progress after which the details and tint start fading in (tuning dial). */
private const val DetailsFadeStart = 0.55f

// ── Full player (portrait) ─────────────────────────────────────────────────────

/** How the open player is laid out on this window (Rail 3 on big screens, 2026-11-02). */
sealed interface PlayerLayout {
    /** The phone page: the video pinned on top, details, comments card and More videos under it. */
    data object Phone : PlayerLayout
    /** A tablet: video, details and comments in one scroll; More videos in a column [moreWidth] wide on the right. */
    data class Tablet(val moreWidth: Dp) : PlayerLayout
    /** An open foldable: the video across the top; details and comments on the left page (up to the fold at [foldX]), More videos on the right. */
    data class Book(val foldX: Dp) : PlayerLayout
    /** A tablet held upright (#61): beside the rail, the video across the top; under it details and comments, More videos [moreWidth] wide on the right. */
    data class Stacked(val moreWidth: Dp) : PlayerLayout
}

@Composable
fun PlayerScreen(
    state: PlayerState,
    morph: PlayerMorph,
    onOpen: (VideoItem) -> Unit,
    onCollapse: () -> Unit,
    onFullscreen: () -> Unit,
    /** Room the floating player bar (the nav pill over the player) takes at the bottom. */
    bottomClearance: androidx.compose.ui.unit.Dp,
    /** The phone page, or Rail 3 on a wide window (Adaptive.kt). */
    layout: PlayerLayout = PlayerLayout.Phone,
    /** How far left of the player the black status strip reaches (over the rail beside a tablet's player). */
    statusBleed: Dp = 0.dp,
    /** True while the floating player bar has its card, panel, or scrub track open. */
    barBusy: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val item = state.current ?: return
    // Collapsing (or collapsed): the player gives up the screen immediately, so the
    // mini-player underneath answers taps and swipes even while the animation finishes.
    val interactive = state.expanded || morph.dragging
    // A drag on the video or details whose page goes away mid-gesture (turning to fullscreen)
    // never gets its release: settle it here, or the morph stays "dragging" for good.
    DisposableEffect(morph) { onDispose { morph.settle(0f, reducedMotion = false) } }
    val showDetails by remember { derivedStateOf { state.expanded || morph.dragging || morph.progress.value > DetailsFadeStart } }
    val details = state.details
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var descriptionOpen by remember(item.id) { mutableStateOf(false) }
    // Audio only (Derek, 2026-10-25): the open player has no video space at all — the stage
    // folds away (the picture fading and lifting as its height closes) and unfolds for video.
    // Only on the fully open player: swiping it down unfolds it again, so the thumbnail still
    // lands in the mini-player. With the controls on the video (PlayerControls) it never folds:
    // the audio stage holds them (VideoStage).
    val reduced = rememberReducedMotion()
    val fold = remember { Animatable(if (AudioOnly.enabled) 1f else 0f) }
    LaunchedEffect(AudioOnly.enabled) {
        val target = if (AudioOnly.enabled) 1f else 0f
        if (reduced) fold.snapTo(target) else fold.animateTo(target, spring(dampingRatio = 1f, stiffness = 260f, visibilityThreshold = 0.0005f))
    }
    // Derek, 2026-10-26: over a video the status bar is pitch black (white icons); audio only
    // and the pages keep the page look. It fades from the page's own color once the video's top
    // edge is a quarter of the way up the screen (black before the growing frame reaches the
    // top), and out with the fold.
    val blackStatus = {
        val g = morph.geometry
        // The video's top edge travels from the mini-player's thumbnail to the stage's top.
        val start = if (g == null) StatusBlackFromUp else ((g.miniThumb.top - g.screen.height * (1f - StatusBlackFromUp)) / (g.miniThumb.top - g.stage.top))
        ramp(morph.progress.value, start.coerceIn(0f, StatusBlackEnd - 0.1f), StatusBlackEnd) * (1f - fold.value)
    }
    LaunchedEffect(Unit) { snapshotFlow { blackStatus() > 0.5f }.collect { StatusBarOverVideo.on = it } }
    DisposableEffect(Unit) { onDispose { StatusBarOverVideo.on = false } }

    val pageColor = c.surface
    val miniColor = c.surfaceContainerHighest
    Box(
        Modifier
            .fillMaxSize()
            // The morph's moving frame: the mini-player card growing to the full screen.
            .graphicsLayer {
                val g = morph.geometry ?: return@graphicsLayer
                val p = morph.progress.value
                // The page itself becomes the mini-player card. Its bottom edge holds at the
                // card's bottom until well into the open (and from there on the way down), so
                // it never sweeps over the tab bar.
                val full = Rect(Offset.Zero, size)
                val frame = Rect(
                    lerpF(g.miniCard.left, full.left, p), lerpF(g.miniCard.top, full.top, p),
                    lerpF(g.miniCard.right, full.right, p), lerpF(g.miniCard.bottom, full.bottom, ramp(p, 0.3f)),
                )
                shape = RoundRectClip(frame, lerpF(g.miniRadius, 0f, p.coerceIn(0f, 1f)))
                clip = true
            }
            .drawBehind {
                val p = morph.progress.value
                // Opaque throughout: at the small end it IS the mini-player card (same color).
                drawRect(lerpColor(miniColor, pageColor, ramp(p, 0f, 0.6f)))
            }
            // Open: a hit target over the whole screen, so taps never reach the tabs beneath.
            // Collapsing: no hit target at all, so touches fall through to the mini-player.
            .then(if (interactive) Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } } else Modifier),
    ) {
        // Soft tint behind the video, fading into the page.
        Box(
            Modifier.fillMaxWidth().height(520.dp)
                .graphicsLayer { alpha = ramp(morph.progress.value, DetailsFadeStart) }
                .background(Brush.verticalGradient(listOf(c.primaryContainer.copy(alpha = 0.75f), c.surface))),
        )
        // The pages' note, Undo included (removing from the queue, muting a channel).
        QueueMessage(state, Modifier.align(Alignment.BottomCenter).zIndex(1f).padding(bottom = bottomClearance + 8.dp))
        UpNextPill(
            state = state,
            suppressed = barBusy || state.sheet != null || state.actionMessage != null || !state.expanded || morph.dragging,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(1f)
                .padding(horizontal = 16.dp)
                .padding(bottom = bottomClearance + 8.dp),
        )
        // The details (and on a phone More videos; on a wide window the comments) in one list that
        // rides along under the video's bottom edge as the player opens and only fades in for the
        // last stretch, so they never overlap the video mid-morph.
        val listLook = Modifier.graphicsLayer {
            val p = morph.progress.value
            // Under the comments panel they stay hidden while the player moves, so
            // the two never show through each other as the panel fades out.
            alpha = if (p < 1f && state.sheet.isPanel) 0f else ramp(p, DetailsFadeStart)
            val g = morph.geometry
            translationY = if (g != null) lerpF(g.miniThumb.bottom - g.stage.bottom, 0f, p) else 0f
        }
        @Composable
        fun DetailsList(modifier: Modifier) = LazyColumn(
            modifier = modifier.nestedScroll(morph.nestedScroll).then(listLook),
            contentPadding = PaddingValues(bottom = bottomClearance + 16.dp),
        ) {
            // GitHub #102: a video that never starts (and never fails) offers a problem report. Always the first
            // item, empty until then: an item inserted above the first visible one would land out of sight.
            item(key = "stuck") { StuckNote(state, Modifier.padding(horizontal = 16.dp)) }
            item(key = "info") {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Spacer(Modifier.height(18.dp))
                        // GitHub #34 (Derek: only when it runs past three lines): a long title shows one line and a
                        // chevron; tapping it (or "…more") opens the whole title with the description.
                        val titleStyle = LocalTextStyle.current.merge(
                            androidx.compose.ui.text.TextStyle(
                                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.6).sp,
                            ),
                        )
                        val titleMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val chevron = 30.dp
                            val long = remember(item.title, constraints.maxWidth, titleStyle) {
                                titleMeasurer.measure(
                                    item.title, titleStyle,
                                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxWidth),
                                ).lineCount > TitleMaxLines
                            }
                            if (!long) {
                                Text(item.title, style = titleStyle)
                            } else {
                                val turn by animateFloatAsState(if (descriptionOpen) 180f else 0f, label = "titleChevron")
                                Row(
                                    Modifier.fillMaxWidth().pressable(pressedScale = 0.98f) { descriptionOpen = !descriptionOpen },
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Text(
                                        item.title, style = titleStyle, modifier = Modifier.weight(1f).animateContentSize(),
                                        maxLines = if (descriptionOpen) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        Icons.Rounded.ExpandMore,
                                        contentDescription = stringResource(if (descriptionOpen) R.string.player_description_less else R.string.player_description_more),
                                        tint = c.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 4.dp, top = 1.dp).size(chevron - 4.dp).graphicsLayer { rotationZ = turn },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        val upcoming = state.upcoming
                        // A live stream's watching count, shown in live red (only it: Neon).
                        val liveWatching = if (state.isLive) (state.liveChat.watching.takeIf { it >= 0 } ?: details?.item?.views ?: item.views).takeIf { it >= 0 }?.let { watchingLine(it) } else null
                        val stats = when {
                            // Scheduled for tomorrow, 9:00 AM · 11 waiting
                            upcoming != null -> listOfNotNull(
                                scheduledLine(upcoming.startsAt),
                                item.views.takeIf { it > 0 }?.let { waitingLine(it) },
                            ).joinDots()
                            // 1,425 watching · Started 11 hours ago · 12K likes
                            state.isLive -> listOfNotNull(
                                liveWatching,
                                details?.liveSince?.let { liveSinceLine(it) },
                                details?.likes?.takeIf { it > 0 }?.let { plural(R.plurals.player_likes, compactQuantity(it), formatCount(it)) },
                            ).joinDots()
                            else -> listOfNotNull(
                                item.views.takeIf { it >= 0 }?.let { viewsLine(it) },
                                displayAge(item.uploaded)?.ifBlank { null },
                                details?.likes?.takeIf { it > 0 }?.let { plural(R.plurals.player_likes, compactQuantity(it), formatCount(it)) },
                            ).joinDots()
                        }
                        val hasDescription = !details?.description?.text.isNullOrBlank()
                        // One text: "…more" follows the stats and wraps with them. As a second Text in a Row it got
                        // only what the stats left, and a long line (Spanish) stood it up a letter a line.
                        val more = if (hasDescription) stringResource(if (descriptionOpen) R.string.player_description_less else R.string.player_description_more) else null
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                // Live: the watching count in live red, the rest as usual (screen 2).
                                val lead = liveWatching?.takeIf { stats.startsWith(it) }.orEmpty()
                                if (lead.isNotEmpty()) withStyle(androidx.compose.ui.text.SpanStyle(color = LiveRed, fontWeight = FontWeight.ExtraBold)) { append(lead) }
                                append(stats.removePrefix(lead))
                                if (more != null) {
                                    append("  ")
                                    withStyle(androidx.compose.ui.text.SpanStyle(color = c.onSurface, fontWeight = FontWeight.ExtraBold)) { append(more) }
                                }
                            },
                            modifier = if (hasDescription) Modifier.pressable(pressedScale = 0.98f) { descriptionOpen = !descriptionOpen } else Modifier,
                            color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                        if (descriptionOpen && details != null) {
                            DescriptionText(details.description, state, Modifier.padding(top = 10.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val openChannel = LocalChannelOpener.current
                            val channelUrl = details?.item?.channelUrl ?: item.channelUrl
                            // Avatar + name open the channel (the Subscribe button beside them doesn't).
                            Row(
                                Modifier.weight(1f).pressable(enabled = channelUrl != null, pressedScale = 0.97f) { channelUrl?.let(openChannel) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                            ChannelAvatar(details?.item?.avatar ?: item.avatar, item.channel, size = 46)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.channel, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                details?.subscribers?.takeIf { it > 0 }?.let {
                                    Text(subscribersLine(it), color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            }
                            state.accountState?.let { account ->
                                val subscribed = account.subscribed ?: return@let
                                val channelId = account.channelId ?: channelUrl?.substringAfter("/channel/", "")?.takeIf { it.startsWith("UC") }
                                SubscribeWithBell(
                                    subscribed,
                                    channel = channelId?.let { BellChannel(it, item.channel.ifBlank { null }, details?.item?.avatar ?: item.avatar) },
                                    onSubscribe = state::toggleSubscribe,
                                    onMessage = { state.actionMessage = it },
                                )
                            }
                        }
                        if (upcoming != null) {
                            // A scheduled stream (screen 6): only the reminder; nothing to like, save or download yet.
                            NotifyMeButton(item, upcoming.startsAt, onMessage = { state.actionMessage = it })
                        } else {
                        // Speed and audio only live in the player's bar now (PlayerBar.kt).
                        PlayerActions(state)
                        QueueCard(state, onOpen = { state.sheet = PlayerSheet.Queue })
                        // The live chat (or a past stream's replay) above the comments; a live stream's comments are
                        // usually off, and then the chat card stands alone (screen 2).
                        LiveChatCard(state.liveChat, onOpen = { state.sheet = PlayerSheet.Chat })
                        // Wide windows list the comments under the details instead (inlineComments).
                        if (layout == PlayerLayout.Phone && !(state.liveChat.entry != null && state.comments.disabled)) {
                            CommentsCard(state.comments, onOpen = { state.sheet = PlayerSheet.Comments })
                        }
                        }
                    }
            }
            if (layout == PlayerLayout.Phone) {
                    val related = details?.related.orEmpty()
                    if (related.isNotEmpty()) {
                        item(key = "moreTitle") { MoreVideosHeader() }
                        items(related, key = { "rel-" + it.id }) { video ->
                            // Swipe right to queue, as on every list of videos (Swipe.kt).
                            SwipeVideo(video, Modifier.padding(horizontal = 20.dp), inset = VideoRowInset, corner = VideoRowCorner) {
                                VideoRow(video, onClick = { onOpen(video) })
                            }
                        }
                    } else if (state.loading) {
                        item(key = "loading") {
                            Box(Modifier.fillMaxWidth().padding(top = 40.dp), Alignment.Center) {
                                CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                            }
                        }
                    }
            } else {
                inlineComments(state.comments)
            }
        }
        when (layout) {
            PlayerLayout.Phone -> Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(top + StageTopGap))
                // Pinned: the video stays put while the details scroll beneath it.
                VideoStage(state, morph, fold, onCollapse, onFullscreen, interactive)
                // While collapsing the details are invisible anyway; leaving them out keeps them
                // from catching touches meant for the mini-player.
                if (!showDetails) Spacer(Modifier.weight(1f)) else DetailsList(Modifier.weight(1f))
            }
            // Tablet (Rail 3): the video, its details and the comments in one scroll on the left;
            // More videos always in the column on the right, so the next thing to watch never moves.
            is PlayerLayout.Tablet -> Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f)) {
                    Spacer(Modifier.height(top + StageTopGap))
                    VideoStage(state, morph, fold, onCollapse, onFullscreen, interactive)
                    if (!showDetails) Spacer(Modifier.weight(1f)) else DetailsList(Modifier.weight(1f))
                }
                if (showDetails) {
                    MoreVideosColumn(
                        state, onOpen,
                        // The bar is centred on the screen, so it stands over this column too.
                        contentPadding = PaddingValues(top = top + 4.dp, bottom = bottomClearance + 16.dp),
                        modifier = Modifier.width(layout.moreWidth).fillMaxHeight().then(listLook),
                    )
                }
            }
            // A tablet held upright: as the open foldable, but beside the rail and split by More videos' width.
            is PlayerLayout.Stacked -> Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(top + StageTopGap))
                VideoStage(state, morph, fold, onCollapse, onFullscreen, interactive)
                if (!showDetails) Spacer(Modifier.weight(1f)) else Row(Modifier.weight(1f)) {
                    DetailsList(Modifier.weight(1f))
                    MoreVideosColumn(
                        state, onOpen,
                        contentPadding = PaddingValues(bottom = bottomClearance + 16.dp),
                        modifier = Modifier.width(layout.moreWidth).fillMaxHeight().then(listLook),
                    )
                }
            }
            // Open foldable: the video across the top; under it the details and comments on the left
            // page, More videos on the right (Derek, 2026-11-02, after trying them the other way round).
            is PlayerLayout.Book -> Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(top + StageTopGap))
                VideoStage(state, morph, fold, onCollapse, onFullscreen, interactive)
                if (!showDetails) Spacer(Modifier.weight(1f)) else Row(Modifier.weight(1f)) {
                    DetailsList(Modifier.width(layout.foldX))
                    MoreVideosColumn(
                        state, onOpen,
                        // The bar is centred on the screen, so it stands over this page too.
                        contentPadding = PaddingValues(bottom = bottomClearance + 16.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight().then(listLook),
                    )
                }
            }
        }
        // The page's bottom vignette, as on the tabs: the details dissolve behind the player
        // bar instead of running hard into it. Drawn only, never touchable.
        val vignette = remember(pageColor) { vignetteBrush(pageColor, opaqueAtTop = false) }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bottom + 130.dp)
                .graphicsLayer { alpha = ramp(morph.progress.value, DetailsFadeStart) }
                .drawBehind { drawRect(vignette) },
        )
        // Swiping home from the bottom edge never scrolls the details (open player only: while
        // collapsing, touches must still fall through to the mini-player).
        if (interactive) BottomGestureGuard(Modifier.align(Alignment.BottomCenter))
        // The mini-player's title and buttons travel with the shrinking video and fade in as
        // it lands, so the page turns into the mini-player rather than flying to one.
        MorphingMiniDetails(state, morph)

        // Comments open as a panel whose top sits just under the video. Swiping the player down
        // takes it along like the details (under the video's bottom edge, fading out), and it's
        // closed once the details are gone, so it never shrinks into the mini-player or comes
        // back with the next open (GitHub #33).
        LaunchedEffect(showDetails) { if (!showDetails && state.sheet.isPanel) state.sheet = null }
        if (state.sheet.isPanel && showDetails) {
            // Where it rests: just under the video, over the pane with the details.
            val restTop = morph.geometry?.let { g -> with(LocalDensity.current) { g.stage.bottom.toDp() } + 10.dp } ?: panelRestTop(state)
            Box(
                when (layout) {
                    is PlayerLayout.Book -> Modifier.fillMaxHeight().width(layout.foldX)
                    is PlayerLayout.Tablet -> Modifier.fillMaxSize().padding(end = layout.moreWidth)
                    is PlayerLayout.Stacked -> Modifier.fillMaxSize().padding(end = layout.moreWidth)
                    PlayerLayout.Phone -> Modifier.fillMaxSize()
                }
                    .graphicsLayer {
                    val p = morph.progress.value
                    alpha = ramp(p, DetailsFadeStart)
                    val g = morph.geometry
                    translationY = if (g != null) lerpF(g.miniThumb.bottom - g.stage.bottom, 0f, p) else 0f
                },
            ) {
                when (state.sheet) {
                    PlayerSheet.Transcript -> TranscriptPanel(state, partialTop = restTop, onClose = { state.sheet = null })
                    PlayerSheet.Chat -> LiveChatPanel(state.liveChat, partialTop = restTop, onClose = { state.sheet = null })
                    else -> CommentsPanel(state.comments, partialTop = restTop, onClose = { state.sheet = null })
                }
            }
        }
    }
    // Outside the morph's frame, so it never slides in with the card: it just fades over
    // whatever the status bar shows.
    Box(
        Modifier
            .layout { measurable, constraints ->
                // Wider than the player by [statusBleed], placed that far left.
                val bleed = statusBleed.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + bleed, maxWidth = constraints.maxWidth + bleed))
                layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
            }
            .height(top)
            .graphicsLayer { alpha = blackStatus() }
            .background(Color.Black),
    )
}

/**
 * Wide windows (Rail 3): More videos as a column of its own beside the details, always there. Filters
 * for the open video's channel and the rest when More videos holds both.
 */
@Composable
private fun MoreVideosColumn(state: PlayerState, onOpen: (VideoItem) -> Unit, contentPadding: PaddingValues, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val related = state.details?.related.orEmpty()
    val channel = state.current?.channel.orEmpty()
    val fromChannel = remember(related, channel) { related.filter { channel.isNotBlank() && it.channel == channel } }
    // 0 all, 1 from this channel, 2 the rest; back to all for each video.
    var filter by remember(state.current?.id) { mutableIntStateOf(0) }
    val shown = when (filter) {
        1 -> fromChannel
        2 -> related.filter { it !in fromChannel }
        else -> related
    }
    LazyColumn(modifier, contentPadding = contentPadding) {
        item(key = "title") { MoreVideosHeader() }
        if (fromChannel.isNotEmpty() && fromChannel.size < related.size) item(key = "filters") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterPill(stringResource(R.string.player_more_all), filter == 0) { filter = 0 }
                FilterPill(stringResource(R.string.player_more_from, channel), filter == 1) { filter = 1 }
                FilterPill(stringResource(R.string.player_more_related), filter == 2) { filter = 2 }
            }
        }
        items(shown, key = { "more-" + it.id }) { video ->
            SwipeVideo(video, Modifier.padding(horizontal = 16.dp), inset = VideoRowInset, corner = VideoRowCorner) {
                VideoRow(video, onClick = { onOpen(video) })
            }
        }
        if (related.isEmpty() && state.loading) item(key = "loading") {
            Box(Modifier.fillMaxWidth().padding(top = 40.dp), Alignment.Center) {
                CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
            }
        }
    }
}

/** A filter above a list: full primary when picked, a quiet tone otherwise (no outline, no ripple). */
@Composable
internal fun FilterPill(text: String, selected: Boolean, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primary else c.surfaceContainerHigh, label = "filterPill")
    val ink by animateColorAsState(if (selected) c.onPrimary else c.onSurfaceVariant, label = "filterInk")
    Box(
        Modifier.height(36.dp).pressable(onLongClick = onLongClick, onClick = onClick).clip(RoundedCornerShape(18.dp)).background(bg).padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/**
 * Where a panel opened over the player rests: just under the portrait video. The comments
 * panel opens to here, and Save to playlist stops at the same height.
 */
@Composable
fun panelRestTop(state: PlayerState): Dp {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    return top + StageTopGap + (screenW - StageSideGap * 2) / state.stageAspect + 10.dp
}

/**
 * The pinned video in portrait: the morph's container-transform layer around [VideoContent]
 * (with the controls on the video, also its bottom-edge playback head).
 * Swiping it down minimizes (the morph). Swiping it up while open goes fullscreen, as in the
 * YouTube app (Derek, 2026-10-10): the video swells under the finger, and past
 * [FullscreenPull] or with a flick it turns to landscape; short of that it eases back.
 */
@Composable
private fun VideoStage(state: PlayerState, morph: PlayerMorph, fold: Animatable<Float, *>, onCollapse: () -> Unit, onFullscreen: () -> Unit, interactive: Boolean) {
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    // The height follows the video; when its real shape arrives the change eases in.
    val aspect by animateFloatAsState(
        state.stageAspect,
        if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 380f),
        label = "stageAspect",
    )
    val pullUp = remember { Animatable(0f) }
    val pullDistance = with(LocalDensity.current) { FullscreenPull.toPx() }
    // Each gesture's first move decides: up on the open player pulls toward fullscreen,
    // anything else drives the morph.
    var decided by remember { mutableStateOf(false) }
    var pulling by remember { mutableStateOf(false) }
    // Rubber band: up to 6% bigger, ever more slowly, growing down from the top edge.
    val swell = { 1f + 0.06f * (1f - exp(-pullUp.value / (pullDistance * 1.5f))) }
    val folded = { if (PlayerControls.inBar) fold.value * ramp(morph.progress.value, 0.8f) else 0f }
    val stage = Modifier
        .graphicsLayer { clip = folded() > 0.001f }
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val k = 1f - folded()
            layout(placeable.width, (placeable.height * k).roundToInt()) {
                placeable.placeWithLayer(0, 0) {
                    alpha = ramp(k, 0.1f, 0.85f)
                    translationY = -placeable.height * 0.3f * (1f - k)
                }
            }
        }
        .padding(horizontal = StageSideGap)
        .fillMaxWidth()
        .aspectRatio(aspect)
        .graphicsLayer {
            val k = swell()
            scaleX = k
            scaleY = k
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
        // Container transform: at progress 0 the video's centred 16:9 part sits exactly
        // on the mini-player's thumbnail (scale, position and corner radius); at 1 the
        // whole stage is home.
        .graphicsLayer {
            val g = morph.geometry
            val p = morph.progress.value
            if (g != null) {
                val f = g.videoFrame(size, p)
                scaleX = f.scale
                scaleY = f.scale
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = f.offset.x
                translationY = f.offset.y
                // Radius in layer space: divided by the scale so the small version
                // shows the thumbnail's 17 dp corners, not a shrunken 28 dp.
                shape = RoundRectClip(f.window, lerpF(g.thumbRadius / f.startScale, g.stageRadius, p.coerceIn(0f, 1f)))
            } else {
                shape = RoundedCornerShape(StageRadius)
            }
            clip = true
            // Only while it floats mid-morph; landed, it is a flat edge-to-edge rectangle.
            shadowElevation = 14.dp.toPx() * (1f - p).coerceIn(0f, 1f)
            ambientShadowColor = Color.Black.copy(alpha = 0.25f)
            spotShadowColor = Color.Black.copy(alpha = 0.35f)
        }
        .draggable(
            state = rememberDraggableState { delta ->
                if (!decided) {
                    decided = true
                    pulling = delta < 0f && state.expanded && !state.fullscreen && !AudioOnly.enabled && !state.audioOnlyDownload && morph.progress.value >= 0.999f
                }
                if (pulling) scope.launch(start = CoroutineStart.UNDISPATCHED) { pullUp.snapTo((pullUp.value - delta).coerceAtLeast(0f)) }
                else morph.dragBy(delta)
            },
            orientation = Orientation.Vertical,
            onDragStopped = { velocity ->
                val wasPulling = pulling
                decided = false
                pulling = false
                if (wasPulling) {
                    if (pullUp.value > pullDistance || velocity < -PlayerMorph.FLING_PX_PER_S) onFullscreen()
                    if (reduced) pullUp.snapTo(0f) else pullUp.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                } else {
                    morph.settle(velocity, reduced)
                }
            },
        )
    // Controls appear only once the video has nearly landed, so they never ride the morph.
    val controlsAlpha = { ramp(morph.progress.value, 0.7f) }
    // Audio only ↔ video in place (Derek, 2026-10-14): [cover] is how much of the audio stage
    // lies over the video, [gather] its controls coming together.
    val audio = AudioOnly.enabled
    val cover = remember { Animatable(if (audio) 1f else 0f) }
    val gather = remember { Animatable(if (audio) 1f else 0f) }
    LaunchedEffect(audio) {
        if (reduced) { cover.snapTo(if (audio) 1f else 0f); gather.snapTo(if (audio) 1f else 0f); return@LaunchedEffect }
        if (audio) {
            launch { cover.animateTo(1f, tween(AudioSwitchMs, easing = Motion.Emphasized)) }
            delay(AudioSwitchMs / 3L)
            gather.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 420f))
        } else {
            // Straight away (Derek: waiting for the video felt like the tap hadn't registered).
            // Underneath, the video shows its thumbnail and a spinner until a fresh frame
            // arrives ([PlayerState.videoStale]).
            launch { gather.animateTo(0f, tween(AudioSwitchMs / 2, easing = Motion.Emphasized)) }
            cover.animateTo(0f, tween(AudioSwitchMs, easing = Motion.Emphasized))
        }
    }
    val showVideo by remember { derivedStateOf { !AudioOnly.enabled || cover.value < 1f } }
    val showAudio by remember { derivedStateOf { AudioOnly.enabled || cover.value > 0f } }
    // With the controls on the video, its bottom edge is the playback head (VideoView.kt's videoEdge),
    // drawn out here, past the stage's clip, so its knob can overhang the edge; above the details below.
    val onVideo = !PlayerControls.inBar
    val edge = remember { EdgeScrub() }
    Box(
        Modifier
            .zIndex(1f)
            .videoEdge(
                state, edge,
                enabled = onVideo && interactive && !audio,
                shown = { if (onVideo) ramp(morph.progress.value, 0.85f) * (1f - cover.value) else 0f },
                scale = swell,
            ),
    ) {
    Box(stage) {
        if (showVideo) {
            VideoContent(
                state = state,
                fullscreen = false,
                interactive = interactive,
                // A tap on the shrinking video brings the player straight back.
                onInactiveTap = { state.expanded = true },
                onCollapse = onCollapse,
                onToggleFullscreen = onFullscreen,
                controlsAlpha = controlsAlpha,
                edge = if (onVideo) edge else null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // A scheduled stream: its countdown over the thumbnail (screen 6).
        if (state.upcoming != null) UpcomingStage(state, Modifier.fillMaxSize().graphicsLayer { alpha = ramp(morph.progress.value, 0.5f) })
        // Behind live with a panel over the bar (chat, comments): Go live moves onto the video (screen 4).
        if (state.isLive && !state.atLiveEdge && state.sheet.isPanel && PlayerControls.inBar) {
            GoLivePill(state, Modifier.align(Alignment.TopStart).padding(10.dp).graphicsLayer { alpha = controlsAlpha() }, onVideo = true, enabled = interactive)
        }
        if (showAudio) {
            AudioOnlyStage(
                state = state,
                interactive = interactive && audio,
                onInactiveTap = { state.expanded = true },
                progress = { morph.progress.value },
                controlsAlpha = controlsAlpha,
                cover = { cover.value },
                gather = { gather.value },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    }
}

/** Audio only ↔ video: how long the audio stage takes to cover (or uncover) the picture. */
private const val AudioSwitchMs = 360

/** How far a swipe up on the open video travels before it goes fullscreen on release. */
private val FullscreenPull = 64.dp

// ── Account actions (signed in) ────────────────────────────────────────────────
// Subscribe + bell: SubscribeWithBell (Bell.kt), shared with the channel page.

/**
 * The action row: like | dislike, Save and Playlist (signed in), then Share (GitHub issue #19; signed out
 * it's the whole row). It runs edge to edge inside so a long like count scrolls it sideways instead of squeezing
 * the buttons, and the like sparks still have room to fly.
 */
@Composable
private fun PlayerActions(state: PlayerState) {
    Row(
        Modifier
            .padding(top = 14.dp)
            .bleed(20.dp)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.accountState != null) AccountActions(state)
        val context = LocalContext.current
        val item = state.current
        // Downloads (0.6.0): after Playlist, before Share (Neon's spec). Not for a stream on air (it has no end).
        if (!state.isLive) item?.let { video -> DownloadPill(video) { state.downloadTarget = state.details?.item ?: video } }
        ActionPill(
            icon = Icons.Rounded.Share,
            label = stringResource(R.string.player_share),
            active = false,
            flourish = null,
            shape = RoundedCornerShape(22.dp),
            description = stringResource(R.string.player_share),
        ) { item?.let { shareLink(context, "https://youtu.be/${it.id}", it.title) } }
        // Every line of the captions, tap to jump (TranscriptPanel); only when the video has captions.
        if (state.captions.tracks.isNotEmpty()) {
            ActionPill(
                icon = Icons.Rounded.Subtitles,
                label = stringResource(R.string.player_transcript),
                active = false,
                flourish = null,
                shape = RoundedCornerShape(22.dp),
                description = stringResource(R.string.player_transcript),
            ) { state.sheet = PlayerSheet.Transcript }
        }
    }
}

/** Lays the content out [x] wider on each side than the parent's padding allows. */
private fun Modifier.bleed(x: androidx.compose.ui.unit.Dp) = layout { measurable, constraints ->
    val extra = (x * 2).roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra),
    )
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** Connected like | dislike group and Playlist (Watch later is its first row), all synced to the account; placed in [PlayerActions]' row. */
@Composable
private fun AccountActions(state: PlayerState) {
    val like = state.accountState?.like ?: LikeStatus.None
    var lastLikes by remember { mutableStateOf(state.displayLikes) }
    val likes = state.displayLikes
    val rising = likes >= lastLikes
    SideEffect { lastLikes = likes }
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        ActionPill(
            icon = if (like == LikeStatus.Like) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
            label = likes.takeIf { it > 0 }?.let { formatCount(it) },
            active = like == LikeStatus.Like,
            flourish = Flourish.Pop,
            labelRollsUp = rising,
            shape = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp, topEnd = 8.dp, bottomEnd = 8.dp),
            description = stringResource(R.string.player_like),
        ) { state.setLike(LikeStatus.Like) }
        ActionPill(
            icon = if (like == LikeStatus.Dislike) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
            label = null,
            active = like == LikeStatus.Dislike,
            flourish = Flourish.Droop,
            shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 22.dp, bottomEnd = 22.dp),
            description = stringResource(R.string.player_dislike),
        ) { state.setLike(LikeStatus.Dislike) }
    }
    // Any of the account's playlists (GitHub issue #12).
    ActionPill(
        icon = Icons.Rounded.LibraryAdd,
        label = stringResource(R.string.player_playlist),
        active = false,
        flourish = null,
        shape = RoundedCornerShape(22.dp),
        description = stringResource(R.string.player_save_to_playlist),
    ) { state.current?.let(state::openPlaylists) }
}

@Composable
private fun ActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String?,
    active: Boolean,
    /** Null: a plain icon (an action with no on/off state). */
    flourish: Flourish?,
    shape: androidx.compose.ui.graphics.Shape,
    description: String,
    labelRollsUp: Boolean = true,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val bg by androidx.compose.animation.animateColorAsState(if (active) c.primary else c.surfaceContainerHigh, tween(220), label = "pillBg")
    val tint by androidx.compose.animation.animateColorAsState(if (active) c.onPrimary else c.onSurface, tween(220), label = "pillInk")
    Row(
        modifier = Modifier
            .squishOn(active)
            .height(44.dp)
            .pressable(onClick = onClick)
            // background(shape), not clip: the like sparks may fly past the pill's edge.
            .background(bg, shape)
            .animateContentSize(spring(dampingRatio = 0.7f, stiffness = 500f))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (flourish == null) Icon(icon, description, tint = tint, modifier = Modifier.size(20.dp))
        else FlourishIcon(icon, description, active = active, kind = flourish, tint = tint, size = 20.dp, sparkColor = c.primary)
        if (label != null) {
            Spacer(Modifier.width(7.dp))
            RollingText(label, tint, up = labelRollsUp)
        }
    }
}

/**
 * The action row's Download (0.6.0): idle = Download; queued for Wi-Fi = Waiting; downloading = the pill fills
 * primary from the left with the percentage; downloaded = full primary, squished in. Taps open the Download sheet.
 */
@Composable
private fun DownloadPill(video: VideoItem, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val e = Downloads.entry(video.id)
    val ready = e?.ready == true
    val busy = e != null && !ready && e.status != Downloads.Status.Failed
    val waiting = busy && Downloads.waitingForWifi
    val progress by androidx.compose.animation.core.animateFloatAsState(if (busy && !waiting) e!!.progress else 0f, tween(240, easing = Motion.Emphasized), label = "dlPill")
    val bg by androidx.compose.animation.animateColorAsState(if (ready) c.primary else c.surfaceContainerHigh, tween(220), label = "dlBg")
    val tint by androidx.compose.animation.animateColorAsState(if (ready) c.onPrimary else c.onSurface, tween(220), label = "dlInk")
    val label = when {
        ready -> stringResource(R.string.dl_action_done)
        waiting -> stringResource(R.string.dl_action_waiting)
        busy -> stringResource(R.string.dl_percent, (e!!.progress * 100).toInt().toString())
        else -> stringResource(R.string.dl_action)
    }
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .squishOn(ready)
            .height(44.dp)
            .pressable(onClick = onClick)
            .clip(shape)
            .background(bg)
            .drawBehind { if (progress > 0f) drawRect(c.primary.copy(alpha = 0.28f), size = androidx.compose.ui.geometry.Size(size.width * progress, size.height)) }
            .animateContentSize(spring(dampingRatio = 0.7f, stiffness = 500f))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            when { ready -> Icons.Rounded.DownloadDone; waiting -> Icons.Rounded.Wifi; else -> Icons.Rounded.Download },
            stringResource(R.string.dl_action), tint = tint, modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(label, color = tint, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

// ── Mini player ────────────────────────────────────────────────────────────────

@Composable
fun MiniPlayer(state: PlayerState, onExpand: () -> Unit, modifier: Modifier = Modifier, showVideo: Boolean = true) {
    val c = MaterialTheme.colorScheme
    val item = state.current ?: return
    val shape = RoundedCornerShape(MiniRadius)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniHeight)
            .pressable(pressedScale = 0.98f, onClick = onExpand)
            .shadow(16.dp, shape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.18f))
            .clip(shape)
            .background(c.surfaceContainerHighest)
    ) {
        Row(Modifier.fillMaxSize().padding(start = MiniThumbStart, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // The live video, not a still. While the player is open or morphing, this slot
            // stays EMPTY: the shrinking video is on its way here, and a thumbnail already
            // sitting in the slot read as a second copy it was flying towards.
            Box(Modifier.size(width = MiniThumbWidth, height = MiniThumbHeight).clip(RoundedCornerShape(MiniThumbRadius))) {
                if (showVideo) {
                    Box(Modifier.fillMaxSize().background(Color.Black))
                    Thumbnail(item.thumbnail, Modifier.fillMaxSize(), radius = 0)
                    // The player's stage, centre-cropped to the slot (as the morph's small end
                    // shows it), with the video fitted inside: never stretched.
                    // Audio only: there is no picture, the thumbnail stands in.
                    if (!AudioOnly.enabled) {
                        Box(Modifier.fillMaxSize().aspectFit(state.stageAspect, cover = true)) {
                            LocalVideoSurface.current(Modifier.fillMaxSize().aspectFit(state.videoAspect).hideStaleVideo(state))
                        }
                    }
                    if (state.coversPicture) {
                        Thumbnail(item.thumbnail, Modifier.fillMaxSize(), radius = 0)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            MiniDetails(state, interactive = true)
        }
    }
}

/**
 * Everything right of the mini-player's video: title, channel, play/pause, close, and the
 * progress bar. Shared by the real mini-player and the morph's look-alike ([interactive]
 * false: drawn only, touches go to the real one underneath).
 */
@Composable
private fun RowScope.MiniDetails(state: PlayerState, interactive: Boolean) {
    val c = MaterialTheme.colorScheme
    val item = state.current ?: return
    Box(Modifier.weight(1f).fillMaxHeight()) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            val part = ChapterPlayback.range
            val next = state.queue.firstOrNull()
            Column(Modifier.weight(1f)) {
                Text(part?.title ?: item.title, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (next == null) {
                    Text(if (part == null) item.channel else item.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else Row(Modifier.fillMaxWidth().pressable(enabled = interactive) { state.sheet = PlayerSheet.Queue },
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, stringResource(R.string.ui_queue), tint = c.primary, modifier = Modifier.size(17.dp))
                    Text(" ${state.queue.size}  ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.primary)
                    Text(next.chapter?.title ?: next.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            MorphPlayButton(
                playing = state.isPlaying,
                buffering = state.isBuffering,
                size = 46.dp,
                container = c.primary,
                content = c.onPrimary,
                enabled = interactive,
                onClick = state::togglePlay,
            )
            Box(Modifier.size(40.dp).pressable(enabled = interactive, onClick = state::close), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, stringResource(R.string.player_close), tint = c.onSurfaceVariant)
            }
        }
        val trackColor = c.primary.copy(alpha = 0.18f)
        val fillColor = c.primary
        Box(
            Modifier.align(Alignment.BottomStart).padding(end = 96.dp, bottom = 7.dp)
                .fillMaxWidth().height(4.dp)
                .drawBehind {
                    val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                    drawRoundRect(trackColor, cornerRadius = r)
                    val part = ChapterPlayback.range
                    val span = part?.durationMs ?: state.seekSpanMs
                    val elapsed = state.shownPositionMs - (part?.startMs ?: 0L)
                    val progress = if (span > 0) (elapsed.toFloat() / span).coerceIn(0f, 1f) else 0f
                    if (progress > 0f) {
                        drawRoundRect(fillColor, size = androidx.compose.ui.geometry.Size(size.width * progress, size.height), cornerRadius = r)
                    }
                },
        )
    }
}

/**
 * The mini-player's details, drawn inside the morphing page: always just right of the
 * shrinking video and centred on it, fading in over the last 30% of the collapse (out over
 * the first 30% of an open). At progress 0 they sit exactly where the real mini-player's
 * are, so the handoff is invisible.
 */
@Composable
private fun MorphingMiniDetails(state: PlayerState, morph: PlayerMorph) {
    val g = morph.geometry ?: return
    Row(
        Modifier
            // Laid out per frame (this small row only, no recomposition): it spans from the
            // video's right edge to the page's right edge, so the buttons hug the page while
            // it narrows, and it sits vertically centred on the video.
            .layout { measurable, _ ->
                val p = morph.progress.value
                val gap = 12.dp.toPx()
                val f = g.videoFrame(g.stage.size, p)
                val start = g.stage.left + f.offset.x + f.scale * f.window.right + gap
                val videoCenterY = g.stage.top + f.offset.y + f.scale * f.window.center.y
                val frameRight = lerpF(g.miniCard.right, g.screen.width, p)
                val width = (frameRight - 8.dp.toPx() - start).coerceAtLeast(0f).toInt()
                val height = MiniHeight.roundToPx()
                val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(width, height))
                layout(width, height) {
                    placeable.placeRelative(start.toInt(), (videoCenterY - height / 2f).toInt())
                }
            }
            .graphicsLayer { alpha = 1f - ramp(morph.progress.value, 0f, 0.3f) },
        verticalAlignment = Alignment.CenterVertically,
    ) { MiniDetails(state, interactive = false) }
}

/**
 * Calm "Up Next" countdown pill in the final 8 seconds of a video when a queue item follows.
 * Never dims the video: sits quietly above the floating player bar with Play Now + Cancel.
 */
/**
 * "More videos" with autoplay's switch on the same line (#92; a real switch since #108: the words "Autoplay on" broke onto
 * two lines on some phones). "Autoplay" + the app's usual Material switch (Settings' look); the whole pair toggles it
 * (remembered per person, Autoplay). Vertically centred on the title's text, which sits low in SectionTitle's padding.
 * On an RTL-language phone the switch sits left of the word and is mirrored, as in Settings.
 */
@Composable
private fun MoreVideosHeader() {
    val c = MaterialTheme.colorScheme
    val on = Autoplay.on
    val label = stringResource(R.string.video_autoplay_label)
    val rtl = rememberRtlLanguage()
    // The toggle gets what it asks for, leaving the title its own width plus `TitleSlack` (a title's intrinsic width can come
    // out short — Arabic wrapped at it); its word is shortened with … only if a long translation (Italian, Portuguese) won't
    // fit a narrow phone, never below `ToggleMinShare` of the row. The title fills the rest. Never a second line.
    androidx.compose.ui.layout.Layout(
        content = {
            SectionTitle(stringResource(R.string.player_more_videos))
            AutoplayToggle(on, label, rtl, c)
        },
        modifier = Modifier.fillMaxWidth(),
    ) { (title, toggle), constraints ->
        val w = constraints.maxWidth
        val titleWants = title.maxIntrinsicWidth(constraints.maxHeight) + TitleSlack.roundToPx()
        val toggleMax = maxOf(w - titleWants, (w * ToggleMinShare).toInt()).coerceIn(0, w)
        val t = toggle.measure(androidx.compose.ui.unit.Constraints(maxWidth = toggleMax))
        val rest = (w - t.width).coerceAtLeast(0)
        val s = title.measure(androidx.compose.ui.unit.Constraints(minWidth = rest, maxWidth = rest))
        layout(w, maxOf(s.height, t.height)) {
            s.place(0, 0)
            t.place(w - t.width, 0)
        }
    }
}

private val TitleSlack = 24.dp
private const val ToggleMinShare = 0.4f

/** "Autoplay" + the switch; the pair toggles it. 12 dp down + 48 dp tall = centred on SectionTitle's line (22 above it, 10 below). */
@Composable
private fun AutoplayToggle(on: Boolean, label: String, rtl: Boolean, c: androidx.compose.material3.ColorScheme) {
    Row(
        Modifier
            .padding(top = 12.dp, end = 12.dp)
            .height(48.dp)
            .pressable(pressedScale = 0.96f) { Autoplay.set(!on) }
            .semantics(mergeDescendants = true) {
                role = androidx.compose.ui.semantics.Role.Switch
                contentDescription = label
                toggleableState = androidx.compose.ui.state.ToggleableState(on)
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val word = @Composable { m: Modifier ->
            Text(
                label, color = if (on) c.onSurface else c.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = m,
            )
        }
        val toggle = @Composable {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                androidx.compose.material3.Switch(
                    checked = on, onCheckedChange = null,
                    colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = c.primary),
                )
            }
        }
        if (rtl) { toggle(); Spacer(Modifier.width(10.dp)); word(Modifier.weight(1f, fill = false)) }
        else { word(Modifier.weight(1f, fill = false)); Spacer(Modifier.width(10.dp)); toggle() }
    }
}

@Composable
private fun UpNextPill(
    state: PlayerState,
    suppressed: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    val liveCountdown = if (suppressed) null else state.upNextCountdown
    val liveNext = if (liveCountdown != null) state.upNext else null
    val active = liveCountdown != null && liveNext != null
    // Hold the last displayed item during exit so the pill glides out cleanly instead of snapping empty.
    var shownNext by remember { mutableStateOf<VideoItem?>(null) }
    var shownCountdown by remember { mutableStateOf<UpNextCountdown?>(null) }
    if (active) {
        shownNext = liveNext
        shownCountdown = liveCountdown
    }
    val progress by animateFloatAsState(
        if (active) 1f else 0f,
        if (reduced) snap() else if (active) spring(dampingRatio = 0.82f, stiffness = 460f) else tween(180, easing = Motion.Emphasized),
        label = "upNextPill",
    )
    if (progress <= 0.005f) {
        if (!active) { shownNext = null; shownCountdown = null }
        return
    }
    val next = shownNext ?: return
    val countdown = shownCountdown ?: return
    val ringProgress by animateFloatAsState(
        countdown.progress,
        if (reduced) snap() else tween(110),
        label = "upNextRing",
    )
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier
            .widthIn(max = 390.dp)
            .fillMaxWidth()
            // ONE layer holds the fade, the shape and the shadow: a fading layer around a separate
            // .shadow() crops the shadow to a hard-edged box (0.5.46). Full black shadow colours:
            // Android already scales them down (0.5.35).
            .graphicsLayer {
                alpha = progress
                translationY = (1f - progress) * 16.dp.toPx()
                val s = 0.96f + 0.04f * progress
                scaleX = s
                scaleY = s
                this.shape = shape
                clip = true
                shadowElevation = 14.dp.toPx()
                ambientShadowColor = Color.Black
                spotShadowColor = Color.Black
            }
            .background(c.surfaceContainerHighest)
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(next.thumbnail, Modifier.width(56.dp).aspectRatio(16f / 9f), radius = 12)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.ui_up_next_in, countdown.secondsLeft),
                color = c.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
                maxLines = 1,
            )
            Text(
                next.title,
                color = c.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .pressable(enabled = active) { state.cancelUpNext() }
                .clip(CircleShape)
                .background(c.surfaceContainerHigh)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.ui_cancel),
                color = c.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(6.dp))
        val trackColor = c.primary.copy(alpha = 0.22f)
        val arcColor = c.primary
        Box(
            Modifier
                .size(40.dp)
                .pressable(enabled = active) { state.playNextUp() },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 3.dp.toPx()
                val inset = stroke / 2f
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = 360f * ringProgress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(c.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.bar_tool_next),
                    tint = c.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

