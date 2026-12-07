package com.decio.skipii

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The signed-in feeds can't be fetched in tests, but they're built from the same renderers
 * as these public responses (captured 2026-10-04): a playlist page (lockupViewModel +
 * continuationItemViewModel), search (videoRenderer + lockupViewModel) and watch-next.
 */
class InnerTubeParseTest {
    private fun fixture(name: String) = JSONObject(javaClass.classLoader!!.getResource("$name.json")!!.readText())

    @Test fun playlistPage() {
        val page = InnerTube.parseFeed(fixture("playlist"))
        assertTrue("expected ~100 videos, got ${page.videos.size}", page.videos.size >= 90)
        assertNotNull("playlist continuation token", page.next)
        page.videos.forEach { v ->
            assertEquals(11, v.id.length)
            assertTrue("title for ${v.id}", v.title.isNotBlank())
        }
        assertTrue("most items have a duration", page.videos.count { it.durationSec > 0 } >= page.videos.size * 0.9)
    }

    @Test fun searchResults() {
        val page = InnerTube.parseFeed(fixture("search"))
        assertTrue("got ${page.videos.size}", page.videos.size >= 10)
        assertNotNull("search continuation", page.next)
        assertTrue("channel names", page.videos.count { it.channel.isNotBlank() } >= page.videos.size * 0.8)
        assertTrue("view counts", page.videos.count { it.views > 0 } >= page.videos.size * 0.8)
    }

    @Test fun watchNextRelated() {
        val page = InnerTube.parseFeed(fixture("next"))
        assertTrue("got ${page.videos.size}", page.videos.size >= 10)
        assertTrue("channel names", page.videos.count { it.channel.isNotBlank() } >= page.videos.size * 0.8)
        // Khan Academy's "Fundraiser" badge has the same BADGE_COMMERCE style as movie offers.
        assertTrue("fundraiser video kept", page.videos.any { it.id == "-7Gl-yKF6Y4" })
    }

    /** Less Bitter's Videos tab (captured 2026-10-06): its "Insider Edition" uploads are members-only. */
    @Test fun channelVideosDropMembersOnly() {
        val page = InnerTube.parseFeed(fixture("channel_videos"))
        assertTrue("got ${page.videos.size}", page.videos.size >= 10)
        assertTrue("members-only leaked: ${page.videos.filter { "Insider Edition" in it.title }.map { it.title }}",
            page.videos.none { "Insider Edition" in it.title })
        assertNotNull("channel continuation", page.next)
    }

    /**
     * HBO Max's channel page (captured 2026-10-13): 4 movies as gridVideoRenderer ("Try now" + rating)
     * and 4 Primetime lockups (BADGE_COMMERCE + rating), then 4 ordinary search results.
     */
    @Test fun moviesDropped() {
        val page = InnerTube.parseFeed(fixture("movies"))
        assertTrue("movies leaked: ${page.videos.filter { "HBO Max" in it.channel }.map { it.title }}",
            page.videos.none { "HBO Max" in it.channel })
        assertEquals("ordinary videos kept", 4, page.videos.size)
    }

    /** The Shorts feed (reel/reel_watch_sequence), captured anonymously 2026-10-28 (prefetch data stripped). */
    @Test fun shortsSequence() {
        val page = InnerTube.parseShorts(fixture("reel_sequence"))
        assertEquals(listOf("6x4mqgyvCZ8", "0fgRDkGLIkA", "yLMNlEddt1E", "vtmR8DikTx0", "ylMTylT1Hdw", "R-74QNLTgxA"), page.videos.map { it.id })
        page.videos.forEach { assertTrue("first frame for ${it.id}", it.thumbnail!!.startsWith("https://i.ytimg.com/vi/${it.id}/")) }
        assertNotNull("sequence continuation", page.next)
    }

    /** The seed that worked in the 2026-10-28 probe: id, then params { 3 = 5 }, then 10 = 25. */
    @Test fun reelSequenceParams() {
        val bytes = java.util.Base64.getDecoder().decode(InnerTube.reelSequenceParams("m7fHuAcbD0A"))
        assertEquals(listOf(0x0A, 11) + "m7fHuAcbD0A".map { it.code } + listOf(0x2A, 0x02, 0x18, 0x05, 0x50, 25), bytes.map { it.toInt() })
    }

