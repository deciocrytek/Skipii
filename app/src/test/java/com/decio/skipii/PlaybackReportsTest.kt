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
    @Test fun overlappingBotChecksCancelIndependentlyEvenOnReopen() = runBlocking {
        fun waiting(id: String) = launch(start = CoroutineStart.UNDISPATCHED) {
            BotCheck.retrying(id, longArrayOf(60_000)) { throw SignInConfirmNotBotException("confirmation") }
        }
        val first = waiting("a")
        val second = waiting("a")
        val third = waiting("b")
        first.cancelAndJoin()
        assertEquals(setOf("a", "b"), BotCheck.waiting.value)
        second.cancelAndJoin()
        assertEquals(setOf("b"), BotCheck.waiting.value)
        third.cancelAndJoin()
        assertTrue(BotCheck.waiting.value.isEmpty())
    }

    @Test fun networkLossDuringBotCheckDoesNotKeepOldError() = runBlocking {
        var calls = 0
        val failure = runCatching {
            BotCheck.retrying("a", longArrayOf(1, 1)) {
                if (++calls == 1) throw SignInConfirmNotBotException("confirmation")
                throw UnknownHostException("offline")
            }
        }.exceptionOrNull()!!
        assertEquals(2, calls)
        assertEquals(PlaybackFailure.Offline, playbackFailure(failure))
        assertTrue(BotCheck.waiting.value.isEmpty())
    }

    @Test fun repeatedChallengeEndsAfterBoundedAttempts() = runBlocking {
        var calls = 0
        val failure = runCatching {
            BotCheck.retrying("a", longArrayOf(1, 1)) {
                calls++
                throw SignInConfirmNotBotException("confirmation")
            }
        }.exceptionOrNull()!!
        assertEquals(3, calls)
        assertEquals(PlaybackFailure.Bot, playbackFailure(failure))
        assertTrue(BotCheck.waiting.value.isEmpty())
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
