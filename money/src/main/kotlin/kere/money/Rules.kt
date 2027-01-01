package kere.money

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private const val MIN_DAYS_FOR_FORECAST = 7
private const val PAISE = 100L

data class CategoryTotal(
    val category: Category,
    val spentPaise: Long,
    val count: Int,
    /** Expected spending from today to month end, before any planned cut. Null while the forecast is hidden. */
    val restPaise: Long?,
    val cutPercent: Int,
) {
    val savedByCutPaise: Long get() = divideHalfUp((restPaise ?: 0) * cutPercent, 100)
}

data class BillLine(
    val bill: Bill, val paise: Long, val paid: Boolean, val due: LocalDate,
    /** Median of the last three paid amounts, or the expected amount with fewer than two. */
    val usualPaise: Long,
    val paymentId: Long?,
) {
    /** Above 0 only when it is more than 10% and more than ₹100 above usual. */
    val aboveUsualPaise: Long get() = (paise - usualPaise).takeIf { it * 10 > usualPaise && it > 100 * PAISE } ?: 0
    fun daysLate(today: LocalDate): Long = if (paid) 0 else maxOf(0, ChronoUnit.DAYS.between(due, today))
}

data class FestivalLine(
    val festival: Festival,
    /** Kept aside so far, including this month's share. */
    val setAsidePaise: Long,
    val sharePaise: Long,
    val spentPaise: Long,
    /** Calendar months from this one up to, but not including, the festival's month. */
    val monthsLeft: Int,
    val over: Boolean,
)

/** Every number a screen may show for one month. Screens read this and never calculate their own. */
data class MonthState(
    val today: LocalDate,
    val daysInMonth: Int,
    val daysLeft: Int,
    val incomePaise: Long,
    val savingsPaise: Long,
    val festivalPaise: Long,
    val fixedPaidPaise: Long,
    val fixedDuePaise: Long,
    val poolPaise: Long,
    /** Net of refunds and money paid back. */
    val spentPaise: Long,
    val moneyBackPaise: Long,
    val roomPaise: Long,
    /** Null when commitments use up the whole income. */
    val perDayPaise: Long?,
    /** What is left of today's share. Below 0 when today's spending is above it. */
    val todayPaise: Long?,
    /** Above 0 is behind pace. */
    val paceGapPaise: Long?,
    /** Room at month end if spending goes on as before, with planned cuts. An estimate. Null until 7 days are tracked. */
    val forecastPaise: Long?,
    /** Largest first. */
    val categories: List<CategoryTotal>,
    /** In order of due date. */
    val bills: List<BillLine>,
    val festivals: List<FestivalLine>,
    val paymentCount: Int,
) {
    val month: YearMonth get() = today.ym
    val hasPlan: Boolean get() = categories.any { it.cutPercent > 0 }
    val planSavingPaise: Long get() = categories.sumOf { it.savedByCutPaise }
    fun category(c: Category): CategoryTotal? = categories.find { it.category == c }

    /** The largest category that is mostly choice, or simply the largest. */
    val easiestToReduce: Category? get() = (categories.firstOrNull { it.category in Category.easyToReduce } ?: categories.firstOrNull())?.category
}

private class Totals(val byCategory: Map<Category, Long>, val counts: Map<Category, Int>, val moneyBack: Long) {
    val out: Long get() = byCategory.values.sum()
    val net: Long get() = out - moneyBack
}

/** Adds up controllable spending. Cash spent from a withdrawal moves out of Cash withdrawal, so nothing counts twice. */
private fun totals(payments: List<Payment>, festivalOver: Long): Totals {
    val spending = payments.filter { it.out && it.category.kind == Kind.CONTROLLABLE && it.billId == null && it.festivalId == null }
    val sums = spending.groupBy { it.category }.mapValues { (_, all) -> all.sumOf { it.paise } }.toMutableMap()
    val counts = spending.groupingBy { it.category }.eachCount().toMutableMap()
    val fromCash = spending.filter { it.fromCash }.sumOf { it.paise }
    sums[Category.CASH]?.let { sums[Category.CASH] = maxOf(0, it - fromCash) }
    if (festivalOver > 0) {
        sums.merge(Category.FESTIVALS, festivalOver, Long::plus)
        counts.putIfAbsent(Category.FESTIVALS, 0)
    }
    val back = payments.filter { !it.out && (it.category == Category.REFUND || it.category == Category.PAID_BACK) }.sumOf { it.paise }
    return Totals(sums.filterValues { it > 0 }, counts, back)
}

