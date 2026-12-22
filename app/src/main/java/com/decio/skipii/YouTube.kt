package com.decio.skipii

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import org.schabi.newpipe.extractor.localization.DateWrapper
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs

@Immutable
data class VideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val channelUrl: String?,
    val thumbnail: String?,
    val avatar: String?,
    val durationSec: Long,
    val views: Long,
    val uploaded: String?,
    /** The card's own "Not interested" / "Don't recommend channel" (signed-in feeds only, #16). */
    val feedback: CardFeedback? = null,
    /** On air now (Live.kt): [views] is how many are watching, [durationSec] 0. */
    val live: Boolean = false,
    /** A scheduled live stream or premiere that hasn't begun: [views] is how many are waiting. */
    val upcoming: Boolean = false,
    /** When an [upcoming] stream is due to start, epoch seconds; 0 when the card didn't say. */
    val startsAt: Long = 0,
    /** Where YouTube says this video was left off (seconds), from History / feed cards; 0 if unknown or finished. */
    val resumeSec: Long = 0,
    /** A single entry in the play queue can be just part of a video. */
    val chapter: ChapterRange? = null,
)

/** Tokens YouTube puts on a signed-in card for its feedback items; sent back as they are ([InnerTube.sendFeedback]). */
@Immutable
data class CardFeedback(val notInterested: String?, val dontRecommend: String?)

@Immutable
data class VideoDetails(
    val item: VideoItem,
    /** The description with its links (Description.kt). */
    val description: Description,
    val likes: Long,
    val subscribers: Long,
    val related: List<VideoItem>,
    val playable: Boolean,
    /** Height of the chosen stream, e.g. "1080p". */
    val quality: String?,
    /** Every video height YouTube offers for this video, highest first. */
    val qualities: List<Int>,
    /** Width / height of the chosen stream, known before the first frame; null if unknown. */
    val aspect: Float? = null,
    /** The video's chapters in order (from its description timestamps / YouTube's markers); empty if none. */
    val chapters: List<Chapter> = emptyList(),
    /** YouTube's storyboards (the scrub preview's frames), smallest frames first; empty if none. */
    val storyboards: List<Storyboard> = emptyList(),
    /** Every caption track YouTube has for this video (Captions.kt). */
    val captions: List<CaptionTrack> = emptyList(),
    /** Distinct audio tracks offered when the video has multiple (dubs, audio description); empty for single-track videos. */
    val audioTracks: List<AudioTrack> = emptyList(),
    /** The active audio track's id ([AudioTrack.id]), or null for single-track / unknown. */
    val audioTrackId: String? = null,
    /** On air now: played from YouTube's live manifest with up to 4 hours to rewind (Live.kt). */
    val live: Boolean = false,
    /** When a [live] stream began (epoch ms), 0 if YouTube didn't say. */
    val liveSince: Long = 0,
)

@Immutable
data class Chapter(val startMs: Long, val title: String)

/**
 * One storyboard level: sheets ([urls]) of [columns] × [rows] frames of [frameWidth] × [frameHeight]
 * px, [count] frames in all, one every [msPerFrame] (0 = spread evenly over the video).
 */
@Immutable
data class Storyboard(
    val urls: List<String>,
    val frameWidth: Int,
    val frameHeight: Int,
    val columns: Int,
    val rows: Int,
    val count: Int,
    val msPerFrame: Int,
) {
    /** The sheet and the spot in it of the frame shown at [ms] of a [durationMs] video. */
    fun frameAt(ms: Long, durationMs: Long): StoryboardFrame? {
        if (urls.isEmpty() || count <= 0 || columns <= 0 || rows <= 0) return null
        val step = if (msPerFrame > 0) msPerFrame.toLong() else (durationMs / count).coerceAtLeast(1L)
        val n = (ms / step).toInt().coerceIn(0, count - 1)
        val perSheet = columns * rows
        val url = urls.getOrNull(n / perSheet) ?: return null
        val k = n % perSheet
        return StoryboardFrame(url, (k % columns) * frameWidth, (k / columns) * frameHeight, frameWidth, frameHeight)
    }
}

@Immutable
data class StoryboardFrame(val url: String, val x: Int, val y: Int, val width: Int, val height: Int)

@Immutable
data class ChannelDetails(
    val url: String,
    val id: String,
    val name: String,
    val avatar: String?,
    val banner: String?,
    val subscribers: Long,
    val description: String,
    val videosTab: ListLinkHandler?,
)

/** An animated GIF/WebP attached to a comment (`commentSurfaceEntityPayload.imageAttachmentViewModel`, GitHub #111). */
@Immutable
data class CommentGif(
    /** Animated image URL, or null when YouTube marks the attachment unavailable without a source. */
    val url: String?,
    val width: Int,
    val height: Int,
    val aspectRatio: Float,
    val label: String? = null,
)

