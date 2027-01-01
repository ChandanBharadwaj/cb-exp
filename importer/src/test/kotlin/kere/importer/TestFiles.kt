package kere.importer

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.assertIs

internal val TODAY: LocalDate = LocalDate.of(2027, 1, 31)
internal const val UNREADABLE = "That file could not be read. Your data has not changed."
internal const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
internal const val DOCUMENT_LINKS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
internal const val PACKAGE_LINKS = "http://schemas.openxmlformats.org/package/2006/relationships"

/** A day in January 2027, the month of the spec's examples. */
internal fun january(day: Int): LocalDate = LocalDate.of(2027, 1, day)

internal fun rowsOf(reading: SheetReading): List<SheetRow> = assertIs<SheetReading.Rows>(reading).rows

internal fun messagesOf(reading: SheetReading): List<String> =
    assertIs<SheetReading.Errors>(reading).errors.map { it.message }

/** A csv file with the usual header and the given lines. */
internal fun csv(vararg lines: String): ByteArray =
    (listOf("Date,Description,Money out,Money in,Account") + lines).joinToString("\n").toByteArray()

internal fun zipOf(vararg parts: Pair<String, String>): ByteArray {
    val file = ByteArrayOutputStream()
    ZipOutputStream(file).use { zip ->
        for ((name, content) in parts) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray())
            zip.closeEntry()
        }
    }
    return file.toByteArray()
}

internal fun unzip(bytes: ByteArray): Map<String, String> {
    val parts = linkedMapOf<String, String>()
    ZipInputStream(bytes.inputStream()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            parts[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
        }
    }
    return parts
}

/**
 * A hand-assembled workbook with one sheet, whose rows are given as sheetData content.
 * Cell styles: 0 general, 1 built-in date (14), 2 custom date, 3 two decimals, 4 custom text with a quoted "day".
 */
internal fun workbookOf(sheetData: String, sharedStrings: List<String> = emptyList()): ByteArray =
    zipOf(
        "[Content_Types].xml" to """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"/>""",
        "_rels/.rels" to """<Relationships xmlns="$PACKAGE_LINKS">
            <Relationship Id="rId1" Type="$DOCUMENT_LINKS/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
        "xl/workbook.xml" to """<workbook xmlns="$MAIN" xmlns:r="$DOCUMENT_LINKS">
            <sheets><sheet name="Sheet" sheetId="1" r:id="rId1"/></sheets></workbook>""",
        "xl/_rels/workbook.xml.rels" to """<Relationships xmlns="$PACKAGE_LINKS">
            <Relationship Id="rId1" Type="$DOCUMENT_LINKS/worksheet" Target="worksheets/sheet1.xml"/>
            <Relationship Id="rId2" Type="$DOCUMENT_LINKS/sharedStrings" Target="sharedStrings.xml"/>
            <Relationship Id="rId3" Type="$DOCUMENT_LINKS/styles" Target="styles.xml"/></Relationships>""",
        "xl/sharedStrings.xml" to
            """<sst xmlns="$MAIN">${sharedStrings.joinToString("") { "<si><t>$it</t></si>" }}</sst>""",
        "xl/styles.xml" to STYLES,
        "xl/worksheets/sheet1.xml" to """<worksheet xmlns="$MAIN"><sheetData>$sheetData</sheetData></worksheet>""",
    )

internal val STYLES = """<styleSheet xmlns="$MAIN">
    <numFmts count="2">
        <numFmt numFmtId="164" formatCode="[${'$'}-409]dd/mm/yyyy;@"/>
        <numFmt numFmtId="165" formatCode="0.00 &quot;a day&quot;"/>
    </numFmts>
    <cellStyleXfs count="1"><xf numFmtId="14"/></cellStyleXfs>
    <cellXfs count="5">
        <xf numFmtId="0"/><xf numFmtId="14"/><xf numFmtId="164"/><xf numFmtId="2"/><xf numFmtId="165"/>
    </cellXfs>
</styleSheet>"""

/** An inline-string header row with the five import columns in the usual order. */
internal const val HEADER_ROW = """<row r="1">
    <c r="A1" t="inlineStr"><is><t>Date</t></is></c><c r="B1" t="inlineStr"><is><t>Description</t></is></c>
    <c r="C1" t="inlineStr"><is><t>Money out</t></is></c><c r="D1" t="inlineStr"><is><t>Money in</t></is></c>
    <c r="E1" t="inlineStr"><is><t>Account</t></is></c></row>"""
