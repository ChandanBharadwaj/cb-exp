package kere.app

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kere.app.data.Balances
import kere.app.data.ImportPlan
import kere.app.data.Checked
import kere.app.data.Gate
import kere.app.data.Repo
import kere.importer.RowError
import kere.importer.SheetRow
import kere.money.AccountKind
import kere.money.Category
import kere.money.MonthState
import kere.money.Store
import kere.money.cleanUp
import kere.money.monthState
import kere.money.rollMonth
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

enum class Tab(val label: String) { HOME("Home"), SPENDING("Spending"), BILLS("Bills"), PAYMENTS("Payments") }

/** The dark panel that rises over a tab. */
sealed interface Panel {
    data class Pay(val id: Long) : Panel
    data class Cat(val category: Category) : Panel
    /** [id] is a place, or [ONLINE] or [NO_PLACE]. */
    data class PlaceAt(val id: Long) : Panel
    data object Add : Panel

    companion object {
        const val ONLINE = -1L
        const val NO_PLACE = -2L
    }
}

/** A full screen above the tabs. Ids are the link names in docs/screens.md. */
data class Page(val id: String, val arg: String = "")

/** The map screen. With a place it is zoomed in there. [direct] means it was opened at that place, so Back leaves at once. */
data class MapAt(val placeId: Long?, val direct: Boolean)

class Toast(val text: String, internal val before: Store?, internal val after: Store?)

enum class PlaceAccess { NONE, WHILE_OPEN, ALWAYS }

/** Everything the screens need from the phone itself. Tests use a stand-in. */
interface Device {
    val zone: ZoneId
    fun now(): Long
    fun today(): LocalDate = java.time.Instant.ofEpochMilli(now()).atZone(zone).toLocalDate()

    /** Whether Android lets Kere read notifications. */
    fun alertsAllowed(): Boolean
    fun openAlertAccess()
    /** When a notification of any kind was last seen, or null if none has been. */
    fun lastNotificationAt(): Long?
    fun batteryUnrestricted(): Boolean
    fun openBatterySettings()
    fun openAppSettings()
    /** The maker's name, such as "samsung", in lower case. */
    fun brand(): String
    fun placeAccess(): PlaceAccess
    /** Asks for location, first while open and then all the time. [done] runs when the owner has answered. */
    fun askPlaceAccess(done: () -> Unit)
    fun canNotify(): Boolean
    fun askNotify(done: () -> Unit)
    /** Lets the owner choose a file. [done] gets null bytes if they backed out or it could not be read. */
    fun pickFile(done: (name: String, bytes: ByteArray?) -> Unit)
    /** Lets the owner choose where to save. [done] says whether it was written. */
    fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit)
    fun openMaps(lat: Double, lon: Double, label: String)
    fun buzz()
    fun canLock(): Boolean
    /** Shows the phone's fingerprint, face or PIN check. Only for a lock that was turned on before Kere had its own password. */
    fun unlock(done: (Boolean) -> Unit)
    /** Whether this phone has a fingerprint or face set up that Android counts as strong. */
    fun canBiometric(): Boolean
    /** Asks for a fingerprint or face, then locks [secret] with a key that only one of them opens. null if that did not happen. */
    fun bioClose(secret: ByteArray, done: (ByteArray?) -> Unit)
    /** Asks for a fingerprint or face, and opens what [bioClose] made. */
    fun bioOpen(blob: ByteArray, done: (Bio) -> Unit)
    /** Throws away the key that a fingerprint or face opens. */
    fun bioForget()
    fun hideInRecents(hide: Boolean)
    /** One map picture, or null without a connection. Called off the main thread. */
    fun tile(url: String): ByteArray?
    /** Removes what the phone keeps outside the record: saved map pictures, and with [everything] also reminders on screen and the time of the last notification. */
    fun forget(everything: Boolean)
}

/** What came of asking for a fingerprint or face. */
sealed interface Bio {
    class Opened(val secret: ByteArray) : Bio
    /** Not recognised, or the owner backed out. */
    data object No : Bio
    /** A fingerprint or face was added or removed on the phone since this was set up, so the key is gone for good. */
    data object Changed : Bio
}

/** The steps of one sheet upload, kept while the owner moves between its pages. */
class UploadDraft {
    var fileName by mutableStateOf("")
    var reading by mutableStateOf(false)
    var rows by mutableStateOf<List<SheetRow>>(emptyList())
    var errors by mutableStateOf<List<RowError>>(emptyList())
    /** Set when the file itself could not be opened. */
    var refused by mutableStateOf<String?>(null)
    val kinds = mutableStateMapOf<String, AccountKind>()
    val balances = mutableStateMapOf<String, Balances>()
    var plan by mutableStateOf<ImportPlan?>(null)
    var batchId by mutableStateOf<Long?>(null)
    /** What was left before the import, so the last page can say what changed. */
    var roomBefore by mutableStateOf(0L)
}

class KereModel(val repo: Repo, val device: Device, val gate: Gate) : ViewModel() {
    var store by mutableStateOf(repo.store)
        private set
    var today by mutableStateOf(device.today())
        private set
    val month: MonthState by derivedStateOf { store.monthState(today) }

    var tab by mutableStateOf(Tab.HOME)
    var panel by mutableStateOf<Panel?>(null)
    val pages = mutableStateListOf<Page>()
    var map by mutableStateOf<MapAt?>(null)
    var toast by mutableStateOf<Toast?>(null)
        private set
    /** True while the lock screen covers everything. */
    var locked by mutableStateOf(gate.on || repo.store.settings.lock)

