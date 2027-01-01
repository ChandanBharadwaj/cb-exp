package kere.app.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kere.app.KereModel
import kere.app.MapAt
import kere.app.Panel
import kere.app.data.dateOf
import kere.app.ui.Choices
import kere.app.ui.FlowSlider
import kere.app.ui.Fold
import kere.app.ui.Gap
import kere.app.ui.H2
import kere.app.ui.Hint
import kere.app.ui.ItemRow
import kere.app.ui.LinkButton
import kere.app.ui.MainButton
import kere.app.ui.NoteBox
import kere.app.ui.PanelTop
import kere.app.ui.Pills
import kere.app.ui.T
import kere.app.ui.TextInput
import kere.app.ui.Toggle
import kere.app.ui.Type
import kere.app.ui.colour
import kere.app.ui.onGround
import kere.app.ui.press
import kere.money.Bill
import kere.money.Category
import kere.money.CategoryTotal
import kere.money.Kind
import kere.money.MonthState
import kere.money.Origin
import kere.money.Payment
import kere.money.Place
import kere.money.QuestionState
import kere.money.QuestionType
import kere.money.Spot
import kere.money.Store
import kere.money.addManual
import kere.money.billLines
import kere.money.cashOnHand
import kere.money.closeQuestion
import kere.money.deletePayment
import kere.money.describe
import kere.money.festivalOffer
import kere.money.forgetPlace
import kere.money.grouped
import kere.money.linkBill
import kere.money.monthName
import kere.money.monthState
import kere.money.renamePlace
import kere.money.rupees
import kere.money.setCategory
import kere.money.setCut
import kere.money.update
import kere.money.usual
import kere.money.ym
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PanelBody(m: KereModel, panel: Panel) = when (panel) {
    is Panel.Pay -> PayPanel(m, panel.id)
    is Panel.Cat -> CatPanel(m, panel.category)
    is Panel.PlaceAt -> PlacePanel(m, panel.id)
    Panel.Add -> AddPanel(m)
}

// ── One payment ──

/** Rupees, with paise only when there are any: "₹499.50". */
private fun exact(paise: Long): String =
    if (paise % 100 == 0L) rupees(paise) else "₹${grouped(abs(paise) / 100)}.${(abs(paise) % 100).toString().padStart(2, '0')}"

private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** "1:12 pm" */
private fun timeWords(at: Long, zone: ZoneId): String = Instant.ofEpochMilli(at).atZone(zone).format(clock).lowercase()

@Composable
private fun PayPanel(m: KereModel, id: Long) {
    // The panel is still drawn while it closes, so the payment may already be gone.
    val p = m.store.payment(id) ?: return
    val bill = m.store.bill(p.billId)
    PanelTop(m, p.payee, close = "Done")
    T(exact(p.paise), Type.big)
    // Only an alert knows the time of day. A sheet or a cash entry knows the date.
    Hint((if (p.out) "" else "Money in. ") + dayWords(p.date, m.today) + if (p.origin == Origin.ALERT) ", ${timeWords(p.at, m.device.zone)}" else "")
    accountWords(m.store, p)?.let { Hint(it) }
    if (p.toCheck) NotInSheet(m, p)
    if (bill != null) PaidBill(m, p, bill) else Sorting(m, p)
    FestivalChoice(m, p)
    H2("Note")
    TextInput(p.note, "Anything to remember", Modifier.padding(top = 6.dp), label = "Note") { text -> m.edit { update(id) { it.copy(note = text) } } }
    PlaceOf(m, p)
    Gap(16.dp)
    if (bill == null && p.out) BillChoice(m, p)
    WhatKereRead(m, p)
    LinkButton("Delete this payment", bad = true) { remove(m, p) }
    Gap(40.dp)
}

private fun accountWords(store: Store, p: Payment): String? {
    val account = store.account(p.accountId)
    return when {
        account != null -> (if (p.out) "Paid with " else "Came into ") + account.name
        p.origin == Origin.MANUAL -> if (p.fromCash) "Paid from withdrawn cash" else "Added by you"
        else -> null
    }
}

