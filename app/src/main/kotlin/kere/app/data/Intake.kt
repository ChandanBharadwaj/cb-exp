package kere.app.data

import kere.capture.Channel
import kere.capture.Direction
import kere.capture.Known
import kere.capture.Mode
import kere.capture.ParsedPayment
import kere.capture.RawAlert
import kere.capture.Reading
import kere.capture.SourceKind
import kere.capture.defaultMode
import kere.capture.fingerprint
import kere.capture.readAlert
import kere.capture.samePayment
import kere.capture.sourceKind
import kere.money.AlertRecord
import kere.money.AlertResult
import kere.money.BillFit
import kere.money.Category
import kere.money.Draft
import kere.money.Origin
import kere.money.Payment
import kere.money.Source
import kere.money.SourceMode
import kere.money.Store
import kere.money.accountFor
import kere.money.addPayment
import kere.money.askAbout
import kere.money.billFor
import kere.money.chooseCategory
import kere.money.isOnlinePayee
import kere.money.linkBill
import kere.money.payeeKey
import kere.money.rollMonth
import kere.money.ym
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/** What came of one alert. [placeFor] is the payment that should get the phone's position, if any. */
data class Taken(val store: Store, val paymentId: Long? = null, val placeFor: Long? = null, val result: AlertResult? = null)

private const val TEN_MINUTES = 10 * 60_000L

/** Section 5 of the spec, steps 1 to 4: turns one alert into a payment, a merge, a review item, or nothing. */
fun Store.takeAlert(alert: RawAlert, zone: ZoneId, label: String = alert.packageName): Taken {
    val print = fingerprint(alert)
    if (alerts.any { it.fingerprint == print }) return Taken(this)
    val kind = sourceKind(alert.packageName)
    val known = sources.find { it.packageName == alert.packageName }
    val reading = readAlert(alert, zone)
    if (reading is Reading.Dropped) return Taken(this)
    // Only a bank or a payment app gets its non-payments kept for the owner to see. A chat message or a
    // personal SMS that is not clearly a payment is never stored.
    val trusted = known?.mode != SourceMode.ASK && known?.mode != SourceMode.IGNORE && defaultMode(alert) == Mode.COUNT
    if (reading !is Reading.Payment && !trusted) return Taken(this)
    // An app is listed in Settings only once it has sent something that looked like money.
    val first = if (known == null && reading !is Reading.Ignored) copy(sources = sources + Source(alert.packageName, label, if (kind == SourceKind.OTHER) SourceMode.ASK else SourceMode.COUNT)) else this
    val mode = when (known?.mode) {
        SourceMode.IGNORE -> Mode.IGNORE
        SourceMode.ASK -> Mode.ASK
        // "Count" for an app still leaves people, phone numbers and offers to the rules for senders.
        SourceMode.COUNT, null -> defaultMode(alert)
    }
    fun note(result: AlertResult, reason: String, paymentId: Long? = null, draft: Draft? = null, on: Store = first) = on.copy(
        nextId = on.nextId + 1,
        alerts = on.alerts + AlertRecord(on.nextId, print, alert.packageName, alert.sender, alert.body, alert.atMillis, result, reason, paymentId, draft),
    )
    return when {
        mode == Mode.IGNORE -> Taken(note(AlertResult.IGNORED, if (known?.mode == SourceMode.IGNORE) "You asked Kere to leave this app out." else "Looks like an offer."), result = AlertResult.IGNORED)
        reading is Reading.Ignored -> Taken(note(AlertResult.IGNORED, reading.reason), result = AlertResult.IGNORED)
        reading is Reading.Review -> Taken(note(AlertResult.REVIEW, reading.reason, draft = reading.payment?.draft()), result = AlertResult.REVIEW)
        reading is Reading.Payment && mode == Mode.ASK -> Taken(
            note(AlertResult.REVIEW, if (known?.mode == SourceMode.ASK) "You asked Kere to check this app with you." else askReason(alert, kind), draft = reading.payment.draft()),
            result = AlertResult.REVIEW,
        )
        reading is Reading.Payment -> {
            val p = reading.payment
            val twin = samePayment(p, alert.packageName, nearby(p))
            if (twin != null) return Taken(note(AlertResult.MERGED, "${sourceOf(twin)} told Kere about the same payment.", twin, on = first.fill(twin, p)), twin, result = AlertResult.MERGED)
            val (saved, id) = first.count(p.draft(), zone, Origin.ALERT)
            val fresh = abs(alert.atMillis - p.atMillis) <= TEN_MINUTES
            val pay = saved.payment(id)!!
            val wantsPlace = saved.settings.trackPlaces && pay.out && pay.billId == null && !pay.online && kind != SourceKind.EMAIL && fresh
            Taken(note(AlertResult.COUNTED, "", id, on = saved), id, id.takeIf { wantsPlace }, AlertResult.COUNTED)
        }
        else -> Taken(this)
    }
}

