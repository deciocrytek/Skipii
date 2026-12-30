package com.decio.skipii

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * Read-only Home feed IPC provider for Launchii's minus-one page (authority: `com.skipii.homefeed`).
 *
 * Keeps Skipii's Google sign-in cookies, NewPipeExtractor, InnerTube and feed filters strictly
 * inside Skipii while letting Launchii render a native Home feed on the left page and deep-link
 * taps straight into Skipii's player. Never exposes session cookies or credentials.
 */
class HomeFeedProvider : ContentProvider() {

    companion object {
        const val AUTHORITY = "com.skipii.homefeed"
        const val METHOD_STATUS = "status"
        const val METHOD_HOME = "home"

        private const val FRESH_MIN_COUNT = 6
        private const val FRESH_MAX_PAGES = 2
    }

    /** Video IDs already sent to the launcher in this process (for fresh refreshes, like [FeedState]). */
    private val shownIds = HashSet<String>()
    private val shownLock = Any()

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        // ContentProviders are published before Application.onCreate() runs: wait for People/Account/stores to finish init.
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            runCatching { SkipiiApplication.ready.await(5, java.util.concurrent.TimeUnit.SECONDS) }
        }
        return when (method) {
            METHOD_STATUS -> statusBundle()
            METHOD_HOME -> loadHomeBundle(extras)
            else -> Bundle().apply {
                putBoolean("ok", false)
                putString("error", "Unknown method: $method")
            }
        }
    }

    private fun statusBundle(): Bundle = Bundle().apply {
        val signedIn = Account.signedIn
        val profile = Account.profile
        putBoolean("ok", true)
        putBoolean("signedIn", signedIn)
        putBoolean("guest", People.isGuest)
        putString("accountName", profile?.name)
        putString("accountHandle", profile?.handle)
        putString("accountAvatar", profile?.avatar)
        putString("version", BuildConfig.VERSION_NAME)
        putInt("versionCode", BuildConfig.VERSION_CODE)
    }

    private fun loadHomeBundle(extras: Bundle?): Bundle {
        val next = extras?.getString("next")?.takeIf { it.isNotBlank() }
        val chipToken = extras?.getString("chipToken")?.takeIf { it.isNotBlank() }
        val fresh = extras?.getBoolean("fresh", false) == true
        val allowTop = extras?.getBoolean("allowTop", false) == true

        val signedIn = Account.signedIn
        val guest = People.isGuest
        if (!signedIn && !guest && !allowTop) {
            return Bundle().apply {
                putBoolean("ok", true)
                putBoolean("signedIn", false)
                putBoolean("guest", false)
                putString("version", BuildConfig.VERSION_NAME)
            }
        }

        return try {
            val result = runBlocking(Dispatchers.IO) {
                if (signedIn) {
                    loadSignedInHome(next = next, chipToken = chipToken, fresh = fresh)
                } else {
                    val page = TopVideos.load()
                    HomeResult(
                        videos = FeedFilters.apply(page.videos),
                        chips = emptyList(),
                        next = null,
                    )
                }
            }
            val profile = Account.profile
            Bundle().apply {
                putBoolean("ok", true)
                putBoolean("signedIn", signedIn)
                putBoolean("guest", !signedIn)
                putString("accountName", profile?.name)
                putString("accountHandle", profile?.handle)
                putString("accountAvatar", profile?.avatar)
                putString("version", BuildConfig.VERSION_NAME)
                putString("next", result.next)
                putString("videosJson", encodeVideos(result.videos))
                if (result.chips.isNotEmpty()) {
                    putString("chipsJson", encodeChips(result.chips))
                }
            }
        } catch (e: Exception) {
            AppLog.w("Skipii", "home feed provider failed (${e.javaClass.simpleName}: ${e.message})")
            Bundle().apply {
                putBoolean("ok", false)
                putBoolean("signedIn", signedIn)
                putBoolean("guest", guest)
                putString("error", e.localizedMessage ?: e.message ?: "Couldn't load feed")
            }
        }
    }

    private data class HomeResult(
        val videos: List<VideoItem>,
        val chips: List<FeedChip>,
        val next: String?,
    )

    private suspend fun loadSignedInHome(next: String?, chipToken: String?, fresh: Boolean): HomeResult {
        val token = chipToken ?: next
        val first = InnerTube.home(token)
        var chips = first.chips
        var cursor = first.next

        // Plain home refresh: prefer unseen recommendations just like Skipii's in-app Home screen.
        if (fresh && token == null) {
            val prevShown = synchronized(shownLock) { HashSet(shownIds) }
            if (prevShown.isNotEmpty()) {
                val collected = ArrayList<VideoItem>()
                val seen = HashSet<String>()
                fun accept(list: List<VideoItem>) {
                    for (v in FeedFilters.apply(list)) {
                        if (v.id !in prevShown && seen.add(v.id)) collected += v
                    }
                }
                accept(first.videos)
                var extra = 0
                while (collected.size < FRESH_MIN_COUNT && cursor != null && extra < FRESH_MAX_PAGES) {
                    val more = InnerTube.home(cursor)
                    accept(more.videos)
                    cursor = more.next
                    extra++
                }
                if (collected.isNotEmpty()) {
                    synchronized(shownLock) {
                        if (shownIds.size > 400) shownIds.clear()
                        collected.forEach { shownIds += it.id }
                    }
                    return HomeResult(collected, chips, cursor)
                }
            }
        }

        val filtered = FeedFilters.apply(first.videos)
        if (token == null) {
            synchronized(shownLock) {
                if (shownIds.size > 400) shownIds.clear()
                filtered.forEach { shownIds += it.id }
            }
        }
        return HomeResult(filtered, chips, cursor)
    }

    private fun encodeVideos(videos: List<VideoItem>): String {
        val arr = JSONArray()
        for (v in videos) {
            val resume = runCatching { ResumeStore.progress(v.id) }.getOrNull()
                ?: if (v.resumeSec > 0L && v.durationSec > 0L) (v.resumeSec.toFloat() / v.durationSec).coerceIn(0f, 1f) else 0f
            arr.put(
                JSONObject()
                    .put("id", v.id)
                    .put("title", v.title)
                    .put("channel", v.channel)
                    .put("channelUrl", v.channelUrl ?: JSONObject.NULL)
                    .put("thumbnail", v.thumbnail ?: JSONObject.NULL)
                    .put("avatar", v.avatar ?: JSONObject.NULL)
                    .put("durationSec", v.durationSec)
                    .put("views", v.views)
                    .put("uploaded", v.uploaded ?: JSONObject.NULL)
                    .put("live", v.live)
                    .put("upcoming", v.upcoming)
                    .put("startsAt", v.startsAt)
                    .put("resumeRatio", resume.toDouble())
            )
        }
        return arr.toString()
    }

    private fun encodeChips(chips: List<FeedChip>): String {
        val arr = JSONArray()
        for (c in chips) {
            arr.put(
                JSONObject()
                    .put("title", c.title)
                    .put("token", c.token ?: JSONObject.NULL)
            )
        }
        return arr.toString()
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, sa: Array<out String>?, so: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, sa: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, sa: Array<out String>?): Int = 0
}
