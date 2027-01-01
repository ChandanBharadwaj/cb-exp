package kere.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

/** Step 1 (fingerprint) and step 2 (the source) of reading a notification. */
class SourcesTest {

    private fun smsFrom(sender: String, isContact: Boolean = false) =
        sms(Fixtures.HDFC_UPI_SENT, sender).copy(senderIsContact = isContact)

    // ---- Known apps ----

    @Test
    fun `every app in the specification table has its kind`() {
        assertEquals(SourceKind.SMS, sourceKind("com.google.android.apps.messaging"))
        assertEquals(SourceKind.SMS, sourceKind("com.samsung.android.messaging"))
        assertEquals(SourceKind.EMAIL, sourceKind("com.google.android.gm"))
        assertEquals(SourceKind.UPI_APP, sourceKind("com.phonepe.app"))
        assertEquals(SourceKind.UPI_APP, sourceKind("com.google.android.apps.nbu.paisa.user"))
        assertEquals(SourceKind.UPI_APP, sourceKind("net.one97.paytm"))
        assertEquals(SourceKind.UPI_APP, sourceKind("in.org.npci.upiapp"))
        assertEquals(SourceKind.UPI_APP, sourceKind("com.dreamplug.androidapp"))
    }

    @Test
    fun `a bank app and an unknown app have their kinds`() {
        assertEquals(SourceKind.BANK_APP, sourceKind(IMOBILE))
        assertEquals(SourceKind.OTHER, sourceKind(UNKNOWN_APP))
    }

    // ---- Default mode ----

    @Test
    fun `payment apps and bank apps are counted`() {
        assertEquals(Mode.COUNT, defaultMode(fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TO)))
        assertEquals(Mode.COUNT, defaultMode(fromApp(IMOBILE, Fixtures.ICICI_IMOBILE_TITLE, Fixtures.ICICI_IMOBILE_DEBIT)))
    }

    @Test
    fun `SMS from a business header is counted`() {
        assertEquals(Mode.COUNT, defaultMode(smsFrom("AD-ICICIB")))
        assertEquals(Mode.COUNT, defaultMode(smsFrom("VM-SBIUPI-T")))
        assertEquals(Mode.COUNT, defaultMode(smsFrom("AX-AXISBK-S")))
        assertEquals(Mode.COUNT, defaultMode(smsFrom("DL-UIDAI-G")))
    }

    @Test
    fun `SMS from a promotional header is ignored`() {
        assertEquals(Mode.IGNORE, defaultMode(smsFrom("AD-ICICIB-P")))
    }

    @Test
    fun `SMS from a phone number or a saved contact asks`() {
        assertEquals(Mode.ASK, defaultMode(smsFrom("+91 98123 45678")))
        assertEquals(Mode.ASK, defaultMode(smsFrom("9812345678")))
        assertEquals(Mode.ASK, defaultMode(smsFrom("Ravi K", isContact = true)))
        assertEquals(Mode.ASK, defaultMode(smsFrom("AD-ICICIB", isContact = true)))
    }

    @Test
    fun `SMS from a name counts only when the name is a bank`() {
        assertEquals(Mode.COUNT, defaultMode(smsFrom("ICICI Bank")))
        assertEquals(Mode.ASK, defaultMode(smsFrom("Ravi K")))
    }

    @Test
    fun `email is counted only when the sender names a bank or card`() {
        assertEquals(Mode.COUNT, defaultMode(email(Fixtures.ICICI_EMAIL_CARD_USED, sender = "ICICI Bank Credit Cards")))
        assertEquals(Mode.COUNT, defaultMode(email(Fixtures.ICICI_EMAIL_CARD_USED, sender = "SBI Card")))
        assertEquals(Mode.COUNT, defaultMode(email(Fixtures.ICICI_EMAIL_CARD_USED, sender = "Axis Bank Alerts")))
        assertEquals(Mode.ASK, defaultMode(email(Fixtures.ICICI_EMAIL_CARD_USED, sender = "Ravi K")))
    }

    @Test
    fun `any other app asks`() {
        assertEquals(Mode.ASK, defaultMode(fromApp(UNKNOWN_APP, "Ravi K", Fixtures.GPAY_PAID_YOU)))
    }

    // ---- Fingerprint ----

    @Test
    fun `the same message has the same fingerprint`() {
        assertEquals(fingerprint(sms(Fixtures.HDFC_UPI_SENT)), fingerprint(sms(Fixtures.HDFC_UPI_SENT)))
    }

    @Test
    fun `a message with another time or another text has another fingerprint`() {
        val first = fingerprint(sms(Fixtures.PHONEPE_PAID_TWENTY))
        assertNotEquals(first, fingerprint(sms(Fixtures.PHONEPE_PAID_TWENTY, atMillis = ALERT_TIME + 1)))
        assertNotEquals(first, fingerprint(sms(Fixtures.PHONEPE_PAID_TO)))
    }

    @Test
    fun `a notification posted again within the same ten minutes has the same fingerprint`() {
        val first = fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TO, millis("2026-12-30T14:00:00"))
        val again = first.copy(atMillis = millis("2026-12-30T14:09:59"))
        val later = first.copy(atMillis = millis("2026-12-30T14:10:00"))
        assertEquals(fingerprint(first), fingerprint(again))
        assertNotEquals(fingerprint(first), fingerprint(later))
    }

    @Test
    fun `another notification with the same text has another fingerprint`() {
        val first = fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TWENTY, id = 7)
        val second = fromApp(PHONEPE, Fixtures.PHONEPE_TITLE, Fixtures.PHONEPE_PAID_TWENTY, id = 8)
        assertNotEquals(fingerprint(first), fingerprint(second))
    }

    @Test
    fun `a notification that keeps its key but changes its title has another fingerprint`() {
        val first = fromApp(PHONEPE, Fixtures.PHONEPE_PAID_TO, "Tap to see the payment")
        val second = fromApp(PHONEPE, Fixtures.PHONEPE_PAID_TWENTY, "Tap to see the payment")
        assertNotEquals(fingerprint(first), fingerprint(second))
    }

    @Test
    fun `a fingerprint holds none of the text`() {
        assertFalse(fingerprint(sms(Fixtures.GPAY_PAID_YOU)).contains("Ravi", ignoreCase = true))
    }
}
