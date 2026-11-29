package com.decio.skipii

import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/*
 * Live chat (0.6.8, docs/design/live-streams.html screens 2, 4 and the fullscreen column), read from YouTube's web
 * endpoints like the comments (CommentFeed): the watch page's `conversationBar.liveChatRenderer` gives the first
 * token ([LiveChatFeed.entryFrom]); `live_chat/get_live_chat` answers a page of messages and the next token with how
 * long to wait (10 s signed out); a past stream's chat replays through `live_chat/get_live_chat_replay` with the
 * player's position (`playerOffsetMs`), each message carrying its `videoOffsetTimeMsec`. All of it works signed out
 * (probed 2026-11-26); writing needs the account (`live_chat/send_message` with the params YouTube puts in the chat's
 * input box). Captures: live_chat_next.json, live_chat.json, live_chat_replay.json (test resources).
 */

/** The watch page's word on a video's chat: its first [token], a [replay] of a past stream, or [off]. */
@Immutable
data class LiveChatEntry(val token: String?, val replay: Boolean, val off: Boolean)

/** A piece of a chat message: words, or one of YouTube's emoji (custom ones are pictures). */
@Immutable
sealed interface ChatRun {
    data class Words(val text: String) : ChatRun
    data class Emoji(val text: String, val image: String?) : ChatRun
}

enum class ChatRole { None, Member, Moderator, Owner }

@Immutable
data class ChatMessage(
    val id: String,
    val author: String,
    val photo: String?,
    val runs: List<ChatRun>,
    val role: ChatRole = ChatRole.None,
    val verified: Boolean = false,
    /** A member's badge picture. */
    val badge: String? = null,
    /** A Super Chat / Sticker's amount ("$5.00"). */
    val amount: String? = null,
    /** A Super Chat's colours (ARGB), header then body. */
    val paidColors: Pair<Int, Int>? = null,
    /** A membership event's headline ("New member", "Member for 6 months"). */
    val headline: String? = null,
    val sticker: String? = null,
    /** Replays: where in the video it was sent. */
    val offsetMs: Long = -1,
    /** The author's channel, for a moderator's "remove everything by this person". */
    val authorChannelId: String? = null,
)

/** One answer from YouTube's chat endpoints. */
data class ChatPage(
    val added: List<ChatMessage>,
    val removed: Set<String>,
    val removedAuthors: Set<String>,
    val next: String?,
    val timeoutMs: Long,
    val topToken: String?,
    val allToken: String?,
    val sendParams: String?,
    val inputNote: String?,
)

object LiveChatFeed {
    /** From the watch (`next`) page: the chat's first token, or why there's none. Null = no chat at all (a plain video). */
    internal fun entryFrom(watch: JSONObject): LiveChatEntry? {
        val bar = watch.optJSONObject("contents")?.optJSONObject("twoColumnWatchNextResults")?.optJSONObject("conversationBar") ?: return null
        bar.optJSONObject("liveChatRenderer")?.let { chat ->
            val token = chat.optJSONArray("continuations")?.let { arr ->
                (0 until arr.length()).firstNotNullOfOrNull { arr.optJSONObject(it)?.optJSONObject("reloadContinuationData")?.optString("continuation")?.ifBlank { null } }
            }
            return LiveChatEntry(token, replay = chat.optBoolean("isReplay"), off = token == null)
        }
        // "Chat is disabled for this live stream." / "Live chat replay was turned off for this video."
        if (bar.optJSONObject("conversationBarRenderer") != null) return LiveChatEntry(null, replay = false, off = true)
        return null
    }

    /** "1,022" from the watch page's live view count (`videoViewCountRenderer` with isLive), or -1. */
    internal fun watchingFrom(root: JSONObject): Long {
        var found = -1L
        root.walk { key, obj ->
            if (found < 0 && key == "videoViewCountRenderer" && obj.optBoolean("isLive")) found = obj.optString("originalViewCount").toLongOrNull() ?: -1L
        }
        return found
    }

    suspend fun live(token: String): ChatPage = withContext(Dispatchers.IO) {
        parse(InnerTube.postAny("live_chat/get_live_chat", JSONObject().put("continuation", token)))
    }

