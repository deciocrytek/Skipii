package com.decio.skipii

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The history kept on the phone, Library's while signed out (GitHub #115). */
class PhoneHistoryTest {
    private fun video(id: String, channelUrl: String? = null) = VideoItem(
        id = id, title = "Video \"$id\"", channel = "Channel $id", channelUrl = channelUrl, thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        avatar = null, durationSec = 61, views = -1, uploaded = null,
    )

    @Before @After fun empty() { RecentVideos.items.clear() }

    @Test fun keptAsWritten() {
        val list = listOf(video("a", "https://www.youtube.com/channel/UCa"), video("b"))
        assertEquals(list, RecentVideos.read(RecentVideos.write(list)))
    }

    /** What the widget's list was saved as before 0.6.33: no channel address or picture. */
    @Test fun readsTheOldList() {
        val old = RecentVideos.read("""[{"id":"x","title":"T","channel":"C","thumbnail":"https://t","durationSec":5}]""").single()
        assertEquals("x", old.id)
        assertNull(old.channelUrl)
        assertNull(old.avatar)
    }

    @Test fun removeAndUndo() {
        RecentVideos.items += listOf(video("a"), video("b"), video("c"))
        val at = RecentVideos.remove("b")
        assertEquals(listOf("a", "c"), RecentVideos.items.map { it.id })
        RecentVideos.putBack(at, video("b"))
        assertEquals(listOf("a", "b", "c"), RecentVideos.items.map { it.id })
        assertEquals(-1, RecentVideos.remove("zz"))
        RecentVideos.putBack(0, video("c")) // watched again meanwhile: not twice
        assertEquals(listOf("a", "b", "c"), RecentVideos.items.map { it.id })
    }

    /** Undo of Clear all keeps what was watched since on top. */
    @Test fun clearAndUndo() {
        RecentVideos.items += listOf(video("a"), video("b"))
        val gone = RecentVideos.clear()
        assertEquals(0, RecentVideos.items.size)
        RecentVideos.items += video("b")
        RecentVideos.restore(gone)
        assertEquals(listOf("b", "a"), RecentVideos.items.map { it.id })
    }
}