private fun remove(m: KereModel, p: Payment) {
    m.closePanel()
    m.change("${p.payee} deleted") { deletePayment(p.id) }
}

@Composable
private fun NotInSheet(m: KereModel, p: Payment) {
    H2("Not in your sheet")
    Hint("Kere recorded this, but your statement does not show it.")
    Choices(listOf("It happened", "Delete it")) { picked ->
        if (picked == 1) return@Choices remove(m, p)
        m.closePanel()
        m.change("Kept as it is") { update(p.id) { it.copy(toCheck = false) } }
    }
}

@Composable
private fun PaidBill(m: KereModel, p: Payment, bill: Bill) {
    H2("Paid the ${bill.name} bill")
    Hint("It counts as a bill, not as spending.")
    LinkButton("See the bill") { m.open("bill", bill.id.toString()) }
    LinkButton("Not this bill") { m.change("No longer the ${bill.name} bill") { setCategory(p.id, Category.UNCATEGORISED, false) } }
}

private val moneyIn = listOf(Category.PAID_BACK, Category.EXTRA_INCOME, Category.REFUND, Category.TRANSFER, Category.SALARY)

private fun choicesFor(p: Payment): List<Pair<Category, String>> =
    if (p.out) Category.forMoneyOut.map { it to it.label } else moneyIn.map { it to if (it == Category.TRANSFER) "Own transfer" else it.label }

/** What the message says after a category is picked, counting the payee's other payments that move with it. */
private fun movedWords(store: Store, p: Payment, to: Category, always: Boolean): String {
    val others = if (always) store.payments.count { it.id != p.id && it.payeeKey == p.payeeKey && it.out == p.out && !it.setByUser && it.billId == null && it.category != to } else 0
    return if (others > 0) "${others + 1} ${p.payee} payments moved to ${to.label}" else "Moved to ${to.label}"
}

/** Sets "one time" by hand, which also answers an open "Will it repeat?" about the same payment. */
private fun Store.setOneTime(id: Long, on: Boolean): Store =
    questions.filter { it.paymentId == id && it.type == QuestionType.LARGE && it.state == QuestionState.OPEN }.fold(update(id) { it.copy(oneTime = on) }) { s, q -> s.closeQuestion(q.id) }

/** The category, whether the payee always gets it, and whether this payment is left out of the estimate. */
@Composable
private fun Sorting(m: KereModel, p: Payment) {
    var always by rememberSaveable { mutableStateOf(true) }
    val canRule = p.payeeKey.isNotEmpty()
    H2("Category")
    Pills(choicesFor(p), p.category, Modifier.padding(top = 6.dp, bottom = 6.dp), dots = { it.colour() }) { picked ->
        if (picked != p.category) m.change(movedWords(m.store, p, picked, always && canRule)) { setCategory(p.id, picked, always && canRule) }
    }
    if (canRule) Toggle("Always use this for ${p.payee}", always) { always = it }
    if (p.out && p.category.kind == Kind.CONTROLLABLE) {
        Toggle("One time. Leave it out of the estimate", p.oneTime) { on ->
            m.change(if (on) "Kept out of the estimate" else "Counted in the estimate") { setOneTime(p.id, on) }
        }
    }
}

/** "For Ugadi?" near a festival, or the festival this payment already belongs to. */
@Composable
private fun FestivalChoice(m: KereModel, p: Payment) {
    val mine = m.store.festival(p.festivalId)
    var declined by rememberSaveable { mutableStateOf(false) }
    val offer = if (mine == null && !declined) m.store.festivalOffer(p) else null
    if (mine != null) {
        H2("For ${mine.name}")
        Hint("It uses the money kept aside for ${mine.name} first.")
        LinkButton("Not for ${mine.name}") { m.change("No longer counted under ${mine.name}") { update(p.id) { it.copy(festivalId = null) } } }
    } else if (offer != null) {
        NoteBox(Modifier.padding(top = 8.dp)) {
            T("For ${offer.name}?", Type.rowName)
            Hint("Then it uses the money kept aside for ${offer.name} first.")
            Choices(listOf("Yes", "No")) { picked ->
                if (picked == 0) m.change("Counted under ${offer.name}") { update(p.id) { it.copy(festivalId = offer.id) } } else declined = true
            }
        }
    }
}

