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
    /** Shows the phone's fingerprint, face or PIN check. */
    fun unlock(done: (Boolean) -> Unit)
    fun hideInRecents(hide: Boolean)
    /** One map picture, or null without a connection. Called off the main thread. */
    fun tile(url: String): ByteArray?
    /** Removes what the phone keeps outside the record: saved map pictures, and with [everything] also reminders on screen and the time of the last notification. */
    fun forget(everything: Boolean)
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

class KereModel(val repo: Repo, val device: Device) : ViewModel() {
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
    var locked by mutableStateOf(repo.store.settings.lock)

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
        device.forget(everything = true)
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
