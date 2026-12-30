package com.decio.skipii

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import java.lang.ref.WeakReference
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    /** Android 8 (no BiometricPrompt): the phone's own screen-lock page for a locked person (PersonLock). */
    private var credentialPassed: (() -> Unit)? = null
    private var credentialFailed: (() -> Unit)? = null
    private val credentialPage = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) credentialPassed?.invoke() else credentialFailed?.invoke()
        credentialPassed = null
        credentialFailed = null
    }

    fun confirmCredential(title: String, onFail: () -> Unit, onPass: () -> Unit) {
        @Suppress("DEPRECATION")
        val intent = getSystemService(android.app.KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, null)
        if (intent == null) { onPass(); return }
        credentialPassed = onPass
        credentialFailed = onFail
        credentialPage.launch(intent)
    }

    /** Below Android 13 the picked language is applied per window (AppLanguage). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 13+ rebuilds the window after a change in Settings › Apps › Skipii › Language too.
        AppLanguage.refresh()
        // One window at a time (one player, one video texture): a newer one closes the one before.
        // That's a bubble opened while the app is open, or the app opened from Home while it sits
        // in a bubble (the bubble then goes away). Its task goes too, so Recents keeps no stale card;
        // PlaybackService.onTaskRemoved sees this window still open and plays on.
        current?.get()?.takeIf { it !== this && !it.isFinishing }?.finishAndRemoveTask()
        current = WeakReference(this)
        enableEdgeToEdge()
        // The media notification (and its lock-screen controls) needs this on Android 13+.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        NewVideos.takeVideo(intent)?.let { NewVideos.opening = it }
        LiveControls.takeOpen(intent)
        WidgetUpdater.takePlay(intent)
        takeDownloadsIntent(intent)
        // Not when the window is rebuilt (the link was already handled; take() clears it anyway).
        if (savedInstanceState == null) IncomingLinks.take(intent)
        setContent {
            WindowShapedConfiguration(this) {
                SkipiiTheme {
                    Box(Modifier.fillMaxSize()) {
                        // Everything a person's window holds (pages, feeds, the player's state) starts over on a switch.
                        androidx.compose.runtime.key(People.generation) { SkipiiApp() }
                        PeopleLayer(this@MainActivity)
                    }
                }
            }
        }
        // Android 7–8.1 hand focus straight to the first focusable view when one lets go of it (Android 9
        // stopped that). That was the Compose view, which put it back on the search field: the keyboard came
        // straight back up after Search / Back. The page's frame takes it instead. Not on TV, where the
        // remote needs the Compose view focused.
        if (android.os.Build.VERSION.SDK_INT < 28 && !isTv()) {
            findViewById<android.view.ViewGroup>(android.R.id.content).apply {
                isFocusableInTouchMode = true
                descendantFocusability = android.view.ViewGroup.FOCUS_BEFORE_DESCENDANTS
            }
        }
    }

    /** A new-video notification tapped while this window is open (singleTop). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        NewVideos.takeVideo(intent)?.let { NewVideos.opening = it }
        LiveControls.takeOpen(intent)
        WidgetUpdater.takePlay(intent)
        takeDownloadsIntent(intent)
        IncomingLinks.take(intent)
    }

    /** The download notification's tap opens the Downloads page. */
    private fun takeDownloadsIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(DownloadWorker.EXTRA_OPEN_DOWNLOADS, false) == true) {
            intent.removeExtra(DownloadWorker.EXTRA_OPEN_DOWNLOADS)
            OpenDownloads.requested = true
        }
        if (intent?.getBooleanExtra(WidgetUpdater.EXTRA_OPEN_SEARCH, false) == true) {
            intent.removeExtra(WidgetUpdater.EXTRA_OPEN_SEARCH)
            OpenDownloads.search = true
        }
    }

    override fun onStart() {
        super.onStart()
        AppUpdate.checkIfDue()
    }

    override fun onResume() {
        super.onResume()
        AppUpdate.onWindowResumed(this)
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    companion object {
        private var current: WeakReference<MainActivity>? = null

        /** The task of the app's open window; null when there's none (closed, or on its way out). */
        fun openTaskId(): Int? = current?.get()?.takeUnless { it.isFinishing || it.isDestroyed }?.taskId
    }
}

enum class Tab(
    @StringRes val labelRes: Int, val icon: ImageVector, val selectedIcon: ImageVector,
    /** Shown in the tab bar's selected pill when the full label doesn't fit (NavPill). */
    @StringRes val shortLabelRes: Int? = null,
) {
    Home(R.string.app_tab_home, Icons.Outlined.Home, Icons.Rounded.Home),
    Subscriptions(R.string.app_tab_subscriptions, Icons.Outlined.Subscriptions, Icons.Rounded.Subscriptions, R.string.app_tab_subscriptions_short),
    Shorts(R.string.app_tab_shorts, Icons.Outlined.SlowMotionVideo, Icons.Rounded.SlowMotionVideo),
    Search(R.string.app_tab_search, Icons.Rounded.Search, Icons.Rounded.Search),
    Library(R.string.app_tab_library, Icons.Outlined.VideoLibrary, Icons.Rounded.VideoLibrary);

    /** The label in the app's current language (resolved on each read, never kept). */
    val label: String get() = str(labelRes)
}

// The mini-player floats 8 dp above the nav pill (NavBar.kt), capped at 368 dp, centered.
private val MiniWidth = 368.dp
private val MiniGap = 8.dp

