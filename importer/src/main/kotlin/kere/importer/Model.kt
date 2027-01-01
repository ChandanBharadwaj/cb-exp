package kere.importer

import java.math.BigDecimal
import java.time.LocalDate

/** Which way the money moved, seen from the account. */
enum class Flow { OUT, IN }

/** One statement row of the sheet; [rowNumber] is the row as Excel shows it, with the header as row 1. */
data class SheetRow(
    val rowNumber: Int,
    val date: LocalDate,
    val description: String,
    val paise: Long,
    val flow: Flow,
    val account: String,
)

/** One problem in the file, worded for the owner; [rowNumber] is null when it concerns the whole file. */
data class RowError(val rowNumber: Int?, val message: String)

/** What reading a file gave: all of its rows, or the errors that stop the import. */
sealed interface SheetReading {
    /** Every row of a file without errors. */
    data class Rows(val rows: List<SheetRow>) : SheetReading

    /** The errors of a file; when there is any, nothing is imported. */
    data class Errors(val errors: List<RowError>) : SheetReading
}

/** A payment the app already holds, as much as matching needs; [account] is null when it has none yet. */
data class Recorded(
    val id: Long,
    val date: LocalDate,
    val payee: String,
    val paise: Long,
    val flow: Flow,
    val account: String?,
)

/** The statement dates of one account, both days included. */
data class Period(val account: String, val from: LocalDate, val to: LocalDate)

/** The result of matching: pairs to confirm, rows to add as new payments, and payments to mark for checking. */
data class Matching(
    val matched: List<Pair<SheetRow, Recorded>>,
    val added: List<SheetRow>,
    val toCheck: List<Recorded>,
)

/** The kind of an account, which decides how its balance adds up. */
enum class AccountKind { BANK, CARD, WALLET }

/** Own transfers and card bills: pairs that are certain, and groups of rows where the owner must choose. */
data class Transfers(val sure: List<Pair<SheetRow, SheetRow>>, val unsure: List<List<SheetRow>>)

/** One cell of a sheet, as read from a file or as given to [writeXlsx]. */
sealed interface Cell {
    /** A cell holding text. */
    data class Text(val value: String) : Cell

    /** A cell holding a number. */
    data class Number(val value: BigDecimal) : Cell

    /** A cell holding a calendar date. */
    data class Date(val value: LocalDate) : Cell

    /** A cell holding nothing. */
    data object Empty : Cell
}
