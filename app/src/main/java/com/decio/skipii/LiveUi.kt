package com.decio.skipii

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/** The red LIVE badge on a live stream's thumbnail (replaces the duration). */
@Composable
fun LiveBadge(modifier: Modifier = Modifier, small: Boolean = false) {
    Row(
        modifier
            .clip(RoundedCornerShape(if (small) 6.dp else 8.dp))
            .background(LiveRed)
            .padding(start = if (small) 5.dp else 7.dp, end = if (small) 6.dp else 8.dp, top = if (small) 2.dp else 3.dp, bottom = if (small) 2.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (small) 5.dp else 6.dp).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(if (small) 4.dp else 5.dp))
        Text(stringResource(R.string.live_badge), color = Color.White, fontSize = if (small) 10.sp else 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp, maxLines = 1)
    }
}

/** A scheduled stream's badge: a clock and when it starts ("Tomorrow 9:00 AM"), or "Upcoming". */
@Composable
fun UpcomingBadge(startsAt: Long, modifier: Modifier = Modifier, small: Boolean = false) {
    Row(
        modifier
            .clip(RoundedCornerShape(if (small) 6.dp else 8.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(start = if (small) 4.dp else 6.dp, end = if (small) 6.dp else 8.dp, top = if (small) 2.dp else 3.dp, bottom = if (small) 2.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Schedule, null, tint = Color.White, modifier = Modifier.size(if (small) 11.dp else 13.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            if (startsAt > 0) startsAtLabel(startsAt) else stringResource(R.string.live_upcoming),
            color = Color.White, fontSize = if (small) 10.sp else 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
        )
    }
}

/** What a card shows over its thumbnail's corner: the duration, LIVE, or when a scheduled stream starts. */
@Composable
fun VideoCornerBadge(video: VideoItem, modifier: Modifier = Modifier, small: Boolean = false) {
    when {
        video.live -> LiveBadge(modifier, small)
        video.upcoming -> UpcomingBadge(video.startsAt, modifier, small)
        else -> DurationPill(video.durationSec, modifier, small)
    }
}

/** "1.4K watching" / "11 waiting" / "12K views", the count a card shows. */
fun countLine(video: VideoItem): String? = when {
    video.views < 0 -> null
    video.live -> watchingLine(video.views)
    video.upcoming -> waitingLine(video.views)
    else -> viewsLine(video.views)
}

/**
 * Setting a reminder needs notifications (Android 13+ asks once; turned off in Settings, Settings opens), as the
 * bell does. Removing one always goes straight through. [onMessage] says what happened.
 */
@Composable
fun rememberReminderToggle(onMessage: (String) -> Unit): (VideoItem, Long) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf<Pair<VideoItem, Long>?>(null) }
    fun toggle(video: VideoItem, startsAt: Long) {
        onMessage(str(if (LiveReminders.toggle(context, video, startsAt)) R.string.live_notify_added else R.string.live_notify_removed))
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val (video, at) = waiting ?: return@rememberLauncherForActivityResult
        waiting = null
        if (granted && LiveReminders.canNotify(context)) toggle(video, at) else onMessage(str(R.string.live_notify_allow))
    }
    return { video, startsAt ->
        when {
            LiveReminders.isSet(video.id) || LiveReminders.canNotify(context) -> toggle(video, startsAt)
            Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED -> {
                waiting = video to startsAt
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> {
                onMessage(str(R.string.live_notify_allow))
                NewVideos.openSettings(context)
            }
        }
    }
}

/** The card's Notify me pill (screen 1): primary container, full primary once set. */
@Composable
fun NotifyMePill(video: VideoItem, onMessage: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val toggle = rememberReminderToggle(onMessage)
    val on = LiveReminders.isSet(video.id)
    val bg by animateColorAsState(if (on) c.primary else c.primaryContainer, tween(220), label = "notifyBg")
    val ink = if (on) c.onPrimary else c.onPrimaryContainer
    Row(
        modifier
            .pressable(pressedScale = 0.94f) { toggle(video, video.startsAt) }
            .clip(CircleShape)
            .background(bg)
            .padding(start = 9.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlourishIcon(if (on) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone, null, active = on, kind = Flourish.Ring, tint = ink, size = 17.dp)
        Spacer(Modifier.width(4.dp))
        Text(stringResource(if (on) R.string.live_notify_set else R.string.live_notify_me), color = ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

/** The scheduled stream page's big button (screen 6) and the line under it. */
@Composable
fun NotifyMeButton(video: VideoItem, startsAt: Long, onMessage: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val toggle = rememberReminderToggle(onMessage)
    val on = LiveReminders.isSet(video.id)
    val bg by animateColorAsState(if (on) c.primaryContainer else c.primary, tween(220), label = "notifyButton")
    val ink = if (on) c.onPrimaryContainer else c.onPrimary
    Column(Modifier.padding(top = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .pressable(pressedScale = 0.97f) { toggle(video, startsAt) }
                .clip(CircleShape)
                .background(bg),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlourishIcon(if (on) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone, null, active = on, kind = Flourish.Ring, tint = ink, size = 21.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (on) R.string.live_notify_set else R.string.live_notify_me_long), color = ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(
            if (startsAt > 0) stringResource(R.string.live_notify_note, startsAtLabel(startsAt)) else stringResource(R.string.live_notify_note_unknown),
            color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

/** Over the video while a scheduled stream waits (screen 6): its thumbnail, darkened, and the countdown, ticking. */
@Composable
fun UpcomingStage(state: PlayerState, modifier: Modifier = Modifier) {
    val upcoming = state.upcoming ?: return
    val item = state.current ?: return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(upcoming.startsAt) { while (true) { now = System.currentTimeMillis(); delay(1_000L - now % 1_000L) } }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        Thumbnail(item.thumbnail, Modifier.fillMaxSize(), radius = 0)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.52f)))
        val left = countdownText(upcoming.startsAt, now)
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            if (left != null) {
                Text(stringResource(R.string.live_starts_in).uppercase(AppLanguage.locale), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(3.dp))
                Text(left, color = Color.White, fontFamily = RoundedHeavy, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
            } else {
                Text(stringResource(R.string.live_starting_soon), color = Color.White, fontFamily = RoundedHeavy, fontSize = 24.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

/**
 * "2:14 behind · Go live" (screen 3): where the chapter ticker sits over the player's bar, or [onVideo] at the
 * video's top left (screen 4, while a panel covers the bar). Tap = back to the live edge, playing.
 */
@Composable
fun GoLivePill(state: PlayerState, modifier: Modifier = Modifier, onVideo: Boolean = false, enabled: Boolean = true) {
    val c = MaterialTheme.colorScheme
    val bg = if (onVideo) Color.Black.copy(alpha = 0.66f) else c.surfaceContainerHighest
    val ink = if (onVideo) Color.White else c.onSurfaceVariant
    Row(
        modifier
            .pressable(enabled = enabled, pressedScale = 0.95f) { state.goLive() }
            .clip(CircleShape)
            .background(bg)
            .padding(start = 12.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.live_behind, formatDuration(state.liveBehindMs)), color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(7.dp))
        Row(
            Modifier.clip(CircleShape).background(if (onVideo) LiveRed else c.primary).padding(start = 7.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SkipNext, null, tint = if (onVideo) Color.White else c.onPrimary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(3.dp))
            Text(stringResource(R.string.live_go_live), color = if (onVideo) Color.White else c.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

/** The overlay's LIVE chip (fullscreen, controls on the video): red at the live edge, grey behind; tap = go live. */
@Composable
fun LiveChip(state: PlayerState, modifier: Modifier = Modifier, enabled: Boolean = true, onTap: () -> Unit = {}) {
    val at = state.atLiveEdge
    val bg by animateColorAsState(if (at) LiveRed else Color(0xEB303030), tween(200), label = "liveChip")
    Row(
        modifier
            .pressable(enabled = enabled && !at, pressedScale = 0.94f) { onTap(); state.goLive() }
            .clip(CircleShape)
            .background(bg)
            .padding(start = 9.dp, end = 11.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (at) Color.White else Color(0xFF9A9A9A)))
        Spacer(Modifier.width(5.dp))
        Text(stringResource(R.string.live_badge), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.4.sp)
    }
}

/** Where a card's short message goes (the player's message line; MainActivity provides it). */
val LocalMessage = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Unit> { {} }
