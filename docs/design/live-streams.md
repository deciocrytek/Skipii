# Live streams in Skipii — findings and plan

> **Built in 0.6.8 (2026-11-27), all four steps.** One finding changed the plan while building: signed out, the DASH
> manifest's segment links are refused (HTTP 403) about 45 s after extraction, so playback drained and stalled. The HLS
> playlist's links kept working for 4+ minutes, so live plays from HLS. Its rewind window is the playlist's (~1 h on
> CNN / FOX, ~35 s on ABC) rather than DASH's 4 h. Live captions weren't built: YouTube's live WebVTT segments came
> back empty. Details in CLAUDE.md (0.6.8).

Claude, 2026-11-26. Neon's independent take was dropped after its runs crashed twice; this is the only take.
Mockups: `docs/design/live-streams.html`.

## In plain words

- **Live streams can play in Skipii.** YouTube hands Skipii the same kind of live video it gives its own app, with
  up to **4 hours of rewind**. I loaded pieces from the start, the middle and the newest end of a live news stream,
  all without signing in. The player inside Skipii already knows how to play this kind of stream; Skipii just never
  asks it to, because it hides every live stream today.
- **Live chat works without signing in**: names, profile pictures and messages, about every 10 seconds. Past
  streams can replay their chat in time with the video. Some channels (ABC News, FOX) switch chat off.
- **Scheduled streams** ("Starts tomorrow at 9:00 · 11 waiting") come with their start time, so Skipii can show a
  countdown and remind you when one starts. They can't be played before they start.
- **Cheapest first step (about 1–2 days):** live streams show up in feeds with a red LIVE badge and play. You can
  rewind, pause and jump back to live, and a setting can keep hiding them. Chat, scheduled streams and reminders
  come after.
- **Same risk as normal videos:** YouTube's bot check. If it blocks a connection, live streams fail there too.
  Sending chat messages needs your account and couldn't be tested here.

## What I probed (2026-11-26, from this Mac, signed out)

Throwaway probe: `app/src/test/java/com/decio/skipii/LiveProbeClaudeTest.kt` (NewPipeExtractor 0.26.5) + curl.

