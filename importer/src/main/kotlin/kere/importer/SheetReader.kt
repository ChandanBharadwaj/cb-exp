package kere.importer

import java.time.LocalDate

private const val MAX_FILE_BYTES = 10 * 1024 * 1024
private const val MAX_ROWS = 5_000
private const val UNREADABLE = "That file could not be read. Your data has not changed."
private val ZIP_START = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)
private val SPACES = Regex("""\s+""")

/** Thrown while reading when the file is broken, unsafe or over a limit. */
internal class UnreadableFile : RuntimeException()

/**
 * Reads the monthly sheet from an .xlsx or .csv file, told apart by content and not by name;
 * [today] decides which dates are in the future.
 */
fun readSheet(bytes: ByteArray, today: LocalDate): SheetReading {
    if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) return unreadable()
    val table = SheetTable(today)
    return try {
        if (isZip(bytes)) readXlsx(bytes, table::add) else readCsv(bytes, table::add)
        table.result()
    } catch (e: UnreadableFile) {
        unreadable()
    }
}

private fun unreadable() = SheetReading.Errors(listOf(RowError(null, UNREADABLE)))

private fun isZip(bytes: ByteArray) =
    bytes.size >= ZIP_START.size && ZIP_START.indices.all { bytes[it] == ZIP_START[it] }

/** Where the import columns sit in the header row; -1 marks a column that is not there. */
private class Columns(header: List<Cell>) {
    private val names = header.map { singleSpaced(it.text()).lowercase() }
    val date = names.indexOf("date")
    val description = names.indexOf("description")
    val moneyOut = names.indexOf("money out")
    val moneyIn = names.indexOf("money in")
    val account = names.indexOf("account")

    val missing: List<String> = buildList {
        if (date < 0) add("Date")
        if (description < 0) add("Description")
        if (moneyOut < 0 && moneyIn < 0) addAll(listOf("Money out", "Money in"))
        if (account < 0) add("Account")
    }
}

/** Turns the rows of a file, as they arrive, into sheet rows or errors. */
private class SheetTable(private val today: LocalDate) {
    private var columns = Columns(emptyList())
    private val rows = mutableListOf<SheetRow>()
    private val errors = mutableListOf<RowError>()
    private var rowsRead = 0

    fun add(rowNumber: Int, cells: List<Cell>) {
        when {
            rowNumber == 1 -> columns = Columns(cells)
            columns.missing.isEmpty() -> readRow(rowNumber, cells)
        }
    }

    fun result(): SheetReading {
        val all = columns.missing.map { RowError(null, "The $it column is missing.") } + errors
        return if (all.isEmpty()) SheetReading.Rows(rows) else SheetReading.Errors(all)
    }

    private fun readRow(rowNumber: Int, cells: List<Cell>) {
        fun cell(column: Int) = cells.getOrElse(column) { Cell.Empty }
        val description = cell(columns.description).text()
        if (cells.all { it.isBlank() } || description.startsWith("EXAMPLE", ignoreCase = true)) return
        if (++rowsRead > MAX_ROWS) throw UnreadableFile()

        val problems = mutableListOf<String>()
        val date = readDate(cell(columns.date), problems)
        val amount = readAmount(cell(columns.moneyOut), cell(columns.moneyIn), problems)
        val account = singleSpaced(cell(columns.account).text())
        if (account.isEmpty()) problems += "the account is missing."

        errors += problems.map { RowError(rowNumber, "Row $rowNumber: $it") }
        if (problems.isEmpty() && date != null && amount != null) {
            rows += SheetRow(rowNumber, date, description, amount.second, amount.first, account)
        }
    }

    private fun readDate(cell: Cell, problems: MutableList<String>): LocalDate? {
        val date = cell.date()
        when {
            date == null -> problems += "the date cannot be read."
            date > today -> problems += "the date is in the future. Day and month may be swapped."
        }
        return date
    }

    /** A zero beside an amount counts as empty, because some statements fill the unused column with 0.00. */
    private fun readAmount(moneyOut: Cell, moneyIn: Cell, problems: MutableList<String>): Pair<Flow, Long>? {
        val filled = listOf(Flow.OUT to moneyOut, Flow.IN to moneyIn)
            .filterNot { (_, cell) -> cell.isBlank() }
            .map { (flow, cell) -> flow to cell.paise() }
        val amounts = filled.filter { (_, paise) -> paise != 0L }
        val paise = amounts.singleOrNull()?.second
        when {
            filled.isEmpty() -> problems += "the amount is missing."
            amounts.size > 1 -> problems += "use Money out or Money in, not both."
            amounts.isEmpty() -> problems += "the amount must be above 0."
            paise == null -> problems += "the amount is missing."
            paise < 0 -> problems += "the amount must be above 0."
            else -> return amounts.single().first to paise
        }
        return null
    }
}

private fun singleSpaced(text: String) = text.trim().replace(SPACES, " ")