    suspend fun replay(token: String, atMs: Long): ChatPage = withContext(Dispatchers.IO) {
        parse(
            InnerTube.postAny(
                "live_chat/get_live_chat_replay",
                JSONObject().put("continuation", token).put("currentPlayerState", JSONObject().put("playerOffsetMs", atMs.coerceAtLeast(0L).toString())),
            ),
        )
    }

    /** The current watching count (`updated_metadata`), or -1. */
    suspend fun watching(videoId: String): Long = withContext(Dispatchers.IO) {
        watchingFrom(InnerTube.postAny("updated_metadata", JSONObject().put("videoId", videoId)))
    }

    /** Sends [text] as the account; YouTube answers with the message as it shows it. */
    suspend fun send(params: String, text: String): ChatMessage? = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("params", params)
            .put("richMessage", JSONObject().put("textSegments", JSONArray().put(JSONObject().put("text", text))))
            .put("clientMessageId", java.util.UUID.randomUUID().toString().replace("-", "").take(24))
        val answer = InnerTube.post("live_chat/send_message", body)
        var sent: ChatMessage? = null
        answer.walk { key, obj -> if (sent == null && key == "liveChatTextMessageRenderer") sent = message(key, obj, -1) }
        sent
    }

    internal fun parse(root: JSONObject): ChatPage {
        val cont = root.optJSONObject("continuationContents")?.optJSONObject("liveChatContinuation")
            ?: return ChatPage(emptyList(), emptySet(), emptySet(), null, 10_000, null, null, null, null)
        var next: String? = null
        var timeout = 10_000L
        cont.optJSONArray("continuations")?.let { arr ->
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val data = listOf("invalidationContinuationData", "timedContinuationData", "reloadContinuationData", "liveChatReplayContinuationData")
                    .firstNotNullOfOrNull { c.optJSONObject(it) } ?: continue
                next = data.optString("continuation").ifBlank { null } ?: continue
                timeout = data.optLong("timeoutMs", data.optLong("timeUntilLastMessageMsec", 10_000L)).takeIf { it > 0 } ?: 10_000L
                break
            }
        }
        val added = ArrayList<ChatMessage>()
        val removed = HashSet<String>()
        val removedAuthors = HashSet<String>()
        fun action(a: JSONObject, offset: Long) {
            a.optJSONObject("addChatItemAction")?.optJSONObject("item")?.let { item ->
                item.keys().forEach { key -> item.optJSONObject(key)?.let { message(key, it, offset) }?.let(added::add) }
            }
            a.optJSONObject("markChatItemAsDeletedAction")?.optString("targetItemId")?.ifBlank { null }?.let(removed::add)
            a.optJSONObject("removeChatItemAction")?.optString("targetItemId")?.ifBlank { null }?.let(removed::add)
            a.optJSONObject("removeChatItemByAuthorAction")?.optString("externalChannelId")?.ifBlank { null }?.let(removedAuthors::add)
            a.optJSONObject("markChatItemsByAuthorAsDeletedAction")?.optString("externalChannelId")?.ifBlank { null }?.let(removedAuthors::add)
        }
        cont.optJSONArray("actions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val replay = a.optJSONObject("replayChatItemAction")
                if (replay != null) {
                    val offset = replay.optString("videoOffsetTimeMsec").toLongOrNull() ?: -1L
                    replay.optJSONArray("actions")?.let { inner -> for (j in 0 until inner.length()) inner.optJSONObject(j)?.let { action(it, offset) } }
                } else action(a, -1L)
            }
        }
        // Top chat / Live chat: the first answer's header has the full tokens (the watch page's are only stubs).
        var top: String? = null
        var all: String? = null
        cont.optJSONObject("header")?.findObject("sortFilterSubMenuRenderer")?.optJSONArray("subMenuItems")?.let { items ->
            for (i in 0 until items.length()) {
                val token = items.optJSONObject(i)?.optJSONObject("continuation")?.optJSONObject("reloadContinuationData")?.optString("continuation")?.ifBlank { null } ?: continue
                if (i == 0) top = token else if (i == 1) all = token
            }
        }
        val panel = cont.optJSONObject("actionPanel")
        val sendParams = panel?.findObject("sendLiveChatMessageEndpoint")?.optString("params")?.ifBlank { null }
        val note = if (sendParams != null) null else panel?.let { p ->
            p.findObject("liveChatRestrictedParticipationRenderer")?.text("message")
                ?: p.optJSONObject("messageRenderer")?.text("text")
        }
        return ChatPage(added, removed, removedAuthors, next, timeout, top, all, sendParams, note)
    }

    internal fun message(key: String, o: JSONObject, offset: Long): ChatMessage? {
        val id = o.optString("id").ifBlank { return null }
        var role = ChatRole.None
        var verified = false
        var badge: String? = null
        o.optJSONArray("authorBadges")?.let { arr ->
            for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i)?.optJSONObject("liveChatAuthorBadgeRenderer") ?: continue
                when (b.optJSONObject("icon")?.optString("iconType")) {
                    "OWNER" -> role = ChatRole.Owner
                    "MODERATOR" -> if (role != ChatRole.Owner) role = ChatRole.Moderator
                    "VERIFIED" -> verified = true
                    else -> b.optJSONObject("customThumbnail")?.thumbnails()?.firstOrNull()?.let {
                        badge = it
                        if (role == ChatRole.None) role = ChatRole.Member
                    }
                }
            }
        }
        val author = o.text("authorName") ?: o.optJSONObject("header")?.findObject("liveChatSponsorshipsHeaderRenderer")?.text("authorName").orEmpty()
        val photo = (o.optJSONObject("authorPhoto") ?: o.optJSONObject("header")?.findObject("authorPhoto"))?.thumbnails()?.lastOrNull()
        val runs = runsOf(o.optJSONObject("message"))
        val channelId = o.optString("authorExternalChannelId").ifBlank { null }
        // A Super Chat without its colours (missing fields read as 0, see-through): YouTube's blue tier.
        fun color(name: String) = o.optLong(name).toInt().takeIf { it != 0 } ?: 0xFF1E88E5.toInt()
        return when (key) {
            "liveChatTextMessageRenderer" -> if (runs.isEmpty()) null else ChatMessage(id, author, photo, runs, role, verified, badge, offsetMs = offset)
            "liveChatPaidMessageRenderer" -> ChatMessage(
                id, author, photo, runs, role, verified, badge,
                amount = o.text("purchaseAmountText"),
                paidColors = color("headerBackgroundColor") to color("bodyBackgroundColor"),
                offsetMs = offset,
            )
            "liveChatPaidStickerRenderer" -> ChatMessage(
                id, author, photo, emptyList(), role, verified, badge,
                amount = o.text("purchaseAmountText"),
                paidColors = color("backgroundColor").let { it to it },
                sticker = o.optJSONObject("sticker")?.thumbnails()?.lastOrNull(),
                offsetMs = offset,
            )
            "liveChatMembershipItemRenderer" -> ChatMessage(
                id, author, photo, runs, ChatRole.Member, verified, badge,
                headline = o.text("headerPrimaryText") ?: o.text("headerSubtext"),
                offsetMs = offset,
            )
            "liveChatSponsorshipsGiftPurchaseAnnouncementRenderer" -> ChatMessage(
                id, author, photo, emptyList(), ChatRole.Member, verified, badge,
                headline = o.optJSONObject("header")?.findObject("liveChatSponsorshipsHeaderRenderer")?.text("primaryText"),
                offsetMs = offset,
            )
            "liveChatSponsorshipsGiftRedemptionAnnouncementRenderer" -> if (runs.isEmpty()) null else ChatMessage(id, author, photo, runs, ChatRole.Member, verified, badge, headline = "", offsetMs = offset)
            else -> null
        }?.copy(authorChannelId = channelId)
    }

    private fun runsOf(message: JSONObject?): List<ChatRun> {
        val arr = message?.optJSONArray("runs") ?: return message?.optString("simpleText")?.ifBlank { null }?.let { listOf(ChatRun.Words(it)) }.orEmpty()
        val out = ArrayList<ChatRun>()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val emoji = r.optJSONObject("emoji")
            when {
                emoji != null -> {
                    val custom = emoji.optBoolean("isCustomEmoji")
                    val shortcut = emoji.optJSONArray("shortcuts")?.optString(0)?.ifBlank { null }
                    val text = if (!custom) emoji.optString("emojiId").ifBlank { shortcut.orEmpty() } else shortcut ?: emoji.optString("emojiId")
                    out += ChatRun.Emoji(text, if (custom) emoji.optJSONObject("image")?.thumbnails()?.lastOrNull() else null)
                }
                r.has("text") -> out += ChatRun.Words(r.optString("text"))
            }
        }
        return out
    }

    private fun JSONObject.thumbnails(): List<String>? = optJSONArray("thumbnails")?.let { arr ->
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("url")?.ifBlank { null }?.let { u -> if (u.startsWith("//")) "https:$u" else u } }
    }
}

