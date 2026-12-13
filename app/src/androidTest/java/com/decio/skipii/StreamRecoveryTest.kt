package com.decio.skipii

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

/** Real Media3 range reads against an in-memory WAV. No upstream requests or account needed. */
@OptIn(UnstableApi::class)
class StreamRecoveryTest {
    @Test fun seekPastThreeMinutesRecoversAndStaysPaused() = exercise(denyReplacement = false)
    @Test fun secondRefusalStopsAfterOneReplacement() = exercise(denyReplacement = true)

    @Test fun playingVideoKeepsPlayingAfterRecovery() = exercise(denyReplacement = false, playing = true)

    private fun exercise(denyReplacement: Boolean, playing: Boolean = false) = runBlocking {
        val position = 217_000L
        val media = silence()
        val resolutions = AtomicInteger()
        val denied = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val offset = request.header("Range")?.substringAfter("bytes=")?.substringBefore('-')?.toInt() ?: 0
            val refuse = offset > 0 && (resolutions.get() == 0 || denyReplacement)
            if (refuse) denied.incrementAndGet()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (refuse) 403 else if (offset == 0) 200 else 206).message("fixture")
                .header("Content-Type", "audio/wav")
                .body((if (refuse) byteArrayOf() else media.copyOfRange(offset, media.size)).toResponseBody())
                .build()
        }.build()
        val factory = ProgressiveMediaSource.Factory(OkHttpDataSource.Factory(client))
            .setLoadErrorHandlingPolicy(MediaLoadPolicy)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(context).build()
            val recoverer = StreamRecoverer(player, factory) { resolutions.incrementAndGet() }
            try {
                player.addListener(recoverer)
                val item = MediaItem.Builder().setMediaId("local-range").setUri("https://fixture.invalid/audio.wav").build()
                player.setMediaSource(factory.createMediaSource(item))
                player.prepare()
                withTimeout(15_000) { while (player.playbackState != Player.STATE_READY) delay(20) }
                val selection = player.trackSelectionParameters
                player.playWhenReady = playing
                player.seekTo(position)
                withTimeout(15_000) {
                    while (resolutions.get() == 0 || if (denyReplacement) denied.get() < 2 || player.playerError == null
                        else player.playbackState != Player.STATE_READY) delay(20)
                }
                assertEquals(1, resolutions.get())
                assertEquals(if (denyReplacement) 2 else 1, denied.get())
                if (playing) assertTrue(player.currentPosition in position..position + 2000)
                else assertEquals(position, player.currentPosition)
                assertEquals(selection, player.trackSelectionParameters)
                assertEquals(playing, player.playWhenReady)
                assertEquals("local-range", player.currentMediaItem?.mediaId)
                assertNull(StreamRecovery.recovering)
                if (denyReplacement) assertEquals(PlaybackFailure.Refused, playbackFailure(player.playerError!!))
                else assertNull(player.playerError)
            } finally {
                recoverer.cancel()
                player.release()
            }
        }
    }

    private fun silence(): ByteArray {
        val bytes = 300 * 8000 * 2
        return ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(bytes + 36); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(8000); putInt(16000); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(bytes)
        }.array()
    }
}
