package kere.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

/** Step 4: is this the same payment as one already stored? */
class DuplicatesTest {

    /** Stores payments the way the app will: one per fingerprint, and a repeat is merged into the stored one. */
    private class Ledger {
        val payments = mutableListOf<Known>()
        private val fingerprints = mutableSetOf<String>()

        fun take(alert: RawAlert) {
            if (!fingerprints.add(fingerprint(alert))) return
            val new = paid(alert)
            val repeated = samePayment(new, alert.packageName, payments)
            if (repeated == null) payments += stored(payments.size + 1L, new, alert.packageName)
            else payments.replaceAll { if (it.id == repeated) merged(it, new, alert.packageName) else it }
        }

        private fun stored(id: Long, new: ParsedPayment, fromPackage: String) = Known(
            id, new.paise, new.direction, new.atMillis, new.reference, new.accountDigits, new.displayPayee,
            setOf(fromPackage),
        )

        private fun merged(old: Known, new: ParsedPayment, fromPackage: String) = old.copy(
            reference = old.reference.ifEmpty { new.reference },
            accountDigits = old.accountDigits.ifEmpty { new.accountDigits },
            alertPackages = old.alertPackages + fromPackage,
        )
    }

    private fun payment(
        paise: Long = 65_000,
        direction: Direction = Direction.OUT,
        atMillis: Long = ALERT_TIME,
        reference: String = "",
        accountDigits: String = "",
        displayPayee: String = "",
    ) = ParsedPayment(
        paise, direction, displayPayee, displayPayee, reference, accountDigits, "", Channel.UPI,
        reversal = false, atMillis = atMillis, timeFromText = false,
    )

    private fun known(
        id: Long,
        paise: Long = 65_000,
        direction: Direction = Direction.OUT,
        atMillis: Long = ALERT_TIME,
        reference: String = "",
        accountDigits: String = "",
        displayPayee: String = "",
        alertPackages: Set<String> = setOf(PHONEPE),
    ) = Known(id, paise, direction, atMillis, reference, accountDigits, displayPayee, alertPackages)

    // ---- Every row of the Duplicates table in section 16 ----

