package com.decio.skipii

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import kotlin.random.Random

@Immutable
data class Profile(val name: String, val handle: String?, val avatar: String?)

/**
 * One YouTube channel a Google sign-in can act as (the account switcher's list, [InnerTube.accountChannels]): the
 * Google account's own channel ([pageId] null) and every brand channel it manages ([pageId] = the channel's page
 * id, sent as X-Goog-PageId). [authUser] is the Google account's slot in the session (0 for Skipii's sign-ins);
 * [googleAccount] its address, when YouTube gave one; [selected] the one the answer was for.
 */
@Immutable
data class YouTubeChannel(
    val name: String,
    val handle: String?,
    val photo: String?,
    val pageId: String?,
    val authUser: Int = 0,
    val selected: Boolean = false,
    val googleAccount: String? = null,
) {
    /** The same channel, whatever else changed (a new photo, the selection). */
    fun sameAs(other: YouTubeChannel) = pageId == other.pageId && authUser == other.authUser
}

@Immutable
data class PlaylistRef(val id: String, val title: String, val thumbnail: String?, val subtitle: String?)

/** A playlist a video can be saved to, and whether it's in it ([contains] null: not known). */
@Immutable
data class PlaylistChoice(val id: String, val title: String, val contains: Boolean?, val privacy: String?)

@Immutable
data class ChannelRef(val id: String, val name: String, val avatar: String?)

/**
 * One page of a feed plus the token for the next page, if any. [chips]: the category chips
 * YouTube put over the feed (Home's first page only; empty everywhere else).
 */
@Immutable
data class FeedPage(
    val videos: List<VideoItem>,
    val next: String?,
    val chips: List<FeedChip> = emptyList(),
    /** Shorts the page carried (Subscriptions only, for "Shorts from subscriptions", #96); feeds otherwise leave them out. */
    val shorts: List<VideoItem> = emptyList(),
)

/**
 * One of Home's category chips ("All", "Music", "Gaming", "Recently uploaded"…), titled as
 * YouTube sent it. [token] is the continuation that loads the chip's own feed; null for the
 * chip that stands for the plain feed ("All", the one selected on the first page).
 */
@Immutable
data class FeedChip(val title: String, val token: String?)

/** A page of playlists (a channel's Playlists tab) and the token for the next one. */
@Immutable
data class PlaylistPage(val playlists: List<PlaylistRef>, val next: String?)

/**
 * The channel page's tabs Skipii shows (GitHub #53), by YouTube's English titles. Posts, Store,
 * Playables, Live and the rest hold nothing Skipii plays.
 */
enum class ChannelTab(val title: String) { Home("Home"), Videos("Videos"), Shorts("Shorts"), Playlists("Playlists") }

/** Where a channel shelf's "See all" goes: one of the channel's tabs, or a playlist page. */
sealed interface ShelfLink {
    data class Tab(val tab: ChannelTab) : ShelfLink
    data class Playlist(val ref: PlaylistRef) : ShelfLink
}

/**
 * One row of a channel's Home tab, as the creator arranged it ("Videos", "Popular videos", a
 * playlist's row, "Shorts", "Featured channels"). Usually one kind of item per shelf.
 */
@Immutable
data class ChannelShelf(
    val title: String,
    val videos: List<VideoItem> = emptyList(),
    val shorts: List<VideoItem> = emptyList(),
    val playlists: List<PlaylistRef> = emptyList(),
    val channels: List<ChannelRef> = emptyList(),
    val link: ShelfLink? = null,
)

/**
 * A channel page's Home tab: which tabs the channel has (each with its browse params), the
 * featured video and the shelves. [subscribed] only signed in (null otherwise or not shown).
 */
@Immutable
data class ChannelHome(
    val tabs: Map<ChannelTab, String>,
    val featured: VideoItem?,
    val shelves: List<ChannelShelf>,
    val subscribed: Boolean? = null,
)

enum class LikeStatus { Like, Dislike, None }

@Immutable
data class VideoAccountState(val like: LikeStatus, val subscribed: Boolean?, val channelId: String?, val bell: Boolean? = null)

/** One channel of the account's subscriptions list, with its bell (true = "All"; null = not given). */
data class SubscribedChannel(val ref: ChannelRef, val bell: Boolean?)

class NotSignedInException : IOException("Not signed in")

/**
 * YouTube answered a signed-in request with an error status. [message] stays English (it's logged, and
 * Feeds shows messages that start with "YouTube"); [getLocalizedMessage] is the same in the app's language.
 */
class YouTubeRefusedException(val code: Int) : IOException(
    if (code == 401 || code == 403) "YouTube rejected the session ($code). Try signing in again." else "YouTube returned $code",
) {
    override fun getLocalizedMessage(): String =
        if (code == 401 || code == 403) str(R.string.app_error_session_rejected, code.toString())
        else str(R.string.app_error_youtube_returned, code.toString())
}

/**
 * The signed-in Google session (user chose full sync, 2026-10-04).
 *
 * Sign-in happens on Google's own page in a WebView; afterwards only the youtube.com
 * cookies are kept, encrypted with a Keystore key ([SecureStore]). Requests are authorized
 * the way youtube.com itself does it (SAPISIDHASH). Cookies YouTube rotates in responses
 * are merged back in so the session stays alive.
 */
object Account {
    var profile by mutableStateOf<Profile?>(null)
        private set
    val signedIn get() = profile != null

    /**
     * The active person's session (People.kt). A request keeps the jar it started with ([InnerTube.post], the
     * watch pings), so one still on its way when people switch answers to, and merges rotated cookies into, the
     * person it was sent for, never the next one's account.
     */
    @Volatile
    var jar = AccountJar(null)
        private set

    fun init(context: Context) {
        // Also run on a switch between people: everything here is the new person's.
        val s = SecureStore(context, People.fileFor(People.activeId, "account"))
        val j = AccountJar(s)
        jar = j
        val name = s.get(KEY_NAME)
        profile = if (name != null && j.has("SAPISID")) Profile(name, s.get(KEY_HANDLE), s.get(KEY_AVATAR)) else null
        googleAccount = if (profile != null) s.get(KEY_GOOGLE) else null
        People.noteAccount(profile)
    }

    /** The Google account behind the session (its address, else null), so the people on it can be told apart. */
    var googleAccount by mutableStateOf<String?>(null)
        private set

    /** True once the WebView's cookies prove a completed YouTube sign-in. */
    fun looksSignedIn(cookieHeader: String?): Boolean {
        val names = cookieHeader.orEmpty().split(';').map { it.substringBefore('=').trim() }.toSet()
        return "SAPISID" in names && "LOGIN_INFO" in names
    }

    /**
     * Takes over the WebView session: stores the cookies, then loads the account's name. Returns the channels the
     * Google account can act as (empty if YouTube didn't say): with more than one, the sign-in page asks which.
     */
    suspend fun completeSignIn(cookieHeader: String): List<YouTubeChannel> = withContext(Dispatchers.IO) {
        val j = jar
        j.replace(cookieHeader)
        j.refreshClientConfig()
        val channels = runCatching { InnerTube.accountChannels(j) }
            .onFailure { AppLog.w("Skipii", "account: channel list failed: ${it.message}") }
            .getOrDefault(emptyList())
        // Whichever channel YouTube answered for is written down, so the session never drifts to another one.
        channels.firstOrNull { it.selected }?.let { j.useIdentity(it.pageId, it.authUser) }
        val menu = InnerTube.post("account/account_menu", JSONObject(), jar = j)
        var found: Profile? = null
        // A fallback name is stored with the session, so it stays in the language of the sign-in.
        val fallbackName = str(R.string.app_account_fallback_name)
        menu.walk { key, obj ->
            if (key == "activeAccountHeaderRenderer" && found == null) {
                found = Profile(
                    name = obj.text("accountName") ?: fallbackName,
                    handle = obj.text("channelHandle"),
                    avatar = obj.optJSONObject("accountPhoto")?.thumbnails()?.lastOrNull(),
                )
            }
        }
        val p = found ?: Profile(fallbackName, null, null)
        val google = channels.firstNotNullOfOrNull { it.googleAccount }
        j.store?.apply {
            put(KEY_NAME, p.name); put(KEY_HANDLE, p.handle); put(KEY_AVATAR, p.avatar); put(KEY_GOOGLE, google)
        }
        AppLog.i("Skipii", "account: signed in, ${channels.size} channel(s) on the account")
        withContext(Dispatchers.Main) {
            // Only if this is still the person who signed in (a switch can't land mid-sign-in, but be sure).
            if (jar === j) { profile = p; googleAccount = google; People.noteAccount(p) }
        }
        channels
    }

    /**
     * The active person acts as [channel] from now on (a brand channel of their Google account, or its own): every
     * request carries it. Their bells and the Subscriptions row were the other channel's, so they go; the caller
     * rebuilds the window ([People.reopen]) so no feed of the other channel stays on screen.
     */
    fun useChannel(context: Context, channel: YouTubeChannel) {
        val j = jar
        j.useIdentity(channel.pageId, channel.authUser)
        j.store?.apply {
            put(KEY_NAME, channel.name); put(KEY_HANDLE, channel.handle); put(KEY_AVATAR, channel.photo)
            channel.googleAccount?.let { put(KEY_GOOGLE, it) }
        }
        Bells.clear()
        People.prefs(context, CHANNELS_PREFS).edit().clear().apply()
        AppLog.i("Skipii", "account: now acting as ${if (channel.pageId == null) "the account's own channel" else "a brand channel"}")
    }

    /**
     * Copies person [fromId]'s Google session to person [toId] acting as [channel] (Add › another channel of a
     * Google account already on the phone): no second sign-in. Each copy keeps its own cookies from then on.
     */
    fun copySession(context: Context, fromId: String, toId: String, channel: YouTubeChannel) {
        val from = SecureStore(context, People.fileFor(fromId, "account"))
        val to = SecureStore(context, People.fileFor(toId, "account"))
        listOf(KEY_COOKIES, KEY_CLIENT_VERSION, KEY_VISITOR, KEY_GL, KEY_STS, KEY_CONFIG_AT).forEach { to.put(it, from.get(it)) }
        to.put(KEY_PAGE_ID, channel.pageId)
        to.put(KEY_AUTH_USER, channel.authUser.toString())
        to.put(KEY_NAME, channel.name); to.put(KEY_HANDLE, channel.handle); to.put(KEY_AVATAR, channel.photo)
        to.put(KEY_GOOGLE, channel.googleAccount ?: from.get(KEY_GOOGLE))
    }

    /** Person [id]'s session, active or not (to list the channels of their Google account). */
    fun jarOf(context: Context, id: String): AccountJar =
        if (id == People.activeId) jar else AccountJar(SecureStore(context, People.fileFor(id, "account")))

    fun signOut() {
        jar.clear()
        profile = null
        googleAccount = null
        People.noteAccount(null)
        // The bells are the account's; signed out there are none (and no new-video notifications).
        Bells.clear()
        SearchHistory.clearRemote()
        android.webkit.CookieManager.getInstance().apply { removeAllCookies(null); flush() }
    }

    internal fun clientVersion() = jar.clientVersion
    internal fun visitorData() = jar.visitorData
    internal fun cookieHeader(): String = jar.cookieHeader()
    internal fun authorization(origin: String = ORIGIN): String? = jar.authorization(origin)
    internal fun absorbSetCookies(setCookies: List<String>) = jar.absorbSetCookies(setCookies)

    const val ORIGIN = "https://www.youtube.com"
    internal const val FALLBACK_CLIENT_VERSION = "2.20260901.00.00"
    internal const val KEY_COOKIES = "cookies"
    internal const val KEY_CLIENT_VERSION = "client_version"
    internal const val KEY_VISITOR = "visitor"
    internal const val KEY_GL = "gl"
    internal const val KEY_STS = "sts"
    internal const val KEY_CONFIG_AT = "config_at"
    internal const val KEY_PAGE_ID = "page_id"
    internal const val KEY_AUTH_USER = "auth_user"
    private const val KEY_GOOGLE = "google_account"
    private const val KEY_NAME = "name"
    private const val KEY_HANDLE = "handle"
    private const val KEY_AVATAR = "avatar"
}

/**
 * One person's YouTube session: the youtube.com cookies (kept encrypted in [store]), the web client version
 * and the visitor id. Empty ([store] null) before Account.init and for someone never signed in; a guest's is
 * empty too, so even its anonymous requests carry nothing of anyone else's.
 */
class AccountJar internal constructor(internal val store: SecureStore?) {
    private val cookies = linkedMapOf<String, String>()
    @Volatile
    var clientVersion = Account.FALLBACK_CLIENT_VERSION
        private set
    @Volatile
    var visitorData: String? = null
        private set
    /** YouTube's region code for this session (e.g. "US", "IN", "DE"), read from ytcfg's GL. */
    @Volatile
    var gl: String? = null
        private set
    /** YouTube's web player signature timestamp (`STS` in ytcfg), required by WEB `player` for `playbackTracking`. */
    @Volatile
    var signatureTimestamp: Int? = null
        private set
    /** Epoch ms when [refreshClientConfig] last succeeded; 0 if never refreshed. */
    @Volatile
    var configRefreshedAt: Long = 0L
        private set
    private val refreshingConfig = java.util.concurrent.atomic.AtomicBoolean(false)
    /** The brand channel this session acts as (X-Goog-PageId); null = the Google account's own channel. */
    @Volatile
    var pageId: String? = null
        private set
    /** The Google account's slot in the session (X-Goog-AuthUser). */
    @Volatile
    var authUser: Int = 0
        private set

    init {
        store?.get(Account.KEY_COOKIES)?.let { parseCookieHeader(it, cookies) }
        store?.get(Account.KEY_CLIENT_VERSION)?.let { clientVersion = it }
        visitorData = store?.get(Account.KEY_VISITOR)
        gl = store?.get(Account.KEY_GL)
        signatureTimestamp = store?.get(Account.KEY_STS)?.toIntOrNull()
        configRefreshedAt = store?.get(Account.KEY_CONFIG_AT)?.toLongOrNull() ?: 0L
        pageId = store?.get(Account.KEY_PAGE_ID)
        authUser = store?.get(Account.KEY_AUTH_USER)?.toIntOrNull() ?: 0
    }

