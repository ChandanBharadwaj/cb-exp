package kere.capture

private val signedAmount = Regex("""$MONEY_SIGN\s*($NUMBER)""", RegexOption.IGNORE_CASE)
private val movedAmount = Regex("""\b(?:debited|credited)\s+(?:by|for|with)\s+($NUMBER)""", RegexOption.IGNORE_CASE)

/** Returns the first amount after a money sign, else the one after "debited by" or "credited by". */
internal fun findPaise(text: String): Long? =
    (signedAmount.findAll(text) + movedAmount.findAll(text))
        .map { toPaise(it.groupValues[1]) }
        .firstOrNull { it > 0 }

private fun toPaise(number: String): Long {
    val (rupees, fraction) = "${number.replace(",", "")}.".split(".")
    return rupees.toLong() * 100 + fraction.padEnd(2, '0').take(2).toLong()
}

private const val TRANSFER_KIND = """\b(?:UPI|NEFT|IMPS|RTGS)[/-](?:P2[AMP][/-])?"""
private const val TRAIL_REFERENCE = """[A-Z0-9]*\d[A-Z0-9]*"""

/** The start of a trail such as "UPI/P2M/636512345678/RAMESH KUMAR", up to the name. */
internal const val TRANSFER_TRAIL = """$TRANSFER_KIND$TRAIL_REFERENCE[/-]"""

private val trailReference = Regex("""$TRANSFER_KIND($TRAIL_REFERENCE)[/-]""", RegexOption.IGNORE_CASE)
private val labelledReference = Regex(
    """\b(?:ref(?:erence)?\.?\s*(?:no\.?|number|id)?|rrn|utr|upi|txn\s*(?:id|no\.?)?|transaction\s*(?:id|number|no\.?))""" +
        """\s*[:#.\-]*\s*([A-Z]{0,6}\d[A-Z0-9]{3,})""",
    RegexOption.IGNORE_CASE,
)
private val twelveDigits = Regex("""(?<!\d)\d{12}(?!\d)""")

/** Returns the reference of the payment, or empty. */
internal fun findReference(text: String): String =
    trailReference.find(text)?.groupValues?.get(1)
        ?: labelledReference.find(text)?.groupValues?.get(1)
        ?: twelveDigits.find(text)?.value
        ?: ""

private val maskedDigits = Regex(
    """(?:\b(?:a/c|ac|acct|account|card)(?:\s*(?:no|number)\b\.?)?\s*[:\-]?\s*[x*]*\d*?""" +
        """|\bending(?:\s+(?:with|in))?\s+""" +
        """|(?<![\p{L}\p{N}])[x*]+)(\d{3,4})(?!\d)""",
    RegexOption.IGNORE_CASE,
)

/** Returns the last 3 or 4 digits of the account or card named in the text, or empty. */
internal fun findAccountDigits(text: String): String = maskedDigits.find(text)?.groupValues?.get(1).orEmpty()

private const val UPI_REFERENCE_LENGTH = 12
private val upiWords = Words("upi", "vpa")
private val atmWords = Words("atm", "withdrawn")
private val cardWords = Words("card")

/** Returns how the payment was made. Plain words in the text count for more than the length of the reference. */
internal fun channelOf(text: String, reference: String, kind: SourceKind): Channel = when {
    upiWords.anyIn(text) || upiId.containsMatchIn(text) -> Channel.UPI
    atmWords.anyIn(text) -> Channel.ATM
    cardWords.anyIn(text) -> Channel.CARD
    reference.length == UPI_REFERENCE_LENGTH && reference.all(Char::isDigit) -> Channel.UPI
    kind == SourceKind.UPI_APP -> Channel.UPI
    else -> Channel.BANK
}
