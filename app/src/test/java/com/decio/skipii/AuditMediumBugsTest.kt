package com.decio.skipii

import androidx.media3.common.C
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.services.youtube.ItagItem
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AuditMediumBugsTest {

    @Test
    fun discontinuityUsesOldVideoDurationNotNewOne() {
        // B026: old video (10 min) skipped to a shorter queued video (2 min) must keep old video's duration.
        assertEquals(
            600_000L,
            ResumeSaver.resolveDiscontinuityDuration(
                oldId = "oldVid12345",
                lastId = "oldVid12345",
                lastDuration = 600_000L,
                oldItemDurationMs = 600_000L,
                timelineWindowDurationMs = 600_000L,
            ),
        )
        // Even if the 5 s tick hadn't fired yet (lastId mismatch), timeline window duration still resolves it.
        assertEquals(
            420_000L,
            ResumeSaver.resolveDiscontinuityDuration(
                oldId = "oldVid12345",
                lastId = "otherVid999",
                lastDuration = 120_000L,
                oldItemDurationMs = null,
                timelineWindowDurationMs = 420_000L,
            ),
        )
        // Falls back to old media metadata duration when timeline window duration is unset.
        assertEquals(
            300_000L,
            ResumeSaver.resolveDiscontinuityDuration(
                oldId = "oldVid12345",
                lastId = null,
                lastDuration = 0L,
                oldItemDurationMs = 300_000L,
                timelineWindowDurationMs = C.TIME_UNSET,
            ),
        )
    }

    @Test
    fun transientNetworkErrorsPauseDownloadsInsteadOfFailing() {
        // B055: dropped Wi-Fi, stopped worker, timeouts, DNS errors, and 5xx are transient.
        assertTrue(Downloads.isTransientNetworkError(IOException("read failed"), online = false, waitingForWifi = false, stopped = false))
        assertTrue(Downloads.isTransientNetworkError(IOException("metered"), online = true, waitingForWifi = true, stopped = false))
        assertTrue(Downloads.isTransientNetworkError(IOException("cancelled"), online = true, waitingForWifi = false, stopped = true))
        assertTrue(Downloads.isTransientNetworkError(UnknownHostException("offline"), online = true, waitingForWifi = false, stopped = false))
        assertTrue(Downloads.isTransientNetworkError(SocketTimeoutException("stall"), online = true, waitingForWifi = false, stopped = false))
        assertTrue(Downloads.isTransientNetworkError(EOFException("cut"), online = true, waitingForWifi = false, stopped = false))

        assertTrue(Downloads.isTransientNetworkError(YouTubeRefusedException(503), online = true, waitingForWifi = false, stopped = false))
        assertFalse(Downloads.isTransientNetworkError(YouTubeRefusedException(410), online = true, waitingForWifi = false, stopped = false))
        assertFalse(Downloads.isTransientNetworkError(IllegalStateException("no audio stream"), online = true, waitingForWifi = false, stopped = false))
    }

    @Test
    fun watchLaterAutoDownloadSkipsWatchedAndRemovedVideos() {
        // B056 + B054: watched or user-deleted videos must not be re-added by syncWatchLater.
        val prevAutoWl = Downloads.autoWatchLater
        val prevDeleteWatched = Downloads.deleteWatched
        try {
            Downloads.resetAutoStateForTest()
            Downloads.chooseAutoWatchLater(true)
            Downloads.chooseDeleteWatched(true)
            assertTrue(Downloads.watchLaterDirty)

            val vWatched = VideoItem("vidWatched01", "Watched", "Chan", null, null, null, 120, 100, null)
            val vDeleted = VideoItem("vidDeleted02", "Deleted", "Chan", null, null, null, 120, 100, null)
            val vFresh = VideoItem("vidFresh0003", "Fresh", "Chan", null, null, null, 120, 100, null)

            WatchedStore.mark(vWatched.id)
            Downloads.applyWatchLaterSync(listOf(vWatched, vDeleted, vFresh))
            assertFalse(Downloads.entries.containsKey(vWatched.id))
            assertTrue(Downloads.entries.containsKey(vDeleted.id))
            assertTrue(Downloads.entries.containsKey(vFresh.id))

            // User deletes vDeleted from Downloads -> subsequent Watch Later sync must not re-add it.
            val removed = Downloads.remove(vDeleted.id)
            assertNotNull(removed)
            Downloads.applyWatchLaterSync(listOf(vWatched, vDeleted, vFresh))
            assertFalse(Downloads.entries.containsKey(vDeleted.id))

            // Undo (restore) brings it back and clears the skip.
            Downloads.restore(removed!!)
            assertTrue(Downloads.entries.containsKey(vDeleted.id))
        } finally {
            Downloads.resetAutoStateForTest()
            Downloads.chooseAutoWatchLater(prevAutoWl)
            Downloads.chooseDeleteWatched(prevDeleteWatched)
        }
    }

    @Test
    fun verticalVideosOfferTrue720pAnd1080pDownloads() {
        // B189: vertical 1080x1920 and 720x1280 must be offered as 1080p and 720p (short side), not dropped.
        fun videoStream(id: String, width: Int, height: Int, itagId: Int, codec: String = "avc1.640028"): VideoStream {
            val itag = ItagItem(itagId, ItagItem.ItagType.VIDEO_ONLY, MediaFormat.MPEG_4, "${minOf(width, height)}p", 30)
            itag.width = width
            itag.height = height
            itag.contentLength = 10_000_000L
            itag.codec = codec
            return VideoStream.Builder()
                .setId(id)
                .setContent("https://example.com/$id", true)
                .setMediaFormat(MediaFormat.MPEG_4)
                .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
                .setResolution("${minOf(width, height)}p")
                .setIsVideoOnly(true)
                .setItagItem(itag)
                .build()
        }

        val audioItag = ItagItem(140, ItagItem.ItagType.AUDIO, MediaFormat.M4A, 128)
        audioItag.contentLength = 2_000_000L
        val audio = AudioStream.Builder()
            .setId("a140")
            .setContent("https://example.com/a140", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAverageBitrate(128)
            .setItagItem(audioItag)
            .build()

        val info = StreamInfo(0, "https://www.youtube.com/watch?v=vert1234567", "https://www.youtube.com/watch?v=vert1234567", StreamType.VIDEO_STREAM, "vert1234567", "Vertical", 0)
        info.duration = 60
        info.audioStreams = listOf(audio)
        info.videoOnlyStreams = listOf(
            videoStream("v1080", width = 1080, height = 1920, itagId = 137),
            videoStream("v720", width = 720, height = 1280, itagId = 136),
            videoStream("v480", width = 480, height = 854, itagId = 135),
            videoStream("v360", width = 360, height = 640, itagId = 134),
        )

        val choices = Downloads.choices(info).mapNotNull { it.height }
        assertEquals(listOf(1080, 720, 480, 360), choices)
        assertEquals(720, StreamSelection.side(Downloads.pickVideo(info, 720)!!))
        assertEquals(1080, StreamSelection.side(Downloads.pickVideo(info, 1080)!!))
    }

    @Test
    fun autocompleteSubtype131And143AloneAreNotHistory() {
        // B022: subtype 131/143 appear on ordinary suggestions; only type 35 or a delete URL marks history.
        val raw = """
            )]}'
            ["music",[
                ["my past query",35,[512],{"du":"/complete/deleteitems?delq=my+past+query"}],
                ["music video",0,[512,131]],
                ["music mix",0,[512,143]],
                ["recent with du",0,[512,131],{"du":"/complete/deleteitems?delq=recent"}]
            ],{}]
        """.trimIndent()
        val parsed = InnerTube.parseCompleteSearch(raw)
        assertEquals(listOf("my past query", "recent with du"), parsed.history.map { it.query })
        assertEquals(listOf("music video", "music mix"), parsed.suggestions)
    }

    @Test
    fun commentFeedExtractsReplyLikeAndReplyParams() {
        // B042: reply pages carry like/unlike actions on their toolbar entities and are absorbed by CommentPosting.
        val replyPage = JSONObject(
            """
            {
              "onResponseReceivedEndpoints": [
                {
                  "appendContinuationItemsAction": {
                    "continuationItems": [
                      {
                        "commentViewModel": {
                          "commentKey": "ck_reply_1",
                          "toolbarSurfaceKey": "ts_reply_1",
                          "toolbarStateKey": "tst_reply_1"
                        }
                      }
                    ]
                  }
                }
              ],
              "frameworkUpdates": {
                "entityBatchUpdate": {
                  "mutations": [
                    {
                      "entityKey": "ck_reply_1",
                      "payload": {
                        "commentEntityPayload": {
                          "properties": {
                            "commentId": "UgxReplyId1",
                            "content": { "content": "Nice reply!" }
                          },
                          "author": { "displayName": "@alice" }
                        }
                      }
                    },
                    {
                      "entityKey": "ts_reply_1",
                      "payload": {
                        "engagementToolbarSurfaceEntityPayload": {
                          "likeCommand": {
                            "innertubeCommand": {
                              "performCommentActionEndpoint": { "action": "LIKE_REPLY_ACTION_1" }
                            }
                          },
                          "unlikeCommand": {
                            "innertubeCommand": {
                              "performCommentActionEndpoint": { "action": "UNLIKE_REPLY_ACTION_1" }
                            }
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        )

        val parsed = CommentFeed.parsePage(replyPage)
        assertEquals(1, parsed.comments.size)
        assertEquals("UgxReplyId1", parsed.comments.first().id)
        val actions = parsed.posting?.likeActions?.get("UgxReplyId1")
        assertEquals("LIKE_REPLY_ACTION_1" to "UNLIKE_REPLY_ACTION_1", actions)
    }

    @Test
    fun shortsAccountBackoffGrowsExponentially() {
        // B158: failed Shorts account lookups back off instead of retrying every 150 ms.
        assertEquals(0L, shortsAccountBackoffMs(0))
        assertEquals(15_000L, shortsAccountBackoffMs(1))
        assertEquals(30_000L, shortsAccountBackoffMs(2))
        assertEquals(60_000L, shortsAccountBackoffMs(3))
        assertEquals(300_000L, shortsAccountBackoffMs(4))
        assertEquals(300_000L, shortsAccountBackoffMs(10))
    }
}
