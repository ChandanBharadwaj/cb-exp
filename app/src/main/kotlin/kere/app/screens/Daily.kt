package kere.app.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kere.app.KereModel
import kere.app.Page
import kere.app.Panel
import kere.app.Tab
import kere.app.data.UNKNOWN
import kere.app.ui.Choices
import kere.app.ui.FillBar
import kere.app.ui.Fold
import kere.app.ui.Gap
import kere.app.ui.H2
import kere.app.ui.Hint
import kere.app.ui.ItemRow
import kere.app.ui.KeyValue
import kere.app.ui.Label
import kere.app.ui.Lead
import kere.app.ui.LinkButton
import kere.app.ui.MainButton
import kere.app.ui.MoneyField
import kere.app.ui.NoteBox
import kere.app.ui.PageFrame
import kere.app.ui.Pills
import kere.app.ui.Poured
import kere.app.ui.QuietButton
import kere.app.ui.T
import kere.app.ui.TextInput
import kere.app.ui.Toggle
import kere.app.ui.Type
import kere.app.ui.colour
import kere.app.ui.goOnGround
import kere.app.ui.onGround
import kere.app.ui.warnOnGround
import kere.app.ui.wellOnGround
import kere.money.Bill
import kere.money.BillLine
import kere.money.Category
import kere.money.Festival
import kere.money.FestivalLine
import kere.money.Payment
import kere.money.Question
import kere.money.QuestionType
import kere.money.asideQuestions
import kere.money.askAbout
import kere.money.closeQuestion
import kere.money.count
import kere.money.key
import kere.money.linkBill
import kere.money.mergeTwo
import kere.money.monthName
import kere.money.openQuestions
import kere.money.payeeKey
import kere.money.rupees
import kere.money.saveBill
import kere.money.saveFestival
import kere.money.setBillAmount
import kere.money.setBillPaid
import kere.money.setCategory
import kere.money.setShare
import kere.money.stopBill
import kere.money.suggestions
import kere.money.update
import kere.money.ym
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private val dailyPages = setOf("working", "questions", "bill", "edit-bill", "festival")

fun isDailyPage(id: String): Boolean = id in dailyPages

@Composable
fun DailyPage(m: KereModel, page: Page) = when (page.id) {
    "working" -> WorkingPage(m)
    "questions" -> QuestionsPage(m)
    "bill" -> BillPage(m, page.arg.toLongOrNull())
    "edit-bill" -> EditBillPage(m, page.arg.toLongOrNull())
    else -> FestivalPage(m, page.arg.toLongOrNull())
}

/** Shown when the thing a page was opened for has since been removed. */
@Composable
private fun Gone(m: KereModel, title: String) = PageFrame(m, title) { Hint("This is no longer here.") }

/** Whole rupees as the digits a money field holds. Nothing for zero, so the field shows as empty. */
private fun digitsOf(paise: Long): String = if (paise > 0) (paise / 100).toString() else ""

private fun paiseOf(digits: String): Long = (digits.toLongOrNull() ?: 0) * 100

/** Leaves the pages and shows a tab, for a line that leads to one. */
private fun KereModel.leaveTo(tab: Tab) {
    closePages()
    go(tab)
}

// ── How the number is worked out ──

