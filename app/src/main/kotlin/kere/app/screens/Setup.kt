package kere.app.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kere.app.KereModel
import kere.app.Page
import kere.app.PlaceAccess
import kere.app.data.UNKNOWN
import kere.app.ui.Fold
import kere.app.ui.Gap
import kere.app.ui.H2
import kere.app.ui.Hint
import kere.app.ui.ItemRow
import kere.app.ui.KeyValue
import kere.app.ui.Label
import kere.app.ui.Lead
import kere.app.ui.LinkButton
import kere.app.ui.MainButton
import kere.app.ui.MoneyField
import kere.app.ui.NoteBox
import kere.app.ui.PageFrame
import kere.app.ui.QuietButton
import kere.app.ui.Steps
import kere.app.ui.T
import kere.app.ui.TextInput
import kere.app.ui.Toggle
import kere.app.ui.Type
import kere.app.ui.Waiting
import kere.app.ui.colour
import kere.app.ui.landing
import kere.money.AlertRecord
import kere.money.AlertResult
import kere.money.Category
import kere.money.Festival
import kere.money.FestivalLine
import kere.money.MonthState
import kere.money.Origin
import kere.money.Payment
import kere.money.Store
import kere.money.addManual
import kere.money.count
import kere.money.ordinal
import kere.money.rupees
import kere.money.saveBill
import kere.money.saveFestival
import kere.money.setPlan
import kere.money.stopBill
import kere.money.update
import kere.money.ym
import java.time.LocalDate
import java.time.ZoneId

private val SETUP = listOf(
    "welcome", "alerts-access", "keep-running", "bank-emails", "set-income", "set-savings",
    "set-bills", "set-festivals", "spent-so-far", "set-places", "set-lock", "test-payment", "all-set",
)
private const val BEFORE_KERE = "Spent before Kere"

fun isSetupPage(id: String): Boolean = id in SETUP

/** One step of first-time setup. Each step opens the next one above it, so Back goes to the step before. */
@Composable
fun SetupPage(m: KereModel, page: Page) {
    when (page.id) {
        "welcome" -> Welcome(m)
        "alerts-access" -> AlertsAccess(m)
        "keep-running" -> KeepRunning(m)
        "bank-emails" -> BankEmails(m)
        "set-income" -> SetIncome(m)
        "set-savings" -> SetSavings(m)
        "set-bills" -> SetBills(m)
        "set-festivals" -> SetFestivals(m)
        "spent-so-far" -> SpentSoFar(m)
        "set-places" -> SetPlaces(m)
        "set-lock" -> SetLock(m)
        "all-set" -> AllSet(m)
        else -> TestPayment(m)
    }
}

/**
 * The frame the steps share: the bar that fills as setup goes on, and the buttons at the bottom.
 * A step opened again after setup is a page by itself, without the bar.
 */
@Composable
private fun Step(m: KereModel, id: String, title: String, foot: @Composable ColumnScope.() -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val step = SETUP.indexOf(id) + 1
    if (m.store.settings.setupDone) PageFrame(m, title, foot = foot, body = body)
    else PageFrame(m, title, "Setting up, $step of ${SETUP.size}", progress = step / SETUP.size.toFloat(), back = step > 1, foot = foot, body = body)
}

/** Moves on to the next step. After setup, a step that was opened by itself simply closes. */
private fun KereModel.after(id: String) = if (store.settings.setupDone) back() else open(SETUP[SETUP.indexOf(id) + 1])

@Composable
private fun Welcome(m: KereModel) = Step(m, "welcome", "Welcome to Kere", foot = {
    MainButton("Set up Kere") { m.after("welcome") }
    if (!m.store.settings.setupDone) QuietButton("I have a backup from before") { m.open("restore") }
}) {
    Lead("One number tells you how much you can still spend this month.")
    Steps(
        listOf(
            "Kere reads your payment alerts" to "The ones your phone already gets, so there is nothing to type in.",
            "It keeps aside savings, bills and festivals" to "What is left is the number.",
            "Once a month, your sheet checks it" to "You upload the rows from your statements.",
        ),
    )
    H2("It starts from today")
    Hint("Kere has read nothing yet, and it cannot see alerts or messages from before now. Setup asks what you have spent this month so far.")
    H2("Your money stays on this phone")
    Hint("Only a location goes online, for the map and place names, and only if you allow it. If you remove Kere, everything it holds is removed with it.")
    Gap(18.dp)
    T("Setup takes about five minutes.", Type.label)
    Hint("Kere asks for one thing at a time, and says why. Most steps can be left for later.")
}

