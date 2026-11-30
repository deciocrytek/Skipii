package com.decio.skipii

import org.junit.Assert.assertEquals
import org.junit.Test

class TopVideosTest {
    private fun v(id: String) = VideoItem(id, id, "c", null, null, null, 100, 1, null)

    @Test fun dealsInTurnAndDropsRepeats() {
        val music = listOf(v("m1"), v("m2"), v("m3"))
        val sports = listOf(v("s1"), v("m1"))
        val news = emptyList<VideoItem>()
        val gaming = listOf(v("g1"))
        assertEquals(listOf("m1", "s1", "g1", "m2", "m3"), TopVideos.deal(listOf(music, sports, news, gaming)).map { it.id })
    }
}