@Composable
private fun WorkingPage(m: KereModel) {
    val s = m.month
    val planned = m.store.plan(s.month)?.incomePaise ?: 0
    PageFrame(m, "How this is worked out", monthName(s.month)) {
        ItemRow("Income", incomeNote(planned, s.incomePaise), rupees(s.incomePaise), more = true, onClick = { m.open("income") })
        ItemRow("Savings", amount = "− ${rupees(s.savingsPaise)}", more = true, onClick = { m.open("income") })
        ItemRow("Festivals", amount = "− ${rupees(s.festivalPaise)}", more = true, onClick = { m.open("festivals") })
        ItemRow("Bills, paid", amount = "− ${rupees(s.fixedPaidPaise)}", more = true, onClick = { m.leaveTo(Tab.BILLS) })
        ItemRow("Bills, still due", amount = "− ${rupees(s.fixedDuePaise)}", more = true, onClick = { m.leaveTo(Tab.BILLS) })
        // A shortfall is said in words, never with a minus sign alone.
        if (s.poolPaise < 0) KeyValue("Commitments above income", rupees(s.poolPaise), total = true)
        else KeyValue("Yours to spend", rupees(s.poolPaise), total = true)
        ItemRow(
            "Spent so far", if (s.moneyBackPaise > 0) "After ${rupees(s.moneyBackPaise)} that came back" else "",
            "− ${rupees(s.spentPaise)}", more = true, onClick = { m.leaveTo(Tab.SPENDING) },
        )
        GrandTotal(if (s.roomPaise < 0) "Over" else "Left", rupees(s.roomPaise))
        val perDay = s.perDayPaise
        Hint((if (perDay != null) "That is ${rupees(perDay)} a day for ${count(s.daysLeft, "day")}. " else "") + "Tap any line to see what is behind it.", Modifier.padding(top = 6.dp))
    }
}

private fun incomeNote(planned: Long, income: Long): String = when {
    planned == 0L -> "Not set yet"
    income > planned -> "With ${rupees(income - planned)} extra income"
    else -> ""
}

/** The last line of the working: what is left, in the largest type on the page. */
@Composable
private fun GrandTotal(name: String, amount: String) {
    val line = onGround()
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).drawBehind { drawLine(line, Offset.Zero, Offset(size.width, 0f), 2.dp.toPx()) }.padding(vertical = 12.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(name, Type.title, Modifier.weight(1f))
        T(amount, Type.title)
    }
}

// ── Questions ──

@Composable
private fun QuestionsPage(m: KereModel) {
    val open = m.store.openQuestions()
    val aside = m.store.asideQuestions()
    PageFrame(m, "Questions", if (open.isNotEmpty()) "${count(open.size, "question")}, one tap each" else "Nothing to answer") {
        for (q in open) key(q.id) { QuestionCard(m, q) }
        if (open.isEmpty()) Lead("All done. Kere asks only when your answer would change a number.")
        if (aside.isNotEmpty()) {
            H2("Set aside")
            Hint("Not answered within 7 days. Each still counts as it is until you answer.")
            for (q in aside) key(q.id) { QuestionCard(m, q) }
        }
    }
}

/** One question as the owner reads it: what is asked, why, the answers, and what each answer does. */
private class QuestionWords(val title: String, val why: String, val answers: List<String>, val pick: (Int) -> Unit)

/** A question in a grey box, answered with one tap. Used on Home and on the Questions page. */
@Composable
internal fun QuestionCard(m: KereModel, q: Question) {
    val p = m.store.payment(q.paymentId) ?: return
    val ask = asking(m, q, p)
    NoteBox {
        T(ask.title, Type.rowName, Modifier.semantics { heading() })
        if (ask.why.isNotEmpty()) Hint(ask.why, Modifier.padding(top = 2.dp))
        Choices(ask.answers, onPick = ask.pick)
    }
}

/** "today", "yesterday" or "on 3 March". */
private fun onDay(date: LocalDate, today: LocalDate): String =
    dayWords(date, today).let { if (date >= today.minusDays(1)) it.lowercase() else "on $it" }

/** "Your phone was near Office. ", or nothing when no place was saved. */
private fun near(m: KereModel, p: Payment): String = m.store.place(p.placeId)?.let { m.store.nearWords(it) + " " }.orEmpty()

private fun asking(m: KereModel, q: Question, p: Payment): QuestionWords {
    val bill = m.store.bill(q.otherId)
    return when {
        q.type == QuestionType.TWO_OR_ONE -> askTwoOrOne(m, q, p)
        q.type == QuestionType.MONEY_IN -> askMoneyIn(m, p)
        q.type == QuestionType.LARGE -> askLarge(m, q, p)
        q.type == QuestionType.BILL_MAYBE && bill != null -> askBill(m, q, p, bill)
        else -> askWhatFor(m, p)
    }
}

