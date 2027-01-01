package kere.app.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kere.app.KereModel
import kere.app.MapAt
import kere.app.Panel
import kere.app.Tab
import kere.app.data.lastAlertAt
import kere.app.data.waitingAlerts
import kere.app.ui.FillBar
import kere.app.ui.FlowSlider
import kere.app.ui.Gap
import kere.app.ui.H2
import kere.app.ui.Head
import kere.app.ui.Hint
import kere.app.ui.Ink
import kere.app.ui.ItemRow
import kere.app.ui.LinkButton
import kere.app.ui.LocalCalm
import kere.app.ui.MainButton
import kere.app.ui.MoneyField
import kere.app.ui.NoteBox
import kere.app.ui.Pair2
import kere.app.ui.Pills
import kere.app.ui.SideButton
import kere.app.ui.T
import kere.app.ui.Tell
import kere.app.ui.TextInput
import kere.app.ui.Type
import kere.app.ui.colour
import kere.app.ui.goOnGround
import kere.app.ui.onGround
import kere.app.ui.press
import kere.app.ui.warnOnGround
import kere.money.BillLine
import kere.money.Category
import kere.money.CategoryTotal
import kere.money.DAY_MS
import kere.money.FestivalLine
import kere.money.Kind
import kere.money.MonthState
import kere.money.Payment
import kere.money.Place
import kere.money.Store
import kere.money.asideQuestions
import kere.money.count
import kere.money.describe
import kere.money.key
import kere.money.monthName
import kere.money.openQuestions
import kere.money.pastMonths
import kere.money.rupees
import kere.money.setBillPaid
import kere.money.ym
import java.time.LocalDate
import kotlin.math.sqrt

// ── The number on top ──

fun head(m: KereModel): Head = when (val panel = m.panel) {
    is Panel.Cat -> categoryHead(m.month, panel.category, m.cut)
    is Panel.PlaceAt -> Head(
        m.paymentsAt(panel.id).sumOf { it.paise },
        when (panel.id) { Panel.ONLINE -> "spent online this month"; Panel.NO_PLACE -> "with no place saved"; else -> "spent here this month" },
    )
    Panel.Add -> addHead(m)
    else -> when (m.tab) {
        Tab.HOME -> homeHead(m)
        Tab.SPENDING -> spendingHead(m)
        Tab.BILLS -> billsHead(m.month)
        Tab.PAYMENTS -> paymentsHead(m)
    }
}

private fun homeHead(m: KereModel): Head {
    val s = m.month
    return when {
        m.noIncome() -> Head(s.spentPaise, "spent so far")
        m.ghost in 1..s.roomPaise -> Head(s.roomPaise - m.ghost, "would be left")
        s.roomPaise < 0 -> Head(s.roomPaise, "over for ${monthName(s.month)}")
        else -> Head(s.roomPaise, leftWords(s))
    }
}

/** "left for 13 days. ₹1,284 for today", or less when there is no daily figure to give. */
private fun leftWords(s: MonthState): String {
    val today = s.todayPaise
    return when {
        s.daysLeft == 1 -> "left for today"
        today == null -> "left for ${count(s.daysLeft, "day")}"
        today >= 0 -> "left for ${count(s.daysLeft, "day")}. ${rupees(today)} for today"
        else -> "left for ${count(s.daysLeft, "day")}. ${rupees(today)} over for today"
    }
}

private fun spendingHead(m: KereModel): Head {
    val s = m.month
    return when {
        s.spentPaise < 0 -> Head(s.spentPaise, "more came back than was spent")
        m.noIncome() -> Head(s.spentPaise, "spent so far")
        s.poolPaise <= 0 -> Head(s.spentPaise, "spent in ${monthName(s.month)}")
        else -> Head(s.spentPaise, "spent of ${rupees(s.poolPaise)}")
    }
}

private fun billsHead(s: MonthState): Head {
    val due = s.bills.count { !it.paid }
    return Head(s.fixedDuePaise, when { s.bills.isEmpty() -> "due. No bills yet"; due == 0 -> "due. All bills are paid"; else -> "due in ${count(due, "bill")}" })
}

