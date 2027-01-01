package kere.capture

import java.time.ZoneId

/**
 * Reads one alert and says whether it reports a payment, and if not, why not.
 * Text that holds a one-time code is kept only when it reports a payment, so a code is never saved.
 * The zone is used for a date and time written in the text.
 */
fun readAlert(alert: RawAlert, zone: ZoneId): Reading {
    if (hiddenByAndroid.anyIn(alert.body)) return Reading.Review(REASON_HIDDEN, null)
    val kind = sourceKind(alert.packageName)
    val whole = wholeText(alert, kind)
    val said = withoutWarning(whole)
    val reading = readText(alert, kind, whole, withoutBalances(said), zone)
    val holdsCode = codeWords.anyIn(said)
    return if (holdsCode && reading !is Reading.Payment) Reading.Dropped else reading
}

private fun readText(alert: RawAlert, kind: SourceKind, whole: String, text: String, zone: ZoneId): Reading {
    val paise = findPaise(text)
    val reversal = reversalWords.anyIn(text) && !notYetBack.anyIn(text)
    val direction = if (reversal) Direction.IN else directionOf(text)
    if (paise == null && direction == null) return Reading.Dropped
    ignoreReason(text, reversal)?.let { return Reading.Ignored(it) }
    if (paise == null) return Reading.Review(REASON_NO_AMOUNT, null)
    if (direction == null) return Reading.Ignored(REASON_NOT_MOVED)

    val reference = findReference(text)
    val channel = channelOf(text, reference, kind)
    val payee = if (channel == Channel.ATM) "" else findPayee(text, direction, reversal)
    val time = paymentTime(text, alert.atMillis, zone)
    return Reading.Payment(
        ParsedPayment(
            paise = paise,
            direction = direction,
            payee = payee,
            displayPayee = tidyPayee(payee),
            reference = reference,
            accountDigits = findAccountDigits(text),
            bank = bankNamedBy(alert.sender).ifEmpty { bankNamedIn(whole) },
            channel = channel,
            reversal = reversal,
            atMillis = time.atMillis,
            timeFromText = time.fromText,
        ),
    )
}

/** Payment and bank apps put part of the message in the title. For SMS and email the title is only the sender. */
private fun wholeText(alert: RawAlert, kind: SourceKind): String = when (kind) {
    SourceKind.UPI_APP, SourceKind.BANK_APP -> "${alert.sender}\n${alert.body}"
    else -> alert.body
}

/** Whichever kind of word comes first decides. "Paid you" starts where "paid" does, and money in wins there. */
private fun directionOf(text: String): Direction? {
    val firstIn = inWords.firstIn(text)
    val firstOut = outWords.firstIn(text)
    return when {
        firstIn != null && (firstOut == null || firstIn <= firstOut) -> Direction.IN
        firstOut != null || outPhrases.any { it.containsMatchIn(text) } -> Direction.OUT
        inPhrases.any { it.containsMatchIn(text) } -> Direction.IN
        else -> null
    }
}

private fun ignoreReason(text: String, reversal: Boolean): String? =
    if (failedWords.anyIn(text) && !reversal) REASON_FAILED
    else ignoreRules.firstOrNull { it.words.anyIn(text) }?.reason