    /** Region code for InnerTube (`gl`): YouTube's own ytcfg GL if known, else the device's country, else "US". */
    internal fun effectiveGl(): String = gl ?: deviceCountry()

    internal fun noteVisitorData(value: String?) {
        val v = value?.trim()?.ifBlank { null } ?: return
        if (v == visitorData) return
        visitorData = v
        store?.put(Account.KEY_VISITOR, v)
    }

    internal fun useIdentity(pageId: String?, authUser: Int) {
        this.pageId = pageId
        this.authUser = authUser
        store?.put(Account.KEY_PAGE_ID, pageId)
        store?.put(Account.KEY_AUTH_USER, authUser.toString())
    }

    /** The headers that say which account and channel a signed-in request is for (youtube.com sends the same). */
    internal fun identify(builder: Request.Builder): Request.Builder = builder.apply {
        header("X-Goog-AuthUser", authUser.toString())
        pageId?.let { header("X-Goog-PageId", it) }
    }

    fun has(name: String) = synchronized(cookies) { cookies.containsKey(name) }

    internal fun replace(cookieHeader: String) {
        synchronized(cookies) {
            cookies.clear()
            parseCookieHeader(cookieHeader, cookies)
        }
        persistCookies()
    }

    internal fun clear() {
        synchronized(cookies) { cookies.clear() }
        clientVersion = Account.FALLBACK_CLIENT_VERSION
        visitorData = null
        gl = null
        signatureTimestamp = null
        configRefreshedAt = 0L
        pageId = null
        authUser = 0
        store?.clear()
    }

