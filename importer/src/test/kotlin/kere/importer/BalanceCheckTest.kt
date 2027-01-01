package kere.importer

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class BalanceCheckTest {

    private val hdfc = "HDFC 1234"
    private val january = Period(hdfc, january(1), january(31))

    private fun row(flow: Flow, paise: Long, date: LocalDate = january(5), account: String = hdfc) =
        SheetRow(2, date, "x", paise, flow, account)

    @Test
    fun `bank opening 10,000, out 650, closing 9,350 matches`() {
        val check = checkBalance(hdfc, AccountKind.BANK, 1_000_000, 935_000, listOf(row(Flow.OUT, 65_000)), january)

        assertEquals(BalanceCheck(hdfc, expectedClosingPaise = 935_000, differencePaise = 0), check)
        assertEquals("HDFC 1234 matches its statement.", check.message)
    }

    @Test
    fun `card opening 0, out 899, closing 899 matches`() {
        val icici = "ICICI 9876"
        val rows = listOf(row(Flow.OUT, 89_900, account = icici))

        val check = checkBalance(icici, AccountKind.CARD, 0, 89_900, rows, Period(icici, january(1), january(31)))

        assertEquals("ICICI 9876 matches its statement.", check.message)
    }

    @Test
    fun `a card owes less after a bill payment and a wallet adds up like a bank`() {
        val rows = listOf(row(Flow.OUT, 89_900), row(Flow.IN, 50_000))

        assertEquals(139_900, checkBalance(hdfc, AccountKind.CARD, 100_000, 139_900, rows, january).expectedClosingPaise)
        assertEquals(60_100, checkBalance(hdfc, AccountKind.WALLET, 100_000, 60_100, rows, january).expectedClosingPaise)
    }

    @Test
    fun `a difference is told in whole rupees`() {
        val check = checkBalance(hdfc, AccountKind.BANK, 1_000_000, 955_500, listOf(row(Flow.OUT, 65_000)), january)

        assertEquals(20_500, check.differencePaise)
        assertEquals("HDFC 1234 is off by ₹205. A row may be missing or repeated.", check.message)
    }

    @Test
    fun `only rows of the account inside the dates count, both ends included`() {
        val rows = listOf(
            row(Flow.IN, 100, january(1)),
            row(Flow.IN, 200, january(31)),
            row(Flow.IN, 400, LocalDate.of(2026, 12, 31)),
            row(Flow.IN, 800, LocalDate.of(2027, 2, 1)),
            row(Flow.IN, 1_600, account = "ICICI 9876"),
        )

        assertEquals(300, checkBalance(hdfc, AccountKind.BANK, 0, 300, rows, january).expectedClosingPaise)
    }

    @Test
    fun `the amount has Indian grouping, no sign, and halves rounded up`() {
        fun offBy(differencePaise: Long) =
            BalanceCheck(hdfc, 0, differencePaise).message.removePrefix("HDFC 1234 is off by ").substringBefore(". A row")

        assertEquals(
            listOf("₹1,20,000", "₹12,34,56,789", "₹1,000", "₹999", "₹206", "₹205", "₹1", "₹0.49", "₹0.05"),
            listOf(-12_000_000L, 12_34_56_789_00, 100_000, -99_900, 20_550, 20_549, 50, 49, -5).map(::offBy),
        )
    }
}
