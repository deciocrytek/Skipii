package com.decio.skipii

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlin.math.roundToInt

// ── Faces ─────────────────────────────────────────────────────────────────────

/** The guest's face: a hat and glasses (drawn here; Material has no incognito glyph). */
val GuestGlyph: ImageVector by lazy {
    ImageVector.Builder(name = "Guest", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(pathData = addPathNodes("M3 11h18v1.6H3zM6.6 10l1.7-5.3a1 1 0 0 1 1.3-.6L12 5l2.4-.9a1 1 0 0 1 1.3.6l1.7 5.3z"), fill = SolidColor(Color.Black))
        .addPath(
            pathData = addPathNodes(
                "M7.5 13.2a3.1 3.1 0 1 0 0 6.2 3.1 3.1 0 0 0 0-6.2zm0 1.6a1.5 1.5 0 1 1 0 3 1.5 1.5 0 0 1 0-3z" +
                    "M16.5 13.2a3.1 3.1 0 1 0 0 6.2 3.1 3.1 0 0 0 0-6.2zm0 1.6a1.5 1.5 0 1 1 0 3 1.5 1.5 0 0 1 0-3z",
            ),
            pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black),
        )
        .addPath(pathData = addPathNodes("M10.4 15.7h3.2v1.3h-3.2z"), fill = SolidColor(Color.Black))
        .build()
}

/**
 * A person's face: their Google picture, else their initial on their colour; the guest's glyph on the
 * inverse tone. The active person's picture comes straight from the account (fresh after a sign-in).
 */
@Composable
fun PersonAvatar(person: Person, size: Int, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val photo = if (person.id == People.activeId) Account.profile?.avatar ?: person.photo else person.photo
    if (person.guest) {
        Box(modifier.size(size.dp).clip(CircleShape).background(c.inverseSurface), contentAlignment = Alignment.Center) {
            Icon(GuestGlyph, null, tint = c.inverseOnSurface, modifier = Modifier.size((size * 0.58f).dp))
        }
        return
    }
    val (from, to) = PersonColors[person.color.coerceIn(0, PersonColors.lastIndex)]
    Box(
        modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(listOf(from, to))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            person.displayName.trim().take(1).uppercase(),
            color = Color.White, fontWeight = FontWeight.Black, fontSize = (size * 0.4f).sp,
        )
        if (photo != null) AsyncImage(model = photo, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(size.dp))
    }
}

/** A round add tile, the same size as a face. */
@Composable
private fun AddFace(size: Int) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(size.dp).clip(CircleShape).background(c.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Add, null, tint = c.onSurface, modifier = Modifier.size((size * 0.44f).dp))
    }
}

// ── Switching ─────────────────────────────────────────────────────────────────

/**
 * Everything around a switch, drawn over the whole window (outside the per-person state MainActivity keys on
 * [People.generation], so it lives through the switch it starts). Skipii always opens as whoever used it last
 * (Derek: no "Who's watching?" on opening); people switch by holding the header picture.
 */
object PeopleUi {
    /** The person a switch is under way to (the page fades under the cover meanwhile). */
    var switchingTo by mutableStateOf<String?>(null)
    /** The YouTube channel the active person is moving to (same cover as a switch; [Account.useChannel]). */
    var channelTo by mutableStateOf<YouTubeChannel?>(null)
    /** The add-a-person sheet is up. */
    var adding by mutableStateOf(false)
    /** The person whose sheet is open in Settings › People (null: none). */
    var managing by mutableStateOf<String?>(null)
    /** Settings › People was asked for (the picker's Manage). The window opens it and clears this. */
    var openPeople by mutableStateOf(false)
    /** Settings was asked for (the picker's Settings). */
    var openSettings by mutableStateOf(false)
    /** After switching to someone just added with Google: the window opens Google's sign-in page. */
    var signInNext by mutableStateOf(false)
    /** A message for the window to show (e.g. a lock that wasn't passed). */
    var message by mutableStateOf<String?>(null)

