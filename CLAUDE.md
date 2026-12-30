# Skipii — working rules for Claude Code

Native Android YouTube **player** (not a YouTube app): Kotlin, Jetpack Compose, Media3,
NewPipeExtractor. Optional Google sign-in with full sync, no ads, sideloaded. Single user (Derek), Pixel.
Design source of truth: `~/decio/castii/docs/DESIGN_LANGUAGE.md` (Material 3 Expressive,
motion standard) and the approved mockup `docs/design/mockup.html` (open in a browser; earlier rounds in `docs/design/`).

## Binding product decisions
- Pure player: no upload/Create button. Tabs: Home / Subscriptions / Shorts / Search / Library (Shorts since 0.5.50).
- Google sign-in (decided 2026-10-04, superseding "no account"; brand channels picked per person since 0.6.11): WebView on Google's own page,
  youtube.com cookies kept AES-GCM encrypted (Keystore). **Full sync** chosen by Derek: reads
  home/subscriptions/history/playlists AND writes likes, subscribes, Watch later, watch history.
  The account-suspension risk was explained; the in-app warning was REMOVED at Derek's request (2026-11-02, 0.5.83):
  the sign-in pitch and Settings › Account only say what syncs. Signed out, everything
  still works except the account feeds. Signed in, comments and replies can be posted.
- No inbox/notifications tab. New-video notifications for belled channels only (the bell, 2026-11-01, below).
- Portrait (default; 0.5.67 adds "on the video", see there): every playback control lives in the player's bar (0.5.34, PlayerBar.kt); the video keeps
  only double-tap seek, the spinner, SponsorBlock Ask/Skipped and errors. Chapters live on the bar's scrub
  track (never as a card under the video). Fullscreen keeps its overlay controls. The related list is
  "More videos", never "Up next".
- No watch-time stats in Library.
- Never add an ad SDK. SponsorBlock: per-category Skip / Ask / Show / Off (defaults: sponsor
  Skip; self-promo + reminder Ask; intro/outro/preview Show; music/filler Off). Its settings and the
  CC BY-NC-SA credit live in Settings › SponsorBlock (0.5.81; the account sheet before). No commercial use.
- No minimize button on the player (swipe down / Back). Tab bar = Castii's NavPill, but the
  selected tab uses full `primary` / `onPrimary` for contrast (not primaryContainer).
- Queue: playlist is always [current, ...queue]; long-press any video → Play next / Add to queue; a FULL swipe right on
  any video card or row → Add to queue (0.5.119, `SwipeVideo`); the queue sheet reorders by handle or hold.