| What | Result |
|---|---|
| Search "live news" (NewPipe) | 10 `LIVE_STREAM` hits (ABC News Live, LiveNOW FOX, CNN, NBC News NOW, Somoy TV…) |
| `StreamInfo` for KQhNZQ_Uag8 (ABC) and C96oohpWBGw (FOX) | `LIVE_STREAM`, duration 0. Both `hlsUrl` and `dashMpdUrl` set. 5 video-only DASH streams (144p–720p, 720p60 on FOX), 1 audio (itag 140); `isUrl` true, `targetDurationSec` 5. **No** storyboards, chapters or subtitles. 20 related videos. |
| YouTube's DASH manifest | `type="dynamic"`, `timeShiftBufferDepth="PT14400S"` (4 h), `minimumUpdatePeriod="PT5S"`, `SegmentTemplate media="sq/$Number$"`, ~2,894 segments of 5 s; `yt:cuepoint*` attributes on ad-break segments |
| Segments | oldest (sq 2086254), middle (+1000) and newest (2088390): all HTTP 200, anonymous |
| HLS master | 6 muxed variants 144p–720p (avc1 + mp4a), `SUBTITLES="vtt"` group, `EXT-X-DATERANGE CLASS="CUEPOINT-AD"`. Window: FOX 725 segments (~1 h), ABC only 7 (~35 s) — DASH is the one with the full 4 h |
| Link lifetime | `expire` in the manifest URL ≈ 6 h after the request |
| `next` (WEB, anonymous) | `conversationBar.liveChatRenderer` with two `reloadContinuationData` tokens ("Top chat", "Live chat"); or a `conversationBarRenderer` message "Chat is disabled for this live stream." (ABC, FOX) |
| `live_chat/get_live_chat` (anonymous) | 60 actions: `liveChatTextMessageRenderer` with authorName, authorPhoto, message runs (text + emoji), badges; next token with `timeoutMs` 10000 |
| Chat replay, past stream NIPrakjLo-U | `get_live_chat_replay` with `playerOffsetMs` 600000 → 94 `replayChatItemAction`s, `videoOffsetTimeMsec` 548,860–716,956. NASA / FOX / ABC past streams: "Live chat replay was turned off" |
| Upcoming (YouTube's Live channel UC4R8DWoMoI7CAwX8_LjQHig, streams tab) | `videoRenderer.upcomingEventData {startTime, isReminderSet, upcomingEventText "Scheduled for DATE_PLACEHOLDER"}`, overlay `thumbnailOverlayTimeStatusRenderer style UPCOMING`, `viewCountText "11 waiting"` — the first real capture of the marker `InnerTube.isLive` guessed at |
| `StreamInfo` for an upcoming stream (GYOTAkowUV4) | `ContentNotAvailableException: LIVE_STREAM_OFFLINE "This live event will begin in 14 hours."` |

**Assumed, not tried:** that Media3 1.10.1's `DashMediaSource` plays YouTube's dynamic manifest with rewind
(NewPipe's own app plays live this way: `dashMpdUrl` first, else HLS; Skipii already ships `media3-exoplayer-dash`
and `-hls`, `app/build.gradle.kts:76-77`). Also not tried: low-latency streams (gaming), 1080p live, playback under
the bot check, anything signed in, a live stream in the app on an emulator.

## What would break or misbehave today

Where live is turned away:
- `StreamInfoItem.toVideoItem` drops anything but `VIDEO_STREAM` (`YouTube.kt:288`).
- `InnerTube.isLive` drops live/upcoming cards from every feed (`Account.kt:1031`, used at :451/:456/:827/:828/:957/:959).
- Home's "Live" chip is skipped (`SKIPPED_CHIPS`, `Account.kt:904`).
- `StreamSelection.isUsable` takes only progressive links or post-live segments (`YouTube.kt:582`). A live stream's
  `DASH`-delivered streams fail it, so there's no picked stream → "No playable stream".
- `YouTubeMediaSourceFactory.createMediaSource` has no live branch (`PlaybackService.kt:658`). The post-live branch
  (:664–674, `DashMediaSource` on `info.dashMpdUrl`) is the template: same thing plus a `LiveConfiguration`
  (target offset ~10–15 s, speed control off while the user picked a speed).

What needs a live rule once it plays:
- **Resume** (`ResumeSaver`, `Resume.kt:161`; `ResumeStore`; thumbnail bars): positions inside a moving window
  mean nothing. Don't save or restore for live; always open at the live edge. `SavedSession` restores a live item
  at the edge.
- **StreamRecoverer** (`PlaybackService.kt:263`): on a 403 it resumes at the same `position`. For live, resume
  at the same wall-clock spot if it's still in the window, else at the edge. The 6-hour link lifetime means a
  24/7 stream left on in the background WILL hit a refusal; that's the normal path, not an error.
- **MemoryBudgetLoadControl** (:512): 3 min behind is fine; at the edge nothing lies ahead, so the budget never
  fills. No change, but "15 s ahead × speed" can't be met at the edge, so above 1× it rebuffers there.
- **Speed** (`SpeedKeeper` :563): a remembered 1.5× on live runs into the edge and stalls. Rule: live starts at
  1×; speeds above 1× only while behind, dropping to 1× on reaching the edge.
- **SponsorBlock** (:587): no segments exist for live. Skip the lookup. The broadcasters' own ad breaks (the
  cue points) are part of the picture; Skipii can't remove them. The VOD that a stream becomes later gets segments
  as usual.
- **WatchTimeReporter** (:393): the web player's live pings use different fields (assumed). Phase 1 sends the
  history start ping only, as Shorts do.
- **Live activity** (`LiveActivity.kt`): the chip is a countdown of time left. Live = "LIVE" text instead, the
  progress bar = the window with the playhead, and ±step stays.
- **Downloads** (`Downloads.kt`): not offered for live/upcoming (a download menu row hides).
- **Captions**: NewPipe gives none for live. The HLS master has a `vtt` group (live auto-captions, likely); later.
- **Scrub preview**: no storyboards for live → the frame preview is left out, the time label stays.
- **Chapters, Up next, More videos Next**: no end, so the Up next countdown never fires. Fine.
- **Audio only / background / mini-player / PiP**: nothing special; audio only suits 24/7 news well.
- **Shorts bank**: untouched (feed lives are filtered there; vertical lives stay out).
- **Bot check** (`PlayerFallback`): live extraction is the same player request, so the same refusals apply. The
  error panel / Open in YouTube path covers it.