    /** Switches to [person], asking for the phone's lock first if they locked their profile. */
    fun request(activity: Activity, person: Person, onFail: () -> Unit = {}) {
        if (person.id == People.activeId) return
        val go = { switchingTo = person.id }
        if (person.locked) PersonLock.ask(activity, str(R.string.people_lock_prompt, person.displayName), onFail, go) else go()
    }
}

/** The hold card's state: where the avatar was, the faces' spots, which one a finger is over. */
object PeoplePicker {
    var open by mutableStateOf(false)
        private set
    var anchor by mutableStateOf(Rect.Zero)
        private set
    /** Opened by a hold whose finger is still down: lifting over a face picks it. */
    var holding by mutableStateOf(false)
    var hover by mutableStateOf<String?>(null)
    internal val faces = mutableStateMapOf<String, Rect>()

    /** Where the header picture is now (the hold tip points at it); null while no header shows one. */
    var avatar by mutableStateOf<Rect?>(null)
    internal var avatarOwner: Any? = null

    fun show(at: Rect) { anchor = at; hover = null; open = true; People.holdTipSeen() }
    fun close() { open = false; holding = false; hover = null }

    fun hoverAt(root: Offset) {
        hover = faces.entries.firstOrNull { it.value.inflate(10f).contains(root) }?.key
    }
}

private const val AddKey = "+add"

/**
 * The header avatar's hold (docs/design/accounts-claude.html, A2): a hold drops the picker card out of the
 * avatar; slide onto a face and let go to switch in one move, or let go anywhere and tap. A tap still opens
 * Settings ([onClick], as before). Not on a TV (no hold on a remote: Settings › People switches there).
 */
@Composable
fun Modifier.personHold(onClick: () -> Unit): Modifier {
    val tv = LocalWindowLayout.current.tv
    val haptics = LocalHapticFeedback.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val label = stringResource(R.string.people_switch_person)
    val owner = remember { Any() }
    androidx.compose.runtime.DisposableEffect(owner) {
        onDispose { if (PeoplePicker.avatarOwner === owner) { PeoplePicker.avatarOwner = null; PeoplePicker.avatar = null } }
    }
    return this
        .onGloballyPositioned {
            coords = it; bounds = it.boundsInRoot()
            PeoplePicker.avatarOwner = owner
            PeoplePicker.avatar = bounds
        }
        .semantics { contentDescription = label }
        .then(
            if (tv) Modifier else Modifier.pointerInput(Unit) {
                // Watches the hold's finger after the long press (pressable takes the press itself).
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (PeoplePicker.holding) {
                            coords?.takeIf { it.isAttached }?.let { PeoplePicker.hoverAt(it.localToRoot(change.position)) }
                        }
                        if (!change.pressed) break
                    }
                    if (PeoplePicker.holding) {
                        PeoplePicker.holding = false
                        val pick = PeoplePicker.hover
                        PeoplePicker.hover = null
                        if (pick != null) PeoplePicker.pick(pick)
                    }
                }
            },
        )
        .pressable(
            onLongClick = if (tv) null else {
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    PeoplePicker.show(bounds)
                    PeoplePicker.holding = true
                }
            },
            onClick = onClick,
        )
}

/** What lifting over (or tapping) a face in the card does. */
private var pickHandler: (String) -> Unit = {}
fun PeoplePicker.pick(key: String) = pickHandler(key)

/**
 * Everything that sits over the window for people: the hold card, the add sheet, the cover a switch (or a change of
 * YouTube channel) fades under and the "Now watching as …" note. Placed by MainActivity above the keyed app.
 */
