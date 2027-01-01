package kere.importer

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import org.xml.sax.SAXException

private const val MAX_UNPACKED_BYTES = 100L * 1024 * 1024

/** Reads the first sheet of an .xlsx file and hands each row, with its Excel row number, to [onRow]. */
internal fun readXlsx(bytes: ByteArray, onRow: (Int, List<Cell>) -> Unit) {
    try {
        readWorkbook(XlsxPackage(unpack(bytes)), onRow)
    } catch (e: IOException) {
        throw UnreadableFile()
    } catch (e: SAXException) {
        throw UnreadableFile()
    } catch (e: IllegalArgumentException) {
        throw UnreadableFile()
    }
}

private fun readWorkbook(pack: XlsxPackage, onRow: (Int, List<Cell>) -> Unit) {
    val workbookPath = pack.related("").target("/officeDocument") ?: throw UnreadableFile()
    val workbook = pack.parse(workbookPath, WorkbookHandler())
    val related = pack.related(workbookPath)
    val sheetPath = related.firstOrNull { it.id == workbook.firstSheetId }?.target ?: throw UnreadableFile()
    val strings = related.target("/sharedStrings")?.let { pack.parse(it, SharedStringsHandler()).strings }
    val dateStyles = related.target("/styles")?.let { pack.parse(it, StylesHandler()).dateStyles() }
    pack.parse(sheetPath, SheetHandler(strings.orEmpty(), dateStyles.orEmpty(), workbook.date1904, onRow))
}

private fun List<Relationship>.target(typeEnding: String): String? =
    firstOrNull { it.type.endsWith(typeEnding) }?.target

/** The XML parts of an unpacked .xlsx file, found by path without regard to capitals, as Excel finds them. */
private class XlsxPackage(private val parts: Map<String, ByteArray>) {

    fun <H : PartHandler> parse(path: String, handler: H): H =
        parseXml(parts[path.lowercase()] ?: throw UnreadableFile(), handler)

    /** The relationships of the part at [path], or of the whole package for "", with targets as full paths. */
    fun related(path: String): List<Relationship> {
        val folder = path.substringBeforeLast('/', "")
        val relationsPath = listOf(folder, "_rels", path.substringAfterLast('/') + ".rels").joinToString("/")
        if (normalised(relationsPath).lowercase() !in parts) return emptyList()
        return parse(normalised(relationsPath), RelationshipsHandler()).found.map {
            val fromRoot = if (it.target.startsWith("/")) it.target else "$folder/${it.target}"
            Relationship(it.id, it.type, normalised(fromRoot))
        }
    }

    /** A path without empty, "." or ".." steps. */
    private fun normalised(path: String): String {
        val steps = mutableListOf<String>()
        for (step in path.split('/')) {
            when (step) {
                "", "." -> Unit
                ".." -> steps.removeLastOrNull()
                else -> steps += step
            }
        }
        return steps.joinToString("/")
    }
}

/** Unpacks the XML parts of the zip, keyed by lower-case path, counting every unpacked byte against the limit. */
private fun unpack(bytes: ByteArray): Map<String, ByteArray> {
    val parts = mutableMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        val limited = LimitedStream(zip, MAX_UNPACKED_BYTES)
        while (true) {
            val name = zip.nextEntry?.name?.lowercase() ?: break
            val content = limited.readBytes()
            if (name.endsWith(".xml") || name.endsWith(".rels")) parts[name] = content
        }
    }
    return parts
}

/** Passes bytes through and refuses to go past [limit] in total. */
private class LimitedStream(private val source: InputStream, private val limit: Long) : InputStream() {
    private var total = 0L

    override fun read(): Int = source.read().also { if (it >= 0) count(1) }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        source.read(buffer, offset, length).also { if (it > 0) count(it) }

    private fun count(bytes: Int) {
        total += bytes
        if (total > limit) throw UnreadableFile()
    }
}
