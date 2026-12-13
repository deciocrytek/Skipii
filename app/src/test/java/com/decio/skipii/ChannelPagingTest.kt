package com.decio.skipii

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ChannelPagingTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val uploads by lazy {
        val raw = javaClass.classLoader!!.getResource("channel_videos_sorts.json")!!.readText()
        InnerTube.parseFeed(JSONObject(raw)).videos
    }

    @Test fun paginatesPastDuplicatePagesAndRetriesFailedContinuationInOrder() {
        val calls = mutableListOf<String?>()
        var fail = true
        val feed = FeedState(scope) { token ->
            calls += token
            when (token) {
                null -> FeedPage(uploads.take(10), "a")
                "a" -> FeedPage(uploads.take(10), "b")
                "b" -> {
                    if (fail) throw IOException("YouTube temporarily unavailable")
                    FeedPage(uploads.subList(9, 20), "c")
                }
                "c" -> FeedPage(uploads.drop(19), null)
                else -> error("unexpected token")
            }
        }
        feed.ensureLoaded()
        feed.loadMore()
        assertEquals(10, feed.videos.size)
        assertEquals("b", feed.nextToken)
        assertFalse(feed.pausePaging)
        feed.loadMore()
        assertNotNull(feed.error)
        assertFalse(feed.loading)
        assertEquals("b", feed.nextToken)
        fail = false
        feed.retryPage()
        assertNull(feed.error)
        feed.loadMore()
        feed.loadMore()
        assertEquals(listOf(null, "a", "b", "b", "c"), calls)
        assertEquals(30, feed.videos.size)
        assertEquals(uploads, feed.videos)
        assertFalse(feed.hasMore)
    }

    @Test fun filteredPagesPauseAndContinuationCyclesStop() {
        var page = 0
        val feed = FeedState(scope) {
            page++
            FeedPage(emptyList(), if (page > 4) "1" else page.toString())
        }
        feed.ensureLoaded()
        repeat(3) { feed.loadMore() }
        assertTrue(feed.pausePaging)
        feed.loadMore()
        assertFalse(feed.hasMore)
    }

    @Test fun channelSwitchDuringPendingLoadKeepsNewChannelIndependent() = runBlocking {
        val page = CompletableDeferred<FeedPage>()
        val first = FeedState(scope) { if (it == null) FeedPage(uploads.take(10), "next") else page.await() }
        first.ensureLoaded()
        first.loadMore()
        assertTrue(first.loading)
        val second = FeedState(scope) { FeedPage(uploads.takeLast(5), null) }
        second.ensureLoaded()
        page.complete(FeedPage(uploads.drop(10), null))
        assertEquals(uploads, first.videos)
        assertEquals(uploads.takeLast(5), second.videos)
        assertFalse(second.hasMore)
    }
}