private fun askTwoOrOne(m: KereModel, q: Question, p: Payment): QuestionWords {
    val apart = q.otherId?.let(m.store::payment)?.let { count(maxOf(1, ((abs(p.at - it.at) + 59_999) / 60_000).toInt()), "minute") }
    val title = if (apart != null) "${rupees(p.paise)} twice in $apart. Two payments or one?" else "${rupees(p.paise)} twice. Two payments or one?"
    return QuestionWords(title, "${near(m, p)}Both went to ${p.payee}. If it was one payment, Kere counts it once.", listOf("Two", "One")) { picked ->
        if (picked == 0) m.change("Kept as two payments") { closeQuestion(q.id) } else m.change("Counted once") { mergeTwo(q.id) }
    }
}

private val moneyInAnswers = listOf(Category.PAID_BACK, Category.EXTRA_INCOME, Category.REFUND, Category.TRANSFER)

private fun askMoneyIn(m: KereModel, p: Payment): QuestionWords {
    val sum = rupees(p.paise)
    val title = if (p.payee == UNKNOWN) "$sum came in. What is it?" else "$sum from ${p.payee}. What is it?"
    val answers = moneyInAnswers.map { if (it == Category.TRANSFER) "Own transfer" else it.label }
    return QuestionWords(title, "It came in ${onDay(p.date, m.today)}. Your answer changes what is left.", answers) { picked ->
        val said = when (moneyInAnswers[picked]) {
            Category.TRANSFER -> "Own transfer. Nothing changes"
            Category.EXTRA_INCOME -> "$sum added to ${monthName(p.ym)}’s income"
            else -> "$sum taken off your spending"
        }
        m.change(said) { setCategory(p.id, moneyInAnswers[picked], false) }
    }
}

private fun askLarge(m: KereModel, q: Question, p: Payment): QuestionWords = QuestionWords(
    "${rupees(p.paise)} at ${p.payee}. Will it repeat?",
    "${near(m, p)}It is larger than you usually spend on ${p.category.label.lowercase()}. If it was one time, it stays out of the estimate.",
    listOf("One time", "It repeats"),
) { picked ->
    if (picked == 0) m.change("Kept out of the estimate") { update(p.id) { it.copy(oneTime = true) }.closeQuestion(q.id) }
    else m.change("Counted in the estimate") { closeQuestion(q.id) }
}

private fun askBill(m: KereModel, q: Question, p: Payment, bill: Bill): QuestionWords = QuestionWords(
    "${rupees(p.paise)} to ${p.payee}. Is this your ${bill.name} bill?",
    "${near(m, p)}Money for bills is kept aside already, so a bill does not count as spending.",
    listOf("Yes", "No"),
) { picked ->
    if (picked == 0) m.change("${bill.name} marked as paid") { linkBill(p.id, bill.id).closeQuestion(q.id) }
    // With the bill ruled out, the payment may still need sorting, so Kere asks what it was for.
    else m.change("Not the ${bill.name} bill") { closeQuestion(q.id).askAbout(p.id, m.device.now()) }
}

private fun askWhatFor(m: KereModel, p: Payment): QuestionWords {
    val guesses = m.store.suggestions(p)
    val place = m.store.place(p.placeId)
    val usual = place?.let { m.store.usualAt(it.id) }
    val why = when {
        place != null -> m.store.nearWords(place) + if (usual != null) " You mostly pay for ${usual.label.lowercase()} there." else ""
        m.store.settings.trackPlaces && !p.online -> "No place was saved for this one."
        else -> ""
    }
    val title = if (p.payee == UNKNOWN) "${rupees(p.paise)} paid. What was it for?" else "${rupees(p.paise)} to ${p.payee}. What was it for?"
    return QuestionWords(title, why, guesses.map { it.label } + "Something else") { picked ->
        if (picked < guesses.size) m.change("${p.payee} set to ${guesses[picked].label}") { setCategory(p.id, guesses[picked], true) }
        else {
            // The full list of categories is in the payment's panel, which sits under the pages.
            m.closePages()
            m.show(Panel.Pay(p.id))
        }
    }
}