/**
 * The open video's chat: polled only while something shows it ([attach]: the card, the panel, the fullscreen
 * column), so a stream left in the background costs no chat requests. Live: each page's messages are let out
 * evenly over the wait YouTube asks for, so they tick in rather than land ten at a time. Replay: the messages up
 * to the player's position, fetched ahead as it plays; a seek outside what's fetched starts over there.
 */
class LiveChatState(private val scope: CoroutineScope, private val position: () -> Long) {
    var videoId: String? = null
        private set
    var entry by mutableStateOf<LiveChatEntry?>(null)
        private set
    /** Oldest first, at most [MAX]. */
    val messages = mutableStateListOf<ChatMessage>()
    /** Top chat (YouTube's default; potential spam held back) rather than All. */
    var top by mutableStateOf(true)
        private set
    /** Both tokens known: the Top / All switch shows. */
    var canSwitch by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Signed in and YouTube offered the input box. */
    var canSend by mutableStateOf(false)
        private set
    /** Why there's no input box (members only, subscribers only…), YouTube's words. */
    var inputNote by mutableStateOf<String?>(null)
        private set
    var draft by mutableStateOf("")
    var sending by mutableStateOf(false)
        private set
    var sendError by mutableStateOf<String?>(null)
        private set
    /** The current watching count (refreshed while shown), -1 = not known. */
    var watching by mutableLongStateOf(-1L)
        private set

