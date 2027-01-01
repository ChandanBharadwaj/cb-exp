package kere.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Every row of the Alerts table in section 16 of the specification. */
class SpecAlertsTest {

    @Test
    fun `HDFC sent alert is money out by UPI from account 1234`() {
        val payment = paid(sms(Fixtures.HDFC_UPI_SENT, sender = "AX-HDFCBK"))
        assertEquals(65_000, payment.paise)
        assertEquals(Direction.OUT, payment.direction)
        assertEquals("RAMESH KUMAR", payment.payee)
        assertEquals("Ramesh Kumar", payment.displayPayee)
        assertEquals(Channel.UPI, payment.channel)
        assertEquals("HDFC", payment.bank)
        assertEquals("1234", payment.accountDigits)
        assertEquals("636512345678", payment.reference)
        assertFalse(payment.reversal)
    }

    @Test
    fun `ICICI debit stays money out although the text says the payee was credited`() {
        val payment = paid(sms(Fixtures.ICICI_UPI_DEBIT, sender = "AD-ICICIB"))
        assertEquals(65_000, payment.paise)
        assertEquals(Direction.OUT, payment.direction)
        assertEquals("Ramesh Kumar", payment.displayPayee)
        assertEquals("123", payment.accountDigits)
        assertEquals("636512345678", payment.reference)
        assertEquals(Channel.UPI, payment.channel)
    }

    @Test
    fun `ICICI card alert reads the amount spent and not the limit`() {
        val payment = paid(sms(Fixtures.ICICI_CARD_SPENT, sender = "AD-ICICIB"))
        assertEquals(89_900, payment.paise)
        assertEquals(Direction.OUT, payment.direction)
        assertEquals("Amazon Pay In", payment.displayPayee)
        assertEquals(Channel.CARD, payment.channel)
        assertEquals("9876", payment.accountDigits)
        assertEquals("ICICI", payment.bank)
    }

    @Test
    fun `SBI alert with no money sign reads the amount after debited by`() {
        val payment = paid(sms(Fixtures.SBI_UPI_DEBIT, sender = "VM-SBIUPI"))
        assertEquals(15_000, payment.paise)
        assertEquals(Direction.OUT, payment.direction)
        assertEquals("Rajesh Stores", payment.displayPayee)
        assertEquals("SBI", payment.bank)
        assertEquals("1234", payment.accountDigits)
        assertEquals("636512345678", payment.reference)
    }

    @Test
    fun `paid you is money in`() {
        val payment = paid(fromApp(GOOGLE_PAY, Fixtures.GPAY_TITLE, Fixtures.GPAY_PAID_YOU))
        assertEquals(20_000, payment.paise)
        assertEquals(Direction.IN, payment.direction)
        assertEquals("Ravi K", payment.displayPayee)
    }

    @Test
    fun `a one-time code is dropped and never saved`() {
        assertEquals(Reading.Dropped, read(sms(Fixtures.OTP_FOR_PURCHASE)))
    }

    @Test
    fun `a debit that is still to come is ignored as upcoming`() {
        assertEquals("Upcoming payment, not paid yet", ignoredReason(sms(Fixtures.HDFC_MANDATE_UPCOMING)))
    }

    @Test
    fun `a failed payment is ignored`() {
        val alert = fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.UPI_PAYMENT_FAILED)
        assertEquals("Payment failed or was reversed", ignoredReason(alert))
    }
}
