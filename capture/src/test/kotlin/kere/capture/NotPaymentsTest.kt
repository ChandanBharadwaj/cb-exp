package kere.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Alerts that must not be counted: codes, offers, bills, upcoming, failed and requested payments. */
class NotPaymentsTest {

    private fun assertDropped(body: String) = assertEquals(Reading.Dropped, read(sms(body)), body)

    private fun assertIgnored(reason: String, body: String) = assertEquals(reason, ignoredReason(sms(body)), body)

    // ---- One-time codes ----

    @Test
    fun `texts that hold a code are dropped`() {
        assertDropped(Fixtures.OTP_FOR_PURCHASE)
        assertDropped(Fixtures.OTP_FOR_CARD)
        assertDropped(Fixtures.ONE_TIME_PASSWORD)
        assertDropped(Fixtures.VERIFICATION_CODE)
        assertDropped(Fixtures.UPI_PIN_CHANGED)
    }

    @Test
    fun `a code is dropped when the warning comes before it`() {
        assertDropped(Fixtures.OTP_WARNING_FIRST)
    }

    @Test
    fun `a code is dropped although the text has a money word, because nothing was paid`() {
        assertDropped(Fixtures.OTP_ALSO_SENT_BY_EMAIL)
    }

    @Test
    fun `a real debit that ends with an OTP warning is kept`() {
        val payment = paid(sms(Fixtures.DEBIT_WITH_OTP_WARNING))
        assertEquals(65_000, payment.paise)
        assertEquals("Ramesh Kumar", payment.displayPayee)
        assertEquals("636512345678", payment.reference)
    }

    @Test
    fun `a real debit that names the UPI PIN is kept`() {
        assertEquals(65_000, paid(sms(Fixtures.DEBIT_THAT_NAMES_UPI_PIN)).paise)
    }

    @Test
    fun `text hidden by Android goes to review`() {
        val review = assertIs<Reading.Review>(read(sms(Fixtures.HIDDEN_BY_ANDROID)))
        assertEquals("Android hid the text of this alert", review.reason)
        assertNull(review.payment)
    }

    // ---- Ignored with a reason ----

    @Test
    fun `offers are ignored`() {
        val reason = "Looks like an offer"
        assertIgnored(reason, Fixtures.OFFER_LOAN)
        assertIgnored(reason, Fixtures.OFFER_UP_TO)
        assertIgnored(reason, Fixtures.OFFER_WIN)
        assertIgnored(reason, Fixtures.OFFER_COUPON)
    }

    @Test
    fun `bills and reminders are ignored`() {
        val reason = "Bill or reminder"
        assertIgnored(reason, Fixtures.CARD_BILL_DUE)
        assertIgnored(reason, Fixtures.CARD_STATEMENT)
        assertIgnored(reason, Fixtures.BILL_OVERDUE)
    }

    @Test
    fun `upcoming payments are ignored`() {
        val reason = "Upcoming payment, not paid yet"
        assertIgnored(reason, Fixtures.HDFC_MANDATE_UPCOMING)
        assertIgnored(reason, Fixtures.ICICI_AUTOPAY_UPCOMING)
        assertIgnored(reason, Fixtures.AXIS_MANDATE_SCHEDULED)
    }

    @Test
    fun `failed payments are ignored`() {
        val reason = "Payment failed or was reversed"
        assertIgnored(reason, Fixtures.UPI_PAYMENT_FAILED)
        assertIgnored(reason, Fixtures.CARD_DECLINED)
        assertIgnored(reason, Fixtures.UPI_UNSUCCESSFUL)
    }

    @Test
    fun `payment requests are ignored although one says received`() {
        val reason = "Payment request"
        assertIgnored(reason, Fixtures.GPAY_REQUESTED)
        assertIgnored(reason, Fixtures.COLLECT_REQUEST)
    }

    @Test
    fun `an amount with no sign that money moved is ignored`() {
        assertIgnored("No sign that money moved", Fixtures.AMOUNT_NOT_MOVED)
    }

    // ---- No amount ----

    @Test
    fun `a money word with no amount goes to review`() {
        val review = assertIs<Reading.Review>(read(sms(Fixtures.DEBITED_NO_AMOUNT)))
        assertEquals("The amount could not be read", review.reason)
        assertNull(review.payment)
    }

    @Test
    fun `text with no amount and no money word is dropped`() {
        assertDropped(Fixtures.CHAT_MESSAGE)
    }

    // ---- Whole words ----

    @Test
    fun `a shop called Darwin is not an offer to win`() {
        val payment = paid(fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PAID_TO_DARWIN))
        assertEquals("Darwin Stores", payment.displayPayee)
    }

    @Test
    fun `keywords are found in any letter case`() {
        assertIgnored("Looks like an offer", Fixtures.OFFER_WIN.uppercase())
        assertDropped(Fixtures.OTP_FOR_PURCHASE.lowercase())
    }
}
