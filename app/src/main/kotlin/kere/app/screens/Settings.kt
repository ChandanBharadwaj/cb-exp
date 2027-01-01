package kere.app.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kere.app.KereModel
import kere.app.Page
import kere.app.Panel
import kere.app.PlaceAccess
import kere.app.Tab
import kere.app.data.acceptAlert
import kere.app.data.dateOf
import kere.app.data.dismissAlert
import kere.app.data.exportXlsx
import kere.app.data.lastAlertAt
import kere.app.data.lastImport
import kere.app.data.setSourceMode
import kere.app.data.templateXlsx
import kere.app.data.waitingAlerts
import kere.app.ui.Choices
import kere.app.ui.Fold
import kere.app.ui.Gap
import kere.app.ui.H2
import kere.app.ui.Hint
import kere.app.ui.Ink
import kere.app.ui.ItemRow
import kere.app.ui.KeyValue
import kere.app.ui.Label
import kere.app.ui.Lead
import kere.app.ui.LinkButton
import kere.app.ui.MainButton
import kere.app.ui.MoneyField
import kere.app.ui.NoteBox
import kere.app.ui.PageFrame
import kere.app.ui.Pills
import kere.app.ui.Poured
import kere.app.ui.QuietButton
import kere.app.ui.SideButton
import kere.app.ui.Steps
import kere.app.ui.T
import kere.app.ui.TextInput
import kere.app.ui.Toggle
import kere.app.ui.Type
import kere.app.ui.Waiting
import kere.app.ui.goOnGround
import kere.app.ui.landing
import kere.app.ui.onGround
import kere.app.ui.press
import kere.app.ui.softOnGround
import kere.app.ui.warnOnGround
import kere.app.ui.wellOnGround
import kere.money.Account
import kere.money.AccountKind
import kere.money.AlertRecord
import kere.money.AlertResult
import kere.money.Festival
import kere.money.Place
import kere.money.Restored
import kere.money.Settings
import kere.money.SourceMode
import kere.money.StatementCheck
import kere.money.Store
import kere.money.addAccount
import kere.money.count
import kere.money.describe
import kere.money.forgetAllPlaces
import kere.money.tileAddressOk
import kere.money.freshStore
import kere.money.nameIsSafe
import kere.money.readBackup
import kere.money.removeAccount
import kere.money.renamePlace
import kere.money.rollMonth
import kere.money.rupees
import kere.money.saveFestival
import kere.money.setPlan
import kere.money.toBackup
import kere.money.ym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

/** Every Settings page. Any link name Kere does not know shows the list. */
@Composable
fun SettingsPage(m: KereModel, page: Page) {
    when (page.id) {
        "income" -> IncomePage(m)
        "festivals" -> FestivalsPage(m)
        "accounts" -> AccountsPage(m)
        "account" -> AccountPage(m, page.arg.toLongOrNull())
        "alert-apps" -> AlertAppsPage(m)
        "alerts-check" -> AlertsCheckPage(m)
        "place-settings" -> PlaceSettingsPage(m)
        "reminders" -> RemindersPage(m)
        "privacy" -> PrivacyPage(m)
        "sound" -> MovementPage(m)
        "backup" -> BackupPage(m)
        "restore" -> RestorePage(m)
        "export" -> ExportPage(m)
        "delete" -> DeletePage(m)
        else -> SettingsList(m)
    }
}

// ── The list ──

@Composable
private fun SettingsList(m: KereModel) {
    val s = m.store
    val reading = checkedOnResume { m.device.alertsAllowed() }
    PageFrame(m, "Settings") {
        H2("Your plan", top = 8.dp)
        Go(m, "income", "Income and savings", incomeState(s, m.today))
        val planned = m.month.festivals.count { !it.over }
        Go(m, "festivals", "Festivals", if (planned == 0) "None planned" else "${count(planned, "festival")} planned")
        val bills = s.bills.count { it.active }
        ItemRow("Bills", if (bills == 0) "None yet" else count(bills, "bill"), more = true, onClick = { m.closePages(); m.go(Tab.BILLS) })
        H2("Payments")
        Go(m, "upload", "Upload your sheet", s.lastImport()?.let { "Last sheet added ${daysAgo(it.importedAt, m.device.zone, m.today)}" } ?: "Check against your statements")
        Go(m, "months", "Earlier months", "Months that are over")
        Go(m, "alerts-check", "Alerts to check", s.waitingAlerts().size.let { if (it == 0) "Nothing waiting" else "$it waiting" })
        Go(m, "alert-apps", "Apps that send alerts", if (reading.value) "Reading alerts" else "Not reading alerts")
        Go(m, "accounts", "Accounts", if (s.accounts.isEmpty()) "None yet" else count(s.accounts.size, "account"))
        Go(m, "place-settings", "Places", if (s.settings.trackPlaces) "Saving where you pay" else "Off")
        H2("The app")
        Go(m, "reminders", "Reminders", remindersState(s.settings))
        Go(m, "privacy", "Privacy and lock", "${if (s.settings.lock) "Locked" else "Not locked"}, ${if (s.settings.hideInRecents) "hidden" else "shown"} in recent apps")
        Go(m, "sound", "Vibration and movement", "Vibration ${if (s.settings.vibrate) "on" else "off"}${if (s.settings.lessMovement) ", less movement" else ""}")
        H2("Your data")
        Go(m, "backup", "Backup", backupState(s.settings, m.device.zone, m.today))
        Go(m, "export", "Export to Excel", count(s.payments.size, "payment"))
        Go(m, "delete", "Delete everything")
        Gap(24.dp)
        Hint("Kere ${appVersion()}")
    }
}

