package kere.capture

import java.security.MessageDigest

/**
 * The known apps and the kind of each, keyed by package name.
 * The names are from general knowledge and must be checked on the owner's phone.
 */
val knownApps: Map<String, SourceKind> = mapOf(
    "com.google.android.apps.messaging" to SourceKind.SMS, // Google Messages
    "com.samsung.android.messaging" to SourceKind.SMS, // Samsung Messages
    "com.google.android.gm" to SourceKind.EMAIL, // Gmail
    "com.phonepe.app" to SourceKind.UPI_APP, // PhonePe
    "com.google.android.apps.nbu.paisa.user" to SourceKind.UPI_APP, // Google Pay
    "net.one97.paytm" to SourceKind.UPI_APP, // Paytm
    "in.org.npci.upiapp" to SourceKind.UPI_APP, // BHIM
    "com.dreamplug.androidapp" to SourceKind.UPI_APP, // CRED
    "com.csam.icici.bank.imobile" to SourceKind.BANK_APP, // ICICI iMobile
    "com.sbi.lotusintouch" to SourceKind.BANK_APP, // YONO SBI
    "com.sbi.SBICard" to SourceKind.BANK_APP, // SBI Card
    "com.axis.mobile" to SourceKind.BANK_APP, // Axis Mobile
    "com.snapwork.hdfc" to SourceKind.BANK_APP, // HDFC Bank
)

private const val TEN_MINUTES_MILLIS = 10 * 60 * 1000L
private const val PROMOTIONAL_ENDING = "-P"

/** An SMS business sender such as AD-ICICIB, with or without the ending that tells its purpose. */
private val businessHeader = Regex("""[A-Z]{2}-[A-Z0-9]{3,9}(-[PTSG])?""")

/** Returns the kind of app a package is, or OTHER for an app that is not in the known list. */
fun sourceKind(packageName: String): SourceKind = knownApps[packageName] ?: SourceKind.OTHER

/** Returns what to do with an alert, judged by where it came from and who sent it. */
fun defaultMode(alert: RawAlert): Mode = when (sourceKind(alert.packageName)) {
    SourceKind.UPI_APP, SourceKind.BANK_APP -> Mode.COUNT
    SourceKind.SMS -> smsMode(alert)
    SourceKind.EMAIL -> if (bankNamedBy(alert.sender).isEmpty()) Mode.ASK else Mode.COUNT
    SourceKind.OTHER -> Mode.ASK
}

private fun smsMode(alert: RawAlert): Mode {
    val sender = alert.sender.trim()
    val header = businessHeader.matches(sender)
    return when {
        alert.senderIsContact -> Mode.ASK
        header && sender.endsWith(PROMOTIONAL_ENDING) -> Mode.IGNORE
        header || bankNamedBy(sender).isNotEmpty() -> Mode.COUNT
        else -> Mode.ASK
    }
}

/** Returns a value that is the same each time the same notification is posted, and holds none of its text. */
fun fingerprint(alert: RawAlert): String {
    val identity =
        if (alert.fromMessageList) listOf("message", alert.packageName, alert.atMillis.toString())
        else listOf("notification", alert.notificationKey, (alert.atMillis / TEN_MINUTES_MILLIS).toString())
    return sha256((identity + alert.sender + alert.body).joinToString("\u0000"))
}

private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }
