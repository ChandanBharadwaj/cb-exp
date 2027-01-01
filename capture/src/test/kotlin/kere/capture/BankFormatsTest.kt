package kere.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The usual alert formats of the owner's banks, and of HDFC. */
class BankFormatsTest {

    private fun assertRead(
        payment: ParsedPayment,
        paise: Long,
        direction: Direction,
        displayPayee: String,
        channel: Channel,
        bank: String,
        accountDigits: String,
        reference: String = "",
    ) {
        assertEquals(paise, payment.paise)
        assertEquals(direction, payment.direction)
        assertEquals(displayPayee, payment.displayPayee)
        assertEquals(channel, payment.channel)
        assertEquals(bank, payment.bank)
        assertEquals(accountDigits, payment.accountDigits)
        assertEquals(reference, payment.reference)
    }

    // ---- ICICI ----

    @Test
    fun `ICICI UPI debit with its dispute lines`() {
        val payment = paid(sms(Fixtures.ICICI_UPI_DEBIT_WITH_WARNING, sender = "AD-ICICIB"))
        assertRead(payment, 65_000, Direction.OUT, "Ramesh Kumar", Channel.UPI, "ICICI", "123", "636512345678")
    }

    @Test
    fun `ICICI UPI credit`() {
        val payment = paid(sms(Fixtures.ICICI_UPI_CREDIT, sender = "AD-ICICIB"))
        assertRead(payment, 65_000, Direction.IN, "Ramesh Kumar", Channel.UPI, "ICICI", "123", "636512345678")
    }

    @Test
    fun `ICICI credit card spend with its warning`() {
        val payment = paid(sms(Fixtures.ICICI_CARD_SPENT_WITH_WARNING, sender = "AD-ICICIB"))
        assertRead(payment, 89_900, Direction.OUT, "Amazon Pay In", Channel.CARD, "ICICI", "9876")
    }

    @Test
    fun `ICICI NEFT credit is a bank transfer and the balance is not the amount`() {
        val payment = paid(sms(Fixtures.ICICI_NEFT_CREDIT, sender = "AD-ICICIB"))
        assertRead(payment, 5_000_000, Direction.IN, "Acme Corp", Channel.BANK, "ICICI", "123", "HDFCN52026123012345")
    }

    @Test
    fun `ICICI mandate debit names the payee straight after Info`() {
        val payment = paid(sms(Fixtures.ICICI_ACH_DEBIT, sender = "AD-ICICIB"))
        assertRead(payment, 64_900, Direction.OUT, "Ach*Netflix", Channel.BANK, "ICICI", "123")
        assertEquals("ACH*NETFLIX", payment.payee)
    }

    @Test
    fun `ICICI iMobile alert is read with its title in front`() {
        val payment = paid(fromApp(IMOBILE, Fixtures.ICICI_IMOBILE_TITLE, Fixtures.ICICI_IMOBILE_DEBIT))
        assertRead(payment, 65_000, Direction.OUT, "Ramesh Kumar", Channel.UPI, "ICICI", "123", "636512345678")
    }

    @Test
    fun `ICICI credit card email`() {
        val payment = paid(email(Fixtures.ICICI_EMAIL_CARD_USED, sender = Fixtures.ICICI_EMAIL_SENDER))
        assertRead(payment, 89_900, Direction.OUT, "Amazon Pay In", Channel.CARD, "ICICI", "9876")
        assertEquals(millis("2026-12-30T14:05:33"), payment.atMillis)
        assertTrue(payment.timeFromText)
    }

    @Test
    fun `ICICI account debit email`() {
        val payment = paid(email(Fixtures.ICICI_EMAIL_ACCOUNT_DEBIT, sender = "ICICI Bank"))
        assertRead(payment, 65_000, Direction.OUT, "Ramesh Kumar", Channel.UPI, "ICICI", "123", "636512345678")
    }

    // ---- SBI ----

    @Test
    fun `SBI UPI debit with its warning`() {
        val payment = paid(sms(Fixtures.SBI_UPI_DEBIT_WITH_WARNING, sender = "VM-SBIUPI"))
        assertRead(payment, 15_000, Direction.OUT, "Rajesh Stores", Channel.UPI, "SBI", "1234", "636512345678")
    }

    @Test
    fun `SBI user debit`() {
        val payment = paid(sms(Fixtures.SBI_USER_DEBIT, sender = "VM-SBIUPI"))
        assertRead(payment, 50_000, Direction.OUT, "Ramesh Kumar", Channel.UPI, "SBI", "1234", "636512345678")
    }

    @Test
    fun `SBI user credit`() {
        val payment = paid(sms(Fixtures.SBI_USER_CREDIT, sender = "VM-SBIUPI"))
        assertRead(payment, 20_000, Direction.IN, "Ravi K", Channel.UPI, "SBI", "1234", "636512345679")
    }

    @Test
    fun `SBI UPI credit with no money sign`() {
        val payment = paid(sms(Fixtures.SBI_UPI_CREDIT, sender = "VM-SBIUPI"))
        assertRead(payment, 20_000, Direction.IN, "Ravi K", Channel.UPI, "SBI", "1234", "636512345679")
    }

