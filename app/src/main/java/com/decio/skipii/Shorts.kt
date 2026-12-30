package com.decio.skipii

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import android.view.HapticFeedbackConstants
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.media3.exoplayer.SeekParameters
import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI
import kotlin.random.Random
import kotlinx.coroutines.coroutineScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable

// Shorts (0.5.50, Derek, 2026-10-28; a Shorts tab was first proposed by essopsp in PR #10).
// A full-bleed vertical feed on its own players: the app's video pauses while it's open and
// comes back when it's left. Entering it turns the tab bar into a dark frosted-glass bar —
// ‹ on its own, then Like · Comments · Share · channel (tap to subscribe) — Derek's mockup.

/** The glass bar: 50 dp tall, ‹ 50 + 8 + the pill 270 (= NavWidth 328), centred; its bottom is the tab bar's. */
internal val GlassHeight = 50.dp
private val BackWidth = 50.dp
private val GlassGap = 8.dp
private val PillWidth = 270.dp
/** The pill's five buttons spread over it minus this much at each rounded end. */
private val PillInset = 6.dp
/** The tab bar's left end that becomes ‹ (its first slot). */
private val BackFrom = 62.dp
/** One UI's dark glass tint (#252525), much lighter than its 85% so the video shows through. */
private val GlassTint = Color(0xFF252525).copy(alpha = 0.38f)
/** Before the first frame there's nothing to blur: a darker plain tint. */
private val GlassTintBare = Color(0xFF252525).copy(alpha = 0.6f)
private val Ink = Color(0xFFFAFAFA)

/** In over 620 ms (linear; each part eases on its own ramp below), out over 460 ms, fast first. */
const val ShortsEnterMs = 620
const val ShortsExitMs = 460
val ShortsExitEasing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

private fun decel(t: Float): Float { val u = 1f - t; return 1f - u * u * u }

/** How far tab [i] has dropped out of the bar at Shorts progress [p] (Home fades into ‹ instead). */
internal fun shortsTabDrop(p: Float, i: Int) = if (i == 0) 0f else decel(ramp(p, 0.04f * (i - 1), 0.24f + 0.04f * (i - 1)))
internal fun shortsHomeFade(p: Float) = ramp(p, 0f, 0.18f)
/** The tab bar's own tone fading out under the glass. */
internal fun shortsBarFade(p: Float) = ramp(p, 0.04f, 0.4f)

private const val TAG = "Skipii"
/** Players for the short before (swiping back), this one and the two after it. */
private const val PoolSize = 4
private const val TickMs = 150L
/** Each short's player loads it whole (a short is ≤ 3 min), within this much memory. */
private const val ShortBufferBytes = 20 * 1024 * 1024
private const val ShortBufferMs = 180_000
/**
 * A waiting short loads this much at first: enough to start at once when swiped to. It loads in
 * full only once the shorts before it have (2026-10-29: loading the next short only after the
 * current one was complete meant a swipe usually found nothing loaded — 2–3.5 s to start).
 */
private const val PreviewMs = 5_000L
/** The short on screen keeps at least this much loaded ahead before a waiting short starts network preview. */
private const val LeadMs = 1_500L
/** How many shorts' links (extractions, 2–3.5 s each) are fetched at once, nearest first. */
private const val LinkFetches = 3
/** Links are kept ready this far ahead (and one behind). */
private const val LinksAhead = 5
/** The glass samples the frame this wide (px), then blurs it: ~20 dp of blur once drawn full size. */
private const val GlassSampleWidth = 40
private const val GlassBlurRadius = 2

/**
 * The Shorts tab can be turned off (GitHub issue #21; a switch in the account sheet). Off, the
 * tab is gone from the bar and nothing about Shorts runs: no feed, no bank (its shorts are
 * deleted from disk), no player waiting for the tab.
 */
object ShortsSetting {
    private const val KEY = "shorts_enabled"
    private var prefs: android.content.SharedPreferences? = null

    var enabled by mutableStateOf(true)
        private set

    fun init(context: Context) {
        prefs = People.prefs(context, "playback")
        enabled = prefs?.getBoolean(KEY, true) != false
    }

    fun set(context: Context, on: Boolean) {
        if (on == enabled) return
        enabled = on
        prefs?.edit()?.putBoolean(KEY, on)?.apply()
        if (!on) (context.applicationContext as SkipiiApplication).shorts.turnOff()
    }
}

/**
 * The Shorts feed and its playback.
 *
 * Feed: [InnerTube.shorts] (the reel sequence; signed out it's a generic one). Each short's
 * streams and details come from [YouTube.details] like any video: the one on screen first,
 * then the next three.
 *
 * Playback flows without waits: a small pool of players holds the short before this one,
 * this one and the two after, each on its own page's TextureView. The short on screen always
 * comes first: only once it has [LeadMs] loaded ahead do the next two load their first
 * [PreviewMs] (so a swipe lands on a short already showing its first frame and ready to play),
 * and each loads in full once every short before it has (Derek, 2026-10-28: "if the current
 * video is fully loaded, start loading the next"). Links for the next [LinksAhead] are fetched
 * ahead of all that. Shorts loop.
 *
 * Under all that, the [ShortsBank]: the next 10 unseen shorts kept whole on disk, so they play
 * from flash at once — also right after the app opens. It's topped up one short at a time
 * whenever the connection isn't needed for what's playing; a banked short is forgotten once
 * seen. Created once per process ([SkipiiApplication]), so it keeps filling with the app in
 * the background.
 */
/**
 * Shorts to play in the pager instead of the feed ([ShortsState.openList]): a channel's, from
 * [start]. [more] loads the page after [next] (null: the list ends there).
 */
class ShortsList(val items: List<VideoItem>, val start: Int, val next: String? = null, val more: (suspend (String) -> FeedPage)? = null)

/** Frosted-glass menus rising above the Shorts glass bar (mutually exclusive). */
enum class ShortsMenu { Channel, Options }

/** Draggable slide-up panels over Shorts (mutually exclusive). */
enum class ShortsPanel { Comments, Description }

/** Modal bottom sheets over Shorts (mutually exclusive). */
enum class ShortsSheet { Quality, Captions }

/** Next pagination request for [ShortsState.loadMore] (pure decision logic, unit-tested). */
internal sealed interface ShortsPageRequest {
    data object None : ShortsPageRequest
    data class Channel(val token: String) : ShortsPageRequest
    data class Continuation(val token: String) : ShortsPageRequest
    data class Fresh(val seedId: String?) : ShortsPageRequest
}

internal const val ShortsMaxStalePages = 2
internal const val ShortsRetryBackoffMs = 4_000L
private const val ShortsPrefetchBotCooldownMs = 30_000L
private const val ShortsNetworkSettleMs = 1_500L

/**
 * Exponential pause for the background Shorts bank after YouTube answers with a bot check or rate
 * limit: avoids hammering the same IP every 1.5 s (which keeps a Wi-Fi IP trapped in bot-check).
 */
internal fun shortsBotCheckBackoffMs(strikes: Int): Long = when {
    strikes <= 0 -> 0L
    strikes == 1 -> 60_000L
    strikes == 2 -> 120_000L
    strikes == 3 -> 300_000L
    else -> 600_000L
}

/** Exponential pause for Shorts like/subscribe lookups after failures so the 150 ms loop doesn't hammer YouTube. */
internal fun shortsAccountBackoffMs(strikes: Int): Long = when {
    strikes <= 0 -> 0L
    strikes == 1 -> 15_000L
    strikes == 2 -> 30_000L
    strikes == 3 -> 60_000L
    else -> 300_000L
}

internal fun isBotCheckOrRateLimit(t: Throwable): Boolean =
    generateSequence(t) { it.cause.takeIf { c -> c !== it } }.any {
        it is org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException ||
            it is org.schabi.newpipe.extractor.exceptions.ReCaptchaException
    }

internal fun isNetworkRetryable(t: Throwable): Boolean = playbackFailure(t).reconnect

internal fun decideShortsPageRequest(
    inList: Boolean,
    hasListMore: Boolean,
    next: String?,
    stalePages: Int,
    items: List<VideoItem>,
    reseededFrom: Set<String>,
): ShortsPageRequest {
    if (inList) return if (next != null && hasListMore) ShortsPageRequest.Channel(next) else ShortsPageRequest.None
    if (next != null) return ShortsPageRequest.Continuation(next)
    val seedId = if (stalePages >= ShortsMaxStalePages) items.asReversed().firstOrNull { it.id !in reseededFrom }?.id else null
    return ShortsPageRequest.Fresh(seedId)
}

internal data class ShortsPageMerge(
    val items: List<VideoItem>,
    val next: String?,
    val stalePages: Int,
    val shouldBackoff: Boolean,
)

internal fun mergeShortsPage(
    current: List<VideoItem>,
    page: FeedPage,
    inList: Boolean,
    stalePages: Int,
): ShortsPageMerge {
    val seen = current.mapTo(HashSet()) { it.id }
    val added = page.videos.filter { seen.add(it.id) }
    if (added.isNotEmpty()) {
        return ShortsPageMerge(
            items = current + added,
            next = page.next,
            stalePages = 0,
            shouldBackoff = false,
        )
    }
    if (inList) {
        return ShortsPageMerge(current, page.next, stalePages, shouldBackoff = false)
    }
    val nextStale = stalePages + 1
    // If a sequence keeps returning only Shorts already in the feed, drop its token so the next
    // fetch pivots to a fresh sequence instead of stalling at the end of the pager.
    val nextToken = if (nextStale >= ShortsMaxStalePages) null else page.next
    return ShortsPageMerge(
        items = current,
        next = nextToken,
        stalePages = nextStale,
        shouldBackoff = nextStale >= ShortsMaxStalePages,
    )
}

@Stable
class ShortsState(context: Context, private val scope: CoroutineScope) {
    private val app = context.applicationContext

    /** Shorts seen this session (on screen at least once): never banked again on cold restarts. */
    private val viewed = HashSet<String>()
    private var bankJob: Job? = null
    private var bankingId: String? = null
    private val bankFailed = HashSet<String>()
    private var bankCooldownUntil = 0L
    private var bankBotStrikes = 0
    private var prefetchCooldownUntil = 0L
    private var networkCameBack = false
    /** URLs currently being downloaded by the bank or preview prefetch (protected from cleanup). */
    @Volatile
    private var bankInFlightUrls: Set<String> = emptySet()
    @Volatile
    private var previewInFlightUrls: Set<String> = emptySet()
    private var previewJob: Job? = null
    private var previewingId: String? = null
    private val previewDone = HashSet<String>()
    private var qualityJob: Job? = null
    /** Tracks precomputed off-main for (videoId, targetHeight), so prepare() never parses XML on Main. */
    private val preparedTracks = HashMap<Pair<String, Int?>, ShortsBank.PreparedTracks>()
    /** Legacy banked entries loaded without description / qualities / captions: enriched lazily on demand. */
    private val stubIds = HashSet<String>()
    /** The app's own video is waiting on the network (set by the shell); the bank holds off then. */
    var mainBusy: () -> Boolean = { false }

    // ── Feed ──
    var items by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Bumped when the feed is replaced, so the pager starts again from the top. */
    var feedVersion by mutableIntStateOf(0)
        private set
    private var next: String? = null
    private var pageJob: Job? = null
    private var pageSeq = 0
    private var moreFailedAt = 0L
    private var stalePages = 0
    private val reseededFrom = HashSet<String>()

    /** The short on screen (the pager's current page). */
    var index by mutableIntStateOf(0)
        private set
    val current: VideoItem? get() = items.getOrNull(index)

    val details = mutableStateMapOf<String, VideoDetails>()
    val failed = mutableStateMapOf<String, String>()
    /** The reason determines which actions to show for a failed Short. */
    internal val failureKinds = mutableStateMapOf<String, PlaybackFailure>()
    private val failedRetryOnNetwork = HashSet<String>()
    private val detailJobs = HashMap<String, Job>()
    /** Width / height of the frames actually decoded (better than the stream's numbers). */
    val aspects = mutableStateMapOf<String, Float>()
    /** Decoded short-side height (e.g. 720, 1080) per Short id. */
    val decodedHeights = mutableStateMapOf<String, Int>()
    /** Non-null while lazily fetching full metadata for a legacy banked Short. */
    var detailsLoadingFor by mutableStateOf<String?>(null)
        private set
    /** Active quality preference (null = Auto), kept reactive for the Shorts menu / sheet. */
    var qualityHeight by mutableStateOf(QualityPreference.height)
        private set

    // ── Account (signed in) ──
    val accountStates = mutableStateMapOf<String, VideoAccountState>()
    private val accountAsked = HashSet<String>()
    private var accountRetryAfter = 0L
    private var accountFailStrikes = 0
    private val accountFailedAt = HashMap<String, Long>()
    private val watchReporter = ShortsWatchReporter(scope)
    /** Short notes ("Sign in to like Shorts."), shown by the app shell. */
    var onMessage: (String) -> Unit = {}

    val comments = CommentsState(scope)
    val captions = CaptionsState(scope) { currentPositionMs() }
    var activeMenu by mutableStateOf<ShortsMenu?>(null)
    var activePanel by mutableStateOf<ShortsPanel?>(null)
    var activeSheet by mutableStateOf<ShortsSheet?>(null)
    val commentsOpen get() = activePanel == ShortsPanel.Comments
    val descriptionOpen get() = activePanel == ShortsPanel.Description
    val channelMenu get() = activeMenu == ShortsMenu.Channel
    val optionsMenu get() = activeMenu == ShortsMenu.Options
    /** A page (the channel) covers Shorts: the short waits, paused. */
    var covered by mutableStateOf(false)
    private var commentsFor: String? = null
    private var captionsFor: String? = null

    // ── Playback ──
    private val pool = ArrayList<ShortPlayer>()
    /** Which player holds which page; a page shows its player's picture. */
    internal val assigned = mutableStateMapOf<Int, ShortPlayer>()
    var active by mutableStateOf(false)
        private set
    private var foreground = true
    var userPaused by mutableStateOf(false)
        private set
    var playing by mutableStateOf(false)
        private set
    var buffering by mutableStateOf(false)
        private set
    /** How far into the short on screen, 0..1 (the line just above the glass bar). */
    var progress by mutableFloatStateOf(0f)
        private set
    /** Where a finger on that line has put the short on screen, 0..1 (#44); null while nobody scrubs. */
    var scrub by mutableStateOf<Float?>(null)
        private set
    /** The short on screen's length in ms; 0 until known. */
    val durationMs: Long get() = assigned[index]?.exo?.duration?.takeIf { it > 0 } ?: 0L
    private var loop: Job? = null
    /** How many shorts past this one get a player loading them; 1 once the device runs out of video decoders. */
    private var maxAhead = 2
    private val decoderFailures = HashMap<String, Int>()
    /** When the short on screen came on screen, and what was ready then (for the timing log). */
    private var onScreenAt = 0L
    private var readyWhenShown = ""
    private var startLogged = false

    // ── Glass ── tiny blurred copies of the frames under the bar, drawn under its tint. One per
    // page, so mid-swipe the glass over the incoming short shows that short, not the one leaving.
    internal val glassFrames = mutableStateMapOf<Int, ImageBitmap>()
    /** Each page's video box in root pixels (unclipped), to line the glass up with the picture. */
    internal val videoRects = mutableStateMapOf<Int, Rect>()
    /** The bar's span in root pixels (set by [ShortsBar]); only frames reaching it are sampled. */
    internal var barTop = 0f
    internal var barBottom = 0f
    private val samples = HashMap<Int, Array<Bitmap?>>()
    private val flips = HashMap<Int, Int>()
    private val sampledAt = HashMap<Int, Long>()
    private var pixels = IntArray(0)
    private var spare = IntArray(0)