    val available: Boolean get() = entry?.let { it.token != null && !it.off } == true

    private var users = 0
    private var job: Job? = null
    private var countJob: Job? = null
    private var sendJob: Job? = null
    private var sendParams: String? = null
    private var topToken: String? = null
    private var allToken: String? = null
    private var next: String? = null

    fun clearFor(id: String?) {
        job?.cancel(); countJob?.cancel(); sendJob?.cancel()
        videoId = id
        entry = null
        messages.clear()
        top = true; canSwitch = false; loading = false; error = null
        canSend = false; inputNote = null; draft = ""; sending = false; sendError = null
        watching = -1L
        sendParams = null; topToken = null; allToken = null; next = null
    }

    /** The watch page said what [id]'s chat is (CommentFeed). */
    fun use(id: String, entry: LiveChatEntry?, watching: Long) {
        if (id != videoId) return
        this.entry = entry
        if (watching >= 0) this.watching = watching
        restart()
    }

    /** Something shows the chat: polling runs while anything does. Returns the detach. */
    fun attach(): () -> Unit {
        users++
        if (users == 1) restart()
        return {
            users--
            if (users <= 0) { users = 0; job?.cancel(); countJob?.cancel() }
        }
    }

    fun switchTo(topChat: Boolean) {
        if (topChat == top) return
        top = topChat
        next = null
        messages.clear()
        restart()
    }

    private fun restart() {
        job?.cancel(); countJob?.cancel()
        val e = entry ?: return
        val id = videoId ?: return
        if (users == 0 || e.off || e.token == null) return
        loading = messages.isEmpty()
        job = scope.launch { if (e.replay) runReplay(id, e.token) else runLive(id, e.token) }
        if (!e.replay) countJob = scope.launch {
            while (isActive) {
                delay(30_000L)
                runCatching { LiveChatFeed.watching(id) }.getOrNull()?.takeIf { it >= 0 && videoId == id }?.let { watching = it }
            }
        }
    }

    private fun take(page: ChatPage) {
        page.topToken?.let { topToken = it }
        page.allToken?.let { allToken = it }
        canSwitch = topToken != null && allToken != null
        sendParams = page.sendParams ?: sendParams
        canSend = Account.signedIn && sendParams != null
        inputNote = page.inputNote
        if (page.removed.isNotEmpty() || page.removedAuthors.isNotEmpty()) {
            messages.removeAll { it.id in page.removed || (it.authorChannelId != null && it.authorChannelId in page.removedAuthors) }
        }
    }