/** The total of what is listed. With nothing typed or picked it covers this month only, and says so. */
private fun paymentsHead(m: KereModel): Head {
    val all = m.matches()
    val monthOnly = m.find.isBlank() && m.filterNow() == ALL
    val days = m.month.month.atDay(1).toEpochDay()..m.month.month.atEndOfMonth().toEpochDay()
    val listed = if (monthOnly) all.filter { it.day in days } else all
    val paid = listed.filter { it.out && it.category.kind != Kind.NOT_SPENDING }
    val words = (if (paid.size < listed.size) "paid in " else "in ") + count(paid.size, "payment") + if (monthOnly) " this month" else ""
    return Head(paid.sumOf { it.paise }, words)
}

private fun addHead(m: KereModel): Head {
    val s = m.month
    if (m.noIncome()) return Head(s.spentPaise + m.ghost, if (m.ghost != 0L) "spent after this payment" else "spent so far")
    val after = s.roomPaise - m.ghost
    return Head(after, when { m.ghost != 0L -> "${if (after < 0) "over" else "left"} after this payment"; after < 0 -> "over now"; else -> "left now" })
}

/** The month-end estimate with the cut being tried, or the category's total while there is no estimate yet. */
private fun categoryHead(s: MonthState, category: Category, cut: Int): Head {
    val c = s.category(category)
    val forecast = s.forecastPaise
    if (c == null || forecast == null) {
        return Head(c?.spentPaise ?: 0, if (category == Category.UNCATEGORISED) "to sort this month" else "on ${category.label.lowercase()} this month")
    }
    val end = forecast - c.savedByCutPaise + c.copy(cutPercent = cut).savedByCutPaise
    return Head(end, "${if (end < 0) "short" else "left"} on ${s.daysInMonth} ${monthName(s.month)}, estimate")
}

// ── Words and lists the tabs, panels and pages share ──

/** True until the owner has said what comes in each month. */
internal fun KereModel.noIncome(): Boolean = (store.plan(month.month)?.incomePaise ?: 0L) == 0L

/** A category's name as the owner reads it: what is not sorted yet is "To sort". */
internal fun Category.said(): String = when (this) {
    Category.UNCATEGORISED -> "To sort"
    Category.UNCATEGORISED_INCOME -> "Money in, to sort"
    else -> label
}

/** "Today", "Yesterday" or "3 March", with the year when it is not this one. */
internal fun dayWords(date: LocalDate, today: LocalDate): String = when {
    date == today -> "Today"
    date == today.minusDays(1) -> "Yesterday"
    date.year == today.year -> "${date.dayOfMonth} ${monthName(date.ym)}"
    else -> "${date.dayOfMonth} ${monthName(date.ym)} ${date.year}"
}

internal val newestFirst: Comparator<Payment> = compareByDescending<Payment> { it.day }.thenByDescending { it.at }.thenByDescending { it.id }

/** This month's payments that count as spending, newest first. */
internal fun KereModel.monthSpending(): List<Payment> {
    val days = month.month.atDay(1).toEpochDay()..today.toEpochDay()
    return store.payments.filter { it.day in days && it.out && it.category.kind == Kind.CONTROLLABLE && it.billId == null && it.festivalId == null }.sortedWith(newestFirst)
}

/** Where a payment belongs in "By place": its saved place, online, or no place. */
internal fun Store.placeKey(p: Payment): Long = when {
    place(p.placeId) != null -> p.placeId!!
    p.online -> Panel.ONLINE
    else -> Panel.NO_PLACE
}

internal fun KereModel.paymentsAt(placeId: Long): List<Payment> = monthSpending().filter { store.placeKey(it) == placeId }

internal fun Store.placeTitle(placeId: Long): String = when (placeId) {
    Panel.ONLINE -> "Online"
    Panel.NO_PLACE -> "No place saved"
    else -> place(placeId)?.let(::describe) ?: "Place"
}

/** "Your phone was near Office.", for a payment or a question. */
internal fun Store.nearWords(place: Place): String =
    if (place.name.isBlank() && place.area.isBlank() && describe(place) == place.shown) "Your phone was at a place with no name yet." else "Your phone was near ${describe(place)}."