    /**
     * Fetches youtube.com's current web client version, region (`GL`), and visitor id; requests with stale
     * config get degraded results. Returns whether YouTube treated the session as logged in, or null on error.
     */
    internal fun refreshClientConfig(): Boolean? = runCatching {
        val hasCookies = synchronized(cookies) { cookies.isNotEmpty() }
        val request = Request.Builder().url("https://www.youtube.com/?hl=en")
            .header("User-Agent", Net.USER_AGENT)
            .apply { if (hasCookies) header("Cookie", cookieHeader()) }
            .build()
        var loggedIn: Boolean? = null
        Net.client.newCall(request).execute().use { r ->
            if (hasCookies) absorbSetCookies(r.headers("Set-Cookie"))
            val html = r.body?.string().orEmpty()
            Regex("\"LOGGED_IN\":(true|false)").find(html)?.groupValues?.get(1)?.let { loggedIn = it == "true" }
            Regex("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"").find(html)?.groupValues?.get(1)?.let { clientVersion = it }
            Regex("\"GL\":\"([A-Z]{2})\"").find(html)?.groupValues?.get(1)?.let { gl = it }
            parseSignatureTimestamp(html)?.let { signatureTimestamp = it }
            // Never overwrite a signed-in visitorData with a logged-out one.
            if (!hasCookies || loggedIn != false || visitorData == null) {
                Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(html)?.groupValues?.get(1)?.let { visitorData = it }
            }
        }
        configRefreshedAt = System.currentTimeMillis()
        store?.put(Account.KEY_CLIENT_VERSION, clientVersion)
        store?.put(Account.KEY_VISITOR, visitorData)
        store?.put(Account.KEY_GL, gl)
        store?.put(Account.KEY_STS, signatureTimestamp?.toString())
        store?.put(Account.KEY_CONFIG_AT, configRefreshedAt.toString())
        loggedIn
    }.getOrNull()

    /** Refreshes clientVersion / GL / STS / visitorData if missing or older than 24 h (at most one in flight). */
    internal fun refreshClientConfigIfDue() {
        val now = System.currentTimeMillis()
        val stale = gl == null || signatureTimestamp == null || clientVersion == Account.FALLBACK_CLIENT_VERSION || (now - configRefreshedAt) > CONFIG_TTL_MS
        if (!stale || !refreshingConfig.compareAndSet(false, true)) return
        try {
            refreshClientConfig()
        } finally {
            refreshingConfig.set(false)
        }
    }

    internal fun cookieHeader(): String = synchronized(cookies) { cookies.entries.joinToString("; ") { "${it.key}=${it.value}" } }

    /** youtube.com's own request signature: SHA-1 of "timestamp SAPISID origin". */
    internal fun authorization(origin: String = Account.ORIGIN): String? {
        val ts = System.currentTimeMillis() / 1000
        fun hash(secret: String): String {
            val digest = MessageDigest.getInstance("SHA-1").digest("$ts $secret $origin".toByteArray())
            return "${ts}_" + digest.joinToString("") { "%02x".format(it) }
        }
        val (sapisid, p1, p3) = synchronized(cookies) {
            Triple(cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"], cookies["__Secure-1PAPISID"], cookies["__Secure-3PAPISID"])
        }
        sapisid ?: return null
        return buildString {
            append("SAPISIDHASH ").append(hash(sapisid))
            p1?.let { append(" SAPISID1PHASH ").append(hash(it)) }
            p3?.let { append(" SAPISID3PHASH ").append(hash(it)) }
        }
    }

    /** Merges rotated cookies from a response (Google refreshes __Secure-*PSIDTS regularly); removes cleared/expired ones. */
    internal fun absorbSetCookies(setCookies: List<String>) {
        if (setCookies.isEmpty()) return
        var changed = false
        synchronized(cookies) {
            // A jar signed out meanwhile stays signed out: a late answer doesn't bring the session back.
            if (cookies.isEmpty()) return
            setCookies.forEach { header ->
                val parts = header.split(';')
                val pair = parts.firstOrNull().orEmpty()
                val name = pair.substringBefore('=').trim()
                val value = pair.substringAfter('=', "").trim()
                if (name.isEmpty()) return@forEach
                val expired = value.isEmpty() || isExpiredCookie(parts.drop(1))
                if (expired) {
                    if (cookies.remove(name) != null) changed = true
                } else if (cookies[name] != value) {
                    cookies[name] = value
                    changed = true
                }
            }
        }
        if (changed) persistCookies()
    }

    private fun isExpiredCookie(attrs: List<String>): Boolean {
        for (raw in attrs) {
            val attr = raw.trim()
            val eq = attr.indexOf('=')
            if (eq <= 0) continue
            val k = attr.substring(0, eq).trim().lowercase(java.util.Locale.US)
            val v = attr.substring(eq + 1).trim()
            if (k == "max-age") {
                val secs = v.toLongOrNull()
                if (secs != null && secs <= 0L) return true
            } else if (k == "expires") {
                val year = Regex("\\b(\\d{4})\\b").find(v)?.groupValues?.get(1)?.toIntOrNull()
                if (year != null && year < 2000) return true
            }
        }
        return false
    }

    private fun persistCookies() = store?.put(Account.KEY_COOKIES, cookieHeader())

    private fun parseCookieHeader(header: String, into: MutableMap<String, String>) {
        header.split(';').forEach { part ->
            val name = part.substringBefore('=').trim()
            if (name.isNotEmpty()) into[name] = part.substringAfter('=', "").trim()
        }
    }

    companion object {
        private const val CONFIG_TTL_MS = 24L * 60 * 60 * 1000

        /** Two-letter ISO country code from the device locale, or "US" when unavailable. */
        internal fun deviceCountry(): String {
            val code = runCatching { AppLanguage.phoneLocale.country }.getOrNull()?.ifBlank { null }
                ?: java.util.Locale.getDefault().country
            val upper = code.uppercase(java.util.Locale.US)
            return if (upper.length == 2 && upper.all { it in 'A'..'Z' }) upper else "US"
        }

        /** Reads YouTube's player signature timestamp (`"STS":20795` or `"STS":20793001`) from ytcfg HTML. */
        internal fun parseSignatureTimestamp(html: String): Int? =
            Regex("\"STS\":(\\d+)").find(html)?.groupValues?.get(1)?.toIntOrNull()
    }
}

/**
 * Tracks when Skipii has recorded a video in YouTube watch history so Library and History
 * refresh automatically instead of showing a stale pre-watch list (#115).
 */
object WatchHistorySync {
    var version by mutableIntStateOf(0)
        private set

    fun noteRecorded() {
        val looper = runCatching { android.os.Looper.getMainLooper() }.getOrNull()
        if (looper != null && looper != android.os.Looper.myLooper()) {
            android.os.Handler(looper).post { version++ }
        } else {
            version++
        }
    }

    internal fun resetForTest() {
        version = 0
    }
}

/**
 * YouTube's internal web API ("InnerTube"), signed in. Reads: home, subscriptions,
 * channels, history, playlists. Writes: like/dislike, subscribe, Watch later, watch history
 * and watch time.
 */
object InnerTube {
    private const val BASE = "https://www.youtube.com/youtubei/v1/"
    private val JSON_TYPE = "application/json".toMediaType()

    /** Signed in when there's a session, otherwise anonymous (public pages like channels). */
    internal fun postAny(
        endpoint: String,
        body: JSONObject,
        jar: AccountJar = Account.jar,
        gl: String? = null,
    ): JSONObject =
        if (Account.signedIn && jar.has("SAPISID")) post(endpoint, body, jar = jar, gl = gl)
        else post(endpoint, body, anonymous = true, jar = jar, gl = gl)

    internal fun post(
        endpoint: String,
        body: JSONObject,
        anonymous: Boolean = false,
        jar: AccountJar = Account.jar,
        hl: String = "en",
        gl: String? = null,
    ): JSONObject = postOnce(endpoint, body, anonymous, jar, hl, gl, retried = false)

    private fun postOnce(
        endpoint: String,
        body: JSONObject,
        anonymous: Boolean,
        jar: AccountJar,
        hl: String,
        gl: String?,
        retried: Boolean,
    ): JSONObject {
        // One person's session throughout, even if people switch while this is on its way (People.kt).
        val auth = if (anonymous) null else jar.authorization() ?: throw NotSignedInException()
        val region = gl ?: if (auth != null) jar.effectiveGl() else AccountJar.deviceCountry()
        val visitor = if (auth != null) jar.visitorData else null
        body.put(
            "context",
            JSONObject().put(
                "client",
                JSONObject()
                    .put("clientName", "WEB")
                    .put("clientVersion", jar.clientVersion)
                    .put("hl", hl)
                    .put("gl", region)
                    .apply { visitor?.let { put("visitorData", it) } },
            ).apply {
                // A brand channel: the request is on its behalf (with X-Goog-PageId below, as youtube.com does).
                if (auth != null) jar.pageId?.let { put("user", JSONObject().put("onBehalfOfUser", it)) }
            },
        )
        val request = Request.Builder()
            .url("$BASE$endpoint?prettyPrint=false")
            .post(body.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", Net.USER_AGENT)
            .apply { if (auth != null) { header("Cookie", jar.cookieHeader()); header("Authorization", auth); jar.identify(this) } else header("X-Goog-AuthUser", "0") }
            .header("Origin", Account.ORIGIN)
            .header("X-Origin", Account.ORIGIN)
            .header("Referer", Account.ORIGIN + "/")
            .header("X-Youtube-Client-Name", "1")
            .header("X-Youtube-Client-Version", jar.clientVersion)
            .apply { visitor?.let { header("X-Goog-Visitor-Id", it) } }
            .build()
        Net.client.newCall(request).execute().use { r ->
            if (auth != null) jar.absorbSetCookies(r.headers("Set-Cookie"))
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw YouTubeRefusedException(r.code)
            val json = JSONObject(text)
            if (auth != null) {
                if (isLoggedOutResponse(json)) {
                    AppLog.w("Skipii", "innertube: $endpoint returned loggedOut on a signed-in request${if (retried) " (after retry)" else ""}")
                    if (!retried && jar.refreshClientConfig() == true) {
                        return postOnce(endpoint, body, anonymous, jar, hl, gl, retried = true)
                    }
                    throw YouTubeRefusedException(401)
                }
                json.optJSONObject("responseContext")?.optString("visitorData")?.let { jar.noteVisitorData(it) }
            }
            return json
        }
    }

    /**
     * True when YouTube answered a signed-in InnerTube request as a logged-out visitor (HTTP 200 with
     * `mainAppWebResponseContext.loggedOut = true` or `logged_in` / `yt_li` = `"0"`). Without this check,
     * an expired session silently returns a generic/empty Home feed instead of prompting sign-in.
     */
    internal fun isLoggedOutResponse(root: JSONObject): Boolean {
        val rc = root.optJSONObject("responseContext") ?: return false
        if (rc.optJSONObject("mainAppWebResponseContext")?.optBoolean("loggedOut", false) == true) return true
        val services = rc.optJSONArray("serviceTrackingParams") ?: return false
        for (i in 0 until services.length()) {
            val svc = services.optJSONObject(i) ?: continue
            val params = svc.optJSONArray("params") ?: continue
            for (j in 0 until params.length()) {
                val p = params.optJSONObject(j) ?: continue
                val k = p.optString("key")
                val v = p.optString("value")
                if ((k == "logged_in" || k == "yt_li") && v == "0") return true
            }
        }
        return false
    }

    // ── Reads ──────────────────────────────────────────────────────────────────

    suspend fun browse(browseId: String, continuation: String? = null): FeedPage = withContext(Dispatchers.IO) {
        val body = if (continuation != null) JSONObject().put("continuation", continuation) else JSONObject().put("browseId", browseId)
        parseFeed(post("browse", body))
    }

    /**
     * Home. [next] is either the feed's own next page or a category chip's token: a chip loads
     * as a continuation of FEwhat_to_watch (its answer replaces the feed's body, and its own
     * "load more" pages on from there). The first page also carries the chips.
     *
     * Outside English, a parallel first-page browse in [AppLanguage.youtubeHl] fetches YouTube's
     * own translations of the personalized topic chips while the feed and all chip continuations
     * stay in English (`hl=en`) so parsers and filters keep working.
     */
    suspend fun home(next: String? = null): FeedPage = withContext(Dispatchers.IO) {
        if (next != null) return@withContext parseHomeFeed(post("browse", JSONObject().put("continuation", next)))
        val jar = Account.jar
        val hl = runCatching { AppLanguage.youtubeHl }.getOrDefault("en")
        if (hl == "en") {
            val root = post("browse", JSONObject().put("browseId", "FEwhat_to_watch"), jar = jar)
            return@withContext parseHomeFeed(root).copy(chips = parseHomeChips(root))
        }
        coroutineScope {
            val enJob = async { post("browse", JSONObject().put("browseId", "FEwhat_to_watch"), jar = jar) }
            val localJob = async {
                runCatching { post("browse", JSONObject().put("browseId", "FEwhat_to_watch"), jar = jar, hl = hl) }
                    .onFailure { AppLog.w("Skipii", "home chips ($hl) failed: ${it.message}") }
                    .getOrNull()
            }
            val enRoot = enJob.await()
            val localRoot = localJob.await()
            val page = parseHomeFeed(enRoot)
            val chips = if (localRoot != null) localizedHomeChips(enRoot, localRoot) else parseHomeChips(enRoot)
            page.copy(chips = chips)
        }
    }

    /**
     * A channel's uploads (Videos tab), members-only ones filtered out like everywhere else. The
     * first page carries the tab's sort as chips (Latest · Popular · Oldest); a chip's token is a
     * continuation that reloads the list in that order, read like any next page.
     */
    suspend fun channelVideos(channelId: String, continuation: String? = null, params: String? = null): FeedPage = withContext(Dispatchers.IO) {
        val body = if (continuation != null) JSONObject().put("continuation", continuation)
        else JSONObject().put("browseId", channelId).put("params", params ?: CHANNEL_VIDEOS_TAB)
        val root = postAny("browse", body)
        val page = parseFeed(root)
        if (continuation == null) page.copy(chips = parseHomeChips(root)) else page
    }

    /** The channel page's Videos tab selector (as on youtube.com, 2026-10-06). */
    private const val CHANNEL_VIDEOS_TAB = "EgZ2aWRlb3PyBgQKAjoA"

    /**
     * A channel page's Home tab (the page itself, no params), anonymous when signed out: the
     * tabs it has, the featured video and the creator's shelves. Signed in, the subscribe
     * button's state comes along and its bell goes to [Bells].
     */
    suspend fun channelHome(channelId: String, name: String?, avatar: String?): ChannelHome = withContext(Dispatchers.IO) {
        val root = postAny("browse", JSONObject().put("browseId", channelId))
        val home = parseChannelHome(root, channelId)
        if (!Account.signedIn) return@withContext home
        var subscribed: Boolean? = null
        var bell: Boolean? = null
        root.walk { key, obj ->
            if ((key == "subscribeButtonRenderer" || key == "subscriptionStateEntity") && obj.has("subscribed") && subscribed == null) {
                subscribed = obj.optBoolean("subscribed")
            }
            if (key == "subscriptionNotificationToggleButtonRenderer" && bell == null) bell = parseBell(obj)
        }
        Bells.learn(channelId, subscribed, bell, name, avatar)
        home.copy(subscribed = subscribed)
    }

    /** A channel's Shorts tab, a page at a time ([params]: the tab's, from [ChannelHome.tabs]). */
    suspend fun channelShorts(channelId: String, params: String, continuation: String? = null): FeedPage = withContext(Dispatchers.IO) {
        val body = if (continuation != null) JSONObject().put("continuation", continuation)
        else JSONObject().put("browseId", channelId).put("params", params)
        parseChannelShorts(postAny("browse", body))
    }

    /** A channel's Playlists tab, a page at a time. */
    suspend fun channelPlaylists(channelId: String, params: String, continuation: String? = null): PlaylistPage = withContext(Dispatchers.IO) {
        val body = if (continuation != null) JSONObject().put("continuation", continuation)
        else JSONObject().put("browseId", channelId).put("params", params)
        val root = postAny("browse", body)
        PlaylistPage(parsePlaylists(root), parseFeed(root).next)
    }

    suspend fun subscriptionsFeed(next: String? = null): FeedPage = withContext(Dispatchers.IO) {
        val body = if (next != null) JSONObject().put("continuation", next) else JSONObject().put("browseId", "FEsubscriptions")
        parseSubscriptionsFeed(post("browse", body))
    }
    suspend fun history(next: String? = null) = browse("FEhistory", next)

    /**
     * YouTube's own "Search watch history" (the history page's searchBoxRenderer: FEhistory + `query`), a page at a
     * time. It searches only the RECENT part of a long history: probed on Derek's account 2026-11-20, a title from
     * page 39 was found, three exact titles from page ~195 (mid-2024) answered with no results. The whole history
     * (200+ pages, 17,000+ videos) is too much to fetch and filter on the phone, so the UI says "recent".
     */
    suspend fun historySearch(query: String, next: String? = null): FeedPage = withContext(Dispatchers.IO) {
        val body = if (next != null) JSONObject().put("continuation", next)
        else JSONObject().put("browseId", "FEhistory").put("query", query)
        parseFeed(post("browse", body))
    }

    /** A playlist's videos; anonymous when signed out, so a channel's public playlists open too. */
    suspend fun playlist(id: String, next: String? = null): FeedPage = withContext(Dispatchers.IO) {
        val body = if (next != null) JSONObject().put("continuation", next) else JSONObject().put("browseId", "VL$id")
        parseFeed(postAny("browse", body))
    }

    /**
     * The channels [jar]'s Google sign-in can act as: youtube.com's account switcher ("Switch account"). Asked as the
     * web's channel switcher does; an answer with nothing in it is asked again plainly, then through the older
     * switcher page, since the request's shape isn't documented anywhere.
     */
    fun accountChannels(jar: AccountJar = Account.jar): List<YouTubeChannel> {
        val asks = listOf(
            JSONObject().put("requestType", "ACCOUNTS_LIST_REQUEST_TYPE_CHANNEL_SWITCHER").put("callCircumstance", "SWITCHING_USERS_FULL"),
            JSONObject(),
        )
        var failure: Throwable? = null
        for (body in asks) {
            runCatching { parseAccountChannels(post("account/accounts_list", body, jar = jar)) }
                .onSuccess { if (it.isNotEmpty()) return it }
                .onFailure { failure = it }
        }
        runCatching { parseAccountChannels(accountSwitcherPage(jar)) }
            .onSuccess { if (it.isNotEmpty()) return it }
            .onFailure { failure = it }
        failure?.let { throw it }
        return emptyList()
    }

    /** youtube.com/getAccountSwitcherEndpoint: the switcher's older form (")]}'" then the same account items). */
    private fun accountSwitcherPage(jar: AccountJar): JSONObject {
        val auth = jar.authorization() ?: throw NotSignedInException()
        val request = Request.Builder().url("${Account.ORIGIN}/getAccountSwitcherEndpoint")
            .header("User-Agent", Net.USER_AGENT)
            .header("Cookie", jar.cookieHeader())
            .header("Authorization", auth)
            .header("Origin", Account.ORIGIN)
            .header("Referer", Account.ORIGIN + "/")
            .header("X-Youtube-Client-Name", "1")
            .header("X-Youtube-Client-Version", jar.clientVersion)
            .apply { jar.identify(this) }
            .build()
        Net.client.newCall(request).execute().use { r ->
            jar.absorbSetCookies(r.headers("Set-Cookie"))
            if (!r.isSuccessful) throw YouTubeRefusedException(r.code)
            return JSONObject(r.body?.string().orEmpty().substringAfter('\n').ifBlank { "{}" })
        }
    }

    /**
     * The account switcher's channels: each `accountItem` (or the older `accountItemRenderer`) with its name, handle
     * and photo; a brand channel's page id from its `pageIdToken` (or the sign-in link's `pageid=`), the Google
     * account's slot from that link's `authuser=`. Each `accountSectionListRenderer` is one Google account (its header
     * holds the address). Items that can't be picked (`isDisabled`) are left out.
     */
    internal fun parseAccountChannels(root: JSONObject): List<YouTubeChannel> {
        val out = ArrayList<YouTubeChannel>()
        fun read(item: JSONObject, google: String?) {
            if (item.optBoolean("isDisabled")) return
            val name = item.text("accountName") ?: return
            var pageId: String? = null
            var signinUrl: String? = null
            item.walk { key, obj ->
                when (key) {
                    "pageIdToken" -> obj.optString("pageId").ifBlank { null }?.let { pageId = it }
                    "accountSigninToken" -> obj.optString("signinUrl").ifBlank { null }?.let { signinUrl = it }
                }
            }
            fun param(name: String) = signinUrl?.let { Regex("[?&]$name=([^&]+)").find(it)?.groupValues?.get(1) }
            if (pageId == null) pageId = param("pageid")
            val authUser = param("authuser")?.toIntOrNull() ?: 0
            val handle = item.text("channelHandle") ?: item.text("accountByline")?.takeIf { it.startsWith("@") }
            val photo = item.optJSONObject("accountPhoto")?.thumbnails()?.lastOrNull()?.let(::absoluteUrl)
            val channel = YouTubeChannel(name, handle, photo, pageId, authUser, item.optBoolean("isSelected"), google)
            if (out.none { it.sameAs(channel) }) out += channel
        }
        fun readAll(node: JSONObject, google: String?) {
            node.walk { key, obj -> if (key == "accountItem" || key == "accountItemRenderer") read(obj, google) }
        }
        var sections = 0
        root.walk { key, section ->
            if (key != "accountSectionListRenderer") return@walk
            sections++
            val google = section.optJSONObject("header")?.optJSONObject("googleAccountHeaderRenderer")?.text("email")
            readAll(section, google)
        }
        if (sections == 0) readAll(root, null)
        return out
    }

    suspend fun channels(): List<ChannelRef> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, ChannelRef>()
        var page: JSONObject? = post("browse", JSONObject().put("browseId", "FEchannels"))
        var pages = 0
        while (page != null) {
            val (channels, next) = parseSubscriptions(page)
            channels.forEach { out.putIfAbsent(it.ref.id, it.ref) }
            if (next == null || ++pages >= 50) break
            page = runCatching { post("browse", JSONObject().put("continuation", next)) }.getOrElse {
                AppLog.w("Skipii", "channels: page ${pages + 1} failed (${it.message})")
                null
            }
        }
        out.values.toList()
    }

    /** A search history entry synced from the Google account, with its optional delete path (`/complete/deleteitems?...`). */
    data class RemoteSearchEntry(val query: String, val deleteUrl: String?)

    /** Personalized YouTube autocomplete answer: past account searches ([history]) and general [suggestions]. */
    data class SearchSuggestResult(val history: List<RemoteSearchEntry>, val suggestions: List<String>)

    /**
     * YouTube's autocomplete & personalized search history (`www.youtube.com/complete/search`).
     * Signed in with an empty [query], returns the account's recent search history; with a typed query,
     * returns matching account history plus live suggestions.
     */
    suspend fun searchSuggestions(query: String, jar: AccountJar = Account.jar): SearchSuggestResult = withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val gl = if (Account.signedIn) jar.effectiveGl() else AccountJar.deviceCountry()
        val url = "${Account.ORIGIN}/complete/search?client=youtube&ds=yt&gs_ri=youtube&xhr=t&hl=en&gl=$gl&q=$encoded"
        val auth = if (Account.signedIn) jar.authorization() else null
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", Net.USER_AGENT)
            .header("Origin", Account.ORIGIN)
            .header("Referer", Account.ORIGIN + "/")
            .apply {
                if (auth != null) {
                    header("Cookie", jar.cookieHeader())
                    header("Authorization", auth)
                    jar.identify(this)
                }
            }
            .build()
        Net.client.newCall(request).execute().use { r ->
            if (auth != null) jar.absorbSetCookies(r.headers("Set-Cookie"))
            if (!r.isSuccessful) throw YouTubeRefusedException(r.code)
            parseCompleteSearch(r.body?.string().orEmpty())
        }
    }

    /** Deletes one synced search history entry from the Google account using its `du` path from [searchSuggestions]. */
    suspend fun deleteSearchHistoryItem(deleteUrl: String, jar: AccountJar = Account.jar) = withContext(Dispatchers.IO) {
        val auth = jar.authorization() ?: return@withContext
        val fullUrl = when {
            deleteUrl.startsWith("https://") -> {
                val host = runCatching { java.net.URI(deleteUrl).host?.lowercase() }.getOrNull().orEmpty()
                if (host != "www.youtube.com" && host != "youtube.com" && !host.endsWith(".youtube.com") && !host.endsWith(".google.com")) return@withContext
                deleteUrl
            }
            deleteUrl.startsWith("/") -> "${Account.ORIGIN}$deleteUrl"
            else -> "${Account.ORIGIN}/$deleteUrl"
        }
        val request = Request.Builder()
            .url(fullUrl)
            .header("User-Agent", Net.USER_AGENT)
            .header("Cookie", jar.cookieHeader())
            .header("Authorization", auth)
            .header("Origin", Account.ORIGIN)
            .header("Referer", Account.ORIGIN + "/")
            .apply { jar.identify(this) }
            .build()
        Net.client.newCall(request).execute().use { r ->
            jar.absorbSetCookies(r.headers("Set-Cookie"))
        }
    }

    /**
     * Parses `complete/search` JSON (or JSONP / XSSI-prefixed): `[query, [[text, type, subtypes?, meta?], ...], ...]`.
     * Personalized history items carry type 35 or a delete URL (`meta.du`). Subtype 131/143 also appear on
     * ordinary YouTube suggestions and must not be treated as past searches on their own.
     */
    internal fun parseCompleteSearch(raw: String): SearchSuggestResult {
        var text = raw.trim()
        if (text.startsWith(")]}'")) text = text.substringAfter('\n').trim()
        if (text.startsWith("window.") && text.endsWith(")")) {
            val open = text.indexOf('(')
            if (open >= 0) text = text.substring(open + 1, text.length - 1).trim()
        }
        if (!text.startsWith("[")) return SearchSuggestResult(emptyList(), emptyList())
        val root = runCatching { JSONArray(text) }.getOrNull() ?: return SearchSuggestResult(emptyList(), emptyList())
        val items = root.optJSONArray(1) ?: return SearchSuggestResult(emptyList(), emptyList())
        val history = ArrayList<RemoteSearchEntry>()
        val suggestions = ArrayList<String>()
        val seenHistory = HashSet<String>()
        val seenSuggest = HashSet<String>()
        for (i in 0 until items.length()) {
            val entry = items.opt(i)
            val arr = entry as? JSONArray
            val rawQuery = (arr?.optString(0) ?: entry as? String)?.replace(HTML_TAG, "")?.trim().orEmpty()
            if (rawQuery.isEmpty()) continue
            val key = rawQuery.lowercase()
            val type = arr?.optInt(1, 0) ?: 0
            val deleteUrl = arr?.optJSONObject(3)?.optString("du")?.ifBlank { null }
            if (type == 35 || deleteUrl != null) {
                if (seenHistory.add(key)) history += RemoteSearchEntry(rawQuery, deleteUrl)
            } else {
                if (seenSuggest.add(key)) suggestions += rawQuery
            }
        }
        return SearchSuggestResult(history, suggestions)
    }

    private val HTML_TAG = Regex("<[^>]+>")

    /**
     * YouTube's web search (0.6.0): [query] with [filters] ([SearchFilters.params]), or the next page for
     * [continuation]. Anonymous when signed out (probed 2026-11-23: every filter answers without an account).
     */
    suspend fun search(query: String, filters: SearchFilters, continuation: String? = null): SearchPage = withContext(Dispatchers.IO) {
        val body = if (continuation != null) JSONObject().put("continuation", continuation)
        else JSONObject().put("query", query).apply { filters.params()?.let { put("params", it) } }
        parseSearch(postAny("search", body))
    }

    /**
     * A search answer's results in YouTube's order: each `itemSectionRenderer`'s contents (the first page's, or a
     * continuation's appended items). Videos (videoRenderer / video lockups; members-only, live and movies left out
     * as in every feed), channels (channelRenderer: its `subscriberCountText` holds the @handle and
     * `videoCountText` the subscribers, as captured 2026-11-23) and playlists (playlist lockups). Shorts shelves
     * (gridShelfViewModel) are skipped: Shorts open in their own pager, not from here.
     */
    internal fun parseSearch(root: JSONObject): SearchPage {
        val hits = ArrayList<SearchHit>()
        val seen = HashSet<String>()
        var next: String? = null
        fun add(hit: SearchHit) { if (seen.add(hit.key)) hits += hit }
        root.walk { key, section ->
            when (key) {
                "continuationItemRenderer" -> section.collectStrings("token").firstOrNull()?.let { next = it }
                "itemSectionRenderer" -> {
                    val contents = section.optJSONArray("contents") ?: return@walk
                    for (i in 0 until contents.length()) {
                        val item = contents.optJSONObject(i) ?: continue
                        item.optJSONObject("videoRenderer")?.let { o ->
                            if (!isMembersOnly(o) && keepLive(o) && !isMovie(o)) parseVideoRenderer(o)?.let { add(SearchHit.Video(it)) }
                        }
                        item.optJSONObject("channelRenderer")?.let { o -> parseChannelHit(o)?.let(::add) }
                        item.optJSONObject("lockupViewModel")?.let { o ->
                            when (o.optString("contentType")) {
                                "LOCKUP_CONTENT_TYPE_VIDEO" -> if (!isMembersOnly(o) && keepLive(o) && !isMovie(o)) parseLockup(o)?.let { add(SearchHit.Video(it)) }
                                "LOCKUP_CONTENT_TYPE_PLAYLIST" -> playlistOf("lockupViewModel", o)?.let { pl ->
                                    val owner = o.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
                                        ?.optJSONObject("metadata")?.collectStrings("content")
                                        ?.map { it.trim() }?.firstOrNull { it.isNotEmpty() && !it.equals("Playlist", ignoreCase = true) && !it.contains("view full", ignoreCase = true) }
                                    add(SearchHit.Playlist(pl, owner))
                                }
                            }
                        }
                        item.optJSONObject("playlistRenderer")?.let { o -> playlistOf("playlistRenderer", o)?.let { add(SearchHit.Playlist(it, o.text("shortBylineText"))) } }
                    }
                }
            }
        }
        return SearchPage(hits, next)
    }

    private fun parseChannelHit(o: JSONObject): SearchHit.Channel? {
        val id = o.optString("channelId").takeIf { it.startsWith("UC") } ?: return null
        val name = o.text("title")?.trim()?.ifBlank { null } ?: return null
        val texts = listOfNotNull(o.text("subscriberCountText"), o.text("videoCountText"))
        return SearchHit.Channel(
            ChannelRef(id, name, o.thumbnails()?.lastOrNull()?.let(::absoluteUrl)),
            handle = texts.firstOrNull { it.startsWith("@") },
            subscribers = texts.firstOrNull { it.contains("subscriber", ignoreCase = true) }?.let(::parseViews) ?: -1,
        )
    }

    suspend fun playlists(): List<PlaylistRef> = withContext(Dispatchers.IO) {
        parsePlaylists(post("browse", JSONObject().put("browseId", "FEplaylist_aggregation"))).filterNot { it.id == "WL" || it.id == "LL" }
    }

    /** Every playlist a response lists (old grid/list renderers or lockups), in order. */
    internal fun parsePlaylists(root: JSONObject): List<PlaylistRef> {
        val out = LinkedHashMap<String, PlaylistRef>()
        root.walk { key, obj -> playlistOf(key, obj)?.let { out.putIfAbsent(it.id, it) } }
        return out.values.toList()
    }

    private fun playlistOf(key: String, obj: JSONObject): PlaylistRef? = when (key) {
        "gridPlaylistRenderer", "playlistRenderer" -> obj.optString("playlistId").ifBlank { null }?.let { id ->
            PlaylistRef(id, obj.text("title") ?: "", obj.thumbnails()?.lastOrNull()?.let(::absoluteUrl), obj.text("videoCountText") ?: obj.text("videoCountShortText"))
        }
        "lockupViewModel" -> if (obj.optString("contentType") != "LOCKUP_CONTENT_TYPE_PLAYLIST") null
        else obj.optString("contentId").ifBlank { null }?.let { id ->
            val meta = obj.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
            PlaylistRef(
                id = id,
                title = meta?.optJSONObject("title")?.optString("content").orEmpty(),
                thumbnail = obj.firstImageSource(),
                subtitle = obj.collectStrings("text").firstOrNull { it.contains("video", ignoreCase = true) },
            )
        }
        else -> null
    }

    /**
     * Like state, subscription and bell for a video, from the signed-in watch page data. The bell
     * it reports is kept in [Bells] (every page that shows it keeps the local copy current).
     */
    suspend fun videoState(videoId: String): VideoAccountState = withContext(Dispatchers.IO) {
        val next = post("next", JSONObject().put("videoId", videoId))
        val state = parseVideoState(next)
        val owner = next.findObject("videoOwnerRenderer")
        state.channelId?.let { Bells.learn(it, state.subscribed, state.bell, owner?.text("title"), owner?.thumbnails()?.lastOrNull()?.let(::absoluteUrl)) }
        state
    }

    internal fun parseVideoState(next: JSONObject): VideoAccountState {
        var like = LikeStatus.None
        var subscribed: Boolean? = null
        var channelId: String? = null
        var bell: Boolean? = null
        next.walk { key, obj ->
            when (key) {
                "likeStatusEntity" -> like = when (obj.optString("likeStatus")) {
                    "LIKE" -> LikeStatus.Like
                    "DISLIKE" -> LikeStatus.Dislike
                    else -> like
                }
                "subscribeButtonRenderer" -> {
                    if (obj.has("subscribed")) subscribed = obj.optBoolean("subscribed")
                    obj.optString("channelId").ifBlank { null }?.let { channelId = it }
                }
                "subscriptionStateEntity" -> if (obj.has("subscribed")) subscribed = obj.optBoolean("subscribed")
                "subscriptionNotificationToggleButtonRenderer" -> if (bell == null) bell = parseBell(obj)
                "videoOwnerRenderer" -> obj.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")?.takeIf { it.startsWith("UC") }?.let { if (channelId == null) channelId = it }
            }
        }
        return VideoAccountState(like, subscribed, channelId, bell)
    }

    /**
     * A subscribe button's bell (`subscriptionNotificationToggleButtonRenderer`): true = "All",
     * false = "Personalized" or "None", null = can't tell. Read from the current state's icon
     * (NOTIFICATIONS_ACTIVE = All), else its id (2 All, 3 Personalized, 0 None).
     */
    internal fun parseBell(toggle: JSONObject): Boolean? {
        val current = toggle.optInt("currentStateId", -1)
        val states = toggle.optJSONArray("states")
        for (i in 0 until (states?.length() ?: 0)) {
            val s = states?.optJSONObject(i) ?: continue
            if (s.optInt("stateId", -2) != current) continue
            when (s.collectStrings("iconType").firstOrNull()) {
                "NOTIFICATIONS_ACTIVE" -> return true
                "NOTIFICATIONS_NONE", "NOTIFICATIONS_OFF" -> return false
            }
        }
        return when (current) {
            2 -> true
            0, 3 -> false
            else -> null
        }
    }

    /**
     * Every channel the account follows with its bell, from the subscriptions page (FEchannels),
     * all its pages. Null if a page failed (a partial list mustn't turn bells off).
     */
    suspend fun subscriptions(): List<SubscribedChannel>? = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, SubscribedChannel>()
        var page: JSONObject? = post("browse", JSONObject().put("browseId", "FEchannels"))
        var pages = 0
        while (page != null) {
            val (channels, next) = parseSubscriptions(page)
            channels.forEach { out.putIfAbsent(it.ref.id, it) }
            if (next == null) break
            if (++pages >= 50) return@withContext null
            page = runCatching { post("browse", JSONObject().put("continuation", next)) }.getOrElse {
                AppLog.w("Skipii", "bells: subscriptions page ${pages + 1} failed (${it.message})")
                return@withContext null
            }
        }
        out.values.toList()
    }

