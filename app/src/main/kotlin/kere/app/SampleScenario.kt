package kere.app

import java.time.LocalDate
import kere.money.Category
import kere.money.Festival
import kere.money.MonthInput
import kere.money.SampleMonth
import kere.money.Spend

/** Months to look at in build step 1. Removed when real data arrives in step 5. */
enum class SampleScenario(val label: String, val input: MonthInput) {
    NORMAL("19 January, as in the spec", SampleMonth.input),
    LOW("Level below 15%", SampleMonth.input.plusYesterday(11_000_00)),
    OVER("Room below 0", SampleMonth.input.plusYesterday(18_800_00)),
    NO_PAYMENTS(
        "First day, no payments yet",
        SampleMonth.input.copy(today = LocalDate.of(2027, 1, 1), spends = emptyList()),
    ),
    COMMITTED("Commitments above income", SampleMonth.input.copy(incomePaise = 70_000_00)),
    FESTIVAL_NEAR("28 March, Ugadi in 10 days", march()),
}

private fun MonthInput.plusYesterday(paise: Long) =
    copy(spends = spends + Spend("Car service", Category.TRANSPORT, paise, today.minusDays(1)))

private fun march() = SampleMonth.input.copy(
    today = LocalDate.of(2027, 3, 28),
    festivals = listOf(
        Festival("Ugadi", LocalDate.of(2027, 4, 7), 12_000_00, 12_000_00, 4_000_00),
        Festival("Varamahalakshmi Vrata", LocalDate.of(2027, 8, 13), 6_000_00, 1_000_00, 0),
    ),
    spends = SampleMonth.input.spends.map { it.copy(date = it.date.withMonth(3)) },
)

/** A payment the owner can drop into the lake to judge the motion. */
data class SamplePayment(val payee: String, val category: Category, val rupees: Long)

val samplePayments = listOf(
    SamplePayment("Tea Stall", Category.EATING_OUT, 50),
    SamplePayment("Cab", Category.TRANSPORT, 260),
    SamplePayment("Groceries", Category.GROCERIES, 1_000),
    SamplePayment("Croma", Category.SHOPPING, 8_499),
)

val samplePaymentsWhileAway = listOf(
    SamplePayment("Tea Stall", Category.EATING_OUT, 40),
    SamplePayment("Uber", Category.TRANSPORT, 260),
    SamplePayment("Blinkit", Category.GROCERIES, 640),
    SamplePayment("Swiggy", Category.FOOD_DELIVERY, 520),
    SamplePayment("Darshini", Category.EATING_OUT, 380),
)
