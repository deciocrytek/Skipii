package com.decio.skipii

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Live streams (0.6.8, Live.kt / LiveChat.kt) on real anonymous captures of 2026-11-26/27: a live search
 * (live_search.json), YouTube's Live channel's streams tab with scheduled streams (live_upcoming.json), the
 * `player` answer for one of them (live_player_upcoming.json), a live watch page with chat (live_next.json, CNN)
 * and one with chat off (live_next_chat_off.json, FOX), a chat page (live_chat.json) and a chat replay page
 * (live_chat_replay.json, Ludwig's past stream at 10:00).
 */
class LiveStreamsTest {
    private fun fixture(name: String) = JSONObject(javaClass.classLoader!!.getResource("$name.json")!!.readText())

    @Test fun liveCardsKeptAndMarked() {
        val hits = InnerTube.parseSearch(fixture("live_search")).hits.filterIsInstance<SearchHit.Video>().map { it.video }
        val live = hits.filter { it.live }
        assertTrue("live streams in a live search: ${live.size}", live.size >= 5)
        live.forEach { v ->
            assertFalse(v.upcoming)
            assertEquals("no length on a live card", 0L, v.durationSec)
            assertTrue("watching count for ${v.id}", v.views > 0)
            assertTrue("channel for ${v.id}", v.channel.isNotBlank())
        }
        // Turned off: left out, as before.
        LiveSetting.set(false)
        try {
            val off = InnerTube.parseSearch(fixture("live_search")).hits.filterIsInstance<SearchHit.Video>().map { it.video }
            assertTrue(off.none { it.live })
            assertEquals(hits.size - live.size, off.size)
        } finally { LiveSetting.set(true) }
    }

    @Test fun scheduledCards() {
        val videos = InnerTube.parseFeed(fixture("live_upcoming")).videos
        val upcoming = videos.filter { it.upcoming }
        assertEquals(10, upcoming.size)
        val first = upcoming.first { it.id == "-pFZVu_nmvY" }
        assertEquals(1795899600L, first.startsAt)
        assertFalse(first.live)
        assertEquals(0L, first.durationSec)
        assertTrue(upcoming.all { it.startsAt > 0 })
    }

    @Test fun scheduledStatus() {
        val status = LiveSchedule.parseStatus(fixture("live_player_upcoming")) as LiveStatus.Scheduled
        assertEquals(1795804200L, status.startsAt)
        assertEquals("DashieGames", status.channel)
        assertEquals("UCERUmrDh9hmqEXBsnYFNTIA", status.channelId)
        assertTrue(status.title.startsWith("CRASHING CARS"))
        // An ordinary playable answer: begun.
        val ok = JSONObject().put("playabilityStatus", JSONObject().put("status", "OK")).put("videoDetails", JSONObject().put("isLive", true))
        assertEquals(LiveStatus.Started, LiveSchedule.parseStatus(ok))
        // Gone: deleted / private / cancelled.
        assertEquals(LiveStatus.Gone, LiveSchedule.parseStatus(JSONObject().put("playabilityStatus", JSONObject().put("status", "ERROR"))))
        // The bot check's LOGIN_REQUIRED with no video details says nothing: no answer (asked again later), never "begun".
        val botCheck = runCatching { LiveSchedule.parseStatus(JSONObject().put("playabilityStatus", JSONObject().put("status", "LOGIN_REQUIRED"))) }
        assertTrue(botCheck.exceptionOrNull() is java.io.IOException)
        assertTrue(LiveSchedule.isOffline(RuntimeException("x", Exception("Got error LIVE_STREAM_OFFLINE: \"This live event will begin in 14 hours.\""))))
        assertFalse(LiveSchedule.isOffline(RuntimeException("Video unavailable")))
    }

    @Test fun watchPageChatEntry() {
        val on = LiveChatFeed.entryFrom(fixture("live_next"))!!
        assertNotNull(on.token)
        assertFalse(on.replay)
        assertFalse(on.off)
        assertEquals(1002L, LiveChatFeed.watchingFrom(fixture("live_next")))
        val off = LiveChatFeed.entryFrom(fixture("live_next_chat_off"))!!
        assertTrue(off.off)
        assertNull(off.token)
        // A plain video's page (no conversation bar): no chat at all.
        assertNull(LiveChatFeed.entryFrom(fixture("next")))
    }

    @Test fun livePage() {
        val page = LiveChatFeed.parse(fixture("live_chat"))
        assertTrue("messages: ${page.added.size}", page.added.size >= 30)
        assertNotNull(page.next)
        assertEquals(10_000L, page.timeoutMs)
        assertNotNull("Top chat's full token", page.topToken)
        assertNotNull("All's full token", page.allToken)
        assertTrue(page.topToken != page.allToken)
        assertNull("signed out: no input box", page.sendParams)
        page.added.forEach { m ->
            assertTrue(m.id.isNotBlank())
            assertTrue("author for ${m.id}", m.author.isNotBlank())
            assertTrue(m.runs.isNotEmpty())
            assertEquals(-1L, m.offsetMs)
        }
        assertTrue(page.added.any { it.photo != null })
        // Emoji: YouTube's own (a picture) and plain Unicode ones (text).
        val emoji = page.added.flatMap { it.runs }.filterIsInstance<ChatRun.Emoji>()
        assertTrue(emoji.any { it.image != null })
        assertTrue(emoji.any { it.image == null && it.text == "🔨" })
    }

    @Test fun replayPage() {
        val page = LiveChatFeed.parse(fixture("live_chat_replay"))
        assertTrue(page.added.size >= 50)
        assertTrue(page.added.all { it.offsetMs >= 0 })
        assertEquals("in video order", page.added.map { it.offsetMs }.sorted(), page.added.map { it.offsetMs })
        assertTrue(page.added.maxOf { it.offsetMs } > 600_000L)
        assertNotNull(page.next)
    }

    @Test fun paidAndRoles() {
        val o = JSONObject("""{"id":"p1","authorName":{"simpleText":"@fan"},"purchaseAmountText":{"simpleText":"$5.00"},
            "headerBackgroundColor":4278237396,"bodyBackgroundColor":4278239141,"message":{"runs":[{"text":"Great show"}]},
            "authorBadges":[{"liveChatAuthorBadgeRenderer":{"icon":{"iconType":"MODERATOR"}}}]}""")
        val m = LiveChatFeed.message("liveChatPaidMessageRenderer", o, -1)!!
        assertEquals("$5.00", m.amount)
        assertEquals(ChatRole.Moderator, m.role)
        assertNotNull(m.paidColors)
        val deleted = LiveChatFeed.parse(JSONObject("""{"continuationContents":{"liveChatContinuation":{"actions":[
            {"markChatItemAsDeletedAction":{"targetItemId":"x1"}}],"continuations":[{"timedContinuationData":{"continuation":"c","timeoutMs":5000}}]}}}"""))
        assertEquals(setOf("x1"), deleted.removed)
        assertEquals(5_000L, deleted.timeoutMs)
    }

    @Test fun lockupCounts() {
        // A lockup's parts: the channel, then counts. A channel whose name has "view" / "watching" in it stays the channel.
        fun lockup(vararg parts: String) = JSONObject().put("contentId", "abcdefghijk").put("contentType", "LOCKUP_CONTENT_TYPE_VIDEO")
            .put("metadata", JSONObject().put("lockupMetadataViewModel", JSONObject()
                .put("title", JSONObject().put("content", "A stream"))
                .put("metadata", JSONObject().put("contentMetadataViewModel", JSONObject().put("metadataRows", org.json.JSONArray()
                    .put(JSONObject().put("metadataParts", org.json.JSONArray().put(JSONObject().put("text", JSONObject().put("content", parts[0])))))
                    .put(JSONObject().put("metadataParts", org.json.JSONArray().apply { parts.drop(1).forEach { put(JSONObject().put("text", JSONObject().put("content", it))) } })))))))
        val page = InnerTube.parseFeed(JSONObject().put("items", org.json.JSONArray()
            .put(JSONObject().put("lockupViewModel", lockup("The View", "1.4K watching now")))))
        val v = page.videos.single()
        assertEquals("The View", v.channel)
        assertEquals(1400L, v.views)
    }

    @Test fun wording() {
        assertEquals("−2:14", behindText(134_000L))
        assertNull(countdownText(0))
        assertNull(countdownText(100, now = 200_000))
        assertEquals("14:02:11", countdownText(100_000L, now = (100_000L - (14 * 3600 + 2 * 60 + 11)) * 1000))
    }
}