    internal fun parseSubscriptions(root: JSONObject): Pair<List<SubscribedChannel>, String?> {
        val out = LinkedHashMap<String, SubscribedChannel>()
        var next: String? = null
        root.walk { key, obj ->
            when (key) {
                "channelRenderer", "gridChannelRenderer" -> {
                    val id = obj.optString("channelId").ifBlank { return@walk }
                    out.putIfAbsent(id, SubscribedChannel(
                        ChannelRef(id, obj.text("title") ?: "", obj.thumbnails()?.lastOrNull()?.let(::absoluteUrl)),
                        obj.findObject("subscriptionNotificationToggleButtonRenderer")?.let(::parseBell),
                    ))
                }
                "continuationItemRenderer", "continuationItemViewModel" -> obj.collectStrings("token").firstOrNull()?.let { next = it }
            }
        }
        return out.values.toList() to next
    }

    // ── Shorts ─────────────────────────────────────────────────────────────────

    /**
     * One page of the Shorts feed; [token] null for the first. YouTube's Shorts tab opens with a
     * seedless `reel/reel_item_watch` (`REEL_WATCH_INPUT_TYPE_SEEDLESS`), which returns the first
     * personalized FYP Short (`replacementEndpoint.reelWatchEndpoint`) and YouTube's own signed
     * `sequenceContinuation` token for `reel/reel_watch_sequence`. Both endpoints work signed in
     * (personalized to the account / brand channel) and anonymously when signed out. If the
     * seedless call fails or returns nothing, falls back to seeding from Home or a public search.
     * Passing [seedId] starts a fresh sequence pivoted from that Short (used when a sequence ends
     * or cycles over already-seen Shorts).
     */
    suspend fun shorts(token: String? = null, jar: AccountJar = Account.jar, seedId: String? = null): FeedPage = withContext(Dispatchers.IO) {
        val gl = if (Account.signedIn && jar.has("SAPISID")) jar.effectiveGl() else AccountJar.deviceCountry()
        if (token != null) {
            return@withContext fetchShortsContinuation(token, jar, gl)
        }
        if (seedId != null) {
            val pivoted = runCatching {
                parseShorts(postAny("reel/reel_watch_sequence", JSONObject().put("sequenceParams", reelSequenceParams(seedId)), jar = jar, gl = gl))
            }.onFailure { AppLog.w("Skipii", "shorts: pivot sequence for $seedId failed", it) }.getOrNull()
            if (pivoted != null && (pivoted.videos.isNotEmpty() || pivoted.next != null)) {
                return@withContext pivoted
            }
        }
        val seedless = runCatching {
            parseSeedlessShort(
                postAny(
                    "reel/reel_item_watch",
                    JSONObject()
                        .put("inputType", "REEL_WATCH_INPUT_TYPE_SEEDLESS")
                        .put("disablePlayerResponse", true),
                    jar = jar,
                    gl = gl,
                ),
            )
        }.onFailure { AppLog.w("Skipii", "shorts: seedless reel_item_watch failed, falling back", it) }.getOrNull()
        if (seedless != null) {
            val (first, seqToken) = seedless
            if (seqToken != null) {
                val page = runCatching { fetchShortsContinuation(seqToken, jar, gl) }
                    .onFailure { AppLog.w("Skipii", "shorts: seedless sequence failed", it) }
                    .getOrNull()
                if (page != null && (page.videos.isNotEmpty() || page.next != null)) {
                    val list = if (first != null) listOf(first) + page.videos.filter { it.id != first.id } else page.videos
                    if (list.isNotEmpty()) return@withContext page.copy(videos = list)
                }
            }
            if (first != null) {
                val page = runCatching {
                    parseShorts(postAny("reel/reel_watch_sequence", JSONObject().put("sequenceParams", reelSequenceParams(first.id)), jar = jar, gl = gl))
                }.onFailure { AppLog.w("Skipii", "shorts: seeded sequence for ${first.id} failed", it) }.getOrNull()
                if (page != null && (page.videos.isNotEmpty() || page.next != null)) {
                    return@withContext page.copy(videos = listOf(first) + page.videos.filter { it.id != first.id })
                }
            }
        }
        val seed = shortsSeed(jar, gl) ?: throw IOException("YouTube didn't offer any Shorts right now.")
        val page = parseShorts(postAny("reel/reel_watch_sequence", JSONObject().put("sequenceParams", reelSequenceParams(seed)), jar = jar, gl = gl))
        page.copy(videos = listOf(shortItem(seed, null)) + page.videos.filter { it.id != seed })
    }

