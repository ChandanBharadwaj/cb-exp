package kere.money

/** Checked in this order, so "Swiggy Instamart" is Groceries. */
private val keywords: List<Pair<Category, List<String>>> = listOf(
    Category.GROCERIES to listOf("blinkit", "zepto", "instamart", "bigbasket", "dmart", "kirana", "supermarket", "milk", "nandini", "vegetable"),
    Category.FOOD_DELIVERY to listOf("swiggy", "zomato"),
    Category.EATING_OUT to listOf("restaurant", "cafe", "coffee", "tea", "bakery", "biryani", "pizza", "juice", "darshini"),
    Category.TRANSPORT to listOf("uber", "ola", "rapido", "namma yatri", "metro", "bmtc", "petrol", "fuel", "filling station", "fastag", "parking"),
    Category.SHOPPING to listOf("amazon", "flipkart", "myntra", "ajio", "nykaa", "croma", "decathlon"),
    Category.HEALTH to listOf("pharmacy", "apollo", "hospital", "clinic", "diagnostic", "1mg"),
    Category.ENTERTAINMENT to listOf("netflix", "hotstar", "spotify", "bookmyshow", "pvr", "inox"),
    Category.TRAVEL to listOf("irctc", "makemytrip", "goibibo", "redbus", "indigo", "oyo"),
    Category.EDUCATION to listOf("school", "college", "udemy", "coursera", "tuition"),
    Category.SAVINGS to listOf("zerodha", "groww", "mutual fund", "sip", "nps", "ppf"),
)

/** Payees that are paid from anywhere, so the phone's position says nothing about them. */
private val onlinePayees = listOf(
    "swiggy", "zomato", "blinkit", "zepto", "instamart", "bigbasket", "amazon", "flipkart", "myntra", "ajio", "nykaa", "uber", "ola", "rapido",
    "namma yatri", "netflix", "hotstar", "spotify", "bookmyshow", "irctc", "makemytrip", "goibibo", "redbus", "indigo", "udemy", "coursera",
    "zerodha", "groww", "fastag", "airtel", "jio", "vi", "bescom", "act fibernet", "google", "apple", "1mg",
)

private fun words(text: String): String = " " + text.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ") + " "

private fun hasWord(haystack: String, phrase: String) = haystack.contains(" $phrase ")

fun isOnlinePayee(payee: String): Boolean = words(payee).let { w -> onlinePayees.any { hasWord(w, it) } }

/** The category from the payee's name alone, or null. */
fun keywordCategory(payee: String): Category? = words(payee).let { w -> keywords.firstOrNull { (_, list) -> list.any { hasWord(w, it) } }?.first }

/** Section 7, "Choosing a category". Bill links are decided by the caller before this. */
fun Store.chooseCategory(payee: String, out: Boolean, paise: Long, atm: Boolean = false, reversal: Boolean = false, planIncomePaise: Long = 0): Category {
    rules.find { it.payeeKey == payeeKey(payee) && it.out == out }?.let { return it.category }
    if (!out) {
        val w = words(payee)
        return when {
            reversal || listOf("refund", "reversal", "cashback").any { hasWord(w, it) } -> Category.REFUND
            planIncomePaise > 0 && kotlin.math.abs(paise - planIncomePaise) * 10 <= planIncomePaise -> Category.SALARY
            else -> Category.UNCATEGORISED_INCOME
        }
    }
    if (atm) return Category.CASH
    return keywordCategory(payee) ?: Category.UNCATEGORISED
}