/** What is paid for most often at a place, or null when nothing there is sorted yet. */
internal fun Store.usualAt(placeId: Long): Category? =
    payments.filter { it.placeId == placeId && it.out && it.category != Category.UNCATEGORISED }.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key

private class LastSearch(val store: Store, val find: String, val filter: String, val found: List<Payment>)

/** Kept because the number on top asks again on every frame while it rolls. */
private var lastSearch: LastSearch? = null

/** The filter in use. One that no longer fits, such as "To check" with nothing left to check, counts as "All". */
private fun KereModel.filterNow(): String = when {
    store.accounts.any { it.name == filter } -> filter
    filter == TO_CHECK && store.payments.any { it.toCheck } -> filter
    else -> ALL
}

/** Every payment that fits the search words and the filter, newest first. */
internal fun KereModel.matches(): List<Payment> {
    lastSearch?.takeIf { it.store === store && it.find == find && it.filter == filter }?.let { return it.found }
    val words = find.trim().lowercase()
    val picked = filterNow()
    val account = store.accounts.find { it.name == picked }
    val toCheck = picked == TO_CHECK
    val found = store.payments.sortedWith(newestFirst).filter { p ->
        (account == null || p.accountId == account.id) && (!toCheck || p.toCheck) &&
            (words.isEmpty() || "${p.payee} ${p.category.said()} ${store.place(p.placeId)?.shown.orEmpty()} ${p.note}".lowercase().contains(words))
    }
    lastSearch = LastSearch(store, find, filter, found)
    return found
}

private const val ALL = "All"
private const val TO_CHECK = "To check"

/** A sentence whose first words are heavier, such as "Yes. It fits in today's money." */
@Composable
internal fun Strong(strong: String, rest: String, modifier: Modifier = Modifier, bad: Boolean = false) {
    val heavy = SpanStyle(fontWeight = FontWeight(700), color = if (bad) warnOnGround() else Color.Unspecified)
    BasicText(buildAnnotatedString { withStyle(heavy) { append(strong) }; append(rest) }, modifier, Type.body.copy(color = onGround()))
}

/** A map pin for a place, a bare pin when no place was saved, or a phone for payments made online. */
@Composable
internal fun PlaceMark(placeId: Long) {
    val ink = onGround()
    Canvas(Modifier.size(30.dp)) {
        val u = size.width / 24f
        val line = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (placeId == Panel.ONLINE) {
            drawRoundRect(ink, Offset(7 * u, 3 * u), Size(10 * u, 18 * u), CornerRadius(2.5f * u), style = line)
            drawLine(ink, Offset(11 * u, 17.8f * u), Offset(13 * u, 17.8f * u), line.width, StrokeCap.Round)
        } else {
            val pin = Path().apply {
                moveTo(12 * u, 21 * u); cubicTo(16.5f * u, 16 * u, 19 * u, 12.7f * u, 19 * u, 9.5f * u)
                arcTo(Rect(5 * u, 2.5f * u, 19 * u, 16.5f * u), 0f, -180f, false)
                cubicTo(5 * u, 12.7f * u, 7.5f * u, 16 * u, 12 * u, 21 * u); close()
            }
            drawPath(pin, ink, style = line)
            if (placeId != Panel.NO_PLACE) drawCircle(ink, 2.3f * u, Offset(12 * u, 9.5f * u), style = line)
        }
    }
}

/** Starts near nothing and lands at [to] when first shown, so a blot grows and a bar fills as its page arrives. */
@Composable
internal fun grown(to: Float): Float {
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { landed = true }
    return if (landed || LocalCalm.current) to else 0.04f
}

/** One payment in a list. Tapping it opens its panel. */
@Composable
internal fun PayLine(m: KereModel, p: Payment) {
    val place = m.store.place(p.placeId)?.let { it.name.ifBlank { it.area } }.orEmpty()
    val kind = if (p.out) p.category.said() else if (p.category == Category.UNCATEGORISED_INCOME) "Came in, to sort" else "Came in, ${p.category.label.lowercase()}"
    val sub = (if (p.toCheck) "To check. " else "") + kind + if (place.isNotEmpty()) ", $place" else ""
    ItemRow(p.payee, sub, rupees(p.paise), dot = p.category.colour(), dotScale = 0.5f, onClick = { m.show(Panel.Pay(p.id)) })
}