    init {
        DecoderSlots.release = ::giveDecoders
        // Last time's bank first: these play at once, before any request.
        val banked = ShortsBank.entries()
        if (banked.isNotEmpty()) {
            items = banked.map { it.item }
            banked.forEach { e ->
                details[e.item.id] = e.details()
                if (!e.hasMetadata) stubIds.add(e.item.id)
            }
            next = ShortsBank.next
            feedVersion++
        }
        // Shortly after the app opens (its own pages load first), then every 1.5 s for good.
        scope.launch { delay(3_000); while (isActive) { if (ShortsSetting.enabled) fillBank(); delay(1_500) } }
        // A new network can recover transport failures.
        scope.launch {
            Net.networkUps.drop(1).collectLatest {
                delay(ShortsNetworkSettleMs)
                onNetworkBack()
            }
        }
    }

    private fun onNetworkBack() {
        bankCooldownUntil = 0L
        bankBotStrikes = 0
        prefetchCooldownUntil = 0L
        accountRetryAfter = 0L
        accountFailStrikes = 0
        accountFailedAt.clear()
        bankFailed.clear()
        val retryIds = failedRetryOnNetwork.toList()
        failedRetryOnNetwork.clear()
        retryIds.forEach { id ->
            failed.remove(id)
            failureKinds.remove(id)
            StreamCache.invalidate(id)
            preparedTracks.keys.removeAll { it.first == id }
            details.remove(id)
            pool.forEach { if (it.id == id && it.prepared) it.unprepare() }
        }
        if (retryIds.isEmpty()) return
        if (active && foreground && !covered) {
            networkCameBack = false
            AppLog.i(TAG, "shorts: network back; retrying ${retryIds.size} failed short(s)")
            poke()
        } else {
            networkCameBack = true
        }
    }

