package kere.capture

/** A bank and the words that name it in alert text and in sender names. */
private class Bank(val name: String, vararg val aliases: String) {
    val words = Words(*aliases)
}

private val banks = listOf(
    Bank("ICICI", "icici"),
    Bank("SBI", "sbi", "state bank"),
    Bank("Axis", "axis"),
    Bank("HDFC", "hdfc"),
    Bank("Kotak", "kotak"),
    Bank("IDFC", "idfc"),
    Bank("IndusInd", "indusind"),
    Bank("PNB", "pnb", "punjab national"),
)

/** Returns the bank a sender name or SMS header such as AD-ICICIB belongs to, or empty. */
internal fun bankNamedBy(sender: String): String =
    banks.firstOrNull { bank -> bank.aliases.any { sender.contains(it, ignoreCase = true) } }?.name.orEmpty()

/** Returns the bank named first in the text, or empty. */
internal fun bankNamedIn(text: String): String =
    banks.mapNotNull { bank -> bank.words.firstIn(text)?.let { it to bank.name } }
        .minByOrNull { it.first }?.second.orEmpty()
