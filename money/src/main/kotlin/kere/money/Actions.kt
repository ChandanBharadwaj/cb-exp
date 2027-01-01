package kere.money

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** The 2027 list from section 7 of the spec. The owner turns on the ones that matter. */
val FESTIVALS_2027: List<Triple<String, String, String>> = listOf(
    Triple("Makara Sankranti", "2027-01-15", "Some calendars show 14 January"),
    Triple("Maha Shivaratri", "2027-03-06", ""),
    Triple("Holi", "2027-03-22", "Some lists show 23 March"),
    Triple("Ugadi", "2027-04-07", ""),
    Triple("Varamahalakshmi Vrata", "2027-08-13", ""),
    Triple("Gowri Habba", "2027-09-03", ""),
    Triple("Ganesh Chaturthi", "2027-09-04", ""),
    Triple("Dussehra", "2027-10-09", "One Karnataka list shows 10 October"),
    Triple("Deepavali", "2027-10-29", "Karnataka's holiday list shows 30 October"),
)

/** A new, empty app: the festival list is loaded and nothing else. */
fun freshStore(): Store = FESTIVALS_2027.fold(Store()) { s, (name, date, note) ->
    s.copy(nextId = s.nextId + 1, festivals = s.festivals + Festival(s.nextId, name, LocalDate.parse(date).toEpochDay(), note = note))
}

/** Account names must not hold a full card or account number. */
fun nameIsSafe(name: String): Boolean = !Regex("\\d{7,}").containsMatchIn(name.filterNot { it == ' ' || it == '-' })

// ── Month plan ──

fun Store.setPlan(month: YearMonth, incomePaise: Long? = null, savingsPaise: Long? = null): Store {
    val now = plan(month)
    val next = MonthPlan(month.key, incomePaise ?: now?.incomePaise ?: 0, savingsPaise ?: now?.savingsPaise ?: 0)
    return copy(months = months.filterNot { it.month == month.key } + next)
}

/** Makes sure this month has its bill rows and festival shares. Safe to call at any time. */
fun Store.rollMonth(today: LocalDate): Store {
    val month = today.ym
    var s = this
    for (bill in bills) if (bill.dueIn(month) && s.billMonths.none { it.billId == bill.id && it.month == month.key }) {
        s = s.copy(billMonths = s.billMonths + BillMonth(bill.id, month.key, bill.expectedPaise))
    }
    for (f in festivals) if (f.active && f.targetPaise > 0 && f.date.ym >= month && f.date >= today.withDayOfMonth(1) &&
        s.contributions.none { it.festivalId == f.id && it.month == month.key }
    ) s = s.withShare(f, month)
    return s
}

private fun Store.withShare(f: Festival, month: YearMonth): Store {
    val aside = contributions.filter { it.festivalId == f.id && it.month < month.key }.sumOf { it.paise }
    val share = festivalContribution(f.targetPaise, aside, month, f.date.ym)
    return copy(contributions = contributions.filterNot { it.festivalId == f.id && it.month == month.key } + Contribution(f.id, month.key, share))
}

// ── Bills ──

fun Store.saveBill(id: Long?, name: String, expectedPaise: Long, dueDay: Int, everyMonths: Int, payee: String, today: LocalDate): Store {
    val month = today.ym
    val old = bill(id)
    val bill = Bill(old?.id ?: nextId, name.trim(), expectedPaise, dueDay.coerceIn(1, 31), everyMonths.coerceAtLeast(1), old?.firstMonth ?: month.key, payeeKey(payee.ifBlank { name }))
    val rows = billMonths.map { if (it.billId == bill.id && it.month == month.key && !it.paid) it.copy(paise = expectedPaise) else it }
    return copy(nextId = if (old == null) nextId + 1 else nextId, bills = bills.filterNot { it.id == bill.id } + bill, billMonths = rows).rollMonth(today)
}

/** Stops a bill from this month on. Earlier months keep it. */
fun Store.stopBill(id: Long, today: LocalDate): Store = copy(
    bills = bills.map { if (it.id == id) it.copy(active = false) else it },
    billMonths = billMonths.filterNot { it.billId == id && it.month >= today.ym.key && !it.paid },
)

