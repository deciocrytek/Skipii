package com.decio.skipii

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bug digest of 2026-12-21 (docs/bug-digest-2026-12-21-fixes.md). */
class BugDigest1221Test {
    private val any: (Int, Int) -> Boolean = { _, _ -> true }

    /** The rungs of a real HLS playlist (4G5ScpHkuLA's shape): the same sizes in H.264 and VP9, 4K in VP9 only. */
    private val rungs = listOf(
        HlsChoice.Variant(360, 30, true), HlsChoice.Variant(144, 30, true), HlsChoice.Variant(720, 60, true),
        HlsChoice.Variant(1080, 60, true), HlsChoice.Variant(360, 30, false), HlsChoice.Variant(1080, 60, false),
        HlsChoice.Variant(2160, 60, false),
    )

    @Test fun `Auto keeps one codec up to 1080p`() =
        assertEquals(listOf(0, 1, 2, 3), HlsChoice.variants(rungs, null, any))

    @Test fun `a picked quality plays alone, 4K in the codec that has it, the nearest below when missing`() {
        assertEquals(listOf(2), HlsChoice.variants(rungs, 720, any))
        assertEquals(listOf(6), HlsChoice.variants(rungs, 2160, any))
        assertEquals(listOf(3), HlsChoice.variants(rungs, 1440, any))
        assertEquals(listOf(1), HlsChoice.variants(rungs, 100, any))
    }

    @Test fun `what the decoder refused stays out`() {
        val no1080 = { side: Int, _: Int -> side < 1080 }
        assertEquals(listOf(0, 1, 2), HlsChoice.variants(rungs, null, no1080))
        assertEquals(listOf(1), HlsChoice.variants(rungs, 1080, { _, _ -> false }))
    }

    private val languages = listOf("ar", "es-us", "es-us", "en-us")
    private val names = listOf("العربية - dubbed", "Español - dubbed", "Español - dubbed-auto", "American English - original")

    @Test fun `the original language plays unless a dub was picked`() {
        assertEquals(listOf(3), HlsChoice.audio(languages, names, null))
        assertEquals(listOf(3), HlsChoice.audio(languages, names, "en-US.4"))
        assertEquals(listOf(1), HlsChoice.audio(languages, names, "es-US.3"))
        assertEquals(listOf(2), HlsChoice.audio(languages, names, "es-US.10"))
        assertEquals("a dub HLS doesn't have", listOf(3), HlsChoice.audio(languages, names, "ja.3"))
    }

    @Test fun `a video with one sound keeps it`() =
        assertEquals(listOf(0), HlsChoice.audio(listOf(null), listOf("Default"), null))

    /** 2160p at 25 Mbps: three minutes behind used to be held whatever it weighed (~560 MB of a 512 MB heap). */
    @Test fun `the back buffer gives way before the heap is full`() {
        val budget = 230L * 1024 * 1024
        val bytesPerSec = 25_000_000L / 8
        val trim = BackBufferTrim(budget, 180_000_000L)
        var keptSec = 180.0
        var peak = 0L
        for (second in 1..600) {
            repeat(4) {
                val held = (minOf(second.toDouble(), keptSec) * bytesPerSec).toLong() + 15 * bytesPerSec
                peak = maxOf(peak, held)
                keptSec = trim.keepUs(held) / 1e6
            }
        }
        assertTrue("peak ${peak / 1024 / 1024} MB", peak < budget * 12 / 10)
        assertTrue("still rewinds from memory: $keptSec s", keptSec > 20)
    }

    @Test fun `at 1080p three minutes stay`() {
        val trim = BackBufferTrim(230L * 1024 * 1024, 180_000_000L)
        // Loading ahead fills the budget and overshoots it by a piece: that alone must not eat the back buffer.
        repeat(1_000) { trim.keepUs(236L * 1024 * 1024) }
        assertEquals(180_000_000L, trim.keepUs(236L * 1024 * 1024))
    }

    @Test fun `links are kept for the last few videos only`() = runBlocking {
        val loads = StreamLoads<String>(max = 3)
        for (id in listOf("a", "b", "c")) loads.load(id, { true }) { id }
        loads.get("a") // in use
        loads.load("d", { true }) { "d" }
        assertNotNull(loads.get("a"))
        assertNull(loads.get("b"))
        assertNotNull(loads.get("d"))
    }
}
