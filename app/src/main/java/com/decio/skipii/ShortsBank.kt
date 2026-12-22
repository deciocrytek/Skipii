package com.decio.skipii

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.File

/**
 * The Shorts bank (0.5.51, Derek, 2026-10-29: "always keep 10 shorts in memory even when the
 * app is closed … once a short that's saved has been viewed the app forgets it and loads more").
 *
 * RAM doesn't outlive the app (Android drops it whenever the app is closed or killed), so the
 * bank is on disk, where it does: the next [Size] unseen shorts of the feed, each downloaded
 * whole (video + audio, one fixed quality) into a media cache, with what's needed to play it
 * without asking YouTube anything — its details and its two generated DASH manifests, whose
 * stream URLs are the cache keys. A banked short starts from flash at once, even right after
 * the app opens. Seen = forgotten ([forget]); its bytes go once no player holds them
 * ([cleanup]). [ShortsState] keeps it full.
 *
 * Every Shorts player reads through the same cache ([mediaSource]): a short streamed live is
 * cached as it plays and the bank's download picks up where it left off.
 */
@OptIn(UnstableApi::class)
object ShortsBank {
    /** How many unseen shorts are kept ready. */
    const val Size = 10
    /** Downloads go in ranged pieces this big (one whole-file request gets throttled). */
    private const val ChunkBytes = 1L shl 20
    /** Opening bytes pre-cached for upcoming Shorts so playback starts without waiting on the network. */
    private const val PreviewVideoBytes = 1_536 * 1024L
    private const val PreviewAudioBytes = 256 * 1024L
    /** Default Auto quality ceiling (by short side: 720×1280 for vertical Shorts); pinned heights go higher. */
    internal const val AutoShortSide = 720

    /** One stream of a short: its URL (also its cache key), its DASH manifest, its size. */
    class Track(val url: String, val manifest: String, val bytes: Long)

    /** Selected video + audio tracks for a Short and the short-side quality height (e.g. 720, 1080). */
    class PreparedTracks(val video: Track, val audio: Track, val height: Int)

    class Entry(
        val item: VideoItem,
        val aspect: Float,
        val video: Track,
        val audio: Track,
        val description: Description = Description.Empty,
        val likes: Long = -1,
        val qualities: List<Int> = emptyList(),
        val playedQuality: Int = 0,
        val captions: List<CaptionTrack> = emptyList(),
        /** False for entries saved before metadata was persisted; triggers a lazy background refresh. */
        val hasMetadata: Boolean = false,
    ) {
        val urls get() = listOf(video.url, audio.url)
    }

    private var cache: SimpleCache? = null
    private var indexFile: File? = null
    private val entries = LinkedHashMap<String, Entry>()
    private var owner: String? = null
    /** The feed's next page after the banked shorts (kept with them, so the feed carries on). */
    var next: String? = null
        private set

    private val upstream by lazy { OkHttpDataSource.Factory(Net.mediaClient).setUserAgent(Net.USER_AGENT).setContentTypePredicate(::acceptsMediaType) }

    /** Identifies whose feed the bank belongs to (person + signed-in status + brand channel). */
    internal fun currentOwner(): String = ownerKeyFor(People.activeId, Account.signedIn, Account.jar.pageId)

    internal fun ownerKeyFor(personId: String, signedIn: Boolean, pageId: String?): String =
        "$personId|${if (signedIn) "in:${pageId.orEmpty()}" else "out"}"

    fun init(context: Context) {
        runCatching {
            cache = SimpleCache(File(context.cacheDir, "shorts-bank"), NoOpCacheEvictor(), MediaDatabase.get(context))
        }.onFailure { AppLog.w("Skipii", "shorts bank: no media cache", it) }
        indexFile = File(context.filesDir, "shorts_bank.json")
        owner = currentOwner()
        load()
        AppLog.i("Skipii", "shorts bank: ${entries.size} shorts ready from last time")
    }

    // ── What's banked ──

    fun entries(): List<Entry> = synchronized(entries) { entries.values.toList() }
    fun has(id: String) = synchronized(entries) { entries.containsKey(id) }
    fun get(id: String): Entry? = synchronized(entries) { entries[id] }
    val size get() = synchronized(entries) { entries.size }

    /** Seen: out of the bank for good (its bytes go at the next [cleanup]). */
    fun forget(id: String) {
        val gone = synchronized(entries) { entries.remove(id) } ?: return
        AppLog.i("Skipii", "shorts bank: ${gone.item.id} seen, forgotten (${size} left)")
        save()
    }