@Composable
fun PeopleLayer(activity: Activity) {
    val c = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    pickHandler = { key ->
        PeoplePicker.close()
        when (key) {
            AddKey -> PeopleUi.adding = true
            else -> People.person(key)?.let { PeopleUi.request(activity, it) }
        }
    }

    // The switch: fade a cover in, switch under it, fade it out on the new person's window.
    val cover = remember { Animatable(0f) }
    LaunchedEffect(PeopleUi.switchingTo) {
        val id = PeopleUi.switchingTo ?: return@LaunchedEffect
        if (!reduced) cover.animateTo(1f, tween(160)) else cover.snapTo(1f)
        People.switchTo(id)
        try {
            // Two frames for the new window to lay out under the cover.
            withFrameNanos { }
            withFrameNanos { }
            if (!reduced) cover.animateTo(0f, tween(320)) else cover.snapTo(0f)
        } finally {
            // Cleared last: clearing the key restarts this effect, which would cancel the fade out.
            cover.snapTo(0f)
            PeopleUi.switchingTo = null
        }
    }

    // A new YouTube channel for the same person: the window starts over under the same cover.
    LaunchedEffect(PeopleUi.channelTo) {
        val channel = PeopleUi.channelTo ?: return@LaunchedEffect
        if (!reduced) cover.animateTo(1f, tween(160)) else cover.snapTo(1f)
        Account.useChannel(activity, channel)
        People.reopen()
        People.justSwitched = People.active
        try {
            withFrameNanos { }
            withFrameNanos { }
            if (!reduced) cover.animateTo(0f, tween(320)) else cover.snapTo(0f)
        } finally {
            cover.snapTo(0f)
            PeopleUi.channelTo = null
        }
    }

    if (PeoplePicker.open) PickerCard(activity)
    if (PeopleUi.adding) AddPersonSheet(activity, onDismiss = { PeopleUi.adding = false })
    if (cover.value > 0f) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = cover.value }
                .background(c.surface)
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } },
        )
    }
    SwitchedNote()
}

@Composable
private fun SwitchedNote() {
    val c = MaterialTheme.colorScheme
    val who = People.justSwitched ?: return
    val shown = remember(who) { Animatable(0f) }
    LaunchedEffect(who) {
        shown.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f))
        kotlinx.coroutines.delay(2_200)
        shown.animateTo(0f, tween(220))
        if (People.justSwitched == who) People.justSwitched = null
    }
    // Above the tab bar and a mini-player (A3), clear of the page's header and the guest strip.
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 168.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier
                .graphicsLayer {
                    alpha = shown.value.coerceIn(0f, 1f)
                    translationY = (1f - shown.value) * 24.dp.toPx()
                }
                .clip(CircleShape)
                .background(c.inverseSurface)
                .padding(start = 5.dp, end = 18.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PersonAvatar(who, 30)
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(if (who.guest) R.string.people_now_guest else R.string.people_now_watching, who.displayName),
                color = c.inverseOnSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            )
        }
    }
}

/** The card the hold drops out of the avatar: everyone, Guest, Add; then Settings and Manage. */
@Composable
private fun PickerCard(activity: Activity) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val reduced = rememberReducedMotion()
    BackHandler { PeoplePicker.close() }
    val grow = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 520f)) }
    val anchor = PeoplePicker.anchor
    val everyone = People.list + People.guest
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = grow.value.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.38f))
            // A layer behind the card: a tap anywhere else closes it (the card swallows its own touches).
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); PeoplePicker.close() } },
    )
    val screenWidth = with(density) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val cardWidth = with(density) { (everyone.size + 1).coerceAtMost(4).let { 22 + it * 64 + (it - 1) * 4 }.dp.toPx() }
    val right = anchor.right.coerceAtMost(screenWidth - with(density) { 10.dp.toPx() })
    val x = (right - cardWidth).coerceAtLeast(with(density) { 10.dp.toPx() })
    val y = anchor.bottom + with(density) { 10.dp.toPx() }
    Column(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .graphicsLayer {
                val s = 0.6f + 0.4f * grow.value
                scaleX = s; scaleY = s
                alpha = grow.value.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(1f, 0f)
                shadowElevation = 16.dp.toPx()
                shape = RoundedCornerShape(28.dp)
                clip = true
            }
            .background(c.surfaceContainerLow)
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
            .padding(start = 11.dp, end = 11.dp, top = 14.dp, bottom = 11.dp)
            .width(with(density) { cardWidth.toDp() } - 22.dp),
    ) {
        Text(
            stringResource(R.string.people_switch_to).uppercase(), color = c.onSurfaceVariant,
            fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
        )
        val faces = everyone.map { it.id to it } + (AddKey to null)
        faces.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                row.forEach { (key, person) -> PickerFace(key, person) }
            }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PickerButton(Icons.Rounded.Settings, stringResource(R.string.settings_title), Modifier.weight(1f)) {
                PeoplePicker.close(); PeopleUi.openSettings = true
            }
            PickerButton(Icons.Rounded.ManageAccounts, stringResource(R.string.people_manage), Modifier.weight(1f)) {
                PeoplePicker.close(); PeopleUi.openPeople = true
            }
        }
    }
}