    /**
     * Fetches the next page of a Shorts sequence. YouTube's `sequenceContinuation` (from seedless
     * `reel/reel_item_watch`) and `continuationEndpoint.continuationCommand.token` (from
     * `reel/reel_watch_sequence`, `CONTINUATION_REQUEST_TYPE_REEL_WATCH_SEQUENCE`) are `continuation`
     * tokens; falls back to `sequenceParams` if `continuation` fails or returns nothing.
     */
    private fun fetchShortsContinuation(token: String, jar: AccountJar, gl: String): FeedPage {
        val byContinuation = runCatching {
            parseShorts(postAny("reel/reel_watch_sequence", JSONObject().put("continuation", token), jar = jar, gl = gl))
        }
        val contPage = byContinuation.getOrNull()
        if (contPage != null && (contPage.videos.isNotEmpty() || contPage.next != null)) {
            return contPage
        }
        val bySequenceParams = runCatching {
            parseShorts(postAny("reel/reel_watch_sequence", JSONObject().put("sequenceParams", token), jar = jar, gl = gl))
        }
        val seqPage = bySequenceParams.getOrNull()
        if (seqPage != null && (seqPage.videos.isNotEmpty() || seqPage.next != null)) {
            return seqPage
        }
        return contPage ?: seqPage
            ?: throw (byContinuation.exceptionOrNull() ?: bySequenceParams.exceptionOrNull() ?: IOException("Empty Shorts sequence"))
    }

    /**
     * Reads a seedless `reel/reel_item_watch` response: the first Short (`replacementEndpoint.reelWatchEndpoint`)
     * and YouTube's server-generated `sequenceContinuation` token for the rest of the FYP feed.
     */
    internal fun parseSeedlessShort(root: JSONObject): Pair<VideoItem?, String?> {
        val reel = root.optJSONObject("replacementEndpoint")?.optJSONObject("reelWatchEndpoint")
        val id = reel?.optString("videoId")?.takeIf { it.length == 11 }
        val frame = reel?.optJSONObject("thumbnail")?.collectStrings("url")?.firstOrNull()?.let(::absoluteUrl)
        val first = id?.let { shortItem(it, frame) }
        val continuation = root.optString("sequenceContinuation").ifBlank { null }
        return first to continuation
    }

    private fun shortsSeed(jar: AccountJar, gl: String): String? {
        if (Account.signedIn && jar.has("SAPISID")) {
            runCatching { reelIds(post("browse", JSONObject().put("browseId", "FEwhat_to_watch"), jar = jar, gl = gl)).take(10).randomOrNull() }
                .getOrNull()?.let { return it }
        }
        // A different public short each time, so the generic fallback doesn't always start the same way.
        return reelIds(postAny("search", JSONObject().put("query", "shorts"), jar = jar, gl = gl)).take(10).randomOrNull()
    }

    /** Every short a response links to (Home's Shorts shelf, search results), in order. */
    private fun reelIds(root: JSONObject): List<String> {
        val ids = LinkedHashSet<String>()
        root.walk { key, obj -> if (key == "reelWatchEndpoint") obj.optString("videoId").takeIf { it.length == 11 }?.let(ids::add) }
        return ids.toList()
    }

    /**
     * The sequence's start, as youtube.com encodes it (the ReelSequence protobuf, per YouTube.js):
     * 1 = the seed's id, 5 = params { 3 = 5 }, 10 = 25. Written by hand; no protobuf library.
     */
    internal fun reelSequenceParams(shortId: String): String {
        val id = shortId.toByteArray()
        val bytes = byteArrayOf(0x0A, id.size.toByte()) + id + byteArrayOf(0x2A, 0x02, 0x18, 0x05, 0x50, 25)
        return java.util.Base64.getEncoder().encodeToString(bytes)
    }

    /**
     * A reel sequence: each `entries[]` item's command carries a reelWatchEndpoint (the short's
     * id and its 9:16 first frame); the next page is `continuationEndpoint`'s token. Titles and
     * channels aren't in it; they come with the streams (YouTube.details).
     */
    internal fun parseShorts(root: JSONObject): FeedPage {
        val videos = LinkedHashMap<String, VideoItem>()
        val entries = root.optJSONArray("entries")
        for (i in 0 until (entries?.length() ?: 0)) {
            val reel = entries?.optJSONObject(i)?.optJSONObject("command")?.optJSONObject("reelWatchEndpoint") ?: continue
            val id = reel.optString("videoId").takeIf { it.length == 11 } ?: continue
            val frame = reel.optJSONObject("thumbnail")?.collectStrings("url")?.firstOrNull()?.let(::absoluteUrl)
            videos.putIfAbsent(id, shortItem(id, frame))
        }
        val next = root.optJSONObject("continuationEndpoint")?.optJSONObject("continuationCommand")?.optString("token")?.ifBlank { null }
            ?: root.optString("continuation").ifBlank { null }
        return FeedPage(videos.values.toList(), next)
    }

    /** A short before its details load: just its id and its first frame (9:16). */
    private fun shortItem(id: String, frame: String?) = VideoItem(
        id = id, title = "", channel = "", channelUrl = null,
        thumbnail = frame ?: "https://i.ytimg.com/vi/$id/oar2.jpg",
        avatar = null, durationSec = 0, views = 0, uploaded = null,
    )

    // ── Writes ─────────────────────────────────────────────────────────────────

    suspend fun setLike(videoId: String, status: LikeStatus) = withContext(Dispatchers.IO) {
        val endpoint = when (status) {
            LikeStatus.Like -> "like/like"
            LikeStatus.Dislike -> "like/dislike"
            LikeStatus.None -> "like/removelike"
        }
        post(endpoint, JSONObject().put("target", JSONObject().put("videoId", videoId)))
        Unit
    }

    suspend fun setSubscribed(channelId: String, subscribed: Boolean) = withContext(Dispatchers.IO) {
        post(
            if (subscribed) "subscription/subscribe" else "subscription/unsubscribe",
            JSONObject().put("channelIds", JSONArray().put(channelId)),
        )
        Unit
    }

    /** The channel's bell: [all] = "All" (every upload), else "Personalized", YouTube's default. */
    suspend fun setBell(channelId: String, all: Boolean) = withContext(Dispatchers.IO) {
        post("notification/modify_channel_preference", JSONObject().put("params", bellParams(channelId, if (all) BELL_ALL else BELL_PERSONALIZED)))
        Unit
    }

    private const val BELL_PERSONALIZED = 1
    private const val BELL_ALL = 2

    /**
     * What the bell menu's items carry (modifyChannelNotificationPreferenceEndpoint.params, a
     * protobuf): 1 = channel id, 2 = { 1 = preference }, 3 = 0, 4 = 4, URL-encoded base64 as in the
     * answer. Preferences per YouTube.js: 1 Personalized, 2 All, 3 None. youtube.com's own items
     * add 10 = the watch page's video; the request works without (YouTube.js leaves it out).
     * Built here rather than taken from the menu: the menu isn't at hand everywhere (the
     * subscriptions list, Shorts), and not every menu lists "All" (next.json's, for a channel not
     * subscribed, has only Personalized / None). Written by hand; no protobuf library.
     */
    internal fun bellParams(channelId: String, preference: Int): String {
        val id = channelId.toByteArray()
        val bytes = byteArrayOf(0x0A, id.size.toByte()) + id +
            byteArrayOf(0x12, 0x02, 0x08, preference.toByte(), 0x18, 0x00, 0x20, 0x04)
        return java.net.URLEncoder.encode(java.util.Base64.getEncoder().encodeToString(bytes), "UTF-8")
    }

    suspend fun setInWatchLater(videoId: String, add: Boolean) = setInPlaylist("WL", videoId, add)

    suspend fun setInPlaylist(playlistId: String, videoId: String, add: Boolean, jar: AccountJar = Account.jar) = withContext(Dispatchers.IO) {
        val action = if (add) JSONObject().put("action", "ACTION_ADD_VIDEO").put("addedVideoId", videoId)
        else JSONObject().put("action", "ACTION_REMOVE_VIDEO_BY_VIDEO_ID").put("removedVideoId", videoId)
        post("browse/edit_playlist", JSONObject().put("playlistId", playlistId).put("actions", JSONArray().put(action)), jar = jar)
        if (playlistId == "WL" && jar === Account.jar) Downloads.onWatchLaterChanged()
        Unit
    }

    /**
     * The account's playlists for [videoId], Watch later first, each saying whether the video is
     * in it: what youtube.com's "Save to…" dialog lists (GitHub issue #12). If that answer can't
     * be read, the Library's playlists stand in, without knowing which hold the video.
     */
    suspend fun saveChoices(videoId: String): List<PlaylistChoice> = withContext(Dispatchers.IO) {
        val answer = post(
            "playlist/get_add_to_playlist",
            JSONObject().put("videoIds", JSONArray().put(videoId)).put("excludeWatchLater", false),
        )
        parseSaveChoices(answer).ifEmpty {
            AppLog.w("Skipii", "playlists: no choices in the Save dialog's answer, using the Library's list")
            playlists().map { PlaylistChoice(it.id, it.title, contains = null, privacy = null) }
        }
    }

    /** A new playlist holding [videoId]; returns its id. [privacy]: PRIVATE, UNLISTED or PUBLIC. */
    suspend fun createPlaylist(title: String, privacy: String, videoId: String): String = withContext(Dispatchers.IO) {
        val answer = post(
            "playlist/create",
            JSONObject().put("title", title).put("privacyStatus", privacy).put("videoIds", JSONArray().put(videoId)),
        )
        answer.optString("playlistId").ifBlank { throw IOException("YouTube didn't create the playlist") }
    }

    /** One video being watched: the tracking URL for its watch-time pings. */
    class WatchSession(val videoId: String, val watchtimeUrl: String, val cpn: String, val jar: AccountJar)

    internal fun playerBody(videoId: String, signatureTimestamp: Int?): JSONObject = JSONObject()
        .put("videoId", videoId)
        .put("contentCheckOk", true)
        .put("racyCheckOk", true)
        .apply {
            if (signatureTimestamp != null) {
                put(
                    "playbackContext",
                    JSONObject().put(
                        "contentPlaybackContext",
                        JSONObject()
                            .put("html5Preference", "HTML5_PREF_WANTS")
                            .put("signatureTimestamp", signatureTimestamp),
                    ),
                )
            }
        }

    /**
     * Fetches the web `player` response for [videoId]. YouTube rejects WEB `player` calls without
     * a current `signatureTimestamp` (`STS`) as `UNPLAYABLE` ("The page needs to be reloaded.")
     * and omits `playbackTracking`, so missing or rejected timestamps trigger one config refresh (#115).
     */
    internal fun fetchPlayer(videoId: String, jar: AccountJar = Account.jar, anonymous: Boolean = false): JSONObject {
        var refreshed = false
        if (jar.signatureTimestamp == null) {
            jar.refreshClientConfig()
            refreshed = true
        }
        val first = post("player", playerBody(videoId, jar.signatureTimestamp), anonymous = anonymous, jar = jar)
        val status = first.optJSONObject("playabilityStatus")?.optString("status")
        val needsRetry = first.optJSONObject("playbackTracking") == null && (status == "UNPLAYABLE" || status == "ERROR")
        if (needsRetry && !refreshed) {
            jar.refreshClientConfig()
            return post("player", playerBody(videoId, jar.signatureTimestamp), anonymous = anonymous, jar = jar)
        }
        return first
    }

    /**
     * Starts watching [videoId] on the account, as the web player does: fetch the signed-in
     * player response and ping its playback URL, which puts the video in watch history.
     * Returns the session for [pingWatchtime], or null if YouTube gave no tracking URLs.
     */
    fun startWatch(videoId: String, jar: AccountJar = Account.jar): WatchSession? {
        val answer = fetchPlayer(videoId, jar = jar)
        val tracking = answer.optJSONObject("playbackTracking")
        if (tracking == null) {
            val ps = answer.optJSONObject("playabilityStatus")
            AppLog.w("Skipii", "watch start for $videoId: no playbackTracking (status=${ps?.optString("status")}, reason=${ps?.optString("reason")})")
            return null
        }
        val cpn = (1..16).map { CPN_ALPHABET[Random.nextInt(CPN_ALPHABET.length)] }.joinToString("")
        val playbackUrl = tracking.optJSONObject("videostatsPlaybackUrl")?.optString("baseUrl")?.ifBlank { null }
        if (playbackUrl != null) {
            ping(playbackUrl, playbackPingQuery(cpn, jar.effectiveGl(), jar.clientVersion), jar)
            WatchHistorySync.noteRecorded()
        } else {
            AppLog.w("Skipii", "watch start for $videoId: playbackTracking had no videostatsPlaybackUrl")
        }
        val watchtime = tracking.optJSONObject("videostatsWatchtimeUrl")?.optString("baseUrl")?.ifBlank { null } ?: return null
        return WatchSession(videoId, watchtime, cpn, jar)
    }

    /**
     * Reports what was played since the last ping: the stretches of the video ([starts] →
     * [ends], seconds), where playback is now ([positionSec]) and how long the session has
     * run ([elapsedSec]). The same parameters the web player sends; YouTube's
     * recommendations are built on this watch time.
     */
    fun pingWatchtime(session: WatchSession, positionSec: Double, starts: List<Double>, ends: List<Double>, playing: Boolean, elapsedSec: Double, final: Boolean) {
        val query = watchtimePingQuery(
            cpn = session.cpn,
            positionSec = positionSec,
            starts = starts,
            ends = ends,
            playing = playing,
            elapsedSec = elapsedSec,
            final = final,
            gl = session.jar.effectiveGl(),
            clientVersion = session.jar.clientVersion,
        )
        ping(session.watchtimeUrl, query, session.jar)
    }