/** Whether a bill falls due in this month. */
fun Bill.dueIn(month: YearMonth): Boolean {
    val first = YearMonth.parse(firstMonth)
    return active && month >= first && ChronoUnit.MONTHS.between(first, month) % everyMonths == 0L
}

/** The due date in a month. A due day the month does not have means its last day. */
fun Bill.dueDate(month: YearMonth): LocalDate = month.atDay(minOf(dueDay, month.lengthOfMonth()))

fun Store.billLines(month: YearMonth): List<BillLine> = bills.mapNotNull { bill ->
    val row = billMonths.find { it.billId == bill.id && it.month == month.key }
    if (row == null && !bill.dueIn(month)) return@mapNotNull null
    val earlier = billMonths.filter { it.billId == bill.id && it.paid && it.month < month.key }.sortedBy { it.month }.takeLast(3).map { it.paise }.sorted()
    val usual = if (earlier.size < 2) bill.expectedPaise else median(earlier)
    BillLine(bill, row?.paise ?: bill.expectedPaise, row?.paid ?: false, bill.dueDate(month), usual, row?.paymentId)
}.sortedWith(compareBy({ it.due }, { it.bill.name }))

internal fun median(sorted: List<Long>): Long = if (sorted.size % 2 == 1) sorted[sorted.size / 2] else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2

/** Spending on a festival above what was kept aside for it, up to the end of a month. */
private fun Store.festivalOver(festival: Festival, upTo: YearMonth, before: LocalDate? = null): Long {
    val aside = contributions.filter { it.festivalId == festival.id && it.month <= upTo.key }.sumOf { it.paise }
    val spent = payments.filter { it.festivalId == festival.id && it.out && it.ym <= upTo && (before == null || it.date < before) }.sumOf { it.paise }
    return maxOf(0, spent - aside)
}

/** The part of festival overspending that lands in this month. */
private fun Store.festivalOverIn(month: YearMonth, before: LocalDate? = null): Long =
    festivals.sumOf { maxOf(0, festivalOver(it, month, before) - festivalOver(it, month.minusMonths(1))) }

fun Store.festivalLines(today: LocalDate): List<FestivalLine> = festivals.filter { it.active }.sortedBy { it.day }.map { f ->
    val month = today.ym
    FestivalLine(
        festival = f,
        setAsidePaise = contributions.filter { it.festivalId == f.id && it.month <= month.key }.sumOf { it.paise },
        sharePaise = contributions.find { it.festivalId == f.id && it.month == month.key }?.paise ?: 0,
        spentPaise = payments.filter { it.festivalId == f.id && it.out }.sumOf { it.paise },
        monthsLeft = maxOf(1, ChronoUnit.MONTHS.between(month, f.date.ym).toInt()),
        over = f.date < today,
    )
}

/** This month's share of a festival target, rounded up to a whole rupee. */
fun festivalContribution(targetPaise: Long, setAsidePaise: Long, month: YearMonth, festivalMonth: YearMonth): Long {
    val monthsLeft = maxOf(1, ChronoUnit.MONTHS.between(month, festivalMonth))
    val step = monthsLeft * PAISE
    return (maxOf(0, targetPaise - setAsidePaise) + step - 1) / step * PAISE
}

