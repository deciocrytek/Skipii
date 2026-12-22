# Bug digest 2026-12-21: what was found and changed (0.6.32)

Source: "Skipii bug digest 2026-12-21.md" in Drive (65 reports, Dec 13–21). Probes ran on Dec 21 from one home connection,
signed out.

| Digest | Cause | Change | Checked |
|---|---|---|---|
| I1 refused at ~0:59 (45 reports) | YouTube cuts some visitor ids off after ~65 s of every direct link. Tested with 5 ids × 5 requests: two refused all 5, three none. In a 36-session sample 7 were refused, with both client versions. HLS from the same answer returned every segment requested (3 refused sessions, up to a 74-minute video). The app reused one id for 15 minutes, also on "Try again". | Ask for the file's end first; refused = HLS. 403 mid-video = HLS and a new id. | Real refused sessions on the emulator: played past 1:30. Dubs, picked quality, deep seek (forced HLS). |
| I5 no playable stream | Kids' videos are "unplayable" to the client Skipii uses (3 of 3 tried). Likely the reports' cause; their video ids weren't in the digest. The hidden cause is now logged. | Ask a client that gets them. | XqZsoesa55w plays; 0.6.31's code failed on it. |
| I3 memory | Three minutes behind are kept whatever they weigh: ~560 MB at 2160p. | What's behind gives way over a budget (45% of the heap). | `BackBufferTest`, real player, with and without. The two reports at lower qualities aren't explained by this alone. |
| I4 spinner | Links for the whole queue were fetched before the first video could play; 15 s timeouts per address. | Links one video ahead; 5 s / 8 s timeouts. | 52-video queue: the old build had asked for 40 and not started after 150 s. |
| I2 bot check while signed in | Videos are fetched without the account by design; the queue lookups made many anonymous requests. | Fewer requests, no read-ahead for a minute after a check, and the message says signing in doesn't change it. | Text only. The check itself is YouTube's. |
| I6 decoder | Shorts' waiting player holds a decoder; the main player then ruled every quality out. | Shorts lets go first; a total failure is forgotten. | Not reproduced (needs a phone short of decoders). |
| I7 service crashes | A media button starts the service with nothing to show; a late cover picture updates the notification from the background. | Both handled. | Button: 0.6.31 crashes, 0.6.32 doesn't (Android 16). Picture: not reproduced. |
| I8 sync | Search history was cancelled on leaving the page. New-video checks cover belled channels only, by design. | Search history fixed. | Bells' HTTP 400 not changed: needs a signed-in capture. |
| I9 age-restricted | Can't be played without the account. | None; the message already says so and offers YouTube. | |

HLS changing quality mid-video shows a cropped picture on the emulator's own decoder (c2.goldfish.h264), not on Android's
(c2.android.avc) on the same emulator. Not checked on a phone.