@Composable
private fun PickerFace(key: String, person: Person?) {
    val c = MaterialTheme.colorScheme
    val hovered = PeoplePicker.hover == key
    val current = person?.id == People.activeId
    val lift by animateFloatAsState(if (hovered) 1.12f else 1f, spring(dampingRatio = 0.55f, stiffness = 700f), label = "faceLift")
    Column(
        Modifier
            .width(64.dp)
            .onGloballyPositioned { PeoplePicker.faces[key] = it.boundsInRoot() }
            .pressable { PeoplePicker.pick(key) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .scale(lift)
                .size(56.dp)
                .clip(CircleShape)
                .background(if (current || hovered) c.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(c.surfaceContainerLow), contentAlignment = Alignment.Center) {
                if (person != null) PersonAvatar(person, 46) else AddFace(46)
            }
            if (person?.locked == true) LockBadge(Modifier.align(Alignment.BottomEnd))
        }
        Spacer(Modifier.height(5.dp))
        Text(
            person?.displayName ?: stringResource(R.string.people_add),
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (hovered) c.primary else c.onSurface,
        )
    }
}

@Composable
private fun LockBadge(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Box(modifier.size(18.dp).clip(CircleShape).background(c.surfaceContainerLow), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Lock, null, tint = c.onSurfaceVariant, modifier = Modifier.size(12.dp))
    }
}

@Composable
private fun PickerButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.pressable(onClick = onClick).height(38.dp).clip(CircleShape).background(c.surfaceContainerHighest).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ── Adding someone ────────────────────────────────────────────────────────────

private sealed interface AddStep {
    data object Choose : AddStep
    data object NoAccount : AddStep
    /** Another channel of [fromId]'s Google account. */
    data class Channels(val fromId: String) : AddStep
}

/**
 * Adding someone: Google's own sign-in page (named and pictured by their channel from then on; a Google account
 * with several YouTube channels asks which), another channel of a Google account already on the phone (no second
 * sign-in), or no account at all — only then a name and a colour (Derek: only a person without Google is named by
 * hand). The new person is switched to straight away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPersonSheet(activity: Activity, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var step by remember { mutableStateOf<AddStep>(AddStep.Choose) }
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(People.freeColor()) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(enabled = step != AddStep.Choose) { step = AddStep.Choose }
    // One "another channel" button per Google account on the phone (people on the same account are one).
    val googles = People.list.filter { it.google }.distinctBy { it.googleAccount ?: it.id }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (val now = step) {
                AddStep.Choose -> {
                    Text(stringResource(R.string.people_add_person), fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                    Spacer(Modifier.height(20.dp))
                    BigButton(stringResource(R.string.ui_sign_in_with_google), primary = true) {
                        val person = People.add(null, People.freeColor())
                        onDismiss()
                        PeopleUi.signInNext = true
                        PeopleUi.request(activity, person)
                    }
                    Text(
                        stringResource(R.string.people_add_google_line), color = c.onSurfaceVariant, fontSize = 12.5.sp, lineHeight = 17.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp, start = 8.dp, end = 8.dp),
                    )
                    googles.forEach { from ->
                        BigButton(stringResource(R.string.people_add_channel, from.googleAccount ?: from.displayName), primary = false) {
                            step = AddStep.Channels(from.id)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    BigButton(stringResource(R.string.people_continue_without), primary = false) { step = AddStep.NoAccount }
                    Text(
                        stringResource(R.string.people_add_without_line), color = c.onSurfaceVariant, fontSize = 12.5.sp, lineHeight = 17.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp),
                    )
                }
                AddStep.NoAccount -> {
                    Text(stringResource(R.string.people_continue_without), fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(18.dp))
                    PersonAvatar(Person(id = "new", name = name.ifBlank { "?" }, color = color), 84)
                    Spacer(Modifier.height(18.dp))
                    FieldLabel(stringResource(R.string.people_name))
                    NameField(name, { name = it }, onDone = { focus.clearFocus(force = true); keyboard?.hide() })
                    Spacer(Modifier.height(14.dp))
                    FieldLabel(stringResource(R.string.people_colour))
                    ColorRow(color) { color = it }
                    Spacer(Modifier.height(24.dp))
                    val ready = name.isNotBlank()
                    BigButton(stringResource(R.string.people_add), primary = true, modifier = Modifier.graphicsLayer { alpha = if (ready) 1f else 0.45f }) {
                        if (!ready) return@BigButton
                        val person = People.add(name, color)
                        onDismiss()
                        PeopleUi.request(activity, person)
                    }
                }
                is AddStep.Channels -> {
                    Text(stringResource(R.string.people_channel_title), fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                    Spacer(Modifier.height(14.dp))
                    ChannelChooser(
                        fromId = now.fromId,
                        current = null,
                        onPick = { channel ->
                            val person = People.addChannel(now.fromId, channel)
                            onDismiss()
                            PeopleUi.request(activity, person)
                        },
                    )
                }
            }
        }
    }
}

/**
 * The YouTube channels of person [fromId]'s Google account, fetched with their session: a row per channel (picture,
 * name, handle). The one [current] acts as carries the check; channels someone else on the phone already is are
 * shown dimmed with their name and can't be picked again.
 */