@Composable
fun SkipiiApp() {
    val c = MaterialTheme.colorScheme
    val player = rememberPlayerState()
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext
    val lib = remember { LibraryData(scope, appContext) }
    val search = remember { SearchState(scope) { lib.channels } }
    LaunchedEffect(Account.signedIn) { if (Account.signedIn) lib.warmUp() }
    var signingIn by remember { mutableStateOf(false) }
    // A guest stays signed out (People.kt): its way to an account is leaving the guest.
    val signIn = { if (People.isGuest) player.actionMessage = str(R.string.people_guest_no_sign_in) else signingIn = true }
    // Asked for from outside this person's window (PeopleUi: the hold card, a person just added with Google).
    LaunchedEffect(Unit) { if (PeopleUi.signInNext) { PeopleUi.signInNext = false; signIn() } }
    // Settings (Settings.kt): a page over the app, from the header avatar. Saveable: picking a language rebuilds the window.
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var openPlaylist by remember { mutableStateOf<PlaylistRef?>(null) }
    var openHistory by rememberSaveable { mutableStateOf(false) }
    // Library › Downloads (0.6.0): a page over the tabs, like History.
    var openDownloads by rememberSaveable { mutableStateOf(false) }
    // Settings opened on a category (Downloads' gear); null = its front page.
    var settingsStart by remember { mutableStateOf<SettingsPage?>(null) }
    // The hold card's Settings / Manage (PeopleUi), drawn over this window.
    LaunchedEffect(PeopleUi.openSettings, PeopleUi.openPeople) {
        if (!PeopleUi.openSettings && !PeopleUi.openPeople) return@LaunchedEffect
        settingsStart = if (PeopleUi.openPeople) SettingsPage.Account else null
        PeopleUi.openSettings = false
        PeopleUi.openPeople = false
        settingsOpen = true
    }
    var openChannel by rememberSaveable { mutableStateOf<String?>(null) }
    // Kept after closing so the page can slide out with its content.
    var channelState by remember { mutableStateOf(openChannel?.let { ChannelState(it, scope) }) }
    val playlistFeed = remember(openPlaylist?.id) { openPlaylist?.let { lib.playlistFeed(it.id) } }
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    // Shorts: its own feed and players; ‹ (and Back) return to the tab it was opened from.
    // One per process (SkipiiApplication), so its bank keeps filling with no window open.
    val shorts = (LocalContext.current.applicationContext as SkipiiApplication).shorts
    // A window rebuilt for a new screen (a fold the manifest's configChanges don't cover) carries on
    // with the same short: leave() would move past it.
    val host = LocalContext.current as Activity
    // Big screens (Adaptive.kt): the rail, grids and the two-pane player once the window is wide.
    val windowLayout = rememberWindowLayout(host)
    val wide = windowLayout.wide
    // A TV (Tv.kt): the remote drives everything, and the open player is always TvPlayer, across the screen.
    val tv = windowLayout.tv
    DisposableEffect(shorts) { onDispose { if (!host.isChangingConfigurations) shorts.leave() } }
    var shortsFrom by rememberSaveable { mutableStateOf(Tab.Home) }
    // A short tapped on a channel page plays in Shorts among that channel's shorts; ‹ / Back return to
    // that page. [shortsListOnTab]: it was opened from Shorts itself (the channel page over a short).
    var shortsBackTo by rememberSaveable { mutableStateOf<String?>(null) }
    var shortsListOnTab by rememberSaveable { mutableStateOf(false) }
    // A playlist opened from a channel page goes over it (else the channel goes over the playlist).
    var playlistOverChannel by remember { mutableStateOf(false) }
    // A new-video notification's tap: that video opens in the player (leaving Shorts, as a channel page's video does).
    LaunchedEffect(NewVideos.opening) {
        val video = NewVideos.opening ?: return@LaunchedEffect
        // Someone else's bell (People.kt): switch to them first; their window opens the video.
        val forPerson = NewVideos.openingFor?.let(People::person)
        if (forPerson != null && forPerson.id != People.activeId) {
            PeopleUi.request(host, forPerson, onFail = { NewVideos.opening = null; NewVideos.openingFor = null })
            return@LaunchedEffect
        }
        NewVideos.opening = null
        NewVideos.openingFor = null
        settingsOpen = false
        if (tab == Tab.Shorts) tab = shortsFrom
        player.open(video)
    }
    // The live activity's tap (LiveActivity.kt): the player opens on what's playing, once the controller has it back.
    LaunchedEffect(LiveControls.openPlayer, player.current) {
        if (!LiveControls.openPlayer) return@LaunchedEffect
        val video = player.current ?: return@LaunchedEffect
        LiveControls.openPlayer = false
        settingsOpen = false
        if (tab == Tab.Shorts) tab = shortsFrom
        player.open(video)
        // The widget's play button with nothing running: the restored video plays too (open() leaves it paused).
        if (WidgetUpdater.playOnOpen) { WidgetUpdater.playOnOpen = false; if (!player.isPlaying) player.togglePlay() }
    }
    LaunchedEffect(OpenDownloads.search) {
        if (!OpenDownloads.search) return@LaunchedEffect
        OpenDownloads.search = false
        settingsOpen = false
        player.expanded = false
        openPlaylist = null; openHistory = false; openDownloads = false; openChannel = null
        tab = Tab.Search
        search.focusField++
    }
    // Downloads on top, from anywhere: whatever page sat over the tabs closes (Downloads is drawn under the
    // playlist / channel / history pages, so it would open hidden behind them).
    fun showDownloads() {
        settingsOpen = false
        settingsStart = null
        player.expanded = false
        openPlaylist = null; openHistory = false; openChannel = null
        if (tab == Tab.Shorts) tab = shortsFrom
        openDownloads = true
    }
    LaunchedEffect(OpenDownloads.requested) {
        if (!OpenDownloads.requested) return@LaunchedEffect
        OpenDownloads.requested = false
        showDownloads()
    }
    // Bumped when the already-selected tab is tapped; that tab's list scrolls to the top.
    val scrollToTop = remember { mutableStateMapOf<Tab, Int>() }
    val reduced = rememberReducedMotion()
    val morph = remember { PlayerMorph(scope) { expanded -> player.expanded = expanded } }
    // Folding or unfolding never sends the open video back to the mini-player: if the window is
    // rebuilt (the service plays on), the player opens again at once, without the morph, as soon
    // as the controller has the video back.
    var savedExpanded by rememberSaveable { mutableStateOf(false) }
    var reopening by remember { mutableStateOf(savedExpanded) }
    LaunchedEffect(player.controller) {
        if (player.controller == null || !reopening) return@LaunchedEffect
        if (player.current != null) { morph.progress.snapTo(1f); player.expanded = true }
        reopening = false
    }
    LaunchedEffect(player.expanded) { if (!reopening) savedExpanded = player.expanded }

    // The screen stays on while a video plays (full player, mini-player or fullscreen);
    // paused, the normal timeout applies again. Only affects the visible window.
    val rootView = LocalView.current
    DisposableEffect(player.isPlaying, shorts.playing) {
        rootView.keepScreenOn = player.isPlaying || shorts.playing
        onDispose { rootView.keepScreenOn = false }
    }

    // Opening the player drops any text focus (the search box behind it), so the keyboard
    // can't come back over the video.
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(player.expanded) {
        if (player.expanded) { focusManager.clearFocus(force = true); keyboard?.hide() }
    }

    // Off screen (app in background, screen locked): audio only.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        // Screen turned off while the window (including a PiP window) is still STARTED: pause right away
        // when background play is off, even on ROMs that delay or skip ON_STOP for PiP on lock (#114).
        var screenOffRegistered = false
        val screenOff = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF && BackgroundPlay.shouldPauseOffScreen()) {
                    player.pause()
                }
            }
        }
        fun unregisterScreenOff() {
            if (!screenOffRegistered) return
            runCatching { host.unregisterReceiver(screenOff) }
            screenOffRegistered = false
        }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                // Not for a window being rebuilt (fold / unfold): the video track would go off and back on.
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    unregisterScreenOff()
                    if (!host.isChangingConfigurations) {
                        // Background play off (#68, #114): leaving the screen pauses, unless audio only asks
                        // for sound off screen. While PiP is visible the activity stays STARTED (ON_STOP never
                        // fires); if ON_STOP fires while in PiP, the screen was locked or PiP was dismissed,
                        // so playback must pause too.
                        if (BackgroundPlay.shouldPauseOffScreen()) player.pause()
                        player.setBackground(true); shorts.setForeground(false); LiveControls.setOnScreen(false)
                        // The widgets take over from the app: fresh at once, then their 15 s refresh.
                        WidgetUpdater.appOnScreen = false; WidgetUpdater.update(host)
                    }
                }
                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                    if (!screenOffRegistered) {
                        ContextCompat.registerReceiver(
                            host,
                            screenOff,
                            IntentFilter(Intent.ACTION_SCREEN_OFF),
                            ContextCompat.RECEIVER_NOT_EXPORTED,
                        )
                        screenOffRegistered = true
                    }
                    player.setBackground(false); shorts.setForeground(true); LiveControls.setOnScreen(true); WidgetUpdater.appOnScreen = true
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            unregisterScreenOff()
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // As in Castii: at least 8 dp off the bottom, and extra clearance above a three-button bar.
    val stackBottom = navBottom.coerceAtLeast(8.dp) +
        if (WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding() > 0.dp) 10.dp else 0.dp
    var resumeFor by remember { mutableStateOf<VideoItem?>(null) }
    var optionsFor by remember { mutableStateOf<VideoItem?>(null) }
    // Long-pressed in a playlist of the account's: the sheet also offers "Remove from …" (#65).
    var optionsPlaylist by remember { mutableStateOf<PlaylistRef?>(null) }
    // On Shorts the app's video waits, paused, out of sight (no mini-player).
    val hasMini = player.current != null && tab != Tab.Shorts
    // Lists scroll fully clear of the floating nav (and mini-player when present). A wide window
    // has the rail instead of the nav; only the mini-player card (bottom right) needs clearing.
    val contentPadding = if (wide) PaddingValues(bottom = stackBottom + (if (hasMini) MiniHeight + MiniGap else 0.dp) + 16.dp)
    else PaddingValues(
        bottom = stackBottom + NavHeight + (if (hasMini) MiniHeight + MiniGap else 0.dp) + 16.dp,
    )
    // On a wide window the pages start right of the rail (none on Shorts: a short takes the whole height).
    val railStart = WindowInsets.safeDrawing.only(WindowInsetsSides.Start).asPaddingValues().calculateStartPadding(LayoutDirection.Ltr)
    val showRail = wide && tab != Tab.Shorts
    val pagesStart = if (showRail) RailWidth + railStart else 0.dp

    // Fullscreen is whenever the open player is shown in landscape (rotation or button).
    val activity = LocalContext.current as Activity
    val orientation = rememberOrientationController(activity as ComponentActivity)
    val playerOpen = player.current != null && player.expanded
    // In split screen this is the pane's shape, not the phone's. On a near-square screen it's how the
    // screen is turned: its window's shape says nothing there. A Z Flip's cover screen (720 × 748) never
    // turns, but its window came out wider than tall, so the open player was always fullscreen and the
    // exit button (asking for portrait) couldn't undo it (Z Flip 6 user, 2026-11-04).
    val config = LocalConfiguration.current
    val windowLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val landscape = remember(windowLandscape, config.screenWidthDp, config.screenHeightDp, config.densityDpi, orientation.multiWindow) {
        if (!orientation.multiWindow && activity.onSquareScreen()) activity.turnedSideways() else windowLandscape
    }
    // Audio only has no picture to go fullscreen with: the open player stays portrait.
    orientation.Bind(playerOpen && !AudioOnly.enabled && !player.audioOnlyDownload, landscape)
    val pip = remember(activity) { PipController(activity) }
    // Closing the picture-in-picture window pauses (expanding it just comes back).
    pip.Bind(onClosed = { player.pause() })
    // Leaving the app mid-video floats it (Settings › Playback, off unless turned on; #42).
    pip.AutoEnter(
        wanted = AutoPip.on && player.isPlaying && player.current != null && !AudioOnly.enabled && !player.audioOnlyDownload,
        videoAspect = player.videoAspect,
        playing = player.isPlaying || player.playWhenReady,
        canPrevious = player.canSkipPrevious,
        canNext = player.canSkipNext,
    )
    // The PiP window can be any shape: hold whatever was showing when it opened.
    val fullscreenBeforePip = remember { mutableStateOf(false) }
    // Tabletop (an open foldable stood half open, Tabletop.kt): the open player is the video on the top
    // half and the black deck on the bottom half, in place of the page and of fullscreen.
    val tabletop = windowLayout.tabletopY != null && playerOpen && !pip.active
    val showFullscreen = !tabletop && !tv && if (pip.active) fullscreenBeforePip.value else orientation.showsFullscreen(playerOpen && !player.audioOnlyDownload, landscape)
    SideEffect { if (!pip.active) fullscreenBeforePip.value = showFullscreen }
    LaunchedEffect(showFullscreen) { player.fullscreen = showFullscreen }
    SystemBarsHidden(showFullscreen || tabletop || (tv && playerOpen))
    // A vertical video's fullscreen stays upright, and every video's on a near-square phone (Fullscreen.kt).
    fun toggleFullscreen() = if (showFullscreen) orientation.exitFullscreen() else orientation.enterFullscreen(vertical = player.videoAspect < 1f)

    fun showChannel(url: String) {
        // From the player: minimize it so the channel page is visible.
        player.expanded = false
        if (channelState?.url != url) channelState = ChannelState(url, scope)
        playlistOverChannel = false
        openChannel = url
    }

    /** A channel's short tapped: Shorts plays the channel's list from it, the page waits for ‹ / Back. */
    fun openShorts(list: ShortsList) {
        shortsBackTo = openChannel
        shortsListOnTab = tab == Tab.Shorts
        openChannel = null
        shorts.openList(list)
        if (tab != Tab.Shorts) { shortsFrom = tab; tab = Tab.Shorts }
    }

    // A YouTube link from another app (IncomingLinks, GitHub #59): routed like a description link.
    LaunchedEffect(IncomingLinks.pending) {
        val url = IncomingLinks.pending ?: return@LaunchedEffect
        IncomingLinks.pending = null
        settingsOpen = false
        val playlistId = linkPlaylistId(url)
        if (playlistId != null) {
            player.expanded = false
            if (tab == Tab.Shorts) tab = shortsFrom
            openHistory = false
            openChannel = null
            playlistOverChannel = false
            openPlaylist = PlaylistRef(playlistId, str(R.string.app_link_playlist), null, null)
            return@LaunchedEffect
        }
        when (val target = linkTarget(url, player.current?.id)) {
            is LinkTarget.Seek -> { player.seekTo(target.ms); player.current?.let { player.open(it) } }
            is LinkTarget.Video -> {
                if (tab == Tab.Shorts) tab = shortsFrom
                player.open(
                    VideoItem(
                        id = target.id, title = "", channel = "", channelUrl = null,
                        thumbnail = "https://i.ytimg.com/vi/${target.id}/hqdefault.jpg", avatar = null,
                        durationSec = 0, views = -1, uploaded = null,
                    ),
                    startAtMs = linkStartMs(url),
                )
            }
            is LinkTarget.Channel -> { if (tab == Tab.Shorts) tab = shortsFrom; showChannel(target.url) }
            is LinkTarget.Search -> {
                player.expanded = false
                search.submit(target.query)
                openHistory = false; openDownloads = false; openPlaylist = null; openChannel = null; tab = Tab.Search
            }
            // Never handed back to ACTION_VIEW: with Skipii as YouTube's default it would come straight back here.
            is LinkTarget.Web -> player.actionMessage = str(R.string.app_link_unsupported)
        }
    }

    /** ‹ / Back on Shorts: to the tab it was opened from, or back to the channel page a short came from. */
    fun leaveShorts() {
        val back = shortsBackTo
        shortsBackTo = null
        when {
            back == null -> tab = shortsFrom
            // From another tab: leave() puts the feed back; the channel page shows over that tab again.
            !shortsListOnTab -> { tab = shortsFrom; showChannel(back) }
            // From the channel page over a short: the page covers the feed's short again (paused first).
            else -> { showChannel(back); shorts.cover(true); shorts.closeList() }
        }
    }

    // Shorts on a TV: the short and its glass bar's Like, so the remote can go between them.
    val shortFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val shortsBarFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var tvPlayerWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(tv && playerOpen) {
        if (tv && playerOpen) tvPlayerWasOpen = true
        // Closing it puts the remote back on the card that opened the video (if it's still there).
        else if (tvPlayerWasOpen) { tvPlayerWasOpen = false; TvFocusMemory.opener?.focusWhenReady() }
    }
    BackHandler(enabled = player.expanded) { player.expanded = false }
    BackHandler(enabled = !player.expanded && tab != Tab.Home && openPlaylist == null && !openHistory && !openDownloads) { if (tab == Tab.Shorts) leaveShorts() else tab = Tab.Home }
    BackHandler(enabled = !player.expanded && openHistory) { openHistory = false }
    BackHandler(enabled = !player.expanded && openDownloads && openPlaylist == null) { openDownloads = false }
    BackHandler(enabled = !player.expanded && openPlaylist != null) { openPlaylist = null }
    BackHandler(enabled = signingIn) { signingIn = false }
    BackHandler(enabled = !player.expanded && openChannel != null && !(playlistOverChannel && openPlaylist != null)) { openChannel = null }
    BackHandler(enabled = tab == Tab.Shorts && shorts.activePanel != null) { shorts.activePanel = null }
    // Registered last so it wins: in fullscreen, Back returns to the portrait player first.
    BackHandler(enabled = showFullscreen) { orientation.exitFullscreen() }

    // The open player's bar (PlayerBar.kt): its tools card / quality list close on Back, on a
    // tap anywhere else, and whenever the player stops being the open portrait page.
    val playerBar = remember { PlayerBarState(scope) }
    BackHandler(enabled = playerBar.isOpen && playerOpen && !showFullscreen) { playerBar.closeAll() }
    LaunchedEffect(playerOpen, showFullscreen, player.sheet) {
        if (!playerOpen || showFullscreen || player.sheet != null) playerBar.closeAll()
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    // 1 while Settings is open: the tab bar and mini-player sink out of sight, as Moodii's bar does under a page.
    val settingsAway by animateFloatAsState(if (settingsOpen) 1f else 0f, if (reduced) snap() else MoodiiSpatial(), label = "settingsAway")

    // Shorts (Shorts.kt) play on their own players: the app's video pauses on the way in and
    // carries on, from the same spot in the mini-player, on the way out (Derek, 2026-10-28).
    // One progress turns the tab bar into the glass bar: 620 ms in, 460 ms out, both moving at once.
    val shortsMorph = remember { androidx.compose.animation.core.Animatable(if (tab == Tab.Shorts) 1f else 0f) }
    var resumeMain by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tab) {
        if (tab == Tab.Shorts) {
            resumeMain = resumeMain || player.isPlaying
            player.controller?.pause()
            player.setVideoAside(true)
            shorts.enter()
        } else if (shorts.active) {
            shortsBackTo = null
            shorts.leave()
            player.setVideoAside(false)
            if (resumeMain) player.controller?.play()
            resumeMain = false
        }
    }
    // Shorts turned off (account sheet) while it was the tab: back to where it was opened from.
    LaunchedEffect(ShortsSetting.enabled) { if (!ShortsSetting.enabled && tab == Tab.Shorts) tab = shortsFrom }
    LaunchedEffect(tab == Tab.Shorts) {
        if (tab == Tab.Shorts) shortsMorph.animateTo(1f, if (reduced) snap() else tween(ShortsEnterMs, easing = androidx.compose.animation.core.LinearEasing))
        else shortsMorph.animateTo(0f, if (reduced) snap() else tween(ShortsExitMs, easing = ShortsExitEasing))
    }
    val shortsShown by remember { derivedStateOf { shortsMorph.value > 0f } }
    SideEffect {
        StatusBarOverVideo.shorts = tab == Tab.Shorts && openChannel == null
        shorts.onMessage = { player.actionMessage = it }
        shorts.mainBusy = { player.isBuffering }
        player.onLeaveShorts = {
            if (tab == Tab.Shorts) {
                resumeMain = false
                tab = shortsFrom
            }
        }
    }

    // Taps, back and opening a video set `expanded`; this turns that into the morph.
    // Gesture releases settle themselves and are left alone (see PlayerMorph.animateTo).
    LaunchedEffect(player.expanded, player.current?.id) {
        when {
            player.current == null -> morph.progress.snapTo(0f)
            // No morph on a TV: the player opens across the screen and closes to the corner card at once.
            tv -> morph.progress.snapTo(if (player.expanded) 1f else 0f)
            else -> morph.animateTo(player.expanded, reduced)
        }
    }
    val showPlayer by remember {
        // Held until the morph has completely finished, so the video changes hands once.
        derivedStateOf { player.current != null && (player.expanded || morph.dragging || morph.progress.isRunning || morph.progress.value > 0f) }
    }

    // A tab tapped (the pill or the rail): a re-tap backs out of a playlist / channel, else scrolls to the top.
    fun selectTab(selected: Tab) {
        when {
            selected == tab && playlistOverChannel && openPlaylist != null -> openPlaylist = null
            selected == tab && openChannel != null -> openChannel = null
            selected == tab && openPlaylist != null -> openPlaylist = null
            selected == tab && openHistory -> openHistory = false
            selected == tab && openDownloads -> openDownloads = false
            selected == tab && selected == Tab.Search -> {
                scrollToTop[selected] = (scrollToTop[selected] ?: 0) + 1
                search.focusField++
            }
            selected == tab -> scrollToTop[selected] = (scrollToTop[selected] ?: 0) + 1
            else -> {
                if (selected == Tab.Shorts) shortsFrom = tab
                openPlaylist = null; openHistory = false; openDownloads = false; openChannel = null; tab = selected
            }
        }
    }

    // A channel opened from Shorts sits over the short, which waits paused.
    SideEffect { shorts.cover(tab == Tab.Shorts && openChannel != null) }
    BackHandler(enabled = tab == Tab.Shorts && shorts.activeMenu != null) { shorts.activeMenu = null }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.surface)) {
        // The open player's shape on this window (PlayerUi.kt): the phone page, or on a wide window
        // Rail 3 — beside the rail on a tablet; across the whole screen, split at the fold, on an
        // open foldable (option B: More videos on the left page, the rest on the right).
        val endInset = WindowInsets.safeDrawing.only(WindowInsetsSides.End).asPaddingValues().calculateEndPadding(LayoutDirection.Ltr)
        val playerLayout = when {
            !wide -> PlayerLayout.Phone
            windowLayout.foldX != null -> PlayerLayout.Book(with(density) { windowLayout.foldX.toDp() })
            // A tablet held upright (#61, Derek picked A "Stacked" in docs/design/tablet-portrait-player.html): beside
            // More videos the video was squeezed to a third of the screen, so it goes across and the panes sit under it.
            maxHeight > maxWidth -> PlayerLayout.Stacked(moreWidth = ((maxWidth - RailWidth - railStart) * 0.42f).coerceIn(240.dp, 400.dp))
            else -> PlayerLayout.Tablet(moreWidth = ((maxWidth - RailWidth - railStart) * 0.38f).coerceIn(300.dp, 460.dp))
        }
        // The player sits right of the rail on a tablet (the rail stays to leave by); elsewhere it takes the screen.
        val playerStart = if (playerLayout is PlayerLayout.Tablet || playerLayout is PlayerLayout.Stacked) RailWidth + railStart else 0.dp
        // How wide the video is: the left pane on a tablet, the whole screen otherwise.
        val stageWidth = when (playerLayout) {
            is PlayerLayout.Tablet -> maxWidth - playerStart - playerLayout.moreWidth
            else -> maxWidth - playerStart
        }
        val stageFloor = maxOf(StageMinAspect, stageWidth / (maxHeight * StageMaxHeightShare))
        SideEffect { player.stageFloor = stageFloor }
        // Both ends of the morph, from the same constants the mini-player and player use.
        val stageAspect = player.stageAspect
        val geometry = remember(constraints.maxWidth, constraints.maxHeight, stackBottom, statusTop, density, stageAspect, wide, playerStart, stageWidth, endInset) {
            with(density) {
                // In the player's own space (it starts [playerStart] in on a tablet).
                val left = playerStart.toPx()
                val w = constraints.maxWidth.toFloat() - left
                val h = constraints.maxHeight.toFloat()
                // Wide: the mini-player is a card in the bottom-right corner (no tab pill under it).
                val miniBottom = if (wide) h - stackBottom.toPx() else h - (stackBottom + NavHeight + MiniGap).toPx()
                val miniW = minOf(w - 32.dp.toPx(), MiniWidth.toPx())
                val miniLeft = if (wide) w - (16.dp + endInset).toPx() - miniW else (w - miniW) / 2f
                val miniCard = Rect(miniLeft, miniBottom - MiniHeight.toPx(), miniLeft + miniW, miniBottom)
                val thumb = Rect(
                    Offset(miniCard.left + MiniThumbStart.toPx(), miniCard.top + (MiniHeight - MiniThumbHeight).toPx() / 2f),
                    Size(MiniThumbWidth.toPx(), MiniThumbHeight.toPx()),
                )
                val side = StageSideGap.toPx()
                val stageTop = (statusTop + StageTopGap).toPx()
                val sw = stageWidth.toPx()
                val stage = Rect(side, stageTop, sw - side, stageTop + (sw - 2 * side) / stageAspect)
                MorphGeometry(
                    screen = Size(w, h),
                    miniCard = miniCard,
                    miniThumb = thumb,
                    stage = stage,
                    miniRadius = MiniRadius.toPx(),
                    thumbRadius = MiniThumbRadius.toPx(),
                    stageRadius = StageRadius.toPx(),
                )
            }
        }
        SideEffect { morph.geometry = geometry }

        // One video surface that moves between player, fullscreen and mini-player (never two
        // at once), so the picture is never rebuilt and never blinks back to the thumbnail.
        val sharedSurface = remember(player) {
            androidx.compose.runtime.movableContentOf { m: Modifier ->
                VideoSurface(player.controller, m, visible = !player.audioOnlyDownload && !AudioOnly.enabled)
            }
        }
        val queueAdd = remember(player) { { v: VideoItem -> player.addToQueue(v) } }
        val queueIndex = remember(player.queue) {
            buildMap { player.queue.forEachIndexed { i, v -> putIfAbsent(v.id, i + 1) } }
        }
        CompositionLocalProvider(
            // In picture-in-picture only the PiP view below shows the video.
            LocalVideoSurface provides if (pip.active) NoVideoSurface else sharedSurface,
            LocalPictureInPicture provides pip,
            LocalVideoMenu provides { optionsPlaylist = null; optionsFor = it },
            // Messages from a card (a reminder set or removed, Live.kt).
            LocalMessage provides { player.actionMessage = it },
            // Swiping a card right queues it (Swipe.kt); a TV remote can't swipe.
            LocalQueueAdd provides if (tv) null else queueAdd,
            LocalQueueIndex provides queueIndex,
            LocalResumeMenu provides { resumeFor = it },
            LocalCurrentVideo provides player.current?.id,
            LocalDownloadsOpener provides { showDownloads() },
            LocalChannelOpener provides { url -> showChannel(url) },
            LocalSearchOpener provides { q ->
                player.expanded = false
                settingsOpen = false
                search.submit(q)
                openPlaylist = null; openHistory = false; openDownloads = false; openChannel = null; tab = Tab.Search
            },
            LocalWindowLayout provides windowLayout,
        ) {
        // Links in the player's comments (and description): read inside, so it sees the channel / search openers above.
        CompositionLocalProvider(LocalLinkOpener provides rememberLinkOpener(player)) {
        Box(Modifier.padding(start = pagesStart)) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                if (reduced) fadeIn(snap()) togetherWith fadeOut(snap())
                else (fadeIn(tween(Motion.PageEnterMs, easing = Motion.Emphasized)) +
                    slideInVertically(tween(Motion.PageRiseMs, easing = Motion.Emphasized)) { (it / 35).coerceIn(8, 24) }) togetherWith
                    fadeOut(tween(Motion.PageExitMs))
            },
            label = "tabs",
        ) { t ->
            when (t) {
                Tab.Home -> HomeScreen(
                    lib, contentPadding, onOpen = player::open,
                    onSearch = { if (People.isGuest) { tab = Tab.Search; search.focusField++ } else tab = Tab.Search },
                    onSignIn = signIn, onAccount = { settingsOpen = true },
                    scrollToTop = scrollToTop[Tab.Home] ?: 0,
                    shortsCard = if (wide && ShortsSetting.enabled && shorts.items.isNotEmpty()) {
                        { m -> ShortsHomeCard(shorts, onOpen = { selectTab(Tab.Shorts) }, modifier = m) }
                    } else null,
                    onOpenShorts = ::openShorts,
                )
                Tab.Subscriptions -> SubscriptionsScreen(
                    lib, contentPadding, onOpen = player::open,
                    onSignIn = signIn, onAccount = { settingsOpen = true },
                    scrollToTop = scrollToTop[Tab.Subscriptions] ?: 0,
                    onOpenShorts = ::openShorts,
                )
                Tab.Shorts -> ShortsScreen(
                    shorts, { shortsMorph.value }, overlayBottom = stackBottom + GlassHeight + 16.dp,
                    onChannel = ::showChannel,
                    onOpenVideo = { v, startAt ->
                        if (tab == Tab.Shorts) tab = shortsFrom
                        player.open(v, startAtMs = startAt)
                    },
                    onSearch = { q ->
                        player.expanded = false
                        settingsOpen = false
                        search.submit(q)
                        openPlaylist = null; openHistory = false; openDownloads = false; openChannel = null; tab = Tab.Search
                    },
                    shortFocus = shortFocus, barFocus = if (tv) shortsBarFocus else null,
                )
                Tab.Search -> SearchScreen(
                    search, contentPadding, onOpen = player::open,
                    onOpenPlaylist = { openHistory = false; playlistOverChannel = false; openPlaylist = it },
                    scrollToTop = scrollToTop[Tab.Search] ?: 0,
                )
                Tab.Library -> LibraryScreen(
                    lib, contentPadding, onOpen = player::open, onOpenPlaylist = { openHistory = false; openPlaylist = it },
                    onSignIn = signIn, onAccount = { settingsOpen = true },
                    onOpenHistory = { openHistory = true },
                    onOpenDownloads = { openDownloads = true },
                    scrollToTop = scrollToTop[Tab.Library] ?: 0,
                )
            }
        }

        // Full watch history page (opened from Library's "History ›" header link).
        AnimatedVisibility(
            visible = openHistory,
            enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(340, easing = Motion.Emphasized)) { it } + fadeIn(tween(120)),
            exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(300, easing = Motion.Emphasized)) { it } + fadeOut(tween(220)),
        ) {
            Box(Modifier.tvPage(toRail = true)) {
                if (Account.signedIn) HistoryScreen(lib.history, contentPadding, onBack = { openHistory = false }, onOpen = player::open, onShow = lib::showHistory)
                // Signed out: what was watched in Skipii on this phone (#115).
                else PhoneHistoryScreen(
                    contentPadding, onBack = { openHistory = false }, onOpen = player::open,
                    onRemove = { removeFromHistory(it, player) }, onClear = { clearHistory(player) },
                )
            }
        }

        // Library › Downloads, sliding in like History.
        AnimatedVisibility(
            visible = openDownloads,
            enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(340, easing = Motion.Emphasized)) { it } + fadeIn(tween(120)),
            exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(300, easing = Motion.Emphasized)) { it } + fadeOut(tween(220)),
        ) {
            Box(Modifier.tvPage(toRail = true)) {
                DownloadsScreen(
                    contentPadding, onBack = { openDownloads = false }, onOpen = player::open,
                    onSettings = { settingsStart = SettingsPage.Downloads; settingsOpen = true }, player = player,
                )
            }
        }

        // A playlist opens as a page over the tabs (slides in from the right).
        AnimatedVisibility(
            visible = openPlaylist != null,
            modifier = Modifier.zIndex(if (playlistOverChannel) 1f else 0f),
            enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(340, easing = Motion.Emphasized)) { it } + fadeIn(tween(120)),
            exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(300, easing = Motion.Emphasized)) { it } + fadeOut(tween(220)),
        ) {
            // Back sets openPlaylist to null at once, but the page is still sliding away: it keeps showing the
            // playlist it had until the slide is over (it went blank on the first frame, so leaving had no animation).
            val shown = remember { LastPlaylist() }
            if (openPlaylist != null && playlistFeed != null) { shown.playlist = openPlaylist; shown.feed = playlistFeed }
            val pl = shown.playlist
            val feed = shown.feed
            if (pl != null && feed != null) Box(Modifier.tvPage(toRail = true)) {
                // Watch later and the account's own playlists can lose videos (#65 / #85); the account refuses any other.
                val editable = Account.signedIn && (pl.id == "WL" || lib.playlists.any { it.id == pl.id })
                PlaylistScreen(
                    pl, feed, contentPadding, onBack = { openPlaylist = null }, onOpen = player::open,
                    onPlayAll = { shuffle -> player.playAll(feed.videos.filterNot(Dismissed::hides), shuffle) },
                    onRemove = if (editable) { v -> removeFromPlaylist(scope, feed, pl, v, player) } else null,
                    onOptions = if (editable) { v -> optionsPlaylist = pl; optionsFor = v } else null,
                )
            }
        }

        // A channel opens the same way, over everything below the mini-player.
        AnimatedVisibility(
            visible = openChannel != null,
            enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(340, easing = Motion.Emphasized)) { it } + fadeIn(tween(120)),
            exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(300, easing = Motion.Emphasized)) { it } + fadeOut(tween(220)),
        ) {
            channelState?.let { ch -> Box(Modifier.tvPage(toRail = true)) {
                ChannelScreen(
                    ch, contentPadding, onBack = { openChannel = null },
                    // A video from a channel opened in Shorts plays in the app's player: Shorts closes.
                    onOpen = { v -> if (tab == Tab.Shorts) tab = shortsFrom; player.open(v) },
                    onOpenShorts = ::openShorts,
                    onOpenPlaylist = { playlistOverChannel = true; openPlaylist = it },
                    onMessage = { player.actionMessage = it },
                )
            } }
        }

        }
        // Wide windows: the tabs in a rail down the left (Rail.kt). Under the player, which covers it
        // on an open foldable and stands beside it on a tablet.
        if (showRail) {
            NavRail(
                selected = tab,
                tabs = Tab.entries.filter { it != Tab.Shorts || ShortsSetting.enabled },
                onSelect = { t -> if (player.expanded) player.expanded = false; selectTab(t) },
                modifier = Modifier.graphicsLayer { alpha = 1f - settingsAway },
            )
        }

        // Ledgii's bottom vignette: the page color fades in over the last 130 dp (plus the
        // system bar), so content dissolves behind the mini-player and tab bar instead of
        // running hard into them. Drawn only — it never intercepts touches.
        val pageColor = c.surface
        val vignette = remember(pageColor) { vignetteBrush(pageColor, opaqueAtTop = false) }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(navBottom + 130.dp)
                // Not over a short: the video runs to the screen's edge.
                .graphicsLayer { alpha = 1f - shortsMorph.value }
                .drawBehind { drawRect(vignette) },
        )
        // Swiping home from here never scrolls the page (the tab bar above still wins its taps).
        BottomGestureGuard(Modifier.align(Alignment.BottomCenter))

        if (hasMini) {
            // Swipe up expands (the morph); swipe down follows the finger and, past a
            // threshold or with a flick, slides the mini-player away and stops playback.
            val dismiss = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(player.current?.id) { dismiss.snapTo(0f) }
            val dismissDistance = with(density) { 56.dp.toPx() }
            MiniPlayer(
                player,
                onExpand = { player.expanded = true },
                showVideo = !showPlayer && !showFullscreen,
                modifier = Modifier
                    // Wide: a card in the bottom-right corner (no tab pill under it; the rail has the tabs).
                    .align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp + if (wide) endInset else 0.dp, bottom = if (wide) stackBottom else stackBottom + NavHeight + MiniGap)
                    .widthIn(max = MiniWidth)
                    // Fades as the video grows out of it; slides and fades as it's dismissed.
                    .graphicsLayer {
                        translationY = dismiss.value + settingsAway * (MiniHeight + MiniGap + NavHeight + stackBottom + 24.dp).toPx()
                        // Hidden for the whole morph: the shrinking page draws the mini-player
                        // itself (it stays touchable underneath, so taps still work mid-collapse).
                        alpha = (if (showPlayer) 0f else 1f) * (1f - (dismiss.value / (dismissDistance * 1.6f)).coerceIn(0f, 1f)) * (1f - settingsAway)
                    }
                    .draggable(
                        state = rememberDraggableState { delta ->
                            // Once a gesture drives the morph it stays on the morph: switching to
                            // the dismiss slide mid-gesture (up a little, then back down) never
                            // settled the morph, which then stayed "dragging" at its mini end —
                            // a dead mini-player and live player-bar buttons under the tabs.
                            if (!morph.dragging && morph.progress.value <= 0f && (delta > 0f || dismiss.value > 0f)) {
                                scope.launch { dismiss.snapTo((dismiss.value + delta).coerceAtLeast(0f)) }
                            } else {
                                morph.dragBy(delta)
                            }
                        },
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            if (morph.dragging) {
                                morph.settle(velocity, reduced)
                            } else if (dismiss.value > 0f) {
                                if (dismiss.value > dismissDistance || velocity > 800f) {
                                    scope.launch {
                                        if (!reduced) dismiss.animateTo(dismissDistance * 2.2f, tween(200, easing = Motion.Emphasized))
                                        player.close()
                                    }
                                } else {
                                    scope.launch { dismiss.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 600f)) }
                                }
                            }
                        },
                    ),
            )
        }

        // The player morphs out of (and back into) the mini-player; see PlayerMorph.
        if (showPlayer && !showFullscreen && !tabletop && !tv) {
            Box(Modifier.padding(start = playerStart)) {
                PlayerScreen(
                    player, morph,
                    onOpen = player::open,
                    onCollapse = { player.expanded = false },
                    onFullscreen = { toggleFullscreen() },
                    // With the controls on the video there's no bar over the player (it steps down below).
                    bottomClearance = if (PlayerControls.inBar) stackBottom + NavHeight + PlayerBarRaise + 16.dp else stackBottom + 16.dp,
                    layout = playerLayout,
                    statusBleed = playerStart,
                    barBusy = playerBar.isOpen || playerBar.scrubShown,
                )
            }
        }

        // Over the player: while it's open the nav pill is the player's own bar (NavBar.kt).
        // It steps down out of the way of the comments panel (its composer sits there).
        val barAside by animateFloatAsState(
            if (player.sheet.isPanel && playerOpen) 1f else 0f,
            if (reduced) snap() else tween(280, easing = Motion.Emphasized), label = "barAside",
        )
        // With the controls on the video (PlayerControls) the open player has no bar:
        // the tabs step down as it opens and come back up as it collapses.
        val navAway = { maxOf(settingsAway, if (PlayerControls.inBar) barAside else maxOf(barAside, ramp(morph.progress.value, 0f, 0.5f))) }
        // A tap anywhere outside the open card / list closes it (and goes no further).
        if (playerBar.isOpen && playerOpen) {
            Box(
                Modifier.fillMaxSize().pointerInput(playerBar) {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        playerBar.closeAll()
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
            )
        }
        // A wide window has the rail for its tabs, so there the pill is only ever the open player's bar,
        // centred on the screen as everywhere (Derek, 2026-11-02). It fades in as the player opens.
        if (!tabletop && !tv && (!wide || (PlayerControls.inBar && showPlayer && !showFullscreen))) Box(Modifier.fillMaxSize()) {
        NavPill(
            selected = tab,
            onSelect = ::selectTab,
            player = player,
            morph = morph,
            controlsActive = PlayerControls.inBar && player.current != null && (player.expanded || morph.dragging),
            bar = playerBar,
            onFullscreen = { toggleFullscreen() },
            shorts = { shortsMorph.value },
            tabsEnabled = !shortsShown && !wide,
            // The fade is the bar's own (NavPill puts it on the bar's layer): alpha on this slot-sized
            // layer would crop the player's bar, which stands taller than the slot.
            fade = { (1f - navAway()) * if (wide) ramp(morph.progress.value, 0.55f, 0.95f) else 1f },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = stackBottom)
                .graphicsLayer {
                    // Moved fully off screen, so it can't catch touches meant for the composer.
                    translationY = navAway() * (NavHeight + PlayerBarRaise + stackBottom + 24.dp).toPx()
                },
        )
        }

        // The tab bar's Shorts form: ‹ and the glass pill, out of the tab bar's own spot. It steps
        // down out of the way of the comments panel (its composer sits there), as the player's bar does.
        // Wide windows: the glass bar (and its channel card) stand in the margin beside the short (Shorts.kt).
        val shortsSide = shortsMargin(windowLayout, maxWidth, maxHeight)
        Box(Modifier.align(Alignment.BottomStart).padding(start = shortsSide?.first ?: 0.dp).width(shortsSide?.second ?: maxWidth).fillMaxHeight()) {
            if (shortsShown) {
                val shortsAside by animateFloatAsState(
                    if (shorts.activePanel != null || openChannel != null) 1f else 0f,
                    if (reduced) snap() else tween(280, easing = Motion.Emphasized), label = "shortsAside",
                )
                ShortsBar(
                    shorts,
                    progress = { shortsMorph.value },
                    onBack = ::leaveShorts,
                    focus = if (tv) shortsBarFocus else null,
                    shortFocus = if (tv) shortFocus else null,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = stackBottom)
                        .widthIn(max = NavWidth)
                        .fillMaxWidth()
                        .height(NavHeight)
                        .graphicsLayer {
                            translationY = shortsAside * (NavHeight + stackBottom + 24.dp).toPx()
                            alpha = 1f - shortsAside
                        },
                )
            }

            if (shortsShown) ShortsChannelMenu(shorts, bottom = stackBottom + GlassHeight + 10.dp, onChannel = ::showChannel)
            if (shortsShown) ShortsOptionsMenu(shorts, bottom = stackBottom + GlassHeight + 10.dp)
        }

        if (showFullscreen) FullscreenPlayer(player, onExit = { orientation.exitFullscreen() })
        if (tv && playerOpen) TvPlayer(player, onClose = { player.expanded = false }, onOpen = player::open, onChannel = ::showChannel)
        windowLayout.tabletopY?.takeIf { tabletop }?.let { fold ->
            with(density) { TabletopPlayer(player, foldTop = fold.start.toDp(), foldBottom = fold.endInclusive.toDp()) }
        }

        // Settings comes forward as Moodii's pages do (Derek, 2026-11-02): a little scale and rise on Moodii's
        // spatial spring while it fades in, so the app behind seems to recede (its tab bar and mini-player sink away).
        AnimatedVisibility(
            visible = settingsOpen,
            enter = if (reduced) fadeIn(snap()) else
                scaleIn(MoodiiSpatial(), initialScale = 0.94f) + slideInVertically(MoodiiSpatial()) { it / 12 } + fadeIn(tween(220)),
            exit = if (reduced) fadeOut(snap()) else
                scaleOut(MoodiiSpatial(), targetScale = 0.96f) + slideOutVertically(MoodiiSpatial()) { it / 16 } + fadeOut(tween(160)),
        ) {
            Box(Modifier.tvPage()) { SettingsScreen(
                player,
                active = settingsOpen,
                onClose = { settingsOpen = false; settingsStart = null },
                onSignIn = signIn,
                startPage = settingsStart,
                onOpenDownloads = { showDownloads() },
                onSignedOut = { lib.reset(); shorts.resetForAccount("signed out"); player.refreshAccountState() },
                // Wide: the categories on the left, the open one on the right (list-detail).
                wide = wide,
            ) }
        }
        if (signingIn) Box(Modifier.tvPage()) {
            SignInScreen(
                onDone = { signingIn = false; lib.reset(); shorts.resetForAccount("signed in"); player.refreshAccountState() },
                onCancel = { signingIn = false },
            )
        }
        // The one-time "hold your picture to switch people" tip (People.holdTipDue), only while a page's header with
        // that picture is what's on screen: not over sign-in, Settings, the player or a page laid over the tabs.
        if (People.holdTipDue && !tv && !signingIn && !settingsOpen && !player.expanded && !shortsShown &&
            openChannel == null && openPlaylist == null && !openHistory && !openDownloads &&
            PeopleUi.switchingTo == null && PeopleUi.channelTo == null
        ) HoldTip()

        when (player.sheet) {
            PlayerSheet.Quality -> QualitySheet(player, onDismiss = { player.sheet = null })
            PlayerSheet.Speed -> SpeedSheet(player, onDismiss = { player.sheet = null })
            PlayerSheet.Audio -> AudioSheet(player, onDismiss = { player.sheet = null })
            PlayerSheet.Comments, PlayerSheet.Transcript, PlayerSheet.Chat -> Unit // a panel inside the player (PlayerScreen)
            PlayerSheet.Captions -> CaptionsSheet(player, onDismiss = { player.sheet = null }, onTranscript = { player.sheet = PlayerSheet.Transcript })
            PlayerSheet.Queue -> QueueSheet(player, onDismiss = { player.sheet = null })
            PlayerSheet.Settings -> PlayerSettingsSheet(player, onDismiss = { player.sheet = null })
            PlayerSheet.Chapters -> ChaptersSheet(player, onDismiss = { player.sheet = null })
            null -> Unit
        }
        if (tab == Tab.Shorts) when (shorts.activeSheet) {
            ShortsSheet.Quality -> ShortsQualitySheet(shorts, onDismiss = { shorts.activeSheet = null })
            ShortsSheet.Captions -> ShortsCaptionsSheet(shorts, onDismiss = { shorts.activeSheet = null })
            null -> Unit
        }
        resumeFor?.let { video ->
            ResumeOptions(video, player, onDismiss = { resumeFor = null })
        }
        optionsFor?.let { video ->
            val from = optionsPlaylist
            val feed = playlistFeed
            val remove: Pair<String, () -> Unit>? = if (from != null && feed != null && openPlaylist?.id == from.id) {
                val label = if (from.id == "WL") str(R.string.ui_remove_from_watch_later) else str(R.string.ui_remove_from_playlist, from.title)
                label to { removeFromPlaylist(scope, feed, from, video, player) }
            } else if (openHistory && !player.expanded && !Account.signedIn && RecentVideos.items.any { it.id == video.id }) {
                str(R.string.ui_remove_from_playlist, str(R.string.ui_history)) to { removeFromHistory(video, player) }
            } else null
            VideoOptionsSheet(video, player, onDismiss = { optionsFor = null; optionsPlaylist = null }, remove = remove)
        }
        // No taller than the comments panel opens (Derek): its top rests just under the video.
        player.playlistTarget?.let { video -> SaveToPlaylistSheet(player, video, maxHeight = maxHeight - panelRestTop(player)) }
        player.downloadTarget?.let { video -> DownloadSheet(video, player, onDismiss = { player.downloadTarget = null }) }
        // Confirmations ("Added to queue") when the full player isn't showing its own.
        if (!showPlayer) {
            QueueMessage(player, Modifier.align(Alignment.BottomCenter).padding(bottom = stackBottom + NavHeight + (if (hasMini) MiniHeight + MiniGap else 0.dp) + 12.dp))
        }
        // Picture-in-picture: the window is just the video, over everything (kept composed
        // underneath, so expanding returns to exactly where things were).
        if (pip.active) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Box(Modifier.fillMaxSize().aspectFit(player.videoAspect)) {
                    // A sound-only download: its thumbnail, never the last video's frozen frame.
                    if (player.audioOnlyDownload) Thumbnail(player.current?.let(Downloads::withLocalThumb)?.thumbnail, Modifier.fillMaxSize(), radius = 0)
                    else sharedSurface(Modifier.fillMaxSize())
                    CaptionLayer(player, bottom = 4.dp)
                }
            }
        }
        }
        }
    }
}