    @Test
    fun `SBI deposit reads the last four digits of a long account number and keeps a title in the name`() {
        val payment = paid(sms(Fixtures.SBI_DEPOSIT_CREDIT, sender = "VM-SBIINB"))
        assertRead(payment, 500_000, Direction.IN, "Mr. Ravi K", Channel.BANK, "SBI", "1234")
    }

    @Test
    fun `SBI Card spend`() {
        val payment = paid(sms(Fixtures.SBI_CARD_SPENT, sender = "JM-SBICRD"))
        assertRead(payment, 89_900, Direction.OUT, "Amazon", Channel.CARD, "SBI", "9876")
    }

    @Test
    fun `SBI ATM withdrawal has no payee and the balance is not the amount`() {
        val payment = paid(sms(Fixtures.SBI_ATM_WITHDRAWAL, sender = "VM-ATMSBI"))
        assertRead(payment, 200_000, Direction.OUT, "", Channel.ATM, "SBI", "1234", "1234")
        assertEquals("", payment.payee)
    }

    @Test
    fun `SBI debit card purchase is a card payment although its reference has 12 digits`() {
        val payment = paid(sms(Fixtures.SBI_DEBIT_CARD_PURCHASE, sender = "VM-SBIINB"))
        assertRead(payment, 89_900, Direction.OUT, "Amazon", Channel.CARD, "SBI", "9876", "636512345678")
    }

    // ---- Axis ----

    @Test
    fun `Axis UPI debit on several lines`() {
        val payment = paid(sms(Fixtures.AXIS_UPI_DEBIT, sender = "AX-AXISBK"))
        assertRead(payment, 65_000, Direction.OUT, "Ramesh Kumar", Channel.UPI, "Axis", "1234", "636512345678")
        assertEquals(millis("2026-12-30T14:05:33"), payment.atMillis)
        assertTrue(payment.timeFromText)
    }

    @Test
    fun `Axis alerts that begin with Debit or Credit`() {
        val debit = paid(sms(Fixtures.AXIS_UPI_DEBIT_OLDER, sender = "AX-AXISBK"))
        assertRead(debit, 65_000, Direction.OUT, "Ramesh Kumar", Channel.UPI, "Axis", "1234", "636512345678")
        val credit = paid(sms(Fixtures.AXIS_UPI_CREDIT_OLDER, sender = "AX-AXISBK"))
        assertRead(credit, 20_000, Direction.IN, "Ravi K", Channel.UPI, "Axis", "1234", "636512345679")
    }

    @Test
    fun `Axis UPI credit names the payer and not the payer's bank`() {
        val payment = paid(sms(Fixtures.AXIS_UPI_CREDIT, sender = "AX-AXISBK"))
        assertRead(payment, 20_000, Direction.IN, "Ravi K", Channel.UPI, "Axis", "1234", "636512345679")
    }

    @Test
    fun `Axis UPI credit on one line`() {
        val payment = paid(sms(Fixtures.AXIS_UPI_CREDIT_ONE_LINE, sender = "AX-AXISBK"))
        assertRead(payment, 20_000, Direction.IN, "Ravi K", Channel.UPI, "Axis", "1234", "636512345679")
    }

    @Test
    fun `Axis card spend on one line`() {
        val payment = paid(sms(Fixtures.AXIS_CARD_SPENT, sender = "AX-AXISBK"))
        assertRead(payment, 89_900, Direction.OUT, "Amazon", Channel.CARD, "Axis", "9876")
        assertEquals(millis("2026-12-30T14:05:33"), payment.atMillis)
    }

    @Test
    fun `Axis card spend on several lines`() {
        val payment = paid(sms(Fixtures.AXIS_CARD_SPENT_LINES, sender = "AX-AXISBK"))
        assertRead(payment, 89_900, Direction.OUT, "Amazon", Channel.CARD, "Axis", "9876")
    }

    @Test
    fun `the bank is read from the text when the sender does not name it`() {
        val payment = paid(sms(Fixtures.AXIS_CARD_SPENT, sender = "+919812345678"))
        assertEquals("Axis", payment.bank)
    }

    // ---- HDFC ----

    @Test
    fun `HDFC debit to a UPI ID keeps the UPI ID as it is`() {
        val payment = paid(sms(Fixtures.HDFC_UPI_DEBIT_TO_UPI_ID, sender = "AX-HDFCBK"))
        assertRead(payment, 65_000, Direction.OUT, "ramesh@okicici", Channel.UPI, "HDFC", "1234", "636512345678")
        assertEquals("ramesh@okicici", payment.payee)
    }

    @Test
    fun `HDFC received alert ends the name before the account`() {
        val payment = paid(sms(Fixtures.HDFC_UPI_RECEIVED, sender = "AX-HDFCBK"))
        assertRead(payment, 20_000, Direction.IN, "Ravi K", Channel.UPI, "HDFC", "1234", "636512345679")
    }

    @Test
    fun `a name is preferred over a UPI ID`() {
        val payment = paid(sms(Fixtures.HDFC_UPI_DEBIT_ID_AND_NAME, sender = "AX-HDFCBK"))
        assertEquals("Ramesh Kumar", payment.displayPayee)
    }

    @Test
    fun `a date with no time on the day of the alert keeps the alert time`() {
        val payment = paid(sms(Fixtures.HDFC_UPI_SENT, sender = "AX-HDFCBK"))
        assertEquals(ALERT_TIME, payment.atMillis)
        assertFalse(payment.timeFromText)
    }
}
