package kere.money

import java.time.LocalDate
import java.time.YearMonth

/** Controllable categories used by the sample month. The full list arrives in build step 3. */
enum class Category(val label: String) {
    FOOD_DELIVERY("Food delivery"),
    EATING_OUT("Eating out"),
    GROCERIES("Groceries"),
    TRANSPORT("Transport"),
    SHOPPING("Shopping"),
}

/** Money out in a controllable category. Refunds, cash and festival spending arrive in build step 3. */
data class Spend(
    val payee: String,
    val category: Category,
    val paise: Long,
    val date: LocalDate,
    val oneTime: Boolean = false,
) {
    init {
        require(paise > 0) { "A payment must be above 0" }
    }
}

/** A bill due this month. [paise] is the amount paid if [paid], otherwise the expected amount. */
data class DueBill(val name: String, val paise: Long, val dueDay: Int, val paid: Boolean)

data class Festival(
    val name: String,
    val date: LocalDate,
    val targetPaise: Long,
    /** Includes this month's contribution, which counts from the first day of the month. */
    val setAsidePaise: Long,
    val contributionPaise: Long,
) {
    val toGoPaise: Long get() = maxOf(0, targetPaise - setAsidePaise)
}

data class MonthInput(
    val today: LocalDate,
    val incomePaise: Long,
    val savingsPaise: Long,
    val festivals: List<Festival>,
    val bills: List<DueBill>,
    val spends: List<Spend>,
    /** Refunds and money paid back today. It counts against spending. */
    val moneyBackPaise: Long = 0,
)

data class CategoryTotal(
    val category: Category,
    val spentPaise: Long,
    /** Expected spending from today to month end. Null while the forecast is hidden. */
    val expectedRestPaise: Long?,
)

/**
 * Every number a screen may show for one month. Screens read this object and never calculate
 * their own figures.
 */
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
    val spentPaise: Long,
    val roomPaise: Long,
    /** Room left as a share of the pool, and the share a steady pace would leave. */
    val roomShare: Double,
    val paceShare: Double,
    /** Null when commitments use up the whole income. */
    val roomPerDayPaise: Long?,
    /** Above 0 is behind pace. Null when commitments use up the whole income. */
    val paceGapPaise: Long?,
    /** Room at month end, an estimate. Null until 7 days are done. */
    val forecastPaise: Long?,
    /** Largest first. */
    val categories: List<CategoryTotal>,
    val festivals: List<Festival>,
    /** Room left at the start of the month, then at the end of each day up to today. */
    val roomByDayPaise: List<Long>,
) {
    val doneDays: Int get() = daysInMonth - daysLeft
    val month: YearMonth get() = YearMonth.from(today)
}

/** The effect of cutting one category's spending for the rest of the month. */
data class CutPlan(
    val category: Category,
    val percent: Int,
    val expectedPaise: Long,
    val plannedPaise: Long,
    val forecastPaise: Long,
) {
    val savingPaise: Long get() = expectedPaise - plannedPaise
}