@Composable
private fun PlaceOf(m: KereModel, p: Payment) {
    val place = m.store.place(p.placeId)
    if (place == null && !p.online && !m.store.settings.trackPlaces) return
    H2("Place")
    if (place == null) return Hint(if (p.online) "Paid online, so no place was saved." else "No place was saved for this payment.")
    ItemRow(m.store.nearWords(place), "Where your phone was when the alert came", icon = { PlaceMark(place.id) }, onClick = { m.show(Panel.PlaceAt(place.id)) })
    PlaceLinks(m, place, p.spot)
    Fold("Rename this place") { PlaceName(m, place, closes = false) }
    LinkButton("Not here? Remove the place") { m.change("Place removed from this payment") { update(p.id) { it.copy(placeId = null, spot = null) } } }
    LinkButton("Forget this place", bad = true) { m.change("${m.store.describe(place)} forgotten") { forgetPlace(place.id) } }
}

/** The map inside Kere, and the phone's own maps app. [spot] is the exact position of one payment, when it is still kept. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceLinks(m: KereModel, place: Place, spot: Spot?) {
    val lat = spot?.lat ?: place.lat ?: return
    val lon = spot?.lon ?: place.lon ?: return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        LinkButton("See on map") { m.closePanel(); m.map = MapAt(place.id, true) }
        LinkButton("Open in Maps") { m.device.openMaps(lat, lon, m.store.describe(place)) }
    }
}

/** Names a place. A name that another place already has joins the two. */
@Composable
private fun PlaceName(m: KereModel, place: Place, closes: Boolean) {
    var name by rememberSaveable(place.id, place.name) { mutableStateOf(place.name) }
    TextInput(name, place.area.ifBlank { "Such as Office" }, Modifier.padding(top = 6.dp, bottom = 10.dp), label = "What do you call this place?") { name = it.take(24) }
    MainButton("Save name", enabled = name.isNotBlank() && name.trim() != place.name) {
        val clean = name.trim()
        val same = m.store.places.firstOrNull { it.id != place.id && it.name.equals(clean, ignoreCase = true) }
        if (closes) m.closePanel()
        m.change(if (same != null) "Joined with ${same.name}" else "Saved as $clean") { renamePlace(place.id, clean) }
    }
}

/** Lets the owner say that this payment paid a bill, when Kere did not see it by itself. */
@Composable
private fun BillChoice(m: KereModel, p: Payment) {
    val unpaid = m.store.billLines(p.ym).filter { !it.paid }
    if (unpaid.isEmpty()) return
    Fold("This paid a bill") {
        for (line in unpaid) key(line.bill.id) {
            ItemRow(line.bill.name, "Expected ${rupees(line.paise)}", onClick = { m.change("${line.bill.name} marked as paid") { linkBill(p.id, line.bill.id) } })
        }
    }
}

/** The words of each alert behind this payment, or where it came from when there was no alert. */
@Composable
private fun WhatKereRead(m: KereModel, p: Payment) {
    val alerts = m.store.alerts.filter { it.paymentId == p.id }
    Fold("What Kere read") {
        for (a in alerts) key(a.id) {
            val from = m.store.sources.find { it.packageName == a.packageName }?.label ?: a.sender
            Hint("$from, ${dayWords(dateOf(a.at, m.device.zone), m.today).lowercase()}, ${timeWords(a.at, m.device.zone)}", Modifier.padding(top = 6.dp))
            T(a.body.ifEmpty { "The words are deleted after 120 days." })
        }
        if (alerts.isEmpty()) Hint(
            when (p.origin) {
                Origin.SHEET -> m.store.batches.find { p.id in it.addedIds }?.let { "From your sheet, ${it.fileName}." } ?: "From your sheet."
                Origin.MANUAL -> "You added this yourself."
                Origin.ALERT -> "The alert is no longer saved."
            },
        )
    }
}

// ── One category ──

