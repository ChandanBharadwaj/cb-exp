package kere.app

import java.time.LocalDate
import kere.money.Category
import kere.money.Festival
import kere.money.MonthInput
import kere.money.SampleMonth
import kere.money.Spend

/** Made-up months to try. Removed when real data arrives. */
enum class SampleScenario(val label: String, val input: MonthInput) {
    NORMAL("Behind pace", SampleMonth.input),
    AHEAD("Ahead of pace", SampleMonth.input.copy(spends = SampleMonth.input.spends.filter { it.category != Category.SHOPPING })),
    OVER("Overspent", SampleMonth.input.plusYesterday(18_800_00)),
    NO_PAYMENTS(
        "First day of the month",
        SampleMonth.input.copy(
            today = LocalDate.of(2027, 1, 1),
            spends = emptyList(),
            bills = SampleMonth.input.bills.map { it.copy(paid = false) },
        ),
    ),
    COMMITTED("Bills above income", SampleMonth.input.copy(incomePaise = 70_000_00)),
    FESTIVAL_NEAR("Festival in 10 days", march()),
}

private fun MonthInput.plusYesterday(paise: Long) =
    copy(spends = spends + Spend("Car service", Category.TRANSPORT, paise, today.minusDays(1)))

private fun march() = SampleMonth.input.copy(
    today = LocalDate.of(2027, 3, 28),
    festivals = listOf(
        Festival("Ugadi", LocalDate.of(2027, 4, 7), 12_000_00, 12_000_00, 4_000_00),
        Festival("Varamahalakshmi Vrata", LocalDate.of(2027, 8, 13), 6_000_00, 1_000_00, 0),
    ),
    bills = SampleMonth.input.bills.map { it.copy(paid = true) },
    spends = SampleMonth.input.spends.map { it.copy(date = it.date.withMonth(3)) },
)