// ── One bill ──

/** "January", with the year when it is not this one. */
private fun monthWords(month: YearMonth, today: LocalDate): String = if (month.year == today.year) monthName(month) else "${monthName(month)} ${month.year}"

private fun billSub(bill: Bill, line: BillLine?, today: LocalDate): String {
    if (line == null) return if (bill.active) "Not due this month" else "Stopped"
    val late = line.daysLate(today)
    val away = (line.due.toEpochDay() - today.toEpochDay()).toInt()
    val due = "${line.due.dayOfMonth} ${monthName(line.due.ym)}"
    return when {
        line.paid -> "Paid this month"
        late > 0 -> "Due $due, ${count(late.toInt(), "day")} late"
        away == 0 -> "Due today"
        else -> "Due $due, in ${count(away, "day")}"
    }
}

@Composable
private fun BillPage(m: KereModel, id: Long?) {
    val bill = m.store.bill(id) ?: return Gone(m, "Bill")
    val line = m.month.bills.find { it.bill.id == bill.id }
    val month = m.month.month
    val foot: (@Composable ColumnScope.() -> Unit)? = when {
        line == null -> null
        line.paid -> ({ QuietButton("Mark as not paid") { m.change("${bill.name} marked as not paid") { setBillPaid(bill.id, month, false) } } })
        else -> ({ MainButton("Mark as paid") { m.change("${bill.name} marked as paid") { setBillPaid(bill.id, month, true) } } })
    }
    PageFrame(m, bill.name, billSub(bill, line, m.today), foot = foot) {
        if (line != null) ThisMonth(m, line)
        BillHistory(m, bill)
        LinkButton("Edit this bill") { m.open("edit-bill", bill.id.toString()) }
        if (bill.active) StopBill(m, bill)
    }
}

/** This month's amount, how it compares with the usual one, and a way to correct it. */
@Composable
private fun ThisMonth(m: KereModel, line: BillLine) {
    val bill = line.bill
    T(rupees(line.paise), Type.big)
    if (line.aboveUsualPaise > 0) T("${rupees(line.aboveUsualPaise)} more than usual.") else Hint("About the same as usual.")
    KeyValue("Usual amount", rupees(line.usualPaise))
    val paidWith = line.paymentId?.let(m.store::payment)
    if (paidWith != null) {
        ItemRow("Paid to ${paidWith.payee}", dayWords(paidWith.date, m.today), more = true, onClick = { m.closePages(); m.show(Panel.Pay(paidWith.id)) })
    } else Fold("Change this month’s amount") {
        var amount by rememberSaveable(line.paise) { mutableStateOf(digitsOf(line.paise)) }
        MoneyField(amount, "This month’s amount", small = true) { amount = it }
        Hint("Only ${monthName(m.month.month)} changes. Edit the bill to change every month.", Modifier.padding(top = 6.dp))
        if (paiseOf(amount) > 0 && paiseOf(amount) != line.paise) LinkButton("Save this amount") {
            m.change("${bill.name} is ${rupees(paiseOf(amount))} this month") { setBillAmount(bill.id, m.month.month, paiseOf(amount)) }
        }
    }
}

@Composable
private fun BillHistory(m: KereModel, bill: Bill) {
    val earlier = m.store.billMonths.filter { it.billId == bill.id && it.month < m.month.month.key }.sortedByDescending { it.month }.take(6)
    H2("Before this")
    if (earlier.isEmpty()) Hint("No earlier months yet.")
    for (row in earlier) KeyValue(monthWords(YearMonth.parse(row.month), m.today), rupees(row.paise) + if (row.paid) "" else ", not paid")
}

@Composable
private fun StopBill(m: KereModel, bill: Bill) {
    LinkButton("Stop this bill", bad = true) {
        m.back()
        m.change("${bill.name} stopped") { stopBill(bill.id, m.today) }
    }
}

// ── Add or edit a bill ──

private val howOften = listOf(1 to "Every month", 3 to "Every 3 months", 6 to "Every 6 months", 12 to "Every year")