@Composable
internal fun QueueMessage(player: PlayerState, modifier: Modifier) {
    val message = player.actionMessage ?: return
    val undo = player.actionUndo?.takeIf { it.first == message }?.second
    LaunchedEffect(message) {
        kotlinx.coroutines.delay(if (undo != null) UndoWindowMs else 2_000)
        if (player.actionMessage == message) player.actionMessage = null
        if (player.actionUndo?.first == message) player.actionUndo = null
    }
    val c = MaterialTheme.colorScheme
    Row(
        modifier.clip(RoundedCornerShape(50)).background(c.inverseSurface)
            .padding(start = 18.dp, end = if (undo != null) 6.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, color = c.inverseOnSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(vertical = 11.dp))
        if (undo != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                str(R.string.video_undo), color = c.inversePrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).pressable {
                    undo()
                    player.actionUndo = null
                    player.actionMessage = null
                }.padding(horizontal = 12.dp, vertical = 11.dp),
            )
        }
    }
}

/** Moodii's spatial spring (Motion.spatial there): the default for anything that moves in space. */
private fun <T> MoodiiSpatial() = spring<T>(dampingRatio = 0.86f, stiffness = 650f)

/** The playlist page's last contents, kept while it slides away after Back (see the playlist overlay). */
private class LastPlaylist {
    var playlist: PlaylistRef? = null
    var feed: FeedState? = null
}