    /**
     * Home (FEwhat_to_watch) with its category chips, captured 2026-11-02 for an anonymous visitor
     * with a few watches behind it (a fresh visitor gets only "Try searching to get started"),
     * trimmed to 8 lockups + the feed's continuation (ads, tracking, visitor data stripped).
     */
    @Test fun homeChips() {
        val root = fixture("home_chips")
        val chips = InnerTube.parseHomeChips(root)
        assertEquals("All", chips.first().title)
        assertEquals("the selected chip is the plain feed", null, chips.first().token)
        assertEquals("21 captured, all kept (live streams play since 0.6.8)", 21, chips.size)
        assertTrue(chips.drop(1).all { it.token != null })
        assertTrue(chips.map { it.title }.containsAll(listOf("Music", "Gaming", "Rhythm & Blues", "Recently uploaded", "Live")))
        // Live streams turned off (Settings › Playback): the Live chip is left out, as before.
        LiveSetting.set(false)
        try { assertTrue(InnerTube.parseHomeChips(root).none { it.title == "Live" }) } finally { LiveSetting.set(true) }
        val page = InnerTube.parseFeed(root)
        assertEquals(8, page.videos.size)
        assertNotNull("feed continuation", page.next)
        assertTrue("a chip token taken for the next page", chips.none { it.token == page.next })
        // Search's filter chips (same chipCloudChipRenderer, in searchHeaderRenderer) aren't Home's.
        assertTrue(InnerTube.parseHomeChips(fixture("search")).isEmpty())
    }

