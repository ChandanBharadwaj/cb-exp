package kere.capture

private const val WORD_CHAR = """[\p{L}\p{N}]"""
private val spaces = Regex("""\s+""")

/** Finds any of a list of words or phrases as whole words, in any letter case. */
internal class Words(vararg phrases: String) {
    private val regex = Regex(phrases.joinToString("|", transform = ::wholePhrase), RegexOption.IGNORE_CASE)

    fun anyIn(text: String): Boolean = regex.containsMatchIn(text)

    fun firstIn(text: String, from: Int = 0): Int? = regex.find(text, from)?.range?.first
}

private fun wholePhrase(phrase: String): String {
    val body = phrase.trim().split(spaces).joinToString("""\s+""") { Regex.escape(it) }
    val start = if (phrase.first().isLetterOrDigit()) "(?<!$WORD_CHAR)" else ""
    val end = if (phrase.last().isLetterOrDigit()) "(?!$WORD_CHAR)" else ""
    return start + body + end
}