@Composable
private fun AlertsAccess(m: KereModel) {
    val allowed = checkedOnResume { m.device.alertsAllowed() }
    Step(m, "alerts-access", "Read payment alerts", foot = {
        if (allowed.value) MainButton("Continue") { m.after("alerts-access") }
        else {
            MainButton("Open Android’s settings") { m.device.openAlertAccess() }
            QuietButton("Do this later") { m.after("alerts-access") }
        }
    }) {
        Lead("Kere needs to see notifications, so it can count each payment by itself.")
        NoteBox {
            T(if (allowed.value) "Kere can read payment alerts" else "Kere cannot read payment alerts yet", Type.label)
            Hint(if (allowed.value) "It is on." else "In Android’s list, find Kere and turn it on. Then come back.")
        }
        Gap()
        Hint("It looks only for payments. Codes and OTP messages are never saved.")
        Fold("The switch is grey") {
            Steps(listOf("Open Settings, then Apps, then Kere." to "", "Tap the three dots at the top right." to "", "Tap “Allow restricted settings”, then come back." to ""))
            LinkButton("Open Kere’s app page") { m.device.openAppSettings() }
        }
    }
}

@Composable
private fun KeepRunning(m: KereModel) {
    val free = checkedOnResume { m.device.batteryUnrestricted() }
    Step(m, "keep-running", "Keep Kere running", foot = {
        if (free.value) MainButton("I have done this") { m.after("keep-running") }
        else {
            MainButton("Open battery settings") { m.device.openBatterySettings() }
            QuietButton("Do this later") { m.after("keep-running") }
        }
    }) {
        Lead("Some phones close apps to save battery. Then Kere misses payments.")
        BatteryState(free.value)
        BatterySteps(m)
    }
}

@Composable
private fun BankEmails(m: KereModel) = Step(m, "bank-emails", "Turn on bank emails", foot = {
    MainButton("I have done this") { m.after("bank-emails") }
    QuietButton("Do this later") { m.after("bank-emails") }
}) {
    Lead("Banks have stopped sending SMS for many small payments. Emails fill the gap.")
    Steps(listOf("In your bank’s app, turn on email alerts for every payment." to "", "In Gmail, turn on notifications for all new mail." to ""))
    Hint("HDFC stops SMS for UPI payments of ₹500 or less, and ICICI for all electronic payments.")
    Gap(6.dp)
    Hint("Kere reads the notification that Gmail shows. It never opens your mail.")
}

@Composable
private fun SetIncome(m: KereModel) {
    var typed by rememberSaveable { mutableStateOf(rupeeDigits(m.store.plan(m.today.ym)?.incomePaise)) }
    Step(m, "set-income", "Your monthly income", foot = {
        MainButton("Continue", enabled = typed.isNotEmpty()) {
            m.edit { setPlan(m.today.ym, incomePaise = paiseFrom(typed)) }
            m.after("set-income")
        }
    }) {
        Label("What comes in each month, after tax")
        MoneyField(typed, "Income each month, in rupees") { typed = it }
        Gap()
        Hint("You can change it any time. Kere needs this to work out what you can spend.")
    }
}

@Composable
private fun SetSavings(m: KereModel) {
    val plan = m.store.plan(m.today.ym)
    var typed by rememberSaveable { mutableStateOf(rupeeDigits(plan?.savingsPaise)) }
    Step(m, "set-savings", "What you want to save", foot = {
        MainButton("Continue") {
            m.edit { setPlan(m.today.ym, savingsPaise = paiseFrom(typed)) }
            m.after("set-savings")
        }
        QuietButton("Skip") { m.after("set-savings") }
    }) {
        Label("Keep aside each month")
        MoneyField(typed, "Savings each month, in rupees") { typed = it }
        Gap()
        Hint("Kere takes this off first. It never moves any money.")
        AfterSavings(plan?.incomePaise ?: 0, paiseFrom(typed))
    }
}

/** What income leaves once savings are kept aside. Below 0 when the savings are larger. */
private fun leftAfterSavings(incomePaise: Long, savingsPaise: Long): Long = incomePaise - savingsPaise

@Composable
internal fun AfterSavings(incomePaise: Long, savingsPaise: Long) {
    if (incomePaise <= 0) return
    val left = leftAfterSavings(incomePaise, savingsPaise)
    Gap()
    if (left >= 0) KeyValue("Left for bills and spending", rupees(left), strong = true)
    else ProblemText("That is ${rupees(left)} more than your income.")
}