@Composable
private fun Go(m: KereModel, page: String, title: String, state: String = "") = ItemRow(title, state, more = true, onClick = { m.open(page) })

private fun incomeState(s: Store, today: LocalDate): String =
    s.plan(today.ym)?.takeIf { it.incomePaise > 0 }?.let { "${rupees(it.incomePaise)} a month" } ?: "No income yet"

private fun remindersOn(s: Settings): Int = listOf(s.remindBill, s.remindFestival, s.remindSheet, s.remindBackup).count { it }

private fun remindersState(s: Settings): String = remindersOn(s).let { if (it == 0) "All off" else "$it on" }

private fun backupState(s: Settings, zone: ZoneId, today: LocalDate): String =
    s.lastBackupAt?.let { "Last backup ${daysAgo(it, zone, today)}" } ?: "No backup yet"

@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
}

// ── Income and savings ──

@Composable
private fun IncomePage(m: KereModel) {
    val plan = m.store.plan(m.today.ym)
    var income by rememberSaveable { mutableStateOf(rupeeDigits(plan?.incomePaise)) }
    var savings by rememberSaveable { mutableStateOf(rupeeDigits(plan?.savingsPaise)) }
    PageFrame(m, "Income and savings", foot = {
        MainButton("Save") {
            m.change("Income and savings saved") { setPlan(m.today.ym, paiseFrom(income), paiseFrom(savings)) }
            m.back()
        }
    }) {
        Label("Income each month, after tax")
        MoneyField(income, "Income each month, in rupees") { income = it }
        Label("Keep aside each month")
        MoneyField(savings, "Savings each month, in rupees") { savings = it }
        AfterSavings(paiseFrom(income), paiseFrom(savings))
        Gap()
        Hint("A change counts for this month and later ones. Earlier months stay as they were.")
    }
}

// ── Festivals ──

@Composable
private fun FestivalsPage(m: KereModel) {
    PageFrame(m, "Festivals", "${rupees(m.month.festivalPaise)} kept aside this month") {
        for (f in m.store.festivals.sortedBy { it.day }) FestivalRow(m, f)
        Gap()
        Hint("Dates can differ between calendars. Tap a festival to change its date or target.")
        H2("Add a family event")
        NewEvent(m)
    }
}

/** A festival's name opens its page, and the switch beside it turns planning on or off. */
@Composable
private fun FestivalRow(m: KereModel, f: Festival) {
    val over = f.date < m.today
    val share = m.month.festivals.find { it.festival.id == f.id }?.sharePaise ?: 0
    val state = when {
        over -> "This year’s is over"
        !f.active -> "Off"
        f.targetPaise == 0L -> "On, no target yet"
        else -> "${rupees(share)} this month"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ItemRow(f.name, "${plainDay(f.date, m.today)}. $state", if (f.active && f.targetPaise > 0) rupees(f.targetPaise) else "", Modifier.weight(1f), more = over, onClick = { m.open("festival", f.id.toString()) })
        if (!over) SmallSwitch("Plan for ${f.name}", f.active) { on -> m.edit { saveFestival(f.id, f.name, f.date, f.targetPaise, on, m.today) } }
    }
}

@Composable
private fun NewEvent(m: KereModel) {
    var name by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf("") }
    var month by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf("") }
    var problem by rememberSaveable { mutableStateOf("") }
    TextInput(name, "Such as Anu’s wedding", label = "Name of the event") { name = it }
    Label("Date")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlainField(day, "Day", Modifier.weight(1f), max = 2, keyboard = KeyboardType.Number) { day = it }
        PlainField(month, "Month", Modifier.weight(1f), label = "Month, as a number", max = 2, keyboard = KeyboardType.Number) { month = it }
        PlainField(year, "Year", Modifier.weight(1.3f), max = 4, keyboard = KeyboardType.Number) { year = it }
    }
    Hint("As numbers, such as 14, 2 and ${m.today.year}.")
    Label("Target")
    MoneyField(target, "Target for the event, in rupees", small = true) { target = it }
    if (problem.isNotEmpty()) ProblemText(problem)
    LinkButton("Add this event") {
        val date = dateFrom(day, month, year)
        problem = eventProblem(name, date, m.today)
        if (problem.isEmpty() && date != null) {
            m.change("${name.trim()} added") { saveFestival(null, name, date, paiseFrom(target), true, m.today) }
            name = ""; day = ""; month = ""; year = ""; target = ""
        }
    }
}