    /**
     * Sign-in, sign-out, brand channel change, or person / Guest switch: drop any Shorts and
     * banked videos from the previous session so the new account immediately gets its own feed.
     */
    fun resetForAccount(reason: String = "account changed") {
        watchReporter.finish()
        bankJob?.cancel()
        bankJob = null
        bankingId = null
        bankInFlightUrls = emptySet()
        previewJob?.cancel()
        previewJob = null
        previewingId = null
        previewInFlightUrls = emptySet()
        previewDone.clear()
        qualityJob?.cancel()
        qualityJob = null
        pageJob?.cancel()
        pageJob = null
        pageSeq++
        detailJobs.values.forEach { it.cancel() }
        detailJobs.clear()
        loading = false
        error = null
        moreFailedAt = 0L
        stalePages = 0
        reseededFrom.clear()
        saved = null
        listMore = null
        releasePlayers()
        items = emptyList()
        next = null
        index = 0
        viewed.clear()
        bankFailed.clear()
        bankCooldownUntil = 0L
        bankBotStrikes = 0
        prefetchCooldownUntil = 0L
        networkCameBack = false
        details.clear()
        stubIds.clear()
        failed.clear()
        failureKinds.clear()
        failedRetryOnNetwork.clear()
        aspects.clear()
        decodedHeights.clear()
        preparedTracks.clear()
        accountStates.clear()
        accountAsked.clear()
        accountRetryAfter = 0L
        accountFailStrikes = 0
        accountFailedAt.clear()
        captions.clear()
        captionsFor = null
        commentsFor = null
        detailsLoadingFor = null
        activeMenu = null
        activePanel = null
        activeSheet = null
        qualityHeight = QualityPreference.height
        feedVersion++
        ShortsBank.clearMemory()
        scope.launch(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { ShortsBank.flushCleared(reason) }
        if (active && ShortsSetting.enabled) refresh()
    }

    /**
     * Shorts turned off ([ShortsSetting]; the tab is never open then — the switch lives in the
     * account sheet, which Shorts has no header for): the bank's download stops, the waiting
     * player goes, the bank is deleted and the feed is dropped (turned back on, it loads afresh).
     */
    fun turnOff() {
        if (active) return
        watchReporter.finish()
        bankJob?.cancel()
        previewJob?.cancel()
        qualityJob?.cancel()
        pageJob?.cancel()
        pageJob = null
        pageSeq++
        detailJobs.values.forEach { it.cancel() }
        detailJobs.clear()
        loading = false
        moreFailedAt = 0L
        stalePages = 0
        reseededFrom.clear()
        releasePlayers()
        items = emptyList()
        next = null
        index = 0
        details.clear()
        stubIds.clear()
        failed.clear()
        failureKinds.clear()
        failedRetryOnNetwork.clear()
        bankCooldownUntil = 0L
        bankBotStrikes = 0
        prefetchCooldownUntil = 0L
        accountRetryAfter = 0L
        accountFailStrikes = 0
        accountFailedAt.clear()
        networkCameBack = false
        preparedTracks.clear()
        captions.clear()
        captionsFor = null
        feedVersion++
        scope.launch(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { ShortsBank.clear("Shorts turned off") }
    }

    private fun ShortsBank.Entry.details() = VideoDetails(
        item = item, description = description, likes = likes, subscribers = -1, related = emptyList(),
        playable = true, quality = playedQuality.takeIf { it > 0 }?.let { "${it}p" },
        qualities = qualities, aspect = aspect, captions = captions,
    )

    // ── Someone's shorts (a channel's) in place of the feed ──

    /** The feed and its spot, put aside while a [ShortsList] plays; back on [closeList] or [leave]. */
    private class SavedFeed(val items: List<VideoItem>, val next: String?, val index: Int)
    private var saved: SavedFeed? = null
    private var listMore: (suspend (String) -> FeedPage)? = null
    /** A channel's shorts are playing instead of the feed. */
    val inList get() = saved != null

    /**
     * Plays [list] in the pager from its start in place of the feed (a channel's shorts, GitHub #53):
     * swiping goes on through the rest and their next pages. The feed comes back, at the short it
     * was on, with [closeList] or when the tab closes. Nothing from such a list is banked.
     */
    fun openList(list: ShortsList) {
        if (list.items.isEmpty()) return
        if (saved == null) saved = SavedFeed(items, next, index)
        bankJob?.cancel()
        listMore = list.more
        swapFeed(list.items, list.next, list.start.coerceIn(list.items.indices))
    }

    /** The feed back from [openList], on the short it was on. */
    fun closeList() {
        val back = saved ?: return
        saved = null
        listMore = null
        swapFeed(back.items, back.next, back.index)
    }

    private fun swapFeed(list: List<VideoItem>, token: String?, at: Int) {
        watchReporter.finish(currentPositionMs())
        pageJob?.cancel()
        pageJob = null
        pageSeq++
        qualityJob?.cancel()
        loading = false
        moreFailedAt = 0L
        stalePages = 0
        pool.forEach { it.exo.playWhenReady = false; it.free() }
        assigned.clear()
        glassFrames.clear()
        samples.clear()
        items = list
        next = token
        index = at
        error = null
        userPaused = false
        progress = 0f
        activeMenu = null
        activePanel = null
        activeSheet = null
        captions.clear()
        captionsFor = null
        feedVersion++
        if (active) { markShown(); syncCaptionsForCurrent(); tick() }
    }

    /** The tab opened: load the feed if there's none, and resume right where it was left. */
    fun enter() {
        if (active) return
        active = true
        qualityHeight = QualityPreference.height
        userPaused = false
        networkCameBack = false
        // Players still being let go from last time carry on going in the background (none is in use).
        markShown()
        syncCaptionsForCurrent()
        if (items.isEmpty() && !loading) refresh()
        loop = scope.launch { while (isActive) { tick(); delay(TickMs) } }
    }

    /**
     * The tab closed: everything pauses at once; the feed AND exact spot stay so returning to
     * Shorts resumes the same Short (GitHub #105). The other players go after the bar has turned
     * back into tabs, one a frame, while the current Short's player stays paused for instant return.
     */
    fun leave() {
        if (!active) return
        active = false
        loop?.cancel()
        loop = null
        watchReporter.finish(currentPositionMs())
        activeMenu = null
        activePanel = null
        activeSheet = null
        covered = false
        playing = false
        buffering = false
        pool.forEach { it.exo.playWhenReady = false }
        // A channel's shorts were playing: the feed comes back where it was (none of the players hold it).
        val back = saved
        if (back != null) {
            saved = null
            listMore = null
            pageJob?.cancel()
            pageJob = null
            pageSeq++
            loading = false
            moreFailedAt = 0L
            stalePages = 0
            items = back.items
            next = back.next
            index = back.index
            feedVersion++
        }
        val keep = assigned[index]?.takeIf { it.id == items.getOrNull(index)?.id && it.prepared }
        val going = pool.filter { it !== keep }
        pool.removeAll(going)
        assigned.clear()
        if (keep != null) assigned[index] = keep
        retired += going
        glassFrames.clear()
        samples.clear()
        retiring = scope.launch {
            delay(ShortsExitMs + 120L)
            while (retired.isNotEmpty()) {
                retired.removeAt(0).release()
                delay(32)
            }
        }
    }

    /** Players left behind by [leave], released one a frame once the tab has closed. */
    private val retired = ArrayList<ShortPlayer>()
    private var retiring: Job? = null

    private fun dropRetired() {
        retired.forEach { it.release() }
        retired.clear()
    }

    /** The app left the screen (or came back): Shorts don't play in the background. */
    fun setForeground(value: Boolean) {
        foreground = value
        if (!value) watchReporter.finish(currentPositionMs())
        if (active) {
            if (value && networkCameBack) networkCameBack = false
            tick()
        }
        // In the background the waiting player ([prewarm]) gives its decoder back.
        else if (!value) releasePlayers()
    }

    /** Current playback position of the Short on screen, in ms. */
    fun currentPositionMs(): Long = assigned[index]?.exo?.currentPosition?.coerceAtLeast(0L) ?: 0L

    /** Seeks the Short on screen to [ms] (e.g. a timestamp link in its description). */
    fun seekTo(ms: Long) {
        val exo = assigned[index]?.exo ?: return
        val dur = exo.duration
        val target = if (dur > 0) ms.coerceIn(0L, dur) else ms.coerceAtLeast(0L)
        exo.setSeekParameters(SeekParameters.EXACT)
        exo.seekTo(target)
        if (dur > 0) progress = (target.toFloat() / dur).coerceIn(0f, 1f)
        tick()
    }

    /**
     * The pager is dragging toward [targetPage]: immediately lift its preview cap and prepare it
     * if ready so swiping lands on a playing frame with zero buffering pause.
     */
    fun anticipate(targetPage: Int) {
        if (!active || targetPage == index || targetPage !in items.indices) return
        val p = assigned[targetPage] ?: return
        p.capMs = Long.MAX_VALUE
        if (!p.prepared && !failed.containsKey(p.id)) prepare(p, "swipe target")
    }

    /**
     * The app is open but Shorts isn't: the short it will open on sits ready — player made,
     * decoder up, its start read from the bank — so the tab plays the moment it opens (making
     * all that on the tap took 1–2.4 s on the emulator, 2026-10-29). Only from the bank: nothing
     * is downloaded for a tab that isn't open.
     */
    private fun prewarm() {
        if (active || !foreground || decodersScarce) return
        val id = items.getOrNull(index)?.id ?: return
        if (!ShortsBank.has(id) || id in viewed) return
        val held = assigned[index]
        if (held?.id == id) return
        val p = held ?: pool.firstOrNull { it.index == -1 } ?: ShortPlayer(app, this).also(pool::add)
        p.take(index, id)
        assigned[index] = p
        p.exo.playWhenReady = false
        prepare(p, "ready for the tab")
    }

    fun togglePause() {
        userPaused = !userPaused
        tick()
    }

    /** A remote's ▲ / ▼ on a TV (Tv.kt): the pager turns to this page, then clears it. */
    var pageRequest by mutableStateOf<Int?>(null)

    /**
     * A finger on the progress line (#44): the short waits, paused, on the frame under it. Seeks go
     * to the nearest keyframe while it moves (fast, even mid-download); [endScrub] lands exactly.
     */
    fun scrubTo(fraction: Float) {
        val exo = assigned[index]?.exo ?: return
        val f = fraction.coerceIn(0f, 1f)
        if (scrub == null) exo.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        scrub = f
        progress = f
        exo.duration.takeIf { it > 0 }?.let { exo.seekTo((f * it).toLong()) }
        tick()
    }

    fun endScrub() {
        val f = scrub ?: return
        scrub = null
        assigned[index]?.exo?.let { exo ->
            exo.setSeekParameters(SeekParameters.EXACT)
            exo.duration.takeIf { it > 0 }?.let { exo.seekTo((f * it).toLong()) }
        }
        tick()
    }

    /** The pager moved to [page]. The short left behind rewinds, ready to play again. */
    fun select(page: Int) {
        if (page == index) return
        watchReporter.finish(currentPositionMs())
        assigned[index]?.exo?.let { it.playWhenReady = false; it.setSeekParameters(SeekParameters.EXACT); it.seekTo(0) }
        scrub = null
        index = page
        userPaused = false
        progress = 0f
        activeMenu = null
        activePanel = null
        activeSheet = null
        captions.clear()
        captionsFor = null
        markShown()
        syncCaptionsForCurrent()
        tick()
    }

    private fun syncCaptionsForCurrent() {
        val id = current?.id ?: return
        if (captionsFor == id) return
        val d = details[id] ?: return
        if (id in stubIds && d.captions.isEmpty()) return
        captionsFor = id
        captions.useTracks(d.captions, id)
    }

    /**
     * Lazily fetches full metadata (description, quality heights, captions) for a Short that was
     * loaded from an older bank file without them.
     */
    fun ensureFullDetails(id: String) {
        if (id !in stubIds && details.containsKey(id) && details[id]?.qualities?.isNotEmpty() == true) return
        if (detailJobs[id]?.isActive == true) return
        detailsLoadingFor = id
        detailJobs[id] = scope.launch {
            runCatching {
                val d = YouTube.details(id)
                val info = StreamCache.get(id)
                val target = qualityHeight
                val tracks = info?.let { withContext(Dispatchers.IO) { ShortsBank.tracks(it, target) } }
                d to tracks
            }.onSuccess { (d, tracks) ->
                stubIds.remove(id)
                details[id] = d
                if (tracks != null) preparedTracks[id to qualityHeight] = tracks
                if (current?.id == id) {
                    captionsFor = null
                    syncCaptionsForCurrent()
                }
                poke()
            }.onFailure {
                if (it is CancellationException) throw it
                AppLog.w(TAG, "shorts: full details for $id failed", it)
            }
            if (detailsLoadingFor == id) detailsLoadingFor = null
        }
    }

    /**
     * Picks a quality for Shorts (null = Auto, else short-side height like 1080 or 480). Persisted
     * via [QualityPreference], applied immediately to the playing Short at the same position, and
     * propagated to upcoming Shorts.
     */
    fun setQuality(height: Int?) {
        if (height == qualityHeight) return
        QualityPreference.set(height)
        qualityHeight = height
        val curIndex = index
        val id = current?.id ?: return
        val now = assigned[curIndex]
        val resumePos = now?.exo?.currentPosition?.coerceAtLeast(0L) ?: 0L
        // Unprepare surrounding players so they re-prepare at the new quality.
        pool.forEach { p -> if (p !== now && p.prepared) p.unprepare() }
        qualityJob?.cancel()
        qualityJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val info = StreamCache.get(id) ?: StreamCache.getOrLoad(id)
                    val tracks = ShortsBank.tracks(info, height) ?: error("no streams for ${height ?: "Auto"}")
                    val d = YouTube.details(id)
                    tracks to d
                }
            }.onSuccess { (tracks, d) ->
                preparedTracks[id to height] = tracks
                stubIds.remove(id)
                details[id] = d
                if (current?.id == id) {
                    val p = assigned[index]
                    if (p != null && p.id == id) {
                        val item = MediaItem.Builder().setMediaId(id).setUri(YouTube.watchUrl(id)).build()
                        p.unprepare()
                        p.capMs = Long.MAX_VALUE
                        p.prepare("quality ${tracks.height}p", ShortsBank.mediaSource(tracks.video, tracks.audio, item), listOf(tracks.video.url, tracks.audio.url), banked = false)
                        if (resumePos > 0L) p.exo.seekTo(resumePos)
                        p.exo.playWhenReady = active && foreground && !userPaused && !covered && scrub == null
                    }
                    syncCaptionsForCurrent()
                }
                poke()
            }.onFailure {
                if (it is CancellationException) throw it
                AppLog.w(TAG, "shorts: quality switch to ${height ?: "Auto"} for $id failed", it)
                onMessage(str(R.string.shorts_cant_play_now))
            }
        }
    }

    /** Human-readable current quality label for the options menu ("Auto · 720p" or "1080p"). */
    fun currentQualitySummary(): String {
        val id = current?.id
        val playing = id?.let { decodedHeights[it]?.let { h -> "${h}p" } ?: details[it]?.quality }
        return if (qualityHeight == null) {
            listOfNotNull(str(R.string.video_quality_auto), playing).joinDots()
        } else {
            "${qualityHeight}p"
        }
    }

    private fun markShown() {
        // Seen: out of the bank (another unseen short takes its place), and its comments start
        // loading now so they're there when the panel opens.
        current?.id?.let { id ->
            viewed.add(id)
            CommentFeed.prefetch(id)
        }
        onScreenAt = SystemClock.elapsedRealtime()
        startLogged = false
        val p = assigned[index]
        val id = items.getOrNull(index)?.id
        readyWhenShown = when {
            p?.firstFrame == true -> if (p.banked) "first frame ready, banked" else "first frame ready"
            p?.prepared == true -> if (p.banked) "loading, banked" else "loading"
            id != null && ShortsBank.has(id) -> "banked, not loading"
            id != null && details.containsKey(id) -> "links ready, not loading"
            else -> "nothing ready"
        }
    }

    /** A player started playing: how long the short on screen took to (Shorts' feel, in the log). */
    internal fun onStartedPlaying(player: ShortPlayer) {
        if (startLogged || player.index != index) return
        startLogged = true
        AppLog.i(TAG, "shorts: ${player.id} playing ${SystemClock.elapsedRealtime() - onScreenAt} ms after coming on screen ($readyWhenShown)")
    }

    fun refresh() {
        pageJob?.cancel()
        val seq = ++pageSeq
        loading = true
        error = null
        moreFailedAt = 0L
        stalePages = 0
        reseededFrom.clear()
        val jar = Account.jar
        val startedVersion = feedVersion
        pageJob = scope.launch {
            try {
                runCatching { InnerTube.shorts(jar = jar) }
                    .onSuccess { page ->
                        if (feedVersion != startedVersion) return@onSuccess
                        releasePlayers()
                        items = page.videos
                        next = page.next
                        index = 0
                        feedVersion++
                        ShortsBank.setNext(next)
                        if (page.videos.isEmpty()) error = str(R.string.shorts_none_offered)
                        page.videos.take(LinkFetches).forEach { want(it.id) }
                        if (active) { markShown(); syncCaptionsForCurrent() }
                    }
                    .onFailure {
                        if (it is CancellationException) throw it
                        AppLog.w(TAG, "shorts: feed failed", it)
                        // InnerTube.shorts says "YouTube didn't offer any Shorts right now." (English) when there's no seed.
                        error = if (it is java.io.IOException && it.message?.startsWith("YouTube didn't") == true) str(R.string.shorts_none_offered) else YouTube.friendlyError(it)
                    }
            } finally {
                if (pageSeq == seq) loading = false
            }
        }
    }

    private fun loadMore() {
        val inChannelList = inList
        val more = listMore
        val req = decideShortsPageRequest(
            inList = inChannelList,
            hasListMore = more != null,
            next = next,
            stalePages = stalePages,
            items = items,
            reseededFrom = reseededFrom,
        )
        if (req == ShortsPageRequest.None) return
        if (loading || SystemClock.elapsedRealtime() - moreFailedAt < ShortsRetryBackoffMs) return
        val seq = ++pageSeq
        loading = true
        if (req is ShortsPageRequest.Fresh && req.seedId != null) reseededFrom.add(req.seedId)
        val jar = Account.jar
        val startedVersion = feedVersion
        pageJob = scope.launch {
            try {
                runCatching {
                    when (req) {
                        is ShortsPageRequest.Channel -> more!!.invoke(req.token)
                        is ShortsPageRequest.Continuation -> InnerTube.shorts(req.token, jar = jar)
                        is ShortsPageRequest.Fresh -> InnerTube.shorts(jar = jar, seedId = req.seedId)
                        ShortsPageRequest.None -> error("unreachable")
                    }
                }.onSuccess { page ->
                    if (feedVersion != startedVersion) return@onSuccess
                    val merged = mergeShortsPage(items, page, inChannelList, stalePages)
                    items = merged.items
                    next = merged.next
                    stalePages = merged.stalePages
                    if (merged.shouldBackoff) moreFailedAt = SystemClock.elapsedRealtime()
                    if (!inChannelList) ShortsBank.setNext(next)
                }.onFailure {
                    if (it is CancellationException) throw it
                    AppLog.w(TAG, "shorts: next page failed ($req)", it)
                    when (req) {
                        is ShortsPageRequest.Continuation -> {
                            // A kept or active sequence token went stale: drop it and let the next tick start a fresh sequence immediately.
                            if (!inChannelList && items.isNotEmpty()) {
                                next = null
                                ShortsBank.setNext(null)
                            } else {
                                moreFailedAt = SystemClock.elapsedRealtime()
                            }
                        }
                        is ShortsPageRequest.Fresh, is ShortsPageRequest.Channel -> {
                            moreFailedAt = SystemClock.elapsedRealtime()
                        }
                        ShortsPageRequest.None -> Unit
                    }
                }
            } finally {
                if (pageSeq == seq) loading = false
            }
        }
    }

    private var ticking = false
    private var tickAgain = false

    /**
     * Everything follows the short on screen; runs every [TickMs] while the tab is open and on
     * any change. Never nested: ExoPlayer tells its listeners about a prepare() before returning,
     * and a nested pass prepared the same short twice (seen as doubled "loading" lines).
     */
    private fun tick() {
        if (ticking) { tickAgain = true; return }
        ticking = true
        try {
            do { tickAgain = false; tickOnce() } while (tickAgain)
        } finally {
            ticking = false
        }
    }

    private fun tickOnce() {
        val list = items
        if (!active || list.isEmpty()) return
        val cur = index.coerceIn(0, list.lastIndex)
        // Players follow the pages around this one; one that falls out is reused for a new one.
        val window = (cur - 1)..(cur + 2)
        pool.forEach { p -> if (p.index != -1 && p.index !in window) { assigned.remove(p.index); p.free() } }
        for (i in window) {
            if (i !in list.indices || assigned[i] != null) continue
            val p = pool.firstOrNull { it.index == -1 } ?: if (pool.size < PoolSize) ShortPlayer(app, this).also(pool::add) else break
            p.take(i, list[i].id)
            assigned[i] = p
        }
        // Links (streams and details), nearest first, a few at a time: this short, the next
        // ones, the one before.
        val curId = list[cur].id
        (listOf(cur) + (cur + 1..cur + LinksAhead) + (cur - 1)).forEach { i -> list.getOrNull(i)?.let { want(it.id) } }

        val now = assigned[cur]
        if (now != null && !now.prepared) prepare(now, "on screen")
        now?.capMs = Long.MAX_VALUE
        pool.forEach { it.exo.playWhenReady = it === now && !failed.containsKey(curId) && foreground && !userPaused && !covered && scrub == null }
        // Start preparing the next Short as soon as the current one has rendered its first frame
        // (no 1-second playback delay blocking fast swipes). Banked Shorts sit on disk and ready
        // immediately; unbanked ones start as soon as the current Short has a short safety lead.
        val started = now == null || failed.containsKey(curId) || !foreground || now.firstFrame
        val nowOk = started && (now == null || failed.containsKey(curId) || now.loaded || now.lead >= LeadMs)
        var allBefore = now == null || failed.containsKey(curId) || now.loaded
        var previewBefore = nowOk
        for (i in cur + 1..cur + maxAhead) {
            val p = assigned[i] ?: break
            val id = p.id ?: break
            if (failed.containsKey(id)) continue
            if (!started) break
            // Banked at a matching quality: it's on disk, takes nothing from the connection; ready it now.
            if (bankEntryMatches(id) != null || p.banked) {
                p.capMs = Long.MAX_VALUE
                if (!p.prepared) prepare(p, if (i == cur + 1) "next, banked" else "after next, banked")
                continue
            }
            if (!previewBefore) break
            p.capMs = if (allBefore) Long.MAX_VALUE else PreviewMs
            if (!p.prepared && !prepare(p, if (i == cur + 1) "next" else "after next")) break
            previewBefore = p.loaded || p.lead >= PreviewMs - 500
            allBefore = allBefore && p.loaded
        }
        // Pre-cache opening bytes of upcoming unbanked Shorts into SimpleCache so even if decoders
        // are scarce, swiping lands on locally cached data.
        if (nowOk) prefetchUpcomingPreview(list, cur)
        // The bank may use the connection once what's playing and the previews don't need it.
        bankMay = started && previewBefore && (now == null || now.banked || now.loaded || now.lead >= LeadMs)
        pool.forEach { it.noteLoaded() }
        if (cur >= list.size - 6) loadMore()

        playing = now?.exo?.isPlaying == true
        buffering = now != null && !failed.containsKey(curId) && (!now.prepared || now.exo.playbackState == Player.STATE_BUFFERING)
        val duration = now?.exo?.duration ?: 0L
        progress = scrub ?: if (now != null && duration > 0) (now.exo.currentPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
        // This short's like / subscribe state, then the next two's, so a double tap or the
        // like button works the moment one comes on screen (it waited ~2 s for this answer).
        (cur..cur + 2).forEach { i -> list.getOrNull(i)?.let { accountFor(it.id) } }
        syncCaptionsForCurrent()
        if (playing && now != null) watchReporter.onTick(curId, now.exo.currentPosition)
    }

    /** Returns the banked entry for [id] if its resolution satisfies the user's current quality pick. */
    private fun bankEntryMatches(id: String): ShortsBank.Entry? {
        val e = ShortsBank.get(id) ?: return null
        val wanted = qualityHeight ?: return e
        if (e.playedQuality <= 0 || e.playedQuality == wanted) return e
        // If the Short's best stream <= wanted is the banked height (e.g. Short maxes out at 720p while 1080p is pinned), it matches.
        val bestUnder = e.qualities.filter { it <= wanted }.maxOrNull()
        return if (bestUnder != null && bestUnder == e.playedQuality) e else null
    }

    /**
     * Starts [p] on its short: from the bank (no request at all) or from fetched links. False
     * while there's nothing to play it from yet.
     */
    private fun prepare(p: ShortPlayer, why: String): Boolean {
        val id = p.id ?: return false
        val item = MediaItem.Builder().setMediaId(id).setUri(YouTube.watchUrl(id)).build()
        bankEntryMatches(id)?.let { e ->
            p.prepare(why, ShortsBank.mediaSource(e.video, e.audio, item), e.urls, banked = true)
            // Seen already (it's the one on screen): the player has it now; the bank lets it go.
            if (id in viewed) ShortsBank.forget(id)
            return true
        }
        val target = qualityHeight
        val cached = preparedTracks[id to target]
        if (cached != null) {
            p.prepare(why, ShortsBank.mediaSource(cached.video, cached.audio, item), listOf(cached.video.url, cached.audio.url), banked = false)
            return true
        }
        if (!details.containsKey(id)) return false
        val info = StreamCache.get(id)
        if (info == null) {
            // Links expired (or network changed, or banked entry didn't match pinned quality): fetch again.
            if (detailJobs[id]?.isActive != true) {
                details.remove(id)
                want(id)
            }
            return false
        }
        val tracks = ShortsBank.tracks(info, target)
        if (tracks == null) {
            failed[id] = str(R.string.shorts_cant_play_now)
            return false
        }
        preparedTracks[id to target] = tracks
        p.prepare(why, ShortsBank.mediaSource(tracks.video, tracks.audio, item), listOf(tracks.video.url, tracks.audio.url), banked = false)
        return true
    }

    /** Pre-caches opening bytes (~1.5 MB) for the next 2 unbanked Shorts whose tracks are ready. */
    private fun prefetchUpcomingPreview(list: List<VideoItem>, cur: Int) {
        if (previewJob?.isActive == true) return
        val target = qualityHeight
        for (i in cur + 1..cur + 2) {
            val id = list.getOrNull(i)?.id ?: break
            if (id in previewDone || failed.containsKey(id) || bankEntryMatches(id) != null) continue
            val tracks = preparedTracks[id to target] ?: continue
            previewingId = id
            previewInFlightUrls = setOf(tracks.video.url, tracks.audio.url)
            previewJob = scope.launch {
                try {
                    ShortsBank.cachePreview(tracks)
                    previewDone.add(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.w(TAG, "shorts: preview cache for $id failed", e)
                } finally {
                    if (previewingId == id) {
                        previewingId = null
                        previewInFlightUrls = emptySet()
                    }
                }
            }
            break
        }
    }

    // ── The bank ──

    private var bankMay = true

    /**
     * Keeps the bank at [ShortsBank.Size]: the next unseen shorts of the feed, downloaded one at
     * a time, only while the connection is free (on Shorts: what's playing and the previews are
     * loaded; elsewhere: the app's video isn't waiting on it). Runs every 1.5 s, app open or not.
     */
    private fun fillBank() {
        // The bank is the feed's; it waits while a channel's shorts play or in Guest mode.
        if (saved != null || People.isGuest) return
        // Back off when YouTube is actively bot-checking this IP instead of hammering it every 1.5 s.
        if (SystemClock.elapsedRealtime() < bankCooldownUntil) return
        val list = items
        if (list.isEmpty()) { if (!active && !loading && error == null) refresh(); return }
        // Seen shorts leave the bank, unless a player is about to start one from it.
        ShortsBank.entries().forEach { e ->
            val id = e.item.id
            if (id in viewed && pool.none { it.id == id && !it.prepared }) ShortsBank.forget(id)
        }
        val upcoming = list.drop(index).filter { it.id !in viewed && it.id !in bankFailed && !failed.containsKey(it.id) }.take(ShortsBank.Size)
        if (upcoming.size < ShortsBank.Size) loadMore()
        val busy = if (active) !bankMay else mainBusy()
        val running = bankJob?.isActive == true
        // What it's fetching came on screen (it plays live now), or the network's busy: stop.
        if (running && (bankingId in viewed || busy)) { bankJob?.cancel(); return }
        prewarm()
        if (running || busy || ShortsBank.size >= ShortsBank.Size) return
        val target = upcoming.firstOrNull { !ShortsBank.has(it.id) } ?: return
        val expectedOwner = ShortsBank.currentOwner()
        val wantedHeight = qualityHeight
        bankingId = target.id
        bankJob = scope.launch {
            var cancelled = false
            try {
                val (tracks, d) = withContext(Dispatchers.IO) {
                    val info = StreamCache.direct(target.id, strict = true) {
                        StreamCache.getOrLoad(target.id)
                    }
                    val t = ShortsBank.tracks(info, wantedHeight) ?: error("no playable streams")
                    val det = details[target.id]?.takeIf { target.id !in stubIds }
                        ?: YouTube.details(target.id)
                    t to det
                }
                bankBotStrikes = 0
                bankCooldownUntil = 0L
                prefetchCooldownUntil = 0L
                bankInFlightUrls = setOf(tracks.video.url, tracks.audio.url)
                preparedTracks[target.id to wantedHeight] = tracks
                stubIds.remove(target.id)
                details[target.id] = d
                ShortsBank.download(d, aspects[target.id] ?: d.aspect ?: (9f / 16f), tracks, expectedOwner)
            } catch (e: CancellationException) {
                // Keep partial chunks in SimpleCache so the next fill resumes instead of starting at byte 0.
                cancelled = true
                throw e
            } catch (e: Exception) {
                if (isBotCheckOrRateLimit(e)) {
                    bankBotStrikes++
                    val backoff = shortsBotCheckBackoffMs(bankBotStrikes)
                    val now = SystemClock.elapsedRealtime()
                    bankCooldownUntil = now + backoff
                    prefetchCooldownUntil = maxOf(prefetchCooldownUntil, now + ShortsPrefetchBotCooldownMs)
                    AppLog.w(TAG, "shorts bank: bot check on ${target.id}; pausing bank for ${backoff / 1000}s (strike $bankBotStrikes)")
                } else {
                    AppLog.w(TAG, "shorts bank: couldn't bank ${target.id}", e)
                    bankFailed.add(target.id)
                }
            } finally {
                if (bankingId == target.id) bankingId = null
                if (!cancelled) {
                    bankInFlightUrls = emptySet()
                    withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { ShortsBank.cleanup(inUseUrls()) }
                }
            }
        }
    }

    private fun inUseUrls(): Set<String> =
        pool.flatMapTo(HashSet()) { it.urls } + bankInFlightUrls + previewInFlightUrls

    private fun want(id: String) {
        val target = qualityHeight
        val hasUsableSource = bankEntryMatches(id) != null || preparedTracks.containsKey(id to target) || pool.any { it.id == id && it.prepared }
        if (details.containsKey(id) && hasUsableSource) return
        if (failed.containsKey(id) || detailJobs[id]?.isActive == true) return
        val isCurrent = current?.id == id
        // Hold off background prefetches during a bot-check cooldown so we don't amplify IP throttling.
        if (!isCurrent && SystemClock.elapsedRealtime() < prefetchCooldownUntil) return
        if (detailJobs.values.count { it.isActive } >= LinkFetches) return
        val startedAt = SystemClock.elapsedRealtime()
        detailJobs[id] = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val d = StreamCache.direct(id, strict = false) { YouTube.liveDetails(id, shortWait = isCurrent) }
                    val info = StreamCache.get(id)
                    val tracks = info?.let { ShortsBank.tracks(it, target) }
                    d to tracks
                }
            }.onSuccess { (d, tracks) ->
                AppLog.i(TAG, "shorts: links for $id in ${SystemClock.elapsedRealtime() - startedAt} ms")
                bankBotStrikes = 0
                bankCooldownUntil = 0L
                prefetchCooldownUntil = 0L
                failed.remove(id)
                failureKinds.remove(id)
                failedRetryOnNetwork.remove(id)
                stubIds.remove(id)
                details[id] = d
                if (tracks != null) preparedTracks[id to target] = tracks
                if (current?.id == id) syncCaptionsForCurrent()
                poke()
            }.onFailure {
                if (it is CancellationException) throw it
                AppLog.w(TAG, "shorts: details for $id", it)
                if (isBotCheckOrRateLimit(it)) {
                    val now = SystemClock.elapsedRealtime()
                    prefetchCooldownUntil = maxOf(prefetchCooldownUntil, now + ShortsPrefetchBotCooldownMs)
                    bankBotStrikes = maxOf(bankBotStrikes, 1)
                    bankCooldownUntil = maxOf(bankCooldownUntil, now + shortsBotCheckBackoffMs(bankBotStrikes))
                    // Don't poison upcoming Shorts on a background prefetch bot check — let them try fresh when swiped to.
                    if (!isCurrent) {
                        if (current?.id == id) {
                            detailJobs.remove(id)
                            PlayerFallback.clearVisitors()
                            poke()
                        }
                        return@onFailure
                    }
                }
                val reason = playbackFailure(it)
                failed[id] = YouTube.friendlyError(it)
                failureKinds[id] = reason
                if (isNetworkRetryable(it)) failedRetryOnNetwork.add(id) else failedRetryOnNetwork.remove(id)
            }
        }
    }

    /** Explicit retry from the error panel. */
    fun retryShort(id: String) {
        detailJobs.remove(id)?.cancel()
        failed.remove(id)
        failureKinds.remove(id)
        failedRetryOnNetwork.remove(id)
        details.remove(id)
        preparedTracks.keys.removeAll { it.first == id }
        StreamCache.retryByUser(id)
        prefetchCooldownUntil = 0L
        pool.forEach { p -> if (p.id == id && p.prepared) p.unprepare() }
        poke()
    }

    /** Opens [id] in YouTube's own app (or browser) when YouTube's bot check blocks Skipii. */
    fun openInYouTube(context: Context, id: String) {
        if (!YouTubeLinks.openExternally(context, "https://www.youtube.com/shorts/$id")) {
            onMessage(str(R.string.settings_no_app))
        }
    }

    /** Something changed (links in, a player loaded more): act on it now, not at the next tick. */
    internal fun poke() {
        if (active) tick()
    }

    internal fun onPlayerError(player: ShortPlayer, error: PlaybackException) {
        val id = player.id ?: return
        // A banked short missing some bytes asked YouTube with its old link: play it live instead.
        if (player.banked) {
            AppLog.w(TAG, "shorts bank: $id didn't play from the bank (${error.errorCodeName}); playing it live")
            ShortsBank.forget(id)
            if (StreamCache.get(id) == null) {
                details.remove(id)
                preparedTracks.keys.removeAll { it.first == id }
            }
            player.unprepare()
            return
        }
        // An expired or network-bound link (HTTP 403): fresh links once, as the main player does.
        if (error.shouldRefreshLinks() && player.retry()) {
            AppLog.i(TAG, "shorts: stream refused for $id; fetching fresh links")
            // The visitor id is what gets refused ([DirectLinks]).
            StreamCache.noteRefusedInPlay(id)
            preparedTracks.keys.removeAll { it.first == id }
            details.remove(id)
            return
        }
        // Out of hardware video decoders (each loaded short holds one): reclaim behind (cur-1) and
        // far-ahead (cur+2) decoders FIRST before giving up on cur or cur+1.
        if (error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED
        ) {
            val tries = (decoderFailures[id] ?: 0) + 1
            decoderFailures[id] = tries
            if (tries <= 3) {
                AppLog.w(TAG, "shorts: no video decoder free for $id (page ${player.index}); reclaiming unused decoders")
                player.unprepare()
                val freedBehind = assigned[index - 1]?.takeIf { it.prepared && it !== player }?.also { it.unprepare() } != null
                val freedFar = assigned[index + 2]?.takeIf { it.prepared && it !== player }?.also { it.unprepare() } != null
                if (!freedBehind && !freedFar || player.index >= index + 2) maxAhead = 1
                return
            }
        }
        AppLog.w(TAG, "shorts: playback error for $id (${error.errorCodeName})", error)
        val reason = playbackFailure(error)
        failed[id] = str(reason.message)
        failureKinds[id] = reason
        if (reason.reconnect) failedRetryOnNetwork.add(id)
    }

    internal fun onPlayingChanged(player: ShortPlayer, isPlaying: Boolean) {
        if (player.index != index) return
        val id = player.id ?: return
        if (isPlaying) {
            onStartedPlaying(player)
            watchReporter.onPlay(id, player.exo.currentPosition)
        } else {
            watchReporter.onPause(id, player.exo.currentPosition)
        }
    }

    internal fun onPositionDiscontinuity(player: ShortPlayer, oldMs: Long, newMs: Long) {
        if (player.index != index) return
        val id = player.id ?: return
        watchReporter.onDiscontinuity(id, oldMs, newMs, player.exo.isPlaying)
    }

    /** The main player found no decoder free while Shorts held some: none is kept waiting for the rest of this run. */
    private var decodersScarce = false

    /** [DecoderSlots]: gives the main player the decoders held here. Nothing to give while the tab is open. */
    private fun giveDecoders(): Boolean {
        if (active || (pool.isEmpty() && retired.isEmpty())) return false
        decodersScarce = true
        maxAhead = 1
        releasePlayers()
        return true
    }

    private fun releasePlayers() {
        retiring?.cancel()
        dropRetired()
        pool.forEach { it.release() }
        pool.clear()
        assigned.clear()
        glassFrames.clear()
        samples.clear()
    }

    /** A page left the pager: its glass sample goes with it. */
    internal fun forgetPage(page: Int) {
        videoRects.remove(page)
        glassFrames.remove(page)
        samples.remove(page)
        sampledAt.remove(page)
    }

    // ── Account ──

    private fun accountFor(id: String) {
        if (!Account.signedIn || !Downloads.online) return
        val now = SystemClock.elapsedRealtime()
        if (now < accountRetryAfter || now < (accountFailedAt[id] ?: 0L)) return
        if (!accountAsked.add(id)) return
        scope.launch {
            runCatching { InnerTube.videoState(id) }
                // A like (or subscribe) made before this answer came wins over it.
                .onSuccess { got ->
                    accountFailStrikes = 0
                    accountRetryAfter = 0L
                    accountFailedAt.remove(id)
                    val local = accountStates[id]
                    accountStates[id] = if (local == null) got
                    else got.copy(like = local.like, subscribed = local.subscribed ?: got.subscribed)
                }
                .onFailure {
                    if (it !is CancellationException) {
                        AppLog.w(TAG, "shorts: account state for $id", it)
                        val failedAt = SystemClock.elapsedRealtime()
                        accountFailStrikes++
                        val wait = shortsAccountBackoffMs(accountFailStrikes)
                        accountFailedAt[id] = failedAt + wait
                        if (!Downloads.online || it is YouTubeRefusedException || it is java.io.IOException) {
                            accountRetryAfter = maxOf(accountRetryAfter, failedAt + wait)
                        }
                        accountAsked.remove(id)
                    }
                }
        }
    }

    fun toggleLike() {
        val id = current?.id ?: return
        if (!Account.signedIn) { onMessage(str(R.string.shorts_sign_in_to_like)); return }
        // Not known yet (the answer is on its way): like it now, without waiting.
        val before = accountStates[id] ?: VideoAccountState(LikeStatus.None, subscribed = null, channelId = null)
        val next = if (before.like == LikeStatus.Like) LikeStatus.None else LikeStatus.Like
        accountStates[id] = before.copy(like = next)
        scope.launch {
            runCatching { InnerTube.setLike(id, next) }
                .onFailure {
                    if (it is CancellationException) throw it
                    accountStates[id]?.let { s -> accountStates[id] = s.copy(like = before.like) }
                    onMessage(str(R.string.shorts_like_failed))
                }
        }
    }

    /**
     * Double tap on the short (GitHub #47): likes it, never unlikes, as on YouTube. True when it's
     * liked now, so the page throws a thumb up; signed out it only says so.
     */
    fun likeFromTap(): Boolean {
        val id = current?.id ?: return false
        if (!Account.signedIn) { onMessage(str(R.string.shorts_sign_in_to_like)); return false }
        if (accountStates[id]?.like != LikeStatus.Like) toggleLike()
        return true
    }

    fun toggleSubscribe() {
        val id = current?.id ?: return
        if (!Account.signedIn) { onMessage(str(R.string.shorts_sign_in_to_subscribe)); return }
        val before = accountStates[id] ?: return
        val channelId = before.channelId
            ?: details[id]?.item?.channelUrl?.substringAfter("/channel/", "")?.takeIf { it.startsWith("UC") }
            ?: return
        val subscribe = before.subscribed != true
        // Every loaded short from that channel shows it.
        val touched = accountStates.filterValues { it.channelId == channelId }.keys + id
        touched.forEach { k -> accountStates[k]?.let { accountStates[k] = it.copy(subscribed = subscribe, channelId = channelId) } }
        scope.launch {
            runCatching { InnerTube.setSubscribed(channelId, subscribe) }
                .onSuccess { if (!subscribe) Bells.forget(channelId) }
                .onFailure {
                    if (it is CancellationException) throw it
                    touched.forEach { k -> accountStates[k]?.let { s -> accountStates[k] = s.copy(subscribed = !subscribe) } }
                    onMessage(str(R.string.shorts_subscription_failed))
                }
        }
    }

    fun toggleChannelMenu() {
        activeMenu = if (activeMenu == ShortsMenu.Channel) null else ShortsMenu.Channel
    }

    fun toggleOptionsMenu() {
        activeMenu = if (activeMenu == ShortsMenu.Options) null else ShortsMenu.Options
        current?.id?.let { if (it in stubIds) ensureFullDetails(it) }
    }

    /** A page went over Shorts (or away): pause the short under it (or carry on). */
    fun cover(value: Boolean) {
        if (covered == value) return
        covered = value
        if (value) activeMenu = null
        if (active) tick()
    }

    fun openComments() {
        val id = current?.id ?: return
        activeMenu = null
        if (commentsFor != id) { comments.load(id); commentsFor = id }
        activePanel = ShortsPanel.Comments
    }

    fun openDescription() {
        val id = current?.id ?: return
        activeMenu = null
        ensureFullDetails(id)
        activePanel = ShortsPanel.Description
    }

    fun openQualitySheet() {
        val id = current?.id ?: return
        activeMenu = null
        ensureFullDetails(id)
        activeSheet = ShortsSheet.Quality
    }

    fun openCaptionsSheet() {
        val id = current?.id ?: return
        activeMenu = null
        ensureFullDetails(id)
        syncCaptionsForCurrent()
        activeSheet = ShortsSheet.Captions
    }

    // ── Glass ──

    /**
     * A frame reached page [page]'s view: sample it for the glass while it reaches the bar (≤ 30
     * a second), and once in any case — a waiting short's still first frame, ready for a swipe.
     */
    internal fun onFrameDrawn(view: TextureView, page: Int) {
        if (view.width <= 0 || view.height <= 0) return
        val rect = videoRects[page] ?: return
        val underBar = rect.top < barBottom && rect.bottom > barTop
        if (!underBar && glassFrames.containsKey(page)) return
        val now = SystemClock.uptimeMillis()
        if (now - (sampledAt[page] ?: 0L) < 33) return
        sampledAt[page] = now
        val w = GlassSampleWidth
        val h = (w.toLong() * view.height / view.width).toInt().coerceIn(1, w * 4)
        // Two bitmaps in turn: the one being drawn is never the one being written.
        val flip = 1 - (flips[page] ?: 0)
        flips[page] = flip
        val pair = samples.getOrPut(page) { arrayOfNulls(2) }
        val bitmap = pair[flip]?.takeIf { it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { pair[flip] = it }
        view.getBitmap(bitmap) ?: return
        blur(bitmap)
        glassFrames[page] = bitmap.asImageBitmap()
    }

    /** Three box-blur passes each way (close to a Gaussian), on a bitmap a few dozen pixels wide. */
    private fun blur(bitmap: Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        if (pixels.size != w * h) { pixels = IntArray(w * h); spare = IntArray(w * h) }
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        repeat(3) {
            boxPass(pixels, spare, w, h, horizontal = true)
            boxPass(spare, pixels, w, h, horizontal = false)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun boxPass(src: IntArray, dst: IntArray, w: Int, h: Int, horizontal: Boolean) {
        val r = GlassBlurRadius
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        val n = 2 * r + 1
        for (line in 0 until lines) {
            for (i in 0 until length) {
                var red = 0; var green = 0; var blue = 0
                for (k in -r..r) {
                    val j = (i + k).coerceIn(0, length - 1)
                    val c = src[if (horizontal) line * w + j else j * w + line]
                    red += (c shr 16) and 0xFF; green += (c shr 8) and 0xFF; blue += c and 0xFF
                }
                dst[if (horizontal) line * w + i else i * w + line] =
                    (0xFF shl 24) or ((red / n) shl 16) or ((green / n) shl 8) or (blue / n)
            }
        }
    }
}

/**
 * Reports actual watch time on Shorts for signed-in accounts (mirroring `PlaybackService.WatchTimeReporter`):
 * sends `InnerTube.startWatch` + `InnerTube.pingWatchtime` on periodic intervals, loops, pauses,
 * swipes, and tab exits so YouTube's Shorts FYP algorithm learns what was watched vs skipped.
 * Captures the active [AccountJar] per viewing so profile switches never leak watch pings.
 */
private class ShortsWatchReporter(private val scope: CoroutineScope) {
    private var videoId: String? = null
    private var session: InnerTube.WatchSession? = null
    private var startDeferred: kotlinx.coroutines.CompletableDeferred<InnerTube.WatchSession?>? = null
    private var startedAt = 0L
    private var lastPingAt = 0L
    private var lastKnownPosMs = 0L
    private var stretchFrom: Long? = null
    private val starts = ArrayList<Double>()
    private val ends = ArrayList<Double>()

    fun onPlay(id: String, posMs: Long) {
        if (!Account.signedIn || People.isGuest) return
        if (videoId != id) {
            finish()
            videoId = id
            startedAt = SystemClock.elapsedRealtime()
            lastPingAt = startedAt
            val jar = Account.jar
            val deferred = kotlinx.coroutines.CompletableDeferred<InnerTube.WatchSession?>()
            startDeferred = deferred
            scope.launch(Dispatchers.IO) {
                val started = runCatching { InnerTube.startWatch(id, jar) }
                    .onFailure { AppLog.w(TAG, "shorts: watch start for $id", it) }
                    .getOrNull()
                deferred.complete(started)
                withContext(Dispatchers.Main) {
                    if (videoId == id) session = started
                }
            }
        }
        if (stretchFrom == null) stretchFrom = posMs.coerceAtLeast(0L)
    }

    fun onPause(id: String, posMs: Long) {
        if (videoId != id) return
        endStretch(posMs)
        send(posMs, playing = false, final = false)
    }

    fun onDiscontinuity(id: String, oldMs: Long, newMs: Long, isPlaying: Boolean) {
        if (videoId != id || stretchFrom == null) return
        endStretch(oldMs)
        if (isPlaying) stretchFrom = newMs.coerceAtLeast(0L)
    }

    fun onTick(id: String, posMs: Long) {
        if (videoId != id) {
            onPlay(id, posMs)
            return
        }
        lastKnownPosMs = posMs.coerceAtLeast(0L)
        val now = SystemClock.elapsedRealtime()
        if (now - lastPingAt < PingIntervalMs) return
        lastPingAt = now
        if (stretchFrom != null) {
            endStretch(posMs)
            stretchFrom = posMs.coerceAtLeast(0L)
            send(posMs, playing = true, final = false)
        }
    }

    fun finish(posMs: Long? = null) {
        val id = videoId ?: return
        val atMs = posMs?.coerceAtLeast(0L) ?: lastKnownPosMs
        endStretch(atMs)
        val st = starts.toList()
        val et = ends.toList()
        val elapsed = ((SystemClock.elapsedRealtime() - startedAt) / 1000.0).coerceAtLeast(0.0)
        val posSec = (et.lastOrNull() ?: (atMs / 1000.0)).coerceAtLeast(0.0)
        val ready = session
        val deferred = startDeferred
        videoId = null
        session = null
        startDeferred = null
        stretchFrom = null
        lastKnownPosMs = 0L
        starts.clear()
        ends.clear()
        if (st.isEmpty() && ready == null) return
        if (ready != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { InnerTube.pingWatchtime(ready, posSec, st, et, playing = false, elapsedSec = elapsed, final = true) }
                    .onFailure { AppLog.w(TAG, "shorts: watch time for $id", it) }
            }
        } else if (deferred != null && st.isNotEmpty()) {
            // Short was swiped away before startWatch returned: await that same session, then flush final ping.
            scope.launch(Dispatchers.IO) {
                val s = deferred.await() ?: return@launch
                runCatching { InnerTube.pingWatchtime(s, posSec, st, et, playing = false, elapsedSec = elapsed, final = true) }
                    .onFailure { AppLog.w(TAG, "shorts: watch time for $id", it) }
            }
        }
    }

    private fun endStretch(atMs: Long) {
        val from = stretchFrom ?: return
        stretchFrom = null
        if (atMs > from + 250L) {
            starts += from / 1000.0
            ends += atMs / 1000.0
        }
    }

    private fun send(posMs: Long, playing: Boolean, final: Boolean) {
        val s = session ?: return
        if (starts.isEmpty() && !final) return
        val st = starts.toList()
        val et = ends.toList()
        starts.clear()
        ends.clear()
        val elapsed = ((SystemClock.elapsedRealtime() - startedAt) / 1000.0).coerceAtLeast(0.0)
        val posSec = (posMs / 1000.0).coerceAtLeast(0.0)
        scope.launch(Dispatchers.IO) {
            runCatching { InnerTube.pingWatchtime(s, posSec, st, et, playing = playing, elapsedSec = elapsed, final = final) }
                .onFailure { AppLog.w(TAG, "shorts: watch time for ${s.videoId}", it) }
        }
    }

    private companion object {
        const val PingIntervalMs = 10_000L
    }
}

/** One player of the pool: a short's streams, looping, on whichever page view it's given. */
@OptIn(UnstableApi::class)
internal class ShortPlayer(context: Context, private val state: ShortsState) {
    val exo: ExoPlayer = ExoPlayer.Builder(context, SyncedRenderersFactory(context))
        .setMediaSourceFactory(YouTubeMediaSourceFactory(context))
        // The whole short, up to a memory cap (four of these are alive at once); a waiting
        // short only its first seconds ([capMs]).
        .setLoadControl(CappedLoadControl(capUs = { capMs.let { if (it == Long.MAX_VALUE) it else it * 1_000 } }))
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus = */ true,
        )
        .build()
        .apply { repeatMode = Player.REPEAT_MODE_ONE }

    var index = -1
        private set
    var id: String? = null
        private set
    var prepared = false
        private set
    /** Its current short has a frame on its current view (until then the page shows the first-frame image). */
    var firstFrame by mutableStateOf(false)
        private set
    private var surface: Surface? = null
    private var retried = false
    private var loadedNoted = false
    /** How far ahead of its position it may load (ms); read on the playback thread. */
    @Volatile
    var capMs = Long.MAX_VALUE

    /** Loaded ahead of where it is, in ms. */
    val lead: Long get() = if (prepared) (exo.bufferedPosition - exo.currentPosition).coerceAtLeast(0) else 0

    init {
        exo.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() { firstFrame = true; state.poke() }
            override fun onIsPlayingChanged(isPlaying: Boolean) = state.onPlayingChanged(this@ShortPlayer, isPlaying)
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                state.onPositionDiscontinuity(this@ShortPlayer, oldPosition.positionMs, newPosition.positionMs)
            }
            override fun onIsLoadingChanged(isLoading: Boolean) = state.poke()
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING && exo.currentPosition > 0 && index == state.index) {
                    AppLog.w("Skipii", "shorts: $id stalled at ${exo.currentPosition / 1000}s (${lead} ms loaded ahead)")
                }
                state.poke()
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val v = id ?: return
                if (videoSize.width > 0 && videoSize.height > 0) {
                    state.aspects[v] = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                    state.decodedHeights[v] = minOf(videoSize.width, videoSize.height)
                }
            }
            override fun onPlayerError(error: PlaybackException) = state.onPlayerError(this@ShortPlayer, error)
        })
        // Lip sync: the same TextureView correction as the main player (AvSync).
        exo.setVideoFrameMetadataListener { _, releaseTimeNs, _, _ -> AvSync.onFrameReleased(releaseTimeNs) }
    }

    fun take(page: Int, videoId: String) {
        exo.stop()
        exo.clearMediaItems()
        index = page
        id = videoId
        prepared = false
        firstFrame = false
        retried = false
        loadedNoted = false
        capMs = PreviewMs
        urls = emptyList()
        banked = false
    }

    fun free() {
        take(-1, "")
        id = null
    }

    /** The stream URLs it reads (cache keys the bank's cleanup must leave alone). */
    var urls: List<String> = emptyList()
        private set
    /** Playing from the bank (on disk). */
    var banked = false
        private set

    /** Start loading [source] (its short's video + audio, through the bank's cache). */
    fun prepare(why: String, source: androidx.media3.exoplayer.source.MediaSource, streamUrls: List<String>, banked: Boolean) {
        val v = id ?: return
        AppLog.i("Skipii", "shorts: loading $v ($why)")
        prepared = true
        urls = streamUrls
        this.banked = banked
        exo.setMediaSource(source)
        exo.prepare()
    }

    /** Once per short: start over on fresh links. */
    fun retry(): Boolean {
        if (retried) return false
        retried = true
        unprepare()
        return true
    }

    /** Drops what it loaded (and its decoder); the next tick that wants it prepares it again. */
    fun unprepare() {
        exo.stop()
        prepared = false
        banked = false
        firstFrame = false
        loadedNoted = false
    }

    /** Loaded to its end, or as much as it's allowed to hold (a long short) with plenty ahead. */
    val loaded: Boolean
        get() {
            val duration = exo.duration
            if (!prepared || duration == C.TIME_UNSET || duration <= 0) return false
            val buffered = exo.bufferedPosition
            return buffered >= duration - 300 || (!exo.isLoading && buffered - exo.currentPosition >= 30_000)
        }

    /** Logs once when its short is in memory (what lets the next one start loading). */
    fun noteLoaded() {
        if (loadedNoted || !loaded) return
        loadedNoted = true
        AppLog.i("Skipii", "shorts: $id loaded (${exo.bufferedPosition / 1000}s of ${exo.duration / 1000}s)")
    }

    fun attach(s: Surface) {
        if (surface === s) return
        surface = s
        firstFrame = false
        exo.setVideoSurface(s)
    }

    fun detach(s: Surface) {
        if (surface !== s) return
        exo.clearVideoSurface(s)
        surface = null
        firstFrame = false
    }

    fun release() = exo.release()
}