fun Store.setBillAmount(id: Long, month: YearMonth, paise: Long): Store =
    copy(billMonths = billMonths.map { if (it.billId == id && it.month == month.key) it.copy(paise = paise) else it })

/** Marks a bill paid or not paid by hand. A linked payment is let go when it becomes unpaid. */
fun Store.setBillPaid(id: Long, month: YearMonth, paid: Boolean): Store {
    val row = billMonths.find { it.billId == id && it.month == month.key } ?: BillMonth(id, month.key, bill(id)?.expectedPaise ?: return this)
    val freed = if (paid) null else row.paymentId
    return copy(
        billMonths = billMonths.filterNot { it.billId == id && it.month == month.key } + row.copy(paid = paid, paymentId = if (paid) row.paymentId else null),
        payments = payments.map { if (it.id == freed) it.copy(billId = null, category = Category.UNCATEGORISED) else it },
    )
}

/** Links a payment to a bill: the bill is paid with the payment's own amount, and the payment stops counting as spending. */
fun Store.linkBill(paymentId: Long, billId: Long): Store {
    val p = payment(paymentId) ?: return this
    val row = billMonths.find { it.billId == billId && it.month == p.ym.key } ?: BillMonth(billId, p.ym.key, p.paise)
    return copy(
        payments = payments.map { if (it.id == paymentId) it.copy(billId = billId, category = Category.FIXED_BILL, festivalId = null, placeId = null, spot = null) else it },
        billMonths = billMonths.filterNot { it.billId == billId && it.month == p.ym.key } + row.copy(paise = p.paise, paid = true, paymentId = paymentId),
    )
}

enum class BillFit { YES, ASK }

/** The unpaid bill this payment probably pays: amount within 25% and date within 10 days of the due date. */
fun Store.billFor(payee: String, paise: Long, date: LocalDate): Pair<Bill, BillFit>? {
    val key = payeeKey(payee)
    val fits = billLines(date.ym).filter { !it.paid && abs(paise - it.paise) * 4 <= it.paise && abs(ChronoUnit.DAYS.between(it.due, date)) <= 10 }
    fits.firstOrNull { it.bill.payeeKey.isNotEmpty() && (key.contains(it.bill.payeeKey) || it.bill.payeeKey.contains(key)) && key.isNotEmpty() }?.let { return it.bill to BillFit.YES }
    return fits.singleOrNull()?.let { it.bill to BillFit.ASK }
}

// ── Festivals ──

fun Store.saveFestival(id: Long?, name: String, date: LocalDate, targetPaise: Long, active: Boolean, today: LocalDate): Store {
    val old = festival(id)
    val f = Festival(old?.id ?: nextId, name.trim(), date.toEpochDay(), targetPaise, active, old?.note ?: "")
    val s = copy(nextId = if (old == null) nextId + 1 else nextId, festivals = festivals.filterNot { it.id == f.id } + f)
    val month = today.ym
    // This month's share follows the new target, unless the festival is off or has passed.
    return if (active && targetPaise > 0 && date >= today) s.withShare(f, month)
    else s.copy(contributions = s.contributions.filterNot { it.festivalId == f.id && it.month == month.key && (!active || targetPaise == 0L) })
}

fun Store.setShare(festivalId: Long, month: YearMonth, paise: Long): Store =
    copy(contributions = contributions.filterNot { it.festivalId == festivalId && it.month == month.key } + Contribution(festivalId, month.key, paise))

/** The festival a new payment may be for: 15 days before to 3 days after, on the three categories that fit. */
fun Store.festivalOffer(p: Payment): Festival? {
    if (!p.out || p.category !in setOf(Category.SHOPPING, Category.GROCERIES, Category.FESTIVALS)) return null
    return festivals.filter { it.active }.firstOrNull { ChronoUnit.DAYS.between(p.date, it.date) in -3..15 }
}

// ── Payments ──

fun Store.addPayment(p: Payment): Store = copy(nextId = nextId + 1, payments = payments + p.copy(id = nextId))