    /** Clears the in-memory bank immediately (main-thread safe) so a concurrent refresh can't read stale entries. */
    fun clearMemory() {
        synchronized(entries) { entries.clear() }
        next = null
        owner = currentOwner()
    }

    /** Shorts turned off or account/person changed: everything banked goes, bytes and all. */
    fun clear(reason: String = "Shorts turned off") {
        clearMemory()
        save()
        cleanup(emptySet())
        AppLog.i("Skipii", "shorts bank: cleared ($reason)")
    }

    /** Persists an already-cleared bank and removes orphaned media cache entries on IO. */
    fun flushCleared(reason: String) {
        save()
        cleanup(emptySet())
        AppLog.i("Skipii", "shorts bank: cleared ($reason)")
    }

    fun setNext(token: String?) {
        if (People.isGuest) return
        if (token == next) return
        next = token
        save()
    }

    // ── Playing ──

    /**
     * The two streams the Shorts players play for [info] (and the bank keeps): H.264 video first
     * (respecting [DecoderLimits]), M4A/preferred audio, each with its manifest.
     *
     * When [targetHeight] is set (user explicitly chose a resolution such as 1080p or 480p),
     * picks the nearest offered short-side height `<= targetHeight`. When null (Auto), picks up
     * to [AutoShortSide] (720p).
     */
    internal fun pickVideo(
        streams: List<org.schabi.newpipe.extractor.stream.VideoStream>,
        targetHeight: Int?,
    ): org.schabi.newpipe.extractor.stream.VideoStream? {
        val ceiling = targetHeight ?: AutoShortSide
        val usable = streams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.itagItem != null && it.height > 0
        }
        val allowed = usable.filter { DecoderLimits.allows(StreamSelection.side(it), it.fps) }.ifEmpty { usable }
        if (allowed.isEmpty()) return null
        fun codecRank(s: org.schabi.newpipe.extractor.stream.VideoStream) = when {
            s.codec?.startsWith("avc") == true -> 0
            s.format == MediaFormat.MPEG_4 -> 1
            s.format == MediaFormat.WEBM -> 2
            else -> 3
        }
        val under = allowed.filter { StreamSelection.side(it) <= ceiling }.ifEmpty { allowed }
        return under.sortedWith(
            compareBy<org.schabi.newpipe.extractor.stream.VideoStream> {
                val s = StreamSelection.side(it)
                if (s <= ceiling) ceiling - s else s
            }.thenBy { codecRank(it) }.thenByDescending { it.fps },
        ).firstOrNull()
    }

    fun tracks(info: StreamInfo, targetHeight: Int? = QualityPreference.height): PreparedTracks? {
        val durationSec = info.duration.takeIf { it > 0 } ?: return null
        val video = pickVideo(info.videoOnlyStreams, targetHeight) ?: return null
        val audio = StreamSelection.pick(info, info.id).audio?.takeIf { it.itagItem != null } ?: return null
        fun track(s: org.schabi.newpipe.extractor.stream.Stream): Track? = runCatching {
            val itag = s.itagItem!!
            val xml = YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(s.content, itag, durationSec)
            val manifest = DashManifestParser().parse(Uri.parse(s.content), xml.byteInputStream())
            // The URL exactly as the player will request it: that string is the cache key.
            val url = manifest.getPeriod(0).adaptationSets[0].representations[0].baseUrls[0].url
            Track(url, xml, itag.contentLength)
        }.getOrNull()
        val vTrack = track(video) ?: return null
        val aTrack = track(audio) ?: return null
        return PreparedTracks(vTrack, aTrack, StreamSelection.side(video))
    }

    /** A short's video + audio from its manifests, read through the cache (network only for what isn't in it). */
    fun mediaSource(video: Track, audio: Track, mediaItem: MediaItem): MediaSource {
        val sources = DashMediaSource.Factory(dataSourceFactory()).setLoadErrorHandlingPolicy(MediaLoadPolicy)
        fun one(t: Track) = sources.createMediaSource(DashManifestParser().parse(Uri.parse(t.url), t.manifest.byteInputStream()), mediaItem)
        return MergingMediaSource(true, true, one(video), one(audio))
    }

    private fun dataSourceFactory(): androidx.media3.datasource.DataSource.Factory {
        val c = cache ?: return upstream
        return CacheDataSource.Factory()
            .setCache(c)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    // ── Filling ──

    /**
     * Pre-caches the opening bytes of [tracks] (init + first seconds) into the media cache so
     * swiping to the Short starts instantly without waiting on network handshakes.
     */
    suspend fun cachePreview(tracks: PreparedTracks) = withContext(Dispatchers.IO) {
        val c = cache ?: return@withContext
        val source = CacheDataSource.Factory().setCache(c).setUpstreamDataSourceFactory(upstream).createDataSource()
        for ((t, limit) in listOf(tracks.video to PreviewVideoBytes, tracks.audio to PreviewAudioBytes)) {
            val target = if (t.bytes > 0) minOf(t.bytes, limit) else limit
            var at = 0L
            while (at < target) {
                ensureActive()
                val length = minOf(ChunkBytes, target - at)
                if (!c.isCached(t.url, at, length)) {
                    CacheWriter(source, DataSpec.Builder().setUri(t.url).setPosition(at).setLength(length).build(), null, null).cache()
                }
                at += length
            }
        }
    }

    /** Downloads [details]'s two streams whole, then banks it with its metadata. Throws if it can't; cancellable between pieces. */
    suspend fun download(details: VideoDetails, aspect: Float, tracks: PreparedTracks, expectedOwner: String) = withContext(Dispatchers.IO) {
        val c = cache ?: error("no media cache")
        val source = CacheDataSource.Factory().setCache(c).setUpstreamDataSourceFactory(upstream).createDataSource()
        val startedAt = android.os.SystemClock.elapsedRealtime()
        for (t in listOf(tracks.video, tracks.audio)) {
            if (t.bytes <= 0) {
                CacheWriter(source, DataSpec(Uri.parse(t.url)), null, null).cache()
                continue
            }
            var at = 0L
            while (at < t.bytes) {
                ensureActive()
                val length = minOf(ChunkBytes, t.bytes - at)
                if (!c.isCached(t.url, at, length)) {
                    CacheWriter(source, DataSpec.Builder().setUri(t.url).setPosition(at).setLength(length).build(), null, null).cache()
                }
                at += length
            }
        }
        // Account or person switched mid-download: never pollute the new owner's bank.
        if (People.isGuest || currentOwner() != expectedOwner) return@withContext
        val entry = Entry(
            item = details.item,
            aspect = aspect,
            video = tracks.video,
            audio = tracks.audio,
            description = details.description,
            likes = details.likes,
            qualities = details.qualities,
            playedQuality = tracks.height,
            captions = details.captions,
            hasMetadata = true,
        )
        synchronized(entries) { entries[details.item.id] = entry }
        owner = expectedOwner
        save()
        AppLog.i(
            "Skipii",
            "shorts bank: ${details.item.id} banked (${(tracks.video.bytes + tracks.audio.bytes) / 1024} KB, ${tracks.height}p in ${android.os.SystemClock.elapsedRealtime() - startedAt} ms; $size ready)",
        )
    }

    /** Drops cached bytes nothing needs: neither banked nor held by a player / in-flight prefetch ([inUse] URLs). */
    fun cleanup(inUse: Set<String>) {
        val c = cache ?: return
        val keep = entries().flatMapTo(HashSet()) { it.urls } + inUse
        c.keys.filter { it !in keep }.forEach { runCatching { c.removeResource(it) } }
    }

    // ── On disk ──

    private fun save() {
        val file = indexFile ?: return
        val json = JSONObject()
            .put("owner", owner ?: currentOwner())
            .put("next", next)
            .put("entries", JSONArray().apply { entries().forEach { put(entryToJson(it)) } })
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.toString())
            tmp.renameTo(file)
        }.onFailure { AppLog.w("Skipii", "shorts bank: couldn't save", it) }
    }

    private fun load() {
        val file = indexFile ?: return
        if (!file.exists()) return
        if (People.isGuest) {
            cleanup(emptySet())
            return
        }
        runCatching {
            val json = JSONObject(file.readText())
            val savedOwner = json.optString("owner").ifBlank { null }
            val wantedOwner = currentOwner()
            // Legacy bank (no owner) when signed in, or bank from a different person/account: drop it so the
            // user never gets stuck on stale anonymous or another person's Shorts.
            if (savedOwner != wantedOwner) {
                AppLog.i("Skipii", "shorts bank: owner changed ($savedOwner → $wantedOwner); dropping old bank")
                next = null
                owner = wantedOwner
                save()
                cleanup(emptySet())
                return
            }
            next = json.optString("next").ifBlank { null }
            val list = json.optJSONArray("entries") ?: JSONArray()
            for (i in 0 until list.length()) {
                val e = entryFromJson(list.getJSONObject(i)) ?: continue
                // Only shorts whose bytes are all still there (the system may clear the cache).
                if (complete(e)) entries[e.item.id] = e
            }
        }.onFailure { AppLog.w("Skipii", "shorts bank: unreadable index; starting empty", it) }
    }

    private fun complete(e: Entry): Boolean {
        val c = cache ?: return false
        return e.video.bytes > 0 && e.audio.bytes > 0 &&
            c.isCached(e.video.url, 0, e.video.bytes) && c.isCached(e.audio.url, 0, e.audio.bytes)
    }

    internal fun entryToJson(e: Entry): JSONObject = JSONObject()
        .put("id", e.item.id).put("title", e.item.title).put("channel", e.item.channel)
        .put("channelUrl", e.item.channelUrl).put("thumbnail", e.item.thumbnail).put("avatar", e.item.avatar)
        .put("durationSec", e.item.durationSec).put("views", e.item.views).put("uploaded", e.item.uploaded)
        .put("aspect", e.aspect.toDouble())
        .put("video", e.video.toJson()).put("audio", e.audio.toJson())
        .put("hasMetadata", e.hasMetadata)
        .put("likes", e.likes)
        .put("playedQuality", e.playedQuality)
        .put("description", e.description.text)
        .put(
            "descriptionLinks",
            JSONArray().apply {
                e.description.links.forEach { l ->
                    put(JSONObject().put("start", l.start).put("end", l.end).put("url", l.url))
                }
            },
        )
        .put("qualities", JSONArray().apply { e.qualities.forEach(::put) })
        .put(
            "captions",
            JSONArray().apply {
                e.captions.forEach { c ->
                    put(JSONObject().put("language", c.language).put("auto", c.auto).put("url", c.url))
                }
            },
        )

    private fun Track.toJson() = JSONObject().put("url", url).put("manifest", manifest).put("bytes", bytes)

    internal fun entryFromJson(o: JSONObject): Entry? = runCatching {
        fun track(t: JSONObject) = Track(t.getString("url"), t.getString("manifest"), t.getLong("bytes"))
        val descText = o.optString("description")
        val descLinks = o.optJSONArray("descriptionLinks")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val l = arr.optJSONObject(i) ?: return@mapNotNull null
                val start = l.optInt("start", -1)
                val end = l.optInt("end", -1)
                val url = l.optString("url").ifBlank { null } ?: return@mapNotNull null
                if (start in 0 until end && end <= descText.length) DescriptionLink(start, end, url) else null
            }
        }.orEmpty()
        val qualities = o.optJSONArray("qualities")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optInt(it).takeIf { h -> h > 0 } }
        }.orEmpty()
        val captions = o.optJSONArray("captions")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val c = arr.optJSONObject(i) ?: return@mapNotNull null
                val lang = c.optString("language").ifBlank { null } ?: return@mapNotNull null
                val url = c.optString("url").ifBlank { null } ?: return@mapNotNull null
                CaptionTrack(lang, c.optBoolean("auto"), url)
            }
        }.orEmpty()
        Entry(
            item = VideoItem(
                id = o.getString("id"), title = o.optString("title"), channel = o.optString("channel"),
                channelUrl = o.optString("channelUrl").ifBlank { null }, thumbnail = o.optString("thumbnail").ifBlank { null },
                avatar = o.optString("avatar").ifBlank { null }, durationSec = o.optLong("durationSec"),
                views = o.optLong("views", -1L), uploaded = o.optString("uploaded").ifBlank { null },
            ),
            aspect = o.optDouble("aspect", 9.0 / 16.0).toFloat(),
            video = track(o.getJSONObject("video")),
            audio = track(o.getJSONObject("audio")),
            description = if (descText.isEmpty()) Description.Empty else Description(descText, descLinks),
            likes = o.optLong("likes", -1L),
            qualities = qualities,
            playedQuality = o.optInt("playedQuality", 0),
            captions = captions,
            hasMetadata = o.optBoolean("hasMetadata", false),
        )
    }.getOrNull()

}
