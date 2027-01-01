package kere.capture

/** Whether money left the owner or came to the owner. */
enum class Direction { OUT, IN }

/** How a payment was made. */
enum class Channel { UPI, CARD, ATM, BANK }

/** The kind of app a notification came from. */
enum class SourceKind { UPI_APP, BANK_APP, SMS, EMAIL, OTHER }

/** What to do with alerts from a source until the owner says otherwise. */
enum class Mode { COUNT, ASK, IGNORE }

/** One message taken from a notification. */
data class RawAlert(
    val packageName: String,
    /** The notification title: the sender for SMS and email, the heading for other apps. */
    val sender: String,
    val body: String,
    val atMillis: Long,
    val notificationKey: String = "",
    val fromMessageList: Boolean = false,
    val senderIsContact: Boolean = false,
)

/** A payment read from the text of one alert. */
data class ParsedPayment(
    val paise: Long,
    val direction: Direction,
    /** The payee as received. May be empty. */
    val payee: String,
    /** A tidy name such as "Ramesh Kumar", or a UPI ID if the text gave no name. */
    val displayPayee: String,
    val reference: String,
    /** The last 3 or 4 digits of the account or card, or empty. */
    val accountDigits: String,
    /** A short bank name such as "ICICI", or empty. */
    val bank: String,
    val channel: Channel,
    /** True when the money came back from an earlier payment. */
    val reversal: Boolean,
    /** The payment time given in the text if it has one, else the alert time. */
    val atMillis: Long,
    val timeFromText: Boolean,
)

/** What one alert turned out to be. */
sealed interface Reading {
    /** The alert reports a payment that was made. */
    data class Payment(val payment: ParsedPayment) : Reading

    /** The alert is saved and shown with its reason, and counts nothing. */
    data class Ignored(val reason: String) : Reading

    /** The alert waits for the owner to decide. */
    data class Review(val reason: String, val payment: ParsedPayment?) : Reading

    /** The alert must never be saved, because it holds a one-time code or is not about money. */
    data object Dropped : Reading
}

/** A stored payment, as much of it as the duplicate rules need. */
data class Known(
    val id: Long,
    val paise: Long,
    val direction: Direction,
    val atMillis: Long,
    val reference: String,
    val accountDigits: String,
    val displayPayee: String,
    /** The packages of the apps whose alerts already make up this payment. */
    val alertPackages: Set<String>,
)