@Composable
private fun SetBills(m: KereModel) {
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf("") }
    var problem by rememberSaveable { mutableStateOf("") }
    val typing = name.isNotBlank() || amount.isNotEmpty() || day.isNotEmpty()

    /** Saves the bill being typed. False when something about it is missing. */
    fun add(): Boolean {
        problem = billProblem(name, amount, day)
        if (problem.isNotEmpty()) return false
        m.edit { saveBill(null, name, paiseFrom(amount), day.toInt(), 1, "", m.today) }
        name = ""; amount = ""; day = ""
        return true
    }
    Step(m, "set-bills", "Bills you pay every month", foot = {
        MainButton("Continue") { if (!typing || add()) m.after("set-bills") }
        if (m.month.bills.isEmpty() && !typing) QuietButton("Skip") { m.after("set-bills") }
    }) {
        Hint("Rent, EMI, electricity, phone. Kere keeps this money aside for you.")
        BillList(m)
        H2("Add a bill")
        TextInput(name, "Such as Rent", label = "Name of the bill") { name = it }
        Label("Amount")
        MoneyField(amount, "Amount of the bill, in rupees", small = true) { amount = it }
        Label("Due on day")
        PlainField(day, "1 to 31", Modifier.fillMaxWidth(), label = "Due on day of the month", max = 2, keyboard = KeyboardType.Number) { day = it }
        Hint("In short months, the last day is used. Bills that come less often can be changed later, in Bills.")
        if (problem.isNotEmpty()) ProblemText(problem)
        LinkButton("Add this bill") { add() }
    }
}

/** What stops a typed bill from being saved, in plain words, or nothing. */
private fun billProblem(name: String, amount: String, day: String): String = when {
    name.isBlank() -> "Give the bill a name. Nothing was added."
    amount.isEmpty() -> "Give the bill an amount. Nothing was added."
    (day.toIntOrNull() ?: 0) !in 1..31 -> "The due day must be from 1 to 31. Nothing was added."
    else -> ""
}

/** All of this month's bills together. */
private fun billsTotal(month: MonthState): Long = month.bills.sumOf { it.paise }

private fun every(months: Int): String = when (months) { 1 -> "every month"; 12 -> "every year"; else -> "every $months months" }

@Composable
private fun BillList(m: KereModel) {
    val bills = m.month.bills
    if (bills.isEmpty()) return Hint("No bills yet.")
    for (line in bills) {
        ItemRow(line.bill.name, "On the ${ordinal(line.bill.dueDay)}, ${every(line.bill.everyMonths)}", rupees(line.paise)) {
            LinkButton("Remove") { m.change("${line.bill.name} removed") { stopBill(line.bill.id, m.today) } }
        }
    }
    KeyValue("Bills this month", rupees(billsTotal(m.month)), total = true)
}

@Composable
private fun SetFestivals(m: KereModel) = Step(m, "set-festivals", "Festivals you plan for", foot = {
    MainButton("Continue") { m.after("set-festivals") }
    if (m.month.festivals.isEmpty()) QuietButton("Skip") { m.after("set-festivals") }
}) {
    Hint("Turn on the ones that matter and give each a target. Kere spreads it over the months before.")
    val lines = m.month.festivals.associateBy { it.festival.id }
    for (f in m.store.festivals.sortedBy { it.day }) FestivalChoice(m, f, lines[f.id])
}

@Composable
private fun FestivalChoice(m: KereModel, f: Festival, line: FestivalLine?) {
    if (f.date < m.today) return ItemRow(f.name, "${plainDay(f.date, m.today)}. This year’s is over")
    Toggle(f.name, f.active, sub = listOf(plainDay(f.date, m.today), f.note).filter { it.isNotEmpty() }.joinToString(". ")) { on ->
        m.edit { saveFestival(f.id, f.name, f.date, f.targetPaise, on, m.today) }
    }
    if (!f.active) return
    MoneyField(rupeeDigits(f.targetPaise), "Target for ${f.name}, in rupees", small = true) { typed ->
        m.edit { saveFestival(f.id, f.name, f.date, paiseFrom(typed), true, m.today) }
    }
    Gap(6.dp)
    Hint(shareText(line))
    Gap()
}

/** What a festival takes from this month, in words. */
private fun shareText(line: FestivalLine?): String =
    if (line == null || line.sharePaise <= 0) "Give it a target: what you expect to spend on it."
    else "${rupees(line.sharePaise)} kept aside this month. The target is spread over ${count(line.monthsLeft, "month")}."