@Immutable
data class Comment(
    val id: String,
    /** The @handle (YouTube's comment data carries nothing else); also the reply @mention. */
    val author: String,
    /** The author's channel, for their display name ([ChannelNames]). */
    val channelId: String?,
    /** Display name when already known (the account's own comments). */
    val name: String? = null,
    val avatar: String?,
    val text: String,
    val likes: Int,
    val ago: String?,
    val pinned: Boolean,
    val hearted: Boolean,
    val replyCount: Int,
    /** Continuation for this thread's replies. */
    val repliesToken: String?,
    /** Liked by the signed-in account (from YouTube's toolbar state). */
    val liked: Boolean = false,
    /** Optional GIF/animated-WebP attachment (GitHub #111). */
    val gif: CommentGif? = null,
)

/** One of YouTube's comment orders: [newest] = "Newest" (else "Top"); [token] reloads the comments in that order. */
@Immutable
data class CommentSort(val newest: Boolean, val token: String, val selected: Boolean)

@Immutable
data class CommentsPage(
    val comments: List<Comment>,
    val total: Int,
    val disabled: Boolean,
    val next: String?,
    /** The video's chapters, read off the same first `next` page (see [CommentFeed.parseChapters]). */
    val chapters: List<Chapter> = emptyList(),
    /** YouTube's sort choices for these comments (Top / Newest), from the first page's header; empty on later pages. */
    val sorts: List<CommentSort> = emptyList(),
    /** The same watch page's live chat (LiveChat.kt), null for a video without one. */
    val liveChat: LiveChatEntry? = null,
    /** A live stream's watching count off the same page, -1 if none. */
    val watching: Long = -1,
)

/** Everything the app asks of YouTube goes through here. All calls are blocking-safe (IO). */
object YouTube {
    private val service get() = ServiceList.YouTube

    fun watchUrl(id: String) = "https://www.youtube.com/watch?v=$id"

    suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        val handler = service.searchQHFactory.fromQuery(query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
        SearchInfo.getInfo(service, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toVideoItem() }
    }

    /**
     * One of YouTube's trending lists ("trending_gaming", "trending_podcasts_episodes"; [TopVideos]), as YouTube
     * shows them in the US (the app asks YouTube in English / US everywhere). The plain "Trending" page is gone
     * (YouTube removed it in 2025: "Could not get Now or Videos trending tab").
     */
    suspend fun kiosk(id: String): List<VideoItem> = withContext(Dispatchers.IO) {
        val extractor = service.kioskList.getExtractorById(id, null)
        extractor.forceContentCountry(org.schabi.newpipe.extractor.localization.ContentCountry("US"))
        extractor.forceLocalization(org.schabi.newpipe.extractor.localization.Localization("en", "US"))
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { it.toVideoItem() }
    }

    /**
     * [wait] false: no quiet retries through a bot check ([BotCheck.withoutWaiting]) — Shorts
     * would rather move on than hold a short on a spinner for up to half a minute.
     */
    /**
     * Music (#35: it plays at 1× even with a speed remembered): YouTube's own category, or a channel
     * YouTube makes for an artist's tracks ("Artist - Topic"). Categories come in English (hl=en).
     */
    fun isMusic(info: StreamInfo): Boolean =
        runCatching { info.category }.getOrNull().equals("Music", ignoreCase = true) ||
            info.uploaderName.orEmpty().endsWith(" - Topic")

    suspend fun details(id: String, wait: Boolean = true, shortWait: Boolean = false, allowPartial: Boolean = true): VideoDetails = withContext(Dispatchers.IO) {
        // Local bytes should start immediately even when Android still reports a dead network as online.
        Downloads.details(id) ?: liveDetails(id, wait, shortWait, allowPartial)
    }