    /** An amount being tried on Home or typed in Add, in paise. It is taken off the number on top. */
    var ghost by mutableStateOf(0L)
    /** The cut being tried in a category panel, in percent. */
    var cut by mutableStateOf(0)
    var find by mutableStateOf("")
    /** "All", "To check", or an account's name. */
    var filter by mutableStateOf("All")
    var byPlace by mutableStateOf(false)
    val upload = UploadDraft()

    init {
        viewModelScope.launch { repo.flow.collect { store = it } }
        if (!store.settings.setupDone) pages += Page("welcome")
        if (repo.damaged) toast = Toast("Kere could not read its saved data, so it started empty. The old file is kept. A backup can be restored in Settings.", null, null)
    }

    /** Called whenever the app comes to the front: a new day or month may have begun. */
    fun refresh() {
        today = device.today()
        val now = device.now()
        repo.update { it.rollMonth(today).cleanUp(now) }
        store = repo.store
    }

    /** Changes the data without a message. */
    fun edit(change: Store.() -> Store) {
        repo.update { it.change() }
        store = repo.store
    }

    /** Removes everything Kere holds on this phone. */
    fun wipe() {
        repo.wipe()
        store = repo.store
        toast = null
        gate.clear()
        device.bioForget()
        device.forget(everything = true)
    }

    /** Deletes everything and goes back to the first screen of setup. */
    fun deleteEverything() {
        wipe()
        locked = false
        device.hideInRecents(store.settings.hideInRecents)
        closePages(); closePanel(); map = null
        go(Tab.HOME)
        open("welcome")
        say("Everything was deleted from this phone.")
    }

    // ── The password ──

    /** Tries the typed password on the lock screen. Returns null when Kere opened or must wait, or what to tell the owner. */
    suspend fun unlockWith(password: String): String? = when (gate.check(password)) {
        Checked.Right -> { locked = false; null }
        is Checked.Wrong -> "That is not the password."
        is Checked.Wait -> null
        Checked.Unreadable -> CANNOT_CHECK
    }

    /**
     * Sets, changes or turns off the password. [current] is needed once there is one. [fresh] is the new
     * password, or null to turn it off. Returns null when done, or what to tell the owner.
     */
    suspend fun setPassword(current: String, fresh: String?): String? {
        if (gate.on) when (gate.check(current)) {
            Checked.Right -> Unit
            is Checked.Wrong -> return "That is not the current password."
            is Checked.Wait -> return ""
            Checked.Unreadable -> return CANNOT_CHECK
        }
        if (fresh == null) {
            gate.clear()
            device.bioForget()
        } else if (!gate.set(fresh)) return "The phone could not save the password. Nothing has changed."
        device.hideInRecents(store.settings.hideInRecents)
        return null
    }

    /** Asks for a fingerprint or face on the lock screen. [tell] gets a line for the owner when it can no longer be used. */
    fun unlockByBiometric(tell: (String) -> Unit) {
        val blob = gate.bioBlob() ?: return
        device.bioOpen(blob) { answer ->
            when (answer) {
                is Bio.Opened -> if (gate.bioMatches(answer.secret)) locked = false
                Bio.Changed -> { turnOffBiometric(); tell("The fingerprints or face on this phone have changed, so Kere needs the password. You can turn the fingerprint back on in Settings.") }
                Bio.No -> Unit
            }
        }
    }

    /** Lets a fingerprint or face open Kere from now on. [done] says whether the phone agreed. */
    fun turnOnBiometric(done: (Boolean) -> Unit) {
        if (!gate.state.on) return done(false)
        val secret = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        device.bioClose(secret) { blob ->
            if (blob != null) gate.setBiometric(blob, secret)
            done(blob != null)
        }
    }

    fun turnOffBiometric() {
        gate.dropBiometric()
        device.bioForget()
    }

    /** Changes the data and says so, with Undo. */
    fun change(text: String, change: Store.() -> Store) {
        val before = repo.store
        val after = repo.update { it.change() }
        store = after
        toast = Toast(text, before.takeIf { after !== before }, after)
        if (store.settings.vibrate) device.buzz()
    }

    fun say(text: String) { toast = Toast(text, null, null) }
    fun hideToast() { toast = null }

    fun undo() {
        val t = toast ?: return
        toast = null
        val before = t.before ?: return
        // Undo puts the earlier record back whole, so it is refused if an alert arrived in between.
        val done = repo.update { if (it === t.after) before else it }
        store = done
        if (done !== before) say("That can no longer be undone.")
    }

    fun open(id: String, arg: String = "") { panel = null; pages += Page(id, arg) }
    fun replace(id: String, arg: String = "") { if (pages.isNotEmpty()) pages.removeAt(pages.lastIndex); pages += Page(id, arg) }
    fun back() { if (pages.isNotEmpty()) pages.removeAt(pages.lastIndex) }
    fun closePages() = pages.clear()
    fun show(p: Panel) { ghost = 0; cut = (p as? Panel.Cat)?.let { month.category(it.category)?.cutPercent } ?: 0; panel = p }
    fun closePanel() { panel = null; ghost = 0 }
    fun go(t: Tab) { tab = t; ghost = 0 }

    /** Handles the phone's Back. Returns false when the app itself should close. */
    fun onBack(): Boolean = when {
        panel != null -> { closePanel(); true }
        pages.isNotEmpty() -> { if (store.settings.setupDone || pages.size > 1) back(); else return false; true }
        map != null -> { val m = map!!; map = if (m.placeId != null && !m.direct) MapAt(null, false) else null; true }
        tab != Tab.HOME -> { go(Tab.HOME); true }
        else -> false
    }
}

private const val CANNOT_CHECK = "Kere could not check the password just now. Close Kere and open it again."