// ── The four tabs ──

@Composable
fun TabBody(m: KereModel, tab: Tab) = when (tab) {
    Tab.HOME -> Home(m)
    Tab.SPENDING -> Spending(m)
    Tab.BILLS -> Bills(m)
    Tab.PAYMENTS -> Payments(m)
}

@Composable
private fun Home(m: KereModel) {
    val s = m.month
    AlertsBand(m)
    when {
        m.noIncome() -> AskForIncome(m)
        s.perDayPaise == null -> AboveIncome(m, s)
        else -> CanISpend(m, s)
    }
    FirstQuestion(m)
    if (!m.noIncome()) Estimate(m, s)
    BillsComingUp(m, s)
    LatestPayments(m)
    MonthDone(m)
}

/** Reads something from the phone, and again each time the app comes back to the front, since Android's settings change outside it. */
@Composable
private fun <V> readOnReturn(read: () -> V): V {
    var value by remember { mutableStateOf(read()) }
    LifecycleResumeEffect(Unit) { value = read(); onPauseOrDispose { } }
    return value
}

/** Says so when payments are not being counted: alert access is off, or nothing has arrived for a day. */
@Composable
private fun AlertsBand(m: KereModel) {
    val allowed = readOnReturn { m.device.alertsAllowed() }
    val now = readOnReturn { m.device.now() }
    val started = m.store.settings.startedDay?.let { LocalDate.ofEpochDay(it).atStartOfDay(m.device.zone).toInstant().toEpochMilli() }
    // Any notification at all shows the listener is alive, so a quiet day for payments is not a warning.
    val lastSeen = listOfNotNull(readOnReturn { m.device.lastNotificationAt() ?: 0L }.takeIf { it > 0 }, m.store.lastAlertAt(), started).maxOrNull()
    when {
        !allowed -> Tell("Kere is not reading alerts", "New payments are not counted.", "Turn it on") { m.device.openAlertAccess() }
        lastSeen != null && now - lastSeen > DAY_MS -> Tell("Tracking may have stopped", "Kere has seen no notification for a day. Check settings.", "Check") { m.open("alert-apps") }
        else -> return
    }
    Gap(4.dp)
}

@Composable
private fun AskForIncome(m: KereModel) {
    H2("How much comes in each month?", top = 18.dp)
    Hint("Kere needs your income to work out what you can spend.")
    Gap()
    MainButton("Add your income") { m.open("income") }
}

/** Shown in place of "Can I spend it?" when savings, festivals and bills use up the whole income. */
@Composable
private fun AboveIncome(m: KereModel, s: MonthState) {
    NoteBox {
        T(if (s.poolPaise < 0) "Commitments are ${rupees(s.poolPaise)} more than income." else "Commitments use up all of your income.", Type.label)
        Hint("Savings, festivals and bills come out first, so nothing is left to spend.")
        LinkButton("See how it is worked out") { m.open("working") }
    }
}

/** What each later day gets if [ask] is spent today, in whole rupees. Only asked while days remain after today. */
private fun MonthState.perDayAfter(ask: Long): Long = (roomPaise - ask) / (daysLeft - 1) / 100 * 100

/** Whether spending [ask] today would leave the month-end estimate short. */
private fun MonthState.tightAfter(ask: Long): Boolean = forecastPaise?.let { it - ask + (perDayPaise ?: 0) < 0 } ?: false

/** The amount being tried is taken off the number on top while it is typed or slid. */
@Composable
private fun CanISpend(m: KereModel, s: MonthState) {
    val most = maxOf(0L, s.roomPaise / 5000 * 50)
    H2("Can I spend it?", top = 16.dp)
    MoneyField(if (m.ghost > 0) (m.ghost / 100).toString() else "", "Amount to check") { m.ghost = (it.toLongOrNull() ?: 0) * 100 }
    if (most > 0) FlowSlider((m.ghost / 100f).coerceAtMost(most.toFloat()), most.toFloat(), 50f, "Slide to an amount", valueText = rupees(m.ghost)) { m.ghost = it.toLong() * 100 }
    Answer(s, m.ghost)
}