    suspend fun refreshDownload(id: String): VideoDetails? {
        if (!Downloads.online || !Downloads.isReady(id)) return null
        return try {
            kotlinx.coroutines.withTimeoutOrNull(8_000) {
                Downloads.overlay(liveDetails(id, wait = false, shortWait = false, allowPartial = true))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.i("Skipii", "keeping local details for $id (${e.javaClass.simpleName})")
            null
        }
    }

    internal suspend fun liveDetails(id: String, wait: Boolean, shortWait: Boolean, allowPartial: Boolean): VideoDetails = withContext(Dispatchers.IO) {
        val info = StreamCache.resolve(id, wait, shortWait, allowPartial)
        val audioTracks = AudioTracks.from(info)
        val picked = StreamSelection.pick(info, id)
        val live = StreamSelection.isLive(info)
        VideoDetails(
            item = VideoItem(
                id = id,
                title = info.name,
                channel = info.uploaderName.orEmpty(),
                channelUrl = info.uploaderUrl,
                thumbnail = info.thumbnails.bestUrl(),
                avatar = info.uploaderAvatars.bestUrl(targetWidth = 96),
                durationSec = if (live) 0 else info.duration,
                views = info.viewCount,
                uploaded = if (live) null else uploadedText(info.textualUploadDate, info.uploadDate),
                live = live,
            ),
            live = live,
            liveSince = if (live) info.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() ?: 0L else 0L,
            description = info.description?.let { d ->
                if (d.type == org.schabi.newpipe.extractor.stream.Description.HTML) Description.fromHtml(d.content, id)
                else Description.fromPlain(d.content, id)
            } ?: Description.Empty,
            likes = info.likeCount,
            subscribers = info.uploaderSubscriberCount,
            related = info.relatedItems.filterIsInstance<StreamInfoItem>().mapNotNull { it.toVideoItem() },
            // A just-ended live stream plays from YouTube's manifest for it (YouTubeMediaSourceFactory), so it needs one.
            // Live: YouTube's own manifest for the stream (YouTubeMediaSourceFactory.liveSource).
            playable = if (live) info.dashMpdUrl.isNotBlank() || info.hlsUrl.isNotBlank() else picked.isPlayable && (
                info.streamType != StreamType.POST_LIVE_STREAM || info.dashMpdUrl.isNotBlank() ||
                    (picked.video?.let(PostLiveManifests::cached) != null && picked.audio?.let(PostLiveManifests::cached) != null)
                ),
            quality = picked.playedHeight?.let { "${it}p" },
            qualities = StreamSelection.heights(info),
            aspect = (if (picked.usesSeparate) picked.video else picked.muxed)
                ?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height },
            chapters = info.streamSegments.orEmpty()
                .map { Chapter(it.startTimeSeconds * 1000L, it.title.orEmpty().trim()) }
                .sortedBy { it.startMs },
            storyboards = info.previewFrames.orEmpty()
                .filter { it.urls.isNotEmpty() && it.frameWidth > 0 && it.frameHeight > 0 }
                .map { Storyboard(it.urls, it.frameWidth, it.frameHeight, it.framesPerPageX, it.framesPerPageY, it.totalCount, it.durationPerFrame) }
                .sortedBy { it.frameWidth },
            // NewPipe keeps each track once, as TTML; the same link with fmt=srv3 has the word timings.
            captions = info.subtitles.orEmpty()
                .filter { !it.content.isNullOrBlank() }
                .map { CaptionTrack(it.languageTag, it.isAutoGenerated, it.content.replace(Regex("([?&])fmt=[^&]*"), "$1fmt=srv3")) }
                .distinctBy { it.language to it.auto },
            audioTracks = audioTracks,
            audioTrackId = picked.audio?.let { it.audioTrackId.orEmpty() }?.takeIf { audioTracks.isNotEmpty() },
        )
    }

    // ── Channels ──

    suspend fun channel(url: String): ChannelDetails = withContext(Dispatchers.IO) {
        val info = ChannelInfo.getInfo(service, url)
        val videosTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
        ChannelDetails(
            url = url,
            id = info.id,
            name = info.name,
            avatar = info.avatars.bestUrl(targetWidth = 176),
            banner = info.banners.bestUrl(targetWidth = 1080),
            subscribers = info.subscriberCount,
            description = info.description.orEmpty(),
            videosTab = videosTab,
        )
    }

    private fun StreamInfoItem.toVideoItem(): VideoItem? {
        // Live streams only while Settings › Playback › Live streams is on (Live.kt).
        val live = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM
        if (streamType != StreamType.VIDEO_STREAM && !(live && LiveSetting.show)) return null
        val id = runCatching { service.streamLHFactory.getId(url) }.getOrNull() ?: return null
        return VideoItem(
            id = id,
            title = name,
            channel = uploaderName.orEmpty(),
            channelUrl = uploaderUrl,
            thumbnail = thumbnails.bestUrl(),
            avatar = uploaderAvatars.bestUrl(targetWidth = 96),
            durationSec = if (live) 0 else duration,
            views = viewCount,
            uploaded = if (live) null else uploadedText(textualUploadDate, uploadDate),
            live = live,
        )
    }

    /** The image closest to [targetWidth]: sharp enough for a full-width card, no 4K downloads. */
    internal fun List<Image>.bestUrl(targetWidth: Int = 720): String? =
        filter { it.width > 0 }.minByOrNull { abs(it.width - targetWidth) }?.url ?: firstOrNull()?.url

    /**
     * For brand-new uploads the extractor's "textual" date is a raw ISO timestamp
     * ("2026-10-04T04:00:22-07:00"); show it relative, like everywhere else.
     */
    private fun uploadedText(textual: String?, date: DateWrapper?): String? {
        if (textual != null && !ISO_DATE.containsMatchIn(textual)) return textual
        val then = date?.offsetDateTime()?.toInstant() ?: return textual?.substringBefore('T')
        return relativeTime(then)
    }

    private val ISO_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}T")

    fun relativeTime(then: Instant, now: Instant = Instant.now()): String {
        val s = Duration.between(then, now).seconds.coerceAtLeast(0)
        fun ago(n: Long, unit: String) = "$n $unit${if (n == 1L) "" else "s"} ago"
        return when {
            s < 60 -> "just now"
            s < 3_600 -> ago(s / 60, "minute")
            s < 86_400 -> ago(s / 3_600, "hour")
            s < 7 * 86_400 -> ago(s / 86_400, "day")
            s < 30 * 86_400 -> ago(s / (7 * 86_400), "week")
            s < 365 * 86_400 -> ago(s / (30 * 86_400), "month")
            else -> ago(s / (365 * 86_400), "year")
        }
    }

    /** Hint resource for YouTube's bot check: airplane mode changes a mobile IP, not a Wi-Fi router's. */
    fun botCheckHintRes(onWifi: Boolean = Net.onWifi): Int =
        if (onWifi) R.string.player_error_bot_check_hint_wifi else R.string.player_error_bot_check_hint

    /** Turns extractor failures into a sentence a person can act on. */
    fun friendlyError(t: Throwable): String {
        val failure = playbackFailure(t)
        if (failure != PlaybackFailure.Bot) return str(failure.message)
        // Being signed in doesn't help here, and people wondered why (videos are fetched without the account).
        val signedIn = if (Account.signedIn) " " + str(R.string.player_error_bot_check_signed_in) else ""
        return str(failure.message) + signedIn + "\n" + str(botCheckHintRes())
    }
}

