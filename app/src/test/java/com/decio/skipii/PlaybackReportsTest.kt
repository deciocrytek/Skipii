package com.decio.skipii

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PlaybackReportsTest {
    @Test fun confirmationStopsBothPlayerEndpointsAndSurvivesWrappedRestore() {
        val status = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Confirm you are not a bot"}}"""
        for (reel in listOf(false, true)) {
            val path = if (reel) "reel/reel_item_watch" else "player"
            val body = if (reel) """{"playerResponse":$status}""" else status
            Net.trackExtraction {
                val failure = runCatching {
                    PlayerFallback.substitute("https://youtubei.googleapis.com/youtubei/v1/$path", null, body)
                }.exceptionOrNull()!!
                assertTrue(failure is SignInConfirmNotBotException)
                Net.noteExtractionFailure(SocketTimeoutException())
                assertSame(failure, Net.confirmationFailure())
                assertEquals(PlaybackFailure.Bot, playbackFailure(MissingLinks(failure)))
            }
        }
    }

    @Test fun onlyExplicitRetryOrExpiryReopensARestrictedItem() {
        var time = 0L
        val gate = ConfirmationGate { time }
        for (reason in listOf(PlaybackFailure.Bot, PlaybackFailure.Login)) {
            var calls = 0
            repeat(3) {
                val failure = runCatching {
                    gate.check("restricted") { calls++; throw reason.confirmationError() }
                }.exceptionOrNull()!!
                assertEquals(reason, playbackFailure(failure))
                assertFalse(reason.reconnect)
                assertTrue(reason.external)
            }
            assertEquals(1, calls)
            assertTrue(gate.coolingDown())
            assertEquals("ok", gate.check("another") { "ok" })
            gate.clear("restricted")
            assertEquals("retry", gate.check("restricted") { "retry" })
            runCatching { gate.check("restricted") { throw reason.confirmationError() } }
            time += 60_000
            assertEquals("available", gate.check("restricted") { "available" })
        }
    }

    @Test fun timeoutAndProgressAreIndependentOfHttpAndConfirmation() {
        assertEquals(PlaybackFailure.ConnectTimeout, playbackFailure(MissingLinks(SocketTimeoutException("failed to connect after 5000ms"))))
        assertEquals(PlaybackFailure.Timeout, playbackFailure(SocketTimeoutException("Read timed out")))
        val stall = BufferProgress()
        stall.reset(0, 118_000)
        assertFalse(stall.expired(20_000, 118_547))
        assertFalse(stall.expired(40_000, 118_547))
        assertTrue(stall.expired(50_000, 118_547))
        stall.reset(70_000, 0)
        assertFalse(stall.expired(90_000, 1))
        assertTrue(stall.expired(130_000, 2))
    }

    @Test fun backgroundFeedsYieldAndResumeWithinTheirSharedLimit() = runBlocking {
        val finish = CompletableDeferred<Unit>()
        PlaybackPriority.buffering.value = true
        val jobs = (1..8).map { launch(start = CoroutineStart.UNDISPATCHED) { PlaybackPriority.feed { finish.await() } } }
        try {
            assertEquals(0, PlaybackPriority.activeFeeds.get())
            jobs.first().cancelAndJoin()
            PlaybackPriority.buffering.value = false
            withTimeout(2000) { while (PlaybackPriority.activeFeeds.get() < 4) yield() }
            assertEquals(4, PlaybackPriority.activeFeeds.get())
        } finally {
            PlaybackPriority.buffering.value = false
            finish.complete(Unit)
            jobs.joinAll()
        }
        assertEquals(0, PlaybackPriority.activeFeeds.get())
    }

    @Test fun aStalledPinnedPlaylistCanAdaptDownButNeverAboveTheSelection() {
        val ladder = listOf(144, 360, 720, 1080).map { HlsChoice.Variant(it, 30, true) }
        assertEquals(listOf(0, 1, 2), HlsChoice.variants(ladder, 720, { _, _ -> true }, adapt = true))
    }

    @Test fun noStreamsDenialsAndTransportFailuresHaveSeparateActions() {
        val empty = StreamInfo.StreamExtractException::class.java.getDeclaredConstructor(String::class.java)
            .apply { isAccessible = true }.newInstance("Could not get any stream")
        assertEquals(PlaybackFailure.NoStream, playbackFailure(empty))
        assertEquals(PlaybackFailure.Unsupported, playbackFailure(NoPlayableStream(true)))
        assertEquals(PlaybackFailure.Age, playbackFailure(RuntimeException(AgeRestrictedContentException("age"))))
        assertFalse(PlaybackFailure.Age.reconnect)
        assertTrue(PlaybackFailure.Age.external)
        assertEquals(PlaybackFailure.Login, playbackFailure(ContentNotAvailableException("LOGIN_REQUIRED")))
        assertEquals(PlaybackFailure.SignedOut, playbackFailure(YouTubeRefusedException(401)))
        assertEquals(PlaybackFailure.Offline, playbackFailure(RuntimeException(UnknownHostException())))
        assertEquals(PlaybackFailure.Timeout, playbackFailure(RuntimeException(SocketTimeoutException())))
        assertEquals(PlaybackFailure.Service, playbackFailure(playerResponseFailure(503, "<html>")!!))
        assertEquals(PlaybackFailure.Refused, playbackFailure(playerResponseFailure(403, "")!!))
        assertEquals(PlaybackFailure.InvalidResponse, playbackFailure(playerResponseFailure(200, "  <html>")!!))
        assertNull(playerResponseFailure(200, "{}"))
        assertFalse(acceptsMediaType("Text/HTML; charset=UTF-8"))
        assertTrue(acceptsMediaType("application/dash+xml"))
        assertTrue(acceptsMediaType("video/mp4"))
        assertTrue(acceptsMediaType("application/vnd.apple.mpegurl"))
    }

    @Test fun swallowedTransportFailuresAreScopedToTheExtraction() {
        val timeout = SocketTimeoutException()
        Net.trackExtraction {
            Net.noteExtractionFailure(timeout)
            assertSame(timeout, Net.extractionFailure())
        }
        Net.trackExtraction { assertNull(Net.extractionFailure()) }
    }

    @Test fun stalledLookupHasADeadlineEvenWhenSharedWorkerIsBlocked() = runBlocking {
        val release = CountDownLatch(1)
        val loads = StreamLoads<String>()
        try {
            val error = runCatching {
                withStreamDeadline(100) {
                    loads.load("item", { true }) { release.await(5, TimeUnit.SECONDS); "late" }
                }
            }.exceptionOrNull()
            assertTrue(error is SocketTimeoutException)
            assertEquals(1L, release.count)
        } finally {
            release.countDown()
        }
    }

    @Test fun oldNetworkCannotRefillTheCacheOrOverwriteMobileResult() = runBlocking {
        val workers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val loads = StreamLoads<String>(workers)
        val release = CountDownLatch(1)
        val started = CompletableDeferred<Unit>()
        val wifi = async {
            runCatching { loads.load("video", { true }) {
                started.complete(Unit)
                release.await(5, TimeUnit.SECONDS)
                "wifi"
            } }
        }
        started.await()
        loads.clear()
        assertTrue(wifi.await().exceptionOrNull() is InterruptedIOException)
        assertEquals("mobile", loads.load("video", { true }) { "mobile" })
        release.countDown()
        workers.coroutineContext.job.children.toList().joinAll()
        assertEquals("mobile", loads.get("video"))
        workers.cancel()
    }

    @Test fun cancelledWaiterDoesNotCancelPlaybackOrPublishToNewVideo() = runBlocking {
        val loads = StreamLoads<String>()
        val release = CountDownLatch(1)
        val started = CompletableDeferred<Unit>()
        var screen = ""
        val first = launch {
            screen = loads.load("a", { true }) {
                started.complete(Unit)
                release.await(5, TimeUnit.SECONDS)
                "a"
            }
        }
        started.await()
        val other = async(start = CoroutineStart.UNDISPATCHED) { loads.load("a", { true }) { error("duplicate") } }
        first.cancelAndJoin()
        screen = loads.load("b", { true }) { "b" }
        release.countDown()
        assertEquals("a", other.await())
        assertEquals("b", screen)
    }

    @Test fun recoveryBudgetDependsOnProgressAndResetsOnReopen() {
        val budget = RecoveryBudget()
        for (position in listOf(50_000L, 59_000L, 139_000L, 217_000L)) {
            budget.reset()
            assertTrue(budget.tryAgain("video", position, false, 0))
            assertFalse(budget.tryAgain("video", position, false, 60_000))
            assertTrue(budget.tryAgain("video", position + 30_000, false, 90_000))
        }
    }
}