    /** Rewrites `s.youtube.com` to `www.youtube.com` so DNS ad-blockers can't silently drop watch-history pings. */
    internal fun statsPingUrl(base: String, query: String): String {
        val normalized = if (base.startsWith("https://s.youtube.com/")) {
            "https://www.youtube.com/" + base.removePrefix("https://s.youtube.com/")
        } else {
            base
        }
        return normalized + (if ('?' in normalized) "&" else "?") + query
    }

    internal fun playbackPingQuery(cpn: String, gl: String, clientVersion: String, lactMs: Int = Random.nextInt(800, 4000)): String = buildString {
        append("ver=2&cpn=").append(cpn)
        append("&cmt=0.000&rt=0.000&rtn=0&fs=0&volume=100&muted=0")
        append("&lact=").append(lactMs)
        append("&hl=en_US&cr=").append(gl)
        append("&c=WEB&cver=").append(clientVersion)
    }

    internal fun watchtimePingQuery(
        cpn: String,
        positionSec: Double,
        starts: List<Double>,
        ends: List<Double>,
        playing: Boolean,
        elapsedSec: Double,
        final: Boolean,
        gl: String,
        clientVersion: String,
        lactMs: Int = Random.nextInt(800, 4000),
    ): String {
        fun f(x: Double) = String.format(java.util.Locale.US, "%.3f", x)
        val rt = f(elapsedSec)
        return buildString {
            append("ver=2&cpn=").append(cpn)
            append("&cmt=").append(f(positionSec))
            if (starts.isNotEmpty() && starts.size == ends.size) {
                append("&st=").append(starts.joinToString(",") { f(it) })
                append("&et=").append(ends.joinToString(",") { f(it) })
            }
            append("&state=").append(if (playing) "playing" else "paused")
            append("&rt=").append(rt).append("&rtn=").append(rt).append("&rti=").append(elapsedSec.toInt())
            append("&lact=").append(lactMs)
            append("&volume=100&muted=0&fs=0&hl=en_US&cr=").append(gl).append("&c=WEB&cver=").append(clientVersion)
            if (final) append("&final=1")
        }
    }

    private fun ping(base: String, query: String, jar: AccountJar) {
        val request = Request.Builder().url(statsPingUrl(base, query))
            .header("User-Agent", Net.USER_AGENT)
            .header("Cookie", jar.cookieHeader())
            .header("Origin", Account.ORIGIN)
            .header("Referer", Account.ORIGIN + "/")
            .apply {
                jar.authorization()?.let { header("Authorization", it) }
                jar.visitorData?.let { header("X-Goog-Visitor-Id", it) }
                jar.identify(this)
            }
            .header("X-Youtube-Client-Name", "1")
            .header("X-Youtube-Client-Version", jar.clientVersion)
            .build()
        Net.client.newCall(request).execute().use { r ->
            jar.absorbSetCookies(r.headers("Set-Cookie"))
            if (!r.isSuccessful) throw IOException("stats ping ${r.code}")
        }
    }

    private const val CPN_ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"

    // ── Parsing ────────────────────────────────────────────────────────────────

    private val AD_CONTAINERS = setOf(
        "adSlotRenderer",
        "inFeedAdLayoutRenderer",
        "promotedSparklesWebRenderer",
        "displayAdRenderer",
    )

    /**
     * Containers skipped on Home (`FEwhat_to_watch`): injected horizontal shelves (`richSectionRenderer` /
     * `richShelfRenderer` — Breaking news, Top news, Elections, Trending, Featured, Playables, Shorts) and
     * ad slots. Flattening those shelves into the vertical list flooded Home with unrelated news videos (#52 / #97).
     */
    private val HOME_SKIPPED_CONTAINERS = AD_CONTAINERS + setOf(
        "richSectionRenderer",
        "richShelfRenderer",
        "brandVideoShelfRenderer",
    )

    /** Home feed (`FEwhat_to_watch` and its continuations): personalized recommendations only, no editorial/news shelves or ads. */
    internal fun parseHomeFeed(root: JSONObject): FeedPage = parseFeedSkipping(root, HOME_SKIPPED_CONTAINERS)

    /**
     * Pulls every video out of a browse response, whichever renderer YouTube used:
     * the classic videoRenderer family or the newer lockupViewModel. Shorts and ads are skipped.
     */
    internal fun parseFeed(root: JSONObject): FeedPage = parseFeedSkipping(root, AD_CONTAINERS)

    private fun parseFeedSkipping(root: JSONObject, skip: Set<String>): FeedPage {
        val videos = LinkedHashMap<String, VideoItem>()
        var next: String? = null
        root.walkSkipping(skip) { key, obj ->
            when (key) {
                // Members-only videos can't be played (anonymous extraction) and full movies/TV aren't
                // wanted (Derek), so neither is ever shown; live and scheduled streams only while
                // Settings › Playback › Live streams is on (Live.kt).
                "videoRenderer", "gridVideoRenderer", "compactVideoRenderer", "playlistVideoRenderer" ->
                    if (!isMembersOnly(obj) && keepLive(obj) && !isMovie(obj)) parseVideoRenderer(obj)?.let { videos.putIfAbsent(it.id, it) }
                "lockupViewModel" -> if (obj.optString("contentType") == "LOCKUP_CONTENT_TYPE_VIDEO" && !isMembersOnly(obj) && keepLive(obj) && !isMovie(obj)) {
                    parseLockup(obj)?.let { videos.putIfAbsent(it.id, it) }
                }
                // Only the feed's own "load more" item (old and new names); chip filters
                // carry tokens too and must not be mistaken for the next page.
                "continuationItemRenderer", "continuationItemViewModel" ->
                    obj.collectStrings("token").firstOrNull()?.let { next = it }
            }
        }
        return FeedPage(videos.values.toList(), next)
    }

    /**
     * Subscriptions in upload order, newest first (Derek; GitHub #50). YouTube's web feed opens with a
     * "Most relevant" shelf of its own picks (out of date order) before the uploads; that shelf is left
     * out. Each page is then kept newest first by its ages ("3 hours ago"; stable, so videos of the same
     * age keep YouTube's order, and one without an age keeps its place after the one before it).
     */
    internal fun parseSubscriptionsFeed(root: JSONObject): FeedPage {
        root.walk { key, shelf ->
            if (key != "richShelfRenderer" && key != "shelfRenderer") return@walk
            val title = shelf.text("title") ?: shelf.optJSONObject("header")?.collectStrings("content")?.firstOrNull()
            // Emptied in place: walk() goes into it next and finds nothing.
            if (title?.trim().equals(MOST_RELEVANT, ignoreCase = true)) shelf.keys().asSequence().toList().forEach(shelf::remove)
        }
        val page = parseFeed(root)
        // The page's Shorts shelf (#96): shown only with "Shorts from subscriptions" on (FeedFilters).
        val shorts = LinkedHashMap<String, VideoItem>()
        root.walk { key, obj -> if (key == "shortsLockupViewModel" || key == "reelItemRenderer") parseShortLockup(obj)?.let { shorts.putIfAbsent(it.id, it) } }
        var last = 0L
        val ages = page.videos.associate { v -> v.id to (NewVideos.ageMs(v.uploaded) ?: last).also { last = it } }
        return page.copy(videos = page.videos.sortedBy { ages[it.id] }, shorts = shorts.values.toList())
    }

    private const val MOST_RELEVANT = "Most relevant"

    /**
     * Home's category chips: `feedFilterChipBarRenderer` (the grid's header) → `chipCloudChipRenderer`
     * {text, isSelected, navigationEndpoint.continuationCommand.token}, as captured 2026-11-02;
     * the view-model form (`chipBarViewModel` → `chipViewModel` {text, selected,
     * tapCommand.innertubeCommand.continuationCommand.token}) is read too in case Home moves to it.
     * The selected chip is the feed already shown ("All"), so its token is null. Chips that load
     * nothing by continuation (a drop-down, a link elsewhere) are left out, and so are
     * [SKIPPED_CHIPS]. YouTube is always asked in English, so the titles are stable keys.
     */
    internal fun parseHomeChips(root: JSONObject): List<FeedChip> =
        parseHomeChipsRaw(root).filterNot { isSkippedChipTitle(it.title) }

    /**
     * Merges Home chips from an English response ([enRoot]) and a localized one ([localRoot]):
     * keeps [localRoot]'s translated chip titles (falling back to [enRoot] if [localRoot] had
     * none), drops [SKIPPED_CHIPS] by matching their language-independent token keys (plus
     * [LIVE_CHIP_KEY] when live streams are off), and prefers [enRoot]'s matching token when both
     * responses carried the chip so tapping it reads from the same feed snapshot.
     */
    internal fun localizedHomeChips(enRoot: JSONObject, localRoot: JSONObject): List<FeedChip> {
        val enRaw = parseHomeChipsRaw(enRoot)
        val localRaw = parseHomeChipsRaw(localRoot)
        val enFiltered = enRaw.filterNot { isSkippedChipTitle(it.title) }
        if (localRaw.isEmpty()) return enFiltered

        val skippedKeys = enRaw.filter { isSkippedChipTitle(it.title) }.mapNotNull { chipKey(it.token) }.toSet()
        val enTokens = enFiltered.mapNotNull { c -> chipKey(c.token)?.let { it to c.token } }.toMap()

        val out = localRaw.mapNotNull { chip ->
            if (isSkippedChipTitle(chip.title)) return@mapNotNull null
            val key = chipKey(chip.token)
            if (key != null && key in skippedKeys) return@mapNotNull null
            if (!LiveSetting.show && key == LIVE_CHIP_KEY) return@mapNotNull null
            val token = if (chip.token == null) null else (key?.let(enTokens::get) ?: chip.token)
            FeedChip(chip.title, token)
        }
        return out.ifEmpty { enFiltered }
    }

    private fun parseHomeChipsRaw(root: JSONObject): List<FeedChip> {
        val out = mutableListOf<FeedChip>()
        fun add(title: String?, selected: Boolean, token: String?) {
            val name = title?.trim()?.ifBlank { null } ?: return
            if (out.any { it.title == name }) return
            when {
                selected -> out += FeedChip(name, null)
                token != null -> out += FeedChip(name, token)
            }
        }
        fun tokenOf(command: JSONObject?) = command?.optJSONObject("continuationCommand")?.optString("token")?.ifBlank { null }
        val bar = root.findObject("feedFilterChipBarRenderer")
        if (bar != null) {
            bar.walk { key, chip ->
                if (key == "chipCloudChipRenderer") add(chip.text("text"), chip.optBoolean("isSelected"), tokenOf(chip.optJSONObject("navigationEndpoint")))
            }
            return out
        }
        val grid = root.findObject("richGridRenderer")?.optJSONObject("header")?.optJSONObject("chipBarViewModel") ?: return out
        grid.walk { key, chip ->
            if (key != "chipViewModel" || chip.optString("displayType").endsWith("DROP_DOWN")) return@walk
            add(chip.optString("text"), chip.optBoolean("selected"), tokenOf(chip.optJSONObject("tapCommand")?.optJSONObject("innertubeCommand")))
        }
        return out
    }

    private fun isSkippedChipTitle(title: String) = SKIPPED_CHIPS.any { it.equals(title, ignoreCase = true) }

    /**
     * Language-independent identity of a Home chip continuation token: built-in categories carry a
     * numeric filter id (`kind:4` = Live, `kind:15` = Music, `kind:1` = Recently uploaded…), while
     * personalized topics carry a Knowledge Graph MID (`mid:/m/05bt6j`…). Null for the selected
     * chip or unrecognized tokens.
     */
    internal fun chipKey(token: String?): String? {
        if (token.isNullOrBlank()) return null
        val outer = decodeTokenBase64(token)?.let(::protoFields) ?: return null
        for ((_, wt, v) in outer) {
            if (wt != 2) continue
            val level2 = protoFields(v as ByteArray)
            val innerB64 = level2.firstOrNull { it.first == 3 && it.second == 2 }?.third as? ByteArray ?: continue
            val inner = decodeTokenBase64(String(innerB64, Charsets.US_ASCII))?.let(::protoFields) ?: continue
            val filter = inner.firstOrNull { it.first == 49 && it.second == 2 }?.third as? ByteArray ?: continue
            val chipB64 = protoFields(filter).firstOrNull { it.first == 6 && it.second == 2 }?.third as? ByteArray ?: continue
            val chip = decodeTokenBase64(String(chipB64, Charsets.US_ASCII))?.let(::protoFields) ?: continue
            for ((cfn, cwt, cv) in chip) {
                if (cfn == 1 && cwt == 2) {
                    val mid = protoFields(cv as ByteArray).firstOrNull { it.first == 1 && it.second == 2 }?.third as? ByteArray
                    if (mid != null) return "mid:${String(mid, Charsets.UTF_8)}"
                }
                if (cfn == 2 && cwt == 2) {
                    val kind = protoFields(cv as ByteArray).firstOrNull { it.first == 1 && it.second == 0 }?.third as? Long
                    if (kind != null) return "kind:$kind"
                }
            }
            // Any other identifying field (excluding field 3 = localized text, field 9 = bar index).
            val other = chip.firstOrNull { it.first != 3 && it.first != 9 }
            if (other != null) {
                val repr = when (val o = other.third) {
                    is ByteArray -> o.joinToString("") { "%02x".format(it) }
                    else -> o.toString()
                }
                return "f${other.first}:$repr"
            }
        }
        return null
    }

    private fun decodeTokenBase64(raw: String): ByteArray? = runCatching {
        val s = raw.replace("%2B", "+", ignoreCase = true)
            .replace("%2F", "/", ignoreCase = true)
            .replace("%3D", "=", ignoreCase = true)
            .replace('-', '+')
            .replace('_', '/')
            .trimEnd('=')
        val padded = s + "=".repeat((4 - s.length % 4) % 4)
        java.util.Base64.getDecoder().decode(padded)
    }.getOrNull()

