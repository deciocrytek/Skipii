package com.decio.skipii

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/**
 * One person on a shared phone (GitHub #103; Derek picked "Profiles", option A of docs/design/accounts-claude.html).
 * Everything Skipii keeps about what someone watches is theirs alone: the Google account, resume spots, search
 * history, watched marks, the queue, bells, muted words, groups, the theme, playback and caption settings
 * ([People.PerPerson]). Downloads, the language and updates stay shared by the phone.
 *
 * [googleName] / [photo] / [handle] are copied from their account whenever it's read, so the picker can show someone
 * who isn't active; [googleAccount] (the Google address) and [pageId] (the brand channel, null = the account's own)
 * say which YouTube channel that is. [name] is typed only for someone without Google (Derek: a Google person is
 * always called what their channel is called, and can't be renamed).
 */
@Immutable
data class Person(
    val id: String,
    val name: String? = null,
    val color: Int = 0,
    val googleName: String? = null,
    val photo: String? = null,
    val handle: String? = null,
    val locked: Boolean = false,
    val googleAccount: String? = null,
    val pageId: String? = null,
) {
    val guest get() = id == People.GUEST
    /** Signed in with Google: named by their channel, never renamed. */
    val google get() = !googleName.isNullOrBlank()
    val displayName: String get() = when {
        guest -> str(R.string.people_guest)
        !googleName.isNullOrBlank() -> googleName
        !name.isNullOrBlank() -> name
        else -> str(R.string.people_me)
    }
}

/** The colours a person without a picture gets (two stops, drawn as a gradient behind their initial). */
internal val PersonColors = listOf(
    Color(0xFFFF9E5E) to Color(0xFFD8345F),
    Color(0xFF5EC9B4) to Color(0xFF2F57A8),
    Color(0xFF8BC870) to Color(0xFF2E7D32),
    Color(0xFFC58BE0) to Color(0xFF6A3D9A),
    Color(0xFFFFB74D) to Color(0xFFD84315),
    Color(0xFF6FB6F2) to Color(0xFF1F4E79),
)

/**
 * The people on this phone and who is using Skipii now ([activeId]).
 *
 * Storage: each per-person store is its own SharedPreferences file, `name` for the first person ([MAIN], so the
 * single-person app's files are simply theirs: no migration) and `p_<id>_name` for everyone else ([fileFor]).
 * Stores open theirs through [prefs]; a switch re-runs their `init`s ([reloadStores]) and bumps [generation],
 * which rebuilds the whole window's state (MainActivity keys the app on it), so no page carries one person's
 * feed, comments or open channel over to the next.
 *
 * Guest ([GUEST]) is a person too: signed out, its files emptied on the way in and on the way out, so nothing
 * from a guest visit stays on the phone.
 */
object People {
    const val MAIN = "main"
    const val GUEST = "guest"
    private const val PREFS = "people"
    private const val TAG = "Skipii"

    /** The per-person stores (their SharedPreferences names). Everything else is shared by the phone. */
    val PerPerson = listOf(
        "account", "appearance", "playback", "captions", "sponsorblock", "bells", "feed", "sub_groups",
        "search", "resume", "session", "watched", "recent", CHANNELS_PREFS,
    )

    private var prefs: SharedPreferences? = null
    private lateinit var app: Context

    /** Everyone but the guest, in the order they were added. */
    var list by mutableStateOf<List<Person>>(emptyList())
        private set
    var activeId by mutableStateOf(MAIN)
        private set
    /** The person before the guest: where Leave goes. */
    private var lastPersonId = MAIN
    /**
     * The one-time tip that holding the header picture switches people (Derek): due once the phone gets its second
     * person for the first time, gone for good once seen ([holdTipSeen]) or once a hold opened the card anyway.
     */
    var holdTipDue by mutableStateOf(false)
        private set
    /** New-video notifications for everyone's bells (false: only the person using Skipii). */
    var notifyEveryone by mutableStateOf(true)
        private set
    /** Bumped on every switch: the window's state is keyed on it. */
    var generation by mutableIntStateOf(0)
        private set
    /** The person just switched to, for the "Now watching as …" note; cleared by the note. */
    var justSwitched by mutableStateOf<Person?>(null)

    val isGuest get() = activeId == GUEST
    val guest = Person(GUEST)
    val active: Person get() = if (isGuest) guest else list.firstOrNull { it.id == activeId } ?: list.first()
    /** More than one person: the phone is shared, so names and faces are worth showing. */
    val shared get() = list.size >= 2