@Composable
private fun CatPanel(m: KereModel, category: Category) {
    val s = m.month
    val c = s.category(category)
    PanelTop(m, category.said())
    if (c == null) return Hint("Nothing here this month.")
    val rest = c.restPaise
    Strong(rupees(c.spentPaise), if (rest != null) " so far. About ${rupees(rest)} more at this rate." else " so far this month.")
    remember(m.store, category, m.today) { m.store.usual(category, m.today) }?.let { Hint("Your usual is ${rupees(it)} a month.") }
    when {
        rest == null -> Hint("Kere can plan a cut once it has seen 7 days of this month.")
        rest > 0 || c.cutPercent > 0 -> CutPlan(m, s, c, rest)
    }
    CategoryPayments(m, c)
}

/** Trying a cut moves the estimate on top. Nothing is kept until "Keep this plan". */
@Composable
private fun CutPlan(m: KereModel, s: MonthState, c: CategoryTotal, rest: Long) {
    val name = c.category.said()
    val kept = c.copy(cutPercent = m.cut).savedByCutPaise
    val say = Modifier.heightIn(min = 52.dp).padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }
    H2("Spend less for the rest of ${monthName(s.month)}")
    FlowSlider(m.cut.toFloat(), 100f, 10f, "How much less", valueText = "${m.cut}% less") { m.cut = it.roundToInt() }
    if (m.cut > 0) Strong("${m.cut}% less:", " spend ${rupees(rest - kept)} more at most, and keep ${rupees(kept)}.", say)
    else T("Move the slider to try a cut.", modifier = say)
    MainButton("Keep this plan", enabled = m.cut != c.cutPercent) {
        val cut = m.cut
        m.closePanel()
        m.change(if (cut > 0) "Plan kept: $cut% less on $name" else "No cut planned for $name") { setCut(s.month, c.category, cut) }
    }
    if (c.cutPercent > 0) LinkButton("Remove the plan") {
        m.cut = 0
        m.change("Plan removed for $name") { setCut(s.month, c.category, 0) }
    }
}

@Composable
private fun CategoryPayments(m: KereModel, c: CategoryTotal) {
    val paid = m.monthSpending().filter { it.category == c.category }
    val gap = c.spentPaise - paid.sumOf { it.paise }
    H2("Payments")
    // Two categories do not add up to their rows, and the owner should know why.
    if (c.category == Category.CASH && gap < 0) Hint("${rupees(gap)} of this cash was spent and is counted under what it paid for.")
    if (c.category == Category.FESTIVALS && gap > 0) Hint("${rupees(gap)} is festival spending above what was kept aside.")
    for (p in paid) key(p.id) { ItemRow(p.payee, dayWords(p.date, m.today), rupees(p.paise), onClick = { m.show(Panel.Pay(p.id)) }) }
}

// ── One place, online, or no place ──

@Composable
private fun PlacePanel(m: KereModel, id: Long) {
    val place = m.store.place(id)
    if (place == null && id != Panel.ONLINE && id != Panel.NO_PLACE) return
    val title = m.store.placeTitle(id)
    val paid = m.paymentsAt(id)
    PanelTop(m, title)
    Hint(
        when {
            place != null -> "Where your phone was when each alert came."
            id == Panel.ONLINE -> "Kere does not save where you were for these."
            else -> "The phone could not tell where it was, or you removed the place."
        },
    )
    if (place != null) {
        m.store.usualAt(id)?.let { Hint("You mostly pay for ${it.label.lowercase()} here.") }
        PlaceLinks(m, place, null)
    }
    H2("Payments", top = 16.dp)
    if (paid.isEmpty()) Hint("Nothing paid here this month.")
    for (p in paid) key(p.id) {
        ItemRow(p.payee, "${dayWords(p.date, m.today)}, ${p.category.said().lowercase()}", rupees(p.paise), onClick = { m.show(Panel.Pay(p.id)) })
    }
    if (place != null) {
        H2("What do you call this place?")
        PlaceName(m, place, closes = true)
        LinkButton("Forget this place", bad = true) {
            m.closePanel()
            m.change("$title forgotten") { forgetPlace(id) }
        }
    }
}

