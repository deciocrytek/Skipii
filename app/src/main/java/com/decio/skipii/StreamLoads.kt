package com.decio.skipii

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InterruptedIOException
import java.net.SocketTimeoutException

/**
 * A prefetch, the UI and the service can await one blocking extraction. Cancelling a waiter
 * releases it immediately. Only the current request can publish, even if an old HTTP call
 * finishes after invalidation. The lock never covers network I/O.
 */
internal class StreamLoads<T : Any>(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val max: Int = 48,
) {
    /** The [max] used last: a video's links run to a megabyte of text, and a long session kept hundreds. */
    private val entries = object : LinkedHashMap<String, T>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>) = size > max
    }
    private val pending = mutableMapOf<String, CompletableDeferred<T>>()

    @Synchronized fun get(id: String) = entries[id]
    @Synchronized fun loading(id: String) = id in pending
    @Synchronized fun keepIfAbsent(id: String, entry: T) {
        if (id !in pending && id !in entries) entries[id] = entry
    }

    @Synchronized fun invalidate(id: String) {
        entries.remove(id)
        pending.remove(id)?.completeExceptionally(InterruptedIOException("Stream lookup invalidated"))
    }

    @Synchronized fun clear() {
        entries.clear()
        val old = pending.values.toList()
        pending.clear()
        old.forEach { it.completeExceptionally(InterruptedIOException("Network changed")) }
    }

    suspend fun load(id: String, usable: (T) -> Boolean, fetch: () -> T): T {
        val request = synchronized(this) {
            entries[id]?.takeIf(usable)?.let { return it }
            entries.remove(id)
            pending[id] ?: CompletableDeferred<T>().also { result ->
                pending[id] = result
                scope.launch {
                    val answer = runCatching(fetch)
                    synchronized(this@StreamLoads) {
                        if (pending[id] !== result) return@launch
                        pending.remove(id)
                        answer.onSuccess { entries[id] = it }
                        answer.fold(result::complete, result::completeExceptionally)
                    }
                }
            }
        }
        return request.await()
    }
}

/** Limit wall time across all client calls, retries and delays. Parent cancellation still propagates. */
internal suspend fun <T : Any> withStreamDeadline(limitMs: Long, load: suspend () -> T): T =
    withTimeoutOrNull(limitMs) { load() } ?: throw SocketTimeoutException("Stream lookup timed out")