fun Store.monthState(today: LocalDate): MonthState {
    val month = today.ym
    val daysInMonth = month.lengthOfMonth()
    val daysLeft = daysInMonth - today.dayOfMonth + 1
    val inMonth = payments.filter { it.ym == month && it.date <= today }
    val before = inMonth.filter { it.date < today }

    val plan = plan(month)
    val income = (plan?.incomePaise ?: 0) + inMonth.filter { !it.out && it.category == Category.EXTRA_INCOME }.sumOf { it.paise }
    val savings = plan?.savingsPaise ?: 0
    val festival = contributions.filter { it.month == month.key && festival(it.festivalId) != null }.sumOf { it.paise }
    val bills = billLines(month)
    val fixedPaid = bills.filter { it.paid }.sumOf { it.paise }
    val fixedDue = bills.filterNot { it.paid }.sumOf { it.paise }
    val pool = income - savings - festival - fixedPaid - fixedDue

    val all = totals(inMonth, festivalOverIn(month))
    val earlier = totals(before, festivalOverIn(month, today))
    val room = pool - all.net
    // Income that arrives today is in the pool already, so the day starts from the pool less earlier spending.
    val startRoom = pool - earlier.net

    // The daily average starts on the day the owner began using the app, if that was this month.
    val started = settings.startedDay?.let(LocalDate::ofEpochDay)?.takeIf { it.ym == month && it <= today } ?: month.atDay(1)
    val trackedDays = ChronoUnit.DAYS.between(started, today)
    val steady = totals(before.filter { !it.oneTime && it.date >= started }, 0)
    val usable = pool > 0
    val showForecast = usable && trackedDays >= MIN_DAYS_FOR_FORECAST
    fun rest(paise: Long) = divideHalfUp(paise * daysLeft, trackedDays)

    val cuts = plans.filter { it.month == month.key }.associate { it.category to it.reducePercent }
    val categories = all.byCategory.map { (category, spent) ->
        CategoryTotal(category, spent, all.counts[category] ?: 0, if (showForecast) rest(steady.byCategory[category] ?: 0) else null, cuts[category] ?: 0)
    }.sortedWith(compareByDescending<CategoryTotal> { it.spentPaise }.thenBy { it.category })
    val perDay = if (usable) maxOf(0, startRoom) / daysLeft / PAISE * PAISE else null

    return MonthState(
        today = today, daysInMonth = daysInMonth, daysLeft = daysLeft,
        incomePaise = income, savingsPaise = savings, festivalPaise = festival,
        fixedPaidPaise = fixedPaid, fixedDuePaise = fixedDue, poolPaise = pool,
        spentPaise = all.net, moneyBackPaise = all.moneyBack, roomPaise = room,
        perDayPaise = perDay,
        todayPaise = perDay?.let { it - (all.net - earlier.net) },
        paceGapPaise = if (usable) divideHalfUp(pool * daysLeft, daysInMonth.toLong()) - startRoom else null,
        forecastPaise = if (showForecast) startRoom - rest(steady.net) + categories.sumOf { it.savedByCutPaise } else null,
        categories = categories, bills = bills, festivals = festivalLines(today),
        paymentCount = inMonth.size,
    )
}

/** A finished month, as the "Earlier months" list shows it. */
data class PastMonth(val month: YearMonth, val spentPaise: Long, val savedPaise: Long, val leftOverPaise: Long)

/** Finished months that hold any payments, newest first. */
fun Store.pastMonths(today: LocalDate): List<PastMonth> =
    payments.map { it.ym }.filter { it < today.ym }.distinct().sortedDescending().map { m ->
        val s = monthState(m.atEndOfMonth())
        PastMonth(m, s.spentPaise, s.savingsPaise, s.roomPaise)
    }

/** Median spending in a category over the last six finished months. Null with fewer than two. */
fun Store.usual(category: Category, today: LocalDate): Long? {
    val months = pastMonths(today).take(6).map { monthState(it.month.atEndOfMonth()).category(category)?.spentPaise ?: 0 }
    return if (months.size < 2) null else median(months.sorted())
}

/** Spending on each day of a month, for the month-end picture. Index 0 is the 1st. */
fun Store.spentByDay(month: YearMonth): List<Long> {
    val days = LongArray(month.lengthOfMonth())
    payments.filter { it.ym == month && it.out && it.category.kind == Kind.CONTROLLABLE && it.billId == null }
        .forEach { days[it.date.dayOfMonth - 1] += it.paise }
    return days.toList()
}