/**
 * Stream info is fetched once per video and shared by the UI (details) and the playback
 * service (media URLs). Both live in one process, so a map is enough. Stream URLs expire
 * after roughly six hours; entries older than [MAX_AGE_MS] are refetched.
 */
object StreamCache {
    private const val MAX_AGE_MS = 4 * 60 * 60 * 1000L
    /** A load whose stream request was refused ([keepRefused]): the next open after this tries again. */
    private const val REFUSED_MAX_AGE_MS = 10 * 60 * 1000L
    /** A live stream's watching count and its manifest's links (good for ~6 h) age faster than a video's. */
    private const val LIVE_MAX_AGE_MS = 30 * 60 * 1000L
    private class Entry(
        val info: StreamInfo,
        val loadedAt: Long,
        val refused: Boolean = false,
        /** The direct links stop after about a minute ([DirectLinks]). */
        val cutOff: Boolean = false,
    ) {
        val fresh get() = System.currentTimeMillis() - loadedAt <
            if (refused) REFUSED_MAX_AGE_MS else if (StreamSelection.isLive(info)) LIVE_MAX_AGE_MS else MAX_AGE_MS
    }

    /** [id] is a live stream on air (its cached details say so): the service gives it the live rules (Live.kt). */
    fun isLive(id: String): Boolean = entries.get(id)?.info?.let(StreamSelection::isLive) == true
    private val entries = StreamLoads<Entry>()

    /**
     * Stream URLs are signed for the network they were fetched on and expire; a stale one
     * gets HTTP 403. Dropping it forces a fresh extraction on the next load.
     */
    fun invalidate(id: String) = entries.invalidate(id)

    /** Videos whose direct links were refused while playing (when): their next links play from HLS. */
    private val refusedInPlay = ConcurrentHashMap<String, Long>()

    /**
     * YouTube refused [id]'s links mid-video: they go, and so does the visitor id they were made for, which is what
     * gets refused (the same id was refused for every video, so "Try again" failed at the same second).
     */
    fun noteRefusedInPlay(id: String) {
        refusedInPlay[id] = System.currentTimeMillis()
        PlayerFallback.clearVisitors()
        invalidate(id)
    }

    /** [id] plays from the HLS playlist in its answer: its direct links are cut off, or were refused mid-video. */
    fun playsHls(id: String): Boolean {
        val e = entries.get(id) ?: return false
        if (e.info.hlsUrl.isNullOrBlank() || StreamSelection.isLive(e.info)) return false
        return e.cutOff || refusedInPlay[id]?.let { System.currentTimeMillis() - it < REFUSED_IN_PLAY_MS } == true
    }
    private const val REFUSED_IN_PLAY_MS = 60 * 60 * 1000L

    /**
     * [load] until [id]'s direct links can be read to their end, each time on a new visitor id: downloads and Shorts
     * read files, not HLS. After [DIRECT_TRIES], [strict] fails; otherwise the last answer stands.
     */
    suspend fun <T> direct(id: String, strict: Boolean, load: suspend () -> T): T {
        repeat(DIRECT_TRIES - 1) {
            val answer = load()
            if (entries.get(id)?.cutOff != true) return answer
            AppLog.i("Skipii", "links for $id are cut off; asking again as a new visitor")
            PlayerFallback.clearVisitors()
            invalidate(id)
        }
        val last = load()
        if (strict && entries.get(id)?.cutOff == true) throw PlayerHttpFailure(403)
        return last
    }
    private const val DIRECT_TRIES = 4

    /** The phone switched networks: every cached URL is now bound to the old address. */
    fun invalidateAll() = entries.clear()

    fun get(id: String): StreamInfo? = entries.get(id)?.takeIf { it.fresh }?.info

    /**
     * Keeps [StreamsRefused.info] for the media source to play after all ([BotCheck] gave up),
     * not for long. [getOrLoad] never returns it: every load tries for the real streams again.
     */
    fun keepRefused(id: String, info: StreamInfo) {
        entries.keepIfAbsent(id, Entry(info, System.currentTimeMillis(), refused = true))
    }

    // Blocking callers are the service's queue resolver, downloads and the background Shorts bank.
    fun getOrLoad(id: String): StreamInfo = runBlocking { withStreamDeadline(20_000) { awaitLinks(id) } }