- 0.5.0 (2026-10-05): YouTube theme (`SEED_YOUTUBE`, Skipii's own, listed first); YouTube-style
  launcher icon (red rounded rect + double play, white background baked in, cut-out monochrome).
  Resume: `ResumeStore` (positions written by the service's `ResumeSaver`, read on open, thin
  bars on thumbnails). Background = audio only (video track disabled on ON_STOP, back on
  ON_START). Playful flourishes in `Playful.kt` (like Pop + sparks, dislike Droop, bell Ring,
  save Drop, rolling like count, squish). Play button = skip-button glass over a live blur
  (`VideoSurface`/`FrameSampler`/`frostedBackdrop`: own TextureView, tiny sampled frame drawn
  scaled up; `SAMPLE_WIDTH` = blur dial). Controls hide after 2 s. Channel page (`Channel.kt`,
  `LocalChannelOpener`) from the player's channel row and card avatars. Pull-to-refresh
  replaces refresh buttons; Home refresh shows only unseen videos (`freshOnRefresh`). Comments
  are a panel (`CommentsPanel`) opening just under the video, composer pinned at its bottom.
- 0.5.1 (2026-10-05): NO blur on player controls (Derek removed it; `VideoSurface` stays, the
  frame-sampling blur was deleted). Controls start hidden — opening (incl. from the mini-player)
  and rotating never show them; a lone spinner shows loading while hidden. Comments list only
  scrolls; ONLY the top handle resizes/closes the panel. Comment likes (signed in) via
  `CommentPosting.setLiked` → comment/perform_comment_action with the action from each
  toolbar's likeCommand/unlikeCommand; liked state from toolbarState likeState. Mini-player
  swipe down dismisses (56 dp or a flick; swipe up still expands). Collapsing headers
  (`Header.kt` `CollapsingHeaderLayout`) on every screen: follow the list's consumed scroll,
  settle shown/hidden on release, a soft top vignette fades in as they leave. Launcher icon
  = the in-app BrandMark exactly (4:3, corner 11/30, Material rounded fast-forward glyph).
- 0.5.2: player video is an edge-to-edge rectangle under the status bar (StageTopGap/SideGap/
  Radius = 0; shadow only mid-morph). Top vignette halved and softened (now `vignetteBrush` mirrored: 76% → 0, smoothstep). "YouTube
  refused the stream" = HTTP 403 on a stale/other-network stream URL: `PlayerState.recoverStream`
  re-extracts once per video and resumes at the same position; `StreamCache.invalidateAll()` on
  any default-network change. Errors log "playback error … (HTTP nnn)" under tag Skipii.
- 0.5.16: that recovery moved into the service (`StreamRecoverer` in PlaybackService.kt; works with
  no UI, e.g. background audio). Mobile data changes the phone's address mid-video without a
  network change, so a 403 can repeat: it recovers again once ≥30 s more has played; refused again
  at the same spot = give up ("stream refused again … giving up"). The UI follows the
  `StreamRecovery` object (spinner while `recovering`, `failed` → error panel). Try again
  invalidates the cached links (it used to replay the exact refused URLs).
- 0.5.16 bot check ("Sign in to confirm you're not a bot", seen on Derek's 5G): YouTube refuses the
  extractor's ANDROID reel request per address AND per client. ANDROID's formats are SABR-only (no
  URLs) — it only supplies details; every stream Skipii plays comes from the extractor's own VISIONOS
  request. `PlayerFallback` (hooked in `NewPipeDownloader`) answers a refused reel request with a
  VISIONOS answer minus its URLs, so streams still come from that same request. Do NOT hand the
  extractor VISIONOS URLs in the ANDROID slot: they 403'd on the first deep seek (3 of 4 videos);
  ANDROID_VR/IOS links 403 past the first chunk (need PO tokens). Logs "bot check on ANDROID for …".
  Test by forcing `isBotCheck` true and seeking deep on fresh videos.
- 0.5.4: members-only videos are never shown (`InnerTube.isMembersOnly`: badgeStyle
  BADGE_MEMBERS_ONLY / BADGE_STYLE_TYPE_MEMBERS_ONLY); channel uploads come from InnerTube
  (`channelVideos`, anonymous when signed out via `postAny`) because NewPipe drops the badge.
  Background audio-only state is remembered (`wantBackground`) and re-applied on every
  controller connect — a screen rebuilt while backgrounded used to leave video off forever.
  ONE video TextureView for the app (`LocalVideoSurface`, movableContentOf in SkipiiApp),
  moved between player / fullscreen / mini-player, never recreated — a new empty view at the
  handoff showed the thumbnail (minimize flicker). Mini takes the video only once the morph has
  finished (`progress.isRunning`); closing settles critically damped.
- 0.5.5: the real minimize-flash cause — moving a TextureView detaches it, which destroys its
  SurfaceTexture; the decoder lost its output and froze on a still for ~3 s until a keyframe.
  `SharedVideoTexture` keeps ONE SurfaceTexture/Surface for the process (destroy callback
  returns false, re-attached views get it back via setSurfaceTexture); the player gets
  setVideoSurface once and it is never cleared. Verify with a 10x-slow burst of screenshots
  of the mini-player during minimize: every frame must be live video.
- 0.5.6: the mini-player's video slot is EMPTY while the player is open/morphing (no thumbnail,
  no black box) — a waiting thumbnail read as a second copy the video flew towards. Check by
  holding a drag mid-minimize (adb `input motionevent DOWN/MOVE`) and screenshotting.
- 0.5.7: swipe-minimize "jumped into place" — springs stop at their visibilityThreshold
  (default 0.01 ≈ 15–20 px of travel here) and snap. Both morph springs and the Animatable use
  0.0005. Any new spring on `progress` must set it too.
- 0.5.8: the collapsing player never blocks the mini-player. `interactive = expanded || dragging`;
  when false the player root has NO pointer input (touches fall through — hit testing honours
  the graphicsLayer clip), the details list isn't composed below DetailsFadeStart, controls are
  off, and a tap on the shrinking video re-expands (`onInactiveTap`). Test mid-collapse with
  animator_duration_scale 5 (adb `input` itself takes ~0.3 s per command).
- 0.5.9: the page BECOMES the mini-player. Real mini-player is invisible (alpha 0, still
  touchable) whenever the player is composed; the morph frame is opaque mini color at the small
  end, its bottom holds at the card bottom (ramp from p 0.3) so it never covers the tab bar, and
  `MorphingMiniDetails` (MiniDetails look-alike, laid out per frame between the video's right
  edge and the frame's right edge, centred on the video) fades in over the last 30%.
- 0.5.10 lip sync (2026-10-06, `AvSync.kt`): ExoPlayer hands frames over up to 50 ms early stamped
  for SurfaceFlinger; a TextureView ignores the stamp and shows them at the next app frame
  (measured 17 ms early at 60 Hz on the emulator). `AvSync` measures every drawn frame
  (Choreographer expected-present vs the release stamp + 80% vsync, median of 61) and
  `SyncedVideoRenderer` shifts the video renderer's position by it. Logs "AV sync: frames show …".
  Audio/Bluetooth latency stays ExoPlayer's job. API 33+ only (no expected-present below).
- 0.5.14–0.5.15 double-tap seek (2026-10-09, Derek picked mockup B in `docs/design/double-tap-seek.html`, minus
  its landing-time label): left/right 40% of the video (portrait + fullscreen, never the mini-player);
  a double tap starts a burst of -/+10 s, every further tap on that side within 600 ms adds 10 s
  (`SeekBurstWindowMs`). `SeekBurstPill` (VideoView.kt): glass pill at 22%/78%, rewind/fast-forward
  glyph + rolling total ("+10", no unit), squish + glyph dash + sparks per tap, picture nudges 5 dp (3% scale, clipped).
  Thin white position line along the bottom during a burst. Middle 20% toggles controls at once; a lone
  side tap toggles them after the 300 ms double-tap timeout. Starting a burst hides the controls.
- 0.5.17 (2026-10-10, Derek's punch list): comments panel also closes by pulling the LIST down once
  it's at the top (nested scroll; scrolling stays first, flings never move the panel) — the handle
  still works. Avatars with a picture are circles everywhere (`ChannelAvatar`); only no-picture
  initials keep the cookie. Comments are read by `CommentFeed` (raw web `next` pages; NewPipe had
  no avatars) and show real names via `ChannelNames` (top ~4 KB of the channel's RSS feed, cached,
  4 at a time). Never upside down: open player uses SCREEN_ORIENTATION_USER (not FULL_USER).
  Swipe up on the open video → fullscreen (rubber-band swell, 64 dp or a flick). The portrait
  stage takes the video's aspect (`stageAspect`, 4:5..2.4:1; from the stream's size before the
  first frame); the morph's small end is the stage's centred 16:9 window (`videoFrame`), and the
  mini-player crops the same way. PiP button beside the quality pill (`PipController`; closing the
  window pauses, expanding returns). Swiping the app from Recents pauses and stops the service.
  Home quality: `WatchTimeReporter` (service) sends the web player's watch-time pings (10/20/30 s
  then every 40 s, plus pause/seek/move-on) — before, every video looked abandoned at 0 s. NOT
  verified (needs Derek's account): the pings being accepted and Home improving over days.
- 2026-10-12: `BottomGestureGuard` (UiKit.kt) — an invisible touch-eating strip the height of the
  bottom `mandatorySystemGestures` inset (32 dp on a Pixel) over the pages (MainActivity, below
  the mini-player/tab bar) and the open player (only while `interactive`). Content still draws
  under it, but a swipe home no longer nudges the list up first.
- 0.5.19 (2026-10-13): full movies/TV are never shown in browse feeds (`InnerTube.isMovie`, next to
  `isMembersOnly`): Primetime Channels (HBO Max, Shudder, Paramount+) and YouTube Movies carry a
  YPC/MEDIA badge (old renderers) or, in lockups, a content-rating badge (R, TV-MA…) or a
  BADGE_COMMERCE offer ("Try now"). Normal uploads use BADGE_COMMERCE only for "Fundraiser" — keep
  that exception (next.json fixture). Tested by `moviesDropped` (movies.json, HBO Max's channel page).
- 0.5.20 (2026-10-13, Derek approved mockup "Option B v2" in Drive): speed + audio-only buttons after
  Save (separate, 16 dp corners; signed out they're the whole row). Speed (`PlaybackSpeed`, PlaybackModes.kt):
  0.5–3× in 0.05 steps from a flickable ruler (`SpeedPanel.kt`, 12 dp per step, momentum then settles on a
  step, tap jumps, 1× reset); per video unless "Remember for every video", then saved, button filled in, and
  landing on 1× from another speed unticks it. The service's `SpeedKeeper` sets each NEW video's speed (same id
  = fresh links/quality switch, kept). Ruler haptics = `SpeedHaptics`: Vibrator primitives as USAGE_TOUCH —
  LOW_TICK 0.45 per step (steps <22 ms apart dropped), TICK 0.55 per 0.25×, CLICK 0.6 at 1×, CLICK 0.9 at the
  ends; view feedback fallback. Verified on the emulator via `dumpsys vibrator_manager` only — the feel needs
  Derek's Pixel. Audio only (`AudioOnly`, app-wide, persisted): video track disabled (with the background flag,
  `applyVideoTrack`; service applies it at start too), stage = `AudioOnlyStage` (no picture: 78 dp play, 58 dp
  skips, thick scrubber, SponsorBlock pill between the times) at the video's own `stageAspect` (2026-10-14:
  same area as the picture, so toggling never moves the page; every control sits exactly where the video
  overlay puts it — 48/66 dp skips/play centred, "pos / dur" row + scrubber at the bottom, skipped note on top —
  only the look differs). Switching animates in place (`VideoStage`: `cover` fades the audio stage over the
  picture, then `gather` springs the skips out from behind the play button). Back to video is immediate (Derek:
  waiting felt like the tap hadn't registered): `PlayerState.videoStale` (set on audio only, cleared by the next
  rendered first frame; `hidesStaleVideo` only once video is wanted again) hides the surface (`hideStaleVideo`) so the thumbnail + spinner show instead of the frozen
  pre-audio frame, and the fresh frame fades in. Thumbnail under its
  centred 16:9 window shows through as it shrinks; mini-player shows the thumbnail; no fullscreen (orientation
  held portrait, no swipe-up).
- 0.5.24 buffering (2026-10-18, Derek: "back buffer of 3 mins, cache ahead the max amount"):
  `MemoryBudgetLoadControl` (PlaybackService.kt) keeps 3 min behind (from a keyframe) and tops up ahead until
  ONE byte budget covering both is used: 60% of the large heap (`largeHeap` on; ~300 MB on a Pixel, 259 MB on
  the QA emulator). Below 15 s ahead (× speed) it always loads, so a full back buffer can't stall. Measured on
  the emulator: 1080p ≈ 7 Mbps, a 60 s rewind played from memory (no re-download); audio only buffers a
  1-hour video whole (~48 MB). Forward each LoadControl method explicitly — Kotlin `by` skips Java default
  methods and Media3's old defaults throw "not implemented" (crashed the service on start).
- 0.5.25 (2026-10-18): crash / force stop / swipe from Recents restores what was open. `SavedSession` +
  `SessionSaver` (Resume.kt; service listener) persist [current, ...queue] (id, title, channel, thumbnail,
  duration) on every playlist change; closing the mini-player empties the playlist and so clears it. On a
  fresh service `PlayerState.restoreSession` sets the items paused at the `ResumeStore` position and does NOT
  prepare (nothing downloads until play; `togglePlay`/`playFromQueue` prepare an idle player). The queue
  card has its own Clear pill (the sheet's Clear stays). Verified on the release build on skipii_qa.
- 0.5.26: clearing the queue animates (Sheets.kt `SlideAway`, `Motion.Exit` = emphasized accelerate). The card
  slides off to the right (300 ms) then its height closes (`QueueCloseSpec`, critically damped); the sheet's
  rows slide out staggered 40 ms top-down, then the list's height lerps to the empty state's. The queue is
  cleared at once; the UI animates a snapshot. Timing runs on the animation clock (`sweep`), never `delay()` —
  a delay isn't scaled with animator speed and the close started early in slow-motion checks.
- 0.5.27 player bar (2026-10-19, Derek picked mockup A in `docs/design/player-bar.html` minus its next button and
  time label): while the player is open the tab bar IS the player's bar (`NavPill`, NavBar.kt, drawn over
  `PlayerScreen`): −10 · play · +10, compact (0.5.28: play pill 96 dp ≈ 60% of the first 161, ±10 slots 50 dp,
  bar narrows 328 → 216 dp around its centre; tabs keep full width under it while fading). Driven by `morph.progress` in layer/draw lambdas only (a swipe down scrubs it
  back into tabs): tabs drop out staggered, the selected tab's pill glides + stretches into the middle slot and
  becomes Play, buttons spring up (`Motion.Pop`). The play pill is a progress bar: pale primary track (30% over
  surfaceVariant), full-primary fill = played fraction (snaps on 250 ms ticks, springs on jumps), glyph two-toned
  across the fill edge. ±10 taps show a rolling total bubble above the button (700 ms window). Touches go to the
  controls while `expanded || dragging`, else to the tabs. Steps down off screen for the comments panel; covered
  by fullscreen/PiP/sheets. Player details pad by `bottomClearance` and get the bottom vignette.
- 0.5.29 (2026-10-20): `morph.dragging` stuck true = dead mini-player (the player sat at its mini end still
  "interactive", looking exactly like the mini-player) AND live −10/play under the tabs (`controlsActive`). Cause:
  mini-player up a little then back down switched to the dismiss slide mid-gesture and never settled the morph.
  Every gesture that calls `morph.dragBy` must end in `morph.settle` — a gesture that started on the morph stays
  on it; `PlayerScreen` settles on dispose (page gone mid-drag, e.g. turning to fullscreen). Repro: adb
  `input motionevent` DOWN on the mini, MOVE up ~70 px, MOVE down past the start, UP; then tap a tab.
- 0.5.30 (2026-10-23): search history (`SearchHistory.kt`, local prefs "search", newest first, 50 max, case-
  insensitive dedupe; recorded by `SearchState.submit`). Shown while the field is focused (filtered by what's typed)
  and on the page before any search; tap = search, X = remove, "Clear all". The keyboard closing (Back) drops the
  field's focus (`isImeVisible`) so the results come back.
- 0.5.31 split screen (2026-10-23): portrait-locking in multi-window letterboxed the app (grey bar, black sides)
  whenever its pane was wider than tall. `OrientationController` follows `addOnMultiWindowModeChangedListener`:
  in multi-window it requests UNSPECIFIED and the app takes the pane's shape; leaving restores the usual lock.
  Fullscreen there fills the pane (`showsFullscreen`): on by itself in a wide pane, the button / swipe up / Back
  toggle it (`paneFullscreen`, reset when the pane changes shape or the player closes); never in audio only.
  The portrait stage stays within 60% of the window's height (`StageMaxHeightShare` → `PlayerState.stageFloor`,
  set from the window in MainActivity; tall videos pillarbox) so a short pane keeps the details. Test on the
  emulator: hold-swipe into Recents → app icon → Split screen; drag the divider (adb `input motionevent`).
- 0.5.32 player bar reach (2026-10-25, Derek picked mockup A "Lift" in `docs/design/player-bar-reach.html`): the open
  player's bar is a size up and lifted toward the thumb — 264×72 (`PlayerBarHeight`), play 120×60, ±10 60, icons 30 dp,
  its bottom `PlayerBarLift` 36 dp above the tab bar's. The tab bar's slot never moves: the bar grows upward in its
  `layout` and lifts by a graphicsLayer translation (touches follow) on a back-out ramp (p 0.22–0.92, small overshoot)
  that lags the narrowing. Player `bottomClearance` and the comments step-down include `PlayerBarRaise`. Burst bubble
  sits 10 dp above the lifted bar.
- 0.5.33 bubbles (2026-10-25, Derek's recording 6410.mp4 in Launchii): MainActivity is `singleTop`, NOT singleTask.
  singleTask gave a bubble the app's one task: on the phone, tapping Skipii's Home icon while it was bubbled pulled
  that task full screen and left the bubble blank; on the emulator, bubbling a running Skipii got the task killed by
  System UI. Now a bubble gets its own task, and the app keeps ONE window itself: a new MainActivity
  `finishAndRemoveTask()`s the previous one (`MainActivity.current`), so bubbling moves Skipii into the bubble and
  opening it from Home closes the bubble. Playback carries on: `PlaybackService.onTaskRemoved` only pauses + stops
  when the open window's task (`MainActivity.openTaskId`) is gone from `appTasks` (a real swipe from Recents or a
  dismissed bubble); logs "an older window's task was removed … playing on". The new window starts on Home with the
  mini-player (page state isn't carried over). Verified on skipii_qa release build; not yet on the phone.
- 0.5.34 everything in the bar (2026-10-25, Derek picked "A · Key" in `docs/design/player-bar-bloom.html`, v2: speed
  and audio only stay in the action row): bar = −10 · play · +10 · ⋮ (322×72, `CompactBarWidth`). `PlayerBarState`
  (PlayerBar.kt) holds three 0…1 Animatables — `tools` (dome 380×252, four tools on an arc: Quality, PiP,
  Fullscreen, Next), `list` (quality list in the bar, Auto + every height, check lands then folds after 420 ms) and
  `scrub` (bar grows to 340×112, play stretches into a 316 dp chapter track: chapter slits, SponsorBlock marks,
  knob 1:1 under the finger, seek on release, a tick per chapter edge). NavPill's size (`playerBarSize`, layout)
  and outline (`playerBarShape`, graphicsLayer shape+clip+shadow) follow them per frame on top of the morph.
  ONE gesture handler (`playerBarGestures`, Initial pass so a gesture it takes cancels the buttons' clicks):
  sideways on play = scrub; up/down = dome/list follow the finger, release settles with velocity (dismiss from
  75%, open from 35%, flick 1.6/s); hold at rest = bloom, slide onto a tool, release picks. The bar resizes under
  the finger, so movement is summed from each change (position − previousPosition), never from the first touch.
  Tools ride an arc whose radius shrinks with the dome (never clipped). ⋮ turns into ✕. Closes on ✕, Back, a tap
  anywhere outside (MainActivity scrim), and when the player collapses / goes fullscreen / opens a panel. Next =
  queue first, else the first of More videos. Chapters come from NewPipe `streamSegments` (`VideoDetails.chapters`).
- 0.5.35 bar punch list (2026-10-25, Derek): bar = audio only · −10 · play · +10 · ⋮ (play dead centre; 48 dp side
  slots, 372 wide — wider than the tab bar, it scales down on narrower windows). Speed and audio only left the action
  row (signed out there's no row): audio only is the bar's left slot, speed is a dome tool whose panel is the existing
  ruler (`SpeedPanelContent(inBar = true)`) inside the bar. Dome tools: Speed, Quality, PiP (if supported),
  Fullscreen, Next ONLY while the queue has something; spread evenly on the arc. Tools never fly out of play: each
  waits at its spot and pops in once the dome has grown past it (`toolRevealAt`). Panels and the scrub track are
  never narrower than the rest bar (380; track 348). Shadow: 12 dp elevation with FULL black ambient/spot colours —
  Android already scales them to ~4%/19%, so the old 0.10/0.12 alphas were invisible (white on white). Chapters:
  NewPipe only reads description chapters; YouTube's auto chapters (`engagement-panel-macro-markers-auto-chapters`)
  come from `CommentFeed.parseChapters` on the watch `next` page the comments already load (`chapterRenderer`
  {title, timeRangeStartMillis}; tested by `ChaptersParseTest`), merged into details when NewPipe had none.
- 0.5.36 (2026-10-25, Derek): the resting bar is 15% smaller (316×61: play 102×51, ±10 51, sides 41, gaps/inset 5 —
  `PlayerBarPadding`; tabs keep `BarPadding` 6) so opening it reads bigger; dome/panels/track keep their sizes.
  Audio only has NO video space on the open player: `VideoStage`'s `fold` (spring, critically damped) closes the
  stage's layout height to 0 (picture fading + lifting, clipped while folding), scaled by `ramp(progress, 0.8)` so a
  swipe down unfolds it again and the thumbnail still lands in the mini-player. Swipe the details to minimize then.
- 0.5.37 progress (2026-10-25, Derek picked A "Inside" in `docs/design/player-bar-progress.html`): bar 10% taller —
  row `PlayerRowHeight` 67 + `PlayerProgressRoom` 8 = `PlayerBarHeight` 75 (316×75 at rest). `BarProgress` (PlayerBar.kt)
  draws a 3 dp hairline under the row (row width − 20 dp each side, 5 dp from the bottom): chapters as slits, SponsorBlock
  marks in their colours, fill from `rememberPlayedFraction`. Scrubbing swells THAT line into the 348×40 chapter track
  (it no longer grows out of play). Play is a plain full-primary button now (supersedes 0.5.27's play-pill progress fill).
  Dome 262 tall, arc centre 80 dp up, so tools clear the taller row.
- 0.5.38 (Derek): 8 dp `PlayerTopRoom` above the row so the buttons have as much room above (8 + 5 inset) as below
  (5 inset + 8 hairline room): bar 316×83. Hairline 10% smaller: 248×2.7 (inset 34). Dome 270, arc centre 88 up.
- 0.5.39 (2026-10-25, Derek picked A "Card" in `docs/design/player-bar-row.html`): the dome is gone. The ⋮ key / hold /
  swipe up opens a short rounded card (`CardWidth` 380, `CardHeight` 160 above the resting bar's bottom, 32 dp corners)
  with the tools as 58 dp circles in ONE straight row (`rowSpot`: evenly across 348 dp, centred 113 dp up; pop in left
  to right). The card also reaches `CardBelow` 24 dp under the resting bar (`playerBarBelow`; NavPill places the bar
  that much lower and measures its contents without it, so the row and hairline never move) — chapter · time sit
  there, centred under the progress line. (`PlayerBarState.dome` → `card`, `BarDome` → `BarCard`.)
- 0.5.40 (Derek): while scrubbing, the time sits on the LEFT above the track (a right thumb hid it on the right);
  the chapter moved to the right, end-aligned.
- 0.5.41 (2026-10-26, Derek): over a video the status bar is pitch black with white icons, in every theme mode.
  `PlayerScreen` draws a black strip the status bar's height (alpha `ramp(progress, 0, 0.9)` × (1 − audio-only `fold`,
  now hoisted out of `VideoStage`)) and sets `StatusBarOverVideo.on` (Theme.kt), which `SystemBars` reads for the
  icon colour. Audio only and the pages keep the page look. 0.5.42: the strip sits OUTSIDE the morph's clipped frame
  and fades across the open — inside the frame it slid in with the card (Derek disliked it). 0.5.43/0.5.44: the fade
  starts only once the video's top edge is 25% of the way up the screen (`StatusBlackFromUp`; its p from
  `miniThumb.top` → `stage.top`), black by p 0.9.
- 0.5.45 scrub preview + cancel (2026-10-26, Derek): while scrubbing, the frame the scrub would land on floats 12 dp above
  the bar over the knob (kept within the bar's width): YouTube's storyboard sprites (NewPipe `previewFrames` →
  `VideoDetails.storyboards`, `Storyboard.frameAt`), sharpest level, a smaller "quick" level prefetched whole as a scrub starts
  and shown while the sharp sheet loads (`StoryboardSheets`, ≤16 decoded, via Coil). Swiping up off the track brings out a
  Cancel pill over the bar (`PlayerBarState.cancel` follows the finger 24 → 92 dp up; armed at 92, disarms below 78); armed
  = full primary + haptic, the frame washes out (an opaque wash, never layer alpha — the page showed through) and the
  landing spot holds still; letting go there drops the scrub (no seek). `ScrubOverlay` (PlayerBar.kt), placed by NavPill
  outside the bar's clip like the burst bubble; a scrub whose pointer vanishes is dropped (`endScrub`, finally).
- 0.5.46 (Derek, 6434.png): Cancel sits ABOVE the preview frame (10 dp over it, centred on it; just over the bar without a
  storyboard — `cancelRaise`) and arms only when the finger reaches its bottom edge (bar-local y ≤ −cancelRaise; disarms
  14 dp below); it fades in from 24 dp up, the frame no longer lifts. Shadows: each piece is ONE graphicsLayer holding its
  shape + clip + shadowElevation + alpha. A fade on an outer layer around a separate `.shadow()` layer crops the shadow to
  a hard-edged box (the half-faded Cancel showed one) — never pair layer alpha with a nested shadow.
- 0.5.47 (2026-10-26, Derek): the scrub knob sits UNDER THE THUMB — the track (centred in the bar) maps straight onto
  the video (`landingAt`), so a scrub starts wherever the finger is (supersedes "knob from the current position + delta").
  While scrubbing, "now" is a pin (primary dot ringed in the bar's tone on a thin stem through the track), played is
  solid primary up to now and the stretch the scrub would jump over is primary at 45%; the time row adds the jump
  ("+6:33" / "−5:02", primary). Chapters: with chapters, the card's bottom strip (`cardBelow()` 46 dp, else 24) is a
  Chapters button (≡ chapter · time ⌃) opening `BarPanel.Chapters` — `BarChaptersList`: every chapter with a storyboard
  thumb from its start (`StoryboardThumb`; `StoryboardSheets` now shared via `rememberStoryboardSheets`, 24 kept), title,
  start time, current filled; opens scrolled to the current one; tap = seek + fold after 420 ms. Inside the rows the list
  scrolls (gesture mode 4); pulled down from its top it closes the panel. `PlayerState.seekTo` on an item that isn't
  known seekable yet (restored, not prepared) uses seekTo(currentIndex, ms) — Media3 silently drops a plain seek then
  (scrubs/chapter taps did nothing until play).
- 0.5.48 (2026-10-27, Derek): a scrub starts from a sideways drag ANYWHERE on the resting bar (not only play; the
  buttons still get taps — nothing is taken before touch slop). While scrubbing the whole bar lifts `ScrubLift` 56 dp
  (NavPill's layer translation, `playerBarScrubLift`, so touches, the preview and Cancel follow) and its shadow deepens
  12 → 20 dp (`playerBarElevation`): the track sits clear of the thumb, which keeps scrubbing in the space below.
  Cancel's fade follows the finger's own travel since the scrub began (summed deltas; bar-local heights move with the lift).
- 0.5.49 bot check, part 2 (2026-10-27, Derek's 5G screenshot): the error means ANDROID was refused AND `PlayerFallback`'s
  VISIONOS stand-in was refused too. A refused extractor VISIONOS request (its only stream source) used to be silent: the
  extractor played ANDROID's 360p combined itag 18 with no word. `PlayerFallback` now watches that request too
  ("bot check on VISIONOS for …", `BotCheck.noteRefused`); `StreamCache.getOrLoad` turns "refused + no separate streams"
  into `StreamsRefused` (nothing cached). `BotCheck.retrying` (YouTube.kt) retries after 3 / 8 / 20 s with the spinner
  and a note under it ("YouTube is checking this connection. Trying again…", `BotCheck.waiting`), then gives up: the 360p
  combined stream if there was one (`keepRefused`, 10 min, never returned by getOrLoad), else the error. Used by
  `YouTube.details` and `StreamRecoverer`; `onAddMediaItems` uses `withoutWaiting` (a restored item resolving after its
  retries hijacked the video just opened). No third client exists (probed 2026-10-27): TVHTML5_SIMPLY / MWEB links need the
  player JS for `n`, which extractor 0.26.5 (and dev without an external JS engine) can't run; ANDROID_VR 403s past chunk 1.
  Real fix still open: PO tokens / running the player JS (WebView). Test by forcing refusals in `PlayerFallback`.
- 0.5.50 Shorts (2026-10-28, Derek; the idea is essopsp's PR #10, credited in README, code written fresh). `Shorts.kt`.
  Feed = `InnerTube.shorts`: the reel sequence (reel/reel_watch_sequence, `reelSequenceParams` = hand-encoded ReelSequence
  protobuf) after a seed that plays first: signed in, the first short on Home; else/none, a random one of the first 10 of a
  public "shorts" search — the sequence works anonymously (probed 2026-10-28), so signed out there's a generic feed (Derek).
  Parser tested by `shortsSequence` (reel_sequence.json, real anonymous capture). Shorts run on their OWN players (Derek:
  "pause it, restore on leave"): entering pauses the app's video (no mini-player on the tab), leaving plays it again if it
  was playing (`resumeMain`). `ShortsState` keeps a pool of 4 ExoPlayers (`ShortPlayer`: `YouTubeMediaSourceFactory`, now
  internal, + `SyncedRenderersFactory`, loops, 20 MB / 180 s buffer) for the short before, this one and the two after, each on
  its page's own TextureView (`VerticalPager`, beyondViewportPageCount 1, so the neighbour's first frame is live mid-swipe).
  Preloading (Derek: "if the current video is fully loaded, start loading the next"): the next short prepares only once
  the current one is `loaded` (buffered to its end, or capped with ≥30 s ahead), the one after only once the next is;
  details/streams (`YouTube.details`) for the next three once this one's are in. Logs "shorts: loading <id> (on screen|next|
  after next)". Leaving releases the players (feed and spot kept); background pauses (`setForeground`). 403 → fresh links once.
  Signed in: like / subscribe (`InnerTube.videoState`), history start ping only (no watch-time pings). Tap = pause (own tap
  detector: detectTapGestures took the down and a quick flick came out as a pause).
  The bar (Derek's mockup, iterated 2026-10-28): the tab bar turns into ‹ + a pill of dark frosted glass along ONE progress
  (`shortsMorph`, 620 ms linear in, 460 ms `ShortsExitEasing` out, everything moving from the first frame — the first cut
  waited ~300 ms on the tab glide and felt slow). NavPill: `shortsTabDrop` / `shortsHomeFade` / `shortsBarFade`, tabs off
  while shown. `ShortsBar`: ‹ 50 + gap 8 + pill 236, 50 dp tall, centred, bottom = tab bar's bottom; pill = Like ·
  Comments · Share · channel avatar (+/✓ badge; tap subscribes, signed out a note). ‹ and Back return to the tab Shorts
  was opened from (`shortsFrom`). Glass = One UI Launcher's recipe on the live frame: each page's frame sampled 40 px wide
  (TextureView.getBitmap, ≤30/s while under the bar, once for a waiting short), 3×2 box blur, saturation 1.25 + Samsung curve
  (15–255 → 53.5–232) as a ColorFilter, under #252525 at 38% (Derek: dark, more transparent); per page so mid-swipe each short
  shows through its own half. No outline (rule 7). Icons are the mockup's own paths, centred by VISUAL MASS (silhouette
  centroid, `Mass`; Derek: box-centred "doesn't look centered"); the comment bubble only halfway, the avatar as drawn.
  Progress = 2.5 dp line on the screen's bottom edge (out of the pill: it weighed the pill down). Video full-bleed under both
  system bars (`StatusBarOverVideo.shorts`: white icons on both), the page vignette hidden. Comments = `CommentsPanel` from
  42%; the bar steps down out of its way; Back closes it. Five tabs: active weight 3.5 so "Subscriptions" fits.
- 0.5.51 Shorts flow (2026-10-29, Derek: "taking too long to load every single video. It's not flowing"). Measured with
  "shorts: <id> playing N ms after coming on screen (<what was ready>)": nothing ready 3.6 s, links only 1.9 s, first frame
  ready ~0 ms. Causes: links (NewPipe extraction, 2–3.5 s) fetched only after the current one's; the next short loaded only
  after the current was COMPLETE (most get swiped first). Now: links for the next 5 (+1 behind), 3 at a time, nearest first;
  `YouTube.details(id, wait = false)` (no bot-check waits in Shorts); the next two load a 5 s preview (`CappedLoadControl`,
  `capMs`) once the short on screen has played 1 s and has 5 s ahead, each in full once all before it are; `poke()` acts on
  player/links events at once; `tick()` never nests (ExoPlayer notifies listeners inside prepare(): doubled prepares).
  Fixed quality, no adaptive ladder (a switch stalled playback): `ShortsBank.tracks` = H.264 ≤720p by the SHORT side (720×1280)
  + M4A. Note `StreamSelection`'s 1080 cap is on height, so vertical videos in the main player still top out at 854 tall.
  The BANK (`ShortsBank.kt`, Derek: "always keep 10 shorts in memory even when app is closed … once viewed, forget it and
  load more"): RAM can't outlive the app, so the next 10 unseen shorts are kept WHOLE ON DISK (SimpleCache in
  cacheDir/shorts-bank, NoOpCacheEvictor; index + manifests + details in filesDir/shorts_bank.json, with the feed's next
  token). Every Shorts player reads through that cache (DASH manifests whose stream URLs are the cache keys), so a banked
  short plays with no request at all. `ShortsState` is one per process (`SkipiiApplication.shorts`, MainScope; the shell
  calls leave() on dispose) and `fillBank()` runs every 1.5 s from 3 s after start: downloads the next unseen short in 1 MB
  ranged pieces, one at a time, only while the connection is free (on Shorts: on-screen short started + previews loaded;
  elsewhere: the app's video isn't buffering, `mainBusy`). Seen = forgotten once its player holds it; bytes no player holds
  are dropped (`cleanup`). A banked short that errors plays live instead. Measured: the bank fills in ~1 min (1–38 MB each,
  ~135 MB); after a force-stop, every banked short starts in 0–36 ms. Comments: two requests on tap (~1–2 s); now
  `CommentFeed.prefetch` as each short comes on screen (73 ms to open). Nothing else starts until the on-screen short has
  played 1 s. `prewarm()`: with the app open and Shorts not, one player sits ready (paused, no surface) on the bank's next
  short, so opening the tab plays in ~25 ms (was 1–2.4 s); released in the background. Leaving Shorts moves past the short
  just seen, so the tab reopens on an unseen one. "shorts: <id> stalled at Ns (M ms loaded ahead)" with plenty loaded is
  the EMULATOR's c2.goldfish.h264 decoder falling behind (EventLogger: droppedFrames 50; happens with no other player and
  with the glass sampling off) — judge stalls on the Pixel, not the emulator.
- 0.5.52 (2026-10-29, Derek): ‹ left Shorts slowly (the Back gesture didn't): `leave()` released all four players on the
  tap, and ExoPlayer.release() blocks until each decoder is shut (heavier with the Pixel's hardware decoders; the system
  back animation hid it). Now leave() only pauses and detaches them; they're released one a frame after the exit animation
  (`retired`, `retiring`), and the player of the short the tab reopens on stays paused (instant reopen). Never release
  players on a tap. The progress line was hidden by the bezel/rounded corners: 4 dp off the bottom edge and inset by the
  display's bottom corner curve at that height (`bottomCornerRadius`, Android 12+ RoundedCorner) + 12 dp, rounded ends.
- 0.5.53 (2026-10-29, Derek: tapping the channel gives two options, subscribe and go to channel). The bar's channel button
  opens `ShortsChannelMenu`: a card of the bar's dark frosted glass (darker tint, 62%, so words read; `drawFrost` /
  `framesUnder` now shared with the bar), right edge on the pill's, 10 dp above the bar, growing from the button: the
  channel's name, Subscribe / Unsubscribe (signed out: the sign-in note), Go to channel. A tap elsewhere (consumed), Back,
  or the next short closes it. Go to channel = the app's channel page over Shorts (`showChannel`); the short pauses
  (`ShortsState.cover`), the glass bar steps aside, status icons follow the page; Back returns to the short. A video opened
  from that page leaves Shorts and plays in the app's player.
  0.5.54: its buttons did nothing on the phone. The close-on-outside-tap catcher wrapped the card, so it saw every touch
  (a parent's Main pass) and closed the card on touch-down before a row's click; now it's a layer BEHIND the card (a hit
  sibling stops the ones below) and the card swallows its own touches. Test menus with a tap ~0.5 s after opening.
- 0.5.55 self-update (2026-10-29, Derek; GitHub issue #13): `AppUpdate` (Updater.kt) asks the GitHub API for the latest
  release at most once a day (each window start; a failed check retries after 1 h). If its Skipii.apk is newer than
  `BuildConfig.VERSION_NAME`, Home's header shows an Update pill left of the profile picture (`UpdateAction`); otherwise
  nothing. On an unmetered network the APK is fetched ahead. Tap = download (fill + %, size and the asset's sha256
  `digest` checked) → PackageInstaller session (`USER_ACTION_NOT_REQUIRED` on 12+). Not yet allowed to install apps →
  Android's "Install unknown apps" page, and the install carries on on return (`onWindowResumed`). The first update from
  a Drive/Files install asks once; after that Skipii is the installer of record and updates silently: the app just
  closes, and `UpdateReceiver` (MY_PACKAGE_REPLACED) posts "Skipii updated to X · Tap to open" (not when Android's
  own dialog was shown, which offers Open). Releases MUST go through scripts/publish-apk.sh (tag v<versionName>, asset
  Skipii.apk, signed with this Mac's debug key; another key = INSTALL_FAILED_UPDATE_INCOMPATIBLE). Logs "update check: …"
  / "update: …". Tested on skipii_qa: a 0.5.0 build found v0.5.54 and installed it silently (adb-installed, so no
  prompt); notification via a seeded `installing` pref + reinstall; Retry via a fake 9.9.9 release (downgrade refused).
- 0.5.56 (2026-10-29, Derek, from GitHub issues): Shorts can be turned off (#21): `ShortsSetting` (Shorts.kt, prefs
  "playback"), a card in the account sheet above SponsorBlock. Off = no Shorts tab (NavPill shows four, selected weight 2.2
  as before 0.5.50), the bank loop idles, `ShortsState.turnOff` drops the feed + waiting player and `ShortsBank.clear()`
  deletes the banked shorts. Vertical videos (`videoAspect` < 1) go fullscreen UPRIGHT (#20/#22): `OrientationController`
  `portraitFullscreen` (button / swipe up / ⋮ → Fullscreen); turning the phone sideways makes it ordinary landscape
  fullscreen (the flag drops), turning back exits; Back / swipe down / exit button leave it. Share (#19) is an `ActionPill`
  after Save (signed out it's the whole row, so the action row always shows now); `shareLink` (UiKit.kt) is shared with
  the long-press sheet and the Shorts bar. Age-restricted videos (#14) still can't play: stream extraction is anonymous
  (cookies only go on InnerTube browse/next/pings), every anonymous client answers LOGIN_REQUIRED, and the clients that
  would accept the account need the player JS (signature + `n`), which extractor 0.26.5 can't run (same open item as 0.5.49).
- 0.5.57 (2026-10-29, Derek, from GitHub issues): the fullscreen quality sheet scrolls (#1: in landscape only the first
  three rows fit). Save to playlist (#12, signed in): `InnerTube.saveChoices` (playlist/get_add_to_playlist →
  `playlistAddToOptionRenderer`s, Watch later first, `containsSelectedVideos`; falls back to the Library's playlists with
  membership unknown), `setInPlaylist` (browse/edit_playlist, Watch later uses it too), `createPlaylist` (playlist/create
  with the video). State + writes in `PlayerState` (`openPlaylists`, a closing sheet never cancels a write; the answer
  also sets `inWatchLater`); `SaveToPlaylistSheet` (Sheets.kt): rows with a filled check, New playlist (name + Private /
  Unlisted / Public). Opened from a Playlist pill after Save and the long-press "Save to playlist". NOT verified: any of it
  signed in (`SaveChoicesParseTest` is hand-written in the web answer's shape, not a capture — replace it with one).
  Fullscreen brightness / volume (#3, #6; `FullscreenSliders.kt`): vertical drags starting on the left 35% set the
  window's brightness (never the system setting; back to the system's when fullscreen closes), on the right 35% the media
  volume (whole steps, no system UI); full video height = full range; a glass level pill on that side, fading 700 ms after.
  The middle keeps swipe down to exit (now in the same handler, 120 px or 1400 px/s). Starts within 28 dp of the top/bottom
  are left to the system. Nothing taken before touch slop, so taps and double-tap seek are untouched.
- 0.5.58 (Derek: "the brightness control isn't very good"): it worked on the LINEAR brightness a window sets, so the top
  half of a drag barely changed anything, everything happened in the bottom third, and the pill disagreed with the system
  slider (emulator default 0.40 linear = 82% on Android's slider, the pill said 40%). Levels now go through Android's own
  slider curve (`toSlider` / `fromSlider`, SettingsLib BrightnessUtils' HLG constants; `BrightnessCurveTest`); the start
  is the system setting ((n − 1) / 254, which adaptive brightness writes into too).
- 0.5.59 (Derek: "needs two full swipes to go from the upper end to the bottom"): a swipe over 40% of the screen's height
  (`SwipeRangeShare`) now runs the whole range, brightness and volume alike (was the full height).
- 0.5.60 (2026-10-29): a new version checks for updates on its first start (`KEY_CHECKED_BY` in Updater.kt). Installing
  over the app keeps the daily timer, so a build installed from Drive showed no Update pill until the next day. (0.5.60 on
  Drive, the same code as 0.5.61 on GitHub, so Derek could try the Update pill.)
- 0.5.62 (Derek: the Shorts ‹ looked shifted right): an open chevron reads as the triangle it outlines, so `Mass.back` is
  that triangle's centroid (12.97), not the stroke's (11.6): the glyph sits ~1.2 dp left of its box-centred spot.
- 0.5.64 RTL phones (2026-10-30, a user's Arabic phone, screenshot 6484.jpg; Derek: "UI elements should be where the
  English version has them"). The app is `supportsRtl="false"`: the layout is the English one in every language (no
  mirroring — 0.5.63 mirrored the pages and was rejected). With it on, Compose mirrored Rows/alignments/`offset {}` but
  not `place()`, drawing or pointer x, so the Shorts glass and its buttons disagreed. Text still runs in its own
  direction: `OwnDirectionText` (Theme.kt, merged into `LocalTextStyle`; text fields merge it into their own style) =
  `TextDirection.Content` + `TextAlign.Left`, so an Arabic title is right to left (punctuation in place) but left-aligned
  like English. Never pass a typography style to a Text (it would drop that); use `TextAlign.Right`, not `End`, for a
  right-hand label (End follows an Arabic text's own direction). Numbers in labels use Latin digits (`Locale.US` in
  formatDuration/formatCount; the default locale gave "١,٢M"). Lines joined with " · " use `joinDots` (each part a bidi
  isolate: an Arabic channel name pulled the next "2.4" into its run, "2.4 قرآن كريم M views"). ONE exception Derek allowed
  once it was confirmed as the norm (Android's own Settings in Arabic): settings switches (`SettingSwitchRow`, Sheets.kt) sit
  LEFT of their words on an RTL-language phone (`rememberRtlLanguage`, from the locale) and are the mirrored switch. Test: `adb shell cmd locale set-app-locales com.skipii
  --locales ar-EG` (back: `en-US`).
- 0.5.65 (2026-10-30, GitHub #24): a tall empty gap under Appearance's mode chips on a big font / display size. The chips sat
  in a plain Row: the last one (AMOLED) got only its padding's width and its label wrapped a letter a line. The row now
  scrolls like the SponsorBlock and theme rows, labels one line. Any row of chips scrolls (or wraps) — never a bare Row.
  Test: `adb shell settings put system font_scale 1.3` + `adb shell wm density 500` (back: 1.0 / `wm density reset`).
- 0.5.66 feed cards (2026-10-31, Derek): thumbnails sit 11 dp from the screen's edge, half the old 22 (`VideoCard`: card
  6 dp in, 5 dp padding, thumbnail radius 23 to stay concentric with the 28 dp card). `CardMeta`: "Channel · views · age"
  stays one line when it fits; when it doesn't (narrow phones, big fonts; measured with `rememberTextMeasurer`), the
  channel gets its own line and views · age go under it (18 sp line height). Test: `adb shell wm density 480` (360 dp).
- 0.5.66 What's new (2026-10-31, GitHub #30): the Update pill opens `WhatsNewSheet` (Updater.kt): the notes of every
  release newer than this build up to the latest, newest first (version headings only when there are several), the
  Update button pinned under them (fills with the download; "Try again" after a failure). `AppUpdate` now reads the
  releases LIST (`parseReleases`, drafts/prereleases skipped) so a phone that skipped versions sees all their notes;
  `parseNotes` keeps "###" headings and "- " bullets only, stops at a "---" line (the web page's install help), strips
  bold/code/links. Notes live in CHANGELOG.md: every change people would notice goes under "## Unreleased" (### New /
  Improved / Fixed), written for users; `publish-apk.sh` posts that section as the release notes, renames it to the
  version (commit CHANGELOG.md after), and refuses to publish with no notes. Releases before 0.5.66 only say "Install
  Skipii.apk…", which parses to nothing (the sheet says no notes were published). Tested: `AppUpdateTest`; live check
  against GitHub; the sheet on skipii_qa with a seeded release (9.9.9 + 9.9.8 notes in prefs "update").
- 0.5.66 fullscreen quality (2026-10-31, GitHub #25; Derek picked A "Drop" in `docs/design/fullscreen-quality.html`): in
  fullscreen the quality pill opens `QualityDrop` (VideoView.kt), not the sheet (it covered the whole video): a 184 dp card
  of dark glass hanging 8 dp under the pill, right edges aligned, popping out of it. Auto + every height with its tag, 38 dp
  rows, scrolls when taller than the room above the scrubber (`DropBottomReserve`), opens scrolled to the chosen row. A
  pick lands the check, folds after 420 ms. Tap outside (a layer BEHIND the card, consumes the whole gesture) or Back
  closes it; the controls don't auto-hide while it's open. Portrait keeps the sheet. Verified on skipii_qa: scroll (no
  volume slide), pick → "video itag 298 (720p)", outside tap, Back stays in fullscreen.
- 0.5.67 controls on the video (2026-10-31, Derek): `PlayerControls` (PlaybackModes.kt, prefs "playback" `controls_in_bar`,
  default the pill) picks where the open portrait player's controls live; a chip card in the account sheet ("Player controls":
  Playback pill / On the video). On the video: NavPill never morphs (its morph reads go through `progress()`, 0 in this mode,
  `controlsActive` false) and MainActivity steps the tab bar down along `morph.progress` (0..0.5); `bottomClearance` drops the
  bar. `VideoContent` shows the fullscreen overlay in portrait too. The overlay (both modes, fullscreen included) is drawn like
  the pill: `OverlayTile`/`OverlayPill` on `surfaceVariant` (full primary while a mode is on), ±10 `OverlaySeek` tiles, play a
  full-primary 2:1 capsule (`OverlayPlay`); top row audio only (portrait) · speed (`SpeedSheet`, `PlayerSheet.Speed`) ·
  quality · PiP; bottom row time · chapter · Ask · Next (queue) · fullscreen. Portrait has no inset scrubber: the stage's bottom
  edge is the playback head (`Modifier.videoEdge` on an unclipped box around VideoStage's stage, zIndex over the details so the
  knob overhangs): 3 dp line, chapter gaps, SponsorBlock marks, primary knob 5 dp (7 with controls, 9 scrubbing). Grab = the
  bottom 36 dp, Initial pass: sideways anywhere, any direction within 28 dp of the knob (so it beats the minimize drag); seeks on
  release, ticks per chapter; `EdgeScrubPreview` shows the storyboard frame + time over the knob, the overlay fades meanwhile.
  Audio only doesn't fold the stage in this mode: `AudioOnlyStage` keeps its (restyled) controls plus audio only / speed tiles.
  Verified on an emulator (debug): setting, tab bar away/back, edge scrub (seeked to the landing time), audio only, fullscreen, speed.
  0.5.68 (Derek): play on the overlay is a full-primary CIRCLE (`OverlayPlay(size)`: 66 dp portrait / audio stage, 78
  fullscreen), not the pill's capsule. Fullscreen's `Scrubber` is drawn like the portrait playback head (3 dp, white 32/45%,
  primary played + knob, a gap per chapter cut with BlendMode.Clear on its own offscreen layer).
- 0.5.69 (2026-10-31, GitHub #31): fullscreen's speed pill opens `SpeedDrop` (VideoView.kt), the quality card's twin: presets
  0.5–3× (`SpeedPresets`), "Normal" on 1×, a ruler speed that isn't a preset gets its own "Custom" row, and an "Every video" row
  = Remember (toggles, stays open). Both cards share `OverlayDrop` + `dropShown` (each card's state starts over per opening);
  `VideoContent`'s `drop: DropKind?` says which is open. Portrait still opens the ruler sheet (`SpeedSheet`).
- 0.5.69 (2026-11-01, GitHub #33, @BaooRaami): the comments panel lives inside the morph's frame, so swiping the video down
  shrank it into the mini-player card and it was still open on the next expand. Now (PlayerUi.kt) it rides and fades like the
  details (same alpha ramp + translation under the video), the details under it stay hidden while p < 1 (no see-through), and
  `state.sheet` is cleared once `showDetails` goes false. A short drag that springs back keeps it open. Checked on skipii_qa.
- 0.5.70–0.5.72 (2026-11-01, Derek): Save to playlist is always exactly as tall as the comments panel rests (`panelRestTop`,
  PlayerUi.kt: just under the portrait video; MainActivity passes window height − that); the list scrolls inside. The size
  goes on the sheet's CONTENT (`height`, minus the 48 dp handle and the nav bar), never on ModalBottomSheet's modifier — M3 1.3
  computes its resting spot from the constraints after that modifier, so a capped sheet hung from the top with its bottom cut
  off (0.5.70). A fixed height, not a max: sized to its content it set off for the spinner's height and changed course when the
  playlists arrived (Derek's 6526.mp4 "hiccup", 0.5.71). The action row has no Watch later pill any more (0.5.72; Derek: keep
  only Playlist, whose first row is Watch later); `inWatchLater`/`toggleWatchLater` are gone, long-press "Save to Watch later" stays.
  0.5.73: no scrim (`scrimColor = Color.Transparent`, the video stays bright like with the comments; an outside tap still closes).
  Picking: Save's `Flourish.Drop` on the row icon, the circle fills (`squishOn`) and the check springs in. The sheet is its own
  window, so the player's `ActionMessage` was hidden under it: `SheetMessage` shows `actionMessage` at the sheet's bottom, over the list.
- 0.5.74 hold for 2× (2026-11-01, Derek, GitHub #11/#26/#32/#36): a finger held still for the long-press timeout on the
  video's right 40% (the double-tap seek side; portrait + fullscreen, both via `VideoContent`'s one tap handler) plays at
  `PlaybackSpeed.HOLD` until it lifts (`PlayerState.startFastHold`/`endFastHold`: old speed back, paused again if it was; never
  saved/remembered; skipped if the next video started mid-hold, SpeedKeeper already set its speed). LONG_PRESS haptic, controls
  hide, `FastHoldPill` ("2× ▸▸", the seek pill's glass) at the top. Moving before the timeout keeps the old gestures (volume slide,
  swipes, scrub take it); once held, the hold consumes every move (Main pass, before fullscreenGestures / the stage's draggable),
  and the edge scrub (Initial pass) backs off while `holdingFast`. Not during a seek burst, an error, collapsing, idle/ended.
- 0.5.75 captions (2026-11-01, Derek: "build this" on `docs/design/captions.html`; Captions.kt + CaptionsUi.kt). Tracks come
  with the details (`VideoDetails.captions`): NewPipe's `subtitles` keeps each track ONCE, as TTML — the same link with
  `fmt=srv3` is fetched instead (srv3 = YouTube's XML, auto-generated "asr" tracks carry per-word `<s t>` offsets). The files
  need no sign-in or PO token (probed). `Srv3` parses (tested by `CaptionsParseTest` on real captures); `captionLinesAt`
  = the creator's cues running at t (3 at most). Auto-generated tracks show as YouTube does (Derek, 0.5.77, after word by
  word in 0.5.75 and a sliding roll-up in 0.5.76 were both hard to follow): `captionPages` pairs lines in order (a pause
  over 1 s or a sound ends a pair), both lines at once from the pair's first word, hard cut to the next pair, no animation
  at all; `captionPageAt` looks a page up. 0.5.78 (Derek: "both lines connect, no gap"): a page is ONE text (`CaptionText`,
  lines joined by \n, sounds italic by span) with a box per visual line, touching, as one Path filled once; a corner
  is round only where its line sticks out past the neighbour it touches (no notch, no darker seam). Word times only light the transcript. Pressing any captions button (bar tool,
  overlay CC tile) turns captions ON first (`turn(true)`), then opens the list (Derek: no second press).
  `CaptionsState` (PlayerState.captions): tracks, choice (track or track + `translateTo`), on, cues; lines load only while
  shown or the transcript is open. `CaptionSettings` (prefs "captions"): Show Never / Always / Foreign (default: on when
  the asr track's language ≠ the phone's), Look Skipii / Classic / Outline / Android's (`CaptioningManager` style + font
  scale), Size, and the language last PICKED (preferred next time). YouTube's own auto-translate (`tlang`) answers HTTP 429
  (probed twice), so translation is ML Kit on the phone (`CaptionTranslator`, a ~30 MB model per language, downloaded on
  first pick, English built in; ML Kit logs every line under tag "native"). It translates SENTENCES (lines grouped to . ? !,
  a 1.5 s pause or 5 lines) and shares each back over its lines by length (`shareOut`) — a lone asr line is half a
  sentence and read badly. `CaptionLayer` draws on the picture (VideoContent's aspect box + PiP), sized 6.5% of its height
  (9–20 dp) × size, a box per visual line; it re-reads the controller's position every frame while playing (the 250 ms
  poll is too coarse for words) and lifts 56 dp (72 fullscreen) while the overlay controls show, 50 dp over the Ask pill.
  Pickers share `captionOptions` (tracks, then "Translated on your phone": phone language, last picked, downloaded, More
  languages = all): the bar's `BarTool.Captions` → `BarPanel.Captions` (switch + rows + Transcript; scrolls like Chapters via
  `bar.panelList`; six tools shrink the circles, `petalPx`), the overlay's CC tile → `CaptionsDrop` in fullscreen /
  `CaptionsSheet` in portrait. Transcript = `PlayerSheet.Transcript`, a `PlayerPanel` (the comments panel's shell, now
  shared) with search, the current line's words lit, follow + "Back to now", tap to seek. Verified on skipii_qa (debug):
  tracks + transcript + seek, sheet, bar panel, word roll-up, ML Kit German download + translation, settings looks; release
  (R8): playback, tracks, model download + translated captions. ML Kit's `libtranslate_jni.so` (~16 MB per ABI) is the app's
  only big native code: release ships arm64-v8a + armeabi-v7a only, compressed (`useLegacyPackaging`): 17 MB APK, not 67.
  NOT verified: Derek's 5G (bot check: whether the VISIONOS stand-in carries the track list).
- 0.5.75 the bell (2026-11-01, Derek picked A "Split" in `docs/design/bell.html`; Bell.kt + NewVideos.kt). Bell on = the account's
  "All" for that channel and a phone notification per new video; off = "Personalized" (YouTube's default). `Bells` (prefs
  "bells") is the local copy: `learn` takes what a page says (`parseBell`: the subscribe button's
  `subscriptionNotificationToggleButtonRenderer`, current state's icon NOTIFICATIONS_ACTIVE / id 2 = All) from the watch page
  (`videoState`), the channel page (`channelHome`) and the whole subscriptions list (`InnerTube.subscriptions`,
  FEchannels + continuations, `syncIfDue` every 20 h from the worker); a page read within 30 s of a change doesn't overrule it.
  NOT subscribed, YouTube still sends the toggle on Personalized (next.json) — `learn` ignores it then. Writes:
  `InnerTube.setBell` → notification/modify_channel_preference with hand-built params (`bellParams`, YouTube.js's
  encoding: 1 Personalized, 2 All, 3 None; `BellTest` matches youtube.com's own items minus their field 10). Unsubscribing
  `forget`s; signing out `clear`s. UI `SubscribeWithBell` (player row + channel page, `wide`): Subscribed (inner corners 7) ·
  3 dp · bell key 48/64 dp growing out of it; on = full primary, round, Ring flourish; Subscribed still unsubscribes in one
  tap. Shorts' channel card: a 38 dp key at the Unsubscribe row's end. Turning one on needs notifications
  (`rememberBellToggle`: Android 13+ asks; turned off in Settings → that page opens). `NewVideos` (WorkManager, unique
  periodic "new-videos", 15 min, network): reads each belled channel's public RSS feed (no cookies) only up to the first
  video already seen (seen ids in prefs "bells" `seen:<id>`, 30 kept); a channel's first look announces only what went up
  after its bell did (`BellChannel.since`), nothing older than 3 days, ≤4 per channel per pass; Shorts (/shorts/ links)
  only while Shorts are on. YouTube's RSS feeds 404 on and off for hours (reported widely since Dec 2025; 4 of 5
  channels on 2026-11-01): a pass where a channel's feed failed fills those channels in from the first page of the
  account's Subscriptions feed (ONE signed-in request, only then; ages from "3 hours ago", `ageMs`; no Shorts there).
  Notification channel "New videos", thumbnail as big picture, tap → MainActivity
  (`takeVideo` → `NewVideos.opening` → `player.open`). Logs "bells: …" / "new videos: …".
  Verified on skipii_qa (debug, seeded prefs "bells"): worker run, 404 → "feed failed", notifications with thumbnails,
  tap opens and plays the video; the button's states / grow / revert-on-failure via a /tmp preview build (fake
  subscribed state, never shipped). Test the worker: delete `no_backup/androidx.work.workdb*` (run-as) and relaunch —
  WorkManager won't run periodic work early even with `cmd jobscheduler run -f`. NOT verified (needs Derek's account):
  bells read from his pages / FEchannels, `setBell` accepted, the Subscriptions-feed fallback, the Shorts card's key.
- 0.5.79 languages (2026-11-02, Derek; GitHub #23, Spanish users): Skipii in English + Spanish, Portuguese (BR, `values-pt`),
  French, Polish (0.6.9), German, Italian, Indonesian (`values-in`), Turkish, Vietnamese, Russian, Arabic, Hindi, Japanese. `AppLanguage`
  (Language.kt): the phone's language or a pick from the account sheet's Language card (first card; a drop-down, 0.5.80, each language
  named in itself). Android 13+ = the system per-app language (`LocaleManager`, `res/xml/locales_config.xml`, also in Settings ›
  Apps › Skipii › Language; Android recreates the window); below = prefs "language" + `attachBaseContext` wrap + `recreate()`.
  YouTube is ALWAYS asked in English (`hl=en`): parsers, the movie / members-only filters and bot-check detection read its
  English words; Google's sign-in page follows the app (`AppLanguage.webTag`), and outside English `InnerTube.home(null)` runs
  a parallel `FEwhat_to_watch` browse in `AppLanguage.youtubeHl` (bare tag, since InnerTube 400s on some region tags like
  `ar-SA`) to get YouTube's own localized Home category/topic chip labels (`localizedHomeChips`, matched by token protobuf
  `chipKey` so skipped chips like `Live`/`kind:4` and `Your custom feed` stay dropped while feeds and chip continuations stay
  `hl=en`). Skipii translates at DISPLAY: `formatCount`
  (suffixes from count_thousands…, the language's decimal mark, Latin digits; Japanese 万/億 via bool count_in_ten_thousands),
  `viewsLine` / `subscribersLine` (plurals by `compactQuantity`: a compacted count stands in as 1,000 / 1,000,000 so the noun
  agrees with "1,2 M" — French/Spanish "de", Russian "просмотров"), `displayAge` (YouTube's English "3 days ago" → ICU
  RelativeDateTimeFormatter; data stays English, NewVideos parses it). Strings live in `res/values/strings_<area>.xml` (prefix
  per area: video_, shorts_, bar_, player_, comments_/captions_, ui_, app_) and `strings.xml` (shared). In a composition use
  `stringResource`; elsewhere `str(R.string.x)` / `plural(R.plurals.x, n)` (Language.kt, the app's current language). Never keep
  translated text in something built once (enums, objects): keep a `@StringRes` and resolve where shown. Placeholders are
  always `%N$s`, never `%d` (Resources format %d with Arabic-Indic digits). New strings need all 13 translations (same names,
  same placeholders; check with a script). Caption "Foreign" mode and language names follow the app's language. Verified on
  skipii_qa (Android 16): picker → Spanish, feeds/player/bar/tabs, Arabic search line, release (R8) playback in Spanish.
  NOT verified: Android 12 and below (the prefs path), signed-in screens in other languages, every translation on screen.
- 0.5.81 Settings page (2026-11-02, Derek picked example 4 "Big title that folds" in `docs/design/settings-merged.html`,
  A + C of `docs/design/settings.html`; Settings.kt). Supersedes the account sheet (gone): the header avatar / person icon
  opens Settings, a page over everything (mini-player and tab bar included) sliding in from the right; Back goes category →
  front page → search cleared → closed. Ledgii's anatomy + Android's structure: a large title (RoundedHeavy 38) that folds into
  a 64 dp bar as the page scrolls (read in layer lambdas only, 70 dp of scroll; search becomes an icon in the bar, a page
  vignette fades in under it), the search field, Ledgii's primaryContainer account card, four quick toggles (Audio only,
  SponsorBlock, Shorts, Keep speed: full primary when on), then category tiles (icon square, title, a summary of what's set,
  chevron) JOINED per group: 3 dp apart, inner corners 7, outer 21 (`Joined`). Groups: Watching (Playback, Captions,
  SponsorBlock, Shorts), Look & language (Appearance, Language), then Notifications + About; version under them. Sections
  enter Ledgii's way (fade up 16 dp, 35 ms apart); categories slide shared-axis X (1/8 width, 440 ms). Categories hold joined
  rows (`SettingBox`): Playback = controls placement, remember speed, audio only; Captions = preview + show/look/size + kept
  translation languages; SponsorBlock = switch, the eight segments (dimmed, not hidden, when off) and the credit; Shorts;
  Appearance = mode + themes; Language = a radio list (picking rebuilds the window; page state is saveable so it reopens on
  Language); Notifications = every belled channel (`Bells.on`, a list frozen as the page opens so one turned off can go back
  on) + Android's notification settings; About = version (tap: What's new if newer, else `AppUpdate.checkNow()`) + GitHub;
  Account = sign in / out and what full sync sends (0.5.83: no suspension warning, Derek). Search (`entries()`): every setting's title and option words in the
  app's language, accents and case folded; a result opens its category, scrolls to that row (`Find`) and lights it
  (surfaceContainer → primaryContainer and back). A new setting needs its row key in `entries()` to be searchable. Strings:
  `strings_settings.xml` (prefix settings_). Verified on skipii_qa (debug): fold, search → lit row, every category, quick
  toggles, Spanish switch reopening on Language, light + AMOLED. NOT verified: signed-in Account/Notifications (bells list).
  0.5.82 (Derek: "match the opening animation of my app Moodii", ~/decio/Moodii AppShell `transitionsFor` + Entrance.kt): Settings
  comes forward like Moodii's pages — scaleIn from 0.94 + slideInVertically 1/12 on Moodii's spatial spring (0.86, 650;
  `MoodiiSpatial`, MainActivity) + fadeIn 220 ms; out = scaleOut 0.96 + 1/16 down + fadeOut 160. The tab bar and mini-player
  sink away while it's open (`settingsAway`, as Moodii's bar under a page). The front page rises in with Moodii's `riseIn`
  (620 ms EmphasizedDecelerate, 70 ms per order, 26 dp; title 0 … developer card 7), ONCE per opening (`entered` hoisted
  above the category AnimatedContent, so Back from a category doesn't replay it). Categories keep the shared axis X.
  Moodii's developer card is last on the front page (replaces the version line; About has it): "Made by @y7esdii", Come say
  hi, Instagram / Threads / X discs (Moodii's brand paths, even-odd), "Email the developer" (SENDTO mailto:, subject
  "Skipii feedback"). Outside links go through `openOrSay` (no app → a message, never a crash).
- 0.5.85 foldables (2026-11-02, a Z Fold 6 user: "videos on the cover screen get stuck in full screen"; Derek: unfolding must
  carry on with the same video / short, never back to Home). Stuck: the fullscreen button's forced landscape outlived the
  fold, and it only lets go once the phone is turned sideways (with auto-rotate on), so the cover screen held upright stayed
  sideways. `OrientationController.Bind` drops `forced` when the SCREEN changes (`screenSides()`: maximumWindowMetrics as
  short side × long side) — never key it on smallestScreenWidthDp, which changes with rotation on the near-square inner
  screen (the bars come off it) and cancelled fullscreen at once. Continuity: `configChanges` adds density|keyboard|navigation
  (Samsung's two screens can differ in density; never add locale, picking a language rebuilds the window). If the window is
  rebuilt anyway: `player.expanded` is saved (`savedExpanded`) and the player reopens at once (morph snapped to 1) once the
  controller has the video back; `openChannel`, `resumeMain` are saveable; Shorts' `leave()` and the ON_STOP background
  switch are skipped while `isChangingConfigurations` (leave() moves past the short on screen). The controller's
  reconnect path (`onConnected` rebuilding from the session) now loads comments and like state too (it had only details).
  Test: AVD `skipii_fold` (Pixel 9 Pro Fold, API 36): `emulator -avd skipii_fold -port 5562 -no-window`, `adb emu fold` /
  `unfold`; screencap needs `-d <display id>` (`dumpsys SurfaceFlinger --display-id`). Pixel Fold doesn't rebuild the window
  on a fold; force a rebuild with `cmd uimode night yes|no` (uiMode isn't handled). Verified on skipii_fold (debug + release):
  fullscreen → fold = upright player, playing; rebuild with the player open / on a short = same video / short, no break.
  NOT verified: a real Galaxy Fold.
- 0.5.86 big screens (2026-11-02, Derek picked "Rail 3 · Flow" in `docs/design/large-screens-rail.html` with the Fold's pages
  swapped, option B in `large-screens-rail3-fold.html`; rounds 1–2 in `large-screens.html`). `Adaptive.kt`: `WindowLayout`
  (`LocalWindowLayout`) = `wide` (window ≥ 600 dp), `foldX` (a vertical fold in a wide window, androidx.window FoldingFeature,
  flat or half open), `tabletopY` (HALF_OPENED + horizontal fold). Large screens (`onLargeScreen`: the screen's short side ≥ 600 dp)
  are never held portrait: `OrientationController.free` = multi-window or large → UNSPECIFIED, and fullscreen there is a choice
  (`paneFullscreen`, button / swipe up / Back; kept across a turn and carried from the cover screen when unfolding in fullscreen).
  Wide: `NavRail` (Rail.kt, 84 dp, the five tabs, selected = full primary pill; hidden on Shorts) replaces the pill, pages start
  right of it (`pagesStart`), feeds are grids kept INSIDE the LazyColumns (`videoCards` chunks rows of `gridColumns()`: page width /
  280 dp, max 4 — one column is exactly the phone list; Home/Subscriptions/Search/Channel/Playlist), the mini-player is a card in
  the bottom-right corner (morph geometry follows). Player (`PlayerLayout`, PlayerUi.kt): Phone as before; `Tablet` = the player
  right of the rail, video + details + comments in one scroll on the left (`inlineComments`, Comments.kt: heading, composer, rows,
  paging), `MoreVideosColumn` on the right (38%, 300–460 dp; All / From <channel> / Related `FilterPill`s by channel name);
  `Book` (open foldable) = the video across the whole width on top, under it details + comments on the left page and More videos
  on the right (0.5.87; option B had them the other way). The pill exists on wide windows only as the open player's bar, centred
  on the screen (0.5.87), fading in with the morph; tabs off. Panels (transcript) rest under the video over
  that pane. Black status strip bleeds over the rail (`statusBleed`). Tabletop (`TabletopPlayer`, Tabletop.kt; Derek: the bottom
  controls are ALWAYS pure black): video above the fold, deck below on #000: time / chapter / remaining, a 64 dp scrub surface of
  10 storyboard frames (drag anywhere, seeks on release, tap jumps; unplayed dimmed 62%, primary playhead with knobs, chapter
  gaps, landing label), keys speed · quality · −10 · play (76 dp primary) · +10 · captions · audio only · next. Replaces the page
  and fullscreen while the player is open; system bars hidden. Shorts on wide: never cropped, full height (`ShortPage`): centred on
  a tablet (title left margin, glass bar right), against the left edge on an open foldable (title + bar on the right page), over the
  short's own thumbnail blurred 48 dp at 55%; comments open in that margin (`shortsMargin`, which also places the bar and its
  channel card, assuming 9:16). Home on wide: `ShortsHomeCard` (next three shorts in one video-sized card, second grid spot via
  `videoCards(extra)`; signed-in Home only). Settings wide = list-detail (`SettingsScreen(wide)`: front page left 300–400 dp with
  the open tile lit, category in a surfaceContainerLow panel right; Back clears search then closes). Home chips (all devices,
  GitHub-style request from Derek): `InnerTube.parseHomeChips` (chipCloudChipRenderer + the newer view-model form; drop-down chips
  skipped), `FeedState.chips/chip/selectChip` (a chip's token reloads the feed via reloadContinuationItemsCommand; YouTube does NOT
  re-send the chip bar there, so the first page's row is kept), `HomeChips` as the list's first item (0.5.89, Derek picked B "Underline" in `docs/design/home-chips.html`: plain words in a horizontalScroll Row, chosen = primary + ExtraBold, a 4 dp rounded bar 60% of the word (≥18 dp) springing under it from each word's `onPlaced` spot, a pick near an edge scrolls it to the middle, the row fades 28 dp at whichever edge has more to scroll); fixtures
  home_chips.json / home_chip_feed.json are ANONYMOUS captures (a fresh visitor gets no Home at all; after a few watches the same
  request returns 21 chips). "Your custom feed" (YouTube's prompt-driven feed: a prompt box, no videos Skipii can read; Derek's 6632.png showed a blank page) is dropped by title, and so is "Live" (0.5.90, 6633.png: live streams can't play) — `SKIPPED_CHIPS`, hl=en keeps titles stable. 0.5.90 also drops live/upcoming streams from every `parseFeed` (`InnerTube.isLive`: a lockup's THUMBNAIL badge THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE; older renderers BADGE_STYLE_TYPE_LIVE_NOW / time overlay style LIVE|UPCOMING / upcomingEventData), as search (NewPipe `streamType`) already did. An avatar's `liveData` only means the CHANNEL is live: keep those videos (`liveDropped`). Upcoming lockups' marker (text UPCOMING) is a guess, no capture; any other chip whose page has no videos shows an EmptyState with a pill back to the plain chip (`FeedState.loadedEmpty`). NOT done: the custom feed itself (0.5.88; needs a signed-in capture of that chip's answer and of the prompt's submit request). Test: AVDs `skipii_fold` (5562; `adb emu fold|unfold`, `adb emu posture 2` = half open, `cmd window
  user-rotation lock 1` for tabletop) and `skipii_tablet` (Pixel Tablet, 5564, data partition 4G). Verified (debug; release
  playback on the tablet): rail, grids (2 on the Fold, 4 on the tablet), Book + Tablet players, cover → unfold continuity mid-video,
  tabletop deck, Shorts both ways, Settings list-detail, phone layout unchanged folded. NOT verified: signed-in Home (chips on
  screen, the Shorts card), a real Galaxy Fold / tablet, "controls on the video" mode on wide windows.
  0.5.87 (Derek, same day): the pill is CENTRED ON THE SCREEN in every layout (no longer over the details pane), so More
  videos pads for it too; and `Book` swapped back: details + comments on the LEFT page (up to the fold), More videos on the
  right (panels rest over the left page). The Fold's Shorts layout (short at the left edge, details right) was left as is.
- 0.5.91–0.5.93 zoom to fill (2026-11-02, Derek: "lots of users want it", like YouTube's app). Fullscreen only (`VideoContent` with
  `fullscreen`; PiP has its own surface and never zooms). Pinch out = fill the stage (the picture's layer scales by
  `fillScale` = max(stage ratio / aspect, its inverse), its clip with it; the root clips), pinch in = whole picture. The pinch is
  an Initial-pass pointerInput that takes nothing until TWO fingers pass touch slop, then consumes every change, so the tap
  handler, the brightness / volume slides and swipe down back off (their drags end on a consumed change); not while holding
  for 2×. Feedback is the picture's own motion, nothing drawn on it (0.5.93; Derek rejected a "Zoomed to fill" text pill,
  corner marks and 14 overlay mockups, then picked "Rubber band" in a round of bounce variants): the zoom (`Animatable`, 0
  whole … 1 fill) follows the fingers 1:1, past either end it stretches on with resistance (`stretched`, at most
  `ZoomStretch` 6% more / less), and on release it springs (ζ 0.5, k 380, the pinch's own velocity via VelocityTracker1D,
  capped) to the side the pinch's net direction picked (±4%, `ZoomDecide`; less goes back), bouncing once past it — below 0
  is a moment smaller than the whole picture. A CLOCK_TICK when the mode changes. Never add an overlay cue for it.
  Captions and the burst line stay on the unzoomed box. A pinch is for THAT video (`PlayerState.zoomedToFill`: the pinch for
  the current id, else `FullscreenZoom.fill`, Settings › Playback "Zoom to fill in fullscreen", prefs "playback" `zoom_fill`);
  changing the setting drops any pinch (`setZoomFillSetting`). Test: raw two-finger evdev (slots 0/1, as the double-tap note
  below) — `adb input` can't pinch; dismiss Android's "Viewing full screen" tip first.
- 0.5.94 square screens (2026-11-03, GitHub #38, a Unihertz Titan 2 Elite: 1080 × 1200): on a near-square phone
  (`onSquareScreen`, Adaptive.kt: the whole screen's long side ≤ 4:3 of its short side, so the bars don't count) fullscreen
  stays UPRIGHT for every video, the vertical-video path (`portraitFullscreen`); turning the phone sideways still gives
  landscape fullscreen. No keyboard check: any near-square screen gains next to nothing from turning. Large screens stay
  `free`. Test: `adb shell wm size 1080x1200` + `wm density 400` (back: `wm size reset` / `wm density reset`). Verified on
  skipii_qa (debug): upright fullscreen, letterboxed 16:9, Back exits; the normal 1080×2400 screen still turns landscape.
- 0.5.95 double tap to like Shorts (2026-11-03, GitHub #47): a double tap anywhere on a short likes it, never unlikes
  (`ShortsState.likeFromTap`; signed out only the sign-in note, no thumb). `shortTaps` (Shorts.kt) replaces the plain tap: a
  lone tap now waits out the double-tap timeout before pausing (as the main player's side taps); every further tap within
  `ThumbRunWindowMs` 600 ms of the last throws another thumb. `ThumbBurst`: the filled like glyph 104 dp box at the tap,
  random 8–20° lean, springs in from 0 with overshoot + the like button's eight sparks, holds 520 ms, floats 64 dp up and
  fades (`Motion.Exit`); a soft dark halo so it reads on bright frames. The bar's like icon pops by itself (its Flourish).
  Test with ONE evdev write holding both taps (separate `cat`s land ~300 ms apart = two lone taps). Verified on skipii_qa
  (debug, with a throwaway build faking the signed-in path): thumb, no pause, runs of 4, single tap pauses. NOT verified:
  the like reaching Derek's account (same `InnerTube.setLike` as the bar's button).
  0.5.97 (Derek: "my finger hides it"): the thumb's centre sits `ThumbAboveFinger` 96 dp ABOVE the tap (clamped
  `ThumbTopMargin` 24 dp from the page's top), never on it.
  0.5.98 (Derek: "a solid 2 seconds after switching shorts before I can double tap"): likes waited for
  `InnerTube.videoState`, asked only once a short was on screen. Now `tick` asks for this short and the next two, and a
  like with no state yet goes through at once (a stand-in state, Like); the answer, when it lands, keeps the local like /
  subscribe (`accountFor` merges). A failed like reverts only `like`. NOT verified signed in (no account on the emulator).
  Animation mockups in `docs/design/shorts-double-tap.html` (A–J). 0.5.99: Derek picked B · Confetti. `ThumbBurst` now
  plays the mockup's numbers in dp (it drew 0.72 px per dp), all read off ONE ms clock (`clock`, 1100 ms linear): the thumb
  runs `keyframe`s on CSS ease-out over the whole timeline (scale 0 → 1.2 → 0.97 → 1, lean 0 → −8° → 3° → 0, holds to 70%,
  then rises 42 dp and fades); 16 confetti (`Confetto`, per tap: every third a 8.3 dp dot, else a 5.6×12.5 dp strip that
  spins ±540°/s; colours #FF0033 #FFD000 #3EA6FF #FF4FB8 #7CF29A white) leave the thumb's centre 40 ms in, up and out
  (−170…−10°, 167–320 dp/s, gravity 722 dp/s²), for 900 ms, fading over the last 40%. Drawn in the thumb box's drawBehind
  (unclipped). Reduced motion: the thumb fades in and out, no confetti.
- 0.5.96 (2026-11-03, Derek's 6641.mp4): the player's bar came back from the comments cut off above a line, then popped in
  whole. MainActivity faded the NavPill's tab-bar-sized slot with layer alpha; alpha < 1 draws a layer offscreen CROPPED to
  its own bounds, and the player's bar stands taller than that slot (grown upward + lifted). The slot's layer now only
  translates; the fade is NavPill's `fade`, applied on the bar's own layer (with its shape/clip/shadow). Never put alpha
  on a layer whose content is placed or drawn outside its bounds.
- 0.5.100 channel page (2026-11-04, GitHub #53; Derek picked A "Underline tabs" in `docs/design/channel-page.html`, opening on
  Home, shorts in the Shorts pager). Channel.kt: profile, then `UnderlineTabs` (Home's chip row, now shared in Screens.kt)
  Home · Videos · Shorts · Playlists, pinned under the header once scrolled up to it (`CollapsingHeaderLayout`'s new `pinned`
  slot, told the header's bottom edge; under the status bar while the header is hidden). Data (Account.kt, anonymous via
  `postAny`; captures of 2026-11-04 in `ChannelParseTest`): `channelHome` = the page itself (tabs + their params by English
  title, `channelVideoPlayerRenderer` featured video, `shelfRenderer` / `reelShelfRenderer` shelves; See all from the shelf's
  browse endpoint: VL… = playlist page, the channel's own id = the tab its params name, `tabOfParams`), also the signed-in
  subscribe state + bell (replaces `channelSubscribed`). Videos = `channelVideos` with its first page's sort chips
  (Latest · Popular · Oldest, chipBarViewModel, read by `parseHomeChips`; a chip is a continuation, so `FeedState.selectChip`
  does the sorting). Shorts = `channelShorts` (`shortsLockupViewModel`), Playlists = `channelPlaylists` (`parsePlaylists`,
  shared with the Library's list). `InnerTube.playlist` is anonymous when signed out now. Home is hidden when it has nothing,
  Shorts tab / shelves while Shorts are off; without the page (it failed) only the uploads show, as before. A tab switch (or
  sort) while pinned keeps the tabs where they are: `holdTabs` re-places them as the new content arrives until a finger
  drags (the list anchors on the item under the header's edge, which the new content replaces, so it drifted); an empty tab's
  spinner / empty / error fills the page so it can scroll that far. A short tapped there: `ShortsState.openList(ShortsList)`
  plays the channel's list in the pager (the feed set aside in `saved`; `loadMore` pages through the channel; the bank waits);
  ‹ / Back (`leaveShorts`, MainActivity) reopens the channel page and `leave()` / `closeList()` put the feed back where it
  was. Playlists opened from a channel go over it (`playlistOverChannel`, zIndex; Back closes the playlist first).
  `ChannelState.list` is hoisted so the page keeps its scroll across that round trip. Verified on skipii_qa (debug, signed
  out): tabs, pinning + switches, Popular order, Shorts pager swipe + Back, playlist over channel, Shorts feed restored.
  NOT verified: signed in (subscribe state from `channelHome`), wide windows (grids), every translation on screen.
- 0.5.101 (2026-11-04, Derek, from GitHub issues). Subscriptions' channel row opens each channel (#37/#32; `ChannelRail` had no
  click). Shorts progress (#48/#44): the line moved from the screen's bottom edge into each PAGE (`ShortPage`, rides the swipe),
  centred `LineOverBar` under overlayBottom (12 dp over the glass bar), the words lifted `LineRoom`; on wide windows along the
  short's own bottom. A 36 dp strip grabs it: sideways past slop = scrub (consumed, so the pager and `shortTaps` stay out),
  up/down first = left to the pager, a tap = jump there (consumed: no pause). `ShortsState.scrubTo` / `endScrub`: paused
  (`scrub` in playWhenReady), CLOSEST_SYNC seeks while moving, EXACT on release; the line swells 3 → 6 dp with a knob and
  "0:39 / 0:59" over it, the words fade. Card feedback (#16): `InnerTube.feedbackOf` reads a card's ⋮ items that carry a
  feedbackEndpoint (lockup sheet `listItemViewModel` / `menuServiceItemRenderer`; icon NOT_INTERESTED / REMOVE, else the
  English label) into `VideoItem.feedback`; long-press rows Not interested / Don't recommend channel → `sendFeedback`
  (youtubei/v1/feedback {feedbackTokens}); `Dismissed` hides the video / the channel's videos in every `videoCards` at once,
  restored if the request fails. NOT verified signed in: anonymous menus hold only Add to queue + Share, so
  `CardFeedbackParseTest` grafts the items onto real anonymous cards — replace with a signed-in capture. Settings › Playback
  (PlaybackModes.kt, prefs "playback", now two joined groups): `SeekStep` 5–30 s in 5s (#36) for double tap, the bar's and the
  overlay's −/+, the tabletop deck and the session's increments (read when the service starts); every −/+ draws `seekIcon`
  (Material's 5/10/30; 15/20/25 built by `seekGlyph` from Material's arrows and digits — the 5's "5" shifted into the "0"'s
  place, measured from its paths — plus a "2" drawn as a 0.84 stroke in the digits' box, `twoAt`), labels `seekLabel` (plurals). `PlaybackSpeed.musicAtNormal` (#35, default on): `SpeedKeeper` gives music
  1× even when remembering (`YouTube.isMusic`: NewPipe `category` "Music" — present, checked on dQw4w9WgXcQ — or an
  "… - Topic" channel). `ChaptersStayOpen` (#46): the bar's chapter list doesn't fold on a pick. `AutoPip` (#42, default off):
  `PipController.AutoEnter` = setAutoEnterEnabled on 12+, the user-leave hint below, while a video plays with its picture.
  Verified on skipii_qa (debug): 15 s glyphs + summary, +15 jumps 15 s, chapter list stays, Home → PiP playing, Shorts line
  scrub / tap / swipe up from it, music 1× vs 1.5× remembered.
- 0.5.102 (2026-11-04, Derek): Settings' choice chips show the pick in full `primary` / `onPrimary` (secondaryContainer was
  too close to the unpicked tone in some themes). Subscriptions in upload order (GitHub #50): `InnerTube.parseSubscriptionsFeed`
  empties the "Most relevant" richShelfRenderer / shelfRenderer (by its English title) before parsing, then stable-sorts each page
  by `NewVideos.ageMs` (an ageless card keeps the age before it). NOT verified signed in: `SubscriptionsOrderTest` builds the web
  shape around real anonymous lockups — capture FEsubscriptions on Derek's account and replace it.
- 0.5.103 (2026-11-04, Derek's 6659.mp4: Subscriptions took ~4 s, its channel row ~6 s more and pushed the list down).
  Both were asked for only when the tab opened. `LibraryData.warmUp` (MainActivity, signed in) reads the Subscriptions feed
  and the row (FEchannels) once Home's first page is in (or after 6 s); `showSubscriptions` reloads a read-ahead page that is
  over 10 min old (or failed) the first time the tab shows. The row is kept in prefs "library" `channels` and shown from the
  first frame on the next start (refreshed once per session, `ensureChannels`; cleared by `reset`). NOT verified signed in.
- 0.5.104 Flip cover screen (2026-11-04, a Z Flip 6 user: "switch to the cover screen mid-video, it plays in full screen
  and I can't get out"). The cover screen (720 × 748) never turns, but its window came out wider than tall (the bars off the
  height; Samsung's / older Android's Configuration), so `landscape` = always fullscreen, and exit's PORTRAIT request couldn't
  turn a screen that doesn't turn. On a near-square screen (`onSquareScreen`, not in multi-window) MainActivity's `landscape`
  is now the display's rotation (`turnedSideways`, Adaptive.kt: ROTATION_90/270), never the window's shape. Repro on
  skipii_qa: `wm size 760x720` + `cmd window set-ignore-orientation-request true` (the old build opened every video
  fullscreen); fixed: normal player, swipe up / exit button / Back in and out; Titan size (1080x1200) turned sideways still
  goes landscape fullscreen; the normal phone unchanged. NOT verified: a real Flip.
- 0.5.105 bot-check panel (2026-11-04, Derek; stopgap until PO tokens): when `BotCheck` gives up, `PlayerState.botCheck` (set by `fail`
  from a SignInConfirmNotBotException, incl. `StreamRecovery.failed`, which now carries the Throwable) makes `ErrorPanel` show
  the message + airplane-mode hint (`player_error_bot_check_hint`; `friendlyError` joins both for pages / Shorts) and an
  Open in YouTube pill (`openInYouTube`: watch URL + `&t=`) beside Try again. Verified on skipii_qa with a throwaway build
  forcing the exception in `StreamCache.getOrLoad`: panel after the 3/8/20 s retries, the pill opened YouTube's app.
- 0.5.107 (2026-11-04, a Threads report: "only a single row of recommended videos" on a tablet held upright): `gridColumns`
  gives a wide window at least TWO columns. An upright 600–643 dp tablet has under 2 × `GridCardMin` (280) right of the rail,
  so it got one phone card stretched over ~520 dp. Test: skipii_tablet, `cmd window user-rotation lock 1` + `wm density 427`
  (600 dp across; back: `wm density reset`, `user-rotation free`). Open there too: the `Tablet` player puts More videos at its
  300 dp minimum, leaving the video ~216 dp wide on that screen (not changed; a design call).
- 0.5.108 Flip flex mode (2026-11-04, Derek's 6666.jpg; picked A "Two rows" in `docs/design/flip-flex.html`, refined in
  `flip-flex-a.html`): the tabletop deck's eight keys in one row crushed the five tools to ~18 dp slivers on a Flip (411 dp).
  `DeckButtons` (Tabletop.kt): narrower than `OneRowMin` 660 dp, −10 · play · +10 get their own row and the tools a second
  (68 dp keys); wider (the Fold) keeps one row. Transport bigger everywhere: ±10 80 dp (glyph 38), play 116 (glyph 54); deck
  side padding 20. A tool that's on is "Tint" (Derek: less obtrusive than full primary, not muted): `lerp(DeckKey, primary,
  0.24)` with primary ink. NOT verified on a real Flip (no Flip AVD; tested by forcing the narrow layout's width).
- 0.5.109 crash reports (2026-11-05, GitHub #55: an OPPO K13 Turbo Pro "keeps closing", no trace to go on). `CrashLog`
  (Crash.kt), installed FIRST in SkipiiApplication.onCreate: the default uncaught handler writes the stack trace (thread,
  uptime, heap) to filesDir/crashes/crash-<ms>.txt (newest 3 kept), then hands the crash on to the previous handler.
  Settings › About › Crash report shares `CrashLog.report` (Markdown, built on IO): build, phone, ROM build, heap/RAM,
  a few settings, the saved crashes and Android's `getHistoricalProcessExitReasons` (11+; low memory / native / ANR with
  its trace / system kills, which leave no Java trace). The About tile says "Crash report saved" until it's shared
  (prefs "crashes" `shared`). Never put account data or watch history in it. Test: `adb shell am crash com.skipii`.
- 0.5.110 live activity (2026-11-05, Derek: "a toggle in playback that puts playback controls in live activities once the app is
  minimized; should work well with One UI and Pixel"). `LiveControls` + `LiveActivity` (LiveActivity.kt), Settings › Playback "Live
  activity" (prefs "playback" `live_controls`, default off). Android 16 QPR1's Live Updates: a SECOND notification (channel
  "live_controls"), because MediaStyle can't be promoted and the media notification must stay MediaStyle (Pixel's media player, One
  UI's Now Bar read the session from it). ProgressStyle (SponsorBlock segments in their colours, ≤15 pieces), thumbnail square,
  −step · play/pause · +step (text actions → `LiveControlsReceiver`), `EXTRA_REQUEST_PROMOTED_ONGOING` as its string (the constant
  is only in SDK 36.1), chip = countdown chronometer of the wall time left while playing, the pause glyph as small icon when paused;
  reposted every 5 s while playing (progress isn't system-driven). Shown only while MainActivity is stopped (`setOnScreen` from the
  ON_STOP/ON_START observer; PiP doesn't stop it) and the video played off screen (`armed`); kept through pauses; gone on return,
  end, cleared queue. Swiped away = not again until the app was on screen. Tap = MainActivity with `EXTRA_OPEN` → player opens.
  Never a plain duplicate: posted only if `canPostPromotedNotifications()`, and 1 s after posting, without FLAG_PROMOTED_ONGOING it's
  cancelled for the rest of that off-screen stretch (`refusedBySystem`, said in Settings). Plain 16.0 answers no (row dimmed, "Needs
  Android 16 QPR1"); `supported` = SDK_INT_FULL ≥ 36.1 or 16.0 that already promotes. One UI 8: chip + card per the docs; the Now Bar
  shows third-party Live Updates only with Samsung's dev option "Live notifications for all apps" (the media session is in it anyway).
  Samsung's own `android.ongoingActivityNoti.*` extras are allowlist-only, not used. Logs "live activity: …". Test: AVD `skipii_live`
  (Pixel 8, android-37.0 playstore image, 5566, 4G data, 2G RAM); skipii_qa is 36.0 (the "not allowed" path). Verified (debug +
  release on skipii_live): promoted card, chip countdown / pause glyph, ±10 / Pause / Play, next video's card, tap opens the player
  and removes it; 36.0 posts nothing. NOT verified: a real Pixel, One UI 8 (chip, Now Bar), the lock screen.
- 0.5.112 Android TV (2026-11-07, Derek: "let's build it" on the mockup now in `docs/design/android-tv.html`; Tv.kt). One APK:
  the manifest marks touchscreen + leanback optional, adds LEANBACK_LAUNCHER and `android:banner` (`drawable-xhdpi/tv_banner.png`,
  640×360: brand mark + "Skipii" on white). `WindowLayout.tv` (`Context.isTv()`: UI mode television or FEATURE_LEANBACK); a TV
  counts as `onLargeScreen` (540 dp tall, never turns: held portrait it was pillarboxed to a phone strip). Pages = the wide layout
  (rail, grids); `gridColumns` uses `TvCardMin` 200 dp there (four a row). Focus look for the remote lives in `pressable`
  (Motion.kt): focused = `focusedScale` (growth capped at `MaxFocusGrow` 24 dp across, so full-width rows don't spill) + a
  `FocusToneAlpha` tone of the ink (`focusTone = false` where a control draws its own); touch never focuses anything, so phones
  look the same. `VideoCard` lifts on focus (lighter container + 18 dp shadow, no tone, avatar not a stop on TV); the rail shows a
  tone pill a size up from the picked one (a halo on the selected tab). The open player is `TvPlayer` (no morph: `morph` snaps,
  `PlayerScreen` / NavPill / FullscreenPlayer aren't used): picture across the screen; hidden controls: ◀ ▶ scrub, OK play/pause
  (or skips an Ask segment while its pill shows), ▲ ▼ show them; shown: title row, times, `TvTrack` (focusable; ◀ ▶ move a pending
  spot by the seek step, ×3 when held, storyboard frame + time float over the knob without taking room, seeks after
  `ScrubSettleMs` 800 or on OK), keys CC · speed · −step · play · +step · chapters · next · ⋯ (focused = solid white, play glows),
  hints, More videos peeking (`MorePeek`) and rising with a dim when focused. Panels on the right (`TvSidePanel`: speed, quality,
  captions, chapters, ⋯ = quality · audio only · like/dislike · go to channel; chosen row primaryContainer, focused row inverse).
  Hides after `TvControlsHideMs` 5 s. Back: panel → pending scrub → controls → player (the corner mini-player plays on; focus
  returns to the card that opened it, `TvFocusMemory`). Focus rules learned: the player and panels `trapFocus()` (the page under
  is still composed and the D-pad walked into it); pages laid over others use `Modifier.tvPage()` (Settings, sign-in: trapped;
  channel / playlist: ◀ may reach the rail); `CollapsingHeaderLayout` sends ▼ off a header into its list (`leaveTo`), since the
  list runs under the header and nothing in it is geometrically "below". NEVER use Compose 1.7's `focusRestorer` (crashed:
  "Release should only be called once"). Focus a requester with `focusWhenReady()` (1.7 throws while it's unattached). Search on
  TV focuses the first result when results land. Shorts: the short is a focus target (▲ ▼ = `ShortsState.pageRequest`, OK pauses,
  ▶ = the glass bar's Like, ◀ / ▲ off the bar back to the short). Settings › Playback hides the phone-only rows on TV
  (`PhoneOnlyRows`: controls placement, chapters, PiP, zoom, live activity; search skips them too). Test: AVD `skipii_tv`
  (Google TV API 34, port 5568; its system image was unpacked SPARSE by hand — 8.6 GB raw, 1.5 GB on disk — and the AVD config
  written by hand, run with `-partition-size 2048`); Google TV's launcher is stuck on "Set up Google TV" without an account,
  so launch with `am start -c android.intent.category.LEANBACK_LAUNCHER -n com.skipii/com.decio.skipii.MainActivity` (check
  registration with `cmd package query-activities -c android.intent.category.LEANBACK_LAUNCHER`). After `adb install`, wait,
  force-stop, then start (an immediate start races the restart). Verified (debug; release playback): launch, rail + grids, search
  with Gboard TV, player keys / scrub / panels / captions / More videos, focus back to the card, Shorts + bar, Settings, channel
  page grid; phone unchanged on skipii_qa. NOT verified: a real TV / remote, sign-in on a TV (WebView + TV keyboard), signed-in
  Home on TV, the TV launcher row with the banner.
- 0.5.113 (2026-11-08, GitHub #62, @sushi1579): fullscreen's brightness (left) and volume (right) swipes can each be turned off,
  Settings › Playback "Swipe to adjust brightness / volume" (`FullscreenSwipes`, PlaybackModes.kt, prefs "playback"
  `swipe_brightness` / `swipe_volume`, both default on; a group of their own after the picture group, hidden on TV). A side
  that's off acts like the middle in `fullscreenGestures` (swipe down leaves fullscreen).
- 0.5.114 (2026-11-08): crash on return. `rememberPlayerState` built the MediaController on the WINDOW's context. Media3's
  `release()` unbinds later (always a posted message; up to `RELEASE_TIMEOUT_MS` 30 s while a command is pending), after
  Android has already dropped the destroyed window's bindings ("leaked ServiceConnection"), so the late unbind threw
  "Service not registered" and killed the app. The process is frozen while cached, so the crash came when the app was
  opened again. Now SessionToken + MediaController.Builder take `applicationContext`. Never bind a service through an
  Activity context. Repro: force-stop, open (restores a paused video), Back, wait ~40 s, open again.
- 0.5.115 description links (2026-11-15, Derek's 6967.png: "can't see full link / tap on links"). `VideoDetails.description` is a
  `Description` (Description.kt): NewPipe's HTML kept with its `<a href>`s (it was flattened to text, losing every target), a
  link whose words are its address cut short ("…/apps/de...") shown WHOLE (`shownText`), youtube.com/redirect unwrapped, bare
  http(s) addresses linked too. `DescriptionText` draws them in primary (SemiBold, LinkAnnotation.Clickable); `linkTarget`
  routes a tap: this video's t= → seek, another video / short → `player.open` (bare id: `show` now fills `current` from the
  details when its title was blank), /channel/ /@ /c/ /user/ → channel page, /hashtag/ → Search (`LocalSearchOpener`,
  MainActivity), anything else (playlists included) → ACTION_VIEW. Tested by `DescriptionLinksTest`; verified on skipii_qa
  with BZy7DKrNbDU: full Play Store / GitHub links, 05:51 seeked to 351000, a web link opened Chrome.
- 0.5.116 (2026-11-15, Derek: "chapters need to show the full chapter size"): the bar's chapter list shows every title WHOLE
  (no maxLines / ellipsis). Rows are as tall as their wrapped title + time (min 58 dp, 7 dp above/below):
  `rememberChapterRowHeights` (NavBar measures with a TextMeasurer at `ChapterTitleWidth`, the title's real wrap width) →
  `PlayerBarState.chapterRows`, read by the rows, `panelSize` and `panelListSpan`. The panel shows up to six 58 dp rows' worth
  and scrolls past that. Keep `ChapterTitleWidth` in step with the row's paddings / thumb if they change. Verified on skipii_qa.
- 0.5.117 quick batch (2026-11-17, Derek: "yes to everything" on `docs/design/qol-batch.html`, from GitHub issues).
  Links from other apps (#59): manifest VIEW filters (youtube.com / www / m: /watch /shorts/ /live/ /playlist /channel/ /@;
  youtu.be) + SEND text/plain → `IncomingLinks` (Description.kt) → MainActivity routes like a description link
  (`linkTarget`; `linkPlaylistId` opens the playlist page; `linkStartMs` → `player.open(startAtMs)`, which wins over the
  resume spot); a link Skipii can't take only says so (never ACTION_VIEW: it would come straight back). Not a verified
  domain: Android 12+ needs Settings › Apps › Skipii › Open by default › Add links (Settings › About › "Open YouTube links"
  opens that page). Description / comment links share `LinkedText` + `rememberLinkOpener` via `LocalLinkOpener`
  (MainActivity provides it; Shorts' comments get null = plain text). Comment timestamps (#66): `commentLinks` finds them
  by shape (comment data has text only). Hold for 2× anywhere on the video (#51; was the right 40%). Play all / Shuffle
  (#81): `PlayerState.playAll` queues the rest at once behind the current item (so they survive a first video that
  fails), an empty player queues them in `startPlayback` (`pendingList`). Remove from playlist (#65 / #85): Watch later +
  `lib.playlists` while signed in; long-press row "Remove from …" (`VideoOptionsSheet(remove)`, `optionsPlaylist`) and
  `SwipeAwayCard` (Feeds.kt, one column, 40% or a flick, errorContainer under the card); `removeFromPlaylist` takes it
  out locally, `actionUndo` (QueueMessage's Undo, `UndoWindowMs` 4 s) and only then sends edit_playlist (put back on
  failure). Screen lock (#63): `FullscreenPlayer.locked` (per stay; Back unlocks first), drops `fullscreenGestures`; in
  `VideoContent` the pinch backs off and the tap handler eats every touch, a tap shows `LockPill` (2.5 s; hold 900 ms
  fills its ring and unlocks). Background play (#68, `BackgroundPlay`, prefs "playback" `background_play`, default on):
  off = ON_STOP pauses unless audio only or PiP. Title (#34, Derek: only past three lines): measured
  (`TitleMaxLines`); longer = one line + chevron, tapping it toggles `descriptionOpen` (full title + description). Tab
  label (#39 / #70): the selected pill uses `Tab.shortLabelRes` ("Subs") when the full label won't fit its settled width
  (`TabLabelMargin`). Wide windows ask for hq720 thumbnails (`sharperThumbnail`, hqdefault on error; #18). Captions (#64):
  probed 2026-11-17, the extractor's caption links (ANDROID / VISIONOS / IOS / ANDROID_VR) still load; only the WEB
  page's carry `exp=xpe` and come back empty (PO token). Links expire after ~7 h (404). `CaptionFiles.load` logs code /
  emptiness / exp=xpe; a failed file asks `CaptionRescue` once per video (VISIONOS `PlayerFallback.freshAnswer`, with a
  visitor id) for fresh links and retries; a translation failure says `captions_error_translate` (it said "Couldn't
  load"). Word by word (#87 / #7, `CaptionSettings.wordByWord`): `captionPageAt` shows each line's words said so far, the
  page still cuts whole. Size "Giant" 1.85. Tested by `QolBatchTest`. Verified on skipii_qa (debug): youtu.be?t=43 →
  0:43, playlist link → page, Play all, Subs at font 1.5 / full at 1.0, settings rows, background off pauses on Home,
  lock / tap / swipe-down blocked / hold to unlock / Back. NOT verified: signed-in removal (swipe + sheet), the caption
  rescue against a real refusal, a title past three lines on screen (the emulator was bot-checked for new videos).
- 0.5.118 (2026-11-19, Gemini, Derek picked 2 / 4 / 6 / 10 of its ten proposals; built by Gemini, documented here after). Swipe
  right to queue on feed cards (reworked in 0.5.119, below). Player bar (#4): `BarPullGrabber` (24×3 dp capsule in
  `PlayerTopRoom`, hints the card opens upward) and `BarTicker` — the resting bar grows `TickerHeight` 22 dp for `TickerShowMs`
  2.6 s showing "pos / dur · chapter" (`PlayerBarState.ticker`, `pulseTicker`) when playback crosses into a new chapter
  (`shouldTriggerChapterTicker`: playing, not in the first 3 s) or after a −/+ tap; tapping it opens the Chapters panel; any
  card / panel / scrub hides it. Library (#6): Continue watching (history videos with a `ResumeStore` spot, `ContinueWatchingCard`
  with "14m left" from `remainingMs` / `compactDurationFromMs`) heads the page with a "History ›" link to `HistoryScreen` (a page
  over the tabs, `openHistory` in MainActivity); Watch later + Liked are a joined `LibraryQuickBar`; playlists are 16:9 cover
  tiles with a count pill. Queue (#10): the sheet's header says "5 videos · 1 h 45 min" (`queueTotalDurationSec`);
  `PlayerState.moveInQueue` (reorder, rewritten in 0.5.119); "Up next" (`UpNextPill`, PlayerUi.kt): the last `UpNextWindowMs`
  8 s of a video ≥ 15 s with something queued, a countdown ring around play-now and Cancel; Cancel = `UpNextHold` (service:
  ExoPlayer `pauseAtEndOfMediaItems`) for that video only, cleared by the next `show` / `playFromQueue` / replay from the end.
  Tested by `DesignUpgradesTest`. 0.5.119 fixed its shadow (alpha layer around a `.shadow()`, 0.10-ish shadow colours).
- 0.5.119 swipe to queue + queue reorder (2026-11-19, Derek on 0.5.118: "too easy to accidentally add something to queue …
  remove Play next … require the full swipe … everywhere we show a video card … drag to rearrange inside the queue isn't
  working … a playlist has no back animation"). `SwipeVideo` (Swipe.kt) wraps EVERY video card and row: `videoCards` (Home,
  Subscriptions, Search, History, playlists, the channel's Videos tab and featured video; grids too) and More videos (phone
  list + `MoreVideosColumn`). Right = `LocalQueueAdd` (MainActivity → `player.addToQueue`; null on TV); left = `onSwipeLeft`
  (the account's playlists #85, queue rows). Only a real swipe queues: `QueueSwipeShare` a THIRD of the card's width (0.5.120,
  Derek's screenshots: "activate around here", not at 0.5.119's 60%), distance only (no flick, no "Play next" stage — that was
  Gemini's 20% / flick detent and caused the accidents); past the line the card follows at 0.45× up to 60%. A drag is a swipe only if it's ≥ 1.65× wider than tall at touch slop (`SwipeSideways`),
  else it's left to the list. The tray (`SwipeTray`) grows from the card's resting edge to 4 dp short of the card, in the
  card's own shape (`VideoCardInset` / `VideoCardCorner`, `VideoRowInset` / `VideoRowCorner`), primaryContainer → full primary
  + check glyph + Android's threshold haptic once letting go would queue. The gesture is read on the OUTER box: Gemini's
  `draggable` sat after the `graphicsLayer` translation, so the card lagged the finger. TalkBack queues from the long-press menu.
  `QueuedBadge` ("Queued #2", UiKit.kt) springs in on the thumbnail when queued (not when scrolled into view already queued),
  on VideoRow too (small; not in the queue itself). The channel's Home shelves are sideways rows: they keep long-press only.
  The long-press menu keeps Play next. Queue sheet reorder: `QueueReorder` + `Modifier.queueReorder` (Sheets.kt) on the LIST,
  never in a row (Gemini's handle detector was inside the row, which changes slots under the finger): the handle (first 56 dp)
  picks a row up at once, a hold anywhere else after the long-press timeout (VideoRow `longPressMenu = false` there); once
  held every move is consumed on the Initial pass (so the list's scroll, the row's swipe and its click never see it — letting
  go doesn't play the row). The held row is drawn at `startTop + travel − slot offset`; a swap when its middle crosses
  another row (no second swap until the list has laid out the first, `pendingIndex`); moving the first visible row calls
  `requestScrollToItem` first (the list anchors on the first visible KEY and jumped with it); held against an edge the list
  scrolls (`edgeScroll`). Rows keep per-entry keys (a video can be queued twice); a removed row's key is dropped BEFORE the
  removal, or its twin inherited the slid-away state (a stuck red tray). Playlist page: Back nulls `openPlaylist` at once, so
  the exit slide had nothing to show; it keeps the last playlist + feed (`LastPlaylist`) while it slides away. Service:
  `onAddMediaItems` keeps an item it can't resolve (bot check, offline) instead of failing the whole add ("Added to queue" and
  nothing queued); `StreamRecoverer` also fetches links for a current item that has none (`StreamCache.get` null) on any error.
  Verified on skipii_qa (debug, bot-checked: no playback): swipe tracking, line + haptic tray, short swipe / flick / slanted
  scroll do nothing, badges, handle + hold reorder (order kept in the controller), swipe-remove incl. a duplicate, playlist
  exit slide (animator scale 6). NOT verified: More videos (no details under the bot check), the feel on Derek's Pixel.
- 0.5.121 list search (2026-11-20, Derek picked variation A "Field under the title"; ListSearch.kt). Library's Watch later +
  Liked videos are the pre-0.5.118 tiles again (`PinnedListTile`: 132 dp, cookie badge, title at the bottom; 0.5.122, Derek's 7641.png: on surfaceContainerLow with a pale
  badge they blended into a light page, so the tile is primaryContainer / tertiaryContainer, the badge full primary / tertiary; the joined
  `LibraryQuickBar` is gone; playlists keep their covers). Watch later / Liked (`PlaylistScreen`, ids WL / LL) have NO Play
  all / Shuffle (Derek: not really playlists) and a search field as the list's first item (`ListSearchField`, Settings'
  search look; scrolls away). It searches EVERY video: the first search runs `FeedState.loadAll` (pages to the end, each page
  shown as it lands, "N found so far…" then "N of M"; a failure stops with Try again) and filters on the phone (title +
  channel, every word, case + accents folded; `ListSearchIndex` folds each video once — re-folding 3,671 videos per
  keystroke dropped typed letters; the field also keeps its own `TextFieldState`, reported one way, since a String-valued
  field still lost letters typed in a burst while pages landed). History (`HistoryScreen`) has the same field over YouTube's OWN history search
  (`InnerTube.historySearch`: browse FEhistory + `query`, applied 400 ms after typing), labelled "Search recent history" /
  "YouTube only searches your recent history". Probed signed in on Derek's account (2026-11-20, skipii_qa): Watch later
  paged to its end (17 pages, 1,667 videos, ~11 s; its header says 1,783 — YouTube never sends the other 116, presumably
  deleted/private), Liked to its end (37 pages, 3,671, ~30 s). History did NOT end after 200 pages (16,840 videos, 3.5 min),
  and YouTube's history search found a page-39 title but none of three exact titles from page ~195 (mid-2024): it covers
  recent history only, so searching all of History isn't possible (fetching it all is too slow and too many requests).
  Never commit captures of Derek's account (the repo is public). Tested by `ListSearchTest`; verified on skipii_qa (debug,
  signed in): tiles, both list searches to the end, no matches, Search key closes the keyboard, history search + note.
- 0.5.123 dubbed audio (2026-11-20, Derek: "normal English videos aren't affected for me and other dubbed languages are an
  option"; mockup `docs/design/dubbed-audio.html`; AudioTracks.kt). Each audio track comes as its own extractor stream
  (reported present in VISIONOS answers for MrBeast / Mark Rober videos, not re-checked: bot check) (`AudioStream.audioTrackId` "en-US.4" / "es-419.3", `audioLocale`, `audioTrackType` ORIGINAL / DUBBED / DESCRIPTIVE /
  SECONDARY); `AudioTracks.from` groups them by track id (one group = single-track video = empty list, NO picker anywhere),
  marks YouTube's AI dubs (`acont=dubbed-auto` in the URL's xtags, or "(auto-dubbed)" in the name), skips the DRC copy
  (`drc=1`) and sorts Original, app language, last picked, creator dubs, auto-dubs, description. `StreamSelection.pick(info,
  videoId)` plays `AudioTrackPreference.resolveTrackId`: a per-video pick (in memory, `setForVideo`) wins; else Settings ›
  Playback "Audio track" (prefs "playback" `audio_track_mode`): Original (DEFAULT — every video starts in its own language),
  App language, Last picked (`audio_last_language`); those two never move a video whose original is already that language
  and take auto-dubs only with `audio_allow_auto_dub`. `VideoDetails.audioTracks` / `audioTrackId`; `PlayerState.setAudioTrack`
  rebuilds the item at the same position (as a quality switch; the service logs "media source … audio itag N [track id]").
  Pickers: bar card tool `BarTool.Audio` → `BarPanel.Audio` (`BarAudioList`, filled + language name while dubbed; seven
  tools shrink the circles), overlay `OverlayAudioButton` (round tile, filled capsule with "ES" while dubbed — portrait only
  shows the code on windows ≥ 400 dp, a 360 dp row has no room) → `AudioDrop` in fullscreen (264 dp, wider than the other
  cards) / `AudioSheet` in portrait, the audio-only stage's tile, tabletop `AudioTrackKey`, TV ⋯ → `TvPanel.Audio`. Shorts
  (`ShortsBank`) follow the setting. Tested by `AudioTracksTest` (incl. `StreamSelection.pick` on a built StreamInfo).
  Verified on skipii_qa (debug) with a THROWAWAY build feeding a fake 7-track StreamInfo of public ExoPlayer test media (the
  Mac's network was bot-checked: no YouTube stream played): bar panel, fullscreen card, on-video pill + sheet, audio-only
  tile, Settings; every pick reached the service ("[es-419.3]", "[fr.3]", back to "[en-US.4]") at the same position. NOT
  verified: a real dubbed video's tracks on screen / switching sound (bot check), tabletop + TV pickers on screen, signed in.
- 0.5.125–0.5.126 captions & dubbing settings (2026-11-20, Derek: move audio track dubbing to Captions, rename to "Captions & Dubbing",
  remove App language + Last picked, keep only Original and Choose language). `SettingsPage.Captions` now uses
  `settings_captions_dubbing` ("Captions & Dubbing") and hosts the Audio track (`Original` / `Choose language`), Dub language
  (`DubLanguageSheet`), and Allow YouTube auto-dubs rows (`AudioTrackPreference.Mode` simplified to `Original` / `Custom`;
  any stored old mode falls back to `Original`). 0.5.127 (Derek: the sheet's top sat under the status bar with the keyboard
  open): `DubLanguageSheet` caps its content at the room left under the handle minus the status bar and 16 dp. The keyboard /
  focus / view used to hide the keyboard are read INSIDE a ModalBottomSheet's content (it's its own window; the page's ones
  can't hide that keyboard).
- 0.5.128 (2026-11-21, GitHub #94, @nsk-47): fullscreen's swipe down slid the video down (`translationY` 0.35 × pull) and the
  page under `FullscreenPlayer` showed through above it (Home's header). Now `FullscreenPlayer`'s root is black and the pull
  SHRINKS the picture around its centre (rubber band: `ExitShrink` 12% max, `ExitShrinkRange` 140 dp, the swipe-up swell
  mirrored, as in YouTube's app). `fullscreenGestures` reports `onRelease(exit)`: exit keeps the shrunk picture while the
  screen turns (no grow-back first); short of it, it springs back (ζ 0.8, k 500). Verified on skipii_qa (debug): held drag
  = shrunk over black, drag back = springs to full and stays, full swipe exits to portrait.
  0.5.129 (Derek: "it hangs before it goes back"): leaving fullscreen = Android's rotation: it FREEZES the screen the
  moment the app requests portrait (nothing the app draws shows until then; an animation kept running after release is
  invisible — tested) and waits for the app's first portrait frame, then plays its turn (~340 ms). Shortened the freeze:
  `OrientationController.enterFullscreen` / `exitFullscreen` call `apply()` at once (it waited for Bind's LaunchedEffect,
  35–145 ms after release), and `exitFullscreen` shows the system bars BEFORE the request (shown by SystemBarsHidden after
  the portrait composition, their insets cost a second frame). Release build on skipii_qa, release → turn starting,
  6 alternating runs each: ~510 ms → ~440 (apply) → ~375 ms (both). Tried and dropped: crossfade / jump-cut
  rotationAnimation (no faster), keeping PlayerScreen composed under fullscreen (slower, 350–850 ms). On the emulator the
  app's portrait frame itself is ~120 ms of compose + layout (release); the rest is the system and the emulator's GPU.
  Same release: a crash opening a video ("Reading a state that was created after the snapshot was taken" in
  `BotCheck.waiting`): an `object` holding Compose state was first touched on a background thread (PlayerFallback's
  request) after the composition's snapshot was taken. SkipiiApplication.onCreate now touches every such object on the main
  thread (BotCheck, StreamRecovery, ChannelNames, Dismissed, IncomingLinks, StatusBarOverVideo, SharedVideoTexture; the rest
  already had `init`). A new object with mutableStateOf that background code can reach first must be added there.
- 0.6.0 "Skipii 2" (2026-11-23, Derek approved sections 1, 2, 3, 5, 7, 8 of `docs/design/skipii-2.html`, minus 2's DeArrow
  "clean" filter and keeping the 5-tab bar; plan `docs/design/skipii-0.6-plan.md`; designed, reviewed and approved with Neon =
  Gemini 4 Neon via delegate_task). Downloads (`Downloads.kt`, `DownloadsUi.kt`): own SimpleCache in filesDir/downloads/media
  (NoOpCacheEvictor, shared `MediaDatabase`), STABLE keys `skipii-dl://<id>/<itag>` (DataSpec key; manifest BaseURL = the key),
  1 MB `CacheWriter` pieces, so a stopped download resumes with fresh links (403/404 → `LinksExpired`, once per run). Playback
  of a ready download is cache-only (`mediaSource`, checked first in the service; `onAddMediaItems`/StreamRecoverer skip it);
  details, captions (srv3 files), SponsorBlock segments and thumbnail kept with it (`snapshotOf`; offline `YouTube.details` uses
  them, online the live details overlaid: one quality, no dub picker, `setQuality` is a no-op). `captionText` matches the
  caption link by parsed JSON (Android's JSONObject writes "/" as "\/"), else same lang + kind. Each run's writes are guarded by
  `owns` (addedAt), `pruneOrphans` frees bytes no entry owns at start. `DownloadWorker` (WorkManager unique "downloads",
  APPEND_OR_REPLACE, UNMETERED with Wi-Fi only, foreground dataSync; finally: cancel the notification + `requeueStuck`).
  Settings › Downloads: auto queue, auto Watch later (first 5, signed in), delete watched (`WatchedStore`, never the playing one),
  Wi-Fi only, space limit for automatic ones, automatic quality. Search (`Search.kt`, `SearchUi.kt`): InnerTube search with
  hand-encoded params (field 1 sort, field 2 {1 date, 2 type, 3 duration}; checked against YouTube's own in `Release060Test`),
  suggestions (NewPipe), a followed channel quick hit, type chips, Filters sheet, removable chips (from `effective`). Feed
  controls (`FeedControls.kt`): `FeedFilters` (hide watched, min length, muted words/channels, subscription shorts #96),
  `SubscriptionGroups`, Watch later length chips / Hide watched / Pick one; `FeedList` stops after `DryLoadsMax` landed pages that
  show nothing new. Comments: Top/Newest (`sortFilterSubMenuRenderer` tokens), double-tap to like. Fullscreen: one gear
  (`SettingsDrop` hub drilling into quality/speed/captions/audio rows) and `FullscreenDrawer` (swipe up mid-video; Queue / More /
  From channel; tab kept by enum). Widgets (`Widgets.kt`, RemoteViews): player, up next, search; ALWAYS full updates
  (partial updates with new bitmaps pile up past the 1 MB binder), coalesced 150 ms, onUpdate via goAsync, 15 s refresh only while
  playing, screen on and the app off screen; with no service the buttons are activity PendingIntents (a broadcast can't start
  the app on 12+), play sets `playOnOpen`. `WatchedStore` / `RecentVideos` (Resume.kt). The launcher draws widgets with its own
  translucency (Google's Calendar widget looks the same). Test downloads where YouTube is bot-checked: debug-only `DebugSeed`
  (`adb shell am broadcast -n com.skipii/com.decio.skipii.DebugSeed`, online) seeds TESTSTEEL01 (240p + sound + a caption file +
  a sponsor segment 20–30 s) and TESTSTEELAU (sound only) from Google's public "Tears of Steel" DASH sample; then airplane mode.
  Verified on skipii_qa (debug; release: offline play + skip, search + suggestions, the worker starting in the foreground): offline play + SponsorBlock skip + captions transcript, Downloads page / swipe
  delete + Undo, Settings › Downloads, search + filters + paging, comment sort, gear + drawer, widgets (play with nothing running
  opens and plays, ±10, 15 s refresh). NOT verified: a real YouTube download (bot check here), signed-in features (subscription
  shorts, Watch later auto-downloads, groups with real channels, mute/feedback), the feel on Derek's Pixel.
- 0.6.1 (2026-11-24, Derek's 7855/7856.png): the header's Your feed button (`FeedFilterAction`) is always the plain round
  tone, never primary while a rule is on. "Shorts from subscriptions" shows its row on Home too (under the chips, only on the
  plain "All" feed), from `lib.subscriptions.shorts`; `LibraryData.subscriptionsForHome` loads that feed (or reloads one over
  10 min old) when the switch is on and on every Home refresh. NOT verified signed in (skipii_qa is signed out).
- 0.6.2 problem report (2026-11-24, GitHub #102: "the red play button stays, it never plays" — the screenshot's play button
  was its spinner, stuck at 0:00 with details, 720p and a dub picker loaded; no log, no error, and this Mac was bot-checked so
  it couldn't be reproduced). `Diagnostics.kt`: `AppLog` is the app's notebook — EVERY log call goes through it (`AppLog.i/w/e/d`,
  never `android.util.Log` directly): logcat as before plus the newest 2,500 lines in memory and filesDir/diagnostics/log.txt
  (outlives a force stop), each line `clean`ed as written (link queries → "?…", ip/sig/pot params, e-mails, cookies, IPv4s).
  `PlaybackDiagnostics` (the service's AnalyticsListener) notes what the engine kept to itself: state changes, every load
  error the player retries quietly (HTTP code, video/audio, byte range, host), slow loads (>8 s), formats, decoders, codec /
  audio-sink errors, and while loading with playWhenReady a "still loading after N s" line at 10 s, 20 s, 30 s, then every 30 s
  (bytes that arrived meanwhile, bandwidth estimate, open requests + the oldest). `StreamCache.getOrLoad` notes each extraction
  (heights, audio streams / tracks, what `pick` chose). `ProblemReport.build` = `CrashLog.header` + settings + connection
  (transport, metered, validated, Data Saver, Battery Saver) + "Player now" (`playerSummary`, main thread) + the notebook,
  newest lines that fit under 60,000 characters (GitHub's comment limit) + `CrashLog.sections`. `fold` counts repeated lines
  ("… N similar lines": a line whose words match one of the last six with ids / numbers blanked) except `player:` lines and
  lines about a video that was opened (`SkipiiTime: open` / `media source`) — the Shorts bank under a bot check writes three
  lines every 1.5 s. Sent by `rememberProblemReportSender` (Derek: reports must reach him): an e-mail to `DeveloperEmail`
  (Settings.kt), subject "Skipii <version> problem report", body = `report_email_prompt` ("What happened?") + the report;
  ACTION_SEND with a mailto: SENDTO selector (only e-mail apps, and they read EXTRA_TEXT — several ignore it on plain
  SENDTO). No e-mail app → the share sheet (Skipii itself excluded). Debug builds also write cache/last-report.md (adb
  `run-as`). Entry points: Settings › About › Problem report (was Crash report), the
  error panel's Send report pill, and `StuckNote` (PlayerUi details list's FIRST item, empty until `PlayerState.stuck`: the
  spinner up `StuckAfterMs` 20 s with no error; an item inserted above the first visible one lands out of sight). Videos appear
  in the report only as IDs from the recent lines (supersedes 0.5.109's "nothing about what was watched"; never the account).
  Tested by `DiagnosticsTest`. Verified on skipii_qa (debug; release playback of the test download): note after 20 s under a
  bot-checked video, Gmail's compose opened with the ~52 KB report (logcat START …ComposeActivityGmailExternal; the emulator
  has no Google account, so the compose screen itself wasn't seen), Gmail disabled → share sheet, error panel button, About
  tile, engine lines while the test download played.
  NOT verified: a real stuck video's report (#102's cause is still unknown — ask the reporter for one).
- 0.6.3 Morph stack (2026-11-24, GitHub #88: the old level pill sat under the thumb, and the brightness one sat further in
  because only the camera side padded for the cutout). Derek rejected sideways bars / rings ("swiping in one direction and the
  UI showing a different direction sucks") and two rounds of mockups (`docs/design/gesture-levels.html`, `-2.html`), then
  approved NEON's "Morph stack" (`docs/design/morph-stack-neon.html`; Claude's rival `morph-stack-claude.html`), minus its star
  sparks at 100% (Derek: no sparks at the top). `LevelStack` (FullscreenSliders.kt) replaces `SliderLevel`: ten slots at
  34% / 66% of the width (24 / 76% under 520 dp), centred, no box; slot i fills `easeOutCubic(level × 10 − i)` from a 7 dp
  white-38% dot to a 28 × 10 capsule, the top one 36 × 12 with a sheen. The top size hands over smoothly to the next slot
  (`e·(1 − eNext)`; Neon's page jumped at each tenth). Number 18 sp Black above the top capsule; empty dots under it fade
  out. Badge 44 dp: volume = rounded square in `colorScheme.primary` (corner 22 → 12), grey #3B383E + slashed speaker at 0;
  brightness = 9-scallop sun #FFE3A3 turning 0 → 180°, slots amber → cream (`SunSlots`). Everything that follows the finger is
  read in the Canvas draw straight from `FullscreenSliders` (level, raw) — never animate those (Derek: "a delay … with my
  finger"). The flourishes are `StackMotion` clocks run by a withFrameNanos loop only while shown: slot fill pop 1.24/1.18
  (240 ms) and drain 0.88 (180 ms), volume-step number pop 1.09, 100% number 1.2 + badge 1.15 + an alpha ring 1 → 1.68
  (480 ms), mute nudge, arrival lift 11 dp spring (k 480, c 28), rubber band past either end (`raw` keeps
  `OverTravel` 0.26 beyond the ends; `rubberBand`, springs back k 420 c 24 on release). Shadows go through the framework
  paint (`shadowRoundRect` / `shadowPath`: Compose has no drop shadow for plain shapes). Brightness pulled `AutoAt` −0.14
  below 0 = Auto (`releaseBrightness`, label "Auto", BrightnessAuto glyph), above `AutoBackAt` −0.06 manual again. Haptics via
  `view.performHapticFeedback`: GESTURE_START on engage, SEGMENT_FREQUENT_TICK per volume step, CLOCK_TICK per 10% of
  brightness (45 ms apart), CONFIRM at 0 / 100, GESTURE_THRESHOLD_ACTIVATE at Auto, REJECT once per drag past ±0.16 (older
  Android: CLOCK_TICK / CONTEXT_CLICK). TalkBack: a polite live region (`spoken`, every 400 ms while dragging, at once at the
  ends / Auto / lift; strings `video_level_*` in all 13 languages). Swipe range 40% of the height, now kept 130–260 dp.
  Reduced motion: no pops / spin / nudge / rubber band, 100/120 ms fades. Verified on skipii_qa (debug + release) with the
  DebugSeed Tears of Steel download in fullscreen: volume 67% → 100%, brightness stack, Auto. NOT verified: the haptics' feel and
  TalkBack on Derek's Pixel.
- 0.6.4 (2026-11-26, Derek: swiping down out of sideways fullscreen, the phone, still sideways, turned straight back into
  fullscreen). `OrientationController.exitFullscreen` (landscape case) starts a hold: for `ExitRotationHoldMs` 5 s `apply()`
  asks for PORTRAIT whatever the sensor says (`holding`, a Handler re-applies at its end); the forced-portrait release (phone
  upright) works as before underneath. Any exit counts (swipe down, button, Back); `enterFullscreen` (button / swipe up) ends
  the hold. After it, a phone still sideways goes fullscreen again as usual. Test on skipii_qa: `adb emu sensor set
  acceleration 9.8:0:0` (sideways) / `0:9.8:0` (upright). Verified (debug + release): exit, upright → sideways within 5 s
  stays portrait, fullscreen again after 5 s if still sideways; upright then sideways later → fullscreen; swipe up mid-hold.
- 0.6.5 Lagoon (2026-11-26, Derek picked it from the first theme round: `docs/design/themes-claude.html` = Lagoon /
  Marquee / Ink, `themes-neon.html` = Matcha / Fjord / Saffron; Neon's Fjord came out nearly the same teal). Skipii's own
  theme like YouTube's (`SEED_LAGOON` #00677A, `lagoonScheme`, Theme.kt), second in the picker; written out for light and
  dark with tertiaryContainer = secondaryContainer as `completeLedgiiScheme` would. Every text pair ≥ 4.5:1, AMOLED included.
  Round 2 (Derek: themes should be more than a colour change — textures, glows) in `themes-2-claude.html` / `themes-2-neon.html`.
  Round 3 (Derek on round 2: no textures, glows too much — "rethink the design, original themes that could actually work"):
  `themes-3-claude.html` (Studio / Streetlight / Sunday: themes as colour + shape + heading font + depth + a still glow on play /
  selected tab at most) and `themes-3-neon.html`. Shape/font/depth need a one-time theme switch (corners are hard-coded in ~85 places).
  Round 4 (Derek: "No glassy textures. Keep it android"): `themes-4-claude.html` (Fern / Sunbeam / Graphite) and `themes-4-neon.html`:
  colours straight from Google's material-color-utilities (seed + Pixel scheme style: Tonal spot / Vibrant / Monochrome), Skipii's
  own font + corners, no glow / blur / glass / custom fonts; one signature `LobedShape` per theme for small badges (Settings icons,
  picture-less avatars). Generator: npm @material/material-color-utilities 0.3.0, `new SchemeX(Hct.fromInt(seed), dark, 0)`.
- 0.6.6 problem reports (2026-11-26, Derek: "work with Neon to resolve these reports", the Google Doc of the 9 in-app reports
  of 2026-11-25/26; Neon (Gemini 4 Neon) analysed them independently, then reviewed the fixes). Just-ended live streams
  (`StreamType.POST_LIVE_STREAM`, report 3's "No playable stream"): every stream is DASH, `isUrl` false, `content` = segment base,
  `itagItem.targetDurationSec` > 0 (`StreamSelection.isPostLive` / `isUsable`). `PostLiveManifests` (YouTube.kt) builds NewPipe's
  `YoutubePostLiveStreamDvrDashManifestCreator` manifests on the extraction thread (it asks YouTube for the segment count — a
  network call, so never in `createMediaSource`, which runs on main) for the Auto ladder + picks; the media source reads the
  creator's cache, else falls back to `info.dashMpdUrl`. Probed: the dashMpdUrl's segment links 403 from ~segment 42 on (stalls
  every ~20 s for fresh links); the per-stream links served 400 segments. `DecoderLimits` + `DecoderStepDown` (PlaybackService.kt):
  a Redmi's c2.qti.avc.decoder failed every 1080p60 (`DECODER_INIT_FAILED`, "format_supported=YES") while 720p60 played; the
  service notes the format (per process only: a busy decoder mustn't cost HD forever), rebuilds the item at the same spot, and
  `pick` / `autoLadder` / `heights` leave out that format and anything taller (same height at lower fps stays). Decoder fallback to
  software was NOT enabled (1080p60 in software on a weak phone stutters worse than 720p). Test: a throwaway codec adapter factory
  in `SyncedRenderersFactory` that throws for height ≥ N, with quality pinned (Auto switches rungs without a new decoder).
  `PlayerState.show(startPlayback)` pauses + stops the previous item at once (it played on under the new video's spinner and its
  bot-check error for 2 minutes, report 1; its errors landed on the new video, report 5); `onPlayerError` ignores an item that
  isn't `current`, and anything while `StreamRecovery.recovering == current.id` (also set by the step-down). Extraction:
  `Net.extractorClient` = callTimeout 20 s (no limit before: 20–44 s spinners with no log line, reports 2/9); every extractor
  call is tracked and cancelled on a network change (`Net.networkChanged`, which also evicts the pool), and
  `Net.onceMoreAfterStall` retries a stalled load once (timeouts / cancels / resets, never UnknownHost). Slow (>4 s) or failed
  extractor requests are logged ("extractor: POST host/path …"). `Net.networkUps` (any network after none or another): an error
  from no connection, a stall or the bot check (`retryOnNetwork`) retries by itself — the bot-check hint is airplane mode.
  `BotCheck.retrying`: an IOException after a bot check rethrows the bot check (Android cuts an idle backgrounded app's DNS,
  report 7 said "Couldn't reach YouTube" on working Wi-Fi); `ensureActive` before setting `waiting` (a cancelled load kept the
  note on later videos). Stuck note not shown while the bot-check note is. `isBuffering`'s `recovering == current?.id` was
  null == null with nothing open (Neon): "loading" forever, and the Shorts bank (`mainBusy`) never filled. Qualities are named
  by the SHORT side (`StreamSelection.side`): an upright video's best saved "1920p"/"1126p" and pinned every later landscape video
  (reports 3, 5); Auto now reaches 1080×1920 on upright videos (supersedes 0.5.51's note on the 1080 cap); non-standard saved
  heights go back to Auto once (`quality_short_side`). Report: engine's own item, open requests only for the current item
  (replaced sources never report their cancels: "oldest 944 s" ghosts), decoder limits; crash headers carry the version.
  Neon's review (all fixed): NewPipe swallows a failed VISIONOS request and returns no separate streams — a load with none
  after any extractor stall (`Net.lastStallAt`) throws as a stall instead of being cached 4 h; the first network never
  cancels (`networkChanged(first)`); the body read is inside the tracked call; PlayerFallback uses `extractorClient`; the
  network retry waits 1.5 s and never runs off screen / on Shorts (deferred to `setBackground(false)` / `setVideoAside(false)`);
  while the engine still holds the stopped previous video (`engineOnOther`), position/play state read as this video's
  (0, paused), Play retries a failed one instead of resuming the old, seeks are ignored, and the surface's old frame is
  hidden (`videoStale`); DecoderStepDown runs before StreamRecoverer, skips downloads and items without links, clears on
  stop; decoder limits and the decoded label use the short side; a done-but-failed in-flight load is replaced, not rejoined.
  Tested by `ProblemReportsFixTest`. Verified on skipii_qa (debug; release: normal + post-live playback): post-live j68psVPvLy0
  (1-s segments) 70 s with no 403, climbing to 1080p; old video idle the moment the next opens; throwaway 1080p/720p decoder
  refusal → 480p at the same second, no error; airplane mode on → error, off → retried and played. NOT verified: a real
  Redmi, report 2/9's hang cause (no per-request log then; now there is), the bot check itself (still needs PO tokens /
  NewPipeExtractor 0.27's clients — 0.27.0 removed ANDROID/IOS PO-token paths, an upgrade would touch `PlayerFallback`).
- 0.6.7 YouTube links (2026-11-26, Derek: "open YouTube links in our app instead of the YouTube app"). Checked on skipii_qa
  (Android 16, YouTube installed): the YouTube app is verified for youtube.com / www / m / youtu.be and Android keeps a
  VERIFIED app over a user-picked one, so Skipii's Add links alone changes nothing; YouTube's own links must go off first
  (Open by default › "In your browser" on 16; "Open supported links" switch on older Android). `YouTubeLinks.status`
  (Description.kt): resolves a sample link per host (manifest `<queries>` for those hosts + any https browser) → Skipii /
  OtherApp (resolved package handles the link and isn't a browser; Android's chooser isn't among a link's handlers) / NotYet.
  Settings › About `OpenLinksSetting`: status line (re-read on resume), and while another app has them, step rows 1 (that
  app's Open by default page) and 2 (Skipii's). Manifest also takes /embed/ /v/ /c/ /user/ /hashtag/ and `vnd.youtube:`
  (`fromVndYouTube`; not a web link, so Android shows its Open with sheet). Test: `pm set-app-links-allowed --user 0
  --package com.google.android.youtube true|false`, `pm set-app-links-user-selection --user 0 --package com.skipii false all`.
  Verified on skipii_qa (debug): status + both steps through Android's pages, ✓ after, youtu.be?t= / m. / embed open in Skipii.
  NOT verified: Derek's Pixel, One UI's wording of those pages.
- 0.6.8 live streams (2026-11-27, Derek: "build all 4, everything in the mockup" — `docs/design/live-streams.html` / `.md`;
  his answers: show live by default, chat in fullscreen too, Skipii's OWN reminders). Live.kt (setting, `LiveSchedule`,
  `LiveReminders`, wording, `Player.liveBehindMs`), LiveChat.kt (feed, `LiveChatState`, card / panel / fullscreen column),
  LiveUi.kt (badges, Notify me, `UpcomingStage`, `GoLivePill`, `LiveChip`). PLAYBACK = YouTube's HLS playlist
  (`StreamInfo.hlsUrl`, YouTubeMediaSourceFactory.liveSource), NOT the DASH manifest: signed out its segment links 403
  ~45 s after extraction (no PO token) while HLS's kept working 4+ min (probed on CNN with /tmp linklife script; the
  DASH version drained, hit BEHIND_LIVE_WINDOW and took 23 s to recover). Cost: the rewind window is the HLS playlist's
  (~1 h CNN/FOX, ~35 s ABC), not DASH's 4 h. DASH only without HLS. The iOS client stays off (`dashMpdUrl`/`hlsUrl` come
  anyway). `LiveConfiguration` target = 3 segments + 1 s (16 s at 5 s segments). Quality: `LiveHlsParsers` keeps the picked
  variant (nearest below) and drops what DecoderLimits refused, every audio rendition, no subtitle group (YouTube's live
  WebVTT segments came back EMPTY — live captions not built). Feeds: `InnerTube.keepLive` (setting on) replaces the old
  drop; `isUpcoming` = upcomingEventData / UPCOMING overlay; VideoItem `live` / `upcoming` / `startsAt` (views = watching /
  waiting; lockups count "watching"/"waiting" parts). Home's Live chip only skipped while the setting is off. Live rules in
  the service: no ResumeStore spot (watched after 60 s played), no SponsorBlock lookup, 1× at start and `LiveGuard` drops a
  >1× speed to 1× at the edge, BEHIND_LIVE_WINDOW → seekToDefaultPosition, WatchTimeReporter start ping only,
  StreamRecoverer counts time (not position) and resumes at the edge when it was there, live activity chip "LIVE"
  (setShortCriticalText). UI: `PlayerState.isLive / liveBehindMs / atLiveEdge (< LiveBehindMs 12 s) / goLive()`; positions
  are the window's; a forward seek to the edge = goLive; +step dimmed at the edge (bar + overlay); the bar's line = position /
  `seekSpanMs` with a dot past its end (red at live, grey behind); "2:14 behind · Go live" floats over the bar (`GoLivePill`, on the video
  while a panel covers the bar); scrub label "−12:30" + aired time; fullscreen/on-video overlay: `LiveChip` + "−12:30 behind
  live", "1 hr. ago … Now" under the scrubber; TV/tabletop/widget/mini-player show LIVE. Details line "1.4K watching (red) ·
  Started 5 months ago" (`liveSince` = NewPipe uploadDate: a 24/7 stream's broadcast start). No Download for live; no
  queue/download for scheduled. CHAT: watch page `conversationBar.liveChatRenderer` (CommentFeed.load passes it on with the
  watching count) → `live_chat/get_live_chat` (postAny; ~10 s pages, messages let out evenly over the wait); the first
  answer's header holds the full Top / All tokens (the watch page's are stubs that 400 alone); replays
  `get_live_chat_replay` with `playerOffsetMs`, re-asked on a seek outside what's fetched; polled only while the card /
  panel / column is on screen (`AttachChat`); watching count from `updated_metadata` every 30 s. Sending (signed in) =
  `live_chat/send_message` with the actionPanel's sendLiveChatMessageEndpoint params — NOT verified (no account here).
  Card replaces the comments card when comments are off (live), above it on replays. SCHEDULED: NewPipe throws
  LIVE_STREAM_OFFLINE (`LiveSchedule.isOffline`); `PlayerState.waitForStart` asks `player` (WEB, anonymous) for
  `scheduledStartTime`, again a minute before and every 15 s after, then opens it. Reminders: prefs "live_reminders",
  WorkManager unique "live-reminder-<id>" at the start time, network; begun → "X is live now" (channel "Live reminders",
  high importance), moved later → rescheduled, not begun → every 90 s for 30 min then "is starting"; tap = NewVideos extras.
  Debug: `am broadcast -n com.skipii/com.decio.skipii.DebugSeed --es live_reminder <live id>` fires one now. Tests:
  `LiveStreamsTest` (captures live_*.json). Verified on skipii_qa (debug): CNN/FOX play (480p→1080p), pause 45 s → "0:52
  behind", Go live, chat card/panel/Top·All/fullscreen column, chat replay on a past stream, LIVE cards in search, scheduled
  page + Notify me + reminder notification + tap opens it. NOT verified: sending chat, Super Chat look (none captured), a
  scheduled stream actually turning live while open, upcoming LOCKUP cards (only videoRenderer captured), signed-in Home's
  Live chip, Derek's 5G (bot check), the TV / tabletop pieces on screen.
  Neon's audit (Derek: "have neon double check"; 25 findings, then two re-checks, all fixed; /tmp/neon-live-*.md): the edge
  is the WINDOW'S DEFAULT POSITION (`liveEdgeMs`, `liveBehindMs` = edge − position; the wall-clock offset only once a pause
  outlasted the window) — never position + behind, never the phone clock; bars/scrubbers span window start → edge
  (`seekSpanMs`) and draw "now" at the edge while at live (`shownPositionMs`; a ~35 s window put the edge mid-bar). A rebuilt
  live item (fresh links, quality, decoder step-down) goes back with `reopenLiveAt(index, airedAt, mediaId, staleUid)`: the
  edge, or the same moment once the NEW window (not the replaced one, `windowUidAt` before replacing) says where it starts.
  "Was at the edge" for a recovery = `LiveEdgeWatch` (LiveGuard notes it each second while playing; cleared on pause /
  transition, renoted on seek). `isLive` = details' word, the card's until then. Seek back never snaps to live; Go live
  from a scrub keeps play/pause. LiveGuard: ≤ 3 window recoveries a minute, shows the spinner via StreamRecovery. Reminders:
  `LiveStatus.Gone` (ERROR/UNPLAYABLE), no answer (bot check's LOGIN_REQUIRED without details) = retry (≤ 12 tries), re-read
  after the request (removed meanwhile = stop), `dueSince` for ones with no time, worker reschedules with APPEND_OR_REPLACE.
  Chat: per-video send job, drip only new messages, expired token → start over, author bans applied, replay throttled (3 s,
  quiet stretch +20 s) and capped (3,000), Super Chat colour fallback. Lockup counts by `COUNT_PART` (number + views /
  watching / waiting), so "The View" stays a channel.
- 0.6.9 Polish (2026-11-28, Derek): `values-pl` (every strings file; plurals one/few/many/other, `other` = genitive singular
  for fractions; counts "1,2 tys." / "mln" / "mld"), `Choice("pl", "Polski")` after Italian, `locales_config.xml`. Language
  names keep the app's capital first letter ("Gdy język to nie Polski"), as in the other languages. Verified on skipii_qa
  (release): Home, Settings, the Language list, playback in Polish. NOT verified: every Polish string on screen.
- 0.6.10 people (2026-11-29, GitHub #103 + its guest-mode comment; Derek picked Claude's option A "Profiles" in
  `docs/design/accounts-claude.html` over Neon's `accounts-neon.html`). People.kt + PeopleUi.kt. A `Person` (id, name, colour,
  Google name / photo / handle copied from their account, `locked`) per person; `People` (prefs "people", shared) holds the list,
  `activeId`, `notifyEveryone`, `generation` (0.6.11: `askOnOpen` gone, `holdTipDue`). EVERY per-person store
  opens its SharedPreferences through `People.prefs(context, name)`: `People.PerPerson` = account (SecureStore), appearance,
  playback, captions, sponsorblock, bells, feed, sub_groups, search, resume, session, watched, recent, library. The first person
  (`MAIN`) keeps the old file names (no migration); others are `p_<id>_<name>`. Shared: downloads, language, update, crashes,
  live_reminders, people. A new per-person store must go through `People.prefs`, be listed in `PerPerson`, re-read in
  `People.reloadStores`, and its `init` must CLEAR its in-memory state first (inits run again on every switch). Switch
  (`People.switchTo`, main thread, from `PeopleUi.switchingTo` under a 160 ms cover): `PlaybackService.handOver()` pauses, saves the
  spot + last watch ping for the person watching, empties the player with `SessionSaver.hold` (held until the player has items again:
  the engine reports the emptied player once more a moment later, which wiped the next person's session) and bumps `handOvers`
  (an `onAddMediaItems` lookup started before it fails = dropped, so the last person's restore can't land in the next one's
  player); then stores reload and `generation++`: MainActivity keys `SkipiiApp()` on it, so every page / feed / PlayerState starts
  over and the new PlayerState restores the new person's own session. Account: each person's session is an `AccountJar` (cookies, client version, visitor id); `InnerTube.post`
  and the watch pings keep the jar they STARTED with (`WatchSession.jar`), so a late answer never merges one person's rotated
  cookies into another's or reports their watch time on the wrong account (`PeopleTest`). Guest (`GUEST`): a person whose files are
  emptied on the way in and out (and at start if the app died in guest); signed out; sign-in is refused (`signIn` in SkipiiApp);
  Home = `GuestHome` (strip with Leave, search, topic chips that run a search, Top on YouTube since 0.6.14), Subscriptions / Library =
  `GuestNotHere`. UI: header avatar = `PersonAvatar` (Google picture, else initial on `PersonColors`; guest glyph `GuestGlyph`); tap =
  Settings, HOLD = `PeoplePicker` card (`personHold`: the hold's finger is tracked on the Initial pass, lifting over a face picks it;
  faces report `boundsInRoot`); "Now watching as …" note; `AddPersonSheet` (name, colour, Google or no account; with Google the new window
  opens sign-in via `PeopleUi.signInNext`). Settings › People (was Account; `SettingsPage.Account` kept as the enum): everyone, Guest,
  Add, the active person's Google account, what's kept per person, whose notifications; a row opens `PersonSheet`
  (rename, colour, switch, sign out of Google even when not active via `People.signOutOf`, lock, remove with a second tap). Lock =
  the phone's own (`PersonLock`: BiometricPrompt BIOMETRIC_WEAK | DEVICE_CREDENTIAL on 11+, device credential on 10, the
  keyguard page on 7–9 (0.6.19: Android 9's BiometricPrompt has no device-credential option and threw without a negative button); needs USE_BIOMETRIC in the manifest — without it authenticate() crashed); asked to switch to, (un)lock or
  remove a locked person; unavailable without a screen lock. NewVideos checks every person's bells (`Bells.readSaved` for the ones
  not active; the Subscriptions-feed fallback only for the active person), subText "For Sara", EXTRA_PERSON → `NewVideos.openingFor`
  → the window switches first (lock asked), then the new window opens the video. Strings `strings_people.xml` (14 languages). Test
  on skipii_qa: a screen lock for the lock (`adb shell locksettings set-pin 1234`, clear with `locksettings clear --old 1234`; the
  prompt screenshots black), a notification tap = `am start … --es com.skipii.video.id <id> --es com.skipii.video.person <person id>`
  (no spaces in extras: one breaks the rest). Verified on skipii_qa (debug; release: switch + playback): add, hold-slide switch, switch
  mid-video (spot + session kept for both, across force-stop), guest in/out (files emptied), topics, People page, rename, lock with
  PIN / cancel, notification for the other person. NOT verified: two real Google accounts (no account here), the notification worker
  for a non-active person's bells, a real fingerprint, TV / wide windows on screen.
- 0.6.11 people, round 2 (2026-11-29, Derek). NO "Who's watching?" on opening (removed whole: `WhosWatching`, `askOnOpen`, its
  Settings row, PlayerState's `restoreAfterPick`; an old "ask_on_open" pref is dropped on the next write): Skipii always opens as
  whoever used it last. Names: a Google person is called what their channel is called (`Person.displayName` = googleName first,
  `Person.google`) and has no name field (`PersonSheet` shows name + colour only when `nameable`: no Google); `AddPersonSheet` is
  steps (`AddStep`): Choose (Sign in with Google · Another channel of <Google account> per Google account on the phone · Continue
  without an account) → NoAccount (name + colour, Add needs a name) / Channels. Brand channels (Derek: "only the primary account is
  going through"): `InnerTube.accountChannels` asks `account/accounts_list` (requestType ACCOUNTS_LIST_REQUEST_TYPE_CHANNEL_SWITCHER,
  then a plain body, then the old `/getAccountSwitcherEndpoint`), `parseAccountChannels` reads each `accountItem` /
  `accountItemRenderer` (name, `channelHandle` / @byline, photo, `pageIdToken.pageId` or the signinUrl's `pageid=`, `authuser=`,
  `isSelected`; per `accountSectionListRenderer`, the header's email = `googleAccount`; disabled ones dropped) → `YouTubeChannel`.
  `AccountJar.pageId` / `authUser` (SecureStore keys page_id / auth_user) go on every signed-in request: `X-Goog-PageId` +
  `X-Goog-AuthUser` (`identify`, also the watch pings) and `context.user.onBehalfOfUser` (InnerTube.post). `completeSignIn` returns
  the channels and writes down whichever was selected; with 2+ `SignInScreen` shows "Which channel?" (`ChannelChooser`, Keep <name>).
  Changing channel (`ChannelSheet`: Settings › People's Switch channel pill and the person sheet) = `PeopleUi.channelTo` →
  PeopleLayer's cover → `Account.useChannel` (identity + profile written, bells + the Subscriptions row cleared) → `People.reopen()`
  (stores reloaded, `generation++`, the video plays on). Add › Another channel = `People.addChannel` → `Account.copySession` (cookies,
  client version, visitor copied to the new person's store, acting as that channel; no second sign-in; each copy rotates its own
  cookies from then on). Channels someone on the phone already is (`People.usingChannel`, by pageId + Google address) are dimmed
  "On this phone as X". Hold tip (Derek: tell new users once, as the second person arrives): `People.holdTipDue` set when the list goes
  1 → 2 and prefs "people" `hold_tip_seen` isn't; `HoldTip` (PeopleUi) = a breathing primary ring on the header picture
  (`PeoplePicker.avatar`, reported by `personHold`, cleared when that header leaves) + an inverse-surface card under it with Got it;
  placed by SkipiiApp only while a page header is what shows (not over sign-in, Settings, the player, Shorts, channel / playlist /
  history / downloads, a switch); a hold opening the card counts as seen; not on TV. Tested by `PeopleTest` (accounts_list.json is
  HAND-WRITTEN in the switcher's shape, no account capture; headers; names). Verified on skipii_live (debug): add sheet steps, no-account
  name step, tip after the switch, Got it + force-stop = opens as the last person with no picker and no tip, hold card. NOT verified
  (no Google account on any emulator): the accounts_list request shape and answer, brand channels acting through X-Goog-PageId
  (feeds, likes, subscribes, history pings), the sign-in channel picker, copied sessions staying signed in side by side.
- 0.6.11 video surface (2026-11-29, Derek: "implement as much of the PR as we can", GitHub #106 by
  BhupendraSharma-eng, merged by hand into the uncommitted tree).
  Android 13+: the main video is a SurfaceView (`VideoViews.surfaceView`, VideoSurface.kt): the display hardware shows the frames
  (an HWC overlay), measured on skipii_qa 4–5× fewer app frames while playing (382 → 82 per 20 s) and roughly half the app CPU.
  Android 12 and older keep the old TextureView + `SharedVideoTexture` (Derek): SurfaceView corners / scale / fades follow the
  morph reliably only from 13. Debug builds: `adb shell setprop debug.skipii.texture 1` + restart = the TextureView path on any
  Android (back: `0`). SurfaceView rules learned: (1) moving it detaches it and destroys its surface, so `surfaceCreated` sets the
  player's surface again and `surfaceDestroyed` clears it on the engine itself (`PlaybackService.clearVideoSurfaceSync`, same
  process) before returning; (2) it shows BLACK until it has a frame and can't be faded, so `PlayerState.coversPicture` lays the
  thumbnail OVER it until this video's first frame, until a new surface has one (`VideoFrames.surfaceHasFrame`, an ended video
  never redraws), while stale, and for a sound-only download (the restored mini-player was a black box); (3) moved by
  movableContentOf WITHOUT leaving the window (window rebuilt with the player open: dark mode switch, fold), it kept the size its
  surface was made at and drew in a mini-player-sized box in the stage's corner: an OnLayoutChangeListener calls
  `holder.setFixedSize(view size)` on every size change; (4) audio only = INVISIBLE (destroys the surface). The main player no
  longer shifts its clock by `AvSync` (`SyncedRenderersFactory(shifted = false)`; a SurfaceView honours frame times, and below
  13 AvSync can't measure): AvSync's offset is the Shorts TextureViews' only, it used to leak into the main player after Shorts.
  Also from the PR: position polling only while the window is STARTED, `BarProgress` / `MiniDetails` / hidden overlay stop
  recomposing every 250 ms. A "Tinted" theme built on it (the open player wearing the scene's colours; option B of
  `docs/design/ambient-glow.html`) shipped in the 0.6.11 Drive APK and was REMOVED the same day (Derek: wants one that's alive
  everywhere, Home included; new round `docs/design/alive-themes-claude.html` / `-neon.html`). Its stored seed "#6B6B73" falls back
  to the default theme (`ThemeSettings.init`). Lessons kept for a successor: read colours from the smallest STORYBOARD level
  (free; PixelCopy of the SurfaceView cost ~20 points of emulator CPU, a copy stalled up to 0.5 s), and every MaterialTheme
  colour-scheme change recomposes the whole subtree (static local): step a fade (10 steps) and rest ≥ 4 s between changes.
  Verified on skipii_qa (debug + release, Android 16): YouTube playback ("adaptive video … + audio itag 140"), minimize / expand /
  paused moves / ended, fullscreen, audio only round trip, dark ↔ light window rebuilds mid-video, forced TextureView path
  (playback, mini). NOT verified: a real Android 12-or-older phone
  (no such AVD fits on the Mac's disk), Derek's Pixel (feel, battery), PiP and Shorts on the SurfaceView path on screen, TV.
- 0.6.13 Spotlight (2026-11-29): REMOVED at Derek's request the same day (was option B of `docs/design/alive-themes-claude.html`).
  Its stored seed "#5B6470" falls back to the default theme (`ThemeSettings.init`).
- 0.6.14 guest Home "Top on YouTube" (2026-11-29, Derek's 8076.png: guest should show top YouTube videos; the Shorts card
  there is gone). `TopVideos` (TopVideos.kt) → `LibraryData.top` → `GuestHome` = `FeedList` with the strip / search / topics as
  its header and a "Top on YouTube" heading (`people_guest_top`). YouTube's Trending page is GONE (NewPipe's "Trending" kiosk:
  "Could not get Now or Videos trending tab"); its trending_music / trending_movies_and_shows kiosks came back EMPTY; a fresh
  visitor gets no Home. What answers anonymously (probed 2026-11-29): the "Top 100 Music Videos United States" chart playlist
  (PL4fGSI1pDJn69On1f-8NAvX_CYlx7QyZc, from the Music topic page UC-9-kyTW8ZkZNDHQJ6FgpwQ's Top Charts shelf; that page's own
  videos are rising artists), the Sports (UCEgdi0XIXXZ-qJOFPf4JSKw) and News (UCYfdidRxbB8Qhf0Nx7ioOYw) topic pages, and the
  trending_gaming / trending_podcasts_episodes kiosks (`YouTube.kiosk`, forced US / en). Fetched in parallel, 30 per source,
  dealt in turn (`deal`), no live / upcoming / ≤60 s videos; one page (pull to refresh reloads); all failing = the list's error.
  Logs "top videos: <source> N". Verified on skipii_qa (debug + release): all five sources, the feed under the topics.
- 0.6.15 issue batch (2026-11-30, Derek's triage of GitHub issues/PRs). Autoplay (#92, `Autoplay` in PlaybackModes.kt, prefs
  "playback" `autoplay`, per person, default OFF): the switch is WORDS beside "More videos" (`MoreVideosHeader`, PlayerUi.kt:
  "Autoplay on" primary / "Autoplay off" muted; Derek). With nothing queued, `PlayerState.autoplayNext` = the first of the
  details' related that isn't live / scheduled / ≤60 s, preferring one `WatchedStore` hasn't seen; `upNext` (queue first, else that)
  feeds the Up next pill + countdown and `playNextUp`; `autoplayAtEnd` (onEvents, STATE_ENDED, not cancelled) opens it with
  expand = false. It lives in the UI's PlayerState: with no window (Back out of the app) nothing autoplays. Portrait "on the
  video" controls (#93): the top row is audio only · PiP · gear, the gear opens `PlayerSettingsSheet` (a sheet: the upright video is
  too short to hang fullscreen's card from the gear) whose rows open the existing sheets; Derek declined smaller pop-ups. Chapters
  in fullscreen and on the video (#46): the chapter name beside the time is tappable (fullscreen: the gear's card opens on its new
  `DropKind.Chapters` page, `SettingsDrop(startPage)`; portrait: `ChaptersSheet` with storyboard thumbs); the hub has a Chapters
  row; both honour `ChaptersStayOpen`. Long-press on a queued video (#49 part 2): `VideoOptionsSheet` offers Play next
  (`moveToNext`, only when not already first) + Remove from queue (`removeQueued`, Undo re-adds at the same index) and never Add
  to queue; the playing video offers neither. The player's own note is now `QueueMessage` (Undo button; the old ActionMessage had
  none). New-video notifications (#90): a Watch later action when the bell's owner is signed in → `WatchLaterReceiver`
  (NewVideos.kt, goAsync) saves with THAT person's jar (`Account.jarOf`, `InnerTube.setInPlaylist(jar = …)`), cancels the
  notification, toasts. Declined (closed not planned): #99 one-line first comment, #34 two-line titles, #49 part 3 "Play in full
  screen", #36's hold −/+ on the bar for 2× (fights the bar's sideways scrub). Verified on skipii_qa (debug, YouTube playing
  normally that day): autoplay countdown + advance (several in a row), gear sheet → Chapters sheet → seek, fullscreen chapter
  card → seek, queued-video menu (Remove only at #1, Play next + Remove further back, Play next moves it up, Remove + Undo).
  NOT verified: Cancel on autoplay's countdown (adb couldn't hit it in time; same `upNextCancelledFor` path as the queue's),
  the notification button (needs a signed-in account with a bell), the release build's feel on Derek's Pixel.
- 0.6.16 (2026-11-30, Derek): upright tablet player (#61, Derek picked A "Stacked" in `docs/design/tablet-portrait-player.html`):
  `PlayerLayout.Stacked(moreWidth)` when a wide window without a fold is taller than wide (MainActivity): the player right of the
  rail like `Tablet` (`playerStart`, `statusBleed`), the video across that width (`stageWidth` = window − rail), under it
  `DetailsList` (weight 1) + `MoreVideosColumn` (42% of the pane, 240–400 dp); panels rest over the details pane. Sideways keeps
  `Tablet`. Autoplay's words (`MoreVideosHeader`, 0.6.18 after Derek
  rejected 0.6.16's whole-phrase roll + squish + haptic as "too much" and 0.6.17's plain cross-fade): split strings
  `video_autoplay_label` + `video_autoplay_state_on/off` (14 languages; on an RTL-language phone the state word sits left of the
  label). "Autoplay" never moves; the state box holds BOTH words (as wide as the longer), and a 300 ms `Motion.Emphasized` swap
  moves them in graphicsLayer only: turning on, the new word rises from 14 dp below while the old one rises away; turning off,
  down; each fades and blurs up to 6 dp (`BlurEffect`, Android 12+; reduced motion = 120 ms fade, no move/blur). Movement is
  draw-only, so the row's baseline (alignByBaseline with "More videos") never moves — a moving child's baseline dragged an
  AnimatedContent box along in 0.6.16. Verified:
  skipii_tablet upright (video full width beside the rail, details left, More videos right, no gap) and sideways unchanged;
  the 0.6.18 swap on skipii_qa (screen recording at animator scale 8). The tablet AVD showed "Skipii isn't responding" around rotations: its System UI sat at 160% CPU with
  load 18–20 (it had ANR'd itself before Skipii opened) and Skipii's main thread was waiting in a Binder call, ~0–4% CPU idle —
  the overloaded emulator, not a loop. Run that AVD alone.
- 0.6.19 Android 7 (2026-11-30, GitHub #107, peteramir; Derek: "do both", Android 7 + the 8–9 crashes the check found).
  `minSdk` 24 (was 26). Find what breaks with a lint run limited to NewApi / InlinedApi (a temporary `lint { checkOnly += …;
  abortOnError = false }` block); it found every spot below except two that only showed on the emulator. Below 26:
  no notification channels (each `ensureChannel` / `canNotify` returns early; `NotificationCompat` ignores the channel id),
  `notificationSettingsIntent` (UiKit.kt) = the app's info page (Android 7's notification switch lives there; 8+ the app / channel
  page), self-update permission = `Settings.Secure.INSTALL_NON_MARKET_APPS` and the Security page (`Updater.canInstallApps`),
  no picture-in-picture (`PipController.supported` false: Android 7 has it on TVs only, without PictureInPictureParams).
  Launcher icon: adaptive icons are 8+, so `mipmap/ic_launcher.xml` + `ic_launcher_round.xml` are VECTORS of the brand mark on a
  white rounded square / circle (Android 5+ draws vector launcher icons; `mipmap-anydpi-v26` still wins on 8+). Found only on
  the emulator: (1) `AvSync`'s `Choreographer.VsyncCallback` (Android 13) was built when AvSync loaded, so Android 7 threw
  NoClassDefFoundError on the first video frame; now `by lazy`. Never build an object of a newer-Android interface / class in
  an initializer, even behind SDK checks elsewhere (lint doesn't see it; Android 8–12 likely crashed the same way while the main
  player used the shifted renderer, unverified). (2) Android 7–8.1 hand focus to the first focusable view when one is cleared (9
  stopped that): the Compose view took it and put it back on the search field, so the keyboard came straight back after Search /
  Back and results never showed. MainActivity makes `android.R.id.content` focusable-in-touch-mode, FOCUS_BEFORE_DESCENDANTS,
  below 28 except on TV (the remote needs the Compose view focused). Also fixed for 8–9: `onTaskRemoved` read
  `TaskInfo.taskId` (Android 10; `taskIdOf` uses RecentTaskInfo.id below), and `PersonLock.ask` used BiometricPrompt on 9.
  Test: AVD `skipii_n` (Android 7.0 google_apis arm64, port 5570). The emulator wants 7.4 GB free for a new data partition and
  rewrites the config to 6 GB; with the Mac's disk nearly full it starts only if `userdata-qemu.img` already exists (copied from
  the AVD's userdata.img) — `emulator -avd skipii_n -port 5570 -no-window -no-snapshot -no-audio -partition-size 2048`. Verified
  (debug; release playback): launch, icon, search + keyboard, playback 480p→720p, tools card without PiP, fullscreen in/out,
  mini-player, Shorts, Settings › Notifications → app info page, Recents dismiss. Every server Skipii uses chains to roots
  Android 7.0 trusts (GTS → GlobalSign, Sectigo → USERTrust). NOT verified: Google sign-in on Android 7's WebView (frozen at
  Chrome 119), the self-update permission page, a real Android 7 phone's speed, Android 8–9 on screen (no AVD).
- 0.6.20 (2026-11-30, GitHub #108, nsk-47; Derek: "agree with user"): autoplay beside "More videos" is a real Material switch
  (Settings' look, `AutoplayToggle`), not the words of 0.6.15–0.6.18 (supersedes those; "Autoplay on" broke onto two lines on
  the reporter's phone). "Autoplay" + switch, the pair toggles, mirrored and on the left on an RTL-language phone. Strings
  `video_autoplay_on/off/state_*` removed; `video_autoplay_label` kept (es/vi colons dropped). `MoreVideosHeader` is a custom
  Layout: the toggle gets what it asks for, up to the row minus the title's intrinsic width + `TitleSlack` 24 dp (never under 40%),
  its word ellipsized; the title fills the rest. Measuring the title at its own intrinsic width wrapped Arabic "فيديوهات أخرى"
  onto two lines. Verified on skipii_qa (debug; release playback): English, Arabic, Italian at 360 dp + font 1.3 (one line,
  "Riproduzi…"), on → next video autoplays, off.
- 0.6.21 (2026-12-01, GitHub #109, peteramir, Lenovo K6 Note on Android 7; Arabic phone, Skipii set to English): turned
  sideways, the open player stayed the portrait layout in a landscape window (status bar shown, stage at 60% height) instead of
  fullscreen. Cause: `AppLanguage.wrap` (below 13, attachBaseContext) built its context from a COPY of the whole Configuration,
  so the override pinned orientation / screen size as they were at start and `LocalConfiguration` kept saying portrait. The
  override is now an empty `Configuration()` with only the locale. Never override with a full Configuration copy. Repro on
  `skipii_n`: prefs "language" `tag` = es, open a video, `adb emu sensor set acceleration 9.8:0:0`. Verified (debug + release):
  fullscreen in, upright again out, still Spanish. NOT verified: Android 8–12 (likely the same bug; no AVD fits on the disk).
- 0.6.22 (2026-12-01, GitHub #110, same reporter): 0.6.21 didn't fix it on the Lenovo (English picked: still stuck; the
  phone's own Arabic: fine), while the emulator with the reporter's exact setup (Arabic phone, `tag` en, release 0.6.21) worked —
  that ROM still hands a language-wrapped window a stale configuration. Safety net `WindowShapedConfiguration` (Adaptive.kt, around
  setContent, only while `AppLanguage.wrapsWindow`): the decor view's size (layout listener) is the truth; when it clearly (1.2×)
  contradicts `LocalConfiguration`'s orientation, the provided configuration flips orientation and swaps screenWidthDp /
  screenHeightDp; logs "window config stale: …" (shows in problem reports). Not on near-square screens or in multi-window.
  Corrects only when the size changed AFTER the configuration last did (`sizeWhenConfigChanged`): on a healthy phone the new
  configuration lands a moment before the new size (6 false corrections in 3 turns without that check). It always provides the
  value (never switches between provider and no provider), or a correction would restart the whole window and the player.
  Verified on skipii_n (debug; release playback): healthy rotations = 0 corrections, fullscreen in/out; a throwaway build with
  the old full-copy wrap (the stuck case) = corrected, fullscreen in/out, video playing on. NOT verified: the reporter's Lenovo.
- 0.6.32 bug digest (2026-12-21, 65 reports; write-up with the measurements in `docs/bug-digest-2026-12-21-fixes.md`).
  "YouTube refused the stream" at 0:59 (`DirectLinks`, PlayerSources.kt): YouTube cuts some anonymous VISITOR IDS off after
  ~65 s of every direct link (HTTP 403 past that byte; all requests of an id or none; ~1 id in 5; clients 1.02 and 1.04 alike, so
  an extractor upgrade doesn't fix it) while the HLS playlist in the same answer plays whole. `StreamCache.extract` asks for
  the audio link's last 2 bytes (~0.1 s, videos > 60 s): 403 = `cutOff` → `StreamCache.playsHls` → `HlsMediaSource`, and the
  visitor id is dropped. A 403 mid-video = `noteRefusedInPlay` (HLS for that video for an hour, new visitor id). Downloads, the
  Shorts bank and Shorts need whole files: `StreamCache.direct` asks again as a new visitor, up to 4 times. `HlsChoice.keep`
  filters the playlist like `StreamSelection` (one codec, ≤1080p on Auto, picked height, DecoderLimits) and keeps ONE audio
  language: YouTube lists dubs alphabetically with no default, so unfiltered the player takes any. No PO tokens. Force it in
  debug: `adb shell setprop debug.skipii.cutoff 1` + restart. Kids' videos: VISIONOS says UNPLAYABLE for every one →
  `PlayerFallback.madeForKids` asks IOS_PRODUCER. Queue: `onAddMediaItems` asks YouTube NOTHING; `LinksLater` fetches a
  queued video's links when the player reaches it (one ahead: `NEXT_AHEAD_US`, the next waits until 60 s before the end).
  Never look links up on add again (52 queued = 76 s spinner + bot checks). Memory: the back buffer is a fixed 3 min of TIME
  (ExoPlayer reads its length once, at construction), ~560 MB at 2160p on a 512 MB heap; `TrimmedSource` / `BackBufferTrim` cut
  it once the player holds > 110% of the budget (now 45% of the heap); `StreamLoads` keeps 48 videos' links. Services:
  `SafeNotifications` (late cover picture in the background), `onStartCommand` puts a notification up and down for a media
  button on 8+ (repro: `adb shell am start-foreground-service -a android.intent.action.MEDIA_BUTTON -n
  com.skipii/com.decio.skipii.PlaybackService`, crashed 0.6.31 on Android 16). Decoders: `DecoderSlots` frees Shorts' waiting
  players before `DecoderStepDown` blames the format. `Net.mediaClient`: 5 s connect, 8 s read. On-device tests: install the
  test APK and `am instrument` (connectedDebugAndroidTest uninstalls the app and its data). skipii_qa's active person is
  `pmx22cyct`: its prefs are `p_pmx22cyct_*.xml`. The emulator's c2.goldfish.h264 decoder doesn't follow a
  quality change inside an HLS (MPEG-TS) video: the picture is a 480p-sized corner of the 1080p one, no "now 1080p" line. Its bug, not
  Skipii's: c2.android.avc.decoder on the same emulator switches properly. Judge HLS pictures with a pinned quality or on a phone. NOT verified: a phone (Android 11, a low-memory one, HLS changing quality, one short of
  decoders), bells' HTTP 400 (needs an account; not changed), 2160p on screen.
- 0.6.33 picture-in-picture on RTL phones (2026-12-22, GitHub #117, tt429): with no actions of ours, System UI fills the floating
  window from the media session as [previous, play, next] in a plain LinearLayout, which an Arabic phone lays out right to left
  (▶| ▶ |◀). Skipii can't set that layout's direction, so on an RTL PHONE only `PipController` hands over its own three actions in
  reverse (`pipActionOrder`, → `PipControlsReceiver` → `PlaybackService.handlePipAction`); everyone else keeps the system's. What counts
  is the phone's language, not the one picked for Skipii: `AppLanguage.phoneLocale` asks LocaleManager on Android 13+, where the
  per-app language reaches `Resources.getSystem()` too.
  Verified on skipii_qa (release): phone Arabic + Skipii English = previous left, next right, all three work; phone English + Skipii
  Arabic = the usual order. To set the PHONE's language there (`adb root`): `settings put system system_locales ar-EG,en-US` +
  `setprop persist.sys.locale ar-EG` + `stop; start`, then wait for the load to drop (it ANRs everything for ~10 min).
- 0.6.33 GIFs in comments (2026-12-22, GitHub #111): a comment's GIF sits on its `commentSurfaceEntityPayload` (found through the
  view model's `commentSurfaceKey`): `imageAttachmentViewModel.commentImageAttachmentViewModel` → `Comment.gif` (`CommentGif`; url null =
  YouTube says it's unavailable). `CommentGifView` (rows and replies: the GIF's own shape within 240×168 / 200×148 dp, sized before it loads
  so the list never jumps) and `CommentCardGif` (48 dp tall, the card under the video). The files are animated WEBP, not GIF: `coil-gif`'s
  ImageDecoderDecoder plays them on Android 9+; its GifDecoder (7–8) reads only real GIFs, so there a still at best, else "GIF
  unavailable". Fixture comments_gifs.json = a real anonymous capture of R3CSEeRQRcA, whose pinned comment is GIF-only.
  Verified on skipii_qa with that video (debug; release: panel, moving): card, panel, replies, text + GIF, scrolling. NOT
  verified: Android 7–8, the double-tap like on a GIF (needs an account), TV.
- 0.6.33 history signed out (2026-12-22, GitHub #115; Derek: "agree with user"; 0.6.28 had fixed the account's history pings, but signed out
  Library was only the sign-in pitch). `RecentVideos` (Resume.kt, per person, `MAX` 300, was the widget's 30) is the phone's history:
  `ResumeSaver.countWatched` adds a video once it PLAYS (opened / restored alone doesn't), once per viewing (`countedId`: removed while playing,
  a pause and play doesn't bring it back), with the channel's address + picture from `StreamCache`. Signed out, Library shows the same
  Continue watching / History row over it and `PhoneHistoryScreen` (Screens.kt): search on the phone, swipe left / long-press "Remove
  from History", Clear all, each with Undo. Signed in, History stays the account's own (not merged). A guest still sees none (their files
  are wiped). Shorts aren't in it. `ListSearchField`: a physical Enter finishes on key RELEASE; clearing focus on the press put it on
  Back, which the release pressed. Tested by `PhoneHistoryTest`; verified on skipii_qa (release + debug), YouTube playing.
- 0.6.36 audit medium bug fixes (2026-12-29): fixed all 17 medium bugs from the slop audit.
  `Resume.kt` (`ResumeSaver.resolveDiscontinuityDuration`): tracks `lastDuration` / timeline window / metadata instead of
  reading `player.duration` of the newly skipped-to video. `Downloads.kt`: transient network / Wi-Fi drops requeue and
  return `Result.retry()` (`isTransientNetworkError`) instead of marking Failed; `skippedAuto` + `WatchedStore` prevent
  re-downloading removed or watched Watch later / queue videos; `onWatchLaterChanged()` + 2 h periodic WorkManager job +
  `Feeds.playlistFeed("WL")` + `SkipiiApplication` post-Account init keep Watch later synced; `choices` / `pickVideo` /
  `download` use `StreamSelection.side` so vertical videos offer 720p/1080p. `Shorts.kt`: `want()` respects already-prepared
  players in `pool` and `playWhenReady` clears on `failed`; `accountFor()` checks `Downloads.online` and applies exponential
  backoff (`shortsAccountBackoffMs`). `CommentFeed.kt` / `CommentPosting.kt` / `Comments.kt`: `CommentFeed.parsePage` passes
  toolbar like/reply params into `CommentPosting.absorb()` for replies, Newest sort, and deep pages. `PlayerState.kt` /
  `MainActivity.kt`: `open()` / `playAll()` leave Shorts via `onLeaveShorts` (clearing `resumeMain` and video-aside);
  `loadAccountState()` retries once and `retryAfterNetwork()` / download refresh reload missing `accountState`.
  `VideoView.kt`: `Scrubber` uses `rememberUpdatedState(durationMs)` (keyed on `enabled` only) and `VideoContent` pauses its
  2 s hide timer while `scrubPreview != null`. `Account.kt`: `parseCompleteSearch` requires `type == 35 || deleteUrl != null`
  (no subtype 131/143 false history); `channels()` paginates all `FEchannels` pages via `parseSubscriptions`.
  `Tv.kt` / `Motion.kt`: `closePanel()` returns Quality/Audio focus to `More` with `playFocus` fallback; `swallowOkUp` in
  `onPreviewKeyEvent` stops hidden-controls OK release from toggling play back. `SkipiiApplication.kt` / `HomeFeedProvider.kt`:
  `SkipiiApplication.ready` latch ensures cold-start Launchii calls wait for `People`/`Account` init. Tested by `AuditMediumBugsTest`.
  NOT verified: signed in (no account there), TV.
- Themes = Ledgii's (2026-10-05): Wallpaper (default on 12+), Cream Rose, Erica, Lilac Air, Jai,
  Pumpkin, Moonstone, Iris, Harbor + System/Light/Dark, picked in the account sheet's Appearance
  card (`ThemeSettings`, persisted). Mode chips System / Light / Dark; AMOLED (2026-10-14) is a SWITCH under them since 0.5.111 (2026-11-06)
  (Derek: not a mode of its own; prefs "appearance" `amoled`, an old "amoled" mode reads as dark + on). On, every
  dark the app shows (Dark, or System at night) is `ColorScheme.amoled()` (page pure black, containers pulled toward
  black but kept a step apart); dimmed while Light is picked. Use
  `themedScheme`, not `schemeFor`, wherever a scheme is shown. Palettes in Theme.kt are copied verbatim from
  ~/decio/ledgii/android/.../Theme.kt — re-copy on change; `completeLedgiiScheme` fills roles
  Ledgii leaves unset. Tab bar is 62 dp (Derek; tabs keep 50 dp targets); the page has Ledgii's bottom vignette
  (130 dp + system bar, page color 0 → 76% on a smoothstep ramp so its top edge is invisible; `vignetteBrush`, shared with the top vignette) under the mini-player and tab bar.

## Binding UI rules (inherited from Castii)
1. No tap ripple anywhere (`LocalRippleConfiguration provides null`); press feedback is
   `Modifier.pressable` (0.94 scale + spring).
2. Never animate a color to `Color.Transparent`; animate alpha.
3. In a Box inside a Column, fade with `animateFloatAsState` + `graphicsLayer`, not
   `AnimatedVisibility`.
4. Enter/Done/Search dismisses the keyboard on every field (see `SearchScreen.submit`:
   the window-level hide is posted ~120 ms later or the IME undoes it).
5. No fake or placeholder data in shipped UI; empty states are designed states.
6. Skips (SponsorBlock, later) fade audio — never hard-cut.
7. No 1 dp outlines/borders on cards, buttons, sheets or the nav — tone separates surfaces (Derek, 2026-10-04).
8. Re-tapping the selected tab scrolls its list to the top (`rememberScrollToTop`); fresh content
   (first load, refresh, new search) always starts at the top. Never key a list's trailing loader
   item — a keyed loader at index 0 makes LazyColumn land at the bottom when items arrive.
9. `Modifier.pressable(enabled = false)` attaches no click handler, so taps fall through (hidden
   video controls must not swallow the tap that reveals them).
10. Text color comes from `LocalContentColor` set in `SkipiiTheme`; never rely on Compose's black default.
11. Root-cause fixes only; `runCatching` around a side effect needs a fallback/state change.

## Build & verify
- `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`
- `./gradlew assembleDebug` before presenting any change; fix compiler output first.
- `./gradlew testDebugUnitTest` runs the InnerTube parser tests.
- The default emulator (emulator-5554) is shared with other sessions that send their own taps/Back/Home.
  For uninterrupted checks use the `skipii_qa` AVD: `emulator -avd skipii_qa -port 5560 -no-window`.
- Emulator note: it has "stay awake while charging" on; turn off `stay_on_while_plugged_in` before
  testing anything about screen timeout.
- Judge feel on `./gradlew assembleRelease` (R8). **Verify playback on the RELEASE build before
  shipping** — Derek installs release APKs. R8 once emptied NewPipeExtractor's audio streams in
  release only (360p fallback under a "1080p" label); the extractor is now kept whole in
  proguard-rules.pro. Check `adb logcat -s Skipii:I | grep "media source"` (should say
  "video itag … + audio itag …", never "combined fallback") and the quality sheet's "Playing …" line. Release is signed with the debug key,
  so it installs over debug builds.
- **Always build & drop release APK in Drive (Derek, 2026-12-06)**: after EVERY code change (never ask first), bump `versionCode` / `versionName` in `app/build.gradle.kts`, run `./gradlew testDebugUnitTest assembleRelease`, and copy `app/build/outputs/apk/release/app-release.apk` to `~/Library/CloudStorage/GoogleDrive-decioarruda7c@gmail.com/My Drive/Skipii-<versionName>.apk`.
- Double taps can't be driven with `adb shell input tap` (each call takes ~0.3 s). Use `adb root` and
  write raw evdev events (24-byte input_event structs: slot/tracking id/x/y scaled to 0..32767, touch
  major, pressure, BTN_TOUCH, SYN) for both taps in ONE file, then `cat` it to /dev/input/event1.
  They arrive as STYLUS, and Gboard may pop its stylus tutorial if one lands on a text field.
- An emulator is usually running (`adb devices`); install, drive with `adb shell input`,
  screenshot with `adb exec-out screencap -p`. Check playback via
  `adb shell dumpsys media_session | grep PlaybackState`.

## Map (`app/src/main/java/com/decio/skipii/`)
- `YouTube.kt` — models, search/details via NewPipeExtractor, `StreamCache` (shared by UI
  and service), `StreamSelection` (≤1080p, H.264 first, original audio track).
- `PlayerSources.kt` — `DirectLinks` (cut-off check), `HlsChoice`, `LinksLater` (queued videos' links), `TrimmedSource` (back buffer vs memory), `DecoderSlots`.
- `PlaybackService.kt` — MediaSessionService + ExoPlayer; resolves video IDs in
  `onAddMediaItems`; `YouTubeMediaSourceFactory` merges video+audio, each wrapped in a
  generated DASH manifest (avoids YouTube throttling), progressive fallback.
- `PlayerState.kt` — UI-side MediaController state; loads details then starts playback;
  restores the mini-player when reopened mid-playback.
- `PlayerMorph.kt` — the mini ↔ player transform: one `progress` (0 mini, 1 full) read only in
  graphicsLayer/draw lambdas; gestures drive it 1:1, release settles with a spring, taps use
  `Motion.Morph`. Geometry is computed in `MainActivity` from the shared constants in `PlayerUi.kt`.
- `PlayerUi.kt` — portrait watch screen (pinned video, details, account actions, comments card,
  More videos), mini-player, morph geometry constants.
- `VideoView.kt` — `VideoContent` (surface + overlay controls, shared by portrait and
  fullscreen), `FullscreenPlayer`, `QualitySheet`, `MorphPlayButton`, scrubber.
- `Fullscreen.kt` — `OrientationController` (portrait app; open player follows rotation, never
  upside down; button forces landscape and releases once the phone is physically turned), system
  bars, and `PipController` (picture-in-picture).
- `Comments.kt` — `CommentsState` (paging, replies, likes, names) and the card + panel.
- `CommentFeed.kt` — comments read from YouTube's own `next` pages (avatars, liked/hearted state;
  tested by `CommentFeedParseTest`) and `ChannelNames` (display names from channel RSS titles).
- `Account.kt` — `Account` (session, SAPISIDHASH auth, rotated-cookie merge) and `InnerTube`
  (browse feeds, channels, playlists, video like/subscribe state, writes, `startWatch` /
  `pingWatchtime` for history + watch time, driven by `WatchTimeReporter`) with a
  renderer-agnostic parser (videoRenderer family + lockupViewModel, continuationItem
  Renderer/ViewModel). Tested by `src/test/.../InnerTubeParseTest` on real captured responses —
  re-capture fixtures when YouTube changes layouts.
- `PlayerFallback.kt` — bot-check fallback for the extractor's ANDROID player request (see 0.5.16).
- `CommentPosting.kt` — create_comment / create_comment_reply. Params come from the signed-in
  comments pages: `createCommentParams` in the header; per-thread `createReplyParams` in the
  engagementToolbarSurfaceEntityPayload that each commentViewModel points to via
  `toolbarSurfaceKey`. Use `forEachObject` (entity mutations are array elements; `walk` skips them).
- `SponsorBlock.kt` — hash-prefix lookups, cache, settings. Skipping happens in
  `PlaybackService.SponsorSkipper` (PlayerMessage at each segment start, 300 ms fade out → seek →
  450 ms fade in; logs "SponsorBlock: skipping …"). UI: scrubber marks, Ask pill, Skipped·Undo.
- `AudioTracks.kt` — `AudioTrack`, `AudioTracks` (dubs read from the extractor's streams), `AudioTrackPreference` (Settings › Playback › Audio track, per-video picks).
- `PlaybackModes.kt` (`PlaybackSpeed`, `AudioOnly`) and `SpeedPanel.kt` (speed/audio buttons, ruler panel, `SpeedHaptics`).
- `Sheets.kt` — long-press options, queue card + sheet (`QueueReorder`), SponsorBlock settings.
- `Swipe.kt` — `SwipeVideo`: swipe right to queue / left to remove on every video card and row, `LocalQueueAdd`.
- `People.kt` (`People`, `Person`, per-person files, switching, `PersonLock`) and `PeopleUi.kt` (hold card, hold tip, guest Home, add / channel / person sheets).
- `SecureStore.kt` (Keystore AES-GCM prefs), `SignIn.kt` (WebView sign-in, header account button),
  `Settings.kt` (the Settings page: folding title, search, quick toggles, categories),
  `Feeds.kt` (`FeedState` paging, `LibraryData`, `FeedList`).
- `MainActivity.kt` — shell: tabs, nav capsule, morphing player / fullscreen, sheets, sign-in and
  playlist overlays.
- `Screens.kt` — Home / Subscriptions / Search / Library.
- `Captions.kt` — caption tracks, srv3 parser, `CaptionSettings`, `CaptionTranslator` (ML Kit), `CaptionsState`.
- `CaptionsUi.kt` — `CaptionLayer` (on the picture), `captionOptions`, `CaptionsSheet`, `TranscriptPanel`, the account card.
- `Shorts.kt` — `ShortsState` (feed, preloading player pool, glass sampling), `ShortsScreen` (pager), `ShortsBar` (glass bar).
- `ShortsBank.kt` — the 10 unseen shorts kept whole on disk (cache, manifests, index); every Shorts player reads through it.
- `Live.kt` (`LiveSetting`, `LiveSchedule`, `LiveReminders`, live wording), `LiveChat.kt` (live chat + replay: feed, state, card, panel, fullscreen column), `LiveUi.kt` (LIVE / Upcoming badges, Notify me, countdown, Go live, LIVE chip).
- `LiveActivity.kt` — `LiveControls` (setting, on-screen flag) and `LiveActivity` (the service's Live Update notification).
- `Crash.kt` — `CrashLog`: uncaught-exception reports + Android's exit reasons (the end of the problem report).
- `Diagnostics.kt` — `AppLog` (the notebook every log line goes through), `PlaybackDiagnostics` (engine notes), `ProblemReport` + `StuckNote`.
- `Updater.kt` — `AppUpdate` (daily GitHub release check, release notes, APK download + PackageInstaller), `UpdateReceiver`, Home's Update pill + What's new sheet.
- `Bell.kt` — `Bells` (each channel's bell, synced with the account), `SubscribeWithBell`, `rememberBellToggle`.
- `NewVideos.kt` — the 15-minute new-video check (RSS feeds of belled channels), notifications, `NewVideoWorker`.
- `NavBar.kt` — `NavPill`: the tab bar, which morphs into the open player's −10 · play · +10 · ⋮ bar.
- `Tv.kt` — `TvPlayer` (the remote-driven player), side panels, `tvPage` / `trapFocus` / `leaveTo` focus helpers, `TvFocusMemory`.
- `Adaptive.kt` (`WindowLayout`: wide / fold / tabletop / tv), `Rail.kt` (`NavRail`, wide windows), `Tabletop.kt` (`TabletopPlayer`, the half-open deck).
- `PlayerBar.kt` — the open player's bar: `PlayerBarState`, tools dome, quality list, scrub track, gestures.
- `UiKit.kt` — header, cards, expressive shapes (`CookieShape`), formatting.
- `AvSync.kt` — TextureView lip-sync measurement + `SyncedRenderersFactory`.
- `VideoSurface.kt` — the main video view (`VideoViews`: SurfaceView on 13+, TextureView + `SharedVideoTexture` below), `VideoFrames` (whether the SurfaceView has a frame).
- `Language.kt` — `AppLanguage` (phone's or picked language, per-app locale), `str()` / `plural()` for code outside a composition.
- `Theme.kt` (wallpaper color, seed fallback), `Motion.kt` (curves, `pressable`), `Net.kt`.

## Roadmap
1. ✅ Shell, search, playback (DASH), overlay controls, mini-player, background audio.
2. ✅ Mini-player ↔ player container-transform morph (`PlayerMorph.kt`); swipe the video or the
   details list down to minimize, swipe the mini-player up to expand.
3. ✅ Comments (read-only), quality picker, landscape fullscreen + rotation.
4. ✅ Google sign-in, full sync: Home recommendations, subscriptions feed + channels, history,
   Watch later / Liked / playlists, like/dislike, subscribe, Save, watch-history sync.
   Verified: parsers on real responses, sign-in page loads. NOT verified: an actual sign-in
   (needs Derek's account) — first thing to check on device.
5. ✅ 0.3.0: Castii tab bar, live mini-player video, queue + long-press menu, comment/reply
   posting, SponsorBlock (verified on emulator: auto-skip with note, Ask pill, scrubber marks),
   scroll-to-top fixes, visible refresh, translucent play button, no minimize button.
   NOT verified (needs Derek's account): posting comments/replies, signed-in refresh.
6. ✅ 0.3.2 startup speed: Auto = one adaptive DASH set of the H.264 (else VP9) ladder ≤1080p
   (`StreamSelection.autoLadder` + `adaptiveVideo`), starts ~480p and climbs to 1080p in ~4 s;
   pinned qualities stay single-stream. 1 s start buffer (`DefaultLoadControl`), quality climbs
   after 2 s. Mixed-decoder adaptiveness MUST stay allowed — without it the 60 fps HD rungs are
   dropped and Auto sticks at 480p. Fixed cost: `StreamCache` dedupes in-flight extractions;
   prefetch on touch-down (`prefetchOnPress`) and top 2 of Home/Subscriptions; comments load
   after details (their request duplicated the critical-path `next`); video-server connection
   pre-warmed (`Net.prewarmMediaConnection`); NewPipe iOS client off. Screen stays on while
   playing (`keepScreenOn` from isPlaying); player wake mode NETWORK.
   Measure with `adb logcat -s SkipiiTime:I` (open → details → first frame → quality changes).
7. Downloads (audio-only mode ✅ 0.5.20, captions ✅ 0.5.75).
