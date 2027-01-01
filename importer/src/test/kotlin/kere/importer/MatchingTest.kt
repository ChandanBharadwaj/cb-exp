package kere.importer

import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class MatchingTest {

    private val hdfc = "HDFC 1234"
    private val icici = "ICICI 9876"

    private val rameshKirana = Recorded(1, january(5), "Ramesh Kirana", 65_000, Flow.OUT, hdfc)
    private val teaStall = Recorded(2, january(5), "Tea Stall", 2_000, Flow.OUT, null)
    private val amazonPayIn = Recorded(3, january(9), "Amazon Pay In", 89_900, Flow.OUT, icici)
    private val croma = Recorded(4, january(12), "Croma", 849_900, Flow.OUT, hdfc)
    private val recorded = listOf(rameshKirana, teaStall, amazonPayIn, croma)

    private val specSheet = csv(
        "05-01-2027,Ramesh Kumar,650,,HDFC 1234",
        "05-01-2027,Tea Stall,20,,HDFC 1234",
        "05-01-2027,Tea Stall,20,,HDFC 1234",
        "11-01-2027,Amazon,899,,ICICI 9876",
        "20-01-2027,Bus Pass,500,,HDFC 1234",
    )
    private val rows = rowsOf(readSheet(specSheet, TODAY))
    private val hdfcJanuary = listOf(Period(hdfc, january(1), january(31)))

    private fun out(rowNumber: Int, date: LocalDate, description: String, rupees: Long, account: String = hdfc) =
        SheetRow(rowNumber, date, description, rupees * 100, Flow.OUT, account)

    private fun paid(id: Long, date: LocalDate, payee: String, rupees: Long, account: String? = hdfc) =
        Recorded(id, date, payee, rupees * 100, Flow.OUT, account)

    @Test
    fun `the example of the spec gives 3 matched, 2 added and 1 to check`() {
        val result = matchRows(rows, recorded, hdfcJanuary)

        assertEquals(listOf(rows[0] to rameshKirana, rows[1] to teaStall, rows[3] to amazonPayIn), result.matched)
        assertEquals(listOf(rows[2], rows[4]), result.added)
        assertEquals(listOf(croma), result.toCheck)
        assertEquals(listOf(3, 2, 1), listOf(result.matched.size, result.added.size, result.toCheck.size))
    }

    @Test
    fun `importing the same file again adds nothing`() {
        val first = matchRows(rows, recorded, hdfcJanuary)
        val confirmed = recorded.map { payment ->
            val row = first.matched.firstOrNull { it.second == payment }?.first
            if (row == null) payment else payment.copy(account = row.account)
        }
        val added = first.added.map { Recorded(100L + it.rowNumber, it.date, it.description, it.paise, it.flow, it.account) }

        val again = rowsOf(readSheet(specSheet, TODAY))
        val second = matchRows(again, confirmed + added, hdfcJanuary, alreadyImported = rowKeys(rows).toSet())

        assertEquals(Matching(matched = emptyList(), added = emptyList(), toCheck = listOf(croma)), second)
    }

    @Test
    fun `a longer file imported later adds only its new rows`() {
        val before = listOf(out(2, january(5), "Tea Stall", 20), out(3, january(6), "Tea Stall", 20))
        val longer = before + out(4, january(6), "Tea Stall", 20) + out(5, january(7), "Bus Pass", 500)
        val held = listOf(
            paid(1, january(5), "Tea Stall", 20),
            paid(2, january(6), "Tea Stall", 20),
            paid(3, january(7), "Bus", 500),
        )

        val result = matchRows(longer, held, hdfcJanuary, rowKeys(before).toSet())

        assertEquals(listOf(longer[3] to held[2]), result.matched)
        assertEquals(listOf(longer[2]), result.added)
        assertEquals(emptyList(), result.toCheck)
    }

    @Test
    fun `a bank may post from 1 day before to 3 days after the payment`() {
        val payment = paid(1, january(10), "Tea Stall", 20)
        fun matches(sheetDay: Int) =
            matchRows(listOf(out(2, january(sheetDay), "Tea Stall", 20)), listOf(payment), emptyList()).matched.isNotEmpty()

        assertEquals(
            listOf(false, true, true, true, true, true, false),
            listOf(8, 9, 10, 11, 12, 13, 14).map(::matches),
        )
    }

    @Test
    fun `amount, direction and account must agree`() {
        val row = out(2, january(5), "Tea Stall", 20)
        val others = listOf(
            paid(1, january(5), "Tea Stall", 21),
            paid(2, january(5), "Tea Stall", 20).copy(flow = Flow.IN),
            paid(3, january(5), "Tea Stall", 20, account = icici),
        )

        val result = matchRows(listOf(row), others, emptyList())

        assertEquals(emptyList(), result.matched)
        assertEquals(listOf(row), result.added)
    }

    @Test
    fun `the same known account goes before a payment without an account`() {
        val row = out(2, january(5), "Tea Stall", 20)
        val noAccount = paid(1, january(5), "Tea Stall", 20, account = null)
        val sameAccount = paid(2, january(4), "Chai", 20)

        assertEquals(listOf(row to sameAccount), matchRows(listOf(row), listOf(noAccount, sameAccount), emptyList()).matched)
    }

    @Test
    fun `a shared word goes before a closer date`() {
        val row = out(2, january(5), "UPI-TEA POINT-1234", 20)
        val sameDay = paid(1, january(5), "Cafe", 20)
        val sharedWord = paid(2, january(4), "Tea Stall", 20)

        assertEquals(listOf(row to sharedWord), matchRows(listOf(row), listOf(sameDay, sharedWord), emptyList()).matched)
    }

    @Test
    fun `the smallest date difference goes first`() {
        val row = out(2, january(5), "Tea Stall", 20)
        val dayBefore = paid(1, january(4), "Tea Stall", 20)
        val sameDay = paid(2, january(5), "Tea Stall", 20)

        assertEquals(listOf(row to sameDay), matchRows(listOf(row), listOf(dayBefore, sameDay), emptyList()).matched)
    }

    @Test
    fun `the lowest row number goes first`() {
        val rows = listOf(out(7, january(5), "Tea Stall", 20), out(3, january(5), "Tea Stall", 20))
        val payment = paid(1, january(5), "Tea Stall", 20)

        val result = matchRows(rows, listOf(payment), emptyList())

        assertEquals(listOf(rows[1] to payment), result.matched)
        assertEquals(listOf(rows[0]), result.added)
    }

    @Test
    fun `the oldest payment goes first`() {
        val row = out(2, january(5), "Tea Stall", 20)
        val dayAfter = paid(1, january(6), "Tea Stall", 20)
        val dayBefore = paid(2, january(4), "Tea Stall", 20)
        val dayBeforeAgain = paid(3, january(4), "Tea Stall", 20)

        val result = matchRows(listOf(row), listOf(dayAfter, dayBeforeAgain, dayBefore), emptyList())

        assertEquals(listOf(row to dayBefore), result.matched)
    }

    @Test
    fun `each row and each payment is used once`() {
        val rows = listOf(out(2, january(5), "Tea Stall", 20), out(3, january(6), "Tea Stall", 20))
        val payments = listOf(paid(1, january(6), "Tea Stall", 20), paid(2, january(5), "Tea Stall", 20))

        val result = matchRows(rows, payments, emptyList())

        assertEquals(listOf(rows[0] to payments[1], rows[1] to payments[0]), result.matched)
    }

    @Test
    fun `payments without a row are checked only inside the statement dates, leaving the last 3 days alone`() {
        val inside = listOf(paid(1, january(1), "First day", 10), paid(2, january(28), "Fourth from last", 10))
        val leftAlone = listOf(
            paid(3, LocalDate.of(2026, 12, 31), "Before", 10),
            paid(4, january(29), "Last three days", 10),
            paid(5, january(31), "Last day", 10),
            paid(6, january(10), "No account", 10, account = null),
            paid(7, january(10), "Account not in the sheet", 10, account = icici),
        )

        val result = matchRows(emptyList(), leftAlone + inside, hdfcJanuary)

        assertEquals(inside, result.toCheck)
    }

    @Test
    fun `without entered dates the first and last row date of the account are the statement dates`() {
        val rows = listOf(out(2, january(5), "a", 1, icici), out(3, january(20), "b", 2, icici), out(4, january(30), "c", 3))
        val payments = listOf(
            paid(1, january(4), "Before the first row", 10, icici),
            paid(2, january(10), "Inside", 10, icici),
            paid(3, january(17), "Inside", 10, icici),
            paid(4, january(18), "Last three days", 10, icici),
        )

        assertEquals(listOf(payments[1], payments[2]), matchRows(rows, payments, emptyList()).toCheck)
    }

    @Test
    fun `the result does not depend on the order of the input`() {
        val payments = recorded + paid(5, january(5), "Tea Stall", 20) + paid(6, january(4), "Tea", 20, account = null)
        val expected = matchRows(rows, payments, hdfcJanuary)

        repeat(20) { seed ->
            val random = Random(seed)
            assertEquals(expected, matchRows(rows, payments.shuffled(random), hdfcJanuary))
        }
    }
}
