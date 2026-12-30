# Skipii changes

What each release brings, in a line or two per change, written for the people using the app.
`scripts/publish-apk.sh` posts a version's section as its GitHub release notes, and the app's
What's new sheet (tap Update on Home) shows them before installing.

Add every change someone would notice under **Unreleased**, under `### New`, `### Improved` or
`### Fixed`. Publishing renames Unreleased to the version. Leave out under-the-hood work unless it
changes something people see or feel (faster, fewer errors); then say that.

## Unreleased

## 0.6.36

### Fixed
- **Queue skipping.** Skipping to the next queued video no longer loses your spot on the video you left, marks it watched early, or deletes its automatic download.
- **Downloads on shaky Wi-Fi.** Losing Wi-Fi mid-download now pauses and resumes automatically when the connection returns instead of marking the download as failed.
- **Watch later automatic downloads.** New videos added to Watch later are picked up automatically, and finished or removed videos are no longer downloaded again.
- **Vertical video downloads.** Upright videos now offer true 720p and 1080p choices instead of lower, oddly labelled sizes.
- **Offline Shorts.** Saved Shorts keep playing cleanly without an error panel appearing over them, and failed background sign-in checks now pause instead of retrying nonstop.
- **Opening playlists from a Short's channel.** Tapping a video, Play all, Resume, or queueing on an empty player now leaves Shorts properly so video plays with picture and a working mini-player.
- **Fullscreen scrubbing.** Holding still on the fullscreen progress bar no longer hides controls and cancels the jump, and scrubbing a live stream no longer freezes when the stream refreshes.
- **Missing action buttons.** A connection hiccup when opening a video (or coming back online on a download) now retries loading the Like, Playlist, and Subscribe buttons.
- **Comment likes and replies.** Liking a reply or a recent comment under Newest order now works instead of reverting with an error.
- **Search suggestions.** Common suggestions while signed in are no longer shown as your past searches.
- **Subscriptions channel row.** Following many channels now loads all pages so every channel appears in Subscriptions and can be put into groups.
- **TV playback controls.** Pressing OK to pause with controls hidden no longer starts the video again on release, and closing Quality or Audio track from the ⋯ panel returns highlight to ⋯ instead of losing focus.
- **Launcher Home feed.** Refreshing Launchii's left page when Skipii wasn't running waits for Skipii to finish loading your account instead of showing "Sign in to Skipii".

## 0.6.35

### Fixed
- **Fullscreen rotation.** Swipe up or tap fullscreen and the video stays in landscape for at least five seconds while you turn your phone. You can still swipe down or press Back right away.
- **Playback confirmation.** When YouTube asks for confirmation, Skipii offers Open in YouTube immediately. Restoring the queue or switching networks no longer repeats the request.
- **Slow connections.** While a video buffers, new subscription checks wait. A stalled video can lower its quality temporarily without changing your saved setting. If loading stops, you can retry from the same spot.
- **Videos stopping near one minute.** Skipii now handles rejected stream links without cycling through video qualities. If a refresh fails, Open in YouTube keeps your place.

## 0.6.33

