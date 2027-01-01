package kere.importer

import java.io.ByteArrayInputStream
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.ext.DefaultHandler2

private const val MAX_COLUMNS = 16_384
private const val LONGEST_NUMBER = 40
private const val LARGEST_SCALE = 400
private val BUILT_IN_DATE_FORMATS = setOf(14, 15, 16, 17, 22)
private val NOT_SHOWN_AS_LETTERS = Regex(""""[^"]*"|\\.|_.|\*.|\[[^\]]*]""")

/** Parses one XML part with a parser that is told to leave everything outside the file alone. */
internal fun <H : PartHandler> parseXml(bytes: ByteArray, handler: H): H {
    val factory = SAXParserFactory.newInstance()
    factory.isNamespaceAware = true
    factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
    val parser = factory.newSAXParser()
    parser.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
    parser.parse(ByteArrayInputStream(bytes), handler)
    return handler
}

/** A handler that refuses any document type definition and never fetches anything from outside the file. */
internal abstract class PartHandler : DefaultHandler2() {
    override fun startDTD(name: String?, publicId: String?, systemId: String?) {
        throw UnreadableFile()
    }

    override fun resolveEntity(name: String?, publicId: String?, baseURI: String?, systemId: String?): InputSource =
        InputSource(StringReader(""))
}

/** A link from one part of the file to another. */
internal class Relationship(val id: String, val type: String, val target: String)

/** Reads a .rels part. */
internal class RelationshipsHandler : PartHandler() {
    val found = mutableListOf<Relationship>()

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        if (localName != "Relationship" || attributes.plain("TargetMode") == "External") return
        found += Relationship(
            attributes.plain("Id").orEmpty(),
            attributes.plain("Type").orEmpty(),
            attributes.plain("Target").orEmpty(),
        )
    }
}

/** Reads workbook.xml: which sheet comes first, and which date system the workbook uses. */
internal class WorkbookHandler : PartHandler() {
    var firstSheetId: String? = null
        private set
    var date1904 = false
        private set

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        when (localName) {
            "workbookPr" -> date1904 = attributes.plain("date1904") in setOf("1", "true")
            "sheet" -> if (firstSheetId == null) firstSheetId = attributes.relationshipId()
        }
    }
}

/** Reads the shared strings table. */
internal class SharedStringsHandler : PartHandler() {
    val strings = mutableListOf<String>()
    private val item = StringItem()

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) =
        item.start(localName)

    override fun characters(chars: CharArray, start: Int, length: Int) = item.characters(chars, start, length)

    override fun endElement(uri: String, localName: String, qName: String) {
        item.end(localName)
        if (localName == "si") strings += item.take()
    }
}

/** Reads styles.xml to learn which cell styles show a date. */
internal class StylesHandler : PartHandler() {
    private val customFormats = mutableMapOf<Int, String>()
    private val cellFormats = mutableListOf<Int>()
    private var inCellFormats = false

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        val formatId = attributes.plain("numFmtId")?.toInt() ?: 0
        when (localName) {
            "numFmt" -> customFormats[formatId] = attributes.plain("formatCode").orEmpty()
            "cellXfs" -> inCellFormats = true
            "xf" -> if (inCellFormats) cellFormats += formatId
        }
    }

    override fun endElement(uri: String, localName: String, qName: String) {
        if (localName == "cellXfs") inCellFormats = false
    }

    /** The style numbers, as cells name them, whose number format shows a day or a year. */
    fun dateStyles(): Set<Int> = cellFormats.indices.filter { showsDate(cellFormats[it]) }.toSet()

    private fun showsDate(formatId: Int): Boolean {
        val custom = customFormats[formatId] ?: return formatId in BUILT_IN_DATE_FORMATS
        return custom.replace(NOT_SHOWN_AS_LETTERS, "").any { it in "dyDY" }
    }
}