/** The date typed as three numbers, or null when there is no such day. */
private fun dateFrom(day: String, month: String, year: String): LocalDate? =
    runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()?.takeIf { year.length == 4 }

private fun eventProblem(name: String, date: LocalDate?, today: LocalDate): String = when {
    name.isBlank() -> "Give the event a name. Nothing was added."
    date == null -> "That date does not exist. Use numbers for day, month and year. Nothing was added."
    date < today -> "That date has passed. Nothing was added."
    else -> ""
}

// ── Accounts ──

@Composable
private fun AccountsPage(m: KereModel) {
    PageFrame(m, "Accounts", foot = { MainButton("Add an account") { m.open("account") } }) {
        if (m.store.accounts.isEmpty()) Lead("No accounts yet.")
        for (a in m.store.accounts) ItemRow(a.name, accountLine(a), more = true, onClick = { m.open("account", a.id.toString()) })
        Gap()
        Hint("New accounts also appear when a sheet names one. An account needs its bank and last 4 digits before alerts can find it.")
    }
}

private fun kindName(kind: AccountKind): String = kind.name.lowercase().replaceFirstChar { it.uppercase() }

private fun accountLine(a: Account): String =
    listOf(kindName(a.kind), a.bank, if (a.last4.isEmpty()) "" else "ends ${a.last4}").filter { it.isNotEmpty() }.joinToString(", ")

@Composable
private fun AccountPage(m: KereModel, id: Long?) {
    // Read once, so the page keeps its shape while it closes after a save or a removal.
    val old = remember(id) { m.store.account(id) }
    if (id != null && old == null) return PageFrame(m, "Account") { Lead("This account is no longer here.") }
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var kind by rememberSaveable { mutableStateOf(old?.kind ?: AccountKind.BANK) }
    var bank by rememberSaveable { mutableStateOf(old?.bank ?: "") }
    var last4 by rememberSaveable { mutableStateOf(old?.last4 ?: "") }
    var problem by rememberSaveable { mutableStateOf("") }
    PageFrame(m, old?.name ?: "Add an account", foot = {
        MainButton("Save") {
            problem = accountProblem(m.store, id, name, bank)
            if (problem.isEmpty()) {
                m.change("${name.trim()} saved") { saveAccount(id, name, kind, bank.trim(), last4) }
                m.back()
            }
        }
    }) {
        Label("Name")
        TextInput(name, "Such as HDFC 1234", label = "Name of the account") { name = it }
        if (problem.isNotEmpty()) ProblemText(problem)
        Label("Kind")
        Pills(AccountKind.entries.map { it to kindName(it) }, kind) { kind = it }
        Label("Bank")
        TextInput(bank, "Such as ICICI", label = "Name of the bank") { bank = it }
        Label("Last 4 digits")
        PlainField(last4, "Such as 5678", Modifier.fillMaxWidth(), label = "Last 4 digits of the account or card", max = 4, keyboard = KeyboardType.Number) { last4 = it }
        Hint("The bank and the last 4 digits let alerts find this account. Kere never keeps the full number.")
        if (old != null) {
            LastCheck(m, old.id)
            Gap()
            LinkButton("Remove this account", bad = true) {
                m.change("${old.name} removed") { removeAccount(old.id) }
                m.back()
            }
            Hint("Its payments stay, without an account.")
        }
    }
}

private fun accountProblem(store: Store, id: Long?, name: String, bank: String): String = when {
    name.isBlank() -> "Give the account a name. Nothing was saved."
    !nameIsSafe(name) || !nameIsSafe(bank) -> "Use a short name such as HDFC 1234. Kere does not keep full account or card numbers."
    store.accounts.any { it.id != id && it.name.equals(name.trim(), ignoreCase = true) } -> "Another account already has this name. Nothing was saved."
    else -> ""
}

/** Adds an account, or changes the one with this id. */
private fun Store.saveAccount(id: Long?, name: String, kind: AccountKind, bank: String, last4: String): Store =
    if (account(id) == null) addAccount(name, kind, bank, last4)
    else copy(accounts = accounts.map { if (it.id == id) it.copy(name = name.trim(), kind = kind, bank = bank, last4 = last4) else it })

/** The newest check of an account against a statement, from sheets that are still in. */
private fun Store.lastCheck(accountId: Long): StatementCheck? =
    batches.filterNot { it.undone }.flatMap { it.checks }.filter { it.accountId == accountId }.maxByOrNull { it.to }

@Composable
private fun LastCheck(m: KereModel, accountId: Long) {
    H2("Last statement check")
    val check = m.store.lastCheck(accountId) ?: return Hint("Not checked against a statement yet. Upload a sheet with its opening and closing balance.")
    Hint("${plainDay(LocalDate.ofEpochDay(check.from), m.today)} to ${plainDay(LocalDate.ofEpochDay(check.to), m.today)}")
    if (check.differencePaise == 0L) T("It matches its statement.", Type.label)
    else ProblemText("It is off by ${rupees(check.differencePaise)}. A row may be missing or repeated.")
}

// ── Alerts ──