/** A short number typed with the number keys, such as the day a bill is due. */
@Composable
private fun DayInput(value: String, label: String, onChange: (String) -> Unit) {
    BasicTextField(
        value = value, onValueChange = { onChange(it.filter(Char::isDigit).take(2)) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).background(wellOnGround(), Poured).padding(horizontal = 18.dp).semantics { contentDescription = label },
        textStyle = Type.body.copy(fontSize = 18.sp, color = onGround()), singleLine = true, cursorBrush = SolidColor(goOnGround()),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        decorationBox = { inner -> Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) { inner() } },
    )
}

@Composable
private fun EditBillPage(m: KereModel, id: Long?) {
    val old = m.store.bill(id)
    if (id != null && old == null) return Gone(m, "Edit bill")
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(digitsOf(old?.expectedPaise ?: 0)) }
    var day by rememberSaveable { mutableStateOf((old?.dueDay ?: 5).toString()) }
    var every by rememberSaveable { mutableStateOf(old?.everyMonths ?: 1) }
    // Only the payee's key is kept, and it is shown only when it is not simply the bill's name.
    var payee by rememberSaveable { mutableStateOf(old?.payeeKey?.takeIf { it != payeeKey(old.name) }.orEmpty()) }
    var wrong by rememberSaveable { mutableStateOf("") }

    fun save() {
        val clean = name.trim()
        wrong = when {
            clean.isEmpty() -> "Give the bill a name."
            m.store.bills.any { it.id != old?.id && it.active && it.name.equals(clean, ignoreCase = true) } -> "There is already a bill with this name."
            paiseOf(amount) <= 0 -> "The amount must be above 0."
            day.toIntOrNull() !in 1..31 -> "The day must be from 1 to 31."
            else -> ""
        }
        if (wrong.isNotEmpty()) return
        m.back()
        m.change("$clean saved") { saveBill(old?.id, clean, paiseOf(amount), day.toInt(), every, payee, m.today) }
    }

    PageFrame(m, if (old != null) "Edit bill" else "Add a bill", foot = { MainButton("Save") { save() } }) {
        Label("Name")
        TextInput(name, "Such as Water", label = "Name") { name = it.take(24) }
        Label("Amount")
        MoneyField(amount, "Amount") { amount = it }
        Label("Due on day")
        DayInput(day, "Due on day") { day = it }
        Hint("1 to 31. In short months, the last day is used.", Modifier.padding(top = 4.dp))
        Label("How often")
        Pills(howOften, every) { every = it }
        Label("Its name in payment alerts")
        TextInput(payee, "Such as BESCOM", label = "Its name in payment alerts") { payee = it }
        Hint("When a payment to this name arrives, Kere marks the bill as paid. Leave it empty to use the bill’s own name.", Modifier.padding(top = 4.dp))
        if (wrong.isNotEmpty()) T("$wrong Nothing has been saved.", Type.label, Modifier.padding(top = 12.dp), color = warnOnGround())
        if (old != null && old.active) StopBill(m, old)
    }
}

// ── One festival ──

