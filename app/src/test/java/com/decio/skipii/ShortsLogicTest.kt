package com.decio.skipii

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.services.youtube.ItagItem
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.VideoStream

class ShortsLogicTest {

    @After
    fun resetDecoderLimits() {
        DecoderLimits.resetForTest()
    }

    @Test
    fun parseSeedlessShortReadsVideoThumbnailAndContinuation() {
        val root = JSONObject(
            """
            {
              "status": "REEL_ITEM_WATCH_STATUS_SUCCEEDED",
              "replacementEndpoint": {
                "reelWatchEndpoint": {
                  "videoId": "Y2iv5E0_oyo",
                  "thumbnail": {
                    "thumbnails": [
                      {"url": "//i.ytimg.com/vi/Y2iv5E0_oyo/frame0.jpg", "width": 1080, "height": 1920}
                    ]
                  }
                }
              },
              "sequenceContinuation": "GmYKC1kyaXY1RTBfb3lvGAAgAUJTCAAQIBo1"
            }
            """.trimIndent(),
        )
        val (first, token) = InnerTube.parseSeedlessShort(root)
        assertNotNull(first)
        assertEquals("Y2iv5E0_oyo", first!!.id)
        assertEquals("https://i.ytimg.com/vi/Y2iv5E0_oyo/frame0.jpg", first.thumbnail)
        assertEquals("GmYKC1kyaXY1RTBfb3lvGAAgAUJTCAAQIBo1", token)
    }

    @Test
    fun parseSeedlessShortHandlesMissingFields() {
        val (first, token) = InnerTube.parseSeedlessShort(JSONObject("{}"))
        assertNull(first)
        assertNull(token)
    }

    @Test
    fun bankEntryRoundTripsMetadataAndLinks() {
        val desc = Description(
            text = "Check https://example.com at 0:12",
            links = listOf(
                DescriptionLink(6, 25, "https://example.com"),
                DescriptionLink(29, 33, "https://www.youtube.com/watch?v=abcdefghijk&t=12s"),
            ),
        )
        val caps = listOf(
            CaptionTrack("en", auto = false, url = "https://www.youtube.com/api/timedtext?v=abcdefghijk&lang=en&fmt=srv3"),
            CaptionTrack("es", auto = true, url = "https://www.youtube.com/api/timedtext?v=abcdefghijk&lang=es&kind=asr&fmt=srv3"),
        )
        val entry = ShortsBank.Entry(
            item = VideoItem(
                id = "abcdefghijk",
                title = "Great Short",
                channel = "Creator",
                channelUrl = "https://www.youtube.com/channel/UC1234567890",
                thumbnail = "https://i.ytimg.com/vi/abcdefghijk/frame0.jpg",
                avatar = "https://yt3.ggpht.com/avatar",
                durationSec = 32,
                views = 125_000,
                uploaded = "2 days ago",
            ),
            aspect = 9f / 16f,
            video = ShortsBank.Track("https://rr1.googlevideo.com/v", "<MPD/>", 4_000_000),
            audio = ShortsBank.Track("https://rr1.googlevideo.com/a", "<MPD/>", 300_000),
            description = desc,
            likes = 9_400,
            qualities = listOf(1080, 720, 480, 360),
            playedQuality = 720,
            captions = caps,
            hasMetadata = true,
        )

        val restored = ShortsBank.entryFromJson(ShortsBank.entryToJson(entry))
        assertNotNull(restored)
        assertEquals("abcdefghijk", restored!!.item.id)
        assertEquals("Great Short", restored.item.title)
        assertEquals(125_000L, restored.item.views)
        assertEquals("2 days ago", restored.item.uploaded)
        assertEquals(9_400L, restored.likes)
        assertEquals(desc, restored.description)
        assertEquals(listOf(1080, 720, 480, 360), restored.qualities)
        assertEquals(720, restored.playedQuality)
        assertEquals(caps, restored.captions)
        assertTrue(restored.hasMetadata)
    }