@Composable
private fun AlertAppsPage(m: KereModel) {
    val reading = checkedOnResume { m.device.alertsAllowed() }
    val free = checkedOnResume { m.device.batteryUnrestricted() }
    PageFrame(m, "Apps that send alerts") {
        NoteBox {
            T(if (reading.value) "Kere is reading payment alerts" else "Kere is not reading payment alerts", Type.label)
            Hint(if (reading.value) "It counts payments by itself." else "New payments will not be counted until this is turned on.")
            LinkButton(if (reading.value) "Open Android’s page" else "Turn it on in Android’s page") { m.device.openAlertAccess() }
        }
        Gap()
        KeyValue("Last alert", m.store.lastAlertAt()?.let { alertTime(it, m.device.zone, m.today) } ?: "None yet")
        H2("Apps Kere has seen")
        if (m.store.sources.isEmpty()) Hint("No app has sent a payment alert yet. An app appears here after its first one.")
        for (source in m.store.sources) {
            Label(source.label)
            Hint(m.store.alerts.filter { it.packageName == source.packageName }.maxOfOrNull { it.at }?.let { "Last alert ${alertTime(it, m.device.zone, m.today)}" } ?: "No alert kept")
            Gap(6.dp)
            Pills(listOf(SourceMode.COUNT to "Count", SourceMode.ASK to "Ask me", SourceMode.IGNORE to "Ignore"), source.mode) { mode ->
                m.edit { setSourceMode(source.packageName, mode) }
            }
        }
        H2("Battery")
        BatteryState(free.value)
        LinkButton("Open battery settings") { m.device.openBatterySettings() }
        Fold("Steps for this phone") { BatterySteps(m) }
        H2("What Kere cannot see")
        Hint("UPI apps may not notify you of your own payments. Bank alerts are more dependable.")
        Gap(6.dp)
        Hint("Banks have cut SMS for many small payments, so turn on email alerts in your bank’s app.")
        Gap(6.dp)
        Hint("If the phone stops Kere in the background, alerts that arrive meanwhile are missed. Your monthly sheet brings those payments in.")
    }
}

@Composable
private fun AlertsCheckPage(m: KereModel) {
    val waiting = m.store.waitingAlerts()
    PageFrame(m, "Alerts", "What Kere read, and why") {
        if (waiting.isEmpty()) Lead("Nothing is waiting.")
        for (alert in waiting) WaitingAlert(m, alert)
        Gap(20.dp)
        Fold("Alerts Kere left out") { OldAlerts(m, AlertResult.IGNORED) }
        Fold("Alerts about the same payment") { OldAlerts(m, AlertResult.MERGED) }
        Gap()
        Hint("The text of an alert is deleted after 120 days.")
    }
}

@Composable
private fun WaitingAlert(m: KereModel, alert: AlertRecord) {
    val amount = alert.draft?.paise
    NoteBox {
        AlertText(m, alert)
        if (amount == null) Hint("Kere could not read an amount. If you add it by hand, tap “Not a payment” here afterwards.")
        Choices(listOf(if (amount != null) "It is a payment" else "Add it by hand", "Not a payment")) { picked ->
            when {
                picked == 1 -> m.change("Left out") { dismissAlert(alert.id) }
                amount != null -> m.change("${rupees(amount)} counted") { acceptAlert(alert.id, m.device.zone) }
                // The Add panel is under the pages, so they close first.
                else -> { m.closePages(); m.show(Panel.Add) }
            }
        }
    }
}

/** Where an alert came from, its words as received, and why Kere treated it as it did. */
@Composable
private fun AlertText(m: KereModel, alert: AlertRecord) {
    Hint("${m.store.alertSource(alert)}, ${alertTime(alert.at, m.device.zone, m.today)}")
    T(alert.body.ifBlank { "The text was deleted after 120 days." }, Type.label)
    if (alert.reason.isNotEmpty()) Hint(alert.reason)
}

/** Alerts that are settled, newest first. Long lists stop at 40. */
@Composable
private fun OldAlerts(m: KereModel, result: AlertResult) {
    val all = m.store.alerts.filter { it.result == result }.sortedByDescending { it.at }
    if (all.isEmpty()) return Hint("None.")
    Hint(if (all.size > 40) "${all.size} alerts. The newest 40 are shown." else count(all.size, "alert"))
    for (alert in all.take(40)) NoteBox { AlertText(m, alert) }
}

// ── Places ──

@Composable
private fun PlaceSettingsPage(m: KereModel) {
    val ask = placeAsk(m)
    val on = m.store.settings.trackPlaces
    PageFrame(m, "Places") {
        Toggle("Save where I pay", on) { want -> if (want) ask.turnOn() else m.edit { withSettings { copy(trackPlaces = false) } } }
        if (on || ask.stuck) PlaceAccessNote(m, ask) else Hint("Off. Payments are counted without a place.")
        PlaceLimits()
        H2("Saved places")
        SavedPlaces(m)
        H2("Map pictures come from")
        MapAddress(m)
    }
}