/**
 * The Shorts players' load control: the whole short within [ShortBufferBytes], but never more
 * than [capUs] ahead of the playhead (a waiting short's preview). Forwarded one by one, as in
 * PlaybackService (Kotlin's `by` skips Java default methods).
 */
@OptIn(UnstableApi::class)
private class CappedLoadControl(
    private val capUs: () -> Long,
    private val inner: DefaultLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(ShortBufferMs, ShortBufferMs, 500, 1_000)
        .setTargetBufferBytes(ShortBufferBytes)
        .build(),
) : androidx.media3.exoplayer.LoadControl {
    override fun onPrepared(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.onPrepared(playerId)
    override fun onTracksSelected(
        parameters: androidx.media3.exoplayer.LoadControl.Parameters,
        trackGroups: androidx.media3.exoplayer.source.TrackGroupArray,
        trackSelections: Array<out androidx.media3.exoplayer.trackselection.ExoTrackSelection?>,
    ) = inner.onTracksSelected(parameters, trackGroups, trackSelections)
    override fun onStopped(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.onStopped(playerId)
    override fun onReleased(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.onReleased(playerId)
    override fun getAllocator(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.getAllocator(playerId)
    override fun getBackBufferDurationUs(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.getBackBufferDurationUs(playerId)
    override fun retainBackBufferFromKeyframe(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.retainBackBufferFromKeyframe(playerId)
    override fun shouldStartPlayback(parameters: androidx.media3.exoplayer.LoadControl.Parameters) = inner.shouldStartPlayback(parameters)
    override fun shouldContinuePreloading(
        playerId: androidx.media3.exoplayer.analytics.PlayerId,
        timeline: androidx.media3.common.Timeline,
        mediaPeriodId: androidx.media3.exoplayer.source.MediaSource.MediaPeriodId,
        bufferedDurationUs: Long,
    ) = inner.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)

    override fun shouldContinueLoading(parameters: androidx.media3.exoplayer.LoadControl.Parameters): Boolean {
        if (parameters.bufferedDurationUs >= capUs()) return false
        return inner.shouldContinueLoading(parameters)
    }
}

// ── The page ────────────────────────────────────────────────────────────────

/**
 * The Shorts tab: a vertical pager of full-bleed shorts (top to bottom, under the system bars).
 * Tap pauses / plays. [overlayBottom] keeps the channel and title clear of the glass bar.
 */
@Composable
fun ShortsScreen(
    shorts: ShortsState,
    progress: () -> Float,
    overlayBottom: Dp,
    onChannel: (String) -> Unit = {},
    onOpenVideo: (VideoItem, Long?) -> Unit = { _, _ -> },
    onSearch: (String) -> Unit = {},
    shortFocus: FocusRequester = remember { FocusRequester() },
    barFocus: FocusRequester? = null,
) {
    // A TV remote (Tv.kt): the short itself takes focus — ▲ ▼ change short, OK pauses, ▶ goes to the glass bar's Like
    // (the short covers the screen, so nothing lies "to its right" for the D-pad to find).
    val tv = LocalWindowLayout.current.tv
    LaunchedEffect(tv) { if (tv) shortFocus.focusWhenReady() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(
                if (!tv) Modifier else Modifier
                    .onKeyEvent { event ->
                        val down = event.type == KeyEventType.KeyDown
                        when (event.key) {
                            Key.DirectionUp, Key.DirectionDown -> {
                                if (down && shorts.activePanel == null && shorts.activeSheet == null) {
                                    shorts.pageRequest = shorts.index + if (event.key == Key.DirectionUp) -1 else 1
                                }
                                true
                            }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (down && event.nativeKeyEvent.repeatCount == 0) shorts.togglePause()
                                true
                            }
                            else -> false
                        }
                    }
                    .focusRequester(shortFocus)
                    .focusProperties { if (barFocus != null) right = barFocus }
                    .focusable(),
            ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                // The picture settles in as the bar turns to glass.
                .graphicsLayer {
                    val s = lerpF(1.07f, 1f, decel(ramp(progress(), 0f, 0.8f)))
                    scaleX = s
                    scaleY = s
                },
        ) {
            when {
                shorts.items.isNotEmpty() -> key(shorts.feedVersion) { ShortsPager(shorts, overlayBottom, progress) }
                shorts.error != null && !shorts.loading -> ShortsProblem(shorts.error.orEmpty(), onRetry = shorts::refresh)
                else -> CircularProgressIndicator(color = Ink, strokeWidth = 3.dp, modifier = Modifier.align(Alignment.Center).size(36.dp))
            }
        }
        when (shorts.activePanel) {
            ShortsPanel.Comments -> {
                // A short's comments: timestamps / links stay plain (the opener drives the app's player, not this short).
                androidx.compose.runtime.CompositionLocalProvider(LocalLinkOpener provides null) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        // Wide: beside the short (where its details are), so it keeps playing in full view.
                        val height = maxHeight
                        val margin = shortsMargin(LocalWindowLayout.current, maxWidth, height)
                        if (margin == null) CommentsPanel(shorts.comments, partialTop = height * 0.42f, onClose = { shorts.activePanel = null })
                        else Box(Modifier.padding(start = margin.first).width(margin.second).padding(horizontal = 12.dp)) {
                            CommentsPanel(shorts.comments, partialTop = height * 0.1f, onClose = { shorts.activePanel = null })
                        }
                    }
                }
            }
            ShortsPanel.Description -> {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val height = maxHeight
                    val margin = shortsMargin(LocalWindowLayout.current, maxWidth, height)
                    if (margin == null) ShortsDescriptionPanel(shorts, partialTop = height * 0.42f, onClose = { shorts.activePanel = null }, onChannel = onChannel, onOpenVideo = onOpenVideo, onSearch = onSearch)
                    else Box(Modifier.padding(start = margin.first).width(margin.second).padding(horizontal = 12.dp)) {
                        ShortsDescriptionPanel(shorts, partialTop = height * 0.1f, onClose = { shorts.activePanel = null }, onChannel = onChannel, onOpenVideo = onOpenVideo, onSearch = onSearch)
                    }
                }
            }
            null -> Unit
        }
    }
}

/**
 * Home on a wide window (Rail 3, Derek: Shorts must not take a big shelf): one card the size of a video
 * card, the next three shorts side by side in it, and who made them. A tap opens the Shorts tab on the
 * first of them.
 */
@Composable
fun ShortsHomeCard(shorts: ShortsState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val next = shorts.items.drop(shorts.index).take(3)
    if (next.isEmpty()) return
    Column(
        modifier
            .padding(horizontal = 6.dp, vertical = 7.dp)
            .fillMaxWidth()
            .pressable(pressedScale = 0.97f, onClick = onOpen)
            .clip(RoundedCornerShape(28.dp))
            .background(c.surfaceContainerLow)
            .padding(5.dp),
    ) {
        Row(Modifier.fillMaxWidth().aspectRatio(16f / 9f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            next.forEachIndexed { i, short ->
                val corners = RoundedCornerShape(
                    topStart = if (i == 0) 23.dp else 8.dp, bottomStart = if (i == 0) 23.dp else 8.dp,
                    topEnd = if (i == next.lastIndex) 23.dp else 8.dp, bottomEnd = if (i == next.lastIndex) 23.dp else 8.dp,
                )
                AsyncImage(
                    model = short.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight().clip(corners).background(c.surfaceContainerHigh),
                )
            }
        }
        Row(Modifier.padding(start = 8.dp, end = 6.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) {
                Icon(Tab.Shorts.selectedIcon, null, tint = c.onPrimary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.app_tab_shorts), fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    next.map { it.channel }.filter { it.isNotBlank() }.distinct().joinDots(),
                    color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Wide windows: the margin beside a (9:16) short that holds its buttons and comments — the right one on
 * a tablet, the right page on an open foldable — as (start, width). Null on a phone.
 */
internal fun shortsMargin(window: WindowLayout, width: Dp, height: Dp): Pair<Dp, Dp>? {
    if (!window.wide) return null
    val video = minOf(width, height * (9f / 16f))
    val start = if (window.foldX != null) video else (width + video) / 2
    return start to (width - start)
}

@Composable
private fun ShortsPager(shorts: ShortsState, overlayBottom: Dp, barProgress: () -> Float) {
    val pager = rememberPagerState(initialPage = shorts.index.coerceIn(0, (shorts.items.size - 1).coerceAtLeast(0))) { shorts.items.size }
    // Switch as soon as the swipe crosses halfway (currentPage), not after the spring tail (settledPage),
    // and lift the target page's preload cap as soon as dragging aims toward it.
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { shorts.select(it) } }
    LaunchedEffect(pager) { snapshotFlow { pager.targetPage }.collect { shorts.anticipate(it) } }
    LaunchedEffect(shorts.pageRequest) {
        val page = shorts.pageRequest ?: return@LaunchedEffect
        shorts.pageRequest = null
        if (pager.pageCount > 0) pager.animateScrollToPage(page.coerceIn(0, pager.pageCount - 1))
    }
    VerticalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
        // The pages either side are composed, so their views (and loaded first frames) are ready mid-swipe.
        beyondViewportPageCount = 1,
        key = { shorts.items.getOrNull(it)?.id ?: it },
    ) { page -> ShortPage(shorts, page, overlayBottom, barProgress) }
}

@kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ShortPage(shorts: ShortsState, page: Int, overlayBottom: Dp, barProgress: () -> Float) {
    val item = shorts.items.getOrNull(page) ?: return
    val details = shorts.details[item.id]
    val failure = shorts.failed[item.id]
    val aspect = shorts.aspects[item.id] ?: details?.aspect ?: (9f / 16f)
    val onScreen = shorts.index == page
    DisposableEffect(page) { onDispose { shorts.forgetPage(page) } }
    // Wide windows (Rail 3): the short as big as the window allows, never cropped — full height,
    // centred on a tablet, against the left edge on an open foldable (its details on the right page).
    val window = LocalWindowLayout.current
    // Thumbs thrown by double taps, each where its tap landed (GitHub #47).
    val thumbs = remember { mutableStateListOf<TapThumb>() }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .shortTaps(
                page,
                onTap = { if (shorts.index == page && shorts.failed[item.id] == null) shorts.togglePause() },
                onDoubleTap = { at -> if (shorts.index == page && shorts.failed[item.id] == null && shorts.likeFromTap()) thumbs += TapThumb(at) },
            ),
    ) {
        val wide = window.wide
        val videoWidth = if (wide) minOf(maxWidth, maxHeight * aspect) else maxWidth
        val videoStart = if (!wide || window.foldX != null) 0.dp else (maxWidth - videoWidth) / 2
        if (wide) {
            // Either side: the short's own colours, blurred and dimmed.
            AsyncImage(
                model = item.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(48.dp).graphicsLayer { alpha = 0.55f },
            )
        }
        Box(Modifier.fillMaxSize().clipToBounds()) {
            // Vertical shorts fill a phone's screen (a little cropped at the sides); wider ones fit its width.
            Box(
                Modifier
                    .padding(start = videoStart)
                    .width(videoWidth)
                    .fillMaxHeight()
                    .aspectFit(aspect, cover = !wide && aspect < 0.7f)
                    .onGloballyPositioned { shorts.videoRects[page] = Rect(it.positionInRoot(), it.size.toSize()) },
            ) {
                AsyncImage(model = item.thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                ShortVideo(shorts, page, Modifier.fillMaxSize())
            }
        }
        // Shades for the status bar's icons and the text.
        Box(
            Modifier.fillMaxWidth().height(110.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.38f), Color.Black.copy(alpha = 0f)))),
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(330.dp)
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0f), 0.35f to Color.Black.copy(alpha = 0.18f), 1f to Color.Black.copy(alpha = 0.62f))),
        )
        // A finger on the progress line: the words make way for the time it lands on.
        val scrubbing = onScreen && shorts.scrub != null
        val reduced = rememberReducedMotion()
        val swell by animateFloatAsState(
            if (scrubbing) 1f else 0f,
            if (reduced) tween(0) else spring(dampingRatio = 0.8f, stiffness = 900f),
            label = "shortScrub",
        )
        val density = LocalDensity.current
        var textBlockHeightPx by remember(page) { mutableIntStateOf(0) }
        // Captions over the video: above the title block on phones so they never collide; near the
        // video's bottom on wide windows where the title lives in the side margin.
        if (onScreen) {
            val captionBottom = if (wide) LineWideBottom + 24.dp
            else overlayBottom + LineRoom + with(density) { textBlockHeightPx.toDp() } + 14.dp
            Box(
                Modifier
                    .padding(start = videoStart)
                    .width(videoWidth)
                    .fillMaxHeight(),
            ) {
                CaptionLayer(
                    cap = shorts.captions,
                    isPlaying = { shorts.playing },
                    positionMs = { shorts.currentPositionMs() },
                    bottom = captionBottom,
                    alpha = { 1f - swell },
                )
            }
        }
        if (details != null) {
            val shade = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.3f), Offset(0f, 2f), 4f))
            // Wide: in the margin beside the short, a size up — the left one on a tablet (the glass bar
            // has the right), the right page on an open foldable, above the bar.
            val textPlace = when {
                !wide -> Modifier.fillMaxWidth().padding(start = 16.dp, end = 24.dp, bottom = overlayBottom + LineRoom)
                window.foldX != null -> Modifier.fillMaxWidth().padding(start = videoWidth + 28.dp, end = 28.dp, bottom = overlayBottom + 8.dp)
                else -> Modifier.width(videoStart).padding(start = 32.dp, end = 32.dp, bottom = 40.dp)
            }
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .then(textPlace)
                    .onSizeChanged { textBlockHeightPx = it.height }
                    .graphicsLayer { alpha = 1f - swell }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = onScreen,
                    ) { shorts.openDescription() },
            ) {
                Text(details.item.channel, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = if (wide) 16.sp else 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = shade)
                if (details.item.title.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        details.item.title, color = Ink, fontSize = if (wide) 19.sp else 14.sp, lineHeight = if (wide) 25.sp else 19.sp,
                        fontWeight = if (wide) FontWeight.Bold else null, maxLines = if (wide) 5 else 3, overflow = TextOverflow.Ellipsis, style = shade,
                    )
                }
            }
        }
        // How far in (#48): a line between the words and the glass bar (on a wide window, along the
        // short's own bottom); drag along it, or tap it, to go anywhere in the short (#44).
        val lineStart = if (wide) videoStart + LineInset else LineInset
        val lineWidth = (if (wide) videoWidth else maxWidth) - LineInset * 2
        val lineCentre = if (wide) LineWideBottom else overlayBottom - LineOverBar
        val view = LocalView.current
        if (scrubbing || swell > 0f) {
            val at = shorts.scrub ?: shorts.progress
            val length = shorts.durationMs
            Text(
                "${formatDuration((at * length).toLong())} / ${formatDuration(length)}",
                color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 8f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = lineStart, bottom = lineCentre + LineTimeRaise)
                    .width(lineWidth)
                    .wrapContentWidth()
                    .graphicsLayer { alpha = swell; translationY = (1f - swell) * 12.dp.toPx() },
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = lineStart, bottom = lineCentre - LineTouch / 2)
                .width(lineWidth)
                .height(LineTouch)
                .graphicsLayer { alpha = ramp(barProgress(), 0.5f, 1f) }
                .pointerInput(page) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (shorts.index != page || shorts.durationMs <= 0) return@awaitEachGesture
                        fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                        val slop = viewConfiguration.touchSlop
                        var moved = Offset.Zero
                        var dragging = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    // A tap on the line jumps there; consumed, so it isn't also the page's pause.
                                    if (!dragging) { change.consume(); shorts.scrubTo(at(change.position.x)) }
                                    break
                                }
                                moved += change.positionChange()
                                if (!dragging) {
                                    // Up or down first: a swipe to the next short, the pager's.
                                    if (abs(moved.y) > slop && abs(moved.y) >= abs(moved.x)) return@awaitEachGesture
                                    if (abs(moved.x) <= slop) continue
                                    dragging = true
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                }
                                change.consume()
                                shorts.scrubTo(at(change.position.x))
                            }
                        } finally {
                            shorts.endScrub()
                        }
                    }
                }
                .drawBehind {
                    val thick = lerpF(LineThickness.toPx(), LineScrubThickness.toPx(), swell)
                    val top = size.height / 2f - thick / 2f
                    val ends = CornerRadius(thick / 2f)
                    val fill = if (shorts.index == page) shorts.progress else 0f
                    drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(0f, top), Size(size.width, thick), ends)
                    drawRoundRect(Ink, Offset(0f, top), Size(size.width * fill, thick), ends)
                    if (swell > 0f) drawCircle(Ink, LineKnob.toPx() * swell, Offset(size.width * fill, size.height / 2f))
                },
        )
        when {
            failure != null -> {
                val reason = shorts.failureKinds[item.id]
                val context = LocalContext.current
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.56f)))
                Column(Modifier.align(Alignment.Center).padding(horizontal = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.shorts_cant_play_title), color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(failure, color = Ink.copy(alpha = 0.8f), fontSize = 13.5.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier.pressable(onClick = { shorts.retryShort(item.id) }).clip(CircleShape).background(Color.White).padding(horizontal = 18.dp, vertical = 9.dp),
                        ) { Text(stringResource(R.string.shorts_try_again), color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
                        if (reason?.external == true) {
                            Box(
                                Modifier.pressable(onClick = { shorts.openInYouTube(context, item.id) }).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 18.dp, vertical = 9.dp),
                            ) { Text(stringResource(R.string.video_open_in_youtube), color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
                        }
                    }
                }
            }
            onScreen && shorts.buffering -> Column(Modifier.align(Alignment.Center).padding(horizontal = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Ink, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
            }
        }
        val pausedAlpha by animateFloatAsState(if (onScreen && shorts.userPaused) 1f else 0f, tween(160), label = "shortPaused")
        Icon(
            Icons.Rounded.PlayArrow, contentDescription = null, tint = Ink,
            modifier = Modifier.align(Alignment.Center).size(72.dp).graphicsLayer { alpha = pausedAlpha * 0.9f },
        )
        thumbs.forEach { thumb -> key(thumb) { ThumbBurst(thumb, onDone = { thumbs.remove(thumb) }) } }
    }
}