### New
- **GIFs in comments.** Animated GIF comments and replies now show and play inline, including in the top comment preview under the video. They move on Android 9 and newer (GitHub #111).
- **History without signing in.** Videos you watch in Skipii now show in Library even when you're signed out, with Continue watching and a full History page. Search it, swipe a video left to remove it, or clear it all. It stays on your phone (thanks Rose7188, GitHub #115).

### Fixed
- **Searching with a physical keyboard.** Enter in the Watch later, Liked videos and History search no longer leaves the page.
- **Picture-in-picture arrows in Arabic and other right-to-left languages.** Previous and next buttons now stay on the correct sides and point the right way instead of appearing flipped (GitHub #117).

## 0.6.32

### Fixed
- **Videos stopping at about one minute** with "YouTube refused the stream". Skipii now notices before the video starts and plays it another way.
- **Children's videos** that said "No playable stream was found" play again.
- **A long queue** no longer keeps the first video loading for a minute or more after reopening Skipii.
- **Crashes a few minutes into 1440p and 4K videos**, when the phone's memory filled up.
- **A crash on older phones** after pressing play on a headset or in the car with nothing open, and one when the app was in the background.
- **"This video couldn't be played"** after watching Shorts on phones with few video decoders.
- **Search history** from your account syncs even when you leave the search page quickly.

### Improved
- **Slow video servers** are given up on sooner, so a stuck video tries again within seconds.
- **YouTube's "not a bot" message** now says that signing in doesn't change it.
- **Video cards** have more room for titles now that the queue button is gone. Swipe right or hold a video to queue it.
- **Chapter lists** now show a playlist icon with a play arrow for adding a chapter to the queue.

## 0.6.30

### Fixed
- **Playback recovery.** Skipii requests fresh links sooner when a stream expires or is refused. Switching networks or tapping Try again discards outdated links.
- **Loading and downloads.** Stream lookups now time out across the whole attempt. Saved videos start from the phone while updated details load separately.
- **Channel uploads.** Scrolling continues past duplicate or filtered pages. If the next page fails, try again without losing your place.
- **Playback errors.** Videos and Shorts distinguish connection problems, temporary outages and access restrictions. Age-restricted videos explain why signing in to Skipii does not change playback and offer to open YouTube.
- **Bot checks.** Fixed a problem that could hide the waiting message when you closed and reopened a video.

### New
- **Chapter playback and resume options.** Queue or loop a single chapter. Tap the time left on a video card to resume, back up ten seconds, restart a chapter or start over.

### Improved
- **Queue controls.** Add videos from a card and see what’s next in the mini-player.
- **Signed-out Home** shows public videos alongside Search and Sign in.

## 0.6.29

### New
- **Queue a chapter.** Hold a video card and choose a chapter, or tap the chapter name on the playback pill. Add just a section to the queue, or loop it. Tap the chapter timer to return to the full video.
- **Resume options.** Tap the time left on a feed card to resume, back up ten seconds, restart the current chapter when available, or start over.

### Improved
- **Video cards** have a one-tap queue button. The button opens your queue once the video is in it. Swiping right still works.
- **Up next** appears in the mini-player and on the playback pill when a video has no chapters. Tap the preview to open your queue.
- **Signed-out Home** shows public videos alongside Search and Sign in.

## 0.6.28

### New
- **Launchii left-page Home feed.** Exposes a read-only Home feed provider so Launchii can show your signed-in Skipii recommendations, category chips, and watch progress right on the left Home page and open videos straight into Skipii.

### Fixed
- **Videos watched in Skipii show up in History again.** YouTube started rejecting watch-history player requests that lacked a live player timestamp, so videos watched in Skipii weren't being added to your YouTube history; pings now also go through `www.youtube.com` so DNS ad-blockers can't drop them, and Library and History refresh automatically after you watch a video (thanks Rose7188, GitHub #115).

## 0.6.27

### New
- **Search history sync.** Signed in, your recent searches sync with your Google account's YouTube search history, and removing or clearing them updates your account too.

### Improved
- **Re-tapping the Search tab opens search.** Tapping Search again while already on the Search tab focuses the search bar and pops the keyboard.
- **Pull to refresh on channel pages.** Pulling down on any channel tab refreshes the channel and active tab.
- **Faster recovery on stalled connections.** Media requests time out and retry sooner, and visitor IDs are cached for 30 minutes.

### Fixed
- **Fewer YouTube "not a bot" checks on Wi-Fi, and better recovery in Shorts.** Skipii now caches healthy visitor IDs per client, upgrades the fallback client to visionOS 1.04 with fresh visitor IDs on refusal, pauses background Shorts banking during a bot check instead of hammering YouTube, retries the Short on screen, auto-retries when you switch networks, shows a Wi-Fi-appropriate hint, and offers **Try again** and **Open in YouTube** right on the Short.
- **History resumes where you left off on YouTube.** Videos partially watched on another device now show their progress and resume from YouTube's saved spot.
- **Plain-text description timestamps seek.** Bare timestamps like `4:21` or `1:02:33` in video descriptions are now tappable seek links even when YouTube didn't wrap them in links.
- **Mid-playback decoder crashes step down.** Phones/tablets whose video decoder fails after starting now step down to a lower quality automatically, like decoder init failures.
- **Locking the phone in Picture-in-Picture pauses when Background play is off.** Turning the screen off while a video is in PiP now pauses playback instead of letting audio keep playing with the screen locked (thanks tt429, GitHub #114).

## 0.6.22

### Fixed
- **Fullscreen with a language picked in Skipii, for real this time.** On some phones (a Lenovo K6 Note on Android 7), 0.6.21 still showed the normal player squeezed into the sideways screen when Skipii's language differed from the phone's. Skipii now checks the window's real shape when Android reports the wrong one, so turning the phone sideways goes fullscreen (thanks peteramir, GitHub #110).

## 0.6.21

### Fixed
- **Fullscreen on older Android with a language picked in Skipii.** On Android 7 (and possibly up to Android 12), if you chose Skipii's language yourself (Settings › Language), turning the phone sideways showed the normal player squeezed into the sideways screen instead of going fullscreen. It goes fullscreen again (thanks peteramir, GitHub #109).

## 0.6.20

### Improved
- **Autoplay is a switch now.** Beside **More videos** under the player there's an **Autoplay** switch instead of the words "Autoplay on / off", which broke onto two lines on some phones (thanks nsk-47, GitHub #108).

## 0.6.19

### New
- **Android 7.** Skipii now installs on Android 7 phones, not just Android 8 and newer (asked for by peteramir, GitHub #107). A few things need a newer Android and are left out there: picture-in-picture, the live activity and some vibrations. Signing in with Google may not work on Android 7, because its built-in web browser stopped getting updates in 2023; everything else works signed out.
- **Autoplay.** Tap **Autoplay off** beside **More videos** under the player to turn it on (the on / off word slides into place, and Skipii remembers your choice): when a video ends and nothing is queued, the first of More videos plays next (one you haven't watched yet when there is one). The usual **Up next** countdown shows first, with **Cancel** to stop at the end instead (#92).
- **Chapter list everywhere.** In fullscreen, and with the controls on the video, tap the chapter name next to the time (or find **Chapters** behind the gear) for the full list; tap one to jump there. **Keep chapters open** in Settings › Playback works there too (#46).
- **Watch later on new-video notifications.** Signed in, a new-video notification has a **Watch later** button that saves the video without opening Skipii (#90).

### Improved
- **One gear for the controls on the video.** With the controls on the video, speed, quality, captions and audio language now sit behind one gear button, as in fullscreen. It opens a sheet listing each with what it's set to (#93).
- **The player on a tablet held upright** (#61). The video now goes across the whole width beside the side bar, with the title, buttons and comments under it on the left and More videos on the right. It used to be squeezed into a third of the screen, with its buttons crowding each other, a big empty gap under the title and the buttons cut off. Held sideways, tablets look as before.
- **Long-pressing a video that's already queued** offers **Play next** (moves it up) and **Remove from queue** instead of adding it a second time. **Undo** puts it back (#49).

### Fixed
- **Android 9:** locking a person (Settings › People) closed Skipii. It now asks for the phone's screen lock.
- **Android 8 and 9:** swiping Skipii away from Recents could close it with an error instead of stopping the video.

## 0.6.14

### New
- **Two (or more) people, one phone.** Everyone can have their own Skipii: their own Google account, Home, history, place in each video, searches, queue, bells, muted words, theme, speed and captions. **Hold your picture** at the top right and slide onto a face to switch, or tap **Add** to add someone (with a Google account, or without one). Skipii always opens as whoever used it last. Someone signed in with Google is named after their YouTube channel; only people without an account get a name you type. The video that was playing pauses and stays with its owner; the other person gets their own mini-player back. Downloads stay shared. (Asked for by CaptechOmar, GitHub #103.)
- **All the YouTube channels on your Google account.** If your Google account runs more than one YouTube channel (brand channels), Skipii asks which one after you sign in, and **Settings › People › Switch channel** changes it any time. Each channel can also be its own person: **Add › Another channel of …** adds one without signing in again.
- **A tip when the second person arrives:** the first time someone else is added, Skipii points at your picture and shows that holding it switches people.
- **Guest.** Watch without signing anyone in: nothing reaches anyone's account, so nobody's recommendations change, and everything from the visit (searches, places in videos) is forgotten when you tap **Leave**. Guest Home starts with search and topics, then **Top on YouTube**: what's big on YouTube right now (the top music videos, sports highlights, trending gaming, top news stories and podcasts), so there's something to watch straight away. (Guest was BaooRaami's idea, GitHub #103.)
- **Lock a person.** In **Settings › People**, tap someone and turn on **Lock**: switching to them then needs the phone's fingerprint or screen lock.
- **New-video notifications for everyone's bells,** each saying who it's for. Tapping one switches to that person and plays it. **Settings › People** can limit them to whoever is using Skipii.

### Improved
- **Videos use less battery.** On Android 13 and newer, the phone's display hardware now shows the video itself, so Skipii redraws the screen several times less often while a video plays and uses noticeably less of the processor. Nothing looks different. Built from Bhupendra Sharma's (@BhupendraSharma-eng) pull request #106 — thank you!

### Fixed
- **Home's topic bar now follows your language.** Categories at the top of Home (**All**, **Music**, **Podcasts**, and your personal topics) were still shown in English in other languages; they now match the language set in **Settings › Language**.


## 0.6.9

### New
- **Live streams.** Live streams now show up in Home, Subscriptions, search and channels with a red **LIVE** badge and how many are watching, and they play. Pause or go back up to an hour or so (as far as the stream allows) and you're told how far behind you are; **Go live** jumps back to now. +10 rests dimmed while you're at live. Home's **Live** chip is back.
- **Live chat.** A stream's chat ticks in under the video; tap it for the full chat, with **Top chat** or **All**. Signed in, you can write in it. In fullscreen, the chat button lays the chat over the right edge of the video. Past streams replay their chat in step with the video.
- **Scheduled streams and premieres.** They show when they start, with a **Notify me** button right on the card. Opening one shows a countdown; Skipii sends you a notification when it begins (signed in or not), and the page starts playing by itself if it's open.
- **Settings › Playback › Live streams** turns all of this off, if you'd rather never see live streams.
- **Skipii in Polish.** Pick **Polski** in **Settings › Language**, or it's used by itself when your phone is set to Polish.

## 0.6.7

### New
- **Lagoon theme.** A new theme in **Settings › Appearance**: deep teal on a page with a hint of the same colour in light mode, a bright aqua glow on near-black in dark mode. It works with AMOLED black too.
- **Open YouTube links in Skipii instead of the YouTube app.** **Settings › About › Open YouTube links** now shows which app opens them, and when it's the YouTube app, two buttons take you to the two Android switches that hand them to Skipii. Once set, links from chats, browsers and other apps (including youtu.be, embedded-video and channel links) open straight in Skipii's player.

### Fixed
- **Live streams that just ended play.** A stream that finished in the last few hours said "No playable stream was found"; it now plays from the start, in every quality.
- **Phones whose video chip can't do a quality now step down by themselves.** On some phones 1080p at 60 fps failed with "Couldn't play this video" while 720p worked. Skipii now drops to the next quality at the same spot and keeps playing.
- **The old video stops when you open a new one.** It used to keep playing behind the new video's spinner, and even behind its error, until the new one loaded.
- **Fewer videos stuck on the spinner.** A request to YouTube that stalls (often right after switching Wi-Fi or mobile data) now gives up and tries again within seconds, instead of leaving the video loading for half a minute or more.
- **Videos try again by themselves when you're back online.** If a video failed for want of a connection, or on YouTube's "confirm you're not a bot" check, it now retries the moment your connection comes back, for example right after you turn airplane mode off.
- **The bot-check message stays the bot-check message.** Leaving the app while Skipii waited out YouTube's check could turn it into "Couldn't reach YouTube" on a working connection.
- **Picking the top quality on an upright video no longer pins every later video.** Qualities are now named like YouTube names them (an upright 1080×1920 video is 1080p). Auto also goes up to 1080p on upright videos now. If an odd quality like "1920p" was saved, it goes back to Auto once.

### Improved
- **Problem reports say more:** which YouTube requests were slow or failed, which video the player was really on, and which Skipii version a saved crash came from.
- **Leaving fullscreen doesn't flip straight back.** After you swipe down (or tap exit, or press Back) from a sideways fullscreen video, the player stays upright for 5 seconds whatever the phone does, so you have time to turn it upright without it rotating back into fullscreen.

## 0.6.3

### Improved
- **Brightness and volume in fullscreen, where you can see them.** Swiping up or down on the left or right of the video now shows a column of ten dots a third of the way in from that side, well clear of your thumb. The dot at your level grows into a capsule as your finger moves, the number rides on top, and a badge underneath shows a speaker or a sun. Brightness is warm gold, volume is your theme's colour. Both sides now sit the same distance from the edge (#88).
- **Brightness back to automatic:** in fullscreen, pull the brightness a little past 0% until it clicks and it shows **Auto**: the screen follows your phone's own brightness again.
- Small taps you can feel at each volume step, every 10% of brightness and at 0% and 100%. TalkBack reads the level.

## 0.6.2

### New
- **Send a problem report.** When a video won't start, a note under it after 20 seconds offers **Send report**; an error over the video has the button too, and it's always in **Settings › About › Problem report**. It opens your email app with a report to the developer already written: what Skipii noted on the way (what it asked YouTube for, what came back, why loading stopped), your phone model and Skipii's settings. Add a line about what happened if you like, then tap Send. No account details, no addresses; videos only by their ID (#102).

## 0.6.1

### New
- **Downloads.** Keep a video, or just its sound, on your phone and watch it with no connection, captions and SponsorBlock skips included. Tap **Download** under the player (or long-press any video) and pick a quality; the sheet shows each size. Find them under **Library › Downloads**, swipe one away to delete it (with Undo). In **Settings › Downloads** you can have your queue and the first five of Watch later download by themselves, keep those to a space limit, delete them once watched, and download only on Wi-Fi. Downloaded videos play from the phone even when you're online, so they start instantly and use no data.
- **Better search.** Suggestions as you type, a channel you follow at the top when its name matches, and **All / Videos / Channels / Playlists** chips. **Filters** narrows by upload date and length and can sort by popularity; the filters you've set show as chips you can remove one by one.
- **Feed filters** for Home and Subscriptions: hide videos you've watched, hide short ones, mute words, and mute channels (long-press a video › Mute this channel, with Undo).
- **Subscription groups.** Make groups of channels ("Music", "Tech"…) and switch between them with chips at the top of Subscriptions; an **Unwatched only** chip shows only what you haven't seen. Shorts from your subscriptions can show in a row there too (#96).
- **Watch later** gets length chips (under 10 min, 10–30, over 30), a Hide watched chip and a **Pick one for me** button.
- **Sort comments** by Top or Newest. Double-tap a comment to like it (signed in).
- **Fullscreen, tidier:** speed, quality, captions and audio language now sit behind one gear button (a dot shows when one isn't at its default). Swipe up in the middle of the video for a drawer with your queue and more videos, without leaving fullscreen; tap to play, long-press to queue.
- **Home screen widgets:** the **Skipii player** (what's playing, progress with SponsorBlock marks, −10 · play · +10, and Continue watching), **Up next**, and a **Search** shortcut. They take your wallpaper's colours.


### Improved
- **Shorts from your subscriptions** now show on Home too (above your recommendations) when that switch is on in Your feed.
- The **Your feed** button on Home and Subscriptions stays plain instead of turning coloured while a filter is on.

## 0.5.129

### New
- **Search inside Watch later and Liked videos.** A search field sits at the top of each list and searches every video in it, by title or channel, even in lists with thousands of videos. Play all and Shuffle are gone from these two lists.
- **Search your History.** This uses YouTube's own history search, which only covers your recent history, so very old videos may not turn up.
- **Dubbed audio.** When a video has other audio languages (a creator's dubs, YouTube's auto-dubs, audio description), an **Audio** button lets you switch, and the video carries on from the same spot. Find it under ⋮ in the player bar, next to speed on the video, or in fullscreen. Videos always start in their original language unless you pick a language in **Settings › Captions & Dubbing › Audio track**. YouTube's AI auto-dubs are only picked for you if you allow them there. Videos with a single audio track look and sound exactly as before.

### Improved
- **Watch later and Liked videos are back to their tiles** in Library, each in its own bold colour so they stand out from the page in light and dark themes.

### Fixed
- **Swiping down to leave fullscreen** (#94) no longer slides the video down and shows the top of the Home page behind it. The video now shrinks in place over black as you pull, the mirror of how it grows when you swipe up into fullscreen, and eases back if you let go early.
- **Leaving fullscreen is quicker.** Skipii now asks the phone to turn back the moment you let go, and brings the status and navigation bars back first, so the pause before the screen turns is about a quarter shorter.
- **A rare crash when opening a video** while YouTube was checking the connection is fixed.

## 0.5.120

### New
- **Open YouTube links in Skipii** (#59). Tap a youtube.com or youtu.be link in another app, or share one to Skipii: videos and Shorts play (from the time in the link), channels and playlists open. To make Skipii the default, go to **Settings › About › Open YouTube links** and add the links under "Open by default".
- **Play all** and **Shuffle** on every playlist (#81). The rest of the playlist goes into your queue.
- **Remove videos from Watch later and your own playlists** (#65, #85). Swipe a video left, or long-press it and choose **Remove from …**. **Undo** brings it back.
- **Screen lock in fullscreen** (#63). Tap the lock at the top left and the video ignores touches, so nothing seeks or swipes by accident. To unlock, tap anywhere and hold the **Hold to unlock** button, or press Back.
- **Background play** switch in **Settings › Playback** (#68). Turn it off and the video pauses when you leave Skipii or the screen turns off. Audio only keeps playing either way.
- **Word by word** captions in **Settings › Captions** (#87, #7). Auto-generated captions then appear as each word is said, as in YouTube's app. There's also a bigger **Giant** caption size.
- **Swipe a video right to add it to your queue**, on every list of videos: Home, Subscriptions, Search, channels, playlists, History and More videos under the player. It takes a real swipe, about a third of the way across, so scrolling or a quick flick never queues anything by accident. A "Queued #2" badge on the thumbnail shows its place in line.
- **Rearrange your queue**: drag a video by its handle, or press and hold it anywhere and move it. Swipe a video left to take it out. The queue also shows how many videos it holds and how long they run.
- **Up next**: in the last seconds of a video, when something is queued, a countdown shows what plays next. Play it now, or Cancel to stop at the end of this one.
- **Library** starts with **Continue watching** (videos you didn't finish, with the time left) and a link to your whole **History**. Watch later and Liked sit side by side, and your playlists show their covers.
- The player bar briefly shows the time and chapter when a new chapter starts or after you jump back or forward. Tap it to open the chapter list.

### Improved
- Hold anywhere on the video for 2×, not just on the right side (#51).
- Timestamps in comments are links (#66): tap "4:21" to jump there. Web links in comments open too.
- A video title longer than three lines shows one line with an arrow; tap it to see the whole title and the description (#34).
- When "Subscriptions" doesn't fit in the tab bar (big fonts, narrow phones), it says "Subs" instead of being cut off (#39, #70).
- Sharper thumbnails on tablets, open foldables and TVs (#18).

### Fixed
- Captions that fail to load now try again with fresh links before giving up (#64). When translating them is what fails, the message now says so instead of "Couldn't load these captions."
- Links in a video's description show the whole address (YouTube cuts long ones short with "...") and can be tapped: a timestamp jumps there in the video, another YouTube video plays in Skipii, a channel or @mention opens its page, a #hashtag searches, and any other link opens in your browser.
- Chapter names in the player bar's chapter list show in full, on as many lines as they need, instead of being cut off after one line.
- Going back from a playlist slides it away, as a channel page does. It used to vanish with no animation.
- A video added to the queue while YouTube was checking the connection is kept, and loads when its turn comes. It used to disappear even though Skipii said "Added to queue".

## 0.5.114

### Fixed
- Skipii no longer closes by itself when you open it again after leaving it with Back.

## 0.5.113

### New
- **Swipe to adjust brightness** and **Swipe to adjust volume** in **Settings › Playback** (#62, thanks @sushi1579). Turn either one off if you set it off by accident; that side of the fullscreen video then works like the middle (swipe down to leave fullscreen). Both stay on unless you change them.

## 0.5.112

### New
- **Android TV and Google TV.** Skipii now shows up in your TV's apps and works with the remote. Pages have the tabs down the left and four videos a row; the focused card lifts so you always know where you are. Videos play across the whole screen: press any button for the controls, ◀ ▶ to skim with a preview of where you'll land, OK to pause, ▼ for More videos, and the side panel for captions, speed, quality and chapters. Shorts change with ▲ ▼.
- **Live activity** in **Settings › Playback**. Turn it on and leave Skipii while a video plays: its controls (−10 s, play/pause, +10 s), the thumbnail and a progress bar sit at the top of your notifications and on the lock screen, and a chip in the status bar counts down the time left. Tap it to go back to the video. Needs Android 16 QPR1 or later (Pixel, One UI 8); the usual media controls stay as they are.

### Improved
- AMOLED is now a switch in **Settings › Appearance** instead of a fourth mode. Turn on **AMOLED black** and dark mode is pure black, whether you picked Dark or System (when your phone is dark). If you used AMOLED before, you're on Dark with the switch on.

## 0.5.109

### New
- **Crash report** in **Settings › About** (#55). If Skipii closes by itself, open it again, tap Crash report and paste what it shares into a GitHub issue. It says what went wrong and how Android closed the app, with your phone's model and Android version, and nothing about your account or what you watched. Settings › About says "Crash report saved" after a crash.

## 0.5.108

### Improved

- Flex mode on a Galaxy Z Flip: the controls under the fold no longer squeeze into slivers. Play and skip are bigger, and the other buttons get a row of their own with their names in full.
- Flex mode: buttons that are on (captions, a changed speed, audio only) are now a soft tint instead of a bright fill, so play stays the one that stands out.

### Fixed

- Tablets held upright now show videos two to a row, instead of one huge card across the screen.

## 0.5.106

### New
- Channel pages look like YouTube's (#53, thanks @usa2525-code). Tabs for **Home**, **Videos**, **Shorts** and **Playlists** sit under the profile and stay at the top as you scroll. Home shows the channel's featured video and its own rows (latest uploads, playlists, featured channels), each with See all. Videos can be sorted Latest, Popular or Oldest.
- Tapping a short on a channel plays it in Shorts, and swiping goes through that channel's other shorts. Back takes you to the channel again, and your Shorts feed is where you left it.
- A channel's playlists open even when you're signed out.
- Drag along a short's progress bar to go anywhere in it (#44, thanks @ganapathi-subramanian). The bar thickens under your finger and the time shows above it; a tap on the bar jumps there.
- **Not interested** and **Don't recommend channel** in the long-press menu of the videos YouTube recommends you when you're signed in (#16, thanks @RaulKong878). The video, or every video from that channel, leaves your feeds at once, and YouTube learns from it.
- Choose how far a double tap and the back / forward buttons jump, from 5 to 30 seconds in steps of 5, in **Settings › Playback** (#36, thanks @jm11x). The buttons show the number you picked.
- Music plays at normal speed even when you keep a speed for every video, and the next video that isn't music is back at your speed (#35, thanks @risingsword). You can turn this off in **Settings › Playback**.
- **Keep chapters open** in **Settings › Playback** (#46, thanks @Suhareb): picking a chapter leaves the list open, so you can jump from one chapter to the next.
- **Picture-in-picture when you leave** in **Settings › Playback** (#42, thanks @ganapathi-subramanian): go home while a video plays and it keeps playing in a small window. Off unless you turn it on.

### Improved
- When YouTube asks to confirm you're not a bot, the player now says what usually fixes it (turning airplane mode on and back off) and has an **Open in YouTube** button that opens the video in YouTube's app from where you were, next to Try again.
- Subscriptions opens faster. Your subscriptions are loaded in the background once Home is in, and the row of channels at the top is there right away instead of appearing a few seconds after the videos.
- Subscriptions shows your channels' videos newest first, in the order they went up. YouTube's own "Most relevant" picks no longer sit at the top (#50).
- In Settings, the option picked in a row of choices (like Player controls or Skip back and forward) is now filled in with your theme's colour, so it's easy to tell which one is on.
- The progress bar in Shorts sits just above the buttons, under the title, where it's easier to see (#48, thanks @Suhareb).

### Fixed
- On a Galaxy Z Flip's cover screen, videos no longer get stuck in full screen. The player opens normally there, and the full screen button goes in and out again.
- Tapping a channel at the top of Subscriptions now opens it (#37, thanks @Rooknee56, and #32, thanks @ganapathi-subramanian).

## 0.5.99

### New
- Double tap a short to like it, as on YouTube (#47, thanks @Suhareb). A thumbs up pops out just above where you tapped, clear of your finger, with a burst of confetti; keep tapping for more. A double tap never takes a like away, and a single tap still pauses.

### Fixed
- Liking a short (double tap or the like button) works the moment it comes on screen. It used to do nothing for about two seconds after each swipe.
- Closing the comments brought the player's controls back with their top half cut off for a moment. They now come back whole.

## 0.5.94

### Fixed
- On near-square phones like the Unihertz Titan 2 Elite and other keyboard phones, fullscreen no longer turns the screen sideways. The video fills the screen the way you're holding it, and you can still turn the phone sideways for landscape.

## 0.5.93

### New
- Tablets and foldables get a layout of their own. On a wide screen the tabs move to a rail down the left, feeds become grids, and the mini-player waits in the corner.
- Watching on a tablet: the video, its details and the comments scroll together on the left, and More videos stays in its own column on the right, with filters for the channel's own videos and the rest.
- On an open Galaxy Fold or Pixel Fold the video runs across the top, the details and comments sit on the left page, and More videos on the right. The playback controls stay centred, as on a phone.
- Stand an open foldable half open on a table and the video takes the top half while the controls lie on the bottom half on pure black, with a strip of preview frames you drag across to jump anywhere.
- Shorts on a big screen play as big as the screen allows, never cropped, with the title and buttons beside them, and the comments open beside the short. On Home they're a single card, not a shelf.
- Settings on a big screen shows its categories on the left and the one you pick on the right.
- Home shows YouTube's categories (All, Music, Gaming and more) at the top, on phones too (#35, thanks @risingsword).
- Zoom to fill in fullscreen, as in YouTube's app: pinch out on the video to fill the whole screen (the edges are cropped), pinch in to see it whole again. A pinch counts for that video only. To have every video fill the screen, turn on Settings › Playback › Zoom to fill in fullscreen (#41, #43, thanks @ganapathi-subramanian and @risingsword).

### Improved
- Tablets and open foldables are no longer held in portrait: turn them any way you like.

### Fixed
- Live streams no longer show up in Home, Subscriptions, channels or playlists. Skipii can't play them yet, so they only led to an error (search already left them out).
- Foldables: folding or unfolding keeps you where you were. The same video or short carries on playing, on the same page, instead of starting over on Home.
- Galaxy Z Fold: a video no longer gets stuck sideways in fullscreen on the cover screen after you fold the phone. The screen you switch to follows how you're holding it.
- Coming back to the app while a video plays in the background now loads that video's comments again.

## 0.5.84

### New
- A real Settings page. Tap your profile picture (or the person icon) at the top of Home, Subscriptions or Library. Search finds any setting, and tapping a result takes you straight to it. Audio only, SponsorBlock, Shorts and Keep speed switch on and off right from the top of the page. Everything else sits in categories: Playback, Captions, SponsorBlock, Shorts, Appearance, Language, Notifications, About and your account.
- Notifications lists every channel whose bell is on, so you can turn bells off in one place.
- About shows your version and checks for an update when you tap it.
- Say hi to the developer from the bottom of Settings: Instagram, Threads, X, or an email.

## 0.5.80

### New
- Skipii in your language: Spanish, Portuguese, French, German, Italian, Indonesian, Turkish, Vietnamese, Russian, Arabic, Hindi and Japanese. It follows your phone's language; pick another in the new Language card at the top of the account sheet (on Android 13 and later also in Settings › Apps › Skipii › Language). Views, subscriber counts and "3 days ago" are written in your language too. Videos, titles and comments stay as their creators wrote them.

## 0.5.78

### Improved
- Captions show like YouTube's: two whole lines at a time, switching straight to the next two as they're said, instead of one word at a time.
- The captions button turns captions on with one press; the list it opens is there to pick another language.
- The two caption lines sit together in one box, with no gap between them.

## 0.5.75

### New
- Captions. Every track a video has (the creator's, other languages, auto-generated) in ⋮ › Captions in the player's bar, or the CC button on the video and in fullscreen. Auto-generated captions appear word by word as they're said.
- Captions in any language, translated on your phone when the video doesn't have yours (a one-time download of about 30 MB per language, then it works offline).
- Captions turn themselves on when a video isn't in your phone's language. Change that, their look (Skipii, Classic, Outline or Android's own caption settings) and their size in the new Captions card in the account sheet.
- Transcript: every line of a video's captions, under the video like the comments. The line being said lights up as it's said, tap any line to jump there, and search finds a word.
- The bell. Once you're subscribed, a bell sits next to Subscribed (on the video, the channel page and the Shorts channel card). Turn it on and Skipii sends a notification for every new video from that channel; tap one to play it. It's your YouTube account's own bell ("All"), so channels you've already belled in the YouTube app show up within a day, and turning it on here turns it on there.

## 0.5.74

### New
- Hold a finger on the right side of the video to play at 2×, in portrait and fullscreen. Let go and it goes back to the speed it had (a paused video plays while held, then pauses again) (#11, #26, #32, #36, thanks @usa2525-code, @hpqs2024-sys, @ganapathi-subramanian and @jm11x).

### Improved
- Save to playlist opens to the same height as the comments, just under the video, in one smooth motion, and scrolls inside.
- The player's Save (Watch later) button is gone: Watch later is the first row of Playlist.
- Picking a playlist animates (the check pops in), "Saved to …" shows right over the list, and the video above stays bright while it's open.

## 0.5.69

### Fixed
- In fullscreen, Speed opens a small list of speeds under its button, like Quality, instead of a sheet over the whole video. "Every video" at the bottom keeps the speed for every video (#31, thanks @nsk-47).
- Swiping the video down to the mini-player with the comments open now takes the comments along and closes them, instead of leaving them open over the mini-player (#33, thanks @BaooRaami).

## 0.5.68

### New
- Tapping Update now shows what's new in the update first, with the Update button under the list (#30, thanks @usa2525-code).
- Player controls can sit on the video instead of the playback pill (account sheet → Player controls). On the video, the buttons look like the pill's with a round play button, and the video's bottom edge is the progress bar: drag its dot to scrub, with a preview of where you'll land (#28, thanks @BaooRaami).

### Improved
- Fullscreen's controls match the new look: round play button, pill-style buttons, and a slimmer progress bar with gaps between chapters.
- Thumbnails in the feeds are wider, closer to the screen's edge (#27, thanks @nsk-47).
- On narrow phones the channel name gets its own line, so views and upload time are no longer cut off (#27, thanks @BaooRaami).

### Fixed
- In fullscreen, Quality opens a small list under its button instead of a sheet over the whole video (#25, thanks @nsk-47).
