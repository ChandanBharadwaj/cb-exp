package kere.capture

internal const val REASON_HIDDEN = "Android hid the text of this alert"
internal const val REASON_NO_AMOUNT = "The amount could not be read"
internal const val REASON_FAILED = "Payment failed or was reversed"
internal const val REASON_NOT_MOVED = "No sign that money moved"

/** What Android 15 and later put in place of text they think holds a code. */
internal val hiddenByAndroid = Words("sensitive notification content hidden")

/** Where the safety warning at the end of an alert begins. */
private val warningStart = Words(
    "not you", "not u", "if not", "not done", "to dispute", "for dispute",
    "never share", "do not share", "don't share", "never disclose", "do not disclose",
    "sms block", "sms blockupi", "fwd this sms", "forward this sms",
)

internal val codeWords = Words("otp", "one-time password", "one time password", "verification code", "upi pin")

internal val outWords = Words(
    "debited", "spent", "sent", "paid", "withdrawn", "deducted", "transferred", "charged",
)

internal val inWords = Words("credited", "received", "paid you", "sent you", "refunded", "deposited")

/** Wording that tells of a payment made without using any of [outWords]. It is tried only when no such word is found. */
internal val outPhrases = listOf(
    Regex("""\bpayment\b[^\n]{0,80}?\bsuccessful""", RegexOption.IGNORE_CASE),
    Regex("""\bsuccessful\s+payment\b""", RegexOption.IGNORE_CASE),
    Regex("""\bused\s+for\s+a\s+(?:transaction|purchase)\b""", RegexOption.IGNORE_CASE),
    Regex("""\bpurchase\s+(?:worth|of)\b""", RegexOption.IGNORE_CASE),
    Regex("""(?m)^\s*debit\s+$MONEY_SIGN""", RegexOption.IGNORE_CASE),
)

/** Wording that tells of money received without using any of [inWords]. It is tried last. */
internal val inPhrases = listOf(
    Regex("""(?m)^\s*credit\s+$MONEY_SIGN""", RegexOption.IGNORE_CASE),
)

internal val reversalWords = Words("reversed", "reversal", "refunded", "refund", "credited back")

private val notYetBackPhrases = arrayOf(
    "will be refunded", "will be reversed", "will be credited",
    "shall be refunded", "shall be reversed", "shall be credited",
    "to be refunded", "to be reversed", "to be credited",
    "refund initiated", "refund is initiated", "refund has been initiated",
)

/** Wording that tells the money has not come back yet. */
internal val notYetBack = Words(*notYetBackPhrases)

internal val failedWords = Words(
    "failed", "failure", "declined", "unsuccessful", "not successful", "rejected", "could not be processed",
)

/** A reason to save an alert without counting it, and the wording that gives the reason. */
internal class IgnoreRule(val reason: String, val words: Words)

/** Checked in this order. The first rule whose wording is found gives the reason. */
internal val ignoreRules = listOf(
    IgnoreRule(
        "Upcoming payment, not paid yet",
        Words(
            "will be debited", "will be auto-debited", "will be deducted", "will be charged", "to be debited",
            "scheduled for", "upcoming", "mandate created", *notYetBackPhrases,
        ),
    ),
    IgnoreRule(
        "Payment request",
        Words(
            "requested money", "requested payment", "requested ₹", "requested Rs", "requested INR",
            "has requested", "is requesting", "collect request", "payment request",
        ),
    ),
    IgnoreRule(
        "Bill or reminder",
        Words(
            "amount due", "due date", "overdue", "statement generated", "statement is generated",
            "total due", "min due", "minimum due", "is due", "due on", "due by",
        ),
    ),
    IgnoreRule(
        "Looks like an offer",
        Words(
            "pre-approved", "preapproved", "pre approved", "offer", "offers", "win", "apply now", "coupon",
            "up to ₹", "up to Rs", "up to INR", "upto ₹", "upto Rs", "upto INR",
        ),
    ),
)

/** The signs that come before an amount of money. "Rs" and "INR" must not be the end of a longer word. */
internal const val MONEY_SIGN = """(?:(?<!\p{L})(?:Rs|INR)[.:]?|₹)"""
internal const val NUMBER = """\d[\d,]{0,14}(?:\.\d+)?"""

/** A balance or limit with its number, such as "Avl Limit: INR 1,20,000.00" or "balance on your card is Rs 500". */
private val balancePhrase = Regex(
    """(?:\b(?:avl|avail|avbl|available|total|net|ledger|clear|closing|current|updated|credit|cash)\b\.?\s*)*""" +
        """\b(?:bal|balance|limit|lmt)\b\.?(?:[\s:\-]|\b(?:is|of|on|in|your|the|card|account|now)\b)*""" +
        """(?:$MONEY_SIGN\s*)?$NUMBER""",
    RegexOption.IGNORE_CASE,
)

/** Cuts the safety warning from the end of an alert. A warning that opens the text is left alone. */
internal fun withoutWarning(text: String): String {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return trimmed
    val start = warningStart.firstIn(trimmed, from = 1) ?: return trimmed
    return trimmed.substring(0, start)
}

/** Removes balances and limits, so they are never read as the amount. */
internal fun withoutBalances(text: String): String = balancePhrase.replace(text, " ")
