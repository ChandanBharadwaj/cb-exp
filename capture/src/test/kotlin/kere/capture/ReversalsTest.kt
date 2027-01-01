package kere.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Money that came back is money in, marked as a reversal. Money that has not come back yet is not counted. */
class ReversalsTest {

    @Test
    fun `a failed payment whose amount has been reversed is money in`() {
        val payment = paid(sms(Fixtures.UPI_REVERSED))
        assertTrue(payment.reversal)
        assertEquals(Direction.IN, payment.direction)
        assertEquals(50_000, payment.paise)
        assertEquals("Zomato", payment.displayPayee)
        assertEquals("1234", payment.accountDigits)
        assertEquals("636512345680", payment.reference)
    }

    @Test
    fun `a refund credited to a card is money in`() {
        val payment = paid(sms(Fixtures.CARD_REFUND, sender = "AD-ICICIB"))
        assertTrue(payment.reversal)
        assertEquals(Direction.IN, payment.direction)
        assertEquals(89_900, payment.paise)
        assertEquals("Amazon", payment.displayPayee)
        assertEquals(Channel.CARD, payment.channel)
    }

    @Test
    fun `an amount credited back is money in with no payee`() {
        val payment = paid(sms(Fixtures.CREDITED_BACK))
        assertTrue(payment.reversal)
        assertEquals(Direction.IN, payment.direction)
        assertEquals("", payment.displayPayee)
        assertEquals("636512345680", payment.reference)
    }

    @Test
    fun `a reversal with no amount goes to review`() {
        val review = assertIs<Reading.Review>(read(sms(Fixtures.REVERSAL_NO_AMOUNT)))
        assertEquals("The amount could not be read", review.reason)
    }

    @Test
    fun `a failed payment that will be refunded later is only a failed payment`() {
        assertEquals("Payment failed or was reversed", ignoredReason(sms(Fixtures.UPI_FAILED_REFUND_LATER)))
    }

    @Test
    fun `a refund that has not arrived yet is not counted`() {
        assertEquals("Upcoming payment, not paid yet", ignoredReason(sms(Fixtures.REFUND_NOT_YET_BACK)))
    }
}
