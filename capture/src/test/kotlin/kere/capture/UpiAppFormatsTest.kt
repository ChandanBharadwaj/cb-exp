package kere.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** PhonePe and Google Pay notifications. */
class UpiAppFormatsTest {

    private fun phonePe(body: String) = fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, body)
    private fun googlePay(body: String) = fromApp(GOOGLE_PAY, Fixtures.GPAY_TITLE, body)

    private fun assertRead(payment: ParsedPayment, paise: Long, direction: Direction, displayPayee: String) {
        assertEquals(paise, payment.paise)
        assertEquals(direction, payment.direction)
        assertEquals(displayPayee, payment.displayPayee)
        assertEquals(Channel.UPI, payment.channel)
        assertEquals("", payment.bank)
    }

    @Test
    fun `paid amount to name`() {
        assertRead(paid(phonePe(Fixtures.PHONEPE_PAID_TO)), 25_000, Direction.OUT, "Ramesh Kirana")
    }

    @Test
    fun `amount paid to name`() {
        assertRead(paid(phonePe(Fixtures.PHONEPE_AMOUNT_PAID_TO)), 25_000, Direction.OUT, "Ramesh Kirana")
    }

    @Test
    fun `you paid amount to name`() {
        assertRead(paid(googlePay(Fixtures.GPAY_YOU_PAID)), 25_000, Direction.OUT, "Ramesh Kirana")
    }

    @Test
    fun `name paid you amount`() {
        assertRead(paid(googlePay(Fixtures.GPAY_PAID_YOU)), 20_000, Direction.IN, "Ravi K")
    }

    @Test
    fun `name has sent you amount`() {
        assertRead(paid(googlePay(Fixtures.GPAY_SENT_YOU)), 20_000, Direction.IN, "Ravi K")
    }

    @Test
    fun `you received amount from name`() {
        assertRead(paid(googlePay(Fixtures.GPAY_RECEIVED_FROM)), 20_000, Direction.IN, "Ravi K")
    }

    @Test
    fun `payment to name successful with an amount is money out`() {
        assertRead(paid(phonePe(Fixtures.PAYMENT_SUCCESSFUL)), 25_000, Direction.OUT, "Ramesh Kirana")
    }

    @Test
    fun `payment to name successful with no amount goes to review`() {
        val review = assertIs<Reading.Review>(read(phonePe(Fixtures.PAYMENT_SUCCESSFUL_NO_AMOUNT)))
        assertEquals("The amount could not be read", review.reason)
        assertNull(review.payment)
    }

    @Test
    fun `the message is read when the app puts it in the title`() {
        val alert = fromApp(GOOGLE_PAY, title = Fixtures.GPAY_PAID_YOU, body = "Tap to see the payment")
        assertRead(paid(alert), 20_000, Direction.IN, "Ravi K")
    }

    @Test
    fun `the name is read when the title holds it and the text holds the rest`() {
        val alert = fromApp(GOOGLE_PAY, title = "Ravi K", body = "paid you ₹200.00")
        assertRead(paid(alert), 20_000, Direction.IN, "Ravi K")
    }
}