@Composable
private fun SavedPlaces(m: KereModel) {
    var renaming by rememberSaveable { mutableStateOf<Long?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    if (m.store.places.isEmpty()) return Hint("No places saved yet.")
    for (place in m.store.places) {
        ItemRow(m.store.describe(place), placeLine(place)) { LinkButton("Rename") { renaming = place.id; name = place.name } }
        if (renaming == place.id) {
            TextInput(name, "Such as Office", label = "New name for ${m.store.describe(place)}") { name = it }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SideButton("Save") { m.change("Place renamed") { renamePlace(place.id, name) }; renaming = null }
                LinkButton("Cancel") { renaming = null }
            }
        }
    }
    Hint("Two places with the same name become one.")
    LinkButton("Delete all saved places", bad = true) { m.change("All saved places deleted") { forgetAllPlaces() }; m.device.forget(everything = false) }
}

private fun placeLine(place: Place): String = if (place.name.isNotBlank() && place.area.isNotBlank()) "Near ${place.area}" else ""

@Composable
private fun MapAddress(m: KereModel) {
    val saved = m.store.settings.tileUrl
    var url by rememberSaveable(saved) { mutableStateOf(saved) }
    var problem by rememberSaveable { mutableStateOf("") }
    PlainField(url, "https://", Modifier.fillMaxWidth(), label = "Address of the map pictures", max = 400, keyboard = KeyboardType.Uri, oneLine = false) { url = it.trim(); problem = "" }
    Gap(6.dp)
    Hint("Kere fetches the map from this address and fills in {z}, {x} and {y}. A map service that needs a key can be used by putting the key in the address. The service sees which area you look at, and nothing else. The address stays on this phone and is left out of backups.")
    if (problem.isNotEmpty()) ProblemText(problem)
    if (url != saved) LinkButton("Save this address") {
        if (tileAddressOk(url)) m.change("Map address saved") { withSettings { copy(tileUrl = url) } }
        else problem = "That address was not saved. It must start with https:// and hold {z}, {x} and {y}."
    }
    if (saved != Settings.DEFAULT_TILES) LinkButton("Use the standard map") { m.change("Using the standard map") { withSettings { copy(tileUrl = Settings.DEFAULT_TILES) } } }
}

/** Asking Android for location, and what it answered. Shared by setup and Settings. */
internal class PlaceAsk(private val m: KereModel, val access: Checked<PlaceAccess>) {
    /** True when the last question changed nothing: the owner said no, or Android no longer shows it. */
    var stuck by mutableStateOf(false)
        private set

    /** Asks for the next step: while the app is open first, then all the time. Saving is on only if Android allows some access. */
    fun ask() {
        val before = access.value
        m.device.askPlaceAccess {
            access.refresh()
            stuck = access.value == before
            m.edit { withSettings { copy(trackPlaces = access.value != PlaceAccess.NONE) } }
        }
    }

    fun turnOn() = if (access.value == PlaceAccess.NONE) ask() else m.edit { withSettings { copy(trackPlaces = true) } }
}

@Composable
internal fun placeAsk(m: KereModel): PlaceAsk {
    val access = checkedOnResume { m.device.placeAccess() }
    return remember(access) { PlaceAsk(m, access) }
}

/** What Android allows for location right now, and the way to fix it. [offerAsk] is off where the page's own button asks. */
@Composable
internal fun PlaceAccessNote(m: KereModel, ask: PlaceAsk, offerAsk: Boolean = true) = NoteBox {
    when (ask.access.value) {
        PlaceAccess.ALWAYS -> T("Android allows location all the time", Type.label)
        PlaceAccess.WHILE_OPEN -> {
            T("Android allows location only while Kere is open", Type.label)
            Hint("Alerts arrive while Kere is closed, so most payments will have no place.")
            if (offerAsk && !ask.stuck) LinkButton("Allow all the time") { ask.ask() }
        }
        PlaceAccess.NONE -> {
            T("Android is not allowing location", Type.label)
            Hint("No places are saved. Every payment still counts.")
            if (offerAsk && !ask.stuck) LinkButton("Ask Android again") { ask.ask() }
        }
    }
    if (ask.stuck) {
        Hint("Nothing changed. If Android no longer asks, open Kere’s app page, then Permissions, then Location, and choose “Allow all the time”.")
        LinkButton("Open Kere’s app page") { m.device.openAppSettings() }
    }
}

/** The limits of saved places, said plainly. */
@Composable
internal fun PlaceLimits() {
    H2("What a place is")
    Hint("It is where your phone was, not where the shop is. Kere says “near Office”, never “at”.")
    Gap(6.dp)
    Hint("Some payments will have no place. Android limits how often a closed app gets its position, and online payments, bills and money coming in are skipped.")
    Gap(6.dp)
    Hint("To find an area name, Kere sends that position to the phone’s map service, which is usually Google’s. Nothing else is sent with it. The name is the area, not the shop.")
    Gap(6.dp)
    Hint("Exact positions are deleted after 120 days. Only the place name stays.")
}

// ── The app ──

