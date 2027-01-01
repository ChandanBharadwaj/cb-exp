package kere.app

import kere.app.data.acceptAlert
import kere.app.data.dismissAlert
import kere.app.data.setSourceMode
import kere.app.data.takeAlert
import kere.app.data.waitingAlerts
import kere.capture.RawAlert
import kere.money.AlertResult
import kere.money.Category
import kere.money.QuestionType
import kere.money.Sample
import kere.money.SourceMode
import kere.money.Store
import kere.money.monthState
import kere.money.openQuestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** Alerts in, payments out: section 5 of the spec, steps 1 to 4, on the sample month. */
class IntakeTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = Sample.today
    private val noon = Sample.millis(today)
    private val sms = "com.google.android.apps.messaging"
    private val phonepe = "com.phonepe.app"
    private val gmail = "com.google.android.gm"

    private fun alert(pkg: String, sender: String, body: String, at: Long = noon, key: String = "k$at$body".hashCode().toString()) = RawAlert(pkg, sender, body, at, key)
    private fun Store.take(pkg: String, sender: String, body: String, at: Long = noon) = takeAlert(alert(pkg, sender, body, at), zone)
    private val left get() = Sample.store.monthState(today).roomPaise

    @Test fun `a bank sms becomes a counted payment with its account and category`() {
        val t = Sample.store.take(sms, "AD-ICICIB-S", "INR 899.00 spent using ICICI Bank Card XX9876 on 19-Jan-27 on AMAZON PAY IN. Avl Limit: INR 1,20,000.00.")
        val p = t.store.payment(t.paymentId!!)!!
        assertEquals(899_00, p.paise)
        assertEquals(Category.SHOPPING, p.category)
        assertEquals("ICICI 9876", t.store.account(p.accountId)?.name)
        assertTrue(p.online)
        assertEquals(left - 899_00, t.store.monthState(today).roomPaise)
        assertEquals(AlertResult.COUNTED, t.store.alerts.single().result)
    }

    @Test fun `the same payment from three apps counts once`() {
        var s = Sample.store.take(phonepe, "PhonePe", "Paid ₹650 to Ramesh Kumar").store
        s = s.take(gmail, "ICICI Bank", "ICICI Bank Acct XX123 debited for Rs 650.00 on 19-Jan-27; RAMESH KUMAR credited. UPI:636512345678.", noon + 120_000).store
        s = s.take(sms, "AD-ICICIB-S", "ICICI Bank Acct XX123 debited for Rs 650.00 on 19-Jan-27; RAMESH KUMAR credited. UPI:636512345678. Call 18002662 for dispute.", noon + 180_000).store
        assertEquals(Sample.store.payments.size + 1, s.payments.size)
        assertEquals(listOf(AlertResult.COUNTED, AlertResult.MERGED, AlertResult.MERGED), s.alerts.map { it.result })
        assertEquals("636512345678", s.payments.last().reference)
        assertEquals(left - 650_00, s.monthState(today).roomPaise)
    }

    @Test fun `the same notification posted again changes nothing`() {
        val once = Sample.store.take(phonepe, "PhonePe", "Paid ₹20 to Tea Stall").store
        assertEquals(once, once.take(phonepe, "PhonePe", "Paid ₹20 to Tea Stall").store)
        val again = once.take(phonepe, "PhonePe", "Paid ₹20 to Tea Stall", noon + 5 * 60_000).store
        assertEquals("two small payments five minutes apart are two payments", once.payments.size + 1, again.payments.size)
    }

    @Test fun `codes are never saved, and offers and failures are kept aside with a reason`() {
        val s = Sample.store
        assertEquals(s, s.take(sms, "AD-ICICIB-S", "482913 is your OTP for Rs 500 at Amazon").store)
        for (text in listOf("Your payment of ₹500 to Zomato failed", "Rs.500 will be debited from A/c XX1234 on 25-01-27 for NETFLIX mandate")) {
            val t = s.take(sms, "AD-ICICIB-S", text)
            assertNull(t.paymentId)
            assertEquals(AlertResult.IGNORED, t.store.alerts.single().result)
            assertTrue(t.store.alerts.single().reason.isNotEmpty())
            assertEquals(s.payments, t.store.payments)
        }
    }

    @Test fun `a message from a person waits for the owner`() {
        val t = Sample.store.take(sms, "+919876543210", "Sent Rs 150 to the milkman, check once")
        assertNull(t.paymentId)
        val waiting = t.store.waitingAlerts().single()
        assertEquals(left, t.store.monthState(today).roomPaise)
        val yes = t.store.acceptAlert(waiting.id, zone)
        assertEquals(left - 150_00, yes.monthState(today).roomPaise)
        assertTrue(yes.waitingAlerts().isEmpty())
        val no = t.store.dismissAlert(waiting.id)
        assertEquals(left, no.monthState(today).roomPaise)
        assertTrue(no.waitingAlerts().isEmpty())
    }

    @Test fun `an app can be left out or checked first`() {
        val seen = Sample.store.take(phonepe, "PhonePe", "Paid ₹20 to Tea Stall").store
        val out = seen.setSourceMode(phonepe, SourceMode.IGNORE).take(phonepe, "PhonePe", "Paid ₹30 to Tea Stall", noon + 3_600_000)
        assertNull(out.paymentId)
        val ask = seen.setSourceMode(phonepe, SourceMode.ASK).take(phonepe, "PhonePe", "Paid ₹30 to Tea Stall", noon + 3_600_000)
        assertEquals(1, ask.store.waitingAlerts().size)
    }

    @Test fun `a bill is paid by its alert, and the room follows the real amount`() {
        val t = Sample.store.take(sms, "AD-ICICIB-S", "ICICI Bank Acct XX123 debited for Rs 2,450.00 on 19-Jan-27; ELECTRICITY BOARD credited. UPI:636512345999.")
        val p = t.store.payment(t.paymentId!!)!!
        assertEquals(Category.FIXED_BILL, p.category)
        val m = t.store.monthState(today)
        assertTrue(m.bills.first { it.bill.name == "Electricity" }.paid)
        assertEquals(left - 150_00, m.roomPaise)
        assertNull("bills keep no place", t.placeFor)
    }

    @Test fun `money in asks what it is, and an unknown payee asks what it was for`() {
        var s = Sample.store.take(phonepe, "PhonePe", "Ravi K paid you ₹1,200.00").store
        assertEquals(left, s.monthState(today).roomPaise)
        s = s.take(phonepe, "PhonePe", "Paid ₹5,200 to Suresh Babu", noon + 60_000).store
        assertEquals(listOf(QuestionType.MONEY_IN, QuestionType.UNKNOWN_PAYEE), s.openQuestions().map { it.type })
    }

    @Test fun `a place is wanted only for a fresh payment made in person with places turned on`() {
        val on = Sample.store.copy(settings = Sample.store.settings.copy(trackPlaces = true))
        assertNotNull(on.take(phonepe, "PhonePe", "Paid ₹250 to Ramesh Kirana").placeFor)
        assertNull(Sample.store.take(phonepe, "PhonePe", "Paid ₹250 to Ramesh Kirana").placeFor)
        assertNull("online", on.take(phonepe, "PhonePe", "Paid ₹250 to Swiggy").placeFor)
        assertNull("email", on.take(gmail, "ICICI Bank", "ICICI Bank Acct XX123 debited for Rs 250.00 on 19-Jan-27; RAMESH KIRANA credited. UPI:636512345111.").placeFor)
        assertNull("money in", on.take(phonepe, "PhonePe", "Ravi K paid you ₹200.00").placeFor)
    }

    @Test fun `a payment in a new month gets that month's bills and shares first`() {
        val feb = Sample.millis(today.plusMonths(1).withDayOfMonth(2))
        val s = Sample.store.take(phonepe, "PhonePe", "Paid ₹250 to Ramesh Kirana", feb).store
        assertEquals(7, s.billMonths.count { it.month == "2027-02" })
        assertEquals(4_000_00, s.contributions.single { it.month == "2027-02" }.paise)
    }

    @Test fun `a payment that could be a bill asks before it is treated as one`() {
        val s = Sample.store.take(phonepe, "PhonePe", "Paid ₹3,600 to Suresh Babu").store
        assertEquals(QuestionType.BILL_MAYBE, s.openQuestions().single().type)
        assertEquals("it counts as spending until the owner says it is the bill", left - 3_600_00, s.monthState(today).roomPaise)
    }

    @Test fun `a chat message or a personal text that is not a payment is never stored`() {
        val s = Sample.store
        assertEquals(s, s.take("com.whatsapp", "Amma", "I sent you the photos, did you see").store)
        assertEquals(s, s.take("com.whatsapp", "Amma", "Call me when you are free").store)
        assertEquals(s, s.take(sms, "Ravi", "Running late, start without me").store)
        assertEquals(s, s.take(sms, "+919876543210", "You have won a prize, click here").store)
    }
}