/** Reads a worksheet and hands over each row once it is complete. */
internal class SheetHandler(
    private val strings: List<String>,
    private val dateStyles: Set<Int>,
    private val date1904: Boolean,
    private val onRow: (Int, List<Cell>) -> Unit,
) : PartHandler() {
    private val cells = mutableListOf<Cell>()
    private val value = StringBuilder()
    private val inlineString = StringItem()
    private var rowNumber = 0
    private var column = -1
    private var type = ""
    private var style = 0
    private var inValue = false

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        when (localName) {
            "row" -> startRow(attributes.plain("r")?.toInt() ?: (rowNumber + 1))
            "c" -> startCell(attributes)
            "v" -> inValue = true
            else -> inlineString.start(localName)
        }
    }

    override fun characters(chars: CharArray, start: Int, length: Int) {
        if (inValue) value.appendRange(chars, start, start + length)
        inlineString.characters(chars, start, length)
    }

    override fun endElement(uri: String, localName: String, qName: String) {
        when (localName) {
            "row" -> onRow(rowNumber, cells.toList())
            "c" -> endCell()
            "v" -> inValue = false
            else -> inlineString.end(localName)
        }
    }

    private fun startRow(number: Int) {
        if (number <= rowNumber) throw UnreadableFile()
        rowNumber = number
        column = -1
        cells.clear()
    }

    private fun startCell(attributes: Attributes) {
        column = attributes.plain("r")?.let(::columnOf) ?: (column + 1)
        type = attributes.plain("t") ?: "n"
        style = attributes.plain("s")?.toInt() ?: 0
        value.setLength(0)
    }

    private fun endCell() {
        val inlineText = inlineString.take()
        val raw = value.toString()
        val cell = when (type) {
            "s" -> Cell.Text(strings.getOrNull(raw.trim().toInt()) ?: throw UnreadableFile())
            "inlineStr" -> Cell.Text(inlineText)
            "n" -> numberCell(raw.trim())
            "d" -> Cell.Text(raw.substringBefore('T'))
            else -> Cell.Text(raw)
        }
        while (cells.size <= column) cells += Cell.Empty
        cells[column] = cell
    }

    /** A number, a date when the cell's style shows one, or text when the value is no sensible number. */
    private fun numberCell(raw: String): Cell {
        if (raw.isEmpty()) return Cell.Empty
        val number = raw.takeIf { it.length <= LONGEST_NUMBER }?.toBigDecimalOrNull()
            ?.takeIf { it.scale() in -LARGEST_SCALE..LARGEST_SCALE }
            ?: return Cell.Text(raw)
        val date = if (style in dateStyles) excelDate(number, date1904) else null
        return if (date != null) Cell.Date(date) else Cell.Number(number)
    }

    /** The column of a cell reference such as "C7", counted from 0. */
    private fun columnOf(reference: String): Int {
        val letters = reference.takeWhile { it in 'A'..'Z' }
        val number = letters.fold(0) { sum, letter -> sum * 26 + (letter - 'A' + 1) }
        if (letters.isEmpty() || letters.length > 3 || number > MAX_COLUMNS) throw UnreadableFile()
        return number - 1
    }
}

/** Collects the text of one string: every <t> in it, except the phonetic hints inside <rPh>. */
private class StringItem {
    private val text = StringBuilder()
    private var inText = false
    private var inPhonetic = false

    fun start(element: String) {
        when (element) {
            "rPh" -> inPhonetic = true
            "t" -> inText = !inPhonetic
        }
    }

    fun end(element: String) {
        when (element) {
            "rPh" -> inPhonetic = false
            "t" -> inText = false
        }
    }

    fun characters(chars: CharArray, start: Int, length: Int) {
        if (inText) text.appendRange(chars, start, start + length)
    }

    /** The collected text, leaving the item empty for the next string. */
    fun take(): String = text.toString().also { text.setLength(0) }
}

/** The value of an attribute that has no namespace. */
private fun Attributes.plain(name: String): String? = getValue("", name)

/** The value of the r:id attribute, which names a relationship. */
private fun Attributes.relationshipId(): String? =
    (0 until length).firstOrNull { getLocalName(it) == "id" && getURI(it).endsWith("/relationships") }
        ?.let { getValue(it) }