/**
 * Taps that leave the touch to the pager: nothing is consumed (detectTapGestures takes the
 * down, and a quick flick then came out as a tap that paused instead of a swipe), and a touch
 * that travels past touch slop is no tap. A lone tap waits out the double-tap timeout; a second
 * one within it is [onDoubleTap], and so is every further tap that follows as quickly (a run of
 * thumbs, as on YouTube) — none of them pause.
 */
private fun Modifier.shortTaps(key: Any, onTap: () -> Unit, onDoubleTap: (Offset) -> Unit) =
    this.then(
        Modifier.pointerInput(key) {
            val doubleTapMs = viewConfiguration.doubleTapTimeoutMillis
            coroutineScope {
                var pendingTap: Job? = null
                var lastUp = Long.MIN_VALUE / 2
                var liking = false
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    if ((up.position - down.position).getDistance() >= viewConfiguration.touchSlop ||
                        up.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                    ) return@awaitEachGesture
                    val follows = down.uptimeMillis - lastUp < (if (liking) ThumbRunWindowMs else doubleTapMs)
                    lastUp = up.uptimeMillis
                    pendingTap?.cancel()
                    if (follows) {
                        liking = true
                        onDoubleTap(up.position)
                    } else {
                        liking = false
                        pendingTap = launch { delay(doubleTapMs); onTap() }
                    }
                }
            }
        },
    )