    @Test
    fun bankEntryReadsLegacyJsonWithoutMetadata() {
        val legacy = JSONObject(
            """
            {
              "id": "legacy12345",
              "title": "Old Banked",
              "channel": "Old Channel",
              "channelUrl": "",
              "thumbnail": "https://i.ytimg.com/vi/legacy12345/frame0.jpg",
              "avatar": "",
              "durationSec": 20,
              "aspect": 0.5625,
              "video": {"url": "https://v", "manifest": "<MPD/>", "bytes": 1000},
              "audio": {"url": "https://a", "manifest": "<MPD/>", "bytes": 200}
            }
            """.trimIndent(),
        )
        val restored = ShortsBank.entryFromJson(legacy)
        assertNotNull(restored)
        assertEquals("legacy12345", restored!!.item.id)
        assertEquals(Description.Empty, restored.description)
        assertTrue(restored.qualities.isEmpty())
        assertTrue(restored.captions.isEmpty())
        assertFalse(restored.hasMetadata)
    }

    @Test
    fun bankOwnerKeySeparatesAccountsChannelsAndPeople() {
        val signedOut = ShortsBank.ownerKeyFor("main", signedIn = false, pageId = null)
        val primary = ShortsBank.ownerKeyFor("main", signedIn = true, pageId = null)
        val brand = ShortsBank.ownerKeyFor("main", signedIn = true, pageId = "1029384756")
        val otherPerson = ShortsBank.ownerKeyFor("p2", signedIn = true, pageId = null)
        assertNotEquals(signedOut, primary)
        assertNotEquals(primary, brand)
        assertNotEquals(primary, otherPerson)
    }

    private fun verticalStream(itag: Int, shortSide: Int, longSide: Int, fps: Int, format: MediaFormat, codec: String): VideoStream {
        val item = ItagItem(itag, ItagItem.ItagType.VIDEO_ONLY, format, "${shortSide}p", fps).apply {
            width = shortSide
            height = longSide
            this.codec = codec
            contentLength = 1_000_000L
        }
        return VideoStream.Builder()
            .setId("$itag")
            .setContent("https://rr1.googlevideo.com/videoplayback?itag=$itag", true)
            .setMediaFormat(format)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setIsVideoOnly(true)
            .setResolution("${shortSide}p")
            .setItagItem(item)
            .build()
    }

    @Test
    fun pickVideoHonorsAuto720Pinned1080Pinned480AndDecoderLimits() {
        val streams = listOf(
            verticalStream(248, 1080, 1920, 60, MediaFormat.WEBM, "vp9"),
            verticalStream(136, 720, 1280, 30, MediaFormat.MPEG_4, "avc1.4d401f"),
            verticalStream(247, 720, 1280, 30, MediaFormat.WEBM, "vp9"),
            verticalStream(135, 480, 854, 30, MediaFormat.MPEG_4, "avc1.4d401e"),
        )
        // Auto defaults to 720p H.264 over VP9 at same height.
        val auto = ShortsBank.pickVideo(streams, targetHeight = null)
        assertEquals(720, StreamSelection.side(auto!!))
        assertEquals(136, auto.itag)

        // Pinning 1080p selects 1080p (not capped to 720p), even when only VP9 offers 1080p.
        val fullHd = ShortsBank.pickVideo(streams, targetHeight = 1080)
        assertEquals(1080, StreamSelection.side(fullHd!!))
        assertEquals(248, fullHd.itag)

        // Pinning 480p selects 480p.
        val sd = ShortsBank.pickVideo(streams, targetHeight = 480)
        assertEquals(480, StreamSelection.side(sd!!))
        assertEquals(135, sd.itag)

        // DecoderLimits blocks failed 1080p60 and steps down to 720p.
        DecoderLimits.noteFailed(1080, 60)
        val afterLimit = ShortsBank.pickVideo(streams, targetHeight = 1080)
        assertEquals(720, StreamSelection.side(afterLimit!!))
    }

    private fun shortItem(id: String) = VideoItem(
        id = id, title = "", channel = "", channelUrl = null,
        thumbnail = "https://i.ytimg.com/vi/$id/oar2.jpg", avatar = null,
        durationSec = 0, views = 0, uploaded = null,
    )