    suspend fun resolve(id: String, wait: Boolean = true, shortWait: Boolean = false, allowPartial: Boolean = true): StreamInfo =
        withStreamDeadline(if (shortWait) 12_000 else 20_000) {
            val load: suspend () -> StreamInfo = { Net.onceMoreAfterStall("links for $id") { awaitLinks(id) } }
            when {
                shortWait -> BotCheck.retryingShort(id, allowPartial, load)
                wait -> BotCheck.retrying(id, allowPartial = allowPartial, load = load)
                else -> BotCheck.retrying(id, longArrayOf(), allowPartial, load)
            }
        }

    private suspend fun awaitLinks(id: String): StreamInfo =
        entries.load(id, { it.fresh && !it.refused }) { extract(id) }.info

    private fun extract(id: String): Entry = Net.trackExtraction {
        val startedAt = SystemClock.elapsedRealtime()
        val info = try {
            StreamInfo.getInfo(ServiceList.YouTube, YouTube.watchUrl(id))
        } catch (e: StreamInfo.StreamExtractException) {
            // NewPipe can throw before returning the info, dropping the failed player request's cause.
            Net.extractionFailure()?.let { throw it }
            if (BotCheck.refusedSince(id, startedAt)) throw SignInConfirmNotBotException("Playback confirmation required")
            // NewPipe keeps the reason for itself ("Could not get any stream").
            AppLog.w("Skipii", "links for $id: ${generateSequence<Throwable>(e) { t -> t.cause?.takeIf { c -> c !== t } }.joinToString(" ← ") { t -> "${t.javaClass.simpleName}: ${t.message}" }}")
            throw e
        }
        var cutOff = false
        info.also {
            val picked = StreamSelection.pick(it, id)
            // A live stream plays from YouTube's manifest, not from separate links.
            val hasStreams = picked.usesSeparate || (StreamSelection.isLive(it) && (it.dashMpdUrl.isNotBlank() || it.hlsUrl.isNotBlank()))
            // Details came, but the stream request was refused: a bot check, not a dead
            // video (or one with only ANDROID's 360p combined stream), so nothing is
            // cached and the load can be retried.
            if (!hasStreams && BotCheck.refusedSince(id, startedAt)) throw StreamsRefused(id, it)
            if (!hasStreams && (!picked.isPlayable || StreamSelection.isLive(it))) {
                Net.extractionFailure()?.let { failure -> throw failure }
                throw NoPlayableStream(it.videoOnlyStreams.isNotEmpty() || it.audioStreams.isNotEmpty() || it.videoStreams.isNotEmpty())
            }
            if (it.streamType == StreamType.POST_LIVE_STREAM) PostLiveManifests.prepare(it, picked)
            Net.noteMediaHost((picked.video ?: picked.muxed)?.content)
            cutOff = picked.usesSeparate && DirectLinks.cutOff(it, picked)
            // This visitor id is refused for every video: the next one starts on a new one.
            if (cutOff) {
                PlayerFallback.clearVisitors()
                AppLog.w("Skipii", "links for $id stop after a minute (HTTP 403 at the end); ${if (it.hlsUrl.isNullOrBlank()) "no HLS to play instead" else "HLS plays instead"}")
            }
            AppLog.i(
                "Skipii",
                "links for $id in ${SystemClock.elapsedRealtime() - startedAt} ms${if (it.streamType == StreamType.POST_LIVE_STREAM) " (live stream that just ended)" else if (StreamSelection.isLive(it)) " (live now, ${if (it.hlsUrl.isNotBlank()) "HLS" else "DASH"})" else ""}: " +
                    "video ${StreamSelection.heights(it).takeIf { h -> h.isNotEmpty() }?.joinToString("/", postfix = "p") ?: "none usable (${it.videoOnlyStreams.size} offered)"}, " +
                    "${it.audioStreams.size} audio (${AudioTracks.from(it).size.coerceAtLeast(1)} track(s)), ${it.videoStreams.size} combined; " +
                    "picked ${picked.video?.let { v -> "itag ${v.itag} ${v.height}p" } ?: "no video"} + ${picked.audio?.let { a -> "itag ${a.itag}${a.audioTrackId?.let { t -> " [$t]" }.orEmpty()}" } ?: "no audio"}",
            )
        }
        Entry(info, System.currentTimeMillis(), cutOff = cutOff)
    }

    /** Background warm-up; one at a time so prefetches never crowd a real open. */
    private val prefetcher = Executors.newSingleThreadExecutor()

    fun prefetch(id: String) {
        if (get(id) != null || entries.loading(id)) return
        // YouTube is asking whether this connection is a bot: only what someone is waiting for asks it anything.
        if (BotCheck.refusedLately()) return
        prefetcher.execute { runCatching { getOrLoad(id) } }
    }
}

/**
 * The extractor's VISIONOS request (every stream link) was refused, but ANDROID's details
 * came; [info] may still hold ANDROID's 360p combined stream, which played silently in place
 * of the real streams before (2026-10-27).
 */
class StreamsRefused(id: String, val info: StreamInfo) : SignInConfirmNotBotException("VISIONOS was refused for $id")

