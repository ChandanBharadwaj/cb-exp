package kere.money

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** One plain sentence about a month, with the rupees it is about. */
data class Pattern(val text: String, val paise: Long, val title: String = "", val detail: String = "")

private fun Store.spending(month: YearMonth) = payments.filter { it.ym == month && it.out && it.category.kind == Kind.CONTROLLABLE && it.billId == null }

/** Payees paid a near-equal amount at least three times, about a month apart. */
private fun Store.subscriptions(month: YearMonth): List<Payment> =
    payments.filter { it.out && it.payeeKey.isNotEmpty() && it.ym <= month }.groupBy { it.payeeKey }.values.mapNotNull { all ->
        val sorted = all.sortedBy { it.day }
        val last = sorted.last()
        val chain = sorted.filter { abs(it.paise - last.paise) * 20 <= last.paise }
        val gaps = chain.zipWithNext { a, b -> b.day - a.day }
        last.takeIf { chain.size >= 3 && gaps.takeLast(2).all { it in 25..35 } && last.ym == month }
    }

/** Section 13, "Patterns": the three with the largest rupee effect. Needs two finished months. */
fun Store.patterns(month: YearMonth, today: LocalDate): List<Pattern> {
    if (pastMonths(today).size < 2) return emptyList()
    val spends = spending(month)
    val found = mutableListOf<Pattern>()
    spends.groupBy { it.category }.forEach { (category, all) ->
        val total = all.sumOf { it.paise }
        all.groupBy { it.date.dayOfWeek }.maxByOrNull { (_, d) -> d.sumOf { it.paise } }?.let { (day, d) ->
            val sum = d.sumOf { it.paise }
            if (all.size >= 4 && sum * 10 >= total * 3) found += Pattern("${category.label} is highest on ${day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}s: ${rupees(sum)} in ${monthName(month)}.", sum)
        }
        usual(category, month.plusMonths(1).atDay(1))?.let { usual ->
            val above = total - usual
            if (above >= 500_00 && above * 4 >= usual) found += Pattern("${category.label} is ${rupees(above)} above your usual.", above)
        }
    }
    val subs = subscriptions(month)
    if (subs.isNotEmpty()) found += Pattern("${count(subs.size, "subscription")} renewed: ${rupees(subs.sumOf { it.paise })}.", subs.sumOf { it.paise })
    val fees = spends.filter { it.category == Category.FEES }.sumOf { it.paise }
    if (fees > 0) found += Pattern("Fees and interest cost ${rupees(fees)}.", fees)
    val small = spends.filter { it.paise < 100_00 }
    if (small.size >= 15) found += Pattern("${small.size} small payments came to ${rupees(small.sumOf { it.paise })}.", small.sumOf { it.paise })
    return found.sortedByDescending { it.paise }.take(3)
}

/** Section 13, "Three things to change": the largest savings, each payment counted once. */
fun Store.thingsToChange(month: YearMonth): List<Pattern> {
    val spends = spending(month)
    val subs = subscriptions(month)
    val subIds = subs.map { it.id }.toSet()
    val found = mutableListOf<Pattern>()
    spends.filter { it.category != Category.FEES && it.id !in subIds }.groupBy { it.category }.forEach { (category, all) ->
        val usual = usual(category, month.plusMonths(1).atDay(1)) ?: return@forEach
        val above = all.sumOf { it.paise } - usual
        if (above > 0) found += Pattern("", above, category.label, "Above your usual")
    }
    if (subs.isNotEmpty()) found += Pattern("", subs.sumOf { it.paise }, count(subs.size, "subscription"), "Renewed in ${monthName(month)}")
    val fees = spends.filter { it.category == Category.FEES }.sumOf { it.paise }
    if (fees > 0) found += Pattern("", fees, "Fees and interest", "Late fees and card interest")
    return found.sortedByDescending { it.paise }.take(3)
}

fun monthName(month: YearMonth): String = month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
