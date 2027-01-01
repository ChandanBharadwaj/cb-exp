package kere.capture

private const val MAX_NAME_LENGTH = 40
private const val REST_OF_LINE = """(?=(.*))"""

/** A UPI ID such as ramesh@okicici. An email address is not one. */
internal val upiId = Regex("""[A-Za-z0-9][A-Za-z0-9._-]*@[A-Za-z]{2,}(?![A-Za-z0-9]|\.[A-Za-z0-9])""")

private fun nameAfter(marker: String) = Regex(marker + REST_OF_LINE, RegexOption.IGNORE_CASE)

private val beforePaidYou = Regex("""(?m)^\s*(.+?)\s+(?:has\s+)?(?:paid|sent)\s+you\b""", RegexOption.IGNORE_CASE)
private val beforeCredited = Regex(""";\s*([^;\n]+?)\s+credited\b""", RegexOption.IGNORE_CASE)
private val inTrail = Regex("""$TRANSFER_TRAIL\s*([^/\n]+)""", RegexOption.IGNORE_CASE)
/** ICICI writes "Info: AMAZON", "Info BIL*AIRTEL" and "InfoACH*NETFLIX". The word "information" is not a match. */
private val afterInfo = Regex("""\b(?:Info|INFO)(?:\s*[:\-]\s*|\s+|(?=[A-Z]))$REST_OF_LINE""")
private val afterTo = nameAfter("""\b(?:to|towards)\s+""")
private val afterAt = nameAfter("""\bat\s+""")
private val afterDateOn = nameAfter("""\d\s+on\s+""")
private val afterFrom = nameAfter("""\bfrom\s+""")
private val afterTime = nameAfter("""\d{1,2}:\d{2}(?::\d{2})?(?:\s*IST)?[,\s]+""")

/** Where a payee may be named, most trusted first, for each kind of payment. */
private val paidOutPlaces = listOf(inTrail, beforeCredited, afterInfo, afterTo, afterAt, afterDateOn, afterTime)
private val paidInPlaces = listOf(beforePaidYou, inTrail, afterInfo, afterFrom, afterTime)
private val paidBackPlaces = listOf(inTrail, afterInfo, afterFrom, afterTo, afterAt)

/** Where a name ends: the end of a line or sentence, or the first word that belongs to the rest of the alert. */
private val nameEnd = Regex(
    """\n|(?<!\b(?:mr|mrs|ms|dr|smt|shri|m/s))\.(?:\s|$)|[;,](?:\s|$)|\(|\s+-""" +
        """|\s+on\s+(?:date\b|\d|(?:$MONTHS)[a-z]*\s+\d)|\s+at\s+\d""" +
        """|\s+in(?:to)?\s+(?:your|a/c|ac|acct|account)\b""" +
        """|\s+(?:ref|refno|reference|upi|rrn|utr|txn|via|using|from|to|towards|through|thru|for|with""" +
        """|is|was|has|successful|successfully|failed|declined|credited|debited)\b""",
    RegexOption.IGNORE_CASE,
)
private val notAName = Regex(
    """^a/c|^(?:ac|acct|account|card|your|you|block|date|from|to|at|on|for|is|by|via|using|with""" +
        """|if|not|call|sms|ref|upi|info|avl|bal|ist|hrs)\b""" +
        """|^\d{1,2}(?:[:/-]\d|[\s-]*(?:$MONTHS))|^(?:$MONTHS)[a-z]*\.?\s+\d""" +
        """|(?<![\p{L}\p{N}])[x*]+\d{3,4}\b""",
    RegexOption.IGNORE_CASE,
)
private val spaces = Regex("""\s+""")
private val vpaLabel = Regex("""^VPA\s+""", RegexOption.IGNORE_CASE)
private val wordStart = Regex("""(?<![\p{L}'’])\p{L}""")

/** Returns the payee as the alert gives it: a name if it has one, else a UPI ID, else empty. */
internal fun findPayee(text: String, direction: Direction, reversal: Boolean): String {
    val places = when {
        reversal -> paidBackPlaces
        direction == Direction.IN -> paidInPlaces
        else -> paidOutPlaces
    }
    return places.asSequence()
        .flatMap { it.findAll(text) }
        .map { cleanName(it.groupValues[1]) }
        .firstOrNull(::looksLikeName)
        ?: upiId.find(text)?.value
        ?: ""
}

private fun cleanName(found: String): String {
    val cut = nameEnd.find(found)?.let { found.substring(0, it.range.first) } ?: found
    val words = cut.trim().replace(vpaLabel, "").trim(' ', '.', ',', ';', ':', '-').split(spaces)
    val named = if (words.size > 1 && upiId.matches(words.first())) words.drop(1) else words
    return named.joinToString(" ")
}

private fun looksLikeName(name: String): Boolean =
    name.length in 1..MAX_NAME_LENGTH && name.any(Char::isLetter) && !notAName.containsMatchIn(name)

/** Returns a name fit to show: "RAMESH KUMAR" becomes "Ramesh Kumar", and a UPI ID stays as it is. */
internal fun tidyPayee(payee: String): String =
    if (upiId.matches(payee)) payee else payee.split(' ').joinToString(" ", transform = ::tidyWord)

private fun tidyWord(word: String): String {
    val mixedCase = word.any(Char::isUpperCase) && word.any(Char::isLowerCase)
    return if (mixedCase) word else wordStart.replace(word.lowercase()) { it.value.uppercase() }
}