@Composable
private fun RemindersPage(m: KereModel) {
    val s = m.store.settings
    val can = checkedOnResume { m.device.canNotify() }

    /** Saves a switch. Turning one on asks Android for notifications if they are not allowed yet. */
    fun turn(on: Boolean, change: Settings.() -> Settings) {
        m.edit { withSettings(change) }
        if (on && !can.value) m.device.askNotify { can.refresh() }
    }
    PageFrame(m, "Reminders", "They never show amounts") {
        Toggle("A bill is due tomorrow", s.remindBill) { on -> turn(on) { copy(remindBill = on) } }
        Toggle("A festival is 15 days away", s.remindFestival) { on -> turn(on) { copy(remindFestival = on) } }
        Toggle("Upload the sheet, on the 2nd", s.remindSheet) { on -> turn(on) { copy(remindSheet = on) } }
        Toggle("No backup for 30 days", s.remindBackup) { on -> turn(on) { copy(remindBackup = on) } }
        if (!can.value && remindersOn(s) > 0) NoteBox {
            T("Android is not letting Kere show notifications", Type.label)
            Hint("These reminders will not appear until that is allowed.")
            LinkButton("Open Kere’s app page") { m.device.openAppSettings() }
        }
        Gap()
        Hint("A reminder names the bill or festival and never an amount, so nothing private shows on the lock screen.")
    }
}

@Composable
private fun PrivacyPage(m: KereModel) {
    val s = m.store.settings
    PageFrame(m, "Privacy and lock") {
        if (m.device.canLock()) Toggle("Lock Kere", s.lock, "Opens with your fingerprint, face or phone PIN.") { want ->
            m.device.unlock { ok -> if (ok) { m.edit { withSettings { copy(lock = want) } }; m.device.hideInRecents(m.store.settings.hideInRecents) } else m.say("The lock was not changed, because the phone could not check it is you.") }
        } else {
            T("Lock Kere", Type.label, Modifier.padding(top = 12.dp))
            Hint("This phone has no screen lock. Set a PIN, fingerprint or face in Android’s settings first.")
        }
        Toggle("Hide Kere in recent apps", s.hideInRecents, if (s.lock) "Always hidden while the lock is on. Screenshots are blocked too." else "Other people cannot see your numbers when you switch apps. Screenshots are blocked too.") { hide ->
            m.edit { withSettings { copy(hideInRecents = hide) } }
            m.device.hideInRecents(hide)
        }
        H2("What leaves this phone")
        Steps(
            listOf(
                "A position, to find an area name" to "Only if you save where you pay. It goes to the phone’s map service, which is usually Google’s.",
                "The map area on screen" to "Only while you look at the map. The map service sees which area it sends.",
                "A position, to your map app" to "Only when you tap “Open in Maps”.",
            ),
        )
        T("Nothing else.", Type.label)
        H2("What never leaves")
        Hint("Amounts, payees, accounts and alerts. There are no ads and no tracking. Android’s cloud backup is off for Kere.")
        Hint("On this phone they are kept in one file, locked with a key that only this phone holds. A backup you save is not locked.")
    }
}

@Composable
private fun MovementPage(m: KereModel) {
    val s = m.store.settings
    PageFrame(m, "Vibration and movement") {
        Toggle("Vibrate", s.vibrate, "A short buzz when something changes.") { on -> m.edit { withSettings { copy(vibrate = on) } } }
        Toggle("Less movement", s.lessMovement, "Screens change at once. Kere also follows your phone’s own setting.") { on -> m.edit { withSettings { copy(lessMovement = on) } } }
        Gap()
        Hint("Kere makes no sounds.")
    }
}

// ── Your data ──

@Composable
private fun BackupPage(m: KereModel) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun save() {
        val store = m.store
        busy = true
        scope.launch {
            val bytes = withContext(Dispatchers.Default) { store.toBackup().encodeToByteArray() }
            busy = false
            m.device.saveFile("kere-backup-${m.today}.json", "application/json", bytes) { ok ->
                if (ok) { m.edit { withSettings { copy(lastBackupAt = m.device.now()) } }; m.say("Backup saved.") }
                else m.say("No backup was saved.")
            }
        }
    }
    PageFrame(m, "Backup", backupState(m.store.settings, m.device.zone, m.today), foot = { MainButton("Save a backup", enabled = !busy) { save() } }) {
        Lead("One file holds everything except exact positions. Keep a copy off this phone, in case you lose it.")
        T("This file is not locked. Keep it somewhere private.", Type.label)
        if (busy) Waiting("Making the file")
        Gap()
        ItemRow("Restore from a backup", "Replaces everything on this phone", more = true, onClick = { m.open("restore") })
    }
}

