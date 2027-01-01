package kere.money

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth

enum class Kind { CONTROLLABLE, FIXED, NOT_SPENDING, MONEY_IN }

/** The fixed list of categories from section 7 of the spec. */
@Serializable
enum class Category(val label: String, val kind: Kind) {
    FOOD_DELIVERY("Food delivery", Kind.CONTROLLABLE),
    EATING_OUT("Eating out", Kind.CONTROLLABLE),
    GROCERIES("Groceries", Kind.CONTROLLABLE),
    TRANSPORT("Transport", Kind.CONTROLLABLE),
    SHOPPING("Shopping", Kind.CONTROLLABLE),
    ENTERTAINMENT("Entertainment", Kind.CONTROLLABLE),
    HEALTH("Health", Kind.CONTROLLABLE),
    EDUCATION("Education", Kind.CONTROLLABLE),
    TRAVEL("Travel", Kind.CONTROLLABLE),
    FESTIVALS("Festivals and gifts", Kind.CONTROLLABLE),
    FAMILY("Family and friends", Kind.CONTROLLABLE),
    CASH("Cash withdrawal", Kind.CONTROLLABLE),
    FEES("Fees and interest", Kind.CONTROLLABLE),
    OTHER("Other", Kind.CONTROLLABLE),
    UNCATEGORISED("Uncategorised", Kind.CONTROLLABLE),
    FIXED_BILL("Fixed bill", Kind.FIXED),
    SAVINGS("Savings and investments", Kind.NOT_SPENDING),
    TRANSFER("Own transfer or card bill", Kind.NOT_SPENDING),
    SALARY("Salary", Kind.MONEY_IN),
    EXTRA_INCOME("Extra income", Kind.MONEY_IN),
    REFUND("Refund", Kind.MONEY_IN),
    PAID_BACK("Paid back", Kind.MONEY_IN),
    UNCATEGORISED_INCOME("Uncategorised income", Kind.MONEY_IN);

    companion object {
        /** What the owner may choose for money out, in the order shown. */
        val forMoneyOut: List<Category> = entries.filter { it.kind != Kind.MONEY_IN && it != UNCATEGORISED && it != FIXED_BILL }

        /** Mostly choice, so the first places to look when money is short. */
        val easyToReduce: Set<Category> = setOf(FOOD_DELIVERY, EATING_OUT, SHOPPING, ENTERTAINMENT)
    }
}

@Serializable enum class AccountKind { BANK, CARD, WALLET }
@Serializable enum class Origin { ALERT, SHEET, MANUAL }
@Serializable enum class AlertResult { COUNTED, MERGED, REVIEW, IGNORED }
@Serializable enum class SourceMode { COUNT, ASK, IGNORE }
@Serializable enum class QuestionType { TWO_OR_ONE, MONEY_IN, LARGE, UNKNOWN_PAYEE, BILL_MAYBE }
@Serializable enum class QuestionState { OPEN, ANSWERED, ASIDE }

@Serializable
data class Account(val id: Long, val name: String, val kind: AccountKind, val bank: String = "", val last4: String = "")

/** Where the phone was when an alert came. Deleted after 120 days and never put in a backup. */
@Serializable
data class Spot(val lat: Double, val lon: Double, val accuracyMetres: Float, val at: Long)

@Serializable
data class Payment(
    val id: Long,
    /** Epoch milliseconds. */
    val at: Long,
    /** The date in the phone's time zone when it was recorded, as an epoch day. */
    val day: Long,
    val paise: Long,
    val out: Boolean = true,
    val rawPayee: String = "",
    val payeeKey: String = "",
    val payee: String,
    val category: Category,
    val accountId: Long? = null,
    val channel: String = "",
    val reference: String = "",
    val origin: Origin,
    /** Recorded by the app but missing from an imported statement. It still counts. */
    val toCheck: Boolean = false,
    val oneTime: Boolean = false,
    val fromCash: Boolean = false,
    val billId: Long? = null,
    val festivalId: Long? = null,
    val note: String = "",
    val setByUser: Boolean = false,
    val placeId: Long? = null,
    /** Paid online, so no place is ever saved for it. */
    val online: Boolean = false,
    val spot: Spot? = null,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
}

/** What was read from an alert that is waiting for the owner, so it can be counted later. */
@Serializable
data class Draft(
    val paise: Long, val out: Boolean, val rawPayee: String, val payee: String, val reference: String = "",
    val accountDigits: String = "", val bank: String = "", val channel: String = "", val at: Long, val reversal: Boolean = false,
)

@Serializable
data class AlertRecord(
    val id: Long, val fingerprint: String, val packageName: String, val sender: String,
    /** Emptied after 120 days. */
    val body: String,
    val at: Long, val result: AlertResult, val reason: String, val paymentId: Long? = null, val draft: Draft? = null,
)

@Serializable
data class PayeeRule(val payeeKey: String, val out: Boolean, val payee: String, val category: Category)

