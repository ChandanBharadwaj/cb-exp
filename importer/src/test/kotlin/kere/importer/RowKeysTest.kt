package kere.importer

import kotlin.test.Test
import kotlin.test.assertEquals

class RowKeysTest {

    private val row = SheetRow(2, january(5), "Tea Stall", 2_000, Flow.OUT, "HDFC 1234")

    @Test
    fun `a key holds account, date, direction, paise, simplified description and a counter`() {
        assertEquals(listOf("HDFC 1234|2027-01-05|OUT|2000|teastall|1"), rowKeys(listOf(row)))
    }

    @Test
    fun `identical rows are told apart by the counter, wherever they sit in the file`() {
        val keys = rowKeys(listOf(row, row.copy(rowNumber = 3, description = "TEA-STALL"), row.copy(rowNumber = 9)))

        assertEquals(listOf("1", "2", "3"), keys.map { it.substringAfterLast('|') })
        assertEquals(1, keys.map { it.substringBeforeLast('|') }.distinct().size)
    }

    @Test
    fun `rows that differ in any part get different keys`() {
        val different = listOf(
            row,
            row.copy(account = "ICICI 9876"),
            row.copy(date = january(6)),
            row.copy(flow = Flow.IN),
            row.copy(paise = 2_001),
            row.copy(description = "Tea Stall 2"),
        )

        assertEquals(different.size, rowKeys(different).distinct().size)
        assertEquals(List(different.size) { "1" }, rowKeys(different).map { it.substringAfterLast('|') })
    }
}