@Composable
private fun SpentSoFar(m: KereModel) {
    val first = m.today.dayOfMonth == 1
    var typed by rememberSaveable { mutableStateOf(rupeeDigits(m.store.spentBefore(m.today)?.paise)) }
    Step(m, "spent-so-far", "Spent so far this month", foot = {
        if (typed.isEmpty() && first) MainButton("Nothing yet") { m.after("spent-so-far") }
        else {
            MainButton("Continue", enabled = typed.isNotEmpty()) {
                m.edit { setSpentBefore(paiseFrom(typed), m.today, m.device.now(), m.device.zone) }
                m.after("spent-so-far")
            }
            QuietButton("Skip") { m.after("spent-so-far") }
        }
    }) {
        Lead("About how much have you spent this month already, on things other than bills?")
        MoneyField(typed, "Spent so far this month, in rupees") { typed = it }
        Gap()
        Hint(if (first) "Today is the 1st, so there may be nothing yet." else "A rough figure is fine.")
        Hint("Kere counts it once, as “$BEFORE_KERE” in Payments, and leaves it out of the daily estimate.")
    }
}

/** The one rough payment that stands for spending before setup, if the owner gave it. */
private fun Store.spentBefore(today: LocalDate): Payment? =
    payments.find { it.origin == Origin.MANUAL && it.oneTime && it.payee == BEFORE_KERE && it.ym == today.ym }

/**
 * Saves the rough figure as one payment on the 1st, as the spec says, so today's share starts from what is really left.
 * Asking twice changes the amount and never adds a second one.
 */
private fun Store.setSpentBefore(paise: Long, today: LocalDate, now: Long, zone: ZoneId): Store {
    spentBefore(today)?.let { old -> return update(old.id) { it.copy(paise = paise) } }
    val first = today.withDayOfMonth(1)
    val at = if (first == today) now else first.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    val id = nextId
    return addManual(paise, BEFORE_KERE, Category.OTHER, first, at, fromCash = false).update(id) { it.copy(oneTime = true) }
}

@Composable
private fun SetPlaces(m: KereModel) {
    val ask = placeAsk(m)
    val on = m.store.settings.trackPlaces && ask.access.value != PlaceAccess.NONE
    Step(m, "set-places", "Save where you pay?", foot = {
        when {
            !on -> {
                MainButton("Turn it on") { ask.turnOn() }
                QuietButton("Not now") { m.edit { withSettings { copy(trackPlaces = false) } }; m.after("set-places") }
            }
            ask.access.value == PlaceAccess.WHILE_OPEN -> {
                MainButton("Allow all the time") { ask.ask() }
                QuietButton("Continue without it") { m.after("set-places") }
            }
            else -> MainButton("Continue") { m.after("set-places") }
        }
    }) {
        Lead("Kere can note where your phone is when a payment alert arrives. Then it can ask better questions.")
        if (on || ask.stuck) PlaceAccessNote(m, ask, offerAsk = false)
        PlaceLimits()
        H2("Android will ask twice")
        Steps(
            listOf(
                "While using the app" to "Keep “Precise” on, or Kere cannot tell one shop from another.",
                "Allow all the time" to "Alerts arrive while Kere is closed, so it needs this to work.",
            ),
        )
        Hint("You can say no. Every payment still counts.")
    }
}

/** The password is offered during setup, because a money app is best locked before anything is in it. */
@Composable
private fun SetLock(m: KereModel) {
    val on = m.gate.on
    Step(m, "set-lock", "Lock Kere?", foot = {
        if (on) MainButton("Continue") { m.after("set-lock") }
        else {
            MainButton("Set a password") { m.open("password") }
            QuietButton("Not now") { m.after("set-lock") }
        }
    }) {
        Lead("Anyone who can open this phone can open Kere. A password of its own stops that.")
        if (on) {
            Landing {
                NoteBox {
                    T("Kere is locked with your password", Type.label)
                    Hint("It asks each time it opens.")
                }
                FingerprintSwitch(m)
            }
        } else {
            Steps(
                listOf(
                    "A password only for Kere" to "Not your phone PIN. Someone who knows the PIN still cannot open Kere.",
                    "Then your fingerprint or face, if you like" to "So you do not type it each time.",
                ),
            )
            T("Kere cannot show the password or reset it.", Type.label)
            Hint("If you forget it, the only way back in is to delete everything on this phone and restore a backup.")
        }
        Gap()
        Hint("You can set, change or turn this off later in Settings, under Privacy and lock.")
    }
}