/** A payment typed in by the owner. */
fun Store.addManual(paise: Long, payee: String, category: Category, date: LocalDate, atMillis: Long, fromCash: Boolean, out: Boolean = true, note: String = ""): Store =
    addPayment(
        Payment(
            id = 0, at = atMillis, day = date.toEpochDay(), paise = paise, out = out, rawPayee = payee, payeeKey = payeeKey(payee),
            payee = payee.trim().ifEmpty { "Cash" }, category = category, channel = "CASH", origin = Origin.MANUAL, fromCash = fromCash, note = note, setByUser = true,
        ),
    )

/** On by default when cash was withdrawn in the last 30 days. */
fun Store.cashOnHand(today: LocalDate): Boolean =
    payments.any { it.out && it.category == Category.CASH && ChronoUnit.DAYS.between(it.date, today) in 0..30 }

fun Store.update(id: Long, change: (Payment) -> Payment): Store = copy(payments = payments.map { if (it.id == id) change(it) else it })

/** Changes a category. With [always], the payee gets a rule and its earlier payments follow, except ones set one by one. */
fun Store.setCategory(id: Long, category: Category, always: Boolean): Store {
    val p = payment(id) ?: return this
    var s = if (p.billId != null) setBillPaid(p.billId, p.ym, false) else this
    s = s.update(id) { it.copy(category = category, billId = null, setByUser = !always, festivalId = it.festivalId.takeIf { category.kind == Kind.CONTROLLABLE }) }
    s = s.copy(questions = s.questions.map { if (it.paymentId == id && it.state == QuestionState.OPEN && it.type in sorting) it.copy(state = QuestionState.ANSWERED) else it })
    if (!always || p.payeeKey.isEmpty()) return s
    return s.copy(
        rules = s.rules.filterNot { it.payeeKey == p.payeeKey && it.out == p.out } + PayeeRule(p.payeeKey, p.out, p.payee, category),
        payments = s.payments.map { if (it.payeeKey == p.payeeKey && it.out == p.out && !it.setByUser && it.billId == null && it.id != id) it.copy(category = category) else it },
        questions = s.questions.map { q ->
            val other = s.payment(q.paymentId)
            if (q.state == QuestionState.OPEN && q.type in sorting && other?.payeeKey == p.payeeKey && other.out == p.out) q.copy(state = QuestionState.ANSWERED) else q
        },
    )
}

private val sorting = setOf(QuestionType.UNKNOWN_PAYEE, QuestionType.MONEY_IN, QuestionType.BILL_MAYBE)

fun Store.deletePayment(id: Long): Store {
    val p = payment(id) ?: return this
    val s = if (p.billId != null) setBillPaid(p.billId, p.ym, false) else this
    return s.copy(
        payments = s.payments.filterNot { it.id == id },
        questions = s.questions.filterNot { it.paymentId == id || (it.type == QuestionType.TWO_OR_ONE && it.otherId == id) },
        alerts = s.alerts.map { if (it.paymentId == id) it.copy(paymentId = null, result = AlertResult.IGNORED, reason = "Deleted by you") else it },
    )
}

// ── Questions ──

/** Section 7, "Questions": decides whether a newly saved payment needs one. At most one per payment. */
fun Store.askAbout(id: Long, now: Long, maybeBill: Bill? = null): Store {
    val p = payment(id) ?: return this
    if (questions.any { it.paymentId == id && it.state == QuestionState.OPEN }) return this
    val twin = payments.firstOrNull {
        it.id != id && it.paise == p.paise && it.out == p.out && it.payeeKey == p.payeeKey && abs(it.at - p.at) <= 10 * 60_000 && it.reference.isEmpty() && p.reference.isEmpty() && it.origin == Origin.ALERT
    }
    val type = when {
        p.origin == Origin.ALERT && twin != null -> QuestionType.TWO_OR_ONE
        maybeBill != null -> QuestionType.BILL_MAYBE
        !p.out && p.category == Category.UNCATEGORISED_INCOME && p.paise >= 100_00 -> QuestionType.MONEY_IN
        p.out && isLarge(p) -> QuestionType.LARGE
        p.out && p.category == Category.UNCATEGORISED && p.paise >= 200_00 -> QuestionType.UNKNOWN_PAYEE
        else -> return this
    }
    val other = when (type) { QuestionType.TWO_OR_ONE -> twin?.id; QuestionType.BILL_MAYBE -> maybeBill?.id; else -> null }
    return copy(nextId = nextId + 1, questions = questions + Question(nextId, type, id, other, createdAt = now))
}