    private fun protoFields(bytes: ByteArray): List<Triple<Int, Int, Any>> {
        val out = mutableListOf<Triple<Int, Int, Any>>()
        var i = 0
        fun varint(): Long? {
            var v = 0L; var shift = 0
            while (i < bytes.size && shift < 64) {
                val b = bytes[i++].toInt() and 0xff
                v = v or ((b and 0x7f).toLong() shl shift)
                if ((b and 0x80) == 0) return v
                shift += 7
            }
            return null
        }
        while (i < bytes.size) {
            val tag = varint() ?: break
            val field = (tag ushr 3).toInt()
            when ((tag and 7L).toInt()) {
                0 -> out += Triple(field, 0, varint() ?: break)
                1 -> { if (i + 8 > bytes.size) break; i += 8 }
                2 -> {
                    val len = varint()?.toInt() ?: break
                    if (len < 0 || i + len > bytes.size) break
                    out += Triple(field, 2, bytes.copyOfRange(i, i + len))
                    i += len
                }
                5 -> { if (i + 4 > bytes.size) break; i += 4 }
                else -> break
            }
        }
        return out
    }

    /** Built-in filter id of YouTube's "Live" Home chip (language-independent). */
    private const val LIVE_CHIP_KEY = "kind:4"

    /**
     * Home chips Skipii can't fill: "Your custom feed" is a prompt box with no videos (Derek,
     * 6632.png), and "Live" (all live streams) only while live streams are turned off (6633.png; Live.kt).
     */
    private val SKIPPED_CHIPS get() = if (LiveSetting.show) listOf("Your custom feed") else listOf("Your custom feed", "Live")

    /**
     * A channel page (its Home tab selected): `twoColumnBrowseResultsRenderer.tabs[].tabRenderer`
     * {title, endpoint.browseEndpoint.params} for each tab, and the Home tab's sections:
     * `channelVideoPlayerRenderer` (the featured video), `shelfRenderer` (title, items in
     * `content`, "See all" in `endpoint`) and `reelShelfRenderer` (Shorts). Captured anonymously
     * 2026-11-04. Shelves with nothing playable (Posts) are left out.
     */
    internal fun parseChannelHome(root: JSONObject, channelId: String): ChannelHome {
        val tabs = LinkedHashMap<ChannelTab, String>()
        var homeContent: JSONObject? = null
        val list = root.optJSONObject("contents")?.optJSONObject("twoColumnBrowseResultsRenderer")?.optJSONArray("tabs")
        for (i in 0 until (list?.length() ?: 0)) {
            val tab = list?.optJSONObject(i)?.optJSONObject("tabRenderer") ?: continue
            val kind = ChannelTab.entries.firstOrNull { it.title.equals(tab.optString("title"), ignoreCase = true) } ?: continue
            val params = tab.optJSONObject("endpoint")?.optJSONObject("browseEndpoint")?.optString("params")?.ifBlank { null } ?: continue
            tabs.putIfAbsent(kind, params)
            if (kind == ChannelTab.Home) homeContent = tab.optJSONObject("content")
        }
        var featured: VideoItem? = null
        val shelves = mutableListOf<ChannelShelf>()
        homeContent?.walk { key, obj ->
            when (key) {
                "channelVideoPlayerRenderer" -> if (featured == null) featured = parseFeatured(obj)
                "shelfRenderer", "reelShelfRenderer" -> parseShelf(obj, key == "reelShelfRenderer", channelId, tabs.keys)?.let(shelves::add)
            }
        }
        return ChannelHome(tabs, featured, shelves)
    }

    private fun parseFeatured(o: JSONObject): VideoItem? {
        val id = o.optString("videoId").takeIf { it.length == 11 } ?: return null
        return VideoItem(
            id = id,
            title = o.text("title") ?: return null,
            channel = "", channelUrl = null,
            thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            avatar = null, durationSec = 0,
            views = parseViews(o.text("viewCountText")),
            uploaded = o.text("publishedTimeText"),
        )
    }

    private fun parseShelf(o: JSONObject, reel: Boolean, channelId: String, tabs: Set<ChannelTab>): ChannelShelf? {
        val title = o.text("title")?.trim()?.ifBlank { null } ?: return null
        val videos = LinkedHashMap<String, VideoItem>()
        val shorts = LinkedHashMap<String, VideoItem>()
        val playlists = LinkedHashMap<String, PlaylistRef>()
        val channels = LinkedHashMap<String, ChannelRef>()
        (o.optJSONObject("content") ?: o).walk { key, obj ->
            when (key) {
                "videoRenderer", "gridVideoRenderer" ->
                    if (!isMembersOnly(obj) && keepLive(obj) && !isMovie(obj)) parseVideoRenderer(obj)?.let { videos.putIfAbsent(it.id, it) }
                "lockupViewModel" -> when (obj.optString("contentType")) {
                    "LOCKUP_CONTENT_TYPE_VIDEO" -> if (!isMembersOnly(obj) && keepLive(obj) && !isMovie(obj)) parseLockup(obj)?.let { videos.putIfAbsent(it.id, it) }
                    else -> playlistOf(key, obj)?.let { playlists.putIfAbsent(it.id, it) }
                }
                "shortsLockupViewModel", "reelItemRenderer" -> parseShortLockup(obj)?.let { shorts.putIfAbsent(it.id, it) }
                "gridPlaylistRenderer", "playlistRenderer" -> playlistOf(key, obj)?.let { playlists.putIfAbsent(it.id, it) }
                "gridChannelRenderer", "channelRenderer" -> obj.optString("channelId").takeIf { it.startsWith("UC") }?.let { id ->
                    channels.putIfAbsent(id, ChannelRef(id, obj.text("title") ?: "", obj.thumbnails()?.lastOrNull()?.let(::absoluteUrl)))
                }
            }
        }
        if (videos.isEmpty() && shorts.isEmpty() && playlists.isEmpty() && channels.isEmpty()) return null
        val browse = o.optJSONObject("endpoint")?.optJSONObject("browseEndpoint")
        val target = browse?.optString("browseId").orEmpty()
        val targetTab = tabOfParams(browse?.optString("params"))
        val link = when {
            target.startsWith("VL") -> ShelfLink.Playlist(PlaylistRef(target.removePrefix("VL"), title, videos.values.firstOrNull()?.thumbnail, null))
            target == channelId && targetTab != null && targetTab in tabs -> ShelfLink.Tab(targetTab)
            target.isBlank() && title.equals("Videos", ignoreCase = true) && ChannelTab.Videos in tabs -> ShelfLink.Tab(ChannelTab.Videos)
            reel && ChannelTab.Shorts in tabs -> ShelfLink.Tab(ChannelTab.Shorts)
            else -> null
        }
        return ChannelShelf(title, videos.values.toList(), shorts.values.toList(), playlists.values.toList(), channels.values.toList(), link)
    }

    /**
     * Which tab a channel browse's params open: they're a protobuf whose field 2 is the tab's
     * name ("videos", "shorts", "playlists"…), base64 (sometimes URL-safe, sometimes %-escaped).
     */
    internal fun tabOfParams(params: String?): ChannelTab? {
        val raw = params?.let { java.net.URLDecoder.decode(it, "UTF-8") }?.ifBlank { null } ?: return null
        val bytes = runCatching { java.util.Base64.getDecoder().decode(raw.replace('-', '+').replace('_', '/').trimEnd('=').let { it + "=".repeat((4 - it.length % 4) % 4) }) }
            .getOrNull() ?: return null
        if (bytes.size < 2 || bytes[0] != 0x12.toByte() || bytes[1] + 2 > bytes.size) return null
        return when (String(bytes, 2, bytes[1].toInt())) {
            "videos" -> ChannelTab.Videos
            "shorts" -> ChannelTab.Shorts
            "playlists" -> ChannelTab.Playlists
            "featured" -> ChannelTab.Home
            else -> null
        }
    }

    /** A channel's Shorts tab page: its `shortsLockupViewModel`s and the next page's token. */
    internal fun parseChannelShorts(root: JSONObject): FeedPage {
        val shorts = LinkedHashMap<String, VideoItem>()
        root.walk { key, obj -> if (key == "shortsLockupViewModel" || key == "reelItemRenderer") parseShortLockup(obj)?.let { shorts.putIfAbsent(it.id, it) } }
        return FeedPage(shorts.values.toList(), parseFeed(root).next)
    }

    /**
     * A short's tile: `shortsLockupViewModel` {onTap…reelWatchEndpoint.videoId, overlayMetadata
     * {primaryText = title, secondaryText = "739K views"}, thumbnailViewModel (9:16)}; or the older
     * `reelItemRenderer` {videoId, headline, viewCountText, thumbnail}.
     */
    private fun parseShortLockup(o: JSONObject): VideoItem? {
        val reel = o.optJSONObject("onTap")?.optJSONObject("innertubeCommand")?.optJSONObject("reelWatchEndpoint")
        val id = (reel?.optString("videoId") ?: o.optString("videoId")).takeIf { it.length == 11 } ?: return null
        val meta = o.optJSONObject("overlayMetadata")
        val title = meta?.optJSONObject("primaryText")?.optString("content")?.ifBlank { null } ?: o.text("headline") ?: return null
        val views = meta?.optJSONObject("secondaryText")?.optString("content")?.ifBlank { null } ?: o.text("viewCountText")
        val frame = (o.optJSONObject("thumbnailViewModel") ?: o.optJSONObject("thumbnail"))?.collectStrings("url")?.firstOrNull()
        return VideoItem(
            id = id, title = title, channel = "", channelUrl = null,
            thumbnail = frame?.let(::absoluteUrl) ?: "https://i.ytimg.com/vi/$id/oar2.jpg",
            avatar = null, durationSec = 0, views = parseViews(views), uploaded = null,
        )
    }

    /**
     * A live or upcoming stream (Skipii plays neither, as search already drops them). Lockups: a
     * LIVE badge on the THUMBNAIL ("LIVE" / "Now playing"); an avatar's `liveData` only means the
     * channel is live now and its other videos play fine. Older renderers: BADGE_STYLE_TYPE_LIVE_NOW,
     * the time overlay styled LIVE / UPCOMING, or `upcomingEventData` (the markers NewPipe reads).
     */
    /** Shown at all: not a live / scheduled stream, or live streams are turned on (Settings › Playback). */
    internal fun keepLive(o: JSONObject): Boolean = LiveSetting.show || !isLive(o)

    /**
     * A scheduled stream or premiere (still to come): `upcomingEventData` {startTime} (captured 2026-11-27 on YouTube's
     * Live channel, live_upcoming.json), the time overlay styled UPCOMING, or a lockup's UPCOMING badge.
     */
    internal fun isUpcoming(o: JSONObject): Boolean =
        o.has("upcomingEventData") || o.collectStrings("style").any { it == "UPCOMING" } ||
            o.optJSONObject("contentImage")?.collectStrings("text")?.any { it.equals("UPCOMING", ignoreCase = true) } == true

    internal fun isLive(o: JSONObject): Boolean {
        if (o.has("upcomingEventData")) return true
        if (o.collectStrings("style").any { it == "BADGE_STYLE_TYPE_LIVE_NOW" || it == "LIVE" || it == "UPCOMING" }) return true
        val image = o.optJSONObject("contentImage") ?: return false
        return image.collectStrings("badgeStyle").any { it == "THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE" } ||
            image.collectStrings("text").any { it.equals("UPCOMING", ignoreCase = true) }
    }

    /** YouTube's "Members only" badge: BADGE_MEMBERS_ONLY (lockups) / BADGE_STYLE_TYPE_MEMBERS_ONLY (older renderers). */
    internal fun isMembersOnly(o: JSONObject): Boolean =
        o.collectStrings("badgeStyle").any { it.contains("MEMBERS_ONLY") } ||
            o.collectStrings("style").any { it == "BADGE_STYLE_TYPE_MEMBERS_ONLY" }

    /**
     * Full movies and TV (Primetime Channels like HBO Max / Shudder, YouTube Movies): a paid-offer
     * badge ("Try now", "Buy or rent") or a content rating (R, PG-13, TV-MA), which ordinary
     * uploads never carry. Older renderers: BADGE_STYLE_TYPE_YPC / BADGE_STYLE_TYPE_MEDIA;
     * lockups: a BADGE_DEFAULT whose text is the rating (not every movie has one) or a
     * BADGE_COMMERCE offer — ordinary uploads use that style only for "Fundraiser".
     */
    internal fun isMovie(o: JSONObject): Boolean {
        if (o.collectStrings("style").any { it == "BADGE_STYLE_TYPE_YPC" || it == "BADGE_STYLE_TYPE_MEDIA" }) return true
        var movie = false
        o.walk { key, badge ->
            if (key != "badgeViewModel") return@walk
            val text = badge.optString("badgeText")
            if (CONTENT_RATING.matches(text) ||
                (badge.optString("badgeStyle") == "BADGE_COMMERCE" && !text.equals("Fundraiser", ignoreCase = true))
            ) movie = true
        }
        return movie
    }

    private val COUNT_PART = Regex("^(?:[\\d.,]+\\s*[KMB]?|No)\\s+(?:views?|watching|waiting)\\b", RegexOption.IGNORE_CASE)

    private val CONTENT_RATING = Regex("^(G|PG|PG-13|R|NC-17|NR|TV-(Y|Y7|G|PG|14|MA))$")

