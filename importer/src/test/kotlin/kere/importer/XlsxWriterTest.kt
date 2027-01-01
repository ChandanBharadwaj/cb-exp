package kere.importer

import java.math.BigDecimal
import java.time.LocalDate
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class XlsxWriterTest {

    private val importHeader = listOf("Date", "Description", "Money out", "Money in", "Account")

    private fun number(value: String) = Cell.Number(BigDecimal(value))

    @Test
    fun `what it writes is read back by readSheet`() {
        val hdfc = Cell.Text("HDFC 1234")
        val file = writeXlsx(
            importHeader,
            listOf(
                listOf(Cell.Date(january(5)), Cell.Text("Ramesh & Sons <Kirana>"), number("650"), Cell.Empty, hdfc),
                listOf(Cell.Date(january(9)), Cell.Text("  Refund \"Amazon\"  "), Cell.Empty, number("899.50"), Cell.Text("ICICI 9876")),
                listOf(Cell.Text("2027-01-12"), Cell.Text("Croma"), Cell.Text("₹8,499"), Cell.Empty, hdfc),
            ),
        )

        assertEquals(
            listOf(
                SheetRow(2, january(5), "Ramesh & Sons <Kirana>", 65_000, Flow.OUT, "HDFC 1234"),
                SheetRow(3, january(9), "Refund \"Amazon\"", 89_950, Flow.IN, "ICICI 9876"),
                SheetRow(4, january(12), "Croma", 849_900, Flow.OUT, "HDFC 1234"),
            ),
            rowsOf(readSheet(file, TODAY)),
        )
    }

    @Test
    fun `the file has the parts a workbook needs and each is well-formed XML`() {
        val parts = unzip(writeXlsx(importHeader, listOf(listOf(Cell.Date(january(5))))))

        assertEquals(
            listOf(
                "[Content_Types].xml",
                "_rels/.rels",
                "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels",
                "xl/styles.xml",
                "xl/worksheets/sheet1.xml",
            ),
            parts.keys.toList(),
        )
        val builder = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        for (xml in parts.values) builder.parse(xml.byteInputStream())
        for (name in listOf("/xl/workbook.xml", "/xl/worksheets/sheet1.xml", "/xl/styles.xml")) {
            assertContains(parts.getValue("[Content_Types].xml"), "PartName=\"$name\"")
        }
    }

    @Test
    fun `cells are written as inline text, plain numbers and styled day numbers, leaving gaps for empty ones`() {
        val sheet = unzip(
            writeXlsx(
                listOf("When", "What"),
                listOf(listOf(Cell.Date(january(5)), Cell.Empty, number("1E+3"), Cell.Text("a<b"))),
            ),
        ).getValue("xl/worksheets/sheet1.xml")

        assertContains(sheet, """<row r="1"><c r="A1" t="inlineStr"><is><t xml:space="preserve">When</t></is></c>""")
        assertContains(
            sheet,
            """<row r="2"><c r="A2" s="1"><v>46392</v></c><c r="C2"><v>1000</v></c>""" +
                """<c r="D2" t="inlineStr"><is><t xml:space="preserve">a&lt;b</t></is></c></row>""",
        )
    }

    @Test
    fun `characters XML cannot hold are left out`() {
        val row = listOf(Cell.Date(january(5)), Cell.Text("Tea\u0000\u0008 Stall\uFFFF"), number("10"), Cell.Empty, Cell.Text("A"))
        val file = writeXlsx(importHeader, listOf(row))

        assertEquals("Tea Stall", rowsOf(readSheet(file, TODAY)).single().description)
    }

    @Test
    fun `columns after Z get two letters and dates before March 1900 are written as text`() {
        val wide = List(28) { number("$it") } + Cell.Date(LocalDate.of(1900, 2, 28))
        val sheet = unzip(writeXlsx(emptyList(), listOf(wide))).getValue("xl/worksheets/sheet1.xml")

        assertContains(sheet, """<c r="Z2"><v>25</v></c><c r="AA2"><v>26</v></c><c r="AB2"><v>27</v></c>""")
        assertContains(sheet, """<c r="AC2" t="inlineStr"><is><t xml:space="preserve">1900-02-28</t></is></c>""")
    }
}
