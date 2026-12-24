package com.decio.skipii

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/** Don't start more subscription requests while the player is starving. Already running
 * requests finish normally. One shared limit also covers overlapping worker runs. */
internal object PlaybackPriority {
    val buffering = MutableStateFlow(false)
    val activeFeeds = AtomicInteger()
    private val permits = Semaphore(4)

    suspend fun <T> feed(load: suspend () -> T): T = permits.withPermit {
        buffering.first { !it }
        activeFeeds.incrementAndGet()
        try { load() } finally { activeFeeds.decrementAndGet() }
    }
}

/** Track playable progress, not unrelated bytes from queued items or an audio-only load.
 * The hard deadline also bounds a trickle that never produces enough to resume. */
internal class BufferProgress {
    private var started = 0L
    private var advanced = 0L
    private var buffered = 0L

    fun reset(now: Long, position: Long) {
        started = now
        advanced = now
        buffered = position
    }

    fun expired(now: Long, position: Long): Boolean {
        if (position > buffered) {
            buffered = position
            advanced = now
        }
        return now - advanced >= 30_000 || now - started >= 60_000
    }
}
