package com.decio.skipii

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * What was searched in Skipii, newest first. Stored locally per person, and when signed in with
 * Google synced with the account's YouTube search history (`www.youtube.com/complete/search`).
 * A repeat moves to the top; matching ignores case, the latest spelling wins.
 */
object SearchHistory {
    private const val KEY = "queries"
    private const val MAX = 50
    private const val SYNC_INTERVAL_MS = 30_000L
    private var prefs: SharedPreferences? = null
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var localEntries: List<String> = emptyList()
    private var remoteEntries: List<String> = emptyList()
    /** Lowercase query → YouTube delete path (`/complete/deleteitems?...`) for synced account entries. */
    private val deleteUrls = LinkedHashMap<String, String>()
    /** Queries removed this session so a concurrent sync doesn't bring them back. */
    private val removedLocally = HashSet<String>()
    private var lastSyncedAt = 0L
    private var lastSyncedJar: AccountJar? = null

    var entries by mutableStateOf<List<String>>(emptyList())
        private set

    fun init(context: Context) {
        prefs = People.prefs(context, "search")
        remoteEntries = emptyList()
        deleteUrls.clear()
        removedLocally.clear()
        lastSyncedAt = 0L
        lastSyncedJar = null
        val json = prefs?.getString(KEY, null)
        localEntries = if (json == null) emptyList() else runCatching {
            val array = JSONArray(json)
            List(array.length()) { array.getString(it) }
        }.getOrElse { emptyList() }
        recompute(localFirst = true)
    }

    /** Drops synced account entries (called on sign-out). */
    fun clearRemote() {
        remoteEntries = emptyList()
        deleteUrls.clear()
        removedLocally.clear()
        lastSyncedAt = 0L
        lastSyncedJar = null
        recompute(localFirst = true)
    }

    /** Pulls the signed-in account's recent YouTube search history and merges it with local history. */
    suspend fun sync(force: Boolean = false) {
        if (!Account.signedIn) return
        val jar = Account.jar
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && jar === lastSyncedJar && now - lastSyncedAt < SYNC_INTERVAL_MS) return
        // On its own scope: leaving the page cancelled the request, so the history never synced for quick visits.
        val result = syncScope.async {
            runCatching { InnerTube.searchSuggestions("", jar) }
                .onFailure { AppLog.w("Skipii", "search history sync failed: ${it.message}") }
                .getOrNull()?.also { answer -> withContext(Dispatchers.Main) { takeSynced(answer, jar) } }
        }
        result.await()
    }

    private fun takeSynced(result: InnerTube.SearchSuggestResult, jar: AccountJar) {
        if (Account.jar !== jar || !Account.signedIn) return
        lastSyncedAt = android.os.SystemClock.elapsedRealtime()
        lastSyncedJar = jar
        applyRemote(result.history, replace = true)
    }

    /** Records account search history entries seen during live autocomplete without dropping older synced entries. */
    internal fun learnRemote(items: List<InnerTube.RemoteSearchEntry>) {
        if (items.isEmpty()) return
        applyRemote(items, replace = false)
    }

    internal fun applyRemote(items: List<InnerTube.RemoteSearchEntry>, replace: Boolean) {
        val incoming = ArrayList<String>()
        for (item in items) {
            val q = item.query.trim()
            if (q.isEmpty()) continue
            val key = q.lowercase()
            if (key in removedLocally) continue
            item.deleteUrl?.let { deleteUrls[key] = it }
            incoming += q
        }
        remoteEntries = if (replace) incoming else mergeLists(incoming, remoteEntries)
        recompute(localFirst = !replace)
    }

    fun add(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        removedLocally.remove(q.lowercase())
        saveLocal(listOf(q) + localEntries.filterNot { it.equals(q, ignoreCase = true) })
        if (remoteEntries.isNotEmpty()) {
            remoteEntries = listOf(q) + remoteEntries.filterNot { it.equals(q, ignoreCase = true) }
        }
        recompute(localFirst = true)
    }

    fun remove(query: String) {
        val key = query.trim().lowercase()
        removedLocally += key
        saveLocal(localEntries.filterNot { it.equals(query, ignoreCase = true) })
        remoteEntries = remoteEntries.filterNot { it.equals(query, ignoreCase = true) }
        val url = deleteUrls.remove(key)
        recompute(localFirst = true)
        if (url != null && Account.signedIn) {
            val jar = Account.jar
            syncScope.launch {
                runCatching { InnerTube.deleteSearchHistoryItem(url, jar) }
                    .onFailure { AppLog.w("Skipii", "search history delete failed: ${it.message}") }
            }
        }
    }

    fun clear() {
        val urlsToDelete = deleteUrls.values.toList()
        entries.forEach { removedLocally += it.lowercase() }
        saveLocal(emptyList())
        remoteEntries = emptyList()
        deleteUrls.clear()
        recompute(localFirst = true)
        if (urlsToDelete.isNotEmpty() && Account.signedIn) {
            val jar = Account.jar
            syncScope.launch {
                urlsToDelete.forEach { url ->
                    runCatching { InnerTube.deleteSearchHistoryItem(url, jar) }
                }
            }
        }
    }

    /** Entries containing [query] (all of them for a blank query). */
    fun matching(query: String): List<String> {
        val q = query.trim()
        return if (q.isEmpty()) entries else entries.filter { it.contains(q, ignoreCase = true) }
    }

    private fun saveLocal(list: List<String>) {
        localEntries = list.take(MAX)
        prefs?.edit()?.putString(KEY, JSONArray(localEntries).toString())?.apply()
    }

    private fun recompute(localFirst: Boolean) {
        entries = if (localFirst) mergeLists(localEntries, remoteEntries) else mergeLists(remoteEntries, localEntries)
    }

    private fun mergeLists(primary: List<String>, secondary: List<String>): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>(MAX)
        for (q in primary) {
            if (out.size >= MAX) break
            if (seen.add(q.lowercase())) out += q
        }
        for (q in secondary) {
            if (out.size >= MAX) break
            if (seen.add(q.lowercase())) out += q
        }
        return out
    }

    internal fun resetForTest() {
        prefs = null
        localEntries = emptyList()
        remoteEntries = emptyList()
        deleteUrls.clear()
        removedLocally.clear()
        lastSyncedAt = 0L
        lastSyncedJar = null
        entries = emptyList()
    }
}