@Composable
private fun TestPayment(m: KereModel) {
    val opened = rememberSaveable { m.device.now() }
    val reading = checkedOnResume { m.device.alertsAllowed() }
    val arrived = m.store.alerts.filter { it.at >= opened }.sortedByDescending { it.at }.take(5)
    val counted = arrived.any { it.result == AlertResult.COUNTED || it.result == AlertResult.MERGED }
    Step(m, "test-payment", "Try it once", foot = {
        MainButton(if (m.store.settings.setupDone) "Done" else if (counted) "Continue" else "Continue without trying") { m.after("test-payment") }
    }) {
        Lead("Make a small payment, such as ₹10 to someone, or wait for your next one. What arrives will show here.")
        when {
            !reading.value -> {
                NoteBox {
                    T("Kere cannot read payment alerts yet", Type.label)
                    Hint("Nothing can show here until that is turned on.")
                    LinkButton("Open Android’s settings") { m.device.openAlertAccess() }
                }
            }
            arrived.isEmpty() -> {
                Waiting("Waiting for an alert")
                Hint("It can take a minute. You can go on now: Kere keeps reading after this.")
            }
            else -> for (alert in arrived) key(alert.id) { Landing { Arrived(m, alert) } }
        }
    }
}

/** The last step: where things are, so the first look at Home makes sense. */
@Composable
private fun AllSet(m: KereModel) {
    val reading = checkedOnResume { m.device.alertsAllowed() }
    Step(m, "all-set", "Kere is ready", foot = {
        MainButton("Go to Home") {
            m.edit { withSettings { copy(setupDone = true, startedDay = startedDay ?: m.today.toEpochDay()) } }
            m.closePages()
        }
    }) {
        Lead(if (reading.value) "From now on, each payment alert is counted by itself." else "Kere cannot read payment alerts yet. Until you turn that on, add payments by hand.")
        H2("Where things are", top = 10.dp)
        Steps(
            listOf(
                "Home" to "The number on top is what you can still spend this month. Savings, bills and festivals are already taken off.",
                "Spending" to "Where the money went, by category or by place.",
                "Bills" to "What is still due, what is paid, and the next festival.",
                "Payments" to "Every payment. Add cash here, and upload your sheet once a month.",
            ),
        )
        H2("When Kere is not sure")
        Hint("It asks on Home, with one question and a few answers to tap. Nothing is counted wrongly in the meantime.")
        H2("To change anything")
        Hint("Settings is the round button at the top right of every tab.")
    }
}

/** Lets what has just arrived settle into place with a spring, or simply appear when movement is reduced. */
@Composable
private fun Landing(content: @Composable ColumnScope.() -> Unit) {
    val size = remember { Animatable(0.86f) }
    val spring = landing<Float>()
    LaunchedEffect(Unit) { size.animateTo(1f, spring) }
    Column(Modifier.graphicsLayer { scaleX = size.value; scaleY = size.value; alpha = ((size.value - 0.86f) / 0.1f).coerceIn(0f, 1f) }, content = content)
}

/** One alert that came during the test, with what Kere made of it. */
@Composable
private fun Arrived(m: KereModel, alert: AlertRecord) {
    val from = "${m.store.alertSource(alert)}, ${alertTime(alert.at, m.device.zone, m.today)}"
    val payment = alert.paymentId?.let(m.store::payment)
    if (payment != null && alert.result != AlertResult.REVIEW && alert.result != AlertResult.IGNORED) {
        ItemRow(paymentTitle(payment), from, dot = payment.category.colour())
        T(readText(payment, m.store.account(payment.accountId) != null), Type.label)
        if (alert.result == AlertResult.MERGED) Hint("Another alert told Kere about the same payment. It is counted once.")
        return
    }
    NoteBox {
        Hint(from)
        T(alert.body.ifBlank { "No text was kept." }, Type.label)
        if (alert.reason.isNotEmpty()) Hint(alert.reason)
        Hint(if (alert.result == AlertResult.REVIEW) "It is not counted yet. It waits in Settings, under Alerts to check." else "Kere left this one out.")
    }
}

private fun paymentTitle(p: Payment): String =
    if (p.payee == UNKNOWN) "${rupees(p.paise)}, payee not read" else "${rupees(p.paise)} ${if (p.out) "to" else "from"} ${p.payee}"

/** Says only what was really read from the alert. */
private fun readText(p: Payment, hasAccount: Boolean): String {
    val read = listOfNotNull("the amount", "the payee".takeIf { p.payee != UNKNOWN }, "your account".takeIf { hasAccount })
    val list = if (read.size == 1) read[0] else read.dropLast(1).joinToString(", ") + " and " + read.last()
    return "It works. Kere read $list."
}