    /** "Your custom feed" opens a prompt box Skipii can't show (its page had no videos), so it's left out. */
    @Test fun promptChipDropped() {
        val root = fixture("home_chips")
        val bar = root.findObject("feedFilterChipBarRenderer")!!.getJSONArray("contents")
        bar.put(JSONObject(bar.getJSONObject(1).toString()).apply {
            getJSONObject("chipCloudChipRenderer").put("text", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Your custom feed"))))
        })
        val chips = InnerTube.parseHomeChips(root)
        assertEquals("21 captured (Live kept), the prompt one dropped", 21, chips.size)
        assertTrue(chips.none { it.title == "Your custom feed" })
    }

    /** Chip token keys identify categories and topics independently of display language. */
    @Test fun homeChipKeys() {
        val chips = InnerTube.parseHomeChips(fixture("home_chips"))
        val byTitle = chips.associate { it.title to InnerTube.chipKey(it.token) }
        assertEquals(null, byTitle["All"])
        assertEquals("kind:15", byTitle["Music"])
        assertEquals("kind:4", byTitle["Live"])
        assertEquals("kind:1", byTitle["Recently uploaded"])
        assertEquals("mid:/m/05bt6j", byTitle["Pop Rock"])
        assertEquals("mid:/m/0403l3g", byTitle["Role-Playing Games"])
        assertTrue("every non-selected chip decodes to a key", chips.drop(1).all { InnerTube.chipKey(it.token) != null })
        assertEquals(null, InnerTube.chipKey("not-a-valid-token"))
    }

    /**
     * Localized Home chips keep YouTube's translated titles, prefer the English response's tokens
     * when matched by chip key, drop skipped chips (Live when off, Your custom feed) across
     * languages, and fall back to English if the localized response had no chips.
     */
    @Test fun localizedHomeChips() {
        val en = fixture("home_chips")
        val enChips = InnerTube.parseHomeChips(en)
        val musicTok = enChips.first { it.title == "Music" }.token!!
        val liveTok = enChips.first { it.title == "Live" }.token!!
        val popRockTok = enChips.first { it.title == "Pop Rock" }.token!!
        val gamingTok = enChips.first { it.title == "Gaming" }.token!!
        val scienceTok = enChips.first { it.title == "Science" }.token!!

        // Build a Polish chip bar using distinct tokens where needed + a chip not in EN's kept set.
        fun chipObj(title: String, selected: Boolean = false, token: String? = null) = JSONObject().put(
            "chipCloudChipRenderer",
            JSONObject().put("text", JSONObject().put("simpleText", title)).apply {
                if (selected) put("isSelected", true)
                if (token != null) put("navigationEndpoint", JSONObject().put("continuationCommand", JSONObject().put("token", token)))
            },
        )
        fun barRoot(vararg items: JSONObject) = JSONObject().put(
            "feedFilterChipBarRenderer",
            JSONObject().put("contents", JSONArray().apply { items.forEach(::put) }),
        )

        // Add "Your custom feed" using Science's token in EN, and its Polish translation in PL.
        val enWithPrompt = barRoot(
            chipObj("All", selected = true),
            chipObj("Music", token = musicTok),
            chipObj("Pop Rock", token = popRockTok),
            chipObj("Your custom feed", token = scienceTok),
        )
        val plRoot = barRoot(
            chipObj("Wszystko", selected = true),
            chipObj("Muzyka", token = musicTok),
            chipObj("Na żywo", token = liveTok),
            chipObj("Gry", token = gamingTok), // not in enWithPrompt -> keeps its own token
            chipObj("Pop rock", token = popRockTok),
            chipObj("Twój własny kanał", token = scienceTok), // matches EN "Your custom feed" key -> dropped
        )

        val merged = InnerTube.localizedHomeChips(enWithPrompt, plRoot)
        assertEquals(listOf("Wszystko", "Muzyka", "Na żywo", "Gry", "Pop rock"), merged.map { it.title })
        assertEquals(null, merged[0].token)
        assertEquals(musicTok, merged[1].token)
        assertEquals(gamingTok, merged[3].token)

        // Live off: "Na żywo" (kind:4) is dropped even though enWithPrompt didn't include "Live".
        LiveSetting.set(false)
        try {
            val noLive = InnerTube.localizedHomeChips(enWithPrompt, plRoot)
            assertEquals(listOf("Wszystko", "Muzyka", "Gry", "Pop rock"), noLive.map { it.title })
        } finally {
            LiveSetting.set(true)
        }

        // Empty localized response falls back to the English chips.
        val fallback = InnerTube.localizedHomeChips(enWithPrompt, JSONObject())
        assertEquals(listOf("All", "Music", "Pop Rock"), fallback.map { it.title })
    }

    /**
     * Live streams aren't played, so feeds leave them out: the HBO Max lockups badged LIVE /
     * "Now playing" on their thumbnails (movies.json) are live; a video whose channel is live right
     * now (`liveData` on the avatar only, home_chip_feed.json) is an ordinary upload and stays.
     */
    private fun liveRules() {
        val lockups = mutableListOf<JSONObject>()
        fixture("movies").walk { key, o -> if (key == "lockupViewModel") lockups += o }
        val badged = lockups.filter { "THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE" in it.toString() }
        assertEquals(4, badged.size)
        assertTrue(badged.all { InnerTube.isLive(it) })
        val feed = mutableListOf<JSONObject>()
        fixture("home_chip_feed").walk { key, o -> if (key == "lockupViewModel") feed += o }
        assertEquals("channel live now, video isn't", 2, feed.count { "liveData" in it.toString() })
        assertTrue(feed.none { InnerTube.isLive(it) })
        // Older renderers: the LIVE NOW badge, the time overlay styled LIVE, an upcoming premiere.
        fun renderer(extra: JSONObject.() -> Unit) = JSONObject().put("videoId", "abcdefghijk")
            .put("title", JSONObject().put("simpleText", "A stream")).apply(extra)
        val page = InnerTube.parseFeed(JSONObject().put("items", JSONArray()
            .put(JSONObject().put("videoRenderer", renderer {
                put("badges", JSONArray().put(JSONObject().put("metadataBadgeRenderer", JSONObject().put("style", "BADGE_STYLE_TYPE_LIVE_NOW"))))
            }))
            .put(JSONObject().put("videoRenderer", renderer {
                put("thumbnailOverlays", JSONArray().put(JSONObject().put("thumbnailOverlayTimeStatusRenderer", JSONObject().put("style", "LIVE"))))
            }))
            .put(JSONObject().put("videoRenderer", renderer { put("upcomingEventData", JSONObject().put("startTime", "1793700000")) }))
            .put(JSONObject().put("videoRenderer", renderer { put("videoId", "kept_video1") }))))
        assertEquals(listOf("kept_video1"), page.videos.map { it.id })
    }

    @Test fun liveDropped() {
        // Settings › Playback › Live streams off: today's rule, every live / scheduled stream left out.
        LiveSetting.set(false)
        try { liveRules() } finally { LiveSetting.set(true) }
    }

    /** The "Music" chip's answer (same capture): reloadContinuationItemsCommand on the feed's body, its own continuation. */
    @Test fun homeChipFeed() {
        val page = InnerTube.parseHomeFeed(fixture("home_chip_feed"))
        assertEquals(8, page.videos.size)
        assertTrue(page.next!!.startsWith("4qmFsgK"))
        page.videos.forEach { assertTrue("title for ${it.id}", it.title.isNotBlank()) }
    }

    /**
     * Home drops injected editorial shelves (`richSectionRenderer` / `richShelfRenderer`, e.g. Breaking news /
     * Top news) and ads (`adSlotRenderer`) while keeping regular `richItemRenderer` recommendations, older
     * `richGridRowRenderer` rows, and the grid's own continuation token (#52 / #97).
     */
    @Test fun homeDropsShelvesAndAds() {
        fun video(id: String, title: String) = JSONObject().put(
            "videoRenderer",
            JSONObject().put("videoId", id).put("title", JSONObject().put("simpleText", title)),
        )
        val contents = JSONArray()
            .put(JSONObject().put("richItemRenderer", JSONObject().put("content", video("rec_vid_001", "My recommendation 1"))))
            .put(
                JSONObject().put(
                    "richSectionRenderer",
                    JSONObject().put(
                        "content",
                        JSONObject().put(
                            "richShelfRenderer",
                            JSONObject()
                                .put("title", JSONObject().put("simpleText", "Breaking news"))
                                .put(
                                    "contents",
                                    JSONArray()
                                        .put(JSONObject().put("richItemRenderer", JSONObject().put("content", video("news_vid_01", "US election news 1"))))
                                        .put(JSONObject().put("richItemRenderer", JSONObject().put("content", video("news_vid_02", "US election news 2"))))
                                        .put(JSONObject().put("continuationItemRenderer", JSONObject().put("token", "shelf_token_should_ignore"))),
                                ),
                        ),
                    ),
                ),
            )
            .put(JSONObject().put("richItemRenderer", JSONObject().put("content", JSONObject().put("adSlotRenderer", video("ad_vid_0001", "Sponsored ad")))))
            .put(
                JSONObject().put(
                    "richGridRowRenderer",
                    JSONObject().put(
                        "contents",
                        JSONArray().put(JSONObject().put("richItemRenderer", JSONObject().put("content", video("rec_vid_002", "My recommendation 2")))),
                    ),
                ),
            )
            .put(JSONObject().put("continuationItemRenderer", JSONObject().put("token", "real_home_next")))
        val root = JSONObject().put("richGridRenderer", JSONObject().put("contents", contents))
        val page = InnerTube.parseHomeFeed(root)
        assertEquals(listOf("rec_vid_001", "rec_vid_002"), page.videos.map { it.id })
        assertEquals("real_home_next", page.next)
        // Real captured Home page keeps all its recommendations intact.
        val captured = InnerTube.parseHomeFeed(fixture("home_chips"))
        assertEquals(8, captured.videos.size)
        assertNotNull(captured.next)
    }

    /** Silent HTTP 200 logged-out responses are detected so expired sessions don't masquerade as personalized feeds. */
    @Test fun detectsLoggedOutResponse() {
        val byFlag = JSONObject().put(
            "responseContext",
            JSONObject().put("mainAppWebResponseContext", JSONObject().put("loggedOut", true)),
        )
        val byParam = JSONObject().put(
            "responseContext",
            JSONObject().put(
                "serviceTrackingParams",
                JSONArray().put(
                    JSONObject().put("service", "GFEEDBACK").put(
                        "params",
                        JSONArray().put(JSONObject().put("key", "logged_in").put("value", "0")),
                    ),
                ),
            ),
        )
        val signedIn = JSONObject().put(
            "responseContext",
            JSONObject()
                .put("mainAppWebResponseContext", JSONObject().put("loggedOut", false))
                .put(
                    "serviceTrackingParams",
                    JSONArray().put(
                        JSONObject().put("service", "CSI").put(
                            "params",
                            JSONArray().put(JSONObject().put("key", "yt_li").put("value", "1")),
                        ),
                    ),
                ),
        )
        assertTrue(InnerTube.isLoggedOutResponse(byFlag))
        assertTrue(InnerTube.isLoggedOutResponse(byParam))
        assertTrue(!InnerTube.isLoggedOutResponse(signedIn))
        assertTrue(!InnerTube.isLoggedOutResponse(JSONObject()))
    }

    @Test fun viewCounts() {
        assertEquals(1_234_567L, InnerTube.parseViews("1,234,567 views"))
        assertEquals(1_200_000L, InnerTube.parseViews("1.2M views"))
        assertEquals(36_000L, InnerTube.parseViews("36K views"))
        assertEquals(0L, InnerTube.parseViews("No views"))
        assertEquals(-1L, InnerTube.parseViews(null))
    }
}