/**
 * "Sign in to confirm you're not a bot" (see [PlayerFallback]) comes and goes: on 2026-10-27
 * the same client refused and then served the same videos minutes apart. A load it refuses
 * is retried quietly a few times, the player keeping its spinner with a note ([waiting]),
 * before giving up: then a 360p combined stream, if the refused load had one, plays rather
 * than nothing; else the error stands. Prefetches don't retry; only loads someone waits for.
 */
object BotCheck {
    private val RetryDelaysMs = longArrayOf(3_000, 8_000)
    /** Shorter retries for the Short on screen: clears brief hiccups without holding a swipe for 30 s. */
    private val ShortRetryDelaysMs = longArrayOf(2_000, 5_000)

    // The extractor and service run off the UI thread. Publish plain values, never a
    // Compose snapshot created by a worker. Overlapping opens may even share the same id.
    private val attempts = mutableMapOf<Any, String>()
    private val waitingIds = MutableStateFlow(emptySet<String>())
    val waiting = waitingIds.asStateFlow()

    @Synchronized
    private fun waitingFor(attempt: Any, id: String?) {
        if (id == null) attempts.remove(attempt) else attempts[attempt] = id
        waitingIds.value = attempts.values.toSet()
    }

    private val refusedAt = ConcurrentHashMap<String, Long>()

    /** A stream request for [id] was refused ([PlayerFallback] sees every one). */
    fun noteRefused(id: String) {
        refusedAt[id] = SystemClock.elapsedRealtime()
        lastRefusedAt = SystemClock.elapsedRealtime()
    }

    @Volatile private var lastRefusedAt = 0L

    /** Refused within the last minute: read-aheads wait ([StreamCache.prefetch]), they only make it worse. */
    fun refusedLately() = lastRefusedAt > 0 && SystemClock.elapsedRealtime() - lastRefusedAt < 60_000L

    fun refusedSince(id: String, since: Long) = (refusedAt[id] ?: Long.MIN_VALUE) >= since

    /** [load] for [id], retried while YouTube answers with the bot check. */
    suspend fun retrying(
        id: String,
        delays: LongArray = RetryDelaysMs,
        allowPartial: Boolean = true,
        load: suspend () -> StreamInfo,
    ): StreamInfo {
        val owner = Any()
        try {
            for (attempt in 0..delays.size) {
                currentCoroutineContext().ensureActive()
                try {
                    return load()
                } catch (e: SignInConfirmNotBotException) {
                    currentCoroutineContext().ensureActive()
                    val wait = delays.getOrNull(attempt) ?: return giveUp(id, e, allowPartial)
                    PlayerFallback.clearVisitors()
                    AppLog.w("Skipii", "bot check for $id; trying again in ${wait / 1000}s (${attempt + 1}/${delays.size})")
                    waitingFor(owner, id)
                    delay(wait)
                }
                // A subsequent DNS/timeout error must reach the connection panel.
            }
            error("unreachable")
        } finally {
            waitingFor(owner, null)
        }
    }

    /** Brief retries for the Short currently on screen ([ShortRetryDelaysMs]). */
    suspend fun retryingShort(id: String, allowPartial: Boolean = false, load: suspend () -> StreamInfo): StreamInfo =
        retrying(id, ShortRetryDelaysMs, allowPartial, load)

    /**
     * [load] with no waiting, for items nobody is watching yet (a restored session, the
     * queue): a restored item that resolved after its retries became the current video,
     * replacing the one just opened meanwhile.
     */
    fun withoutWaiting(id: String, allowPartial: Boolean = true, load: () -> StreamInfo): StreamInfo =
        try { load() } catch (e: SignInConfirmNotBotException) { giveUp(id, e, allowPartial) }

    private fun giveUp(id: String, e: SignInConfirmNotBotException, allowPartial: Boolean): StreamInfo {
        val partial = if (allowPartial) (e as? StreamsRefused)?.info else null
        if (partial != null && StreamSelection.pick(partial).isPlayable) {
            AppLog.w("Skipii", "bot check for $id; giving up on the real streams, playing the 360p combined one")
            StreamCache.keepRefused(id, partial)
            return partial
        }
        AppLog.w("Skipii", "bot check for $id; giving up")
        throw e
    }
}

/**
 * The user's chosen video height, or null for Auto. Read by the playback service when it
 * builds a media source, so it lives outside Compose; persisted across launches.
 */
object QualityPreference {
    private const val KEY = "quality_height"
    private var prefs: SharedPreferences? = null

    @Volatile
    var height: Int? = null
        private set

    fun init(context: Context) {
        prefs = People.prefs(context, "playback")
        height = prefs?.getInt(KEY, 0)?.takeIf { it > 0 }
        // Saved before qualities were named by the short side ("1920p" from an upright video's best): Auto again, once.
        if (prefs?.getBoolean(KEY_SHORT_SIDE, false) != true) {
            if (height != null && height !in StandardQualities) set(null)
            prefs?.edit()?.putBoolean(KEY_SHORT_SIDE, true)?.apply()
        }
    }

