package kere.importer

import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val MOST_DAYS_APART = 5L

/**
 * Finds own transfers and card bills: a money out and a money in of the same amount, in different accounts,
 * at most 5 days apart. A pair is sure when neither row fits any other row; the rest are grouped for the owner.
 */
fun findTransfers(rows: List<SheetRow>): Transfers {
    val pairs = possiblePairs(rows)
    val fits = pairs.flatMap { it.toList() }.groupingBy { it.rowNumber }.eachCount()
    val (sure, unsure) = pairs.partition { (moneyOut, moneyIn) ->
        fits[moneyOut.rowNumber] == 1 && fits[moneyIn.rowNumber] == 1
    }
    return Transfers(sure, grouped(unsure))
}

/** Every money out with every money in that could be its other side, in row order. */
private fun possiblePairs(rows: List<SheetRow>): List<Pair<SheetRow, SheetRow>> {
    val sorted = rows.sortedBy { it.rowNumber }
    val moneyIn = sorted.filter { it.flow == Flow.IN }.groupBy { it.paise }
    return sorted.filter { it.flow == Flow.OUT }.flatMap { out ->
        moneyIn[out.paise].orEmpty()
            .filter { it.account != out.account && abs(ChronoUnit.DAYS.between(out.date, it.date)) <= MOST_DAYS_APART }
            .map { out to it }
    }
}

/** Joins pairs that share a row into groups, each in row order. */
private fun grouped(pairs: List<Pair<SheetRow, SheetRow>>): List<List<SheetRow>> {
    val groups = mutableListOf<Set<SheetRow>>()
    for ((moneyOut, moneyIn) in pairs) {
        val touching = groups.filter { moneyOut in it || moneyIn in it }
        groups -= touching.toSet()
        groups += touching.flatten().toSet() + moneyOut + moneyIn
    }
    return groups.map { group -> group.sortedBy { it.rowNumber } }.sortedBy { it.first().rowNumber }
}
