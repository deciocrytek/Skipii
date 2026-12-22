package com.decio.skipii

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

/**
 * The app's own load control and back buffer in a real player, on a made-up ten-minute 6 Mbps sound played at 4×: the
 * 60 s it must hold ahead (15 s × 4) weigh 46 MB and the two minutes played 92 MB more, on a budget of 60 MB.
 */
@OptIn(UnstableApi::class)
class BackBufferTest {
    private val budget = 60L * 1024 * 1024

    @Test fun whatWasPlayedGivesWayToTheBudget() {
        val held = play(trimmed = true)
        assertTrue("held ${held / 1024 / 1024} MB of a 60 MB budget", held < budget * 13 / 10)
    }

    /** The same without the fix, so the test above means something. */
    @Test fun untrimmedItGrowsPastTheBudget() {
        val held = play(trimmed = false)
        assertTrue("held only ${held / 1024 / 1024} MB", held > budget * 2)
    }

    /** A queued video asks for its links once the player gets to it, and only then. */
    @Test fun aQueuedVideoLooksUpItsLinksWhenItComesUp() = runBlocking {
        val asked = AtomicInteger()
        val first = ProgressiveMediaSource.Factory(DataSource.Factory { Sound(seconds = 4) })
        val sources = ProgressiveMediaSource.Factory(DataSource.Factory { Sound(seconds = 90) })
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(InstrumentationRegistry.getInstrumentation().targetContext)
                .setLoadControl(MemoryBudgetLoadControl()).build()
            try {
                val later = (1..20).map { n -> LinksLater(item("queued$n"), { asked.incrementAndGet(); delay(300) }, sources::createMediaSource) }
                player.setMediaSources(listOf<MediaSource>(first.createMediaSource(item("now"))) + later)
                assertEquals(0, asked.get())
                player.prepare()
                player.play()
                withTimeout(30_000) { while (player.currentMediaItemIndex < 1 || !player.isPlaying) delay(20) }
                assertNull(player.playerError)
                assertEquals("queued1", player.currentMediaItem?.mediaId)
                delay(6_000) // long enough to load 90 s of silence whole and go on down the queue
                assertTrue("asked for ${asked.get()} of 20", asked.get() <= 2)
            } finally {
                player.release()
            }
        }
    }

    private fun play(trimmed: Boolean): Long = runBlocking {
        val plain = ProgressiveMediaSource.Factory(DataSource.Factory { Sound(seconds = 600) }).createMediaSource(item("sound"))
        val control = MemoryBudgetLoadControl(budget)
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(InstrumentationRegistry.getInstrumentation().targetContext).setLoadControl(control).build()
            try {
                player.setMediaSource(if (trimmed) TrimmedSource(plain, budget, MemoryBudgetLoadControl.BACK_BUFFER_MS * 1_000L) else plain)
                player.setPlaybackSpeed(4f)
                player.prepare()
                player.play()
                var peak = 0L
                withTimeout(120_000) {
                    while (player.currentPosition < 120_000) {
                        assertNull(player.playerError)
                        peak = maxOf(peak, control.held.toLong())
                        delay(50)
                    }
                }
                assertEquals("never starved", Player.STATE_READY, player.playbackState)
                peak
            } finally {
                player.release()
            }
        }
    }

    private fun item(id: String) = MediaItem.Builder().setMediaId(id).setUri("https://fixture.invalid/$id.wav").build()

    /** A silent stereo 16-bit 192 kHz WAV, made up as it's read. */
    private class Sound(seconds: Int) : BaseDataSource(false) {
        private val rate = 192_000
        private val size = seconds * rate * 4
        private val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(2)
            putInt(rate); putInt(rate * 4); putShort(4); putShort(16); put("data".toByteArray()); putInt(size)
        }.array()
        private var at = 0L
        private var uri: Uri? = null

        override fun open(dataSpec: DataSpec): Long {
            uri = dataSpec.uri
            at = dataSpec.position
            return if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else size + 44L - at
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (at >= size + 44L) return C.RESULT_END_OF_INPUT
            val n = minOf(length.toLong(), size + 44L - at).toInt()
            for (i in 0 until n) buffer[offset + i] = if (at + i < 44) header[(at + i).toInt()] else 0
            at += n
            return n
        }

        override fun getUri() = uri
        override fun close() { uri = null }
    }
}
