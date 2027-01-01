package kere.money

import kotlin.math.abs

private const val ON_PACE_PAISE = 50_00L

/** Whole rupees with Indian grouping, such as ₹1,20,000. The sign is never shown: use words. */
fun rupees(paise: Long): String {
    val digits = divideHalfUp(abs(paise), 100).toString()
    if (digits.length <= 3) return "₹$digits"
    val head = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "₹$head,${digits.takeLast(3)}"
}

fun paceText(gapPaise: Long): String = when {
    abs(gapPaise) <= ON_PACE_PAISE -> "on pace"
    gapPaise > 0 -> "${rupees(gapPaise)} behind pace"
    else -> "${rupees(gapPaise)} ahead of pace"
}

/** Callers must add the word "estimate". */
fun forecastText(forecastPaise: Long): String =
    if (forecastPaise < 0) "${rupees(forecastPaise)} short" else "${rupees(forecastPaise)} left"

fun roomText(state: MonthState): String = when {
    state.poolPaise <= 0 -> "Commitments are ${rupees(state.poolPaise)} more than income."
    state.roomPaise < 0 -> "${rupees(state.roomPaise)} over"
    else -> "${rupees(state.roomPaise)} left"
}
