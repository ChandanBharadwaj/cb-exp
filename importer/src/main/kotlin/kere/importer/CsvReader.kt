package kere.importer

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

private const val BYTE_ORDER_MARK = '\uFEFF'

/** Reads comma-separated text in UTF-8 and hands each record, numbered from 1 as Excel would show it, to [onRow]. */
internal fun readCsv(bytes: ByteArray, onRow: (Int, List<Cell>) -> Unit) {
    val text = decodeUtf8(bytes).removePrefix(BYTE_ORDER_MARK.toString())
    val record = mutableListOf<Cell>()
    val field = StringBuilder()
    var rowNumber = 0
    var quoted = false

    fun endField() {
        record += Cell.Text(field.toString())
        field.setLength(0)
    }

    fun endRecord() {
        endField()
        onRow(++rowNumber, record.toList())
        record.clear()
    }

    var index = 0
    while (index < text.length) {
        val char = text[index]
        val next = text.getOrNull(index + 1)
        when {
            quoted && char == '"' && next == '"' -> field.append(text[index++])
            quoted && char == '"' -> quoted = false
            quoted -> field.append(char)
            char == '"' && field.isEmpty() -> quoted = true
            char == ',' -> endField()
            char == '\r' && next == '\n' -> Unit
            char == '\n' || char == '\r' -> endRecord()
            else -> field.append(char)
        }
        index++
    }
    if (field.isNotEmpty() || record.isNotEmpty()) endRecord()
}

/** The bytes as text, or [UnreadableFile] when they are not text at all, such as an old .xls or a picture. */
private fun decodeUtf8(bytes: ByteArray): String {
    val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    val text = try {
        decoder.decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: CharacterCodingException) {
        throw UnreadableFile()
    }
    if ('\u0000' in text) throw UnreadableFile()
    return text
}