@Composable
private fun RestorePage(m: KereModel) {
    val scope = rememberCoroutineScope()
    var fileName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Restored?>(null) }
    fun choose() = m.device.pickFile { name, bytes ->
        if (bytes == null) {
            // An empty name means the owner backed out of the chooser.
            if (name.isNotEmpty()) { fileName = name; found = Restored.Refused("That file could not be read. Your data has not changed.") }
        } else {
            fileName = name; found = null; busy = true
            scope.launch { found = withContext(Dispatchers.Default) { readBackup(bytes.decodeToString()) }; busy = false }
        }
    }
    val ok = found as? Restored.Ok
    PageFrame(m, "Restore a backup", fileName, foot = {
        if (ok != null) MainButton("Replace with this backup", danger = true) {
            // The map address is this phone's own setting and is never taken from a file.
            val address = m.store.settings.tileUrl
            m.change("Backup restored") { ok.store.copy(settings = ok.store.settings.copy(tileUrl = address)).rollMonth(m.today) }
            m.device.hideInRecents(m.store.settings.hideInRecents)
            m.closePages()
            if (!m.store.settings.setupDone) m.open("welcome")
        }
        if (!busy && ok != null) QuietButton("Choose another file") { choose() }
        if (!busy && ok == null) MainButton(if (found == null) "Choose a file" else "Choose another file") { choose() }
    }) {
        when (val f = found) {
            null -> if (busy) Waiting("Checking the file") else Lead("Choose a Kere backup file. Kere checks the whole file before anything is replaced.")
            is Restored.Refused -> { Lead("This file cannot be used."); ProblemText(f.reason) }
            is Restored.Ok -> BackupHolds(f.store, m.today)
        }
    }
}

@Composable
private fun BackupHolds(store: Store, today: LocalDate) {
    Lead("This file can be read. It holds:")
    KeyValue("Payments", store.payments.size.toString())
    if (store.payments.isNotEmpty()) {
        KeyValue("From", plainDay(store.payments.minOf { it.date }, today))
        KeyValue("To", plainDay(store.payments.maxOf { it.date }, today))
    }
    KeyValue("Bills", store.bills.count { it.active }.toString())
    KeyValue("Accounts", store.accounts.size.toString())
    Gap()
    ProblemText("Everything on this phone now will be replaced.")
    Hint("Exact positions are not in a backup, so saved places come back by name only.")
}

@Composable
private fun ExportPage(m: KereModel) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val places = m.store.settings.exportPlaces

    /** Makes a sheet off the main thread, then lets the owner choose where it goes. */
    fun save(name: String, make: () -> ByteArray) {
        busy = true
        scope.launch {
            val bytes = withContext(Dispatchers.Default) { make() }
            busy = false
            m.device.saveFile(name, XLSX, bytes) { ok -> m.say(if (ok) "File saved." else "No file was saved.") }
        }
    }
    val store = m.store
    PageFrame(m, "Export to Excel", foot = {
        MainButton("Save the file", enabled = !busy && store.payments.isNotEmpty()) { save("kere-payments-${m.today}.xlsx") { store.exportXlsx(places) } }
        QuietButton("Save an empty sheet to fill in") { if (!busy) save("kere-sheet.xlsx") { templateXlsx(m.today) } }
    }) {
        Lead(
            if (store.payments.isEmpty()) "No payments to export yet."
            else "All ${count(store.payments.size, "payment")}, in the same columns as the sheet you upload, with category and note.",
        )
        Toggle("Include place names", places, "Exact positions are never included.") { on -> m.edit { withSettings { copy(exportPlaces = on) } } }
        if (busy) Waiting("Making the file")
        Gap()
        Hint("The empty sheet has the five columns Kere reads, with two example rows that are skipped when you upload it.")
    }
}

@Composable
private fun DeletePage(m: KereModel) {
    var typed by rememberSaveable { mutableStateOf("") }
    PageFrame(m, "Delete everything", foot = {
        MainButton("Delete everything", enabled = typed == "DELETE", danger = true) {
            // Nothing is left behind: not a file put aside, a saved map picture, or a reminder on the screen.
            m.wipe()
            m.device.hideInRecents(m.store.settings.hideInRecents)
            m.say("Everything was deleted from this phone.")
            m.closePages()
            m.go(Tab.HOME)
            m.open("welcome")
        }
    }) {
        Lead("This removes ${count(m.store.payments.size, "payment")}, your bills, festivals, accounts, places and settings from this phone. It cannot be undone.")
        Hint("Save a backup first if you may want them again.")
        LinkButton("Save a backup") { m.open("backup") }
        Label("Type DELETE to confirm")
        PlainField(typed, "DELETE", Modifier.fillMaxWidth(), label = "Type DELETE to confirm", max = 6, caps = KeyboardCapitalization.Characters) { typed = it }
    }
}

// ── Parts shared by setup and Settings ──

/** Something checked on the phone, such as a permission. It is checked again whenever the screen returns to the front. */
internal class Checked<T>(private val read: () -> T) {
    var value by mutableStateOf(read())
        private set

    fun refresh() { value = read() }
}

@Composable
internal fun <T> checkedOnResume(read: () -> T): Checked<T> {
    val checked = remember { Checked(read) }
    LifecycleResumeEffect(checked) {
        checked.refresh()
        onPauseOrDispose { }
    }
    return checked
}

/** Changes the settings and nothing else. */
internal fun Store.withSettings(change: Settings.() -> Settings): Store = copy(settings = settings.change())

/** Rupee digits as typed, for a field that starts from a saved amount. */
internal fun rupeeDigits(paise: Long?): String = paise?.takeIf { it > 0 }?.let { (it / 100).toString() } ?: ""