@Serializable
data class Bill(
    val id: Long, val name: String, val expectedPaise: Long, val dueDay: Int, val everyMonths: Int = 1,
    /** Such as 2027-01. */
    val firstMonth: String, val payeeKey: String = "", val active: Boolean = true,
)

/** One bill in one month, so earlier months keep their own amounts. */
@Serializable
data class BillMonth(val billId: Long, val month: String, val paise: Long, val paid: Boolean = false, val paymentId: Long? = null)

@Serializable
data class Festival(val id: Long, val name: String, val day: Long, val targetPaise: Long = 0, val active: Boolean = false, val note: String = "") {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
}

@Serializable
data class Contribution(val festivalId: Long, val month: String, val paise: Long)

@Serializable
data class MonthPlan(val month: String, val incomePaise: Long, val savingsPaise: Long)

@Serializable
data class CategoryPlan(val month: String, val category: Category, val reducePercent: Int)

@Serializable
data class Question(
    val id: Long, val type: QuestionType, val paymentId: Long,
    /** The earlier payment for "two or one", or the bill for "is this your bill". */
    val otherId: Long? = null,
    val state: QuestionState = QuestionState.OPEN, val createdAt: Long,
)

@Serializable
data class StatementCheck(val accountId: Long, val from: Long, val to: Long, val openingPaise: Long, val closingPaise: Long, val differencePaise: Long)

/** What one matched payment looked like before an import, so the import can be undone. */
@Serializable
data class Before(val paymentId: Long, val accountId: Long?, val toCheck: Boolean)

@Serializable
data class ImportBatch(
    val id: Long, val fileName: String, val importedAt: Long, val rowCount: Int,
    val rowKeys: List<String> = emptyList(), val addedIds: List<Long> = emptyList(), val changed: List<Before> = emptyList(),
    val newAccountIds: List<Long> = emptyList(), val checks: List<StatementCheck> = emptyList(), val undone: Boolean = false,
)

@Serializable
data class Source(val packageName: String, val label: String, val mode: SourceMode)

@Serializable
data class Place(val id: Long, val name: String = "", val area: String = "", val lat: Double? = null, val lon: Double? = null, val createdAt: Long = 0) {
    val shown: String get() = name.ifBlank { area.ifBlank { "Unnamed place" } }
}

@Serializable
data class Settings(
    val setupDone: Boolean = false,
    /** Epoch day the owner finished setup. The daily average starts here. */
    val startedDay: Long? = null,
    val trackPlaces: Boolean = false,
    val remindBill: Boolean = false, val remindFestival: Boolean = false, val remindSheet: Boolean = false, val remindBackup: Boolean = true,
    val lock: Boolean = false, val hideInRecents: Boolean = true, val vibrate: Boolean = true, val lessMovement: Boolean = false,
    val exportPlaces: Boolean = false,
    val lastBackupAt: Long? = null,
    /** The last month whose "month is done" page was shown, such as 2026-12. */
    val seenMonthEnd: String = "",
    /** Map pictures come from here. {z}, {x} and {y} are filled in. */
    val tileUrl: String = DEFAULT_TILES,
    val phoneBrand: String = "",
) {
    companion object {
        const val DEFAULT_TILES = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
    }
}

/** Everything the app knows. It is never changed in place: every action returns a new one, which makes undo exact. */
@Serializable
data class Store(
    val formatVersion: Int = 1,
    val nextId: Long = 1,
    val accounts: List<Account> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val alerts: List<AlertRecord> = emptyList(),
    val rules: List<PayeeRule> = emptyList(),
    val bills: List<Bill> = emptyList(),
    val billMonths: List<BillMonth> = emptyList(),
    val festivals: List<Festival> = emptyList(),
    val contributions: List<Contribution> = emptyList(),
    val months: List<MonthPlan> = emptyList(),
    val plans: List<CategoryPlan> = emptyList(),
    val questions: List<Question> = emptyList(),
    val batches: List<ImportBatch> = emptyList(),
    val sources: List<Source> = emptyList(),
    val places: List<Place> = emptyList(),
    val settings: Settings = Settings(),
) {
    fun payment(id: Long): Payment? = payments.find { it.id == id }
    fun account(id: Long?): Account? = accounts.find { it.id == id }
    fun bill(id: Long?): Bill? = bills.find { it.id == id }
    fun festival(id: Long?): Festival? = festivals.find { it.id == id }
    fun place(id: Long?): Place? = places.find { it.id == id }
    fun plan(month: YearMonth): MonthPlan? = months.filter { it.month <= month.key }.maxByOrNull { it.month }
}

val YearMonth.key: String get() = toString()
val LocalDate.ym: YearMonth get() = YearMonth.from(this)
val Payment.ym: YearMonth get() = date.ym

/** The same rule as the alert reader: lower case, and only letters, digits and @ are kept. */
fun payeeKey(raw: String): String = raw.lowercase().filter { it.isLetterOrDigit() || it == '@' }