    private fun add(message: ChatMessage) {
        if (messages.any { it.id == message.id }) return
        messages.add(message)
        if (messages.size > MAX) messages.removeRange(0, messages.size - MAX)
    }

    private suspend fun runLive(id: String, first: String) {
        var token = next ?: (if (top) topToken else allToken) ?: first
        var firstPage = messages.isEmpty()
        var failures = 0
        while (scope.isActiveFor(id)) {
            val page = try {
                LiveChatFeed.live(token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures++
                AppLog.w("Skipii", "live chat for $id: ${e.javaClass.simpleName} (${failures})")
                if (messages.isEmpty()) error = str(R.string.live_chat_failed)
                loading = false
                // A kept token can expire (the chat was off screen for a while): start over from the chat's own.
                if (failures == 2) { next = null; token = (if (top) topToken else allToken) ?: first; firstPage = messages.isEmpty() }
                delay((5_000L * failures).coerceAtMost(30_000L))
                continue
            }
            failures = 0
            error = null
            loading = false
            take(page)
            val wait = page.timeoutMs.coerceIn(1_500L, 12_000L)
            if (firstPage) {
                // The watch page's stub token is Top chat; All was asked for: the first answer's own All token.
                if (!top && allToken != null && token != allToken) { token = allToken!!; continue }
                // The chat so far, all at once.
                page.added.forEach(::add)
                firstPage = false
            }
            next = page.next ?: run {
                AppLog.i("Skipii", "live chat for $id: no more pages (the stream ended?)")
                page.added.forEach(::add)
                return
            }
            token = next!!
            var waited = 0L
            // Only what isn't shown yet (the first page's, or a message just sent, is), let out over the wait so they
            // tick in (each page holds ~10 s of chat).
            val fresh = page.added.filter { m -> messages.none { it.id == m.id } }
            if (fresh.isNotEmpty()) {
                val step = (wait / fresh.size).coerceAtMost(1_000L)
                fresh.forEach { add(it); delay(step); waited += step }
            }
            delay((wait - waited).coerceAtLeast(500L))
        }
    }

    private suspend fun runReplay(id: String, first: String) {
        val fetched = ArrayList<ChatMessage>()
        val seen = HashSet<String>()
        var token: String? = null
        var until = -1L
        var from = Long.MAX_VALUE
        var done = false
        var fetchedAt = 0L
        while (scope.isActiveFor(id)) {
            val at = position()
            // Starting over: nothing asked yet, or a seek outside what's fetched.
            val restart = token == null || at < from - 2_000L || (!done && at > until + 30_000L)
            if (restart) { fetched.clear(); seen.clear(); token = (if (top) topToken else allToken) ?: first; until = -1L; from = at; done = false }
            // Ahead as it plays, at most every 3 s (a quiet stretch answers with nothing, and would be asked again at once).
            val now = android.os.SystemClock.elapsedRealtime()
            if (!done && (restart || at > until - 15_000L) && (restart || now - fetchedAt >= 3_000L)) {
                fetchedAt = now
                val page = try {
                    LiveChatFeed.replay(token!!, at)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.w("Skipii", "chat replay for $id: ${e.javaClass.simpleName}")
                    if (messages.isEmpty()) error = str(R.string.live_chat_failed)
                    loading = false
                    delay(5_000L)
                    continue
                }
                error = null
                loading = false
                take(page)
                page.added.filter { it.offsetMs >= 0 && seen.add(it.id) }.let { fresh ->
                    fetched += fresh
                    fetched.sortBy { it.offsetMs }
                }
                // A long replay: what's well behind the player goes (a seek back there fetches it again).
                if (fetched.size > REPLAY_KEPT) {
                    val drop = fetched.size - REPLAY_KEPT
                    fetched.subList(0, drop).onEach { seen.remove(it.id) }.clear()
                    from = fetched.first().offsetMs
                }
                from = minOf(from, fetched.firstOrNull()?.offsetMs ?: at)
                // A page reaches at least this far: what it held, or (a quiet stretch) the next few seconds.
                // (A quiet stretch moves it past the 15 s look-ahead, so a paused player doesn't ask again every 3 s: Neon.)
                until = maxOf(until, fetched.lastOrNull()?.offsetMs ?: at, if (page.added.isEmpty()) maxOf(until, at) + 20_000L else at)
                if (page.next == null) done = true else token = page.next
            }
            val shown = fetched.filter { it.offsetMs <= at }.takeLast(MAX)
            if (shown.lastOrNull()?.id != messages.lastOrNull()?.id) {
                val tail = messages.lastOrNull()?.let { last -> shown.indexOfFirst { it.id == last.id } } ?: -1
                if (tail >= 0) shown.drop(tail + 1).forEach(::add) else { messages.clear(); messages.addAll(shown) }
            }
            delay(500L)
        }
    }

    private fun CoroutineScope.isActiveFor(id: String) = isActive && videoId == id

    fun send() {
        val text = draft.trim()
        val params = sendParams ?: return
        val id = videoId ?: return
        if (text.isEmpty() || sending) return
        sending = true
        sendError = null
        // Cancelled by the next video (clearFor); its answer only ever lands in this video's chat (Neon).
        sendJob = scope.launch {
            try {
                val sent = LiveChatFeed.send(params, text)
                if (videoId != id) return@launch
                draft = ""
                sent?.let(::add)
                AppLog.i("Skipii", "live chat: message sent")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Skipii", "live chat: send failed (${e.javaClass.simpleName})")
                if (videoId == id) sendError = str(R.string.live_chat_send_failed)
            } finally {
                if (videoId == id) sending = false
            }
        }
    }

    private companion object {
        const val MAX = 200
        const val REPLAY_KEPT = 3_000
    }
}

// ── UI ──────────────────────────────────────────────────────────────────────

/** Keeps [state] polling while this is on screen. */
@Composable
fun AttachChat(state: LiveChatState) {
    DisposableEffect(state, state.videoId) {
        val detach = state.attach()
        onDispose { detach() }
    }
}

/** The card under the video (screen 2): Live chat · Top chat, the newest messages ticking in; tap = the panel. */
@Composable
fun LiveChatCard(state: LiveChatState, onOpen: () -> Unit) {
    val entry = state.entry ?: return
    val c = MaterialTheme.colorScheme
    if (!entry.off) AttachChat(state)
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .pressable(enabled = state.available, pressedScale = 0.98f, onClick = onOpen)
            .clip(shape)
            .background(c.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!entry.replay) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(LiveRed))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                stringResource(if (entry.replay) R.string.live_chat_replay else R.string.live_chat),
                fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.weight(1f),
            )
            if (state.canSwitch) Text(stringResource(if (state.top) R.string.live_chat_top else R.string.live_chat_all), color = c.onSurfaceVariant, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        when {
            entry.off -> Text(stringResource(R.string.live_chat_off), color = c.onSurfaceVariant, fontSize = 13.5.sp)
            state.messages.isNotEmpty() -> state.messages.takeLast(2).forEach { ChatLine(it, compact = true) }
            state.loading -> CircularProgressIndicator(color = c.primary, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
            state.error != null -> Text(state.error.orEmpty(), color = c.onSurfaceVariant, fontSize = 13.5.sp)
            else -> Text(stringResource(R.string.live_chat_waiting), color = c.onSurfaceVariant, fontSize = 13.5.sp)
        }
    }
}

