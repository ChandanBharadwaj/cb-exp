package kere.importer

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class TransfersTest {

    private fun row(rowNumber: Int, date: LocalDate, flow: Flow, account: String, paise: Long = 500_000) =
        SheetRow(rowNumber, date, "Row $rowNumber", paise, flow, account)

    @Test
    fun `one money out and one money in of the same amount in different accounts are a sure pair`() {
        val cardBill = row(2, january(5), Flow.OUT, "HDFC 1234")
        val billPaid = row(3, january(7), Flow.IN, "ICICI 9876")
        val groceries = row(4, january(6), Flow.OUT, "HDFC 1234", paise = 65_000)

        assertEquals(
            Transfers(listOf(cardBill to billPaid), emptyList()),
            findTransfers(listOf(billPaid, groceries, cardBill)),
        )
    }

    @Test
    fun `the two sides may be up to 5 days apart, in either order`() {
        fun found(outDay: Int, inDay: Int) = findTransfers(
            listOf(row(2, january(outDay), Flow.OUT, "HDFC 1234"), row(3, january(inDay), Flow.IN, "ICICI 9876")),
        ).sure.size

        assertEquals(listOf(1, 1, 0, 0), listOf(found(10, 15), found(15, 10), found(10, 16), found(16, 10)))
    }

    @Test
    fun `the same account, the same direction or another amount is no transfer`() {
        val out = row(2, january(5), Flow.OUT, "HDFC 1234")
        val sameAccount = row(3, january(5), Flow.IN, "HDFC 1234")
        val sameDirection = row(4, january(5), Flow.OUT, "ICICI 9876")
        val otherAmount = row(5, january(5), Flow.IN, "SBI 5555", paise = 500_001)

        assertEquals(Transfers(emptyList(), emptyList()), findTransfers(listOf(out, sameAccount, otherAmount)))
        assertEquals(Transfers(emptyList(), emptyList()), findTransfers(listOf(out, sameDirection)))
    }

    @Test
    fun `when several pairs fit the rows are grouped for the owner to choose`() {
        val out = row(2, january(5), Flow.OUT, "HDFC 1234")
        val firstIn = row(3, january(6), Flow.IN, "ICICI 9876")
        val secondIn = row(4, january(7), Flow.IN, "SBI 5555")
        val otherOut = row(5, january(20), Flow.OUT, "HDFC 1234", paise = 100_000)
        val otherIn = row(6, january(21), Flow.IN, "SBI 5555", paise = 100_000)

        val transfers = findTransfers(listOf(otherIn, secondIn, out, otherOut, firstIn))

        assertEquals(listOf(otherOut to otherIn), transfers.sure)
        assertEquals(listOf(listOf(out, firstIn, secondIn)), transfers.unsure)
    }

    @Test
    fun `rows linked through shared partners form one group and separate tangles stay apart`() {
        val outA = row(2, january(5), Flow.OUT, "HDFC 1234")
        val outB = row(3, january(5), Flow.OUT, "SBI 5555")
        val inC = row(4, january(6), Flow.IN, "ICICI 9876")
        val inD = row(5, january(6), Flow.IN, "HDFC 1234")
        val laterOut = row(6, january(25), Flow.OUT, "HDFC 1234")
        val laterInOne = row(7, january(25), Flow.IN, "SBI 5555")
        val laterInTwo = row(8, january(26), Flow.IN, "SBI 5555")

        val transfers = findTransfers(listOf(outA, outB, inC, inD, laterOut, laterInOne, laterInTwo))

        assertEquals(emptyList(), transfers.sure)
        assertEquals(listOf(listOf(outA, outB, inC, inD), listOf(laterOut, laterInOne, laterInTwo)), transfers.unsure)
    }
}
