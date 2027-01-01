package kere.importer

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DateTimeException
import java.time.LocalDate

private val DAY_FIRST = Regex("""(\d{1,2})[-/](\d{1,2})[-/](\d{4})""")
private val YEAR_FIRST = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")
private val CURRENCY_MARK = Regex("""₹|rs\.?|inr""", RegexOption.IGNORE_CASE)
private val PLAIN_NUMBER = Regex("""[+-]?(\d+\.?\d*|\.\d+)""")
private const val LONGEST_AMOUNT = 30
private const val MOST_WHOLE_DIGITS = 15
private val LAST_EXCEL_DAY = BigDecimal(2_958_465)
private val DAY_ZERO_1900: LocalDate = LocalDate.of(1899, 12, 30)
private val DAY_ZERO_1904: LocalDate = LocalDate.of(1904, 1, 1)
private const val FIRST_DAY_AFTER_FALSE_LEAP_DAY = 61L

/** True when the cell holds nothing to read. */
internal fun Cell.isBlank(): Boolean = this is Cell.Empty || (this is Cell.Text && value.isBlank())

/** The cell as trimmed text, whatever it holds. */
internal fun Cell.text(): String = when (this) {
    is Cell.Text -> value.trim()
    is Cell.Number -> value.stripTrailingZeros().toPlainString()
    is Cell.Date -> value.toString()
    Cell.Empty -> ""
}

/** The cell as a date: a real Excel date, or text read day first unless it is yyyy-MM-dd. */
internal fun Cell.date(): LocalDate? = when (this) {
    is Cell.Date -> value
    is Cell.Text -> parseTextDate(value.trim())
    else -> null
}

/** The cell as whole paise, rounded half up, or null when it is not an amount. */
internal fun Cell.paise(): Long? {
    val rupees = when (this) {
        is Cell.Number -> value
        is Cell.Text -> parseAmount(value)
        else -> null
    }
    if (rupees == null || rupees.precision() - rupees.scale() > MOST_WHOLE_DIGITS) return null
    return rupees.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
}

/** The calendar date of an Excel day number, in the 1900 or the 1904 date system. */
internal fun excelDate(serial: BigDecimal, date1904: Boolean): LocalDate? {
    if (serial < BigDecimal.ZERO || serial > LAST_EXCEL_DAY) return null
    val days = serial.setScale(0, RoundingMode.FLOOR).toLong()
    return when {
        date1904 -> DAY_ZERO_1904.plusDays(days)
        // Excel counts a 29 February 1900 that never was, so earlier days sit one later.
        days < FIRST_DAY_AFTER_FALSE_LEAP_DAY -> DAY_ZERO_1900.plusDays(days + 1)
        else -> DAY_ZERO_1900.plusDays(days)
    }
}

/** The Excel day number of a date in the 1900 date system, or null for dates Excel counts differently. */
internal fun excelSerial(date: LocalDate): Long? =
    (date.toEpochDay() - DAY_ZERO_1900.toEpochDay()).takeIf { it >= FIRST_DAY_AFTER_FALSE_LEAP_DAY }

private fun parseTextDate(text: String): LocalDate? {
    val (year, month, day) = DAY_FIRST.matchEntire(text)?.destructured?.let { (d, m, y) -> Triple(y, m, d) }
        ?: YEAR_FIRST.matchEntire(text)?.destructured?.let { (y, m, d) -> Triple(y, m, d) }
        ?: return null
    return try {
        LocalDate.of(year.toInt(), month.toInt(), day.toInt())
    } catch (e: DateTimeException) {
        null
    }
}

private fun parseAmount(text: String): BigDecimal? {
    val digits = text.replace(CURRENCY_MARK, "").filterNot { it == ',' || it.isWhitespace() }
    return if (digits.length <= LONGEST_AMOUNT && PLAIN_NUMBER.matches(digits)) BigDecimal(digits) else null
}