    @Test
    fun `PhonePe alert, then bank email with a reference, then SMS with the same reference is 1 payment`() {
        val ledger = Ledger()
        ledger.take(fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TO))
        ledger.take(email(Fixtures.BANK_EMAIL_UPI_DEBIT, "ICICI Bank", atMillis = ALERT_TIME + 2 * MINUTE))
        ledger.take(sms(Fixtures.BANK_SMS_UPI_DEBIT, "AD-ICICIB", atMillis = ALERT_TIME + 3 * MINUTE))
        assertEquals(1, ledger.payments.size)
        assertEquals("636512345681", ledger.payments.single().reference)
        assertEquals(setOf(PHONEPE, GMAIL, GOOGLE_MESSAGES), ledger.payments.single().alertPackages)
    }

    @Test
    fun `same amount from two apps, 40 minutes apart, no references is 2 payments`() {
        val ledger = Ledger()
        ledger.take(fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TO))
        ledger.take(fromApp(GOOGLE_PAY, Fixtures.GPAY_TITLE, Fixtures.GPAY_YOU_PAID, ALERT_TIME + 40 * MINUTE))
        assertEquals(2, ledger.payments.size)
    }

    @Test
    fun `two alerts for 20 rupees from PhonePe, 5 minutes apart, are 2 payments`() {
        val ledger = Ledger()
        ledger.take(fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TWENTY, id = 7))
        ledger.take(fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TWENTY, ALERT_TIME + 5 * MINUTE, id = 8))
        assertEquals(2, ledger.payments.size)
    }

    @Test
    fun `same amount with different references is 2 payments`() {
        val ledger = Ledger()
        ledger.take(sms(Fixtures.HDFC_UPI_SENT))
        ledger.take(sms(Fixtures.HDFC_UPI_SENT.replace("636512345678", "636512345999"), atMillis = ALERT_TIME + MINUTE))
        assertEquals(2, ledger.payments.size)
    }

    @Test
    fun `the same notification posted again is 1 payment`() {
        val ledger = Ledger()
        val alert = fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TO)
        ledger.take(alert)
        ledger.take(alert.copy(atMillis = ALERT_TIME + MINUTE))
        assertEquals(1, ledger.payments.size)
    }

    // ---- The rules one by one ----

    @Test
    fun `matching references within 48 hours are the same payment, even from the same app`() {
        val stored = known(1, reference = "636512345678", alertPackages = setOf(GOOGLE_MESSAGES))
        val new = payment(reference = "636512345678", atMillis = ALERT_TIME + 48 * HOUR)
        assertEquals(1, samePayment(new, GOOGLE_MESSAGES, listOf(stored)))
    }

    @Test
    fun `matching references more than 48 hours apart are different payments`() {
        val stored = known(1, reference = "636512345678")
        val new = payment(reference = "636512345678", atMillis = ALERT_TIME + 48 * HOUR + 1)
        assertNull(samePayment(new, GMAIL, listOf(stored)))
    }

    @Test
    fun `different references are different payments`() {
        val stored = known(1, reference = "636512345678")
        assertNull(samePayment(payment(reference = "636512345999"), GMAIL, listOf(stored)))
    }

    @Test
    fun `different account digits are different payments`() {
        val stored = known(1, accountDigits = "1234")
        assertNull(samePayment(payment(accountDigits = "9876"), GMAIL, listOf(stored)))
    }

    @Test
    fun `three digits that end a four digit number are the same account`() {
        val stored = known(1, accountDigits = "4123")
        assertEquals(1, samePayment(payment(accountDigits = "123"), GMAIL, listOf(stored)))
    }

    @Test
    fun `a payment that already has an alert from this app is a different payment`() {
        val stored = known(1, alertPackages = setOf(PHONEPE))
        assertNull(samePayment(payment(), PHONEPE, listOf(stored)))
    }

    @Test
    fun `30 minutes apart is the same payment and a moment more is not`() {
        val stored = known(1)
        assertEquals(1, samePayment(payment(atMillis = ALERT_TIME + 30 * MINUTE), GMAIL, listOf(stored)))
        assertEquals(1, samePayment(payment(atMillis = ALERT_TIME - 30 * MINUTE), GMAIL, listOf(stored)))
        assertNull(samePayment(payment(atMillis = ALERT_TIME + 30 * MINUTE + 1), GMAIL, listOf(stored)))
    }

    @Test
    fun `another amount or direction is a different payment`() {
        val stored = known(1)
        assertNull(samePayment(payment(paise = 65_100), GMAIL, listOf(stored)))
        assertNull(samePayment(payment(direction = Direction.IN), GMAIL, listOf(stored)))
    }

    @Test
    fun `when several fit, a similar payee name is preferred`() {
        val near = known(1, atMillis = ALERT_TIME + MINUTE, displayPayee = "City Parking")
        val alike = known(2, atMillis = ALERT_TIME + 10 * MINUTE, displayPayee = "Ramesh Kirana")
        val new = payment(displayPayee = "Ramesh Kirana Stores")
        assertEquals(2, samePayment(new, GMAIL, listOf(near, alike)))
    }

    @Test
    fun `a name and a UPI ID that share a word are similar`() {
        val near = known(1, atMillis = ALERT_TIME + MINUTE, displayPayee = "City Parking")
        val alike = known(2, atMillis = ALERT_TIME + 10 * MINUTE, displayPayee = "ramesh@okicici")
        assertEquals(2, samePayment(payment(displayPayee = "Ramesh Kumar"), GMAIL, listOf(near, alike)))
    }

    @Test
    fun `when several fit and no name is similar, the closest in time is chosen`() {
        val far = known(1, atMillis = ALERT_TIME - 20 * MINUTE)
        val near = known(2, atMillis = ALERT_TIME + 2 * MINUTE)
        assertEquals(2, samePayment(payment(), GMAIL, listOf(far, near)))
    }

    @Test
    fun `nothing stored means a new payment`() {
        assertNull(samePayment(payment(), GMAIL, emptyList()))
    }

    // ---- Payee key ----

    @Test
    fun `the payee key keeps only letters, digits and the at sign, in lower case`() {
        assertEquals("rameshkumar", payeeKey("RAMESH KUMAR"))
        assertEquals("ramesh@okicici", payeeKey("ramesh@okicici"))
        assertEquals("mcdonalds12", payeeKey("McDonald's #12"))
        assertEquals("", payeeKey(" - "))
    }
}