@Composable
private fun Answer(s: MonthState, ask: Long) {
    val today = s.todayPaise ?: 0
    val after = s.roomPaise - ask
    // Two lines are kept free, so the page below does not jump as the answer changes.
    val place = Modifier.padding(top = 3.dp).heightIn(min = 50.dp).semantics { liveRegion = LiveRegionMode.Polite }
    when {
        ask == 0L -> T(if (today > 0) "Up to ${rupees(today)} fits in today’s money." else "Today’s money is used up.", modifier = place)
        after < 0 -> Strong("No.", " That is ${rupees(after)} more than you have left.", place, bad = true)
        ask <= today || s.daysLeft == 1 -> Strong("Yes.", " It fits in today’s money. You keep ${rupees(after)}.", place)
        else -> Strong(if (s.tightAfter(ask)) "You can, but it will be tight." else "Yes.", " It is over today’s money, and leaves ${rupees(s.perDayAfter(ask))} a day after today.", place)
    }
}

@Composable
private fun FirstQuestion(m: KereModel) {
    val open = m.store.openQuestions()
    val aside = m.store.asideQuestions().size
    open.firstOrNull()?.let { key(it.id) { QuestionCard(m, it) } }
    when {
        open.size > 1 -> LinkButton("See all ${open.size} questions") { m.open("questions") }
        open.isEmpty() && aside > 0 -> LinkButton("${count(aside, "question")} set aside") { m.open("questions") }
    }
}

@Composable
private fun Estimate(m: KereModel, s: MonthState) {
    val end = s.forecastPaise?.takeIf { s.paymentCount > 0 } ?: return
    val easiest = s.easiestToReduce
    val planned = s.categories.firstOrNull { it.cutPercent > 0 }?.category
    H2(if (end < 0) "You may end ${rupees(end)} short" else "You may end with ${rupees(end)} left")
    Hint(
        when {
            s.roomPaise < 0 && easiest != null -> "${easiest.said()} is the easiest to reduce."
            s.hasPlan -> "An estimate, if you keep to your plan."
            else -> "An estimate, if the rest of ${monthName(s.month)} goes like it has so far."
        },
    )
    (planned ?: easiest)?.let { LinkButton(if (planned != null) "Change the plan" else "See what would help") { m.show(Panel.Cat(it)) } }
}

/** "3 days late", "Today" or "22 January". */
private fun dueWords(line: BillLine, today: LocalDate): String {
    val late = line.daysLate(today)
    return if (late > 0) "${count(late.toInt(), "day")} late" else dayWords(line.due, today)
}

@Composable
private fun BillsComingUp(m: KereModel, s: MonthState) {
    if (s.bills.isEmpty()) return
    val due = s.bills.filter { !it.paid }
    H2(if (due.isNotEmpty()) "Bills coming up" else "No more bills this month")
    for (line in due.take(2)) ItemRow(line.bill.name, dueWords(line, m.today), rupees(line.paise), more = true, onClick = { m.open("bill", line.bill.id.toString()) })
    if (due.size > 2) LinkButton("See all ${due.size}") { m.go(Tab.BILLS) }
}

@Composable
private fun LatestPayments(m: KereModel) {
    val latest = remember(m.store.payments) { m.store.payments.sortedWith(newestFirst).take(3) }
    H2("Latest payments")
    if (latest.isEmpty()) return Hint("Payments will appear here as alerts arrive.")
    for (p in latest) key(p.id) { PayLine(m, p) }
    LinkButton("See all payments") { m.go(Tab.PAYMENTS) }
}

/** The newest finished month, until its summary has been opened. */
@Composable
private fun MonthDone(m: KereModel) {
    val last = remember(m.store, m.today) { m.store.pastMonths(m.today).firstOrNull() } ?: return
    if (last.month.key <= m.store.settings.seenMonthEnd) return
    val left = if (last.leftOverPaise < 0) "${rupees(last.leftOverPaise)} over" else "${rupees(last.leftOverPaise)} left over"
    ItemRow("${monthName(last.month)} is done", "${rupees(last.spentPaise)} spent, $left", modifier = Modifier.padding(top = 14.dp), more = true, onClick = { m.open("month-end", last.month.key) })
}

// ── Spending ──

private const val SHOWN_TYPES = 6