@Composable
internal fun ChannelChooser(fromId: String, current: YouTubeChannel?, onPick: (YouTubeChannel) -> Unit, preloaded: List<YouTubeChannel>? = null) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    var channels by remember(fromId) { mutableStateOf(preloaded) }
    var failed by remember(fromId) { mutableStateOf(false) }
    var attempt by remember(fromId) { mutableStateOf(0) }
    LaunchedEffect(fromId, attempt) {
        if (channels != null) return@LaunchedEffect
        failed = false
        runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { InnerTube.accountChannels(Account.jarOf(context, fromId)) }
        }.onSuccess { channels = it }
            .onFailure { AppLog.w("Skipii", "people: channels failed: ${it.message}"); failed = true }
    }
    val list = channels
    when {
        failed -> {
            Text(stringResource(R.string.people_channel_error), color = c.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            PillButton(stringResource(R.string.ui_try_again), { attempt++ })
        }
        list == null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
        }
        else -> {
            if (list.size < 2) {
                Text(
                    stringResource(R.string.people_channel_only_one), color = c.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                list.forEachIndexed { i, channel ->
                    val mine = current?.sameAs(channel) ?: false
                    // Choosing for the active person: they don't count. Adding someone: everyone does.
                    val other = People.usingChannel(channel, channel.googleAccount, except = if (current != null) People.activeId else null)
                    val shape = RoundedCornerShape(
                        topStart = if (i == 0) 21.dp else 7.dp, topEnd = if (i == 0) 21.dp else 7.dp,
                        bottomStart = if (i == list.lastIndex) 21.dp else 7.dp, bottomEnd = if (i == list.lastIndex) 21.dp else 7.dp,
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = if (other != null && !mine) 0.5f else 1f }
                            .pressable(enabled = other == null || mine, pressedScale = 0.98f) { if (!mine) onPick(channel) }
                            .clip(shape)
                            .background(if (mine) c.primaryContainer else c.surfaceContainer)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelAvatar(channel.photo, channel.name, size = 42)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val line = when {
                                other != null && !mine -> stringResource(R.string.people_channel_here, other.displayName)
                                else -> channel.handle
                            }
                            if (line != null) Text(line, color = c.onSurfaceVariant, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (mine) { Spacer(Modifier.width(10.dp)); CurrentCheck() }
                    }
                }
            }
        }
    }
}

