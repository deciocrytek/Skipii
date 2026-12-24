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

    @Test fun refusesAt56SecondsAndStopsAfterOneRefresh() = exercise(true, position = 56_000)
    @Test fun refreshAt59SecondsResumesFromTheSamePosition() = exercise(false, position = 59_000)

    @Test fun stalledPlaybackReleasesFeedsAndStopsItsLookup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(context).build()
            val diagnostics = PlaybackDiagnostics(player)
            val stopped = CompletableDeferred<Unit>()
            val item = MediaItem.Builder().setMediaId("stalled").setUri("https://fixture.invalid").build()
            try {
                player.addAnalyticsListener(diagnostics)
                player.setMediaSource(LinksLater(item, {
                    try { awaitCancellation() } finally { stopped.complete(Unit) }
                }, { error("no response") }))
                player.playWhenReady = true
                player.prepare()
                withTimeout(5_000) { while (!PlaybackPriority.buffering.value) delay(10) }
                val feed = async(start = CoroutineStart.UNDISPATCHED) { PlaybackPriority.feed { "resumed" } }
                assertFalse(feed.isCompleted)
                withTimeout(45_000) {
                    stopped.await()
                    assertEquals("resumed", feed.await())
                }
                assertEquals(Player.STATE_IDLE, player.playbackState)
                assertEquals(PlaybackFailure.Timeout, playbackFailure(StreamRecovery.failed!!.second))
            } finally {
                diagnostics.release()
                player.release()
                StreamRecovery.failed = null
            }
        }
    }

    @Test fun restoredConfirmationDoesNotStartASecondLookup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(context).build()
            val calls = AtomicInteger()
            val factory = ProgressiveMediaSource.Factory(OkHttpDataSource.Factory(OkHttpClient()))
            val recoverer = StreamRecoverer(player, factory) { calls.incrementAndGet() }
            try {
                player.addListener(recoverer)
                val item = MediaItem.Builder().setMediaId("restricted").setUri("https://fixture.invalid").build()
                player.setMediaSource(LinksLater(item, {
                    calls.incrementAndGet()
                    throw PlaybackFailure.Bot.confirmationError()
                }, factory::createMediaSource), 59_000L)
                player.prepare()
                withTimeout(5_000) { while (player.playerError == null) delay(20) }
                assertEquals(1, calls.get())
                assertEquals(PlaybackFailure.Bot, playbackFailure(StreamRecovery.failed!!.second))
                assertNull(StreamRecovery.recovering)
                assertEquals(1, player.mediaItemCount)
                assertEquals("restricted", player.currentMediaItem?.mediaId)
            } finally {
                recoverer.cancel()
                player.release()
            }
        }
    }

    @Test fun connectAndReadTimeoutAttemptsAreBoundedThenManualRetryPlays() = runBlocking {
        for (connect in listOf(true, false)) {
            val attempts = AtomicInteger()
            val media = silence()
            val limit = if (connect) 2 else 3
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                if (attempts.incrementAndGet() <= limit) throw java.net.SocketTimeoutException(
                    if (connect) "failed to connect after 5000ms" else "Read timed out")
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                    .message("fixture").header("Content-Type", "audio/wav").body(media.toResponseBody()).build()
            }.build()
            val factory = ProgressiveMediaSource.Factory(OkHttpDataSource.Factory(client))
                .setLoadErrorHandlingPolicy(MediaLoadPolicy)
            withContext(Dispatchers.Main) {
                val player = ExoPlayer.Builder(InstrumentationRegistry.getInstrumentation().targetContext).build()
                try {
                    player.setMediaSource(factory.createMediaSource(MediaItem.fromUri("https://fixture.invalid/audio.wav")))
                    player.prepare()
                    withTimeout(6_000) { while (player.playerError == null) delay(20) }
                    assertEquals(limit, attempts.get())
                    assertEquals(if (connect) PlaybackFailure.ConnectTimeout else PlaybackFailure.Timeout, playbackFailure(player.playerError!!))
                    player.prepare()
                    withTimeout(6_000) { while (player.playbackState != Player.STATE_READY) delay(20) }
                    assertNull(player.playerError)
                } finally {
                    player.release()
                }
            }
        }
    }

    private fun exercise(denyReplacement: Boolean, playing: Boolean = false, position: Long = 217_000L) = runBlocking {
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
        // A 1 MiB read already covers 65 seconds of this WAV. Keep the seek outside the
        // initial buffer so it always reaches the fake HTTP server, even on a fast emulator.
        val factory = ProgressiveMediaSource.Factory(OkHttpDataSource.Factory(client))
            .setContinueLoadingCheckIntervalBytes(16_000)
            .setLoadErrorHandlingPolicy(MediaLoadPolicy)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            val control = androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(2_000, 5_000, 1_000, 2_000).build()
            val player = ExoPlayer.Builder(context).setLoadControl(control).build()
            val recoverer = StreamRecoverer(player, factory) { resolutions.incrementAndGet() }
            try {
                player.addListener(recoverer)
                val item = MediaItem.Builder().setMediaId("local-range").setUri("https://fixture.invalid/audio.wav").build()
                player.setMediaSource(factory.createMediaSource(item))
                player.prepare()
                withTimeout(15_000) { while (player.playbackState != Player.STATE_READY) delay(20) }
                assertTrue("seek already buffered", player.bufferedPosition < position)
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
