package kere.app

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import kere.money.Category
import kere.money.CutPlan
import kere.money.MonthInput
import kere.money.MonthState
import kere.money.Spend
import kere.money.monthState
import kere.money.planCut
import kere.money.rupees

enum class Tab(val label: String) { HOME("Home"), SPENDING("Spending"), BILLS("Bills"), PAYMENTS("Payments") }

/** What is open above the current tab. */
sealed interface Sheet {
    data object Calculation : Sheet
    data object AddPayment : Sheet
    data object Sample : Sheet
    data class CategoryDetail(val category: Category) : Sheet
}

/** Money that came in and counts as nothing until the owner says what it is. */
data class Question(val payee: String, val paise: Long)

enum class Answer(val label: String) {
    PAID_BACK("Paid back"),
    EXTRA_INCOME("Extra income"),
    REFUND("Refund"),
    OWN_TRANSFER("Own transfer"),
}

/** A short message with a way back. */
class Notice(val text: String, val undo: () -> Unit)

/** Holds the sample month in memory. Every change goes through here, so that it can be undone. */
class MoneyModel : ViewModel() {
    var scenario by mutableStateOf(SampleScenario.NORMAL)
        private set
    private var input: MonthInput by mutableStateOf(scenario.input)
    val month: MonthState by derivedStateOf { monthState(input) }

    /** Newest first. Payments on the same day keep the order they came in, latest on top. */
    val payments: List<Spend> by derivedStateOf { input.spends.reversed().sortedByDescending { it.date } }
    val bills get() = input.bills
    val moneyBackPaise get() = input.moneyBackPaise

    var tab by mutableStateOf(Tab.HOME)
    var sheet: Sheet? by mutableStateOf(null)
    var question: Question? by mutableStateOf(SAMPLE_QUESTION)
        private set
    var notice: Notice? by mutableStateOf(null)

    private var cuts by mutableStateOf(mapOf<Category, Int>())
    val plans: Map<Category, CutPlan> by derivedStateOf {
        cuts.mapNotNull { (category, percent) -> month.planCut(category, percent)?.let { category to it } }.toMap()
    }

    fun paymentsIn(category: Category) = payments.filter { it.category == category }

    /** Spending that counts against a plan. Plans start today in the sample. */
    fun usedOfPlan(category: Category) =
        input.spends.filter { it.category == category && it.date == input.today && !it.oneTime }.sumOf { it.paise }

    fun pay(payee: String, category: Category, paise: Long) {
        val name = payee.trim().ifEmpty { category.label }
        change("${rupees(paise)} to $name added") {
            it.copy(spends = it.spends + Spend(name, category, paise, it.today))
        }
        sheet = null
        tab = Tab.HOME
    }

    fun setPaid(name: String, paid: Boolean) = change(if (paid) "$name marked as paid" else "$name marked as due") {
        it.copy(bills = it.bills.map { bill -> if (bill.name == name) bill.copy(paid = paid) else bill })
    }

    fun answer(answer: Answer) {
        val asked = question ?: return
        question = null
        change("${rupees(asked.paise)} from ${asked.payee}: ${answer.label.lowercase()}", alsoUndo = { question = asked }) {
            when (answer) {
                Answer.PAID_BACK, Answer.REFUND -> it.copy(moneyBackPaise = it.moneyBackPaise + asked.paise)
                Answer.EXTRA_INCOME -> it.copy(incomePaise = it.incomePaise + asked.paise)
                Answer.OWN_TRANSFER -> it
            }
        }
    }

    fun keepPlan(category: Category, percent: Int) {
        cuts = if (percent == 0) cuts - category else cuts + (category to percent)
        sheet = null
    }

    fun choose(next: SampleScenario) {
        scenario = next
        input = next.input
        question = if (next == SampleScenario.NO_PAYMENTS) null else SAMPLE_QUESTION
        cuts = emptyMap()
        notice = null
        sheet = null
        tab = Tab.HOME
    }

    private fun change(text: String, alsoUndo: () -> Unit = {}, edit: (MonthInput) -> MonthInput) {
        val before = input
        input = edit(before)
        notice = Notice(text) {
            input = before
            alsoUndo()
            notice = null
        }
    }

    private companion object {
        val SAMPLE_QUESTION = Question("Ravi", 1_200_00)
    }
}