/**
 * The active person's YouTube channel (Settings › People): every channel their Google account has; picking one
 * moves them to it ([PeopleUi.channelTo]: the window starts over as that channel).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelSheet(onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val profile = Account.profile ?: run { onDismiss(); return }
    val current = YouTubeChannel(profile.name, profile.handle, profile.avatar, Account.jar.pageId, Account.jar.authUser)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.people_channel_title), fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(
                stringResource(R.string.people_channel_line), color = c.onSurfaceVariant, fontSize = 12.5.sp, lineHeight = 17.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp, start = 8.dp, end = 8.dp),
            )
            ChannelChooser(People.activeId, current, onPick = { channel -> onDismiss(); PeopleUi.channelTo = channel })
        }
    }
}

// ── The hold tip ──────────────────────────────────────────────────────────────

/**
 * Shown once, as the phone gets its second person (Derek): a ring on the header picture and a card under it saying
 * that holding it switches people. Gone on Got it, or once a hold opens the card. Placed by the window, which knows
 * when the header is really on screen.
 */
@Composable
fun HoldTip() {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val reduced = rememberReducedMotion()
    val at = PeoplePicker.avatar ?: return
    if (at.bottom <= 0f || PeoplePicker.open) return
    val shown = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
    // The ring breathes so the eye finds the picture.
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "holdTip")
        .animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1400), androidx.compose.animation.core.RepeatMode.Restart), label = "ring")
    val screenWidth = with(density) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }
    Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val p = if (reduced) 0.4f else pulse.value
            val r = at.width / 2f + 4.dp.toPx() + p * 10.dp.toPx()
            drawCircle(c.primary, radius = r, center = at.center, alpha = shown.value * (1f - p) * 0.9f, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
        }
        val cardWidth = with(density) { 280.dp.toPx() }
        val margin = with(density) { 12.dp.toPx() }
        val x = (at.right - cardWidth).coerceIn(margin, (screenWidth - cardWidth - margin).coerceAtLeast(margin))
        val y = at.bottom + with(density) { 12.dp.toPx() }
        Column(
            Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .width(280.dp)
                .graphicsLayer {
                    val s = 0.85f + 0.15f * shown.value
                    scaleX = s; scaleY = s
                    alpha = shown.value.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(1f, 0f)
                    shadowElevation = 14.dp.toPx()
                    shape = RoundedCornerShape(24.dp)
                    clip = true
                }
                .background(c.inverseSurface)
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
                .padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
        ) {
            Text(stringResource(R.string.people_hold_tip_title), color = c.inverseOnSurface, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.people_hold_tip_body), color = c.inverseOnSurface.copy(alpha = 0.82f), fontSize = 13.5.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .align(Alignment.End)
                    .pressable { People.holdTipSeen() }
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(c.inversePrimary)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.people_hold_tip_ok), color = c.inverseSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.sp, modifier = Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 7.dp),
    )
}

@Composable
internal fun NameField(value: String, onValue: (String) -> Unit, onDone: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val view = androidx.compose.ui.platform.LocalView.current
    Box(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHighest).padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(stringResource(R.string.people_name_hint), color = c.onSurfaceVariant, fontSize = 16.sp)
        BasicTextField(
            value = value,
            onValueChange = { onValue(it.take(24)) },
            singleLine = true,
            textStyle = LocalTextStyle.current.merge(TextStyle(color = c.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)),
            cursorBrush = SolidColor(c.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                onDone()
                // Rule 4: the window-level hide comes ~120 ms later or the IME undoes it. Inside a sheet (its own window).
                view.postDelayed({ view.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0) }, 120)
            }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun ColorRow(selected: Int, onPick: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonColors.forEachIndexed { i, (from, to) ->
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(if (i == selected) c.onSurface else Color.Transparent).pressable { onPick(i) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(35.dp).clip(CircleShape).background(c.surfaceContainerLow), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(31.dp).clip(CircleShape).background(Brush.linearGradient(listOf(from, to))))
                }
            }
        }
    }
}

