package com.decio.skipii

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** Cache anonymous visitor responses, and surface confirmation requests even when the extractor
 * would silently discard the player response. Never retry a challenge with another client. */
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

    fun substitute(url: String, requestBody: ByteArray?, responseBody: String?): String? {
        val json = runCatching { JSONObject(responseBody.orEmpty()) }.getOrNull() ?: return responseBody
        val status = (if (isReel(url)) json.optJSONObject("playerResponse") else json)
            ?.optJSONObject("playabilityStatus") ?: return responseBody
        if (status.optString("status") == "LOGIN_REQUIRED") {
            val error = if (status.optString("reason").contains("bot", ignoreCase = true))
                org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException("Playback confirmation required")
            else org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException("LOGIN_REQUIRED")
            Net.noteExtractionFailure(error)
            throw error
        }
        if (isVisionOs(url) && status.optString("status") == "UNPLAYABLE") return madeForKids(url, requestBody) ?: responseBody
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

    private fun visionOsVisitor(hl: String, gl: String): String {
        val now = nowMs()
        cachedVisionOsVisitor?.takeIf { now - cachedVisionOsVisitorAt < VISITOR_CACHE_TTL_MS }?.let { return it }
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

    /** Refresh an expired caption link once. */
    internal fun freshAnswer(videoId: String): JSONObject {
        val hl = "en"
        val gl = "US"
        val visitorData = visionOsVisitor(hl, gl)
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
