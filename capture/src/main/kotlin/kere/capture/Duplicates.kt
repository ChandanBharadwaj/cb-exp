package kere.capture

import kotlin.math.abs

private const val REFERENCE_WINDOW_MILLIS = 48 * 60 * 60 * 1000L
private const val NO_REFERENCE_WINDOW_MILLIS = 30 * 60 * 1000L
private const val MIN_SHARED_WORD_LENGTH = 3
private val notLetters = Regex("""[^\p{L}]+""")

/** Returns the payee in lower case with everything except letters, digits and @ removed. */
fun payeeKey(rawPayee: String): String = rawPayee.lowercase().filter { it.isLetterOrDigit() || it == '@' }

/** Returns the id of the stored payment this one repeats, or null if it is a different payment. */
fun samePayment(new: ParsedPayment, fromPackage: String, known: List<Known>): Long? {
    val alike = known.filter { it.paise == new.paise && it.direction == new.direction }
    val sameReference = alike.filter {
        it.reference.isNotEmpty() && it.reference.equals(new.reference, ignoreCase = true) &&
            millisApart(new, it) <= REFERENCE_WINDOW_MILLIS
    }
    return sameReference.ifEmpty { alike.filter { mayRepeat(new, fromPackage, it) } }
        .minWithOrNull(compareBy<Known> { !similarPayee(new.displayPayee, it.displayPayee) }.thenBy { millisApart(new, it) })
        ?.id
}

/** Rules 2 to 5: nothing tells the two apart, and they are close in time. */
private fun mayRepeat(new: ParsedPayment, fromPackage: String, stored: Known): Boolean {
    val bothHaveReferences = new.reference.isNotEmpty() && stored.reference.isNotEmpty()
    return !bothHaveReferences &&
        !digitsDiffer(new.accountDigits, stored.accountDigits) &&
        fromPackage !in stored.alertPackages &&
        millisApart(new, stored) <= NO_REFERENCE_WINDOW_MILLIS
}

private fun millisApart(new: ParsedPayment, stored: Known): Long = abs(new.atMillis - stored.atMillis)

/** One alert may show 3 digits of an account and another 4, so only the shared ending is compared. */
private fun digitsDiffer(a: String, b: String): Boolean =
    a.isNotEmpty() && b.isNotEmpty() && !a.endsWith(b) && !b.endsWith(a)

private fun similarPayee(a: String, b: String): Boolean {
    val keyA = payeeKey(a)
    val keyB = payeeKey(b)
    if (keyA.isEmpty() || keyB.isEmpty()) return false
    return keyA in keyB || keyB in keyA || nameWords(a).any { it in nameWords(b) }
}

private fun nameWords(name: String): Set<String> =
    name.lowercase().split(notLetters).filter { it.length >= MIN_SHARED_WORD_LENGTH }.toSet()