// ── Add cash ──

private const val DELETE = "⌫"
private val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", DELETE))

/** What cash is spent on. Withdrawals, savings and transfers come in through alerts and the sheet. */
private val cashTypes = Category.forMoneyOut.filter { it.kind == Kind.CONTROLLABLE && it != Category.CASH }

/** The category the last cash payment went to, as a first guess for the next one. */
private fun Store.lastCashCategory(): Category =
    payments.filter { it.origin == Origin.MANUAL && it.category in cashTypes }.maxByOrNull { it.at }?.category ?: Category.GROCERIES

@Composable
private fun AddPanel(m: KereModel) {
    var digits by rememberSaveable { mutableStateOf("") }
    var payee by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(m.store.lastCashCategory()) }
    var yesterday by rememberSaveable { mutableStateOf(false) }
    var fromCashOn by rememberSaveable { mutableStateOf(true) }
    val date = if (yesterday) m.today.minusDays(1) else m.today
    val hasCash = m.store.cashOnHand(date)
    val fromCash = hasCash && fromCashOn
    val paise = (digits.toLongOrNull() ?: 0) * 100
    fun Store.added(): Store = addManual(paise, payee, category, date, m.device.now(), fromCash)
    // The money rules say what this payment takes off what is left: nothing, when it comes out of cash already counted.
    val effect = remember(m.store, m.today, paise, category, date, fromCash) { if (paise == 0L) 0L else m.month.roomPaise - m.store.added().monthState(m.today).roomPaise }
    LaunchedEffect(effect) { if (m.panel == Panel.Add) m.ghost = effect }

    PanelTop(m, "Add a payment", close = "Cancel")
    Hint("Cards and UPI come in by themselves. Use this for cash.")
    T(rupees(paise), Type.big, Modifier.padding(top = 4.dp))
    Pills(cashTypes.map { it to it.label }, category, Modifier.padding(top = 6.dp), scroll = true, dots = { it.colour() }) { category = it }
    Keys { k -> digits = if (k == DELETE) digits.dropLast(1) else (digits + k).trimStart('0').take(6) }
    TextInput(payee, "Paid to", Modifier.padding(bottom = 6.dp)) { payee = it }
    Pills(listOf(false to "Today", true to "Yesterday"), yesterday) { yesterday = it }
    if (hasCash) Toggle("Paid from withdrawn cash", fromCashOn, sub = "That cash is counted already") { fromCashOn = it }
    Gap(8.dp)
    MainButton(if (paise > 0) "Add ${rupees(paise)}" else "Add payment", enabled = paise > 0) {
        digits = ""
        m.closePanel()
        m.change("${rupees(paise)} added to ${category.label}") { added() }
    }
}

/** The number pad: big keys, 00, and delete. */
@Composable
private fun Keys(onKey: (String) -> Unit) {
    Column(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
        for (row in keys) Row(Modifier.fillMaxWidth()) {
            for (k in row) Box(Modifier.weight(1f).press(if (k == DELETE) "Delete last digit" else null) { onKey(k) }.height(52.dp), contentAlignment = Alignment.Center) {
                if (k == DELETE) DeleteMark() else T(k, Type.title.copy(fontSize = 28.sp, lineHeight = 32.sp))
            }
        }
    }
}

@Composable
private fun DeleteMark() {
    val ink = onGround()
    Canvas(Modifier.size(30.dp)) {
        val u = size.width / 24f
        val line = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val shape = Path().apply { moveTo(8 * u, 5 * u); lineTo(21 * u, 5 * u); lineTo(21 * u, 19 * u); lineTo(8 * u, 19 * u); lineTo(2.5f * u, 12 * u); close() }
        drawPath(shape, ink, style = line)
        drawLine(ink, Offset(11.5f * u, 9.5f * u), Offset(16.5f * u, 14.5f * u), line.width, StrokeCap.Round)
        drawLine(ink, Offset(16.5f * u, 9.5f * u), Offset(11.5f * u, 14.5f * u), line.width, StrokeCap.Round)
    }
}