/** A run of double-tap thumbs carries on while each tap comes this soon after the last. */
private const val ThumbRunWindowMs = 600L

// The progress line (#48 / #44). Its centre sits [LineOverBar] under the words' bottom edge
// (overlayBottom), 12 dp over the glass bar's top; the words move up [LineRoom] to make way.
private val LineOverBar = 4.dp
private val LineRoom = 14.dp
private val LineInset = 16.dp
/** On a wide window: up from the short's bottom edge. */
private val LineWideBottom = 22.dp
private val LineThickness = 3.dp
private val LineScrubThickness = 6.dp
private val LineKnob = 7.dp
/** What a finger can grab: this tall, centred on the line. */
private val LineTouch = 36.dp
/** The time a scrub lands on: its bottom this far over the line. */
private val LineTimeRaise = 34.dp

/** One thumb thrown by a double tap made at [at] in the page, with its own handful of confetti. */
private class TapThumb(val at: Offset) {
    val confetti = List(ConfettiCount) { k ->
        Confetto(
            color = ConfettiColors[k % ConfettiColors.size],
            round = k % 3 == 0,
            // Up and out: anywhere from just above level on the left to just above level on the right.
            angle = Math.toRadians(-170.0 + Random.nextDouble() * 160.0).toFloat(),
            speed = 167f + Random.nextFloat() * 153f,
            spin = -540f + Random.nextFloat() * 1080f,
        )
    }
}

/** A piece of confetti: thrown at [angle] (radians) at [speed] dp/s, turning [spin] degrees a second. */
private class Confetto(val color: Color, val round: Boolean, val angle: Float, val speed: Float, val spin: Float)

private val ThumbSize = 104.dp
/**
 * The thumb's centre sits this far above the tap, so the finger that tapped doesn't cover it
 * (Derek, 2026-11-03: at the tap itself it hid under his fingertip). Its glyph's bottom edge
 * then clears the touch by ~64 dp, past the fingertip's own reach above the contact point.
 */
private val ThumbAboveFinger = 96.dp
/** Kept at least this far from the page's top when the tap is near it. */
private val ThumbTopMargin = 24.dp

// Derek picked "B · Confetti" in docs/design/shorts-double-tap.html (2026-11-03); these are its
// numbers, in dp (the mockup drew 0.72 px per dp).
private const val ThumbMs = 1100
private const val ConfettiCount = 16
private const val ConfettiDelayMs = 40
private const val ConfettiFlightMs = 900
/** Pulls the confetti back down, dp/s². */
private const val ConfettiGravity = 722f
private val ThumbRise = 42.dp
private val ConfettiDot = 8.3.dp
private val ConfettiStripW = 5.6.dp
private val ConfettiStripH = 12.5.dp
private val ConfettiColors = listOf(
    Color(0xFFFF0033), Color(0xFFFFD000), Color(0xFF3EA6FF), Color(0xFFFF4FB8), Color(0xFF7CF29A), Color.White,
)
/** CSS "ease-out", which the mockup ran the thumb's whole timeline on. */
private val ThumbEasing = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/** [keys] = position, value, position, value… (positions rising 0..1); straight lines between them. */
private fun keyframe(p: Float, vararg keys: Float): Float {
    var i = 2
    while (i < keys.size - 2 && p > keys[i]) i += 2
    val (p0, v0, p1, v1) = listOf(keys[i - 2], keys[i - 1], keys[i], keys[i + 1])
    return if (p1 <= p0) v1 else v0 + (v1 - v0) * ((p - p0) / (p1 - p0)).coerceIn(0f, 1f)
}

