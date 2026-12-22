package com.decio.skipii

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * "Sign in to confirm you're not a bot": on some networks (shared mobile addresses, VPNs, or
 * Wi-Fi IPs after bursts of anonymous requests) YouTube refuses the extractor's anonymous ANDROID
 * player request, and the extractor gives up. The check is per client as well as per address, and
 * that ANDROID answer only ever supplies the video's details: its formats are SABR-only (no URLs),
 * so every stream Skipii plays comes from the extractor's second request, as VISIONOS.
 *
 * So when ANDROID is refused, VISIONOS is asked for the same details — with its own VISIONOS
 * visitor id (never reusing the refused ANDROID one) — and its answer stands in, minus its stream
 * URLs, leaving the ANDROID slot exactly as it normally is. The streams still come from the
 * extractor's own VISIONOS request, as on any other network. (Its links also serve whole files;
 * ANDROID_VR and IOS links 403 on deep seeks without a proof-of-origin token, so they're no use
 * here.)
 *
 * When NewPipeExtractor 0.26.5's own VISIONOS 1.02 request is refused, we clear any cached
 * visitor ids and try once with VISIONOS 1.04 (NewPipeExtractor 0.27.1's updated client) and a
 * freshly minted visitor id before noting the refusal for [BotCheck]. We also cache `/visitor_id`
 * responses per `(host, clientName)` while healthy — cutting per-video anonymous InnerTube
 * traffic by 3 requests/video — and clear them immediately on any bot check or network change.
 */
object PlayerFallback {
    internal const val CLIENT_NAME = "VISIONOS"
    internal const val CLIENT_VERSION = "1.04"
    internal const val DEVICE_MODEL = "RealityDevice17,1"
    internal const val OS_VERSION = "26.6.0.23O770"
    internal const val USER_AGENT = "com.google.ios.youtube/1.04 (RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X)"

    private const val VISITOR_CACHE_TTL_MS = 15 * 60 * 1000L

    private data class CachedVisitor(val body: String, val storedAt: Long)

    private val visitorResponses = ConcurrentHashMap<String, CachedVisitor>()
    @Volatile private var cachedVisionOsVisitor: String? = null
    @Volatile private var cachedVisionOsVisitorAt = 0L

    /** Monotonic clock in ms; overridable in unit tests. */
    internal var nowMs: () -> Long = { System.nanoTime() / 1_000_000L }

    /** The extractor's ANDROID player request (it goes through the shorts "reel" endpoint). */
    private fun isReel(url: String) = "/youtubei/v1/reel/reel_item_watch" in url

    /** The extractor's own VISIONOS player request, the one every stream link comes from. */
    private fun isVisionOs(url: String) = "youtubei.googleapis.com/youtubei/v1/player" in url

    /** YouTube's anonymous visitor-id minting endpoint, called 3× per extraction by NewPipe 0.26.5. */
    fun isVisitorId(url: String) = "/youtubei/v1/visitor_id" in url

    fun handles(url: String) = isReel(url) || isVisionOs(url)

    /** Drops cached visitor ids (network changed, manual retry, or YouTube flagged them). */
    fun clearVisitors() {
        visitorResponses.clear()
        cachedVisionOsVisitor = null
        cachedVisionOsVisitorAt = 0L
    }

    internal fun visitorCacheKey(url: String, requestBody: ByteArray?): String? {
        val host = url.toHttpUrlOrNull()?.host ?: return null
        val clientName = requestBody?.let {
            runCatching { JSONObject(String(it)).optJSONObject("context")?.optJSONObject("client")?.optString("clientName") }.getOrNull()
        }?.ifBlank { null } ?: return null
        return "$host|$clientName"
    }

    /** Returns a fresh cached `/visitor_id` response body for `(host, clientName)`, or null. */
    fun cachedVisitorResponse(url: String, requestBody: ByteArray?): String? {
        if (!isVisitorId(url)) return null
        val key = visitorCacheKey(url, requestBody) ?: return null
        val entry = visitorResponses[key] ?: return null
        if (nowMs() - entry.storedAt >= VISITOR_CACHE_TTL_MS) {
            visitorResponses.remove(key, entry)
            return null
        }
        return entry.body
    }

    /** Stores a valid `/visitor_id` response so rapid extractions (e.g. Shorts) don't spam it. */
    fun rememberVisitorResponse(url: String, requestBody: ByteArray?, responseBody: String?) {
        if (!isVisitorId(url) || responseBody.isNullOrBlank()) return
        val key = visitorCacheKey(url, requestBody) ?: return
        val vd = runCatching { JSONObject(responseBody).optJSONObject("responseContext")?.optString("visitorData") }.getOrNull()
        if (vd.isNullOrBlank()) return
        visitorResponses[key] = CachedVisitor(responseBody, nowMs())
    }

    /** [responseBody] is YouTube's answer to [url] (one that [handles]); returns what the extractor gets. */
    fun substitute(url: String, requestBody: ByteArray?, responseBody: String?): String? =
        if (isReel(url)) substituteReel(requestBody, responseBody) else substituteVisionOs(url, requestBody, responseBody)

    /**
     * NewPipeExtractor 0.26.5 sends VISIONOS 1.02 and silently ignores a refused answer (falling back
     * to ANDROID's 360p combined stream). On a bot check here, clear cached visitor ids and try
     * once with updated VISIONOS 1.04 and a fresh visitor id; only if that is refused too do we
     * note the refusal so [StreamCache] reports it as a bot check (and [BotCheck] retries it).
     */
    private fun substituteVisionOs(url: String, requestBody: ByteArray?, responseBody: String?): String? {
        val status = runCatching { JSONObject(responseBody.orEmpty()) }.getOrNull()?.optJSONObject("playabilityStatus")
        if (status?.optString("status") == "UNPLAYABLE") return madeForKids(url, requestBody) ?: responseBody
        if (!isBotCheck(status)) return responseBody
        clearVisitors()
        val reqClient = requestBody?.let {
            runCatching { JSONObject(String(it)).optJSONObject("context")?.optJSONObject("client") }.getOrNull()
        }
        val videoId = url.toHttpUrlOrNull()?.queryParameter("id")
            ?: requestBody?.let { runCatching { JSONObject(String(it)).optString("videoId") }.getOrNull() }?.ifEmpty { null }
            ?: return responseBody
        val hl = reqClient?.optString("hl")?.ifEmpty { null } ?: "en"
        val gl = reqClient?.optString("gl")?.ifEmpty { null } ?: "US"
        val recovered = runCatching { askVisionOs(videoId, hl, gl, forceFreshVisitor = true) }
            .onFailure { AppLog.w("Skipii", "bot check on VISIONOS for $videoId; $CLIENT_VERSION retry failed", it) }
            .getOrNull()
        val recoveredStatus = recovered?.optJSONObject("playabilityStatus")?.optString("status")
        if (recovered != null && recoveredStatus == "OK") {
            AppLog.i("Skipii", "bot check on VISIONOS for $videoId; recovered with VISIONOS $CLIENT_VERSION")
            return recovered.toString()
        }
        AppLog.w("Skipii", "bot check on VISIONOS for $videoId; no stream links this time")
        BotCheck.noteRefused(videoId)
        return responseBody
    }

    /**
     * Videos made for kids: VISIONOS calls every one "not available" ("No playable stream was found", the same video
     * every time; bug digest 2026-12-21), while YouTube's IOS_PRODUCER client is given them, as plain links (H.264 up
     * to 1080p, AAC). Its answer stands in when it has streams; null = really unavailable.
     */
    private fun madeForKids(url: String, requestBody: ByteArray?): String? {
        val body = requestBody?.let { runCatching { JSONObject(String(it)) }.getOrNull() }
        val videoId = body?.optString("videoId")?.ifEmpty { null } ?: url.toHttpUrlOrNull()?.queryParameter("id") ?: return null
        val asked = body?.optJSONObject("context")?.optJSONObject("client")
        val client = JSONObject()
            .put("clientName", "IOS_PRODUCER").put("clientVersion", PRODUCER_VERSION)
            .put("deviceMake", "Apple").put("deviceModel", "iPhone16,2")
            .put("osName", "iPhone").put("osVersion", "18.3.2.22D82")
            .put("hl", asked?.optString("hl")?.ifEmpty { null } ?: "en").put("gl", asked?.optString("gl")?.ifEmpty { null } ?: "US")
        val request = okhttp3.Request.Builder()
            .url("https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&id=$videoId")
            .post(
                JSONObject().put("context", JSONObject().put("client", client)).put("videoId", videoId)
                    .put("contentCheckOk", true).put("racyCheckOk", true)
                    .toString().toRequestBody("application/json".toMediaType()),
            )
            .header("User-Agent", "com.google.ios.youtubeproducer/$PRODUCER_VERSION (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)")
            .header("X-Goog-Api-Format-Version", "2")
            .build()
        val answer = runCatching { Net.executeExtractor(request) { r -> if (r.isSuccessful) JSONObject(r.body!!.string()) else null } }
            .onFailure { AppLog.w("Skipii", "$videoId is unplayable for VISIONOS; IOS_PRODUCER request failed", it) }
            .getOrNull()
        val streams = answer?.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")?.length() ?: 0
        AppLog.i("Skipii", "$videoId is unplayable for VISIONOS (made for kids?); IOS_PRODUCER offers $streams streams")
        return if (streams > 0) answer.toString() else null
    }
    private const val PRODUCER_VERSION = "0.147.945"

    /**
     * [responseBody] is YouTube's answer to the reel request [requestBody]. Returns it as is
     * unless it's a bot check; then a stand-in `{"playerResponse": …}` from VISIONOS (using its
     * own VISIONOS visitor id, never the refused ANDROID one), or the original if VISIONOS is
     * refused too (the extractor then reports the bot check).
     */
    private fun substituteReel(requestBody: ByteArray?, responseBody: String?): String? {
        val reelStatus = runCatching { JSONObject(responseBody.orEmpty()) }.getOrNull()
            ?.optJSONObject("playerResponse")?.optJSONObject("playabilityStatus")
        if (requestBody == null || responseBody == null || !isBotCheck(reelStatus)) return responseBody
        // The ANDROID visitor id was just refused; drop ANDROID's cached entry so the next load gets a new one.
        visitorResponses.keys.filter { it.endsWith("|ANDROID") }.forEach { visitorResponses.remove(it) }
        val request = runCatching { JSONObject(String(requestBody)) }.getOrNull() ?: return responseBody
        val player = request.optJSONObject("playerRequest") ?: return responseBody
        val videoId = player.optString("videoId").ifEmpty { return responseBody }
        val originalClient = request.optJSONObject("context")?.optJSONObject("client")
        val hl = originalClient?.optString("hl")?.ifEmpty { null } ?: "en"
        val gl = originalClient?.optString("gl")?.ifEmpty { null } ?: "US"
        val usedCached = hasFreshVisionOsVisitor()
        var answer = runCatching { askVisionOs(videoId, hl, gl, forceFreshVisitor = false) }
            .onFailure { AppLog.w("Skipii", "bot check on ANDROID for $videoId; VISIONOS request failed", it) }
            .getOrNull() ?: return responseBody
        var status = answer.optJSONObject("playabilityStatus")
        if (isBotCheck(status) && usedCached) {
            clearVisitors()
            answer = runCatching { askVisionOs(videoId, hl, gl, forceFreshVisitor = true) }
                .onFailure { AppLog.w("Skipii", "bot check on ANDROID for $videoId; fresh VISIONOS retry failed", it) }
                .getOrNull() ?: return responseBody
            status = answer.optJSONObject("playabilityStatus")
        }
        val statusName = status?.optString("status")
        if (statusName != "OK") {
            clearVisitors()
            AppLog.w("Skipii", "bot check on ANDROID for $videoId; VISIONOS said $statusName too")
            return responseBody
        }
        AppLog.i("Skipii", "bot check on ANDROID for $videoId; details from VISIONOS $CLIENT_VERSION instead")
        answer.optJSONObject("streamingData")?.let { data ->
            listOf("formats", "adaptiveFormats").forEach { key -> data.optJSONArray(key)?.let(::dropUrls) }
        }
        return JSONObject().put("playerResponse", answer).toString()
    }

    /** [status] is a player answer's playabilityStatus. Same test as the extractor's checkPlayabilityStatus. */
    internal fun isBotCheck(status: JSONObject?): Boolean =
        status != null && status.optString("status").equals("LOGIN_REQUIRED", ignoreCase = true) &&
            "a bot" in status.optString("reason")

    /** Leaves each format as ANDROID's are: described, but with nothing to fetch. */
    private fun dropUrls(formats: JSONArray) {
        for (i in 0 until formats.length()) {
            formats.optJSONObject(i)?.run { remove("url"); remove("signatureCipher"); remove("cipher") }
        }
    }

    private fun hasFreshVisionOsVisitor(): Boolean =
        cachedVisionOsVisitor != null && nowMs() - cachedVisionOsVisitorAt < VISITOR_CACHE_TTL_MS

    private fun visionOsVisitor(hl: String, gl: String, forceFresh: Boolean): String {
        val now = nowMs()
        if (!forceFresh) {
            cachedVisionOsVisitor?.takeIf { now - cachedVisionOsVisitorAt < VISITOR_CACHE_TTL_MS }?.let { return it }
        }
        val context = JSONObject().put(
            "client",
            buildVisionOsClient(hl, gl, visitorData = null),
        )
        val request = okhttp3.Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
            .post(JSONObject().put("context", context).toString().toRequestBody("application/json".toMediaType()))
            .header("User-Agent", USER_AGENT)
            .header("X-Goog-Api-Format-Version", "2")
            .build()
        val vd = Net.executeExtractor(request) { response ->
            if (!response.isSuccessful) null
            else runCatching { JSONObject(response.body!!.string()).optJSONObject("responseContext")?.optString("visitorData") }.getOrNull()
        }?.takeIf { it.isNotEmpty() }
        if (vd != null) {
            cachedVisionOsVisitor = vd
            cachedVisionOsVisitorAt = now
        }
        return vd.orEmpty()
    }

    internal fun buildVisionOsClient(hl: String, gl: String, visitorData: String?): JSONObject = JSONObject()
        .put("clientName", CLIENT_NAME)
        .put("clientVersion", CLIENT_VERSION)
        .put("clientScreen", "WATCH")
        .put("platform", "MOBILE")
        .put("deviceMake", "Apple")
        .put("deviceModel", DEVICE_MODEL)
        .put("osName", "visionOS")
        .put("osVersion", OS_VERSION)
        .put("hl", hl)
        .put("gl", gl)
        .apply { if (!visitorData.isNullOrEmpty()) put("visitorData", visitorData) }

    /**
     * A fresh player answer for [videoId] from VISIONOS on its own (captions' second try, GitHub #64:
     * a caption link that came back empty or expired). Retries once with a newly minted visitor id
     * if a cached visitor id triggers a bot check.
     */
    internal fun freshAnswer(videoId: String): JSONObject {
        val usedCached = hasFreshVisionOsVisitor()
        val first = askVisionOs(videoId, "en", "US", forceFreshVisitor = false)
        if (usedCached && isBotCheck(first.optJSONObject("playabilityStatus"))) {
            clearVisitors()
            return askVisionOs(videoId, "en", "US", forceFreshVisitor = true)
        }
        return first
    }

    private fun askVisionOs(videoId: String, hl: String, gl: String, forceFreshVisitor: Boolean): JSONObject {
        val visitorData = visionOsVisitor(hl, gl, forceFreshVisitor)
        val client = buildVisionOsClient(hl, gl, visitorData)
        val body = JSONObject()
            .put("context", JSONObject().put("client", client))
            .put("videoId", videoId)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
        val request = okhttp3.Request.Builder()
            .url("https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&id=$videoId")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .header("User-Agent", USER_AGENT)
            .header("X-Goog-Api-Format-Version", "2")
            .build()
        return Net.executeExtractor(request) { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            JSONObject(response.body!!.string())
        }
    }
}