    @Test
    fun decideShortsPageRequestNeverEndsMainFeedAndPivotsWhenStale() {
        val items = listOf(shortItem("aaaaaaaaaaa"), shortItem("bbbbbbbbbbb"), shortItem("ccccccccccc"))

        // Main feed with a continuation token follows it.
        assertEquals(
            ShortsPageRequest.Continuation("tok1"),
            decideShortsPageRequest(inList = false, hasListMore = false, next = "tok1", stalePages = 0, items = items, reseededFrom = emptySet()),
        )

        // Main feed whose sequence ended (next == null) starts a fresh seedless sequence instead of ending.
        assertEquals(
            ShortsPageRequest.Fresh(seedId = null),
            decideShortsPageRequest(inList = false, hasListMore = false, next = null, stalePages = 0, items = items, reseededFrom = emptySet()),
        )

        // After repeated duplicate pages, pivots to the latest unused Short as a fresh seed.
        assertEquals(
            ShortsPageRequest.Fresh(seedId = "ccccccccccc"),
            decideShortsPageRequest(inList = false, hasListMore = false, next = null, stalePages = ShortsMaxStalePages, items = items, reseededFrom = emptySet()),
        )
        assertEquals(
            ShortsPageRequest.Fresh(seedId = "bbbbbbbbbbb"),
            decideShortsPageRequest(inList = false, hasListMore = false, next = null, stalePages = ShortsMaxStalePages, items = items, reseededFrom = setOf("ccccccccccc")),
        )

        // Channel Shorts lists paginate while next != null and legitimately end when next == null.
        assertEquals(
            ShortsPageRequest.Channel("ch_tok"),
            decideShortsPageRequest(inList = true, hasListMore = true, next = "ch_tok", stalePages = 0, items = items, reseededFrom = emptySet()),
        )
        assertEquals(
            ShortsPageRequest.None,
            decideShortsPageRequest(inList = true, hasListMore = true, next = null, stalePages = 0, items = items, reseededFrom = emptySet()),
        )
        assertEquals(
            ShortsPageRequest.None,
            decideShortsPageRequest(inList = true, hasListMore = false, next = "ignored", stalePages = 0, items = items, reseededFrom = emptySet()),
        )
    }

    @Test
    fun mergeShortsPageDropsLoopingTokensAndResetsStaleOnProgress() {
        val existing = listOf(shortItem("aaaaaaaaaaa"), shortItem("bbbbbbbbbbb"))

        // Duplicate-only page 1 keeps token for one more try without backoff.
        val dup1 = mergeShortsPage(existing, FeedPage(listOf(shortItem("aaaaaaaaaaa")), next = "loop_tok"), inList = false, stalePages = 0)
        assertEquals(2, dup1.items.size)
        assertEquals("loop_tok", dup1.next)
        assertEquals(1, dup1.stalePages)
        assertFalse(dup1.shouldBackoff)

        // Duplicate-only page 2 drops the looping token so the next load pivots to a fresh sequence.
        val dup2 = mergeShortsPage(dup1.items, FeedPage(listOf(shortItem("bbbbbbbbbbb")), next = "loop_tok_2"), inList = false, stalePages = dup1.stalePages)
        assertEquals(2, dup2.items.size)
        assertNull(dup2.next)
        assertEquals(2, dup2.stalePages)
        assertTrue(dup2.shouldBackoff)

        // New Shorts reset stalePages and keep appending even when the page itself has next == null.
        val progress = mergeShortsPage(dup2.items, FeedPage(listOf(shortItem("bbbbbbbbbbb"), shortItem("ccccccccccc")), next = null), inList = false, stalePages = dup2.stalePages)
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb", "ccccccccccc"), progress.items.map { it.id })
        assertNull(progress.next)
        assertEquals(0, progress.stalePages)
        assertFalse(progress.shouldBackoff)
    }

    @Test
    fun parseShortsFallsBackToTopLevelContinuationAndNormalizesThumbnails() {
        val root = JSONObject(
            """
            {
              "entries": [
                {
                  "command": {
                    "reelWatchEndpoint": {
                      "videoId": "abcdefghijk",
                      "thumbnail": {
                        "thumbnails": [{"url": "//i.ytimg.com/vi/abcdefghijk/frame0.jpg"}]
                      }
                    }
                  }
                }
              ],
              "continuation": "top_level_tok"
            }
            """.trimIndent(),
        )
        val page = InnerTube.parseShorts(root)
        assertEquals(listOf("abcdefghijk"), page.videos.map { it.id })
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/frame0.jpg", page.videos.first().thumbnail)
        assertEquals("top_level_tok", page.next)
    }