    private const val KEY_SHORT_SIDE = "quality_short_side"
    private val StandardQualities = setOf(144, 240, 360, 480, 720, 1080, 1440, 2160, 4320)

    fun set(value: Int?) {
        height = value
        prefs?.edit()?.putInt(KEY, value ?: 0)?.apply()
    }
}

/** Chooses which of YouTube's many streams to play. */
object StreamSelection {
    /** Above this height, phones gain little and pay a lot in data. */
    private const val MAX_HEIGHT = 1080

    data class Picked(val video: VideoStream?, val audio: AudioStream?, val muxed: VideoStream?) {
        val isPlayable get() = (video != null && audio != null) || muxed != null
        /** What will actually play: the separate streams, or the combined fallback. */
        val usesSeparate get() = video != null && audio != null
        val playedHeight: Int? get() = (if (usesSeparate) video else muxed)?.let(::side)?.takeIf { it > 0 }
    }

    /**
     * A stream's quality as YouTube names it: its SHORT side, so an upright 1080×1920 video is "1080p", as its
     * landscape twin is. Heights named the long side: picking an upright video's best quality saved "1920p" (or
     * "1126p"), and every landscape video after it played pinned at 1080p with no Auto (two problem reports,
     * 2026-11-26); Auto also stopped upright videos at 720×1280.
     */
    fun side(stream: VideoStream): Int = if (stream.width > 0 && stream.height > 0) minOf(stream.width, stream.height) else stream.height

    /** On air now: YouTube's manifest is played (Live.kt), with its own qualities, so the plain-link rules don't apply. */
    fun isLive(info: StreamInfo): Boolean = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM

    /**
     * A live stream that just ended ("post-live DVR", problem report 2026-11-26) comes with no plain links: every
     * stream is DASH, its [Stream.getContent] the base of numbered segments [ItagItem.targetDurationSec] long.
     * The media source builds a manifest for those (`YoutubePostLiveStreamDvrDashManifestCreator`).
     */
    fun isPostLive(stream: Stream): Boolean =
        stream.deliveryMethod == DeliveryMethod.DASH && !stream.isUrl && (stream.itagItem?.targetDurationSec ?: 0) > 0

    /** A stream the player can open: a plain link, or a just-ended live stream's segments ([isPostLive]). */
    fun isUsable(stream: Stream): Boolean =
        (stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP) || isPostLive(stream)

    /** Video streams worth offering: usable, a known height, and one this phone's decoder can start ([DecoderLimits]). */
    private fun videoCandidates(info: StreamInfo): List<VideoStream> {
        val usable = info.videoOnlyStreams.filter { isUsable(it) && it.height > 0 }
        return usable.filter { DecoderLimits.allows(side(it), it.fps) }.ifEmpty { usable }
    }

    fun pick(info: StreamInfo, videoId: String? = null): Picked {
        // H.264 first: every device decodes it in hardware. VP9 next, anything else last.
        fun formatRank(format: MediaFormat?) = when (format) {
            MediaFormat.MPEG_4 -> 0
            MediaFormat.WEBM -> 1
            else -> 2
        }
        val candidates = videoCandidates(info)
        val chosen = QualityPreference.height
        // A chosen quality plays exactly if offered, else the nearest below it. Auto caps at 1080p.
        val ceiling = chosen ?: MAX_HEIGHT
        val video = (candidates.filter { side(it) <= ceiling }.ifEmpty { candidates })
            .sortedWith(
                compareBy<VideoStream> { if (side(it) <= ceiling) ceiling - side(it) else side(it) }
                    .thenBy { formatRank(it.format) },
            )
            .firstOrNull()
        // For multi-audio videos, resolve the preferred track (Original by default, so single-track and
        // normal English videos are completely unaffected). Fallback to ANY audio track so a video never
        // drops down to the 360p combined stream (the blurry-video bug, 2026-10-04).
        val usableAudio = info.audioStreams.filter { isUsable(it) }
        val tracks = AudioTracks.from(info)
        val wantedTrackId = if (tracks.size > 1) {
            AudioTrackPreference.resolveTrackId(tracks, overrideId = videoId?.let(AudioTrackPreference::overrideFor))
        } else null
        val audio = wantedTrackId
            ?.let { id -> usableAudio.filter { it.audioTrackId.orEmpty() == id }.takeIf { it.isNotEmpty() } }
            ?.let(AudioTracks::bestStream)
            ?: usableAudio
                .sortedWith(
                    compareBy<AudioStream> { if (it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL) 0 else 1 }
                        .thenBy { if (AudioTracks.isDrc(it.content)) 1 else 0 }
                        .thenBy { if (it.format == MediaFormat.M4A) 0 else 1 }
                        .thenByDescending { it.averageBitrate },
                )
                .firstOrNull()
        val muxed = info.videoStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .maxByOrNull { it.height }
        return Picked(video, audio, muxed)
    }