    private fun parseVideoRenderer(o: JSONObject): VideoItem? {
        val id = o.optString("videoId").ifBlank { return null }
        val live = isLive(o)
        val upcoming = live && isUpcoming(o)
        val byline = o.optJSONObject("ownerText") ?: o.optJSONObject("shortBylineText") ?: o.optJSONObject("longBylineText")
        val channelRun = byline?.optJSONArray("runs")?.optJSONObject(0)
        val channelId = channelRun?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId")
        val duration = o.text("lengthText")
            ?: o.optString("lengthSeconds").toLongOrNull()?.let { formatDuration(it * 1000) }
            ?: o.optJSONArray("thumbnailOverlays")?.let { arr ->
                (0 until arr.length()).firstNotNullOfOrNull { arr.optJSONObject(it)?.optJSONObject("thumbnailOverlayTimeStatusRenderer")?.let { r -> r.text("text") } }
            }
        // playlistVideoRenderer packs "views • age" into videoInfo runs.
        val infoRuns = o.optJSONObject("videoInfo")?.optJSONArray("runs")?.let { runs ->
            (0 until runs.length()).map { runs.optJSONObject(it).optString("text") }.filter { it.isNotBlank() && it.trim() != "•" }
        }.orEmpty()
        val avatar = o.optJSONObject("channelThumbnailSupportedRenderers")
            ?.optJSONObject("channelThumbnailWithLinkRenderer")?.thumbnails()?.lastOrNull()
            ?: o.optJSONObject("channelThumbnail")?.thumbnails()?.lastOrNull()
        val durationSec = if (live) 0L else parseDuration(duration)
        return VideoItem(
            id = id,
            title = o.text("title") ?: return null,
            channel = channelRun?.optString("text").orEmpty(),
            channelUrl = channelId?.takeIf { it.startsWith("UC") }?.let { "https://www.youtube.com/channel/$it" },
            thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            avatar = avatar?.let(::absoluteUrl),
            durationSec = durationSec,
            views = parseViews(o.text("viewCountText") ?: o.text("shortViewCountText") ?: infoRuns.firstOrNull { it.contains("view") || it.contains("watching") || it.contains("waiting") }),
            uploaded = if (live) null else o.text("publishedTimeText") ?: infoRuns.firstOrNull { it.contains("ago") },
            feedback = feedbackOf(o),
            live = live && !upcoming,
            upcoming = upcoming,
            startsAt = o.optJSONObject("upcomingEventData")?.optString("startTime")?.toLongOrNull() ?: 0L,
            resumeSec = if (live) 0L else resumeSecOf(o, id, durationSec),
        )
    }

    private fun parseLockup(o: JSONObject): VideoItem? {
        val id = o.optString("contentId").ifBlank { return null }
        val meta = o.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return null
        val title = meta.optJSONObject("title")?.optString("content")?.ifBlank { null } ?: return null
        // metadataRows: [ [channel], [views, age] ] as text parts.
        val parts = mutableListOf<String>()
        meta.optJSONObject("metadata")?.optJSONObject("contentMetadataViewModel")?.optJSONArray("metadataRows")?.let { rows ->
            for (r in 0 until rows.length()) {
                val ps = rows.optJSONObject(r)?.optJSONArray("metadataParts") ?: continue
                for (p in 0 until ps.length()) ps.optJSONObject(p)?.optJSONObject("text")?.optString("content")?.ifBlank { null }?.let(parts::add)
            }
        }
        val avatar = meta.optJSONObject("image")?.collectStrings("url")?.firstOrNull()
        val duration = o.optJSONObject("contentImage")?.collectStrings("text")?.firstOrNull { DURATION.matches(it) }
        val live = isLive(o)
        val upcoming = live && isUpcoming(o)
        // A live card says "8.5K watching" (or "… watching now"), a scheduled one "11 waiting" (and maybe "Scheduled for …").
        // A count is a number then the word, so a channel called "The View" or "Birdwatching" stays the channel (Neon).
        fun isCount(p: String) = COUNT_PART.containsMatchIn(p.trim())
        val durationSec = if (live) 0L else parseDuration(duration)
        return VideoItem(
            id = id,
            title = title,
            channel = parts.firstOrNull { !isCount(it) && !it.contains("ago") && !it.startsWith("Scheduled for") && !it.startsWith("Premieres") }.orEmpty(),
            channelUrl = o.collectStrings("browseId").firstOrNull { it.startsWith("UC") }?.let { "https://www.youtube.com/channel/$it" },
            thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            avatar = avatar?.let(::absoluteUrl),
            durationSec = durationSec,
            views = parseViews(parts.firstOrNull { isCount(it) }),
            uploaded = if (live) null else parts.firstOrNull { it.contains("ago") },
            feedback = feedbackOf(o),
            live = live && !upcoming,
            upcoming = upcoming,
            resumeSec = if (live) 0L else resumeSecOf(o, id, durationSec),
        )
    }

    /**
     * Where YouTube says video [id] was left off (seconds), or 0 if unwatched / near either end / finished.
     * Prefers `watchEndpoint.startTimeSeconds` (exact, on History and partially watched cards), else
     * `thumbnailOverlayResumePlaybackRenderer.percentDurationWatched` or `thumbnailOverlayProgressBarViewModel`.
     */
    internal fun resumeSecOf(o: JSONObject, id: String, durationSec: Long): Long {
        var startSec = 0L
        var percent = 0
        o.walk { key, obj ->
            when (key) {
                "watchEndpoint" -> {
                    val target = obj.optString("videoId")
                    if (target.isEmpty() || target == id) {
                        val s = obj.optLong("startTimeSeconds", 0L)
                        if (s > 0L && startSec == 0L) startSec = s
                    }
                }
                "thumbnailOverlayResumePlaybackRenderer" -> {
                    val p = obj.optInt("percentDurationWatched", 0)
                    if (p > 0 && percent == 0) percent = p
                }
                "thumbnailOverlayProgressBarViewModel" -> {
                    val p = obj.optInt("startPercent", 0).takeIf { it > 0 } ?: obj.optInt("percentDurationWatched", 0)
                    if (p > 0 && percent == 0) percent = p
                }
            }
        }
        if (percent >= 95) return 0L
        val sec = when {
            startSec > 0L -> startSec
            percent in 1..94 && durationSec > 0L -> (durationSec * percent) / 100L
            else -> 0L
        }
        if (sec < 10L) return 0L
        if (durationSec > 0L && sec > durationSec - 10L) return 0L
        return sec
    }

    /**
     * A card's "Not interested" and "Don't recommend channel" (#16): items of its ⋮ menu that carry a
     * feedbackEndpoint — a lockup's sheet (listItemViewModel) or an older renderer's menuServiceItemRenderer.
     * Known by YouTube's icon (NOT_INTERESTED / REMOVE), else by the English label (hl=en). Signed out, the
     * menu holds only Add to queue and Share, so cards have none.
     */
    internal fun feedbackOf(o: JSONObject): CardFeedback? {
        var notInterested: String? = null
        var dontRecommend: String? = null
        o.walk { key, item ->
            val label: String?
            val icon: String?
            val endpoint: JSONObject?
            when (key) {
                "listItemViewModel" -> {
                    label = item.optJSONObject("title")?.optString("content")
                    icon = item.optJSONObject("leadingImage")?.collectStrings("imageName")?.firstOrNull()
                    endpoint = item.optJSONObject("rendererContext")?.optJSONObject("commandContext")?.optJSONObject("onTap")
                        ?.optJSONObject("innertubeCommand")?.optJSONObject("feedbackEndpoint")
                }
                "menuServiceItemRenderer" -> {
                    label = item.text("text")
                    icon = item.optJSONObject("icon")?.optString("iconType")
                    endpoint = item.optJSONObject("serviceEndpoint")?.optJSONObject("feedbackEndpoint")
                }
                else -> return@walk
            }
            val token = endpoint?.optString("feedbackToken")?.ifBlank { null } ?: return@walk
            val words = label.orEmpty().replace('\u2019', '\'')
            when {
                icon == "NOT_INTERESTED" || words.equals("Not interested", ignoreCase = true) -> if (notInterested == null) notInterested = token
                icon == "REMOVE" || words.startsWith("Don't recommend", ignoreCase = true) -> if (dontRecommend == null) dontRecommend = token
            }
        }
        return if (notInterested == null && dontRecommend == null) null else CardFeedback(notInterested, dontRecommend)
    }

    /** Sends a card's feedback token (Not interested / Don't recommend channel) to the account. */
    suspend fun sendFeedback(token: String) = withContext(Dispatchers.IO) {
        val answer = post(
            "feedback",
            JSONObject()
                .put("feedbackTokens", JSONArray().put(token))
                .put("isFeedbackTokenUnencrypted", false)
                .put("shouldMerge", false),
        )
        val processed = answer.optJSONArray("feedbackResponses")?.optJSONObject(0)?.optBoolean("isProcessed", true) ?: true
        check(processed) { "feedback not processed" }
    }

    private val DURATION = Regex("^\\d{1,2}(:\\d{2}){1,2}$")

    private fun parseDuration(text: String?): Long {
        val t = text?.trim() ?: return 0
        if (!DURATION.matches(t)) return 0
        return t.split(':').fold(0L) { acc, part -> acc * 60 + (part.toLongOrNull() ?: 0) }
    }

    /** "1,234,567 views", "1.2M views", "No views" → count, or -1 when unknown. */
    internal fun parseViews(text: String?): Long {
        val t = text?.lowercase()?.replace(",", "")?.trim() ?: return -1
        if (t.startsWith("no ")) return 0
        val m = Regex("([\\d.]+)\\s*([kmb]?)").find(t) ?: return -1
        val n = m.groupValues[1].toDoubleOrNull() ?: return -1
        val mult = when (m.groupValues[2]) { "k" -> 1e3; "m" -> 1e6; "b" -> 1e9; else -> 1.0 }
        return (n * mult).toLong()
    }

    private fun absoluteUrl(url: String) = if (url.startsWith("//")) "https:$url" else url
}

// ── JSON helpers ───────────────────────────────────────────────────────────────

/** Depth-first visit of every object-valued key in the tree. */
internal fun JSONObject.walk(visit: (key: String, obj: JSONObject) -> Unit) {
    val keys = keys()
    while (keys.hasNext()) {
        val k = keys.next()
        when (val v = opt(k)) {
            is JSONObject -> { visit(k, v); v.walk(visit) }
            is JSONArray -> v.walkArray(visit)
        }
    }
}

private fun JSONArray.walkArray(visit: (key: String, obj: JSONObject) -> Unit) {
    for (i in 0 until length()) {
        when (val v = opt(i)) {
            is JSONObject -> v.walk(visit)
            is JSONArray -> v.walkArray(visit)
        }
    }
}

/** Depth-first visit of every object-valued key, without descending into any key in [skip]. */
internal fun JSONObject.walkSkipping(skip: Set<String>, visit: (key: String, obj: JSONObject) -> Unit) {
    val keys = keys()
    while (keys.hasNext()) {
        val k = keys.next()
        if (k in skip) continue
        when (val v = opt(k)) {
            is JSONObject -> { visit(k, v); v.walkSkipping(skip, visit) }
            is JSONArray -> v.walkArraySkipping(skip, visit)
        }
    }
}

private fun JSONArray.walkArraySkipping(skip: Set<String>, visit: (key: String, obj: JSONObject) -> Unit) {
    for (i in 0 until length()) {
        when (val v = opt(i)) {
            is JSONObject -> v.walkSkipping(skip, visit)
            is JSONArray -> v.walkArraySkipping(skip, visit)
        }
    }
}

/** Every JSONObject in the tree, including objects that sit directly in arrays (which [walk] skips). */
internal fun JSONObject.forEachObject(visit: (JSONObject) -> Unit) {
    visit(this)
    val keys = keys()
    while (keys.hasNext()) {
        when (val v = opt(keys.next())) {
            is JSONObject -> v.forEachObject(visit)
            is JSONArray -> v.forEachObjectInArray(visit)
        }
    }
}

private fun JSONArray.forEachObjectInArray(visit: (JSONObject) -> Unit) {
    for (i in 0 until length()) {
        when (val v = opt(i)) {
            is JSONObject -> v.forEachObject(visit)
            is JSONArray -> v.forEachObjectInArray(visit)
        }
    }
}

/** The first object stored under [key] anywhere below this one (depth first, as [walk] visits). */
internal fun JSONObject.findObject(key: String): JSONObject? {
    var found: JSONObject? = null
    walk { k, o -> if (found == null && k == key) found = o }
    return found
}

/** YouTube text: {"simpleText": "..."} or {"runs": [{"text": "..."}]}. */
internal fun JSONObject.text(key: String): String? {
    val o = optJSONObject(key) ?: return optString(key).ifBlank { null }
    o.optString("simpleText").ifBlank { null }?.let { return it }
    o.optString("content").ifBlank { null }?.let { return it }
    val runs = o.optJSONArray("runs") ?: return null
    return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }.ifBlank { null }
}

/** URLs from {"thumbnail": {"thumbnails": [...]}} or {"thumbnails": [...]}, smallest first. */
internal fun JSONObject.thumbnails(): List<String>? {
    val arr = optJSONObject("thumbnail")?.optJSONArray("thumbnails") ?: optJSONArray("thumbnails") ?: return null
    return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("url")?.ifBlank { null } }
}

private fun JSONObject.firstImageSource(): String? = collectStrings("url").firstOrNull { it.contains("ytimg") || it.contains("ggpht") }

/** Every string value stored under [field] anywhere below this object. */
internal fun JSONObject.collectStrings(field: String): List<String> {
    val out = mutableListOf<String>()
    fun visitObj(o: JSONObject) {
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            when (val v = o.opt(k)) {
                is String -> if (k == field && v.isNotBlank()) out += v
                is JSONObject -> visitObj(v)
                is JSONArray -> for (i in 0 until v.length()) (v.opt(i) as? JSONObject)?.let(::visitObj)
            }
        }
    }
    visitObj(this)
    return out
}

/** The Save dialog's playlists (`playlistAddToOptionRenderer`s, Watch later among them). */
internal fun parseSaveChoices(answer: JSONObject): List<PlaylistChoice> {
    val out = LinkedHashMap<String, PlaylistChoice>()
    answer.walk { key, obj ->
        if (key != "playlistAddToOptionRenderer") return@walk
        val id = obj.optString("playlistId").ifBlank { return@walk }
        out.getOrPut(id) {
            PlaylistChoice(
                id = id,
                title = obj.text("title") ?: "",
                contains = when (obj.optString("containsSelectedVideos")) {
                    "ALL" -> true
                    "NONE" -> false
                    else -> null
                },
                privacy = obj.optString("privacy").ifBlank { null },
            )
        }
    }
    return out.values.toList()
}
