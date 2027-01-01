package kere.money

import java.time.YearMonth
import java.time.temporal.ChronoUnit

private const val PAISE_PER_RUPEE = 100L
private const val MIN_DONE_DAYS_FOR_FORECAST = 7

fun monthState(input: MonthInput): MonthState {
    val month = YearMonth.from(input.today)
    val daysInMonth = month.lengthOfMonth()
    val daysLeft = daysInMonth - input.today.dayOfMonth + 1
    val doneDays = daysInMonth - daysLeft

    val spends = input.spends.filter { YearMonth.from(it.date) == month }
    val beforeToday = spends.filter { it.date < input.today }

    val festival = input.festivals.sumOf { it.contributionPaise }
    val fixedPaid = input.bills.filter { it.paid }.sumOf { it.paise }
    val fixedDue = input.bills.filterNot { it.paid }.sumOf { it.paise }
    val pool = input.incomePaise - input.savingsPaise - festival - fixedPaid - fixedDue
    val spent = spends.sumOf { it.paise } - input.moneyBackPaise
    val room = pool - spent
    val startRoom = pool - beforeToday.sumOf { it.paise }

    val usable = pool > 0
    val showForecast = usable && doneDays >= MIN_DONE_DAYS_FOR_FORECAST
    fun expectedRest(from: List<Spend>) =
        divideHalfUp(from.filterNot { it.oneTime }.sumOf { it.paise } * daysLeft, doneDays.toLong())

    return MonthState(
        today = input.today,
        daysInMonth = daysInMonth,
        daysLeft = daysLeft,
        incomePaise = input.incomePaise,
        savingsPaise = input.savingsPaise,
        festivalPaise = festival,
        fixedPaidPaise = fixedPaid,
        fixedDuePaise = fixedDue,
        poolPaise = pool,
        spentPaise = spent,
        roomPaise = room,
        roomShare = if (usable) (room.toDouble() / pool).coerceIn(0.0, 1.0) else 0.0,
        paceShare = daysLeft.toDouble() / daysInMonth,
        roomPerDayPaise = if (usable) wholeRupeesDown(maxOf(0, startRoom) / daysLeft) else null,
        paceGapPaise =
            if (usable) divideHalfUp(pool * daysLeft, daysInMonth.toLong()) - startRoom else null,
        forecastPaise = if (showForecast) startRoom - expectedRest(beforeToday) else null,
        categories = spends.groupBy { it.category }
            .map { (category, all) ->
                CategoryTotal(
                    category = category,
                    spentPaise = all.sumOf { it.paise },
                    expectedRestPaise =
                        if (showForecast) expectedRest(all.filter { it.date < input.today }) else null,
                )
            }
            .sortedWith(compareByDescending<CategoryTotal> { it.spentPaise }.thenBy { it.category }),
        festivals = input.festivals.sortedBy { it.date },
        roomByDayPaise = (1..input.today.dayOfMonth).runningFold(pool) { left, day ->
            left - spends.filter { it.date.dayOfMonth == day }.sumOf { it.paise } + if (day == input.today.dayOfMonth) input.moneyBackPaise else 0
        },
    )
}

/** Null while planning is off, which is whenever the forecast is hidden. */
fun MonthState.planCut(category: Category, percent: Int): CutPlan? {
    require(percent in 0..100) { "A cut is between 0 and 100 percent" }
    val forecast = forecastPaise ?: return null
    val expected = categories.find { it.category == category }?.expectedRestPaise ?: return null
    val saving = divideHalfUp(expected * percent, 100)
    return CutPlan(
        category = category,
        percent = percent,
        expectedPaise = expected,
        plannedPaise = expected - saving,
        forecastPaise = forecast + saving,
    )
}

/** This month's share of a festival target, rounded up to a whole rupee. */
fun festivalContribution(
    targetPaise: Long,
    setAsidePaise: Long,
    month: YearMonth,
    festivalMonth: YearMonth,
): Long {
    val monthsLeft = maxOf(1, ChronoUnit.MONTHS.between(month, festivalMonth))
    val toGo = maxOf(0, targetPaise - setAsidePaise)
    val step = monthsLeft * PAISE_PER_RUPEE
    return (toGo + step - 1) / step * PAISE_PER_RUPEE
}

private fun wholeRupeesDown(paise: Long) = paise / PAISE_PER_RUPEE * PAISE_PER_RUPEE

/** Rounds to the nearest whole number with halves going up. [divisor] must be above 0. */
internal fun divideHalfUp(value: Long, divisor: Long): Long =
    Math.floorDiv(2 * value + divisor, 2 * divisor)

/** Categories that are mostly choice. The others are harder to put off. */
private val easyToReduce = setOf(Category.FOOD_DELIVERY, Category.EATING_OUT, Category.SHOPPING)

/** The largest category that is easy to reduce. The spec names one but gives no rule for it. */
fun MonthState.easiestToReduce(): Category? =
    categories.firstOrNull { it.category in easyToReduce }?.category