internal fun paiseFrom(digits: String): Long = (digits.toLongOrNull() ?: 0) * 100

private val DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val DAY_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** "7 April", with the year when it is not this one. */
internal fun plainDay(date: LocalDate, today: LocalDate): String = date.format(if (date.year == today.year) DAY else DAY_YEAR)

/** "today", "yesterday" or "12 days ago". */
private fun daysAgo(at: Long, zone: ZoneId, today: LocalDate): String =
    when (val days = ChronoUnit.DAYS.between(dateOf(at, zone), today)) {
        0L -> "today"
        1L -> "yesterday"
        else -> "$days days ago"
    }

/** "Today, 8:40 pm" or "16 January, 11:05 am". */
internal fun alertTime(at: Long, zone: ZoneId, today: LocalDate): String {
    val time = java.time.Instant.ofEpochMilli(at).atZone(zone)
    val day = if (time.toLocalDate() == today) "Today" else plainDay(time.toLocalDate(), today)
    return "$day, ${time.format(CLOCK).lowercase()}"
}

/** The app that sent an alert, by the name the owner knows. */
internal fun Store.alertSource(alert: AlertRecord): String =
    sources.find { it.packageName == alert.packageName }?.label ?: alert.sender.ifBlank { "An app" }

/** Something that went wrong or needs care, in words and in the warning colour. */
@Composable
internal fun ProblemText(text: String) = T(text, Type.label, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = warnOnGround())

/** A plain field for what the shared text field does not cover: digits, capitals and long addresses. */
@Composable
internal fun PlainField(
    value: String, placeholder: String, modifier: Modifier = Modifier, label: String = placeholder, max: Int = 60,
    keyboard: KeyboardType = KeyboardType.Text, caps: KeyboardCapitalization = KeyboardCapitalization.None, oneLine: Boolean = true, onChange: (String) -> Unit,
) {
    val style = Type.body.copy(fontSize = 18.sp, color = onGround())
    BasicTextField(
        value = value,
        onValueChange = { typed -> onChange((if (keyboard == KeyboardType.Number) typed.filter(Char::isDigit) else typed).take(max)) },
        modifier = modifier.heightIn(min = 52.dp).background(wellOnGround(), Poured).padding(horizontal = 18.dp, vertical = if (oneLine) 0.dp else 12.dp).semantics { contentDescription = label },
        textStyle = style, singleLine = oneLine, cursorBrush = SolidColor(goOnGround()),
        keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = keyboard, imeAction = ImeAction.Done),
        decorationBox = { inner ->
            Box(Modifier.heightIn(min = if (oneLine) 52.dp else 28.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) T(placeholder, style, color = softOnGround())
                inner()
            }
        },
    )
}

/** A switch without words of its own, for the end of a row that already names it. */
@Composable
private fun SmallSwitch(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val knob by animateDpAsState(if (on) 26.dp else 4.dp, landing(), label = "knob")
    Box(
        Modifier.size(62.dp, 48.dp).press(role = Role.Switch) { onChange(!on) }.semantics { contentDescription = label; stateDescription = if (on) "On" else "Off" },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(Modifier.size(54.dp, 32.dp).background(if (on) Ink.green else Ink.off, CircleShape)) {
            Box(Modifier.offset(x = knob, y = 4.dp).size(24.dp).background(Color.White, CircleShape))
        }
    }
}

/** Whether Android's own battery limit is off for Kere. Makers add limits of their own that cannot be read. */
@Composable
internal fun BatteryState(free: Boolean) = NoteBox {
    T(if (free) "Android is not limiting Kere’s battery use" else "Android may stop Kere to save battery", Type.label)
    Hint(if (free) "Your phone’s maker may still have its own limit. The steps below turn that off." else "Allow Kere to run in the background, then follow the steps for your phone.")
}

/** The battery steps for this phone's maker. They are from general knowledge. */
@Composable
internal fun BatterySteps(m: KereModel) {
    val (maker, steps) = batterySteps(m.device.brand())
    H2(if (maker.isEmpty()) "On this phone" else "On $maker phones")
    Steps(steps.map { it to "" })
    Hint("The names and the order can differ with the version of Android on your phone.")
    LinkButton("Open Kere’s app page") { m.device.openAppSettings() }
}

private fun batterySteps(brand: String): Pair<String, List<String>> = when (brand) {
    "samsung" -> "Samsung" to listOf("Settings, then Battery", "Background usage limits", "Never sleeping apps, then add Kere")
    "xiaomi", "redmi", "poco" -> "Xiaomi, Redmi and Poco" to listOf("Settings, then Apps, then Kere", "Turn on Autostart", "Battery saver: No restrictions")
    "oneplus", "oppo", "realme" -> "OnePlus, Oppo and Realme" to listOf("Settings, then Apps, then Kere", "Battery usage", "Allow background activity")
    "vivo", "iqoo" -> "Vivo and iQOO" to listOf("Settings, then Battery", "Background power use", "Allow Kere")
    else -> "" to listOf("Settings, then Apps, then Kere", "App battery usage", "Unrestricted")
}
