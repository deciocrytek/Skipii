package com.decio.skipii

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** The fixes for the problem reports of 2026-11-26 (see CLAUDE.md, 0.6.6) and 2026-12-04. */
class ProblemReportsFixTest {
    @Test
    fun decoderLimitsLeaveOutTheFailedFormatAndAnythingTaller() {
        DecoderLimits.resetForTest()
        // A Redmi: 1080p60 wouldn't start, 720p60 played.
        assertTrue(DecoderLimits.allows(1080, 60))
        assertTrue(DecoderLimits.noteFailed(1080, 60))
        assertFalse(DecoderLimits.allows(1080, 60))
        assertFalse(DecoderLimits.allows(1440, 30))
        assertFalse(DecoderLimits.allows(2160, 60))
        assertTrue(DecoderLimits.allows(1080, 30))
        assertTrue(DecoderLimits.allows(720, 60))
        // The same failure again: nothing new to leave out, so the service lets the error stand.
        assertFalse(DecoderLimits.noteFailed(1080, 60))
        assertFalse(DecoderLimits.noteFailed(1440, 60))
        assertTrue(DecoderLimits.noteFailed(1080, 30))
        // A slower stream of the same height may still start; anything taller stays out.
        assertTrue(DecoderLimits.allows(1080, 25))
        assertTrue(DecoderLimits.allows(720, 60))
        DecoderLimits.resetForTest()
    }

    @Test
    fun stallsAreToldApartFromAnswersAndNoNetwork() {
        assertTrue(Net.isStall(SocketTimeoutException("Read timed out")))
        assertTrue(Net.isStall(InterruptedIOException("timeout")))
        assertTrue(Net.isStall(IOException("Canceled")))
        assertTrue(Net.isStall(SocketException("Connection reset")))
        // NewPipe wraps the downloader's exception.
        assertTrue(Net.isStall(RuntimeException("Could not get page", SocketTimeoutException("timeout"))))
        assertFalse(Net.isStall(UnknownHostException("Unable to resolve host")))
        assertFalse(Net.isStall(org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException("bot")))
    }

    @Test
    fun aStallIsTriedOnceMore() {
        var calls = 0
        val result = Net.onceMoreAfterStall("test") { if (++calls == 1) throw SocketTimeoutException("timeout") else "ok" }
        assertTrue(result == "ok" && calls == 2)
        calls = 0
        val second = runCatching { Net.onceMoreAfterStall("test") { calls++; throw SocketTimeoutException("timeout") } }
        assertTrue(second.isFailure && calls == 2)
        calls = 0
        val answer = runCatching { Net.onceMoreAfterStall("test") { calls++; throw UnknownHostException("offline") } }
        assertTrue(answer.isFailure && calls == 1)
    }

    @Test
    fun historyResumeParsedFromWatchEndpointAndOverlays() {
        val exactCard = JSONObject(
            """
            {
              "videoId": "abc12345678",
              "navigationEndpoint": { "watchEndpoint": { "videoId": "abc12345678", "startTimeSeconds": 185 } },
              "thumbnailOverlays": [{ "thumbnailOverlayResumePlaybackRenderer": { "percentDurationWatched": 30 } }]
            }
            """.trimIndent(),
        )
        assertEquals(185L, InnerTube.resumeSecOf(exactCard, "abc12345678", 600L))

        val percentOnly = JSONObject(
            """
            {
              "videoId": "abc12345678",
              "thumbnailOverlays": [{ "thumbnailOverlayResumePlaybackRenderer": { "percentDurationWatched": 50 } }]
            }
            """.trimIndent(),
        )
        assertEquals(300L, InnerTube.resumeSecOf(percentOnly, "abc12345678", 600L))

        val lockupCard = JSONObject(
            """
            {
              "contentId": "def12345678",
              "contentImage": {
                "thumbnailViewModel": {
                  "overlays": [{ "thumbnailOverlayProgressBarViewModel": { "startPercent": 40 } }]
                }
              }
            }
            """.trimIndent(),
        )
        assertEquals(240L, InnerTube.resumeSecOf(lockupCard, "def12345678", 600L))

        val finished = JSONObject(
            """
            {
              "videoId": "abc12345678",
              "thumbnailOverlays": [{ "thumbnailOverlayResumePlaybackRenderer": { "percentDurationWatched": 98 } }]
            }
            """.trimIndent(),
        )
        assertEquals(0L, InnerTube.resumeSecOf(finished, "abc12345678", 600L))

        // Seeding ResumeStore populates remote progress without clobbering local spots, and saving clears remote.
        ResumeStore.positions.clear()
        ResumeStore.remotePositions.clear()
        val item = VideoItem("abc12345678", "Test", "Ch", null, null, null, durationSec = 600, views = 1, uploaded = null, resumeSec = 185)
        ResumeStore.seedFromYouTube(listOf(item))
        assertEquals(185_000L, ResumeStore.startPosition(item))
        assertTrue((ResumeStore.progress("abc12345678") ?: 0f) > 0.3f)
        // Local win + finishing clears both.
        ResumeStore.save("abc12345678", 595_000L, 600_000L)
        assertNull(ResumeStore.progress("abc12345678"))
        assertEquals(0L, ResumeStore.startPosition("abc12345678"))
    }

    @Test
    fun parseCompleteSearchAndSyncSearchHistory() {
        val raw = """
            )]}'
            ["",[["kotlin coroutines",35,[512],{"du":"/complete/deleteitems?delq=kotlin+coroutines&deltok=abc"}],["compose animation",0,[512,131],{"du":"/complete/deleteitems?delq=compose"}],["android 17",0,[512]]],{}]
        """.trimIndent()
        val parsed = InnerTube.parseCompleteSearch(raw)
        assertEquals(listOf("kotlin coroutines", "compose animation"), parsed.history.map { it.query })
        assertEquals("/complete/deleteitems?delq=kotlin+coroutines&deltok=abc", parsed.history.first().deleteUrl)
        assertEquals(listOf("android 17"), parsed.suggestions)

        SearchHistory.resetForTest()
        SearchHistory.add("local query")
        SearchHistory.applyRemote(parsed.history, replace = true)
        assertEquals(listOf("kotlin coroutines", "compose animation", "local query"), SearchHistory.entries)
        SearchHistory.remove("kotlin coroutines")
        // A follow-up sync must not resurrect an entry removed this session.
        SearchHistory.applyRemote(parsed.history, replace = true)
        assertEquals(listOf("compose animation", "local query"), SearchHistory.entries)
        SearchHistory.clearRemote()
        assertEquals(listOf("local query"), SearchHistory.entries)
        SearchHistory.resetForTest()
    }

    @Test
    fun backgroundPlayOffPausesOffScreenIncludingLockedPip() {
        val original = BackgroundPlay.on
        try {
            BackgroundPlay.set(false)
            assertTrue(BackgroundPlay.shouldPauseOffScreen(audioOnly = false))
            assertFalse(BackgroundPlay.shouldPauseOffScreen(audioOnly = true))
            BackgroundPlay.set(true)
            assertFalse(BackgroundPlay.shouldPauseOffScreen(audioOnly = false))
            assertFalse(BackgroundPlay.shouldPauseOffScreen(audioOnly = true))
        } finally {
            BackgroundPlay.set(original)
        }
    }
}
