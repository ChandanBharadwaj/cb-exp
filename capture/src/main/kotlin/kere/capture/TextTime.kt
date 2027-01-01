package kere.capture

import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

internal const val MONTHS = "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec"

private const val YEAR = """(\d{4}|\d{2})"""
private const val CENTURY = 2000
private const val HALF_DAY_HOURS = 12
private const val MAX_GAP_TO_TIME = 6
private val MAX_BEHIND_ALERT = Duration.ofDays(7)
private val MAX_AHEAD_OF_ALERT = Duration.ofMinutes(10)

/** A date written as 30-Dec-26 or 30Dec26, as 30/12/26 or 30-12-2026, or as Dec 30, 2026. The day comes before the month. */
private val textDate = Regex(
    """(?<!\d)(?:(\d{1,2})[-/ ]?($MONTHS)[a-z]*[-/ ,]*$YEAR""" +
        """|(\d{1,2})[-/](\d{1,2})[-/]$YEAR""" +
        """|($MONTHS)[a-z]*\.?\s+(\d{1,2}),?\s+(\d{4}))(?!\d)""",
    RegexOption.IGNORE_CASE,
)
private val textTime = Regex(
    """(?<![\d:])(\d{1,2}):([0-5]\d)(?::([0-5]\d))?(?![\d:])(?:\s*([ap])\.?m\b)?""",
    RegexOption.IGNORE_CASE,
)

/** When a payment happened, and whether the text of the alert said so. */
internal data class PaymentTime(val atMillis: Long, val fromText: Boolean)

/**
 * Returns the date and time in the text when they are believable, else the time of the alert.
 * A date with no time, on a day before the alert, gives the last second of that day.
 */
internal fun paymentTime(text: String, alertMillis: Long, zone: ZoneId): PaymentTime {
    val alertAt = Instant.ofEpochMilli(alertMillis).atZone(zone)
    val stated = statedTime(text, alertAt)?.takeUnless {
        it.isBefore(alertAt.minus(MAX_BEHIND_ALERT)) || it.isAfter(alertAt.plus(MAX_AHEAD_OF_ALERT))
    }
    return if (stated == null) PaymentTime(alertMillis, false) else PaymentTime(stated.toInstant().toEpochMilli(), true)
}

private fun statedTime(text: String, alertAt: ZonedDateTime): ZonedDateTime? {
    val dateFound = textDate.find(text) ?: return null
    val date = toDate(dateFound.groupValues.drop(1).filter(String::isNotEmpty)) ?: return null
    val time = textTime.findAll(text).firstOrNull { isBeside(it.range, dateFound.range) }?.let(::toTime)
    return when {
        time != null -> date.atTime(time).atZone(alertAt.zone)
        date < alertAt.toLocalDate() -> date.plusDays(1).atStartOfDay(alertAt.zone).minusSeconds(1)
        else -> null
    }
}

private fun isBeside(time: IntRange, date: IntRange): Boolean =
    time.first - date.last - 1 in 0..MAX_GAP_TO_TIME || date.first - time.last - 1 in 0..MAX_GAP_TO_TIME

/** Takes the three parts of a date in the order they were written. */
private fun toDate(parts: List<String>): LocalDate? {
    val monthFirst = parts[0].first().isLetter()
    val day = parts[if (monthFirst) 1 else 0].toInt()
    val monthPart = parts[if (monthFirst) 0 else 1]
    val month = monthPart.toIntOrNull() ?: (MONTHS.split("|").indexOf(monthPart.lowercase()) + 1)
    val year = parts[2].toInt().let { if (it < 100) it + CENTURY else it }
    return try {
        LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        null
    }
}

private fun toTime(found: MatchResult): LocalTime? {
    val (hour, minute, second, halfDay) = found.destructured
    val hour24 = when (halfDay.lowercase()) {
        "p" -> hour.toInt() % HALF_DAY_HOURS + HALF_DAY_HOURS
        "a" -> hour.toInt() % HALF_DAY_HOURS
        else -> hour.toInt()
    }
    return try {
        LocalTime.of(hour24, minute.toInt(), second.ifEmpty { "0" }.toInt())
    } catch (_: DateTimeException) {
        null
    }
}