private fun Store.isLarge(p: Payment): Boolean {
    if (p.oneTime || p.paise < 1000_00 || p.category.kind != Kind.CONTROLLABLE || p.category == Category.UNCATEGORISED || p.billId != null) return false
    val earlier = payments.filter { it.id != p.id && it.out && it.category == p.category && it.at <= p.at }.map { it.paise }.sorted()
    return earlier.size >= 5 && p.paise >= 3 * median(earlier)
}

/** Open questions in the order they are shown: by type, then largest amount. */
fun Store.openQuestions(): List<Question> = questions.filter { it.state == QuestionState.OPEN && payment(it.paymentId) != null }
    .sortedWith(compareBy<Question> { it.type.ordinal }.thenByDescending { payment(it.paymentId)!!.paise })

fun Store.asideQuestions(): List<Question> = questions.filter { it.state == QuestionState.ASIDE && payment(it.paymentId) != null }

/** Unanswered questions step aside after 7 days. */
fun Store.tidyQuestions(now: Long): Store =
    copy(questions = questions.map { if (it.state == QuestionState.OPEN && now - it.createdAt > 7 * DAY_MS) it.copy(state = QuestionState.ASIDE) else it })

fun Store.closeQuestion(id: Long): Store = copy(questions = questions.map { if (it.id == id) it.copy(state = QuestionState.ANSWERED) else it })

/** "One": the later payment is removed and its alerts point to the earlier one. */
fun Store.mergeTwo(questionId: Long): Store {
    val q = questions.find { it.id == questionId } ?: return this
    val keep = q.otherId ?: return closeQuestion(questionId)
    return copy(alerts = alerts.map { if (it.paymentId == q.paymentId) it.copy(paymentId = keep, result = AlertResult.MERGED) else it }).run {
        copy(payments = payments.filterNot { it.id == q.paymentId }, questions = questions.filterNot { it.paymentId == q.paymentId })
    }
}

/** Up to three likely categories for a payment, most common at its place first, then the owner's most used. */
fun Store.suggestions(p: Payment): List<Category> {
    val pool = Category.forMoneyOut.filter { it.kind == Kind.CONTROLLABLE && it != Category.CASH }
    fun ranked(from: List<Payment>) = from.filter { it.out && it.category in pool }.groupingBy { it.category }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val here = if (p.placeId != null) ranked(payments.filter { it.placeId == p.placeId && it.id != p.id }) else emptyList()
    return (here + ranked(payments) + listOf(Category.FAMILY, Category.GROCERIES, Category.EATING_OUT)).distinct().take(3)
}

// ── Planned cuts ──

fun Store.setCut(month: YearMonth, category: Category, percent: Int): Store =
    copy(plans = plans.filterNot { it.month == month.key && it.category == category } + listOfNotNull(CategoryPlan(month.key, category, percent).takeIf { percent > 0 }))

fun Store.clearCuts(month: YearMonth): Store = copy(plans = plans.filterNot { it.month == month.key })

// ── Accounts ──

fun Store.addAccount(name: String, kind: AccountKind, bank: String = "", last4: String = ""): Store =
    copy(nextId = nextId + 1, accounts = accounts + Account(nextId, name.trim(), kind, bank, last4))

/** The account an alert belongs to, found by its last digits and, when known, its bank. */
fun Store.accountFor(digits: String, bank: String): Account? {
    if (digits.isEmpty()) return null
    val fits = accounts.filter { it.last4.isNotEmpty() && (it.last4.endsWith(digits) || digits.endsWith(it.last4)) }
    return fits.firstOrNull { bank.isNotEmpty() && it.bank.equals(bank, ignoreCase = true) } ?: fits.singleOrNull()
}

/** Removes an account and leaves its payments without one. */
fun Store.removeAccount(id: Long): Store = copy(accounts = accounts.filterNot { it.id == id }, payments = payments.map { if (it.accountId == id) it.copy(accountId = null) else it })