/**
 * The double-tap thumb: pops out just above the tap (overshoot, a small lean back and forth) while
 * a handful of confetti bursts out of it and tumbles down under gravity; it holds, then floats up
 * and fades. Layer transforms and drawing only. Reduced motion: the thumb just shows and fades.
 */
@Composable
private fun ThumbBurst(thumb: TapThumb, onDone: () -> Unit) {
    val reduced = rememberReducedMotion()
    // Milliseconds since the tap: the thumb and every piece of confetti are read off this one clock.
    val clock = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(thumb) {
        if (reduced) {
            fade.animateTo(1f, tween(120))
            delay(500)
            fade.animateTo(0f, tween(220))
        } else {
            clock.animateTo(ThumbMs.toFloat(), tween(ThumbMs, easing = LinearEasing))
        }
        done()
    }
    val p = { ThumbEasing.transform((clock.value / ThumbMs).coerceIn(0f, 1f)) }
    val thumbAlpha = { if (reduced) fade.value else keyframe(p(), 0f, 1f, 0.7f, 1f, 1f, 0f) }
    val half = ThumbSize / 2
    Box(
        Modifier
            .offset {
                val y = maxOf(thumb.at.y - ThumbAboveFinger.toPx(), half.toPx() + ThumbTopMargin.toPx())
                IntOffset((thumb.at.x - half.toPx()).roundToInt(), (y - half.toPx()).roundToInt())
            }
            .size(ThumbSize)
            .drawBehind {
                val c = center
                // A soft shade under it, so a white thumb reads on a bright picture.
                drawCircle(
                    Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.22f * thumbAlpha()), Color.Black.copy(alpha = 0f)), c, size.minDimension * 0.62f),
                    radius = size.minDimension * 0.62f, center = c,
                )
                if (reduced) return@drawBehind
                val flight = (clock.value - ConfettiDelayMs) / ConfettiFlightMs
                if (flight <= 0f || flight >= 1f) return@drawBehind
                // Seconds in the air (0.9 s over the 900 ms flight), fading over its last 40%.
                val t = flight * ConfettiFlightMs / 1000f
                val alpha = if (flight < 0.6f) 1f else 1f - (flight - 0.6f) / 0.4f
                val dp = density
                thumb.confetti.forEach { piece ->
                    val at = Offset(
                        c.x + cos(piece.angle) * piece.speed * t * dp,
                        c.y + (sin(piece.angle) * piece.speed * t + 0.5f * ConfettiGravity * t * t) * dp,
                    )
                    val color = piece.color.copy(alpha = alpha)
                    if (piece.round) {
                        drawCircle(color, radius = ConfettiDot.toPx() / 2f, center = at)
                    } else {
                        val w = ConfettiStripW.toPx()
                        val h = ConfettiStripH.toPx()
                        rotate(piece.spin * t, pivot = at) {
                            drawRoundRect(color, Offset(at.x - w / 2f, at.y - h / 2f), Size(w, h), CornerRadius(2.dp.toPx()))
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            LikedGlyph, contentDescription = null, tint = Ink,
            modifier = Modifier
                .size(ThumbSize * 0.62f)
                .optical(Mass.like, ThumbSize * 0.62f)
                .graphicsLayer {
                    if (reduced) {
                        alpha = fade.value
                        return@graphicsLayer
                    }
                    val q = p()
                    val scale = keyframe(q, 0f, 0f, 0.18f, 1.2f, 0.32f, 0.97f, 0.7f, 1f, 1f, 1f)
                    scaleX = scale; scaleY = scale
                    rotationZ = keyframe(q, 0f, 0f, 0.18f, -8f, 0.32f, 3f, 0.7f, 0f, 1f, 0f)
                    translationY = -keyframe(q, 0f, 0f, 0.7f, 0f, 1f, 1f) * ThumbRise.toPx()
                    alpha = thumbAlpha()
                    transformOrigin = TransformOrigin(0.5f, 0.7f)
                },
        )
    }
}

/**
 * The page's own TextureView, showing whichever pool player holds this page. Hidden until that
 * player has drawn a frame of its short here, so a reused view never flashes an older picture.
 */
@Composable
private fun ShortVideo(shorts: ShortsState, page: Int, modifier: Modifier) {
    val player = shorts.assigned[page]
    val latest by rememberUpdatedState(player)
    var surface by remember { mutableStateOf<Surface?>(null) }
    AndroidView(
        factory = { context ->
            TextureView(context).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) { surface = Surface(st) }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        surface?.let { s -> latest?.detach(s); s.release() }
                        surface = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                        AvSync.onFrameDrawn()
                        shorts.onFrameDrawn(this@apply, page)
                    }
                }
            }
        },
        modifier = modifier.graphicsLayer { alpha = if (latest?.firstFrame == true) 1f else 0f },
    )
    DisposableEffect(player, surface) {
        val s = surface
        if (player != null && s != null) player.attach(s)
        onDispose { if (player != null && s != null) player.detach(s) }
    }
}

@Composable
private fun ShortsProblem(message: String, onRetry: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Ink.copy(alpha = 0.8f), modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(message, color = Ink, fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier
                .pressable(onClick = onRetry)
                .background(c.primary, CircleShape)
                .padding(horizontal = 22.dp, vertical = 11.dp),
        ) { Text(stringResource(R.string.shorts_try_again), color = c.onPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
    }
}

// ── The glass bar ───────────────────────────────────────────────────────────

/**
 * The tab bar's Shorts form (Derek's mockup, 2026-10-28): it splits into ‹ and a pill of dark
 * frosted glass, both shrinking to 50 dp, while the tabs drop out (NavPill) and the buttons pop
 * in. All of it follows one [progress] (0 tabs, 1 glass), read in draw and layer lambdas only.
 *
 * The glass is One UI Launcher's recipe over the live video: the frame, sampled tiny and
 * blurred ([ShortsState.onFrameDrawn]), saturation ×1.25 and Samsung's tone curve, under a
 * 38% #252525 tint. No outline (rule 7).
 */
@Composable
fun ShortsBar(
    shorts: ShortsState,
    progress: () -> Float,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** TV: the remote's way in (Like) and back out to the short (◀ / ▲ off the bar). */
    focus: FocusRequester? = null,
    shortFocus: FocusRequester? = null,
) {
    val context = LocalContext.current
    val live by remember { derivedStateOf { progress() > 0.99f } }
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(
        modifier
            .then(
                if (shortFocus == null) Modifier
                else Modifier.leaveTo(shortFocus, listOf(FocusDirection.Left, FocusDirection.Up)),
            )
            .onGloballyPositioned {
            origin = it.positionInRoot()
            shorts.barTop = origin.y
            shorts.barBottom = origin.y + it.size.height
        },
    ) {
        val density = LocalDensity.current
        val g = remember(constraints.maxWidth, constraints.maxHeight, density) {
            GlassGeometry(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), density)
        }
        Box(Modifier.fillMaxSize().drawBehind { drawGlass(shorts, g, progress(), origin) })

        val id = shorts.current?.id
        val details = id?.let { shorts.details[it] }
        val account = id?.let { shorts.accountStates[it] }
        with(density) {
            // ‹ rides the left piece; it turns in as the bar splits.
            GlassSlot(g, g.backCenterX, BackWidth.toPx(), progress, piece = { g.left(it) }, follow = { r, x -> x - g.backCenterX + r.center.x }, appear = { p ->
                val t = ramp(p, 0.12f, 0.4f)
                Appear(alpha = t, dx = lerpF(7.dp.toPx(), 0f, decel(t)), rotation = lerpF(-25f, 0f, decel(t)))
            }, enabled = live, description = stringResource(R.string.shorts_back), onClick = onBack) {
                Icon(BackGlyph, contentDescription = null, tint = Ink, modifier = Modifier.size(22.dp).optical(Mass.back, 22.dp))
            }
            val slot = g.slotWidth
            val tool = { k: Int -> { p: Float ->
                val t = ramp(p, 0.26f + 0.07f * k, 0.6f + 0.07f * k)
                Appear(alpha = ramp(t, 0f, 0.35f), dy = lerpF(14.dp.toPx(), 0f, decel(t)), scale = 0.6f + 0.4f * Motion.Pop.transform(t))
            } }
            val onPill = { r: Rect, x: Float -> r.left + (x - g.pillLeft) * r.width / g.pw }
            GlassSlot(g, g.toolCenterX(0), slot, progress, piece = { g.right(it) }, follow = onPill, appear = tool(0), enabled = live, description = stringResource(R.string.shorts_like), focus = focus, onClick = shorts::toggleLike) {
                val liked = account?.like == LikeStatus.Like
                // Keyed so a short that arrives already liked (or loads its state) doesn't pop.
                key(id, account != null) {
                    Box(Modifier.optical(Mass.like, 22.dp)) {
                        FlourishIcon(if (liked) LikedGlyph else LikeGlyph, null, active = liked, kind = Flourish.Pop, tint = Ink, size = 22.dp)
                    }
                }
            }
            GlassSlot(g, g.toolCenterX(1), slot, progress, piece = { g.right(it) }, follow = onPill, appear = tool(1), enabled = live, description = stringResource(R.string.shorts_comments), onClick = shorts::openComments) {
                Icon(CommentGlyph, contentDescription = null, tint = Ink, modifier = Modifier.size(22.dp).optical(Mass.comment, 22.dp))
            }
            GlassSlot(g, g.toolCenterX(2), slot, progress, piece = { g.right(it) }, follow = onPill, appear = tool(2), enabled = live, description = stringResource(R.string.shorts_share), onClick = {
                val v = shorts.current ?: return@GlassSlot
                shareLink(context, "https://youtube.com/shorts/${v.id}", shorts.details[v.id]?.item?.title ?: "")
            }) {
                Icon(ShareGlyph, contentDescription = null, tint = Ink, modifier = Modifier.size(23.dp).optical(Mass.share, 23.dp))
            }
            GlassSlot(g, g.toolCenterX(3), slot, progress, piece = { g.right(it) }, follow = onPill, appear = tool(3), enabled = live, description = stringResource(R.string.shorts_channel), onClick = shorts::toggleChannelMenu) {
                // The channel as drawn (no optical nudge: Derek, 2026-10-28), its badge + / ✓.
                Box(Modifier.size(30.dp)) {
                    ChannelAvatar(details?.item?.avatar, details?.item?.channel.orEmpty(), size = 30)
                    if (Account.signedIn && account != null) {
                        val subscribed = account.subscribed == true
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 4.dp, y = 2.dp)
                                .size(15.dp)
                                .squishOn(subscribed)
                                .background(Ink, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(if (subscribed) CheckGlyph else PlusGlyph, contentDescription = null, tint = Color(0xFF141218), modifier = Modifier.size(11.dp)) }
                    }
                }
            }
            GlassSlot(g, g.toolCenterX(4), slot, progress, piece = { g.right(it) }, follow = onPill, appear = tool(4), enabled = live, description = stringResource(R.string.shorts_more), onClick = shorts::toggleOptionsMenu) {
                Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = Ink, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** A button's way in: fade, nudge, turn, pop (each one's own ramp of the progress). */
private class Appear(val alpha: Float, val dx: Float = 0f, val dy: Float = 0f, val rotation: Float = 0f, val scale: Float = 1f)

/**
 * One of the bar's buttons, [width] wide and the glass's height, centred at [centerX] where it
 * ends up; until then it rides its glass piece ([piece] at the progress, [follow] maps its x).
 */
@Composable
private fun GlassSlot(
    g: GlassGeometry,
    centerX: Float,
    width: Float,
    progress: () -> Float,
    piece: (Float) -> Rect,
    follow: (Rect, Float) -> Float,
    appear: (Float) -> Appear,
    enabled: Boolean,
    description: String,
    focus: FocusRequester? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Box(
        Modifier
            .offset { IntOffset((centerX - width / 2f).roundToInt(), (g.h - g.h2).roundToInt()) }
            .size(with(density) { width.toDp() }, with(density) { g.h2.toDp() })
            .graphicsLayer {
                val p = progress()
                val r = piece(p)
                val a = appear(p)
                translationX = follow(r, centerX) - centerX + a.dx
                translationY = r.center.y - g.centerY + a.dy
                alpha = a.alpha
                rotationZ = a.rotation
                scaleX = a.scale
                scaleY = a.scale
            }
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
            .pressable(enabled = enabled, onClick = onClick)
            .semanticsLabel(description),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun Modifier.semanticsLabel(label: String) =
    this.then(Modifier.semantics { contentDescription = label })

/** The bar's shapes along the progress, in the bar's own pixels: tab bar (0) → ‹ + pill (1). */
private class GlassGeometry(val w: Float, val h: Float, density: Density) {
    val h2: Float
    private val cw: Float
    private val backFrom: Float
    val pw: Float
    private val x0: Float
    val pillLeft: Float
    private val inset: Float

    init {
        with(density) {
            h2 = GlassHeight.toPx()
            cw = BackWidth.toPx()
            backFrom = BackFrom.toPx()
            val gap = GlassGap.toPx()
            pw = PillWidth.toPx().coerceAtMost(w - cw - gap)
            x0 = (w - (cw + gap + pw)) / 2f
            pillLeft = x0 + cw + gap
            inset = PillInset.toPx()
        }
    }

    val centerY get() = h - h2 / 2f
    val backCenterX get() = x0 + cw / 2f
    val slotWidth get() = (pw - 2 * inset) / 5f
    fun toolCenterX(k: Int) = pillLeft + inset + (k + 0.5f) * slotWidth

    fun split(p: Float) = decel(ramp(p, 0.04f, 0.66f))

    private fun height(p: Float) = lerpF(h, h2, split(p))

    fun left(p: Float): Rect {
        val s = split(p)
        val x = lerpF(0f, x0, s)
        return Rect(x, h - height(p), x + lerpF(backFrom, cw, s), h)
    }

    fun right(p: Float): Rect {
        val s = split(p)
        val x = lerpF(backFrom, pillLeft, s)
        return Rect(x, h - height(p), x + lerpF(w - backFrom, pw, s), h)
    }
}

/** Saturation ×1.25, then Samsung's blur curve (15–255 → 53.5–232), as One UI Launcher's glass. */
private val GlassTone: ColorFilter = run {
    val s = 1.25f
    val inv = 1f - s
    val r = 0.213f * inv
    val g = 0.715f * inv
    val b = 0.072f * inv
    val k = (232f - 53.5f) / (255f - 15f)
    val o = 53.5f - 15f * k
    ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                k * (r + s), k * g, k * b, 0f, o,
                k * r, k * (g + s), k * b, 0f, o,
                k * r, k * g, k * (b + s), 0f, o,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

/** The two glass pieces: the blurred frame lined up with the picture under them, then the tint. */
private fun DrawScope.drawGlass(shorts: ShortsState, g: GlassGeometry, p: Float, origin: Offset) {
    val alpha = ramp(p, 0f, 0.28f)
    if (alpha <= 0f) return
    val s = g.split(p)
    // The pages under the bar right now (two mid-swipe), each with its blurred frame.
    val under = shorts.framesUnder(origin, size)
    for (leftPiece in booleanArrayOf(true, false)) {
        val rect = if (leftPiece) g.left(p) else g.right(p)
        val outer = CornerRadius(rect.height / 2f)
        val inner = CornerRadius(rect.height / 2f * s)
        val shape = Path().apply {
            addRoundRect(
                RoundRect(
                    rect,
                    topLeft = if (leftPiece) outer else inner,
                    topRight = if (leftPiece) inner else outer,
                    bottomRight = if (leftPiece) inner else outer,
                    bottomLeft = if (leftPiece) outer else inner,
                ),
            )
        }
        drawFrost(shape, under, origin, alpha, GlassTint)
    }
}

/** Frosted glass in [shape]: the blurred frames ([under], root rects) lined up with the picture, then [tint]. */
private fun DrawScope.drawFrost(shape: Path, under: List<Pair<Rect, ImageBitmap>>, origin: Offset, alpha: Float, tint: Color) {
    clipPath(shape) {
        under.forEach { (video, frame) ->
            drawImage(
                frame,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(frame.width, frame.height),
                dstOffset = IntOffset((video.left - origin.x).roundToInt(), (video.top - origin.y).roundToInt()),
                dstSize = IntSize(video.width.roundToInt(), video.height.roundToInt()),
                alpha = alpha,
                colorFilter = GlassTone,
                filterQuality = FilterQuality.Low,
            )
        }
        drawRect(if (under.isNotEmpty()) tint else GlassTintBare, alpha = alpha)
    }
}

/** The frames of the pages reaching a box at [origin] of [size] (root pixels). */
private fun ShortsState.framesUnder(origin: Offset, size: Size) = glassFrames.mapNotNull { (page, frame) ->
    videoRects[page]?.takeIf { it.top < origin.y + size.height && it.bottom > origin.y }?.let { it to frame }
}

/** The channel card's glass: darker than the bar's, so its words read over any picture. */
private val MenuTint = Color(0xFF252525).copy(alpha = 0.62f)

/**
 * The channel button's card (Derek, 2026-10-29: "two options, one to subscribe, one to go to the
 * channel"): the same dark frosted glass as the bar, rising from the button, its right edge on
 * the pill's. The channel's name, then Subscribe / Unsubscribe and Go to channel. A tap anywhere
 * else, Back or the next short closes it. [bottom] is the glass bar's top plus a gap.
 */
@Composable
fun ShortsChannelMenu(shorts: ShortsState, bottom: Dp, onChannel: (String) -> Unit) {
    val reduced = rememberReducedMotion()
    val open = shorts.channelMenu
    val shown by animateFloatAsState(
        if (open) 1f else 0f,
        if (reduced) tween(0) else if (open) androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 700f) else tween(140),
        label = "channelMenu",
    )
    if (!open && shown <= 0f) return
    val id = shorts.current?.id
    val details = id?.let { shorts.details[it] }
    val account = id?.let { shorts.accountStates[it] }
    val subscribed = account?.subscribed == true
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Outside the card: any touch only closes it (the short underneath doesn't see it). A layer
        // BEHIND the card, not around it: around it, it saw the card's own taps first and closed
        // the card on touch-down, so Subscribe / Go to channel never got their tap (Derek, 2026-10-29).
        if (open) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        shorts.activeMenu = null
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
            )
        }
        // Right edge aligned with the pill's.
        val slot = minOf(maxWidth - 32.dp, NavWidth)
        val group = BackWidth + GlassGap + minOf(PillWidth, slot - BackWidth - GlassGap)
        val end = (maxWidth - group) / 2
        var origin by remember { mutableStateOf(Offset.Zero) }
        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = end, bottom = bottom)
                .width(MenuWidth)
                .onGloballyPositioned { origin = it.positionInRoot() }
                .graphicsLayer {
                    alpha = shown.coerceIn(0f, 1f)
                    val k = 0.82f + 0.18f * shown
                    scaleX = k
                    scaleY = k
                    // Grows out of the channel button (slot 3 of 5).
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.70f, 1.15f)
                }
                .drawBehind {
                    val r = with(density) { 24.dp.toPx() }
                    val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r))) }
                    drawFrost(shape, shorts.framesUnder(origin, size), origin, 1f, MenuTint)
                }
                // The whole card is the card's: a touch between its rows doesn't reach the layer behind.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .padding(vertical = 8.dp),
        ) {
            Text(
                details?.item?.channel.orEmpty(),
                color = Ink.copy(alpha = 0.7f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 4.dp),
            )
            // Subscribed: the bell key sits at the row's end (as on the player's Subscribe button).
            val channelId = account?.channelId
            val toggleBell = rememberBellToggle(shorts.onMessage)
            MenuRow(
                icon = if (subscribed) Icons.Rounded.PersonRemove else Icons.Rounded.PersonAdd,
                label = stringResource(if (subscribed) R.string.shorts_unsubscribe else R.string.shorts_subscribe),
                enabled = open,
                trailing = if (subscribed && channelId != null) {
                    {
                        val bell = Bells.isOn(channelId)
                        Box(
                            Modifier
                                .squishOn(bell)
                                .size(38.dp)
                                .pressable(enabled = open) {
                                    toggleBell(BellChannel(channelId, details?.item?.channel?.ifBlank { null }, details?.item?.avatar))
                                }
                                .clip(CircleShape)
                                .background(if (bell) Ink else Ink.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            FlourishIcon(
                                if (bell) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                stringResource(if (bell) R.string.shorts_bell_on else R.string.shorts_bell_off),
                                active = bell, kind = Flourish.Ring, tint = if (bell) Color(0xFF1A1A1A) else Ink, size = 20.dp,
                            )
                        }
                    }
                } else null,
            ) {
                shorts.toggleSubscribe()
                shorts.activeMenu = null
            }
            MenuRow(icon = Icons.Rounded.AccountCircle, label = stringResource(R.string.shorts_go_to_channel), enabled = open) {
                shorts.activeMenu = null
                details?.item?.channelUrl?.let(onChannel) ?: shorts.onMessage(str(R.string.shorts_channel_unavailable))
            }
        }
    }
}