@Composable
private fun Spending(m: KereModel) {
    val s = m.month
    H2("Where it went", top = 16.dp)
    if (s.categories.isEmpty()) Hint("Nothing spent yet this month.")
    else {
        Pair2(listOf(false to "By type", true to "By place"), m.byPlace) { m.byPlace = it }
        if (m.byPlace) ByPlace(m) else ByType(m, s)
    }
    LinkButton("Earlier months") { m.open("months") }
}

@Composable
private fun ByType(m: KereModel, s: MonthState) {
    var all by rememberSaveable { mutableStateOf(false) }
    val largest = s.categories.first().spentPaise
    val rest = s.categories.drop(SHOWN_TYPES)
    Hint("Tap one to see its payments or plan a cut.")
    for (c in if (all) s.categories else s.categories.take(SHOWN_TYPES)) key(c.category) { TypeRow(m, c, largest) }
    if (rest.isNotEmpty() && !all) {
        ItemRow("Everything else", count(rest.size, "more type"), rupees(rest.sumOf { it.spentPaise }), dot = Category.OTHER.colour(), dotScale = 0.3f, more = true, onClick = { all = true })
    }
    if (s.moneyBackPaise > 0) ItemRow("Money back", "Takes ${rupees(s.moneyBackPaise)} off your spending", rupees(s.moneyBackPaise))
}

/** One category. Its blot is sized by the amount, against the largest one. */
@Composable
private fun TypeRow(m: KereModel, c: CategoryTotal, largest: Long) {
    val rest = c.restPaise
    val sub = when {
        c.cutPercent > 0 && rest != null -> "Plan: ${rupees(rest - c.savedByCutPaise)} more at most"
        c.cutPercent > 0 -> "Plan: ${c.cutPercent}% less"
        c.count == 0 -> "Above what was kept aside"
        else -> count(c.count, "payment")
    }
    val share = if (largest > 0) sqrt(c.spentPaise.toFloat() / largest).coerceIn(0.2f, 1f) else 0.2f
    ItemRow(c.category.said(), sub, rupees(c.spentPaise), dot = c.category.colour(), dotScale = grown(share), more = true, onClick = { m.show(Panel.Cat(c.category)) })
}

@Composable
private fun ByPlace(m: KereModel) {
    val groups = remember(m.store, m.today) { m.monthSpending().groupBy { m.store.placeKey(it) }.entries.sortedByDescending { (_, all) -> all.sumOf { it.paise } } }
    if (m.store.settings.trackPlaces) Hint("Where your phone was when each alert came.")
    else {
        Hint("Kere is not saving where you pay.")
        LinkButton("Place settings") { m.open("place-settings") }
    }
    if (groups.any { (id, _) -> m.store.place(id)?.lat != null }) LinkButton("See on map") { m.map = MapAt(null, false) }
    for ((id, all) in groups) key(id) {
        val area = m.store.place(id)?.takeIf { it.name.isNotBlank() && it.area.isNotBlank() }?.let { "${it.area}, " }.orEmpty()
        ItemRow(m.store.placeTitle(id), area + count(all.size, "payment"), rupees(all.sumOf { it.paise }), icon = { PlaceMark(id) }, onClick = { m.show(Panel.PlaceAt(id)) })
    }
}

// ── Bills ──

@Composable
private fun Bills(m: KereModel) {
    val s = m.month
    val due = s.bills.filter { !it.paid }
    val paid = s.bills.filter { it.paid }
    H2(if (due.isNotEmpty()) "Still due" else if (paid.isNotEmpty()) "Everything is paid" else "No bills yet", top = 16.dp)
    Hint(if (s.bills.isEmpty()) "Rent, EMI, electricity, phone. Kere keeps this money aside for you." else "This money is already kept aside, so paying a bill does not change what is left.")
    for (line in due) key(line.bill.id) { BillRow(m, line) }
    LinkButton("Add a bill") { m.open("edit-bill") }
    NextFestival(m, s.festivals.firstOrNull { !it.over && it.festival.targetPaise > 0 })
    if (paid.isNotEmpty()) {
        H2("Paid")
        for (line in paid) key(line.bill.id) { BillRow(m, line) }
    }
}

