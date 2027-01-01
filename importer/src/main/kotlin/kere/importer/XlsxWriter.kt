package kere.importer

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val XML_START = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val DOCUMENT_RELATIONSHIPS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val PACKAGE_RELATIONSHIPS = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val SHEET_TYPES = "application/vnd.openxmlformats-officedocument.spreadsheetml"
private const val DATE_STYLE = 1
private const val LETTERS = 26

private const val CONTENT_TYPES = XML_START +
    """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
    """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
    """<Default Extension="xml" ContentType="application/xml"/>""" +
    """<Override PartName="/xl/workbook.xml" ContentType="$SHEET_TYPES.sheet.main+xml"/>""" +
    """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="$SHEET_TYPES.worksheet+xml"/>""" +
    """<Override PartName="/xl/styles.xml" ContentType="$SHEET_TYPES.styles+xml"/>""" +
    """</Types>"""

private const val PACKAGE_LINKS = XML_START +
    """<Relationships xmlns="$PACKAGE_RELATIONSHIPS">""" +
    """<Relationship Id="rId1" Type="$DOCUMENT_RELATIONSHIPS/officeDocument" Target="xl/workbook.xml"/>""" +
    """</Relationships>"""

private const val WORKBOOK = XML_START +
    """<workbook xmlns="$MAIN" xmlns:r="$DOCUMENT_RELATIONSHIPS">""" +
    """<sheets><sheet name="Kere" sheetId="1" r:id="rId1"/></sheets>""" +
    """</workbook>"""

private const val WORKBOOK_LINKS = XML_START +
    """<Relationships xmlns="$PACKAGE_RELATIONSHIPS">""" +
    """<Relationship Id="rId1" Type="$DOCUMENT_RELATIONSHIPS/worksheet" Target="worksheets/sheet1.xml"/>""" +
    """<Relationship Id="rId2" Type="$DOCUMENT_RELATIONSHIPS/styles" Target="styles.xml"/>""" +
    """</Relationships>"""

/** Two cell styles: 0 is plain, 1 shows a date as 05-01-2027. */
private const val STYLES = XML_START +
    """<styleSheet xmlns="$MAIN">""" +
    """<numFmts count="1"><numFmt numFmtId="164" formatCode="dd\-mm\-yyyy"/></numFmts>""" +
    """<fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>""" +
    """<fills count="2"><fill><patternFill patternType="none"/></fill>""" +
    """<fill><patternFill patternType="gray125"/></fill></fills>""" +
    """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
    """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
    """<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
    """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs>""" +
    """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
    """</styleSheet>"""

/**
 * Writes an .xlsx file with one sheet: the [header] row, then [rows]. Dates become real Excel dates,
 * and a file with the five import columns can be read back by [readSheet].
 */
fun writeXlsx(header: List<String>, rows: List<List<Cell>>): ByteArray {
    val parts = listOf(
        "[Content_Types].xml" to CONTENT_TYPES,
        "_rels/.rels" to PACKAGE_LINKS,
        "xl/workbook.xml" to WORKBOOK,
        "xl/_rels/workbook.xml.rels" to WORKBOOK_LINKS,
        "xl/styles.xml" to STYLES,
        "xl/worksheets/sheet1.xml" to sheetXml(listOf(header.map { Cell.Text(it) }) + rows),
    )
    val file = ByteArrayOutputStream()
    ZipOutputStream(file).use { zip ->
        for ((name, xml) in parts) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(xml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return file.toByteArray()
}

private fun sheetXml(table: List<List<Cell>>): String = buildString {
    append(XML_START).append("""<worksheet xmlns="$MAIN"><sheetData>""")
    table.forEachIndexed { rowIndex, cells ->
        val rowNumber = rowIndex + 1
        append("""<row r="$rowNumber">""")
        cells.forEachIndexed { column, cell -> append(cellXml(columnName(column) + rowNumber, cell)) }
        append("</row>")
    }
    append("</sheetData></worksheet>")
}

private fun cellXml(reference: String, cell: Cell): String = when (cell) {
    is Cell.Text -> textXml(reference, cell.value)
    is Cell.Number -> """<c r="$reference"><v>${cell.value.toPlainString()}</v></c>"""
    is Cell.Date -> excelSerial(cell.value)?.let { """<c r="$reference" s="$DATE_STYLE"><v>$it</v></c>""" }
        ?: textXml(reference, cell.value.toString())
    Cell.Empty -> ""
}

private fun textXml(reference: String, text: String) =
    """<c r="$reference" t="inlineStr"><is><t xml:space="preserve">${escaped(text)}</t></is></c>"""

/** Column letters as Excel names them: A to Z, then AA, AB and so on; [column] counts from 0. */
private fun columnName(column: Int): String {
    val last = 'A' + column % LETTERS
    return if (column < LETTERS) last.toString() else columnName(column / LETTERS - 1) + last
}

/** The text made safe for XML: markup characters replaced, and characters XML cannot hold left out. */
private fun escaped(text: String): String = buildString {
    for (char in text) {
        when {
            char == '&' -> append("&amp;")
            char == '<' -> append("&lt;")
            char == '>' -> append("&gt;")
            char == '\t' || char == '\n' || char == '\r' || (char >= ' ' && char < '\uFFFE') -> append(char)
        }
    }
}
