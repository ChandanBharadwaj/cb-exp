package kere.importer

import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val DAYS_POSTED_EARLY = 1L
private const val DAYS_POSTED_LATE = 3L
private const val DAYS_LEFT_FOR_NEXT_STATEMENT = 3L
private val NOT_A_WORD = Regex("""[^\p{L}\p{N}]+""")

/**
 * Matches sheet rows to recorded payments. [periods] holds the statement dates the owner entered;
 * an account without one uses its first and last row date. Rows whose key is in [alreadyImported]
 * are neither matched nor added, but each still takes its payment, so that payment is not sent to be checked.
 */
fun matchRows(
    rows: List<SheetRow>,
    recorded: List<Recorded>,
    periods: List<Period>,
    alreadyImported: Set<String> = emptySet(),
): Matching {
    val importedBefore = rows.zip(rowKeys(rows)).filter { (_, key) -> key in alreadyImported }
        .map { (row, _) -> row.rowNumber }.toSet()
    val (oldRows, newRows) = rows.partition { it.rowNumber in importedBefore }
    val takenBefore = pairUp(oldRows, recorded).map { (_, payment) -> payment.id }.toSet()
    val matched = pairUp(newRows, recorded.filterNot { it.id in takenBefore })

    val matchedRows = matched.map { (row, _) -> row.rowNumber }.toSet()
    val taken = takenBefore + matched.map { (_, payment) -> payment.id }
    val statements = statementDates(rows, periods)
    return Matching(
        matched = matched,
        added = newRows.filterNot { it.rowNumber in matchedRows },
        toCheck = recorded.filter { it.id !in taken && shouldHaveARow(it, statements) }
            .sortedWith(compareBy({ it.date }, { it.id })),
    )
}

/** A row and a payment that may be the same payment, with what decides which pairs go first. */
private class Candidate(val row: SheetRow, val payment: Recorded) {
    val accountUnknown = payment.account == null
    val noSharedWord = words(row.description).intersect(words(payment.payee)).isEmpty()
    val daysApart = abs(ChronoUnit.DAYS.between(payment.date, row.date))
}

private val bestFirst = compareBy<Candidate>(
    { it.accountUnknown },
    { it.noSharedWord },
    { it.daysApart },
    { it.row.rowNumber },
    { it.payment.date },
    { it.payment.id },
)

/** Takes the possible pairs best first, using every row and every payment at most once; the result is in row order. */
private fun pairUp(rows: List<SheetRow>, recorded: List<Recorded>): List<Pair<SheetRow, Recorded>> {
    val byAmount = recorded.groupBy { it.paise to it.flow }
    val candidates = rows.flatMap { row ->
        byAmount[row.paise to row.flow].orEmpty().filter { canMatch(row, it) }.map { Candidate(row, it) }
    }
    val usedRows = mutableSetOf<Int>()
    val usedPayments = mutableSetOf<Long>()
    val pairs = mutableListOf<Pair<SheetRow, Recorded>>()
    for (candidate in candidates.sortedWith(bestFirst)) {
        if (candidate.row.rowNumber in usedRows || candidate.payment.id in usedPayments) continue
        usedRows += candidate.row.rowNumber
        usedPayments += candidate.payment.id
        pairs += candidate.row to candidate.payment
    }
    return pairs.sortedBy { (row, _) -> row.rowNumber }
}

/** Amount and direction are already equal; this checks the account and the days a bank may post early or late. */
private fun canMatch(row: SheetRow, payment: Recorded): Boolean {
    val daysAfterPayment = ChronoUnit.DAYS.between(payment.date, row.date)
    return (payment.account == null || payment.account == row.account) &&
        daysAfterPayment in -DAYS_POSTED_EARLY..DAYS_POSTED_LATE
}

private fun words(text: String): Set<String> = text.lowercase().split(NOT_A_WORD).filter { it.isNotEmpty() }.toSet()

/** The statement dates of each account: those the owner entered, or else its first and last row date. */
private fun statementDates(rows: List<SheetRow>, periods: List<Period>): Map<String, Period> {
    val fromRows = rows.groupBy { it.account }.mapValues { (account, its) ->
        Period(account, its.minOf { it.date }, its.maxOf { it.date })
    }
    return fromRows + periods.associateBy { it.account }
}

/** True for a payment inside its account's statement dates, except the last days, which the next statement may hold. */
private fun shouldHaveARow(payment: Recorded, statements: Map<String, Period>): Boolean {
    val statement = statements[payment.account] ?: return false
    return payment.date >= statement.from && payment.date <= statement.to.minusDays(DAYS_LEFT_FOR_NEXT_STATEMENT)
}
