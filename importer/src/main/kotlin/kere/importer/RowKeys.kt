package kere.importer

/**
 * One key for each row, in the same order: account, date, direction, paise, simplified description,
 * and a counter that tells identical rows apart, so a row imported before can be recognised.
 */
fun rowKeys(rows: List<SheetRow>): List<String> {
    val seen = mutableMapOf<String, Int>()
    return rows.map { row ->
        val base = listOf(row.account, row.date, row.flow, row.paise, simplified(row.description)).joinToString("|")
        val count = seen.merge(base, 1, Int::plus)
        "$base|$count"
    }
}

/** The description in lower case with only its letters and digits kept. */
private fun simplified(description: String) = description.lowercase().filter { it.isLetterOrDigit() }
