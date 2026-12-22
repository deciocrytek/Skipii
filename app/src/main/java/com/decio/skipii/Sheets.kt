package com.decio.skipii

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.zIndex
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import android.view.inputmethod.InputMethodManager

// ── Long-press options ─────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoOptionsSheet(
    video: VideoItem, player: PlayerState, onDismiss: () -> Unit,
    /** Opened in a playlist of the account's: "Remove from …" and what it does (#65). */
    remove: Pair<String, () -> Unit>? = null,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    var choosingChapter by remember(video.id) { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
    ) {
        Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(video.thumbnail, Modifier.width(112.dp).aspectRatio(16f / 9f), radius = 14)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(video.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(video.channel, color = c.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
            }
        }
        // A scheduled stream can't be queued (nothing to play yet) or downloaded; a live one can't be downloaded.
        // A video already in the queue (#49) can move up to next or leave it, never be queued a second time;
        // the one playing has nothing to queue.
        if (choosingChapter) {
            ChapterPicker(video, player, onDismiss)
            return@ModalBottomSheet
        }
        val queuedAt = player.queue.indexOfFirst { it.id == video.id && it.chapter == null }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (queuedAt >= 0) {
                if (queuedAt > 0) OptionRow(Icons.Rounded.PlaylistPlay, stringResource(R.string.ui_play_next)) { player.moveToNext(queuedAt); onDismiss() }
                OptionRow(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.ui_remove_from_queue)) { player.removeQueued(queuedAt); onDismiss() }
            } else if (!video.upcoming && player.current?.id != video.id) {
                OptionRow(Icons.Rounded.PlaylistPlay, stringResource(R.string.ui_play_next)) { player.playNext(video); onDismiss() }
                OptionRow(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.ui_add_to_queue)) { player.addToQueue(video); onDismiss() }
            }
            if (!video.live && !video.upcoming) {
                OptionRow(Icons.AutoMirrored.Rounded.List, stringResource(R.string.chapter_queue)) { choosingChapter = true }
            }
            if (Account.signedIn) {
                OptionRow(Icons.Rounded.WatchLater, stringResource(R.string.ui_save_to_watch_later)) { player.saveToWatchLater(video); onDismiss() }
                OptionRow(Icons.Rounded.LibraryAdd, stringResource(R.string.ui_save_to_playlist)) { onDismiss(); player.openPlaylists(video) }
            }
            if (!video.live && !video.upcoming) OptionRow(Icons.Rounded.Download, stringResource(if (Downloads.isReady(video.id)) R.string.dl_action_done else R.string.dl_action)) {
                onDismiss(); player.downloadTarget = video
            }
            remove?.let { (label, action) -> OptionRow(Icons.Rounded.Delete, label) { onDismiss(); action() } }
            OptionRow(Icons.Rounded.Share, stringResource(R.string.ui_share)) {
                shareLink(context, "https://youtu.be/${video.id}", video.title)
                onDismiss()
            }
            // Your feed (0.6.0): the channel's videos leave Home and Subscriptions; Undo puts them back.
            if (video.channelId() != null && FeedFilters.mutedChannels.none { it.id == video.channelId() }) {
                OptionRow(Icons.Rounded.Block, stringResource(R.string.feed_mute_channel)) {
                    onDismiss()
                    FeedFilters.muteChannelOf(video)?.let { ref ->
                        val message = str(R.string.feed_muted, ref.name.ifBlank { video.channel })
                        player.actionMessage = message
                        player.actionUndo = message to { FeedFilters.unmute(ref) }
                    }
                }
            }
            // Only cards from the account's own feeds carry these (#16).
            video.feedback?.notInterested?.let {
                OptionRow(Icons.Rounded.DoNotDisturbOn, stringResource(R.string.ui_not_interested)) { player.notInterested(video); onDismiss() }
            }
            video.feedback?.dontRecommend?.let {
                OptionRow(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.ui_dont_recommend_channel)) { player.dontRecommendChannel(video); onDismiss() }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ── Save to playlist (GitHub issue #12) ─────────────────────────────────────────

/**
 * Every playlist on the account (Watch later first) with a check for the ones holding the
 * video; a tap adds or removes it there and then. "New playlist" makes one with the video in it.
 * Writes run in [PlayerState], so closing the sheet never cancels one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveToPlaylistSheet(player: PlayerState, video: VideoItem, maxHeight: Dp) {
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = player::closePlaylists,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
        // The video above stays as it is, as with the comments; a tap there still closes the sheet.
        scrimColor = Color.Transparent,
    ) {
        // Always exactly [maxHeight] tall (where the comments panel rests), handle and nav bar
        // included, like the comments: a sheet sized to its content set off for the spinner's
        // height and changed course when the playlists arrived (a hiccup mid-rise). Sized here,
        // not on the sheet: a size on the sheet's own modifier also becomes the height it rests
        // against, so it hung from the top.
        val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val listHeight = (maxHeight - SheetHandleHeight - nav).coerceAtLeast(240.dp)
        Box(Modifier.height(listHeight)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.ui_save_to_playlist),
                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                video.title, color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp),
            )
            val choices = player.playlistChoices
            val error = player.playlistError
            when {
                error != null -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error, color = c.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    PillButton(stringResource(R.string.ui_try_again), { player.openPlaylists(video) })
                }
                choices == null -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(28.dp))
                }
                else -> {
                    choices.forEach { choice ->
                        PlaylistChoiceRow(choice) { player.setInPlaylist(video, choice, add = choice.contains != true) }
                    }
                    NewPlaylistRow { title, privacy -> player.createPlaylist(video, title, privacy) }
                }
            }
        }
        // "Saved to …" lands over the list: the sheet is its own window, so the player's own
        // note would sit hidden underneath it.
        SheetMessage(player.actionMessage, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
        }
    }
}

/** The player's confirmation pill inside a sheet: rises and fades in, sinks out (the player clears it). */
@Composable
private fun SheetMessage(message: String?, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    // Keeps the last text while it fades out.
    val last = remember { arrayOfNulls<String>(1) }
    if (message != null) last[0] = message
    val t by animateFloatAsState(
        if (message != null) 1f else 0f,
        if (reduced) snap() else if (message != null) spring(dampingRatio = 0.7f, stiffness = 520f) else tween(180, easing = Motion.Exit),
        label = "sheetMessage",
    )
    val text = last[0] ?: return
    if (t == 0f && message == null) return
    Box(
        modifier
            .graphicsLayer {
                alpha = t.coerceIn(0f, 1f)
                translationY = (1f - t) * 24.dp.toPx()
                val sc = 0.9f + 0.1f * t
                scaleX = sc; scaleY = sc
            }
            .clip(CircleShape)
            .background(c.inverseSurface)
            .padding(horizontal = 18.dp, vertical = 11.dp),
    ) { Text(text, color = c.inverseOnSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}

/** Material's drag handle: 4 dp bar with 22 dp above and below. */
private val SheetHandleHeight = 48.dp

@Composable
private fun PlaylistChoiceRow(choice: PlaylistChoice, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val on = choice.contains == true
    Row(
        Modifier.fillMaxWidth().pressable(pressedScale = 0.98f, onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Picking one plays Save's drop on its icon (and a haptic).
        FlourishIcon(
            if (choice.id == "WL") Icons.Rounded.WatchLater else Icons.Rounded.PlaylistPlay, null,
            active = on, kind = Flourish.Drop, tint = c.onSurface, size = 24.dp, sparkColor = c.primary,
        )
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(choice.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            privacyLabel(choice.privacy)?.let { Text(stringResource(it), color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
        Spacer(Modifier.width(12.dp))
        // Filled check when the video is in it; an empty tonal circle when it isn't. Picking
        // fills it with a squish and the check pops in; unpicking shrinks the check away.
        val reduced = rememberReducedMotion()
        val fill by androidx.compose.animation.animateColorAsState(
            if (on) c.primary else c.surfaceContainerHighest, if (reduced) snap() else tween(200), label = "choiceFill",
        )
        val check by animateFloatAsState(
            if (on) 1f else 0f,
            if (reduced) snap() else if (on) spring(dampingRatio = 0.45f, stiffness = 650f) else tween(140, easing = Motion.Exit),
            label = "choiceCheck",
        )
        Box(
            Modifier.size(26.dp).squishOn(on).clip(CircleShape).background(fill),
            contentAlignment = Alignment.Center,
        ) {
            if (check > 0f) Icon(
                Icons.Rounded.Check, if (on) stringResource(R.string.ui_saved) else null, tint = c.onPrimary,
                modifier = Modifier.size(18.dp).graphicsLayer {
                    scaleX = check; scaleY = check
                    alpha = check.coerceIn(0f, 1f)
                    rotationZ = (1f - check) * -30f
                },
            )
        }
    }
}

@StringRes
private fun privacyLabel(privacy: String?): Int? = when (privacy) {
    "PRIVATE" -> R.string.ui_privacy_private
    "UNLISTED" -> R.string.ui_privacy_unlisted
    "PUBLIC" -> R.string.ui_privacy_public
    else -> null
}

@Composable
private fun NewPlaylistRow(onCreate: (title: String, privacy: String) -> Unit) {
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    if (!open) {
        OptionRow(Icons.Rounded.Add, stringResource(R.string.ui_new_playlist)) { open = true }
        return
    }
    var title by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf("PRIVATE") }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    fun create() {
        val name = title.trim()
        if (name.isEmpty()) return
        // As on every field: Done closes the keyboard (the window-level hide comes later or the IME undoes it).
        focus.clearFocus(force = true)
        keyboard?.hide()
        view.postDelayed({ view.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0) }, 120)
        onCreate(name, privacy)
        open = false
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(c.surfaceContainerHigh).padding(horizontal = 20.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (title.isEmpty()) Text(stringResource(R.string.ui_playlist_name), color = c.onSurfaceVariant, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            BasicTextField(
                value = title,
                onValueChange = { title = it.take(150) },
                singleLine = true,
                textStyle = OwnDirectionText.merge(TextStyle(color = c.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)),
                cursorBrush = SolidColor(c.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
                keyboardActions = KeyboardActions(onDone = { create() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).onPreviewKeyEvent { e ->
                    if (e.key == Key.Enter || e.key == Key.NumPadEnter) {
                        if (e.type == KeyEventType.KeyDown) create()
                        true
                    } else false
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("PRIVATE", "UNLISTED", "PUBLIC").forEach { key ->
                    val on = privacy == key
                    Box(
                        Modifier
                            .pressable { privacy = key }
                            .clip(RoundedCornerShape(if (on) 18.dp else 10.dp))
                            .background(if (on) c.secondaryContainer else c.surfaceContainerHighest)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) { Text(stringResource(privacyLabel(key)!!), color = if (on) c.onSecondaryContainer else c.onSurfaceVariant, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                }
            }
            Spacer(Modifier.width(8.dp))
            val ready = title.isNotBlank()
            Box(
                Modifier
                    .pressable(enabled = ready, onClick = ::create)
                    .clip(CircleShape)
                    .background(c.primary)
                    .graphicsLayer { alpha = if (ready) 1f else 0.4f }
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) { Text(stringResource(R.string.ui_create), color = c.onPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        }
    }
}

@Composable
private fun OptionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().pressable(pressedScale = 0.98f, onClick = onClick).padding(horizontal = 24.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.onSurface)
        Spacer(Modifier.width(18.dp))
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

// ── Queue ──────────────────────────────────────────────────────────────────────

/** Card under the player when something is queued; opens the queue sheet. */
@Composable
fun QueueCard(player: PlayerState, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val queue = player.queue
    // Once the queue empties (Clear, or its last video started), the card keeps what it
    // showed while it slides away and its space closes.
    var shown by remember { mutableStateOf(queue.firstOrNull()?.let { it to queue.size }) }
    LaunchedEffect(queue) { if (queue.isNotEmpty()) shown = queue.first() to queue.size }
    val leaving = queue.isEmpty()
    val (next, count) = queue.firstOrNull()?.let { it to queue.size } ?: shown ?: return
    val slide = remember { Animatable(0f) }
    val size = remember { Animatable(1f, visibilityThreshold = 0.0005f) }
    LaunchedEffect(leaving) {
        if (!leaving) { slide.snapTo(0f); size.snapTo(1f); return@LaunchedEffect }
        slide.animateTo(1f, tween(SlideAwayMs, easing = Motion.Exit))
        size.animateTo(0f, QueueCloseSpec)
        if (player.queue.isEmpty()) shown = null
    }
    SlideAway(slide = { slide.value }, size = { size.value }) {
        Row(
            Modifier
                .padding(top = 16.dp)
                .fillMaxWidth()
                .pressable(enabled = !leaving, pressedScale = 0.98f, onClick = onOpen)
                .clip(RoundedCornerShape(24.dp))
                .background(c.secondaryContainer)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Thumbnail(next.thumbnail, Modifier.width(88.dp).aspectRatio(16f / 9f), radius = 12)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    plural(R.plurals.ui_queue_count, count.toLong(), count),
                    color = c.onSecondaryContainer, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                )
                Text(next.chapter?.let { listOf(it.title, formatDuration(it.durationMs)).joinDots() } ?: next.title, color = c.onSecondaryContainer, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            // Its own tap: clearing doesn't open the sheet.
            Row(
                Modifier
                    .pressable(enabled = !leaving) { player.clearQueue() }
                    .clip(CircleShape)
                    .background(c.secondary)
                    .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ClearAll, null, tint = c.onSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.ui_clear), color = c.onSecondary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(player: PlayerState, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val tv = LocalWindowLayout.current.tv
    val reduced = rememberReducedMotion()
    val listState = rememberLazyListState()
    // Clear empties the queue at once; the rows it had stay on screen to slide away.
    var leavingRows by remember { mutableStateOf<List<VideoItem>?>(null) }
    /** Ms into the rows' staggered slide; on the animation clock so the close never starts early. */
    val sweep = remember { Animatable(0f) }
    val rows = leavingRows ?: player.queue
    // A key per queue entry that follows it as it moves (the same video can be queued twice, so ids won't do).
    var nextKey by remember { mutableIntStateOf(1) }
    val rowKeys = remember { mutableStateListOf<Pair<Int, String>>() }
    if (rowKeys.size != rows.size || rowKeys.indices.any { rowKeys[it].second != rows[it].id }) {
        val pool = HashMap<String, ArrayDeque<Int>>()
        rowKeys.forEach { (k, id) -> pool.getOrPut(id) { ArrayDeque() }.addLast(k) }
        val rebuilt = rows.map { v -> (pool[v.id]?.removeFirstOrNull() ?: nextKey++) to v.id }
        rowKeys.clear()
        rowKeys.addAll(rebuilt)
    }
    fun indexOf(key: Int) = rowKeys.indexOfFirst { it.first == key }
    // The row's key goes with it: matched again by video id, a twin of the same video queued twice took over the
    // removed row's key, and with it the row's state (slid away, its red tray filling the slot).
    fun remove(key: Int) {
        val at = indexOf(key)
        if (at < 0) return
        rowKeys.removeAt(at)
        player.removeFromQueue(at)
    }
    val reorder = remember(listState) { QueueReorder(listState) }
    reorder.move = { from, to ->
        if (from in rowKeys.indices && to in rowKeys.indices) {
            rowKeys.add(to, rowKeys.removeAt(from))
            player.moveInQueue(from, to)
        }
    }
    val canReorder = !tv && leavingRows == null && rows.size > 1
    // A row held against the list's top or bottom edge scrolls the list under it.
    val edge = with(androidx.compose.ui.platform.LocalDensity.current) { QueueEdgeZone.toPx() to QueueEdgeSpeed.toPx() }
    LaunchedEffect(reorder.key != null) {
        while (reorder.key != null) {
            androidx.compose.runtime.withFrameNanos { }
            val speed = reorder.edgeScroll(edge.first, edge.second)
            if (speed != 0f) {
                listState.scrollBy(speed)
                if (reorder.reslot()) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }
    /** 0 = the list, 1 = the empty state; between, the space closes from one height to the other. */
    val emptied = remember { Animatable(if (player.queue.isEmpty()) 1f else 0f, visibilityThreshold = 0.0005f) }
    LaunchedEffect(player.queue.isEmpty()) {
        if (leavingRows == null) emptied.animateTo(if (player.queue.isEmpty()) 1f else 0f, QueueCloseSpec)
    }
    val clearAlpha by animateFloatAsState(if (leavingRows == null && player.queue.isNotEmpty()) 1f else 0f, label = "clearAlpha")
    val totalSec = remember(player.queue) { queueTotalDurationSec(player.queue) }
    val runtime = compactDurationFromMs(totalSec * 1000L)?.let { formatCompactDuration(it) }
    val summary = if (player.queue.isNotEmpty()) {
        val chapters = player.queue.count { it.chapter != null }
        val videos = player.queue.size - chapters
        listOfNotNull(
            if (videos > 0) plural(R.plurals.ui_queue_videos_count, videos.toLong(), videos) else null,
            if (chapters > 0) "${stringResource(R.string.bar_chapters)} ($chapters)" else null,
            if (chapters > 0) formatDuration(totalSec * 1000L) else runtime,
        ).joinDots()
    } else null

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surfaceContainerLow) {
        Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ui_queue), fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp)
                if (summary != null) {
                    Text(summary, color = c.onSurfaceVariant, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }
            }
            Text(
                stringResource(R.string.ui_clear), color = c.primary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                modifier = Modifier
                    .graphicsLayer { alpha = clearAlpha }
                    .pressable(enabled = leavingRows == null && player.queue.isNotEmpty()) {
                        val visible = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                        leavingRows = player.queue
                        player.clearQueue()
                        scope.launch {
                            val total = SlideAwayMs + SlideAwayStaggerMs * (visible - 1)
                            sweep.snapTo(0f)
                            sweep.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
                            emptied.animateTo(1f, QueueCloseSpec)
                            leavingRows = null
                            sweep.snapTo(0f)
                        }
                    }
                    .padding(8.dp),
            )
        }
        Layout(
            content = {
                LazyColumn(
                    Modifier
                        .fillMaxHeight(0.7f)
                        .queueReorder(reorder, enabled = canReorder, handleZone = QueueRowInset + 4.dp + QueueHandleSize, onFeel = { view.performHapticFeedback(it) }),
                    state = listState,
                ) {
                    itemsIndexed(rows, key = { i, _ -> rowKeys.getOrNull(i)?.first ?: -i - 1 }) { index, video ->
                        val rowKey = rowKeys.getOrNull(index)?.first ?: (-index - 1)
                        val dragging = reorder.key == rowKey
                        val settling = reorder.settlingKey == rowKey
                        val lift by animateFloatAsState(
                            if (dragging) 1f else 0f,
                            if (reduced) snap() else spring(dampingRatio = 0.8f, stiffness = 550f),
                            label = "queueLift",
                        )
                        // Top to bottom, one after another, counted from the first row on screen.
                        val order = (index - listState.firstVisibleItemIndex).coerceAtLeast(0)
                        val liftBg = c.surfaceContainerHighest
                        SlideAway(slide = { Motion.Exit.transform(((sweep.value - SlideAwayStaggerMs * order) / SlideAwayMs).coerceIn(0f, 1f)) }) {
                            Box(
                                Modifier
                                    // The held row floats over the others (drawn where the finger is, not in its
                                    // slot); the rest glide into the slots it leaves.
                                    .then(if (dragging || settling) Modifier.zIndex(2f) else Modifier.animateItem())
                                    .fillMaxWidth()
                                    .padding(horizontal = QueueRowInset, vertical = 1.dp)
                                    .graphicsLayer {
                                        translationY = when {
                                            dragging -> reorder.offset
                                            settling -> reorder.settle.value
                                            else -> 0f
                                        }
                                        val s = 1f + 0.025f * lift
                                        scaleX = s
                                        scaleY = s
                                        shadowElevation = 12.dp.toPx() * lift
                                        shape = RoundedCornerShape(18.dp)
                                        clip = lift > 0.01f
                                        ambientShadowColor = Color.Black
                                        spotShadowColor = Color.Black
                                    }
                                    .drawBehind {
                                        if (lift > 0.01f) drawRoundRect(liftBg, cornerRadius = CornerRadius(18.dp.toPx()), alpha = lift)
                                    },
                            ) {
                                // Swipe left takes it out of the queue (the X does too).
                                SwipeVideo(
                                    video,
                                    inset = VideoRowInset,
                                    corner = VideoRowCorner,
                                    queue = false,
                                    onSwipeLeft = if (leavingRows == null && !dragging) { { remove(rowKey) } } else null,
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (canReorder) {
                                            // Touch and move: the list's [queueReorder] picks the row up from here at once
                                            // (anywhere else on the row, after a hold).
                                            Box(Modifier.padding(start = 4.dp).size(QueueHandleSize), contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.DragHandle,
                                                    contentDescription = stringResource(R.string.ui_reorder_queue),
                                                    tint = if (dragging) c.primary else c.onSurfaceVariant.copy(alpha = 0.65f),
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        } else {
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Box(Modifier.weight(1f)) {
                                            VideoRow(video, longPressMenu = false, onClick = {
                                                val idx = indexOf(rowKey).takeIf { it >= 0 } ?: index
                                                player.playFromQueue(idx)
                                                onDismiss()
                                            }) {
                                                Box(
                                                    Modifier.size(38.dp).pressable { remove(rowKey) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(Icons.Rounded.Close, stringResource(R.string.ui_remove_from_queue), tint = c.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.ui_queue_empty),
                    color = c.onSurfaceVariant, fontSize = 14.sp,
                    modifier = Modifier.graphicsLayer { alpha = emptied.value }.padding(horizontal = 20.dp, vertical = 24.dp),
                )
            },
        ) { measurables, constraints ->
            val list = measurables[0].measure(constraints)
            val empty = measurables[1].measure(constraints.copy(minHeight = 0))
            val t = emptied.value
            val height = (list.height + (empty.height - list.height) * t).roundToInt()
            layout(constraints.maxWidth, height.coerceAtLeast(0)) {
                if (t < 1f) list.placeRelative(0, 0)
                empty.placeRelative(0, 0)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun formatCompactDuration(parts: CompactDuration): String = when {
    parts.underOneMinute -> stringResource(R.string.ui_duration_under_min)
    parts.hours > 0 && parts.minutes > 0 -> stringResource(R.string.ui_duration_hr_min, parts.hours, parts.minutes)
    parts.hours > 0 -> stringResource(R.string.ui_duration_hr, parts.hours)
    else -> stringResource(R.string.ui_duration_min, parts.minutes)
}

/** The queue's rows sit this far in from the sheet's edges. */
private val QueueRowInset = 12.dp
/** A row's drag handle (its touch target; the glyph is 22 dp). */
private val QueueHandleSize = 40.dp
/** A held row this close to the list's top or bottom edge scrolls the list, up to [QueueEdgeSpeed] a frame. */
private val QueueEdgeZone = 56.dp
private val QueueEdgeSpeed = 14.dp

/**
 * Moving a row of the queue (Derek, 2026-11-19: "drag to rearrange isn't working"). The gesture is read on the LIST,
 * never inside a row: a row changes slots as it's dragged, and a detector inside it saw its own node jump under the
 * finger. The held row is drawn at [offset] from its slot, which keeps it under the finger whatever slot it's in.
 */
@androidx.compose.runtime.Stable
internal class QueueReorder(private val list: androidx.compose.foundation.lazy.LazyListState) {
    /** The row being moved. */
    var key by mutableStateOf<Any?>(null)
        private set
    /** Moves queue entry [from] to [to] (the list's items are the queue, in order). Set by the sheet. */
    var move: (from: Int, to: Int) -> Unit = { _, _ -> }
    /** Where the row was when it was picked up, and how far the finger has gone since. */
    private var startTop = 0
    private var travel by mutableFloatStateOf(0f)
    /** The slot the row was just moved to: no further move until the list has laid it out there. */
    private var pendingIndex: Int? = null
    /** The row let go of, gliding from where it was dropped into its slot ([settle]). */
    var settlingKey by mutableStateOf<Any?>(null)
        private set
    val settle = Animatable(0f)

    private fun held() = key?.let { k -> list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k } }

    /** How far the held row is drawn from its slot. */
    val offset: Float get() = held()?.let { startTop + travel - it.offset } ?: 0f

    /** Picks up the row at [y] (px from the list's top); false when there's none there. */
    fun pickUp(y: Float): Boolean {
        val row = list.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size } ?: return false
        key = row.key
        startTop = row.offset
        travel = 0f
        pendingIndex = null
        return true
    }

    /** The finger moved [dy]; true when the row changed places (a tick). */
    fun dragBy(dy: Float): Boolean {
        travel += dy
        return reslot()
    }

    /** Moves the held row into the slot its middle is over; true when it moved. */
    fun reslot(): Boolean {
        val row = held() ?: return false
        pendingIndex?.let { if (row.index != it) return false else pendingIndex = null }
        val middle = row.offset + offset + row.size / 2f
        val target = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key != key && middle >= it.offset && middle < it.offset + it.size }
            ?: return false
        // The list keeps its place by its first visible row's key: moving that row would scroll the list along
        // with it (the row jumped away from the finger). Pin the place by index instead.
        if (row.index == list.firstVisibleItemIndex || target.index == list.firstVisibleItemIndex) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
        move(row.index, target.index)
        pendingIndex = target.index
        return true
    }

    /** Px a frame to scroll the list while the held row is pushed against its top or bottom edge (the way it's going). */
    fun edgeScroll(zone: Float, maxSpeed: Float): Float {
        val row = held() ?: return 0f
        val top = row.offset + offset
        val bottom = top + row.size
        val info = list.layoutInfo
        return when {
            travel > 0f && bottom > info.viewportEndOffset - zone ->
                maxSpeed * ((bottom - (info.viewportEndOffset - zone)) / zone).coerceIn(0f, 1f)
            travel < 0f && top < info.viewportStartOffset + zone ->
                -maxSpeed * (((info.viewportStartOffset + zone) - top) / zone).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    /** Lets go: the row glides from where it is into its slot. */
    suspend fun drop(reduced: Boolean) {
        val k = key ?: return
        val from = offset
        key = null
        travel = 0f
        pendingIndex = null
        settlingKey = k
        settle.snapTo(from)
        if (!reduced) settle.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f))
        if (settlingKey == k) settlingKey = null
    }
}

/**
 * The queue list's reorder gesture: touching a row's handle (the first [handleZone] from the list's left edge)
 * picks it up at once, holding anywhere else on a row picks it up after the long-press timeout. Once held, every
 * move is taken on the Initial pass, before the list's scroll, the row's swipe or its click can see it.
 */
internal fun Modifier.queueReorder(reorder: QueueReorder, enabled: Boolean, handleZone: Dp, onFeel: (Int) -> Unit): Modifier =
    if (!enabled) this else composed {
        val scope = rememberCoroutineScope()
        val reduced = rememberReducedMotion()
        val feel by androidx.compose.runtime.rememberUpdatedState(onFeel)
        pointerInput(reorder, reduced) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val picked = if (down.position.x <= handleZone.toPx()) {
                    reorder.pickUp(down.position.y)
                } else {
                    val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    reorder.pickUp(held.position.y)
                }
                if (!picked) return@awaitEachGesture
                feel(HapticFeedbackConstants.LONG_PRESS)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val dy = change.positionChangeIgnoreConsumed().y
                        // Taken whole, the lift too: the row's click never fires when it's let go.
                        change.consume()
                        if (!change.pressed) break
                        if (dy != 0f && reorder.dragBy(dy)) feel(HapticFeedbackConstants.CLOCK_TICK)
                    }
                } finally {
                    scope.launch { reorder.drop(reduced) }
                }
            }
        }
    }

private const val SlideAwayMs = 300
private const val SlideAwayStaggerMs = 40
private val QueueCloseSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.0005f)

/**
 * Clearing the queue: [content] slides right by [slide] (0..1, fully past the edge at 1)
 * and keeps [size] of its height, so the space it leaves can close smoothly. Both are read
 * per frame in layout only.
 */
@Composable
private fun SlideAway(slide: () -> Float, size: () -> Float = { 1f }, content: @Composable () -> Unit) {
    Layout(content) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints)
        layout(placeable.width, (placeable.height * size()).roundToInt()) {
            // Past the right edge entirely, padding and shadow included.
            placeable.placeRelativeWithLayer(0, 0) { translationX = slide() * (placeable.width + 24.dp.toPx()) }
        }
    }
}

/** Reuse the player's loaded chapters first. Only ask for the watch page on an explicit request. */
@Composable
private fun rememberCardChapters(video: VideoItem, player: PlayerState): List<Chapter>? {
    val loaded = player.details?.takeIf { it.item.id == video.id }?.chapters.orEmpty()
    var chapters by remember(video.id) { mutableStateOf<List<Chapter>?>(null) }
    LaunchedEffect(video.id, loaded) {
        if (loaded.isNotEmpty()) return@LaunchedEffect
        chapters = try {
            Downloads.details(video.id)?.chapters?.takeIf { it.isNotEmpty() } ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                CommentFeed.parseChapters(InnerTube.postAny("next", org.json.JSONObject().put("videoId", video.id)))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    return loaded.takeIf { it.isNotEmpty() } ?: chapters
}

@Composable
private fun ChapterPicker(video: VideoItem, player: PlayerState, dismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val chapters = rememberCardChapters(video, player)
    val duration = if (player.current?.id == video.id && player.durationMs > 0) player.durationMs else video.durationSec * 1000
    Text(stringResource(R.string.chapter_queue), fontFamily = RoundedHeavy, fontSize = 21.sp,
        fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
    if (chapters == null) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (chapters.isEmpty()) {
        Text(stringResource(R.string.chapter_none), modifier = Modifier.padding(20.dp), color = c.onSurfaceVariant)
        OptionRow(Icons.Rounded.PlayArrow, stringResource(R.string.video_play)) { dismiss(); player.open(video) }
        return
    }
    LazyColumn(Modifier.padding(horizontal = 14.dp).fillMaxHeight(0.55f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(chapters) { i, chapter ->
            val title = chapter.title.ifBlank { str(R.string.bar_chapter_untitled, i + 1) }
            val part = chapterRange(chapters, i, duration, title)
            val queued = player.queue.any { it.id == video.id && it.chapter?.startMs == chapter.startMs }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(if (queued) c.primaryContainer else c.surfaceContainer)
                    .pressable { dismiss(); player.open(video, startAtMs = chapter.startMs) }
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(formatDuration(chapter.startMs), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.onSurfaceVariant)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (part != null) Text(formatDuration(part.durationMs), color = c.onSurfaceVariant, fontSize = 12.sp)
                }
                if (part != null) Box(
                    Modifier.size(46.dp).clip(CircleShape).background(if (queued) c.primary else c.surface)
                        .pressable { player.toggleQueuedChapter(video, part); if (player.current?.id == video.id && player.loading) dismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (queued) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistPlay,
                        if (queued) stringResource(R.string.ui_remove_from_queue) else stringResource(R.string.chapter_add, title),
                        tint = if (queued) c.onPrimary else c.onSurface)
                }
            }
        }
    }
    OptionRow(Icons.Rounded.PlaylistPlay, stringResource(R.string.ui_queue)) { dismiss(); player.sheet = PlayerSheet.Queue }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ResumeOptions(video: VideoItem, player: PlayerState, onDismiss: () -> Unit) {
    val ms = remember(video.id) { ResumeStore.startPosition(video) }
    fun start(at: Long) { onDismiss(); player.open(video, startAtMs = at) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val chapter = rememberCardChapters(video, player)?.lastOrNull { it.startMs <= ms }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(video.thumbnail, Modifier.width(102.dp).aspectRatio(16f / 9f), radius = 16)
                Text(video.title, Modifier.weight(1f).padding(start = 12.dp), maxLines = 2,
                    overflow = TextOverflow.Ellipsis, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            OptionRow(Icons.Rounded.PlayArrow, stringResource(R.string.chapter_resume, formatDuration(ms))) { start(ms) }
            OptionRow(Icons.Rounded.Replay10, stringResource(R.string.chapter_rewind)) { start((ms - 10_000).coerceAtLeast(0)) }
            if (chapter != null && chapter.startMs > 0) OptionRow(Icons.Rounded.SkipPrevious, stringResource(R.string.chapter_restart)) { start(chapter.startMs) }
            OptionRow(Icons.Rounded.Replay, stringResource(R.string.chapter_from_start)) { start(0) }
        }
    }
}
