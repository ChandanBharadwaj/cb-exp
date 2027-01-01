package kere.importer

import kotlin.math.abs

private const val PAISE_IN_RUPEE = 100L

/** How an account's rows add up against its statement; [differencePaise] is the closing minus the expected closing. */
data class BalanceCheck(val account: String, val expectedClosingPaise: Long, val differencePaise: Long) {
    /** The sentence to show the owner. */
    val message: String
        get() = if (differencePaise == 0L) {
            "$account matches its statement."
        } else {
            "$account is off by ${rupees(abs(differencePaise))}. A row may be missing or repeated."
        }
}

/**
 * Checks the statement balances of [account] against its [rows] dated inside [period],
 * which must include rows skipped as already imported. For a card the balances are the amount owed.
 */
fun checkBalance(
    account: String,
    kind: AccountKind,
    openingPaise: Long,
    closingPaise: Long,
    rows: List<SheetRow>,
    period: Period,
): BalanceCheck {
    val inPeriod = rows.filter { it.account == account && it.date >= period.from && it.date <= period.to }
    val moneyOut = inPeriod.filter { it.flow == Flow.OUT }.sumOf { it.paise }
    val moneyIn = inPeriod.filter { it.flow == Flow.IN }.sumOf { it.paise }
    val expected = when (kind) {
        AccountKind.CARD -> openingPaise + moneyOut - moneyIn
        AccountKind.BANK, AccountKind.WALLET -> openingPaise + moneyIn - moneyOut
    }
    return BalanceCheck(account, expected, closingPaise - expected)
}

/** Whole rupees with Indian grouping, halves rounded up; below 50 paise it shows the paise, never ₹0. */
private fun rupees(paise: Long): String {
    val whole = (paise + PAISE_IN_RUPEE / 2) / PAISE_IN_RUPEE
    return if (whole == 0L) "₹0." + paise.toString().padStart(2, '0') else "₹" + grouped(whole)
}

/** Indian digit grouping: the last three digits, then pairs, as in 1,20,000. */
private fun grouped(value: Long): String {
    val digits = value.toString()
    if (digits.length <= 3) return digits
    val pairs = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "$pairs,${digits.takeLast(3)}"
}
