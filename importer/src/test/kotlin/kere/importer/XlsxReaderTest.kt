package kere.importer

import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class XlsxReaderTest {

    /**
     * Written by hand, not by writeXlsx: a 1904 workbook whose first sheet is ledger.xml (sheet1.xml is the second),
     * with shared strings, rich text, inline strings, formulas with stored results, gaps and a number stored as text.
     */
    private val handMade = zipOf(
        "[Content_Types].xml" to """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"/>""",
        "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="$PACKAGE_LINKS">
            <Relationship Id="rId9" Type="$DOCUMENT_LINKS/extended-properties" Target="docProps/app.xml"/>
            <Relationship Id="rId1" Type="$DOCUMENT_LINKS/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>""",
        "xl/workbook.xml" to """<workbook xmlns="$MAIN" xmlns:r="$DOCUMENT_LINKS">
            <workbookPr date1904="1"/>
            <sheets>
                <sheet name="January" sheetId="7" r:id="rId5"/>
                <sheet name="Notes" sheetId="1" r:id="rId1"/>
            </sheets></workbook>""",
        "xl/_rels/workbook.xml.rels" to """<Relationships xmlns="$PACKAGE_LINKS">
            <Relationship Id="rId1" Type="$DOCUMENT_LINKS/worksheet" Target="worksheets/sheet1.xml"/>
            <Relationship Id="rId2" Type="$DOCUMENT_LINKS/sharedStrings" Target="sharedStrings.xml"/>
            <Relationship Id="rId3" Type="$DOCUMENT_LINKS/styles" Target="/xl/styles.xml"/>
            <Relationship Id="rId4" Type="$DOCUMENT_LINKS/hyperlink" Target="https://example.com/" TargetMode="External"/>
            <Relationship Id="rId5" Type="$DOCUMENT_LINKS/worksheet" Target="worksheets/ledger.xml"/>
            </Relationships>""",
        "xl/sharedStrings.xml" to """<sst xmlns="$MAIN" count="8" uniqueCount="8">
            <si><t>Date</t></si><si><t>Description</t></si><si><t>Money out</t></si><si><t>Money in</t></si>
            <si><t>Account</t></si>
            <si><r><t xml:space="preserve">Ramesh </t></r><r><rPr><b/></rPr><t>Kumar</t></r><rPh sb="0" eb="1"><t>ラメシュ</t></rPh></si>
            <si><t>HDFC 1234</t></si>
            <si><t>1,200.50</t></si>
            </sst>""",
        "xl/styles.xml" to STYLES,
        "xl/worksheets/sheet1.xml" to """<worksheet xmlns="$MAIN"><sheetData>
            <row r="1"><c r="A1" t="inlineStr"><is><t>These are only notes</t></is></c></row>
            </sheetData></worksheet>""",
        "xl/worksheets/ledger.xml" to """<worksheet xmlns="$MAIN"><dimension ref="A1:F5"/><sheetData>
            <row r="1">
                <c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c>
                <c r="D1" t="s"><v>3</v></c><c r="E1" t="s"><v>4</v></c>
                <c r="F1" t="inlineStr"><is><t>Notes</t></is></c>
            </row>
            <row r="2">
                <c r="A2" s="1"><v>44930</v></c>
                <c r="B2" t="s"><v>5</v></c>
                <c r="C2"><f>600+50</f><v>650</v></c>
                <c r="E2" t="s"><v>6</v></c>
            </row>
            <row r="3">
                <c r="A3" s="2"><v>44931.75</v></c>
                <c r="B3" t="inlineStr"><is><r><t>Tea </t></r><r><t>Stall</t></r></is></c>
                <c r="D3" t="s"><v>7</v></c>
                <c r="E3" t="str"><f>E2</f><v>HDFC 1234</v></c>
                <c r="F3" t="inlineStr"><is><t>a note</t></is></c>
            </row>
            <row r="5">
                <c r="A5" t="inlineStr"><is><t>07/01/2027</t></is></c>
                <c r="C5" s="3"><v>20.1</v></c>
                <c r="E5" t="s"><v>6</v></c>
            </row>
            </sheetData></worksheet>""",
    )

    @Test
    fun `reads a hand-assembled workbook`() {
        assertEquals(
            listOf(
                SheetRow(2, january(5), "Ramesh Kumar", 65_000, Flow.OUT, "HDFC 1234"),
                SheetRow(3, january(6), "Tea Stall", 120_050, Flow.IN, "HDFC 1234"),
                SheetRow(5, january(7), "", 2_010, Flow.OUT, "HDFC 1234"),
            ),
            rowsOf(readSheet(handMade, TODAY)),
        )
    }

    @Test
    fun `dates in the 1900 system are read through built-in and custom date styles`() {
        val file = workbookOf(
            HEADER_ROW + """
            <row r="2"><c r="A2" s="1"><v>46392</v></c><c r="B2" t="s"><v>0</v></c><c r="C2"><v>650</v></c><c r="E2" t="s"><v>1</v></c></row>
            <row r="3"><c r="A3" s="2"><v>46393</v></c><c r="B3" t="s"><v>0</v></c><c r="C3"><v>20</v></c><c r="E3" t="s"><v>1</v></c></row>
            """,
            sharedStrings = listOf("Tea Stall", "HDFC 1234"),
        )

        assertEquals(listOf(january(5), january(6)), rowsOf(readSheet(file, TODAY)).map { it.date })
    }

    @Test
    fun `a number without a date style is not a date`() {
        val file = workbookOf(
            HEADER_ROW + """
            <row r="2"><c r="A2"><v>46392</v></c><c r="C2"><v>650</v></c><c r="E2" t="inlineStr"><is><t>A</t></is></c></row>
            <row r="3"><c r="A3" s="3"><v>46392</v></c><c r="C3"><v>650</v></c><c r="E3" t="inlineStr"><is><t>A</t></is></c></row>
            <row r="4"><c r="A4" s="4"><v>46392</v></c><c r="C4"><v>650</v></c><c r="E4" t="inlineStr"><is><t>A</t></is></c></row>
            """,
        )

        assertEquals(
            listOf("Row 2: the date cannot be read.", "Row 3: the date cannot be read.", "Row 4: the date cannot be read."),
            messagesOf(readSheet(file, TODAY)),
        )
    }

    @Test
    fun `cells without references follow one another and numbers are exact`() {
        val file = workbookOf(
            """
            <row><c t="inlineStr"><is><t>Date</t></is></c><c t="inlineStr"><is><t>Description</t></is></c>
                <c t="inlineStr"><is><t>Money out</t></is></c><c t="inlineStr"><is><t>Account</t></is></c></row>
            <row><c s="1"><v>46392</v></c><c><v>42</v></c><c><v>1234.5600000000001</v></c><c><v>1234</v></c></row>
            <row><c s="1"><v>46392</v></c><c t="b"><v>1</v></c><c><v>1.1E2</v></c><c t="inlineStr"><is><t>A</t></is></c></row>
            """,
        )

        assertEquals(
            listOf(
                SheetRow(2, january(5), "42", 123_456, Flow.OUT, "1234"),
                SheetRow(3, january(5), "1", 11_000, Flow.OUT, "A"),
            ),
            rowsOf(readSheet(file, TODAY)),
        )
    }

    @Test
    fun `element prefixes and the file names of parts do not matter`() {
        val file = zipOf(
            "_rels/.rels" to """<Relationships xmlns="$PACKAGE_LINKS">
                <Relationship Id="rId1" Type="$DOCUMENT_LINKS/officeDocument" Target="/book/main.xml"/></Relationships>""",
            "book/_rels/main.xml.rels" to """<Relationships xmlns="$PACKAGE_LINKS">
                <Relationship Id="x" Type="$DOCUMENT_LINKS/worksheet" Target="../Sheets/First.xml"/></Relationships>""",
            "book/main.xml" to """<x:workbook xmlns:x="$MAIN" xmlns:rel="$DOCUMENT_LINKS">
                <x:sheets><x:sheet name="a" sheetId="1" rel:id="x"/></x:sheets></x:workbook>""",
            "sheets/first.xml" to """<x:worksheet xmlns:x="$MAIN"><x:sheetData>
                <x:row r="1"><x:c r="A1" t="inlineStr"><x:is><x:t>Date</x:t></x:is></x:c>
                    <x:c r="B1" t="inlineStr"><x:is><x:t>Description</x:t></x:is></x:c>
                    <x:c r="C1" t="inlineStr"><x:is><x:t>Money in</x:t></x:is></x:c>
                    <x:c r="D1" t="inlineStr"><x:is><x:t>Account</x:t></x:is></x:c></x:row>
                <x:row r="2"><x:c r="A2" t="d"><x:v>2027-01-05T00:00:00</x:v></x:c>
                    <x:c r="B2" t="inlineStr"><x:is><x:t>Refund</x:t></x:is></x:c>
                    <x:c r="C2"><x:v>899</x:v></x:c>
                    <x:c r="D2" t="inlineStr"><x:is><x:t>ICICI 9876</x:t></x:is></x:c></x:row>
                </x:sheetData></x:worksheet>""",
        )

        assertEquals(
            listOf(SheetRow(2, january(5), "Refund", 89_900, Flow.IN, "ICICI 9876")),
            rowsOf(readSheet(file, TODAY)),
        )
    }

    @Test
    fun `row errors carry the Excel row number`() {
        val file = workbookOf(
            HEADER_ROW + """
            <row r="14"><c r="A14" s="1"><v>46392</v></c><c r="C14"><v>-650</v></c><c r="E14" t="inlineStr"><is><t>A</t></is></c></row>
            <row r="15"><c r="A15" s="1"><v>46500</v></c><c r="C15"><v>1</v></c><c r="D15"><v>2</v></c></row>
            """,
        )

        assertEquals(
            listOf(
                RowError(14, "Row 14: the amount must be above 0."),
                RowError(15, "Row 15: the date is in the future. Day and month may be swapped."),
                RowError(15, "Row 15: use Money out or Money in, not both."),
                RowError(15, "Row 15: the account is missing."),
            ),
            (readSheet(file, TODAY) as SheetReading.Errors).errors,
        )
    }

    @Test
    fun `a sheet without a header row names the missing columns`() {
        val file = workbookOf("""<row r="2"><c r="A2" t="inlineStr"><is><t>Date</t></is></c></row>""")

        assertEquals(5, messagesOf(readSheet(file, TODAY)).size)
    }

    @Test
    fun `Excel day numbers become dates in both date systems`() {
        assertEquals(january(5), excelDate(BigDecimal("46392"), date1904 = false))
        assertEquals(january(5), excelDate(BigDecimal("46392.999"), date1904 = false))
        assertEquals(january(5), excelDate(BigDecimal("44930"), date1904 = true))
        assertEquals("1900-01-01", excelDate(BigDecimal.ONE, date1904 = false).toString())
        assertEquals("1900-02-28", excelDate(BigDecimal("59"), date1904 = false).toString())
        assertEquals("1900-03-01", excelDate(BigDecimal("61"), date1904 = false).toString())
        assertEquals("1904-01-01", excelDate(BigDecimal.ZERO, date1904 = true).toString())
        assertNull(excelDate(BigDecimal("-1"), date1904 = false))
        assertNull(excelDate(BigDecimal("1E+30"), date1904 = false))
    }

    @Test
    fun `a file that unpacks to more than 100 MB is refused`() {
        fun withPicture(megabytes: Int): ByteArray {
            val file = ByteArrayOutputStream()
            ZipOutputStream(file).use { zip ->
                for ((name, xml) in unzip(workbookOf(HEADER_ROW))) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(xml.toByteArray())
                }
                zip.putNextEntry(ZipEntry("xl/media/picture.bin"))
                repeat(megabytes) { zip.write(ByteArray(1024 * 1024)) }
            }
            return file.toByteArray()
        }

        assertEquals(emptyList(), rowsOf(readSheet(withPicture(99), TODAY)))
        assertEquals(listOf(UNREADABLE), messagesOf(readSheet(withPicture(100), TODAY)))
    }

    @Test
    fun `broken and incomplete zip files are refused`() {
        val truncated = handMade.copyOf(handMade.size / 2)
        val notAWorkbook = zipOf("hello.txt" to "hello")
        val sheetMissing = zipOf(*unzip(handMade).filterKeys { it != "xl/worksheets/ledger.xml" }.toList().toTypedArray())
        val brokenXml = workbookOf(HEADER_ROW + "<row r=\"2\"><c>")
        val rowsGoBack = workbookOf(HEADER_ROW + """<row r="3"/><row r="2"/>""")
        val noSuchString = workbookOf(HEADER_ROW + """<row r="2"><c r="A2" t="s"><v>7</v></c></row>""")
        val wildColumn = workbookOf(HEADER_ROW + """<row r="2"><c r="ZZZZ2"><v>7</v></c></row>""")

        for (file in listOf(truncated, notAWorkbook, sheetMissing, brokenXml, rowsGoBack, noSuchString, wildColumn)) {
            assertEquals(listOf(UNREADABLE), messagesOf(readSheet(file, TODAY)))
        }
    }

    @Test
    fun `a part with a document type definition is refused`() {
        val parts = unzip(workbookOf(HEADER_ROW)).toMutableMap()
        parts["xl/worksheets/sheet1.xml"] = """<!DOCTYPE worksheet [<!ENTITY name "Date">]>
            <worksheet xmlns="$MAIN"><sheetData>
            <row r="1"><c r="A1" t="inlineStr"><is><t>&name;</t></is></c></row></sheetData></worksheet>"""

        assertEquals(listOf(UNREADABLE), messagesOf(readSheet(zipOf(*parts.toList().toTypedArray()), TODAY)))
    }

    @Test
    fun `absurd numbers are kept as text and do not stall the reader`() {
        val file = workbookOf(
            HEADER_ROW + """
            <row r="2"><c r="A2" s="1"><v>1E+999999999</v></c><c r="C2"><v>1E-999999999</v></c>
                <c r="E2" t="inlineStr"><is><t>A</t></is></c></row>
            <row r="3"><c r="A3" s="1"><v>46392</v></c><c r="C3"><v>1E+300</v></c>
                <c r="E3" t="inlineStr"><is><t>A</t></is></c></row>
            """,
        )

        assertEquals(
            listOf("Row 2: the date cannot be read.", "Row 2: the amount is missing.", "Row 3: the amount is missing."),
            messagesOf(readSheet(file, TODAY)),
        )
    }
}