@Composable
internal fun BigButton(label: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().pressable(pressedScale = 0.97f, onClick = onClick).height(52.dp).clip(CircleShape)
            .background(if (primary) c.primary else c.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (primary) c.onPrimary else c.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

// ── Guest ─────────────────────────────────────────────────────────────────────

/** The strip on guest Home (A4): who this is and the way out. */
@Composable
fun GuestStrip(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val activity = LocalContext.current as? Activity
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surfaceContainerHigh).padding(start = 14.dp, end = 7.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GuestGlyph, null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.people_guest), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            Text(stringResource(R.string.people_guest_line), color = c.onSurfaceVariant, fontSize = 12.5.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.pressable { if (activity != null) leaveGuest(activity) }.height(36.dp).clip(CircleShape).background(c.inverseSurface).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.people_leave), color = c.inverseOnSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

/** Back to the person before the guest (their lock asked, if they set one). */
fun leaveGuest(activity: Activity) {
    People.person(People.returnId)?.let { PeopleUi.request(activity, it) }
}

/**
 * Guest Home (A4). YouTube gives a brand-new visitor no Home feed, so a signed-out guest starts with search:
 * the field, topics that run a search, and Shorts, which play without an account.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuestHome(
    top: FeedState,
    contentPadding: PaddingValues,
    onOpen: (VideoItem) -> Unit,
    onSearch: () -> Unit,
    scrollToTop: Int = 0,
    indicatorTop: Dp = 0.dp,
) {
    val c = MaterialTheme.colorScheme
    val openSearch = LocalSearchOpener.current
    LaunchedEffect(top) { top.ensureLoaded() }
    val topics = listOf(
        R.string.people_topic_music, R.string.people_topic_news, R.string.people_topic_sports,
        R.string.people_topic_cooking, R.string.people_topic_gaming, R.string.people_topic_science,
    )
    FeedList(top, contentPadding, onOpen, scrollToTop = scrollToTop, indicatorTop = indicatorTop, header = {
        item(key = "strip") { GuestStrip(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
        item(key = "search") {
            Row(
                Modifier
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .pressable(pressedScale = 0.98f, onClick = onSearch)
                    .height(56.dp)
                    .clip(CircleShape)
                    .background(c.surfaceContainerHigh)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = c.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.people_guest_search), color = c.onSurfaceVariant, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item(key = "topics") {
            FlowRow(
                Modifier.padding(horizontal = 12.dp).padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                topics.forEach { res ->
                    val label = stringResource(res)
                    Box(
                        Modifier.pressable { openSearch(label) }.height(38.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceContainer).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 13.5.sp) }
                }
            }
        }
        // What's big on YouTube right now (TopVideos): YouTube's own picks, in place of a Home it won't give a guest.
        item(key = "topTitle") {
            Text(
                stringResource(R.string.people_guest_top),
                fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                modifier = Modifier.padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 6.dp),
            )
        }
    })
}

/** Subscriptions / Library in guest: nothing to show without an account, and the way out. */
@Composable
fun GuestNotHere(body: String) {
    val activity = LocalContext.current as? Activity
    EmptyState(
        icon = GuestGlyph,
        title = stringResource(R.string.people_not_in_guest),
        body = body,
        action = { PillButton(stringResource(R.string.people_leave_guest), { if (activity != null) leaveGuest(activity) }) },
    )
}

// ── Managing someone (Settings › People) ──────────────────────────────────────

/**
 * One person's sheet: name and colour, switching to them, their Google account, their lock, removing them.
 * The active person signs in and out here too ([onSignIn] / [onSignedOut]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonSheet(activity: Activity, id: String, onSignIn: () -> Unit, onSignedOut: () -> Unit, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val person = People.person(id) ?: run { onDismiss(); return }
    val active = id == People.activeId
    val signedIn = if (active) Account.signedIn else person.googleName != null
    var name by remember(id) { mutableStateOf(person.name.orEmpty()) }
    var confirmRemove by remember { mutableStateOf(false) }
    var channels by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // Someone signed in with Google is called what their channel is called (Derek): no name of their own to edit.
    val nameable = !person.google && !(active && Account.signedIn)
    fun saveName() {
        if (!nameable) return
        val now = name.trim().ifBlank { null }
        People.person(id)?.takeIf { it.name != now }?.let { People.update(it.copy(name = now)) }
    }
    ModalBottomSheet(
        onDismissRequest = { saveName(); onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PersonAvatar(person, 84)
            Spacer(Modifier.height(10.dp))
            Text(person.displayName, fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            (if (signedIn) listOfNotNull(person.googleName, person.handle).joinDots() else stringResource(R.string.people_no_google)).let {
                Text(it, color = c.onSurfaceVariant, fontSize = 13.sp)
            }
            Spacer(Modifier.height(18.dp))
            if (!active) {
                BigButton(stringResource(R.string.people_switch_button, person.displayName), primary = true) {
                    saveName(); onDismiss(); PeopleUi.request(activity, person)
                }
                Spacer(Modifier.height(18.dp))
            }
            if (nameable) {
                FieldLabel(stringResource(R.string.people_name))
                NameField(name, { name = it }, onDone = { saveName(); focus.clearFocus(force = true); keyboard?.hide() })
                Spacer(Modifier.height(14.dp))
                FieldLabel(stringResource(R.string.people_colour))
                ColorRow(person.color) { People.update(person.copy(color = it)) }
                Spacer(Modifier.height(20.dp))
            }
            if (active && signedIn) {
                BigButton(stringResource(R.string.people_channel_switch), primary = false) { channels = true }
                Spacer(Modifier.height(8.dp))
            }
            // Their Google account.
            val googleLabel = when {
                active && signedIn -> stringResource(R.string.ui_sign_out)
                active -> stringResource(R.string.ui_sign_in_with_google)
                signedIn -> stringResource(R.string.people_sign_out_other, person.displayName)
                else -> null
            }
            if (googleLabel != null) {
                BigButton(googleLabel, primary = false) {
                    when {
                        active && signedIn -> { Account.signOut(); onSignedOut() }
                        active -> { saveName(); onDismiss(); onSignIn() }
                        else -> People.signOutOf(id)
                    }
                }
            } else {
                Text(stringResource(R.string.people_sign_in_switch_first, person.displayName), color = c.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(12.dp))
            // Their lock: the phone's own fingerprint / PIN, asked to turn it on or off too.
            val lockable = PersonLock.available(activity)
            Row(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (lockable) 1f else 0.45f }
                    .pressable(enabled = lockable, pressedScale = 0.98f) {
                        PersonLock.ask(activity, str(R.string.people_lock_title, person.displayName)) {
                            People.person(id)?.let { People.update(it.copy(locked = !it.locked)) }
                        }
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surfaceContainer)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Lock, null, tint = c.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.people_lock_title, person.displayName), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        stringResource(if (lockable) R.string.people_lock_line else R.string.people_lock_unavailable),
                        color = c.onSurfaceVariant, fontSize = 12.5.sp, lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                // Shown only: the row asks for the lock first.
                Switch(checked = person.locked, onCheckedChange = null, enabled = lockable, colors = SwitchDefaults.colors(checkedTrackColor = c.primary))
            }
            if (channels) ChannelSheet(onDismiss = { channels = false; if (PeopleUi.channelTo != null) onDismiss() })
            if (!active && People.list.size > 1) {
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .pressable(pressedScale = 0.97f) {
                            if (!confirmRemove) confirmRemove = true
                            else {
                                val go = { People.remove(id); onDismiss() }
                                if (person.locked) PersonLock.ask(activity, str(R.string.people_remove), onPass = go) else go()
                            }
                        }
                        .heightIn(min = 52.dp)
                        .clip(CircleShape)
                        .background(if (confirmRemove) c.error else c.errorContainer)
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (confirmRemove) stringResource(R.string.people_remove_confirm, person.displayName) else stringResource(R.string.people_remove),
                        color = if (confirmRemove) c.onError else c.onErrorContainer, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** The check on the active person's row. */
@Composable
internal fun CurrentCheck() {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(24.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Check, null, tint = c.onPrimary, modifier = Modifier.size(16.dp))
    }
}
