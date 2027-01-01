package kere.money

import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MoneyRulesTest {
    private val sample = monthState(SampleMonth.input)
    private fun cab(rupees: Long, date: LocalDate = SampleMonth.today) =
        Spend("Cab", Category.TRANSPORT, rupees * 100, date)

    private fun percent(level: Double) = "%.2f".format(level * 100)

    @Test fun `sample month matches section 16`() {
        assertEquals(43_000_00, sample.poolPaise)
        assertEquals(26_300_00, sample.spentPaise)
        assertEquals(16_700_00, sample.roomPaise)
        assertEquals("38.84", percent(sample.roomShare))
        assertEquals("41.94", percent(sample.paceShare))
        assertEquals("₹1,284", rupees(sample.roomPerDayPaise!!))
        assertEquals("₹1,332 behind pace", paceText(sample.paceGapPaise!!))
        assertEquals("₹2,294 short", forecastText(sample.forecastPaise!!))
    }

    @Test fun `calculation sheet and category samples match section 10`() {
        assertEquals(41_500_00, sample.fixedPaidPaise)
        assertEquals(6_500_00, sample.fixedDuePaise)
        assertEquals(
            listOf("Groceries ₹7,250", "Food delivery ₹6,840", "Shopping ₹5,400", "Transport ₹3,910", "Eating out ₹2,900"),
            sample.categories.map { "${it.category.label} ${rupees(it.spentPaise)}" },
        )
    }

    @Test fun `cutting food delivery by half matches section 16`() {
        val plan = assertNotNull(sample.planCut(Category.FOOD_DELIVERY, 50))
        assertEquals(4_940_00, plan.expectedPaise)
        assertEquals(2_470_00, plan.plannedPaise)
        assertEquals("₹176 left", forecastText(plan.forecastPaise))
    }

    @Test fun `room by day runs from the pool to the room left`() {
        assertEquals(20, sample.roomByDayPaise.size)
        assertEquals(43_000_00, sample.roomByDayPaise.first())
        assertEquals(43_000_00 - 1_720_00, sample.roomByDayPaise[2])
        assertEquals(sample.roomPaise, sample.roomByDayPaise.last())
    }

    @Test fun `money paid back counts against spending`() {
        val after = monthState(SampleMonth.input.copy(moneyBackPaise = 1_200_00))
        assertEquals(17_900_00, after.roomPaise)
        assertEquals(25_100_00, after.spentPaise)
        assertEquals(after.roomPaise, after.roomByDayPaise.last())
        assertEquals(sample.roomPerDayPaise, after.roomPerDayPaise)
    }

    @Test fun `a payment today moves only room and level`() {
        val after = monthState(SampleMonth.input.copy(spends = SampleMonth.input.spends + cab(260)))
        assertEquals(16_440_00, after.roomPaise)
        assertEquals("38.23", percent(after.roomShare))
        assertEquals(sample.roomPerDayPaise, after.roomPerDayPaise)
        assertEquals(sample.paceGapPaise, after.paceGapPaise)
        assertEquals(sample.forecastPaise, after.forecastPaise)
        assertEquals(
            sample.categories.associate { it.category to it.expectedRestPaise },
            after.categories.associate { it.category to it.expectedRestPaise },
        )
    }

    @Test fun `Ugadi is spread over three months`() {
        var setAside = 0L
        for (m in 1..3) {
            val share = festivalContribution(12_000_00, setAside, YearMonth.of(2027, m), YearMonth.of(2027, 4))
            assertEquals(4_000_00, share)
            setAside += share
        }
        assertEquals(0, festivalContribution(12_000_00, setAside, YearMonth.of(2027, 4), YearMonth.of(2027, 4)))
    }

    @Test fun `a contribution rounds up to a rupee and never divides by zero`() {
        assertEquals(334_00, festivalContribution(1_000_00, 0, YearMonth.of(2027, 1), YearMonth.of(2027, 4)))
        assertEquals(1_000_00, festivalContribution(1_000_00, 0, YearMonth.of(2027, 4), YearMonth.of(2027, 4)))
    }

    @Test fun `first and last day of months of every length`() {
        for ((month, length) in listOf("2027-02" to 28, "2028-02" to 29, "2027-04" to 30, "2027-01" to 31)) {
            val ym = YearMonth.parse(month)
            val empty = SampleMonth.input.copy(spends = emptyList())
            val first = monthState(empty.copy(today = ym.atDay(1)))
            assertEquals(length, first.daysLeft)
            assertEquals(1.0, first.paceShare)
            assertEquals("on pace", paceText(first.paceGapPaise!!))
            assertNull(first.forecastPaise)
            val last = monthState(empty.copy(today = ym.atEndOfMonth()))
            assertEquals(1, last.daysLeft)
            assertEquals(43_000_00, last.roomPerDayPaise)
        }
    }

    @Test fun `forecast and planning start after seven done days`() {
        val day7 = monthState(SampleMonth.input.copy(today = LocalDate.of(2027, 1, 7)))
        assertNull(day7.forecastPaise)
        assertNull(day7.planCut(Category.GROCERIES, 50))
        assertNotNull(monthState(SampleMonth.input.copy(today = LocalDate.of(2027, 1, 8))).forecastPaise)
    }

    @Test fun `pool at or below zero hides the derived figures`() {
        for (income in listOf(77_000_00L, 70_000_00L)) {
            val state = monthState(SampleMonth.input.copy(incomePaise = income))
            assertEquals(0.0, state.roomShare)
            assertNull(state.roomPerDayPaise)
            assertNull(state.paceGapPaise)
            assertNull(state.forecastPaise)
        }
        assertEquals(
            "Commitments are ₹7,000 more than income.",
            roomText(monthState(SampleMonth.input.copy(incomePaise = 70_000_00))),
        )
    }

    @Test fun `overspending empties the lake and never gives a negative daily figure`() {
        val over = monthState(
            SampleMonth.input.copy(spends = SampleMonth.input.spends + cab(18_800, LocalDate.of(2027, 1, 18))),
        )
        assertEquals("₹2,100 over", roomText(over))
        assertEquals(0.0, over.roomShare)
        assertEquals(0, over.roomPerDayPaise)
    }

    @Test fun `one-time payments stay out of the forecast but count as spent`() {
        val extra = cab(1_800, LocalDate.of(2027, 1, 10))
        val once = monthState(SampleMonth.input.copy(spends = SampleMonth.input.spends + extra.copy(oneTime = true)))
        assertEquals(sample.spentPaise + 1_800_00, once.spentPaise)
        assertEquals(sample.forecastPaise!! - 1_800_00, once.forecastPaise)
    }

    @Test fun `rupees use Indian grouping and round half up`() {
        assertEquals(
            listOf("₹0", "₹999", "₹1,000", "₹1,20,000", "₹1,23,45,678", "₹1", "₹2,294"),
            listOf(0L, 999_00, 1_000_00, 1_20_000_00, 1_23_45_678_00, 50, -2_294_44).map(::rupees),
        )
    }
}