@Composable
private fun FestivalPage(m: KereModel, id: Long?) {
    val f = m.store.festival(id) ?: return Gone(m, "Festival")
    val line = m.month.festivals.find { it.festival.id == f.id }
    val past = f.date < m.today
    var target by rememberSaveable(f.targetPaise) { mutableStateOf(digitsOf(f.targetPaise)) }
    var share by rememberSaveable(line?.sharePaise) { mutableStateOf(digitsOf(line?.sharePaise ?: 0)) }

    // Calendars differ on festival dates, so the owner can put in the one their family follows.
    val was = f.date
    var day by rememberSaveable(f.date) { mutableStateOf(was.dayOfMonth.toString()) }
    var month by rememberSaveable(f.date) { mutableStateOf(was.monthValue.toString()) }
    var year by rememberSaveable(f.date) { mutableStateOf(was.year.toString()) }
    var problem by rememberSaveable { mutableStateOf("") }

    fun save() {
        val aim = paiseOf(target)
        val typedShare = paiseOf(share).takeIf { aim > 0 && line != null && it != line.sharePaise }
        val date = runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()
        if (date == null) { problem = "That date does not exist."; return }
        if (date < m.today) { problem = "That date has passed."; return }
        val moved = date != f.date
        m.back()
        m.change(if (aim > 0) "${f.name}: ${rupees(aim)}" else if (moved) "${f.name} moved" else "${f.name} has no target") {
            // A new target or date works out this month's share again. A share the owner typed wins over that.
            val saved = if (aim != f.targetPaise || moved) saveFestival(f.id, f.name, date, aim, true, m.today) else this
            if (typedShare != null) saved.setShare(f.id, m.today.ym, typedShare) else saved
        }
    }

    val foot: (@Composable ColumnScope.() -> Unit)? = if (f.active && !past) ({ MainButton("Save") { save() } }) else null
    PageFrame(m, f.name, if (past) "This year’s is over" else dayWords(f.date, m.today), foot = foot) {
        Toggle("Plan for ${f.name}", f.active) { on ->
            m.change(if (on) "${f.name} turned on" else "${f.name} turned off") { saveFestival(f.id, f.name, f.date, f.targetPaise, on, m.today) }
        }
        if (f.note.isNotEmpty()) Hint("${f.note}.")
        when {
            !f.active -> Unit
            past -> if (line != null) AfterFestival(m, line)
            else -> {
                if (line != null && f.targetPaise > 0) KeptAside(f, line)
                Label("Target")
                MoneyField(target, "Target") { target = it }
                Hint("What you expect to spend on it. Kere spreads it over the months that are left.", Modifier.padding(top = 4.dp))
                if (line != null && f.targetPaise > 0) {
                    Label("Kept aside this month")
                    MoneyField(share, "Kept aside this month", small = true) { share = it }
                    Hint(shareWords(f, line), Modifier.padding(top = 4.dp))
                    Gap()
                    KeyValue("Months to go", count(line.monthsLeft, "month"))
                    KeyValue("Spent on it so far", rupees(line.spentPaise))
                }
                Fold("Change the date") {
                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        PlainField(day, "Day", Modifier.weight(1f), max = 2, keyboard = KeyboardType.Number) { day = it; problem = "" }
                        PlainField(month, "Month", Modifier.weight(1f), label = "Month, as a number", max = 2, keyboard = KeyboardType.Number) { month = it; problem = "" }
                        PlainField(year, "Year", Modifier.weight(1.3f), max = 4, keyboard = KeyboardType.Number) { year = it; problem = "" }
                    }
                    Hint("Day, month and year, as numbers.", Modifier.padding(top = 4.dp))
                }
                if (problem.isNotEmpty()) ProblemText(problem)
            }
        }
    }
}

@Composable
private fun KeptAside(f: Festival, line: FestivalLine) {
    FillBar(grown(line.setAsidePaise.toFloat() / f.targetPaise), Category.FESTIVALS.colour())
    T("${rupees(line.setAsidePaise)} of ${rupees(f.targetPaise)} kept aside")
}

private fun shareWords(f: Festival, line: FestivalLine): String =
    if (line.monthsLeft > 1) "${rupees(line.sharePaise)} a month until ${monthName(f.date.ym.minusMonths(1))} gets you there." else "This is the last month before ${f.name}."

/** After the day itself: what was kept aside, what was spent, and a week later what was not used. */
@Composable
private fun AfterFestival(m: KereModel, line: FestivalLine) {
    val unused = line.setAsidePaise - line.spentPaise
    val released = m.today.toEpochDay() - line.festival.day >= 7
    KeyValue("Kept aside", rupees(line.setAsidePaise))
    KeyValue("Spent on it", rupees(line.spentPaise))
    when {
        unused < 0 -> Hint("${rupees(unused)} more than was kept aside. That part counts as spending.", Modifier.padding(top = 6.dp))
        unused > 0 && released -> {
            T("${rupees(unused)} not used", Type.rowName, Modifier.padding(top = 10.dp))
            Hint("It is not added to what is left.")
        }
    }
}