/**
 * The ⋮ button's frosted-glass card (GitHub #105): Description, Quality, and Captions, matching
 * [ShortsChannelMenu]'s frosted surface and rising from the pill's right end.
 */
@Composable
fun ShortsOptionsMenu(shorts: ShortsState, bottom: Dp) {
    val reduced = rememberReducedMotion()
    val open = shorts.optionsMenu
    val shown by animateFloatAsState(
        if (open) 1f else 0f,
        if (reduced) tween(0) else if (open) androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 700f) else tween(140),
        label = "optionsMenu",
    )
    if (!open && shown <= 0f) return
    val density = LocalDensity.current
    val cap = shorts.captions
    val captionsNote = when {
        cap.tracks.isEmpty() -> stringResource(R.string.shorts_captions_unavailable)
        cap.on -> cap.choice?.label.orEmpty()
        else -> stringResource(R.string.video_captions_off)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (open) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        shorts.activeMenu = null
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
            )
        }
        val slot = minOf(maxWidth - 32.dp, NavWidth)
        val group = BackWidth + GlassGap + minOf(PillWidth, slot - BackWidth - GlassGap)
        val end = (maxWidth - group) / 2
        var origin by remember { mutableStateOf(Offset.Zero) }
        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = end, bottom = bottom)
                .width(OptionsMenuWidth)
                .onGloballyPositioned { origin = it.positionInRoot() }
                .graphicsLayer {
                    alpha = shown.coerceIn(0f, 1f)
                    val k = 0.82f + 0.18f * shown
                    scaleX = k
                    scaleY = k
                    transformOrigin = TransformOrigin(0.90f, 1.15f)
                }
                .drawBehind {
                    val r = with(density) { 24.dp.toPx() }
                    val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r))) }
                    drawFrost(shape, shorts.framesUnder(origin, size), origin, 1f, MenuTint)
                }
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .padding(vertical = 8.dp),
        ) {
            MenuRow(
                icon = Icons.Rounded.Description,
                label = stringResource(R.string.shorts_description),
                enabled = open,
            ) { shorts.openDescription() }
            MenuRow(
                icon = Icons.Rounded.Tune,
                label = stringResource(R.string.video_quality),
                enabled = open,
                trailing = {
                    Text(
                        shorts.currentQualitySummary(),
                        color = Ink.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                },
            ) { shorts.openQualitySheet() }
            MenuRow(
                icon = Icons.Rounded.ClosedCaption,
                label = stringResource(R.string.video_captions),
                enabled = open,
                trailing = {
                    Text(
                        captionsNote,
                        color = Ink.copy(alpha = if (cap.on) 0.95f else 0.65f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                },
            ) { shorts.openCaptionsSheet() }
        }
    }
}

private val OptionsMenuWidth = 252.dp

/**
 * Draggable description panel for Shorts (GitHub #105), reusing [PlayerPanel] like [CommentsPanel]:
 * full title, likes / views / upload date, tappable channel row, and clickable description links.
 */
@Composable
private fun ShortsDescriptionPanel(
    shorts: ShortsState,
    partialTop: Dp,
    onClose: () -> Unit,
    onChannel: (String) -> Unit,
    onOpenVideo: (VideoItem, Long?) -> Unit,
    onSearch: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val id = shorts.current?.id
    val details = id?.let { shorts.details[it] }
    val loading = id != null && shorts.detailsLoadingFor == id
    val onLink: (String) -> Unit = remember(id, context, onChannel, onOpenVideo, onSearch) {
        { url ->
            when (val target = linkTarget(url, id)) {
                is LinkTarget.Seek -> { onClose(); shorts.seekTo(target.ms) }
                is LinkTarget.Video -> {
                    onClose()
                    onOpenVideo(
                        VideoItem(
                            id = target.id, title = "", channel = "", channelUrl = null,
                            thumbnail = "https://i.ytimg.com/vi/${target.id}/hqdefault.jpg", avatar = null,
                            durationSec = 0, views = -1, uploaded = null,
                        ),
                        linkStartMs(url),
                    )
                }
                is LinkTarget.Channel -> { onClose(); onChannel(target.url) }
                is LinkTarget.Search -> { onClose(); onSearch(target.query) }
                is LinkTarget.Web -> try {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(target.url))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } catch (_: android.content.ActivityNotFoundException) {
                    shorts.onMessage(str(R.string.settings_no_app))
                }
            }
        }
    }
    PlayerPanel(
        partialTop = partialTop,
        onClose = onClose,
        closeLabel = stringResource(R.string.shorts_description_close),
        title = {
            Text(
                stringResource(R.string.shorts_description),
                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
    ) { listModifier ->
        Column(listModifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (details != null) {
                if (details.item.title.isNotBlank()) {
                    Text(details.item.title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 23.sp)
                    Spacer(Modifier.height(10.dp))
                }
                val stats = listOfNotNull(
                    details.likes.takeIf { it > 0 }?.let { plural(R.plurals.player_likes, compactQuantity(it), formatCount(it)) },
                    details.item.views.takeIf { it >= 0 }?.let { viewsLine(it) },
                    details.item.uploaded?.takeIf { it.isNotBlank() },
                ).joinDots()
                if (stats.isNotEmpty()) {
                    Text(stats, color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(14.dp))
                }
                if (details.item.channel.isNotBlank()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.surfaceContainer)
                            .pressable(pressedScale = 0.98f) {
                                details.item.channelUrl?.let { url -> onClose(); onChannel(url) }
                                    ?: shorts.onMessage(str(R.string.shorts_channel_unavailable))
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelAvatar(details.item.avatar, details.item.channel, size = 34)
                        Spacer(Modifier.width(12.dp))
                        Text(details.item.channel, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(16.dp))
                }
                when {
                    details.description.text.isNotBlank() -> LinkedText(
                        details.description,
                        onLink = onLink,
                        color = c.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                    loading -> Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), Alignment.Center) {
                        CircularProgressIndicator(color = c.primary, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                    }
                    else -> Text(stringResource(R.string.shorts_no_description), color = c.onSurfaceVariant, fontSize = 14.sp)
                }
            } else {
                Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), Alignment.Center) {
                    CircularProgressIndicator(color = c.primary, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** Quality picker sheet for Shorts (GitHub #105), reusing [QualityRow] and [qualityTag]. */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortsQualitySheet(shorts: ShortsState, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val id = shorts.current?.id ?: return
    val details = shorts.details[id]
    val chosen = shorts.qualityHeight
    val playingNow = (shorts.decodedHeights[id]?.let { "${it}p" } ?: details?.quality)
        ?.let { " · " + stringResource(R.string.video_quality_auto_playing, it) }
        .orEmpty()
    val loading = shorts.detailsLoadingFor == id && details?.qualities.isNullOrEmpty()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.video_quality),
                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            QualityRow(
                stringResource(R.string.video_quality_auto),
                stringResource(R.string.shorts_quality_auto_best) + playingNow,
                chosen == null,
            ) { shorts.setQuality(null); onDismiss() }
            if (loading) {
                Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), Alignment.Center) {
                    CircularProgressIndicator(color = c.primary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                }
            } else {
                details?.qualities.orEmpty().forEach { h ->
                    QualityRow("${h}p", qualityTag(h), chosen == h) { shorts.setQuality(h); onDismiss() }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Captions picker sheet for Shorts (GitHub #105), delegating to the shared [CaptionsSheet]. */
@Composable
fun ShortsCaptionsSheet(shorts: ShortsState, onDismiss: () -> Unit) {
    CaptionsSheet(cap = shorts.captions, onDismiss = onDismiss, onTranscript = null)
}

private val MenuWidth = 228.dp

@Composable
private fun MenuRow(icon: ImageVector, label: String, enabled: Boolean, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier
            .fillMaxWidth()
            .pressable(enabled = enabled, pressedScale = 0.97f, onClick = onClick)
            // A trailing key keeps the row its usual height.
            .padding(start = 18.dp, end = if (trailing != null) 10.dp else 18.dp, top = if (trailing != null) 4.dp else 12.dp, bottom = if (trailing != null) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

// ── Glyphs ── (the mockup's own paths, so the bar matches it exactly)

private fun glyph(name: String, vararg paths: String, stroke: Float = 0f): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            if (stroke > 0f) addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = stroke, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            else addPath(addPathNodes(d), fill = SolidColor(Color.Black))
        }
    }.build()

private val BackGlyph = glyph("ShortsBack", "M15 4.5 7.5 12l7.5 7.5", stroke = 2.8f)
private val LikeGlyph = glyph(
    "ShortsLike",
    "M9 21h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.58 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2zM9 9l4.34-4.34L12 10h9v2l-3 7H9V9zM1 9h4v12H1z",
)
private val LikedGlyph = glyph(
    "ShortsLiked",
    "M1 21h4V9H1v12zm22-11c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.59 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2z",
)
private val CommentGlyph = glyph(
    "ShortsComment",
    "M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 14H6l-2 2V4h16v12z",
    "M8 9h8a1 1 0 0 1 0 2H8a1 1 0 0 1 0-2z",
)
private val ShareGlyph = glyph(
    "ShortsShare",
    "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z",
)
private val PlusGlyph = glyph("ShortsPlus", "M12 5.5v13M5.5 12h13", stroke = 3.2f)
private val CheckGlyph = glyph("ShortsCheck", "M5 12.6l4.6 4.6L19.2 7.4", stroke = 2.6f)

/**
 * Where each glyph's weight sits in its 24-unit box (centroid of its filled silhouette, measured
 * at 480 px). Centring that point instead of the box is what makes them look centred (Derek,
 * 2026-10-28); the comment bubble goes only halfway (his call). The open ‹ is read as the
 * triangle it outlines, so it uses that triangle's centroid (tip 6.1, ends 16.4 with the round
 * caps); its stroke's own centroid left it looking shifted right (Derek, 2026-10-29).
 */
private object Mass {
    val back = Offset(12.97f, 11.97f)
    val like = Offset(11.64f, 13.42f)
    val comment = Offset(11.74f, 11.12f)
    val share = Offset(13.38f, 11.9f)
}

/** Shifts a glyph drawn [size] big so its [mass] point lands where its box centre was. */
private fun Modifier.optical(mass: Offset, size: Dp) =
    this.then(Modifier.offset(x = size * ((12f - mass.x) / 24f), y = size * ((12f - mass.y) / 24f)))