- **Feeds' "freshOnRefresh" and Watched**: a 24/7 stream would appear as "unseen" forever; mark it watched once
  played for a minute, like any video.

## Product / UX (mockups in `live-streams.html`)

1. **Cards**: the duration badge becomes a red `● LIVE` badge; the meta line says "1.4K watching" instead of
   views · age. Upcoming: an `Upcoming` badge, meta "Tomorrow 9:00 · 11 waiting".
2. **Open player, the bar**: −10 · play · +10 · ⋮ stays. The hairline is the rewind window (full = at live). At
   its right end a dot: red at the live edge, grey when behind. **At live, +10 is dimmed** (nothing ahead yet).
   **Behind** live by more than ~15 s (after a pause, −10 or a scrub), a `2:14 behind · Go live` pill sits where
   the chapter ticker sits; tap = jump to live. Scrub: the time reads "−12:30" (how far behind live); the right end
   says LIVE.
3. **Details**: "1,425 watching · Started 11 h ago" instead of views · date; the comments card becomes a **Live
   chat card** (the two newest messages ticking in). Tapping it opens the chat in the panel under the video (the
   comments panel's shell: handle, pull to close), Top chat / Live chat toggle, the newest at the bottom, "Jump to
   newest" when scrolled up. Signed in: a composer pinned at the bottom (phase 4). Chat off: the card says so.
4. **Fullscreen**: the bottom row's "pos / dur" becomes a `● LIVE` chip (tap = go live); the scrubber spans the
   window; "−2:14" while behind. Chat in fullscreen: a translucent side column in landscape, toggled from the
   overlay (phase 2b; Derek's call).
5. **Upcoming**: tapping one opens the player page with the thumbnail, a countdown ("Starts in 14:02:11"), "11
   waiting", and **Notify me** (bell style). Phase 3 = a local reminder: a notification at start time, made the
   same way as the bell's new-video notifications, no account needed. When the time comes the page switches to
   playing.
6. **Settings › Playback › "Live streams"**: Show / Hide (Hide = today's behaviour everywhere, Home's Live chip
   included). Default: Show, once phase 1 is verified (Derek's call).
7. **Past streams with chat replay**: the same chat card, replaying in time with the video (phase 2).

## Plan

| Phase | What | Effort | Needs |
|---|---|---|---|
| 1 | Play live: stop filtering (setting), LIVE badge + "watching", live source on `dashMpdUrl` with `LiveConfiguration`, live edge / behind state, Go live, +10 dimmed at edge, no resume / SponsorBlock / remembered speed / downloads, live activity "LIVE", recoverer at the edge | 1–2 days | emulator + release check on a 24/7 news stream |
| 2 | Live chat read-only (card + panel, Top/Live toggle, emoji as text first, ~200 messages kept), viewer count refresh, chat replay on past streams | 2–3 days | anonymous; tested by a parser test on a capture |
| 3 | Upcoming cards (were dropped), countdown page, Notify me = local reminder at `startTime`, Home's Live chip back | 1–2 days | — |
| 4 | Signed in: send chat messages, YouTube's own reminders (`isReminderSet`), live captions (HLS vtt), low-latency tuning, fullscreen chat column | open | Derek's account, PO tokens maybe |

## Risks / open questions

- **Bot check**: same as every video; live adds nothing new but nothing better either.
- **Not verified here**: Media3 actually playing it with rewind (phase 1's first check), low-latency streams,
  1080p+ lives, Super Chats / memberships in chat (none in the capture), chat posting, YouTube's reminders, the feel
  on Derek's Pixel on 5G.
- **24/7 streams in the background**: battery and data. Audio only helps; the live activity shows it's running.
- **Chat flood** on huge streams: cap the list; Top chat by default.
- For Derek: Show live by default once it works? Chat as the panel under the video (like comments), or also in
  fullscreen? Reminders local (works signed out) or through the account?
