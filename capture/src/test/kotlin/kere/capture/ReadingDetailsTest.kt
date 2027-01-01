package kere.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Amount formats, balances, payee names and payment times. */
class ReadingDetailsTest {

    @Test
    fun `amounts are read in every usual form`() {
        assertEquals(12_000_050, paid(sms(Fixtures.AMOUNT_WITH_LAKH_COMMAS)).paise)
        assertEquals(65_000, paid(sms(Fixtures.AMOUNT_INR_WHOLE)).paise)
        assertEquals(65_000, paid(sms(Fixtures.AMOUNT_RUPEE_SIGN)).paise)
        assertEquals(65_000, paid(sms(Fixtures.AMOUNT_SLASH_DASH)).paise)
    }

    @Test
    fun `a balance that comes before the amount is not the amount`() {
        assertEquals(65_000, paid(sms(Fixtures.BALANCE_BEFORE_AMOUNT)).paise)
    }

    @Test
    fun `a balance with a money sign is not the amount when the amount has none`() {
        assertEquals(15_000, paid(sms(Fixtures.BALANCE_AFTER_AMOUNT_WITHOUT_SIGN)).paise)
    }

    @Test
    fun `limits and balances written in other ways are not the amount`() {
        assertEquals(89_900, paid(sms(Fixtures.AXIS_CARD_SPENT_LINES)).paise)
        assertEquals(89_900, paid(email(Fixtures.ICICI_EMAIL_CARD_USED, Fixtures.ICICI_EMAIL_SENDER)).paise)
        assertEquals(200_000, paid(sms(Fixtures.SBI_ATM_WITHDRAWAL)).paise)
        assertEquals(20_000, paid(sms(Fixtures.AXIS_UPI_CREDIT_ONE_LINE)).paise)
    }

    @Test
    fun `a name in capitals is tidied and the raw name is kept`() {
        val payment = paid(sms(Fixtures.AMOUNT_INR_WHOLE))
        assertEquals("RAMESH KUMAR", payment.payee)
        assertEquals("Ramesh Kumar", payment.displayPayee)
    }

    @Test
    fun `a name already in mixed case is left as it is`() {
        val payment = paid(fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PAID_TO_MIXED_CASE_NAME))
        assertEquals("McDonald's", payment.displayPayee)
    }

    @Test
    fun `a UPI ID is kept as it is when there is no name`() {
        val payment = paid(sms(Fixtures.HDFC_UPI_DEBIT_TO_UPI_ID))
        assertEquals("ramesh@okicici", payment.displayPayee)
    }

    @Test
    fun `odd text is read without an error`() {
        for (text in Fixtures.ODD_TEXTS) {
            read(sms(text))
            read(fromApp(PHONEPE, title = text, body = text))
        }
    }

    @Test
    fun `a date that cannot exist is not believed`() {
        val payment = paid(sms(Fixtures.ODD_TEXTS.first { "31/02/26" in it }))
        assertEquals(ALERT_TIME, payment.atMillis)
        assertFalse(payment.timeFromText)
    }

    @Test
    fun `a date and time in the text give the payment time`() {
        val payment = paid(sms(Fixtures.AXIS_UPI_DEBIT, atMillis = millis("2026-12-30T14:09:00")))
        assertEquals(millis("2026-12-30T14:05:33"), payment.atMillis)
        assertTrue(payment.timeFromText)
    }

    @Test
    fun `a date from the day before the alert gives the last second of that day`() {
        val payment = paid(sms(Fixtures.DEBIT_DATED_YESTERDAY, atMillis = millis("2026-12-31T00:01:00")))
        assertEquals(millis("2026-12-30T23:59:59"), payment.atMillis)
        assertTrue(payment.timeFromText)
    }

    @Test
    fun `a date far from the alert is not believed`() {
        val payment = paid(sms(Fixtures.DEBIT_DATED_LAST_YEAR))
        assertEquals(ALERT_TIME, payment.atMillis)
        assertFalse(payment.timeFromText)
    }

    @Test
    fun `an alert with no date keeps the alert time`() {
        val payment = paid(fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TO))
        assertEquals(ALERT_TIME, payment.atMillis)
        assertFalse(payment.timeFromText)
    }
}
