package com.decio.skipii

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterPlaybackTest {
    private val chapters = listOf(Chapter(0, "Start"), Chapter(12_345, "Middle"), Chapter(34_567, ""))

    @Test fun chapterUsesTheNextBoundaryAndKeepsMillisecondPrecision() {
        assertEquals(ChapterRange("Middle", 12_345, 34_567), chapterRange(chapters, 1, 42_000, "Fallback"))
        assertEquals(ChapterRange("Fallback", 34_567, 42_000), chapterRange(chapters, 2, 42_000, "Fallback"))
        assertEquals(ChapterRange("Middle", 12_345, 29_000), chapterRange(chapters, 1, 29_000, "Fallback"))
    }

    @Test fun rejectsUnplayableChapters() {
        assertNull(chapterRange(chapters, 3, 42_000, "Fallback"))
        assertNull(chapterRange(chapters, 2, 0, "Fallback"))
        assertNull(chapterRange(chapters, 2, 22_000, "Fallback"))
        assertNull(ChapterRange.from("Chapter", 200, 200))
        assertNull(ChapterRange.from("Chapter", -1, 9))
        assertNull(ChapterRange.from(null, 0, 9))
    }

    @Test fun differentChaptersFromOneVideoSurviveReorderingAndCountOnlyTheirRuntime() {
        val full = VideoItem("id", "Movie", "", null, null, null, 42, 0, null)
        val a = full.copy(chapter = chapterRange(chapters, 0, 42_000, ""))
        val b = full.copy(chapter = chapterRange(chapters, 1, 42_000, ""))
        val reordered = reorderList(listOf(a, b, full), 1, 0)
        assertEquals(listOf(b, a, full), reordered)
        assertEquals(76L, queueTotalDurationSec(reordered!!))
    }
}