    /**
     * The Auto ladder: one codec family (H.264 if offered, else VP9 — the player won't
     * switch between codecs), one stream per height (highest frame rate wins), up to 1080p.
     * Played as a single adaptive DASH set, so playback starts at whatever the connection
     * can sustain immediately and climbs, like YouTube.
     */
    fun autoLadder(info: StreamInfo): List<VideoStream> {
        val usable = videoCandidates(info).filter { side(it) <= MAX_HEIGHT && it.itagItem != null }
        val family = usable.filter { it.codec?.startsWith("avc") == true }.ifEmpty { usable.filter { it.format == MediaFormat.WEBM } }
        return family.groupBy { side(it) }
            .map { (_, sameHeight) -> sameHeight.maxBy { it.fps * 100_000L + it.bitrate } }
            .sortedBy { it.height }
    }

    fun heights(info: StreamInfo): List<Int> =
        // Live: the qualities in YouTube's manifest (the media source keeps only the one picked, LiveQualityParser).
        (if (isLive(info)) info.videoOnlyStreams.filter { it.height > 0 && DecoderLimits.allows(side(it), it.fps) } else videoCandidates(info))
            .map { side(it) }
            .distinct()
            .sortedDescending()
}

/**
 * Video formats this phone's decoder wouldn't start (problem report 2026-11-26: a Redmi's hardware H.264 decoder
 * failed on every 1080p 60 fps stream while 720p 60 played; Android still called 1080p60 supported). The service
 * notes each failure ([noteFailed]) and rebuilds the video one step down, at the same spot, and Auto and the quality
 * list leave the format out from then on. Kept for this run of the app only: a decoder that was merely busy (another
 * app, Shorts' players) shouldn't cost the phone its HD for good.
 */
object DecoderLimits {
    private data class Failed(val height: Int, val fps: Int)
    private val failed = java.util.concurrent.CopyOnWriteArrayList<Failed>()

    /**
     * Whether a stream may play: not one that failed, nor anything bigger. Sizes are short sides ([StreamSelection.side]):
     * a landscape 1080p60 failing mustn't rule out an upright 720×1280.
     */
    fun allows(height: Int, fps: Int): Boolean = failed.none { f -> height > f.height || (height == f.height && fps >= f.fps) }

    /** A decoder wouldn't start for [height] at [fps]; false if that format was already left out (nothing new to try). */
    fun noteFailed(height: Int, fps: Int): Boolean {
        if (height <= 0 || !allows(height, fps)) return false
        failed += Failed(height, fps.coerceAtLeast(1))
        return true
    }

    internal fun resetForTest() = failed.clear()

    /** Nothing would start, 144p included: it wasn't the format (another app or player held the decoders). */
    fun forget() = failed.clear()

    /** For the problem report: what's being left out. */
    fun summary(): String? = failed.takeIf { it.isNotEmpty() }?.joinToString { "${it.height}p${it.fps}" }
}

/**
 * Manifests for a live stream that just ended ([StreamSelection.isPostLive]), built with NewPipe's creator from the
 * extractor's own per-stream links. YouTube's ready-made manifest for it ([StreamInfo.getDashMpdUrl]) plays too, but
 * its links were refused after ~40 segments every time (probed 2026-11-26: 403 from segment 42 on, while the
 * per-stream link served all 400 asked for), so the video stalled every 20 s for fresh links. The creator asks
 * YouTube how many segments there are (one request per stream), so it runs here, on the extraction's thread, for
 * every stream the media source may use; the media source only reads what's ready ([cached]).
 */
object PostLiveManifests {
    private val pool = Executors.newFixedThreadPool(4)

    fun prepare(info: StreamInfo, picked: StreamSelection.Picked) {
        val durationSec = info.duration.takeIf { it > 0 } ?: return
        val streams = (StreamSelection.autoLadder(info) + listOfNotNull(picked.video, picked.audio))
            .filter { StreamSelection.isPostLive(it) && it.itagItem != null }
            .distinctBy { it.content }
        val startedAt = SystemClock.elapsedRealtime()
        val failures = streams.map { stream ->
            pool.submit<Throwable?> { runCatching { create(stream, durationSec) }.onFailure { e -> AppLog.w("Skipii", "post-live manifest for itag ${stream.itagItem?.id}", e) }.exceptionOrNull() }
        }.mapNotNull { it.get() }
        AppLog.i("Skipii", "post-live manifests for ${info.id}: ${streams.size - failures.size} of ${streams.size} in ${SystemClock.elapsedRealtime() - startedAt} ms")
        // A connection that stalled meanwhile: the load is tried again rather than kept without its manifests.
        failures.firstOrNull { Net.isStall(it) }?.let { throw java.io.InterruptedIOException("post-live manifests stalled for ${info.id}").apply { initCause(it) } }
    }

    private fun create(stream: Stream, durationSec: Long): String {
        val itag = stream.itagItem!!
        return org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubePostLiveStreamDvrDashManifestCreator
            .fromPostLiveStreamDvrStreamingUrl(stream.content, itag, itag.targetDurationSec, durationSec)
    }

    /** The manifest [prepare] made for [stream], or null (never a network request: callers may be on the main thread). */
    fun cached(stream: Stream): String? {
        val cache = org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubePostLiveStreamDvrDashManifestCreator.getCache()
        return if (cache.containsKey(stream.content)) cache.get(stream.content)?.second else null
    }
}