// ── Places ──

const val DAY_MS: Long = 86_400_000L
private const val KEEP_DAYS = 120L

/** Metres between two positions. Good enough at city scale. */
fun metres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val x = Math.toRadians(lon2 - lon1) * Math.cos(Math.toRadians((lat1 + lat2) / 2))
    val y = Math.toRadians(lat2 - lat1)
    return Math.sqrt(x * x + y * y) * 6_371_000
}

/** Saves where the phone was for a payment: the nearest saved place within 150 m, or a new one without a name. */
fun Store.attachSpot(paymentId: Long, spot: Spot): Store {
    val p = payment(paymentId) ?: return this
    if (p.spot != null || p.billId != null || !p.out) return this
    val near = places.filter { it.lat != null && it.lon != null }.minByOrNull { metres(it.lat!!, it.lon!!, spot.lat, spot.lon) }
        ?.takeIf { metres(it.lat!!, it.lon!!, spot.lat, spot.lon) <= 150 }
    val place = near ?: Place(nextId, lat = spot.lat, lon = spot.lon, createdAt = spot.at)
    return copy(
        nextId = if (near == null) nextId + 1 else nextId,
        places = if (near == null) places + place else places,
        payments = payments.map { if (it.id == paymentId) it.copy(spot = spot, placeId = place.id) else it },
    )
}

fun Store.setArea(placeId: Long, area: String): Store = copy(places = places.map { if (it.id == placeId) it.copy(area = area) else it })

/** Renames a place. Two places with the same name become one. */
fun Store.renamePlace(placeId: Long, name: String): Store {
    val clean = name.trim()
    val same = places.firstOrNull { it.id != placeId && clean.isNotEmpty() && it.name.equals(clean, ignoreCase = true) }
        ?: return copy(places = places.map { if (it.id == placeId) it.copy(name = clean) else it })
    return copy(places = places.filterNot { it.id == placeId }, payments = payments.map { if (it.placeId == placeId) it.copy(placeId = same.id) else it })
}

/** Forgets a place and the exact positions behind it. */
fun Store.forgetPlace(placeId: Long): Store =
    copy(places = places.filterNot { it.id == placeId }, payments = payments.map { if (it.placeId == placeId) it.copy(placeId = null, spot = null) else it })

fun Store.forgetAllPlaces(): Store = copy(places = emptyList(), payments = payments.map { it.copy(placeId = null, spot = null) })

/** "3 km south of Home", for a place with no name yet. */
fun Store.describe(place: Place): String {
    if (place.name.isNotBlank() || place.area.isNotBlank()) return place.shown
    val lat = place.lat ?: return place.shown
    val lon = place.lon ?: return place.shown
    val anchor = places.filter { it.id != place.id && it.name.isNotBlank() && it.lat != null }.minByOrNull { metres(it.lat!!, it.lon!!, lat, lon) } ?: return place.shown
    val m = metres(anchor.lat!!, anchor.lon!!, lat, lon)
    val dLat = lat - anchor.lat
    val dLon = (lon - anchor.lon!!) * Math.cos(Math.toRadians(lat))
    val way = if (abs(dLat) >= abs(dLon)) (if (dLat > 0) "north" else "south") else (if (dLon > 0) "east" else "west")
    val far = if (m < 950) "${(m / 100).toInt().coerceAtLeast(1) * 100} m" else "${Math.round(m / 1000)} km"
    return "$far $way of ${anchor.name}"
}

/** Old alert text, left-out alerts and exact positions are removed after 120 days. Place names stay. */
fun Store.cleanUp(now: Long): Store {
    val cut = now - KEEP_DAYS * DAY_MS
    return copy(
        // Alerts that were left out go entirely. Counted ones keep their record, without the text.
        alerts = alerts.filterNot { it.at < cut && it.result == AlertResult.IGNORED }.map { if (it.at < cut && it.body.isNotEmpty()) it.copy(body = "") else it },
        payments = payments.map { if (it.spot != null && it.spot.at < cut) it.copy(spot = null) else it },
    ).tidyQuestions(now)
}
