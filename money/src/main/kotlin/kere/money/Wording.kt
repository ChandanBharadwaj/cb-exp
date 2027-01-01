package kere.money

import kotlin.math.abs

/** Whole rupees with Indian grouping, such as ₹1,20,000. The sign is never shown: use words. */
fun rupees(paise: Long): String = "₹" + grouped(divideHalfUp(abs(paise), 100))

/** Indian digit grouping: the last three digits, then pairs. */
fun grouped(value: Long): String {
    val digits = value.toString()
    if (digits.length <= 3) return digits
    val head = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "$head,${digits.takeLast(3)}"
}

/** "1 payment", "3 payments". */
fun count(n: Int, word: String): String = "$n $word${if (n == 1) "" else "s"}"

/** "1st", "22nd", "13th". */
fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

/** Rounds to the nearest whole number with halves going up. [divisor] must be above 0. */
fun divideHalfUp(value: Long, divisor: Long): Long = Math.floorDiv(2 * value + divisor, 2 * divisor)