@Composable
private fun BillRow(m: KereModel, line: BillLine) {
    val name = line.bill.name
    val late = line.daysLate(m.today)
    val away = (line.due.toEpochDay() - m.today.toEpochDay()).toInt()
    val whenDue = when {
        line.paid -> "Paid"
        late > 0 -> "${count(late.toInt(), "day")} late"
        away == 0 -> "Due today"
        else -> "${line.due.dayOfMonth} ${monthName(line.due.ym).take(3)}, in ${count(away, "day")}"
    }
    val above = if (line.aboveUsualPaise > 0) ". ${rupees(line.aboveUsualPaise)} above usual" else ""
    ItemRow(
        name, whenDue + above, rupees(line.paise), onClick = { m.open("bill", line.bill.id.toString()) },
        trailing = if (line.paid) null else ({ SideButton("Mark paid", "Mark $name as paid") { m.change("$name marked as paid") { setBillPaid(line.bill.id, m.month.month, true) } } }),
    )
}

/** The next festival being kept aside for, with how far its target is filled. */
@Composable
private fun NextFestival(m: KereModel, line: FestivalLine?) {
    if (line == null) {
        H2("Festivals")
        Hint("None planned.")
    } else {
        val f = line.festival
        val kept = "${rupees(line.setAsidePaise)} of ${rupees(f.targetPaise)} kept aside"
        Column(Modifier.fillMaxWidth().press("${f.name}, $kept") { m.open("festival", f.id.toString()) }) {
            H2("${f.name}, ${dayWords(f.date, m.today)}")
            FillBar(grown(line.setAsidePaise.toFloat() / f.targetPaise), Category.FESTIVALS.colour())
            T(kept)
            if (line.monthsLeft > 1 && line.sharePaise > 0) Hint("${rupees(line.sharePaise)} a month until ${monthName(f.date.ym.minusMonths(1))} gets you there.")
        }
    }
    LinkButton("All festivals") { m.open("festivals") }
}

// ── Payments ──

private const val FIRST_ROWS = 60
private const val MORE_ROWS = 120

@Composable
private fun Payments(m: KereModel) {
    val filters = listOf(ALL) + listOfNotNull(TO_CHECK.takeIf { m.store.payments.any { it.toCheck } }) + m.store.accounts.map { it.name }
    TextInput(m.find, "Name, category or place", Modifier.padding(top = 10.dp), label = "Search payments", search = true) { m.find = it }
    Pills(filters.map { it to it }, m.filterNow(), Modifier.padding(top = 8.dp), scroll = true) { m.filter = it }
    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        LinkButton("Upload sheet") { m.open("upload") }
        AlertsToCheck(m)
    }
    PaymentList(m)
}

@Composable
private fun AlertsToCheck(m: KereModel) {
    val waiting = m.store.waitingAlerts().size
    Row(
        Modifier.press(if (waiting > 0) "Alerts to check, $waiting waiting" else "Alerts to check") { m.open("alerts-check") }.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        T("Alerts to check", Type.link, color = goOnGround())
        if (waiting > 0) BasicText("$waiting", Modifier.background(Ink.red, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp), Type.hint.copy(color = Ink.ink, fontWeight = FontWeight(700)))
    }
}

/** Newest first under a heading for each day. Long lists are shown a part at a time. */
@Composable
private fun PaymentList(m: KereModel) {
    val found = m.matches()
    var limit by rememberSaveable(m.find, m.filter) { mutableStateOf(FIRST_ROWS) }
    when {
        found.isNotEmpty() -> Unit
        m.find.isNotBlank() -> Hint("Nothing matches. Try a shorter word.", Modifier.padding(top = 12.dp))
        m.store.payments.isEmpty() -> Hint("Payments will appear here as alerts arrive.", Modifier.padding(top = 12.dp))
        else -> Hint("No payments here.", Modifier.padding(top = 12.dp))
    }
    var day: Long? = null
    for (p in found.take(limit)) {
        if (p.day != day) T(dayWords(p.date, m.today), Type.day, Modifier.padding(top = 16.dp, bottom = 2.dp))
        day = p.day
        key(p.id) { PayLine(m, p) }
    }
    if (found.size > limit) LinkButton("Show more") { limit += MORE_ROWS }
}