    @Test
    fun shortsBotCheckBackoffGrowsAndCaps() {
        assertEquals(0L, shortsBotCheckBackoffMs(0))
        assertEquals(60_000L, shortsBotCheckBackoffMs(1))
        assertEquals(120_000L, shortsBotCheckBackoffMs(2))
        assertEquals(300_000L, shortsBotCheckBackoffMs(3))
        assertEquals(600_000L, shortsBotCheckBackoffMs(4))
        assertEquals(600_000L, shortsBotCheckBackoffMs(10))
    }

    @Test
    fun botCheckAndNetworkRetryableClassification() {
        val bot = org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException("bot")
        val captcha = org.schabi.newpipe.extractor.exceptions.ReCaptchaException("rate", "https://youtube.com")
        val io = java.io.IOException("reset")
        val other = IllegalStateException("bad")

        assertTrue(isBotCheckOrRateLimit(bot))
        assertTrue(isBotCheckOrRateLimit(RuntimeException("wrapped", bot)))
        assertTrue(isBotCheckOrRateLimit(captcha))
        assertFalse(isBotCheckOrRateLimit(io))
        assertFalse(isBotCheckOrRateLimit(other))

        assertTrue(isNetworkRetryable(bot))
        assertTrue(isNetworkRetryable(io))
        assertFalse(isNetworkRetryable(other))
    }

    @Test
    fun botCheckHintAdaptsToWifiVsMobile() {
        assertEquals(R.string.player_error_bot_check_hint_wifi, YouTube.botCheckHintRes(onWifi = true))
        assertEquals(R.string.player_error_bot_check_hint, YouTube.botCheckHintRes(onWifi = false))
    }

    @Test
    fun playerFallbackCachesVisitorsPerClientExpiresAndClears() {
        var fakeNow = 1_000L
        PlayerFallback.nowMs = { fakeNow }
        PlayerFallback.clearVisitors()
        try {
            val url = "https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false"
            val visionReq = """{"context":{"client":{"clientName":"VISIONOS","clientVersion":"1.04"}}}""".toByteArray()
            val androidReq = """{"context":{"client":{"clientName":"ANDROID","clientVersion":"21.03.36"}}}""".toByteArray()
            val visionRes = """{"responseContext":{"visitorData":"VIS_TOKEN_1"}}"""
            val androidRes = """{"responseContext":{"visitorData":"AND_TOKEN_1"}}"""

            assertNull(PlayerFallback.cachedVisitorResponse(url, visionReq))
            PlayerFallback.rememberVisitorResponse(url, visionReq, visionRes)
            PlayerFallback.rememberVisitorResponse(url, androidReq, androidRes)
            // Invalid response without visitorData is ignored.
            PlayerFallback.rememberVisitorResponse(url, visionReq, """{"responseContext":{}}""")

            assertEquals(visionRes, PlayerFallback.cachedVisitorResponse(url, visionReq))
            assertEquals(androidRes, PlayerFallback.cachedVisitorResponse(url, androidReq))

            // Expired after 15 minutes.
            fakeNow += 15 * 60 * 1000L
            assertNull(PlayerFallback.cachedVisitorResponse(url, visionReq))

            // Clear drops everything immediately.
            PlayerFallback.rememberVisitorResponse(url, androidReq, androidRes)
            assertEquals(androidRes, PlayerFallback.cachedVisitorResponse(url, androidReq))
            PlayerFallback.clearVisitors()
            assertNull(PlayerFallback.cachedVisitorResponse(url, androidReq))

            // Updated VISIONOS 1.04 client payload.
            val client = PlayerFallback.buildVisionOsClient("en", "US", "VD_123")
            assertEquals("VISIONOS", client.getString("clientName"))
            assertEquals("1.04", client.getString("clientVersion"))
            assertEquals("RealityDevice17,1", client.getString("deviceModel"))
            assertEquals("26.6.0.23O770", client.getString("osVersion"))
            assertEquals("VD_123", client.getString("visitorData"))
        } finally {
            PlayerFallback.nowMs = { System.nanoTime() / 1_000_000L }
            PlayerFallback.clearVisitors()
        }
    }
}