/** The chat as a panel under the video (screen 4), the comments' shell: newest at the bottom, Jump to newest, the box to write in. */
@Composable
fun LiveChatPanel(state: LiveChatState, partialTop: Dp, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val entry = state.entry
    AttachChat(state)
    PlayerPanel(
        partialTop = partialTop,
        onClose = onClose,
        closeLabel = stringResource(R.string.live_chat_close),
        title = {
            Text(
                stringResource(if (entry?.replay == true) R.string.live_chat_replay else R.string.live_chat),
                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            if (state.canSwitch) {
                Spacer(Modifier.width(12.dp))
                ChatSwitch(state)
            }
        },
    ) { listModifier ->
        val list = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val reversed = state.messages.asReversed()
        // Index 0 is the newest, at the bottom: new messages keep the list there unless it was scrolled up.
        val away by remember { derivedStateOf { list.firstVisibleItemIndex > 2 } }
        Box(listModifier) {
            LazyColumn(state = list, reverseLayout = true, contentPadding = PaddingValues(top = 8.dp, bottom = 10.dp), modifier = Modifier.fillMaxWidth()) {
                items(reversed, key = { it.id }) { ChatLine(it, Modifier.padding(horizontal = 20.dp, vertical = 5.dp)) }
                if (state.messages.isEmpty()) item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                        when {
                            state.loading -> CircularProgressIndicator(color = c.primary, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                            else -> Text(state.error ?: stringResource(if (entry?.off == true) R.string.live_chat_off else R.string.live_chat_waiting), color = c.onSurfaceVariant, fontSize = 14.sp)
                        }
                    }
                }
            }
            val jump by animateFloatAsState(if (away) 1f else 0f, tween(180), label = "chatJump")
            if (jump > 0f) Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .graphicsLayer { alpha = jump; translationY = (1f - jump) * 12.dp.toPx() }
                    .clip(CircleShape)
                    .background(c.primaryContainer)
                    .pressable { scope.launch { list.animateScrollToItem(0) } }
                    .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = c.onPrimaryContainer, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.live_chat_newest), color = c.onPrimaryContainer, fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
            }
        }
        when {
            entry?.replay == true -> Unit
            state.canSend -> ChatComposer(state)
            else -> Text(
                state.inputNote?.takeIf { Account.signedIn } ?: stringResource(if (Account.signedIn) R.string.live_chat_cant_send else R.string.live_chat_sign_in),
                color = c.onSurfaceVariant, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().background(c.surfaceContainer).padding(horizontal = 20.dp, vertical = 14.dp),
            )
        }
        Spacer(Modifier.fillMaxWidth().background(c.surfaceContainer).windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/** Top chat · All, as a small segmented pill (the mockup's). */
@Composable
private fun ChatSwitch(state: LiveChatState) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.clip(CircleShape).background(c.surfaceContainerHighest).padding(3.dp)) {
        listOf(true to R.string.live_chat_top, false to R.string.live_chat_all).forEach { (topChat, label) ->
            val on = state.top == topChat
            Box(
                Modifier.clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHighest)
                    .pressable(pressedScale = 0.95f) { state.switchTo(topChat) }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text(stringResource(label), color = if (on) c.onPrimary else c.onSurfaceVariant, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ChatComposer(state: LiveChatState) {
    val c = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val view = LocalView.current
    fun send() {
        focus.clearFocus(force = true)
        keyboard?.hide()
        view.postDelayed({ view.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0) }, 120)
        state.send()
    }
    Column(Modifier.fillMaxWidth().background(c.surfaceContainer).padding(horizontal = 12.dp, vertical = 10.dp)) {
        state.sendError?.let { Text(it, color = c.error, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(c.surfaceContainerHighest).padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (state.draft.isEmpty()) {
                    val name = Account.profile?.name
                    Text(if (name != null) stringResource(R.string.live_chat_hint, name) else stringResource(R.string.live_chat_hint_plain), color = c.onSurfaceVariant, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = state.draft,
                    onValueChange = { state.draft = it.take(200) },
                    textStyle = OwnDirectionText.merge(TextStyle(color = c.onSurface, fontSize = 15.sp)),
                    cursorBrush = SolidColor(c.primary),
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, capitalization = KeyboardCapitalization.Sentences),
                    keyboardActions = KeyboardActions(onSend = { send() }, onDone = { send() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(8.dp))
            val can = state.draft.isNotBlank() && !state.sending
            Box(
                Modifier.size(46.dp).pressable(enabled = can) { send() }.clip(CircleShape).background(if (can) c.primary else c.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (state.sending) CircularProgressIndicator(color = c.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.live_chat_send), tint = if (can) c.onPrimary else c.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * The chat over the right edge of the fullscreen video (Derek: yes to chat in fullscreen): the newest messages on a
 * dark fade, white words; touches pass through to the video.
 */
@Composable
fun LiveChatColumn(state: LiveChatState, modifier: Modifier = Modifier) {
    AttachChat(state)
    Box(
        modifier
            .clipToBounds()
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, 0.18f to Color.Black), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            }
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0f), 0.18f to Color.Black.copy(alpha = 0.72f), 1f to Color.Black.copy(alpha = 0.72f))),
    ) {
        // The newest at the bottom; older ones run off the top (cut there, under a fade).
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Bottom, unbounded = true)
                .padding(start = 34.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.messages.isEmpty()) Text(
                state.error ?: stringResource(if (state.entry?.off == true) R.string.live_chat_off else R.string.live_chat_waiting),
                color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp,
            )
            state.messages.takeLast(9).forEach { ChatLine(it, onDark = true, compact = true) }
        }
    }
}

/** YouTube's live red, kept in every theme (the badge means the same thing everywhere). */
val LiveRed = Color(0xFFE6002E)

/** One message: picture, name (coloured by role), words with emoji inline; Super Chats on their own colours. */
@Composable
fun ChatLine(m: ChatMessage, modifier: Modifier = Modifier, onDark: Boolean = false, compact: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val size = if (compact) 20.dp else 24.dp
    val fontSize = if (compact) 12.5.sp else 13.5.sp
    val ink = if (onDark) Color.White else c.onSurface
    val nameColor = when (m.role) {
        ChatRole.Owner -> if (onDark) Color(0xFFFFD600) else c.primary
        ChatRole.Moderator -> Color(0xFF5E84F1)
        ChatRole.Member -> if (onDark) Color(0xFF7CDB8A) else Color(0xFF2BA640)
        ChatRole.None -> if (onDark) Color.White.copy(alpha = 0.66f) else c.onSurfaceVariant
    }
    val paid = m.paidColors
    val box = if (paid != null || m.headline != null) {
        val bg = paid?.let { Color(it.first) } ?: (if (onDark) Color(0xFF0F9D58).copy(alpha = 0.55f) else Color(0xFF0F9D58).copy(alpha = 0.16f))
        Modifier.padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp)).background(bg).padding(horizontal = 10.dp, vertical = 7.dp)
    } else Modifier
    val boxInk = paid?.let { if (Color(it.first).luminance() > 0.5f) Color.Black else Color.White } ?: ink
    val boxName = if (paid != null) boxInk.copy(alpha = 0.8f) else nameColor
    Row(modifier.fillMaxWidth().then(box), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(size).clip(CircleShape).background(c.tertiaryContainer)) {
            if (m.photo != null) AsyncImage(model = m.photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        }
        Spacer(Modifier.width(8.dp))
        val emoji = remember(m.id) { HashMap<String, InlineTextContent>() }
        val text = remember(m.id, boxName, boxInk) {
            buildAnnotatedString {
                withStyle(SpanStyle(color = boxName, fontWeight = FontWeight.Bold)) {
                    append(m.author)
                    if (m.verified || m.role == ChatRole.Moderator || m.role == ChatRole.Owner) append(" ✓")
                }
                if (m.amount != null) withStyle(SpanStyle(color = boxInk, fontWeight = FontWeight.ExtraBold)) { append("  " + m.amount) }
                if (!m.headline.isNullOrBlank()) withStyle(SpanStyle(color = boxInk, fontWeight = FontWeight.ExtraBold)) { append("  " + m.headline) }
                if (m.runs.isNotEmpty()) append(if (m.amount != null || !m.headline.isNullOrBlank()) "\n" else "  ")
                withStyle(SpanStyle(color = boxInk)) {
                    m.runs.forEachIndexed { i, run ->
                        when (run) {
                            is ChatRun.Words -> append(run.text)
                            is ChatRun.Emoji -> if (run.image == null) append(run.text) else {
                                val key = "e$i"
                                emoji[key] = InlineTextContent(Placeholder(1.25.em, 1.25.em, PlaceholderVerticalAlign.TextCenter)) {
                                    AsyncImage(model = run.image, contentDescription = run.text, modifier = Modifier.size(20.dp))
                                }
                                appendInlineContent(key, run.text)
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(text, inlineContent = emoji, fontSize = fontSize, lineHeight = (fontSize.value * 1.35f).sp, maxLines = if (compact) 3 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            if (m.sticker != null) AsyncImage(model = m.sticker, contentDescription = null, modifier = Modifier.padding(top = 4.dp).size(56.dp))
        }
    }
}