private fun askReason(alert: RawAlert, kind: SourceKind) = when {
    kind == SourceKind.SMS -> "It came from a person or a phone number, not a bank."
    kind == SourceKind.EMAIL -> "The sender does not look like a bank."
    else -> "Kere does not know this app yet."
}

private fun ParsedPayment.draft() = Draft(paise, direction == Direction.OUT, payee, displayPayee, reference, accountDigits, bank, channel.name, atMillis, reversal)

private fun Store.nearby(p: ParsedPayment): List<Known> = payments.filter { abs(it.at - p.atMillis) <= 3 * 3_600_000L && it.paise == p.paise }.map { pay ->
    Known(pay.id, pay.paise, if (pay.out) Direction.OUT else Direction.IN, pay.at, pay.reference, account(pay.accountId)?.last4.orEmpty(), pay.payee, alerts.filter { it.paymentId == pay.id }.map { it.packageName }.toSet())
}

private fun Store.sourceOf(paymentId: Long): String =
    alerts.firstOrNull { it.paymentId == paymentId }?.let { a -> sources.find { it.packageName == a.packageName }?.label } ?: "Another app"

/** A second alert can add what the first one lacked: the reference, the account, a better name. */
private fun Store.fill(paymentId: Long, p: ParsedPayment): Store = copy(
    payments = payments.map {
        if (it.id != paymentId) it
        else it.copy(
            reference = it.reference.ifEmpty { p.reference },
            accountId = it.accountId ?: accountFor(p.accountDigits, p.bank)?.id,
            payee = if (it.payee.isBlank() || it.payee == UNKNOWN) p.displayPayee.ifBlank { it.payee } else it.payee,
        )
    },
)

const val UNKNOWN = "Unknown"

/** Saves a payment that was read from an alert: its account, bill, category and any question. */
fun Store.count(d: Draft, zone: ZoneId, origin: Origin): Pair<Store, Long> {
    val date = Instant.ofEpochMilli(d.at).atZone(zone).toLocalDate()
    val rolled = rollMonth(date)
    val id = rolled.nextId
    val atm = d.channel == Channel.ATM.name
    val name = d.payee.ifBlank { if (atm) "Cash withdrawal" else UNKNOWN }
    val bill = if (d.out && !atm) rolled.billFor(d.rawPayee.ifBlank { name }, d.paise, date) else null
    val category = rolled.chooseCategory(d.rawPayee.ifBlank { name }, d.out, d.paise, atm, d.reversal, rolled.plan(date.ym)?.incomePaise ?: 0)
    var s = rolled.addPayment(
        Payment(
            id = 0, at = d.at, day = date.toEpochDay(), paise = d.paise, out = d.out, rawPayee = d.rawPayee, payeeKey = payeeKey(d.rawPayee.ifBlank { d.payee }),
            payee = name, category = category, accountId = rolled.accountFor(d.accountDigits, d.bank)?.id, channel = d.channel, reference = d.reference,
            origin = origin, online = isOnlinePayee(name) || d.channel == Channel.CARD.name && isOnlinePayee(d.rawPayee),
        ),
    )
    // A rule the owner made for this payee wins over a guess that it is a bill.
    val ruled = rules.any { it.payeeKey == s.payment(id)!!.payeeKey && it.out == d.out }
    if (bill?.second == BillFit.YES && !ruled) s = s.linkBill(id, bill.first.id)
    return s.askAbout(id, d.at, bill?.takeIf { it.second == BillFit.ASK && !ruled && category == Category.UNCATEGORISED }?.first) to id
}

/** The owner says a waiting alert is a real payment. */
fun Store.acceptAlert(alertId: Long, zone: ZoneId): Store {
    val a = alerts.find { it.id == alertId && it.result == AlertResult.REVIEW } ?: return this
    val d = a.draft ?: return this
    val (s, id) = count(d, zone, Origin.ALERT)
    return s.copy(alerts = s.alerts.map { if (it.id == alertId) it.copy(result = AlertResult.COUNTED, paymentId = id, reason = "You said this is a payment.") else it })
}

/** The owner says a waiting alert is not a payment. */
fun Store.dismissAlert(alertId: Long): Store =
    copy(alerts = alerts.map { if (it.id == alertId && it.result == AlertResult.REVIEW) it.copy(result = AlertResult.IGNORED, reason = "You said this is not a payment.") else it })

fun Store.waitingAlerts(): List<AlertRecord> = alerts.filter { it.result == AlertResult.REVIEW }.sortedByDescending { it.at }

fun Store.setSourceMode(packageName: String, mode: SourceMode): Store = copy(sources = sources.map { if (it.packageName == packageName) it.copy(mode = mode) else it })

/** When the last alert of any kind was seen, for "Tracking may have stopped". */
fun Store.lastAlertAt(): Long? = alerts.maxOfOrNull { it.at }

fun dateOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