    fun init(context: Context) {
        app = context.applicationContext
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }
        list = runCatching { JSONArray(p.getString("people", null) ?: "[]").let { a -> List(a.length()) { read(a.getJSONObject(it)) } } }
            .getOrElse { AppLog.w(TAG, "people: unreadable list, starting over", it); emptyList() }
            .ifEmpty { listOf(Person(MAIN)) }
        holdTipDue = p.getBoolean("hold_tip_due", false)
        notifyEveryone = p.getBoolean("notify_everyone", true)
        lastPersonId = p.getString("last_person", MAIN)?.takeIf { id -> list.any { it.id == id } } ?: list.first().id
        val saved = p.getString("active", MAIN) ?: MAIN
        // A guest visit the app didn't get to end (killed meanwhile) is over: back to the person before it.
        activeId = when {
            saved == GUEST -> { wipe(GUEST); lastPersonId }
            list.any { it.id == saved } -> saved
            else -> list.first().id
        }
        if (saved != activeId) persist()
    }

    /** The SharedPreferences file of [name] for person [id]. */
    fun fileFor(id: String, name: String) = if (id == MAIN) name else "p_${id}_$name"

    /** The active person's [name] store. */
    fun prefs(context: Context, name: String): SharedPreferences =
        context.applicationContext.getSharedPreferences(fileFor(activeId, name), Context.MODE_PRIVATE)

    /** Someone's [name] store, active or not (the new-video check reads everyone's bells). */
    fun prefsOf(context: Context, id: String, name: String): SharedPreferences =
        context.applicationContext.getSharedPreferences(fileFor(id, name), Context.MODE_PRIVATE)

    fun person(id: String?): Person? = if (id == GUEST) guest else list.firstOrNull { it.id == id }

    /** Adds someone (not switched to yet). The phone's first second person brings the hold tip. */
    fun add(name: String?, color: Int): Person = addPerson(Person(id = newId(), name = name?.trim()?.ifBlank { null }, color = color))

    /**
     * Adds someone as another YouTube channel of [fromId]'s Google account (a brand channel): their session is a copy
     * of [fromId]'s, acting as [channel], so there's no second sign-in.
     */
    fun addChannel(fromId: String, channel: YouTubeChannel): Person {
        val id = newId()
        Account.copySession(app, fromId, id, channel)
        val google = channel.googleAccount ?: person(fromId)?.googleAccount
        return addPerson(
            Person(
                id = id, color = freeColor(), googleName = channel.name, photo = channel.photo, handle = channel.handle,
                googleAccount = google, pageId = channel.pageId,
            ),
        )
    }

    private fun newId() = "p" + java.lang.Long.toString(System.currentTimeMillis(), 36)

    private fun addPerson(person: Person): Person {
        val before = list.size
        list = list + person
        if (before == 1 && prefs?.getBoolean("hold_tip_seen", false) != true) holdTipDue = true
        persist()
        AppLog.i(TAG, "people: added ${person.id} (${list.size} now)")
        return person
    }

    /** The hold tip was read (or a hold found the card by itself): never again. */
    fun holdTipSeen() {
        if (!holdTipDue && prefs?.getBoolean("hold_tip_seen", false) == true) return
        holdTipDue = false
        prefs?.edit()?.putBoolean("hold_tip_seen", true)?.apply()
        persist()
    }

    /** People on the phone already acting as [channel] of a Google account. */
    fun usingChannel(channel: YouTubeChannel, googleAccount: String?, except: String? = null): Person? = list.firstOrNull {
        it.id != except && it.google && it.pageId == channel.pageId &&
            (googleAccount == null || it.googleAccount == null || it.googleAccount == googleAccount)
    }

    fun update(person: Person) {
        list = list.map { if (it.id == person.id) person else it }
        persist()
    }

    /** The first colour nobody has yet. */
    fun freeColor(): Int = PersonColors.indices.firstOrNull { i -> list.none { it.color == i } } ?: (list.size % PersonColors.size)

    /** The active person's Google account as Account read it (null: signed out). */
    fun noteAccount(profile: Profile?) {
        val id = activeId
        if (id == GUEST) return
        val p = list.firstOrNull { it.id == id } ?: return
        val now = p.copy(
            googleName = profile?.name, photo = profile?.avatar, handle = profile?.handle,
            googleAccount = if (profile != null) Account.googleAccount else null,
            pageId = if (profile != null) Account.jar.pageId else null,
        )
        if (now != p) update(now)
    }

    /** Signs [id] out without switching to them: their account and its bells go. */
    fun signOutOf(id: String) {
        if (id == activeId) { Account.signOut(); return }
        SecureStore(app, fileFor(id, "account")).clear()
        prefsOf(app, id, "bells").edit().clear().apply()
        person(id)?.let { update(it.copy(googleName = null, photo = null, handle = null, googleAccount = null, pageId = null)) }
    }

    /** Removes [id] and everything kept for them. Never the active person or the last one. */
    fun remove(id: String) {
        if (id == activeId || id == GUEST || list.size < 2) return
        wipe(id)
        PerPerson.forEach { app.deleteSharedPreferences(fileFor(id, it)) }
        list = list.filterNot { it.id == id }
        if (lastPersonId == id) lastPersonId = activeId
        persist()
        AppLog.i(TAG, "people: removed $id")
    }

    fun chooseNotifyEveryone(on: Boolean) { notifyEveryone = on; persist() }

    /** Where Leave goes from the guest. */
    val returnId get() = lastPersonId

    /**
     * Makes [id] the person using Skipii. The playing video is paused and kept for its owner (the service hands
     * the player over, [PlaybackService.handOver]); every per-person store then reads the new person's files, and
     * [generation] rebuilds the window, whose player restores the new person's own session. Main thread.
     */
    fun switchTo(id: String) {
        if (id == activeId) return
        if (id != GUEST && list.none { it.id == id }) return
        val leaving = activeId
        AppLog.i(TAG, "people: switching $leaving → $id")
        PlaybackService.handOver()
        if (id == GUEST) wipe(GUEST)
        if (id != GUEST) lastPersonId = id else if (leaving != GUEST) lastPersonId = leaving
        activeId = id
        persist()
        reloadStores(app)
        // After the stores have let go of the guest's files: nothing from the visit stays.
        if (leaving == GUEST) wipe(GUEST)
        generation++
        justSwitched = active
    }

    /**
     * The same person, everything read again and the window rebuilt: after their YouTube channel changed
     * ([Account.useChannel]), so no feed, comment or like state of the other channel stays. The video plays on.
     */
    fun reopen() {
        reloadStores(app)
        generation++
    }

    /** Every per-person store reads the active person's files again. */
    private fun reloadStores(context: Context) {
        ThemeSettings.init(context)
        QualityPreference.init(context)
        AudioTrackPreference.init(context)
        PlaybackSpeed.init(context)
        AudioOnly.init(context)
        PlayerControls.init(context)
        FullscreenZoom.init(context)
        FullscreenSwipes.init(context)
        SeekStep.init(context)
        ChaptersStayOpen.init(context)
        Autoplay.init(context)
        BackgroundPlay.init(context)
        AutoPip.init(context)
        LiveControls.init(context)
        LiveSetting.init(context)
        CaptionSettings.init(context)
        SearchHistory.init(context)
        ResumeStore.init(context)
        WatchedStore.init(context)
        RecentVideos.init(context)
        FeedFilters.init(context)
        SubscriptionGroups.init(context)
        SavedSession.init(context)
        Account.init(context)
        Bells.init(context)
        SponsorBlock.init(context)
        ShortsSetting.init(context)
        // What the last person's account said about videos and comments, and what they hid this session.
        Dismissed.clear()
        CommentFeed.forget()
        (context.applicationContext as SkipiiApplication).shorts.accountStates.clear()
        WidgetUpdater.update(context)
    }

    /** Empties every store of [id] (the guest's, on the way in and out). */
    private fun wipe(id: String) {
        PerPerson.forEach { name ->
            if (name == "account") SecureStore(app, fileFor(id, name)).clear()
            else app.getSharedPreferences(fileFor(id, name), Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun persist() {
        val arr = JSONArray()
        list.forEach { arr.put(write(it)) }
        prefs?.edit()
            ?.putString("people", arr.toString())
            ?.putString("active", activeId)
            ?.putString("last_person", lastPersonId)
            ?.remove("ask_on_open")
            ?.putBoolean("hold_tip_due", holdTipDue)
            ?.putBoolean("notify_everyone", notifyEveryone)
            ?.apply()
    }

    private fun read(o: JSONObject) = Person(
        id = o.getString("id"),
        name = o.optString("name").ifBlank { null },
        color = o.optInt("color", 0).coerceIn(0, PersonColors.lastIndex),
        googleName = o.optString("googleName").ifBlank { null },
        photo = o.optString("photo").ifBlank { null },
        handle = o.optString("handle").ifBlank { null },
        locked = o.optBoolean("locked", false),
        googleAccount = o.optString("googleAccount").ifBlank { null },
        pageId = o.optString("pageId").ifBlank { null },
    )

    private fun write(p: Person) = JSONObject()
        .put("id", p.id).put("name", p.name.orEmpty()).put("color", p.color)
        .put("googleName", p.googleName.orEmpty()).put("photo", p.photo.orEmpty()).put("handle", p.handle.orEmpty())
        .put("locked", p.locked).put("googleAccount", p.googleAccount.orEmpty()).put("pageId", p.pageId.orEmpty())
}

/**
 * A person's lock: the phone's own fingerprint, face or screen-lock PIN (never a Skipii PIN to forget). Asked
 * before switching to a locked person, and before turning a lock on or off or removing a locked person.
 */
object PersonLock {
    /** The phone has a screen lock, so a lock can mean something. */
    fun available(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /**
     * Asks for the phone's lock, then [onPass]. Android 10+: BiometricPrompt (fingerprint / face, or the PIN);
     * older phones: the screen-lock page ([MainActivity.confirmCredential]). Android 9's BiometricPrompt can't
     * offer the PIN (setDeviceCredentialAllowed is Android 10) and crashed there without a Cancel button.
     */
    fun ask(activity: Activity, title: String, onFail: () -> Unit = {}, onPass: () -> Unit) {
        if (!available(activity)) { onPass(); return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val executor = activity.mainExecutor
            val builder = android.hardware.biometrics.BiometricPrompt.Builder(activity).setTitle(title)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            builder.build().authenticate(
                CancellationSignal(), executor,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) = onPass()
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        AppLog.i("Skipii", "people: lock not passed ($errorCode)")
                        onFail()
                    }
                },
            )
        } else {
            (activity as? MainActivity)?.confirmCredential(title, onFail, onPass) ?: onFail()
        }
    }
}
