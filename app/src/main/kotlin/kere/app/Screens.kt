package kere.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kere.money.Category
import kere.money.DueBill
import kere.money.Festival
import kere.money.MonthState
import kere.money.Spend
import kere.money.rupees

@Composable
fun SpendingScreen(model: MoneyModel) {
    val month = model.month
    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenTop("Spending", rupees(month.spentPaise), "of ${rupees(maxOf(0, month.poolPaise))} you can spend this month")
        if (month.categories.isEmpty()) {
            Words("Nothing spent yet this month.", Type.body, Modifier.padding(horizontal = SIDE))
            return@Column
        }
        SplitBar(month)
        Spacer(Modifier.height(12.dp))
        val most = month.categories.first().spentPaise.toFloat()
        month.categories.forEachIndexed { i, total ->
            if (i > 0) Divider()
            val plan = model.plans[total.category]
            Column(
                Modifier.fillMaxWidth().clickable(onClickLabel = "open", role = Role.Button) { model.sheet = Sheet.CategoryDetail(total.category) }
                    .padding(horizontal = SIDE, vertical = 16.dp).semantics(mergeDescendants = true) { },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Words(total.category.label, Type.strong, Modifier.weight(1f))
                    Words(rupees(total.spentPaise), Type.strong)
                }
                Meter(total.spentPaise / most, total.category.colour, Modifier.padding(vertical = 8.dp))
                val detail = when {
                    plan != null -> "Plan: ${rupees(model.usedOfPlan(total.category))} of ${rupees(plan.plannedPaise)} used"
                    total.expectedRestPaise != null -> "About ${rupees(total.expectedRestPaise!!)} more by month end, estimate"
                    else -> null
                }
                if (detail != null) Words(detail, Type.small, colour = LocalColours.current.soft)
            }
        }
        if (model.moneyBackPaise > 0) {
            Divider()
            ItemRow("Money back", "Taken off your spending", "− ${rupees(model.moneyBackPaise)}")
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** Every category side by side, against all the money there is to spend. */
@Composable
private fun SplitBar(month: MonthState) {
    val rest = LocalColours.current.panel
    Canvas(Modifier.fillMaxWidth().padding(horizontal = SIDE).height(28.dp).clip(RoundedCornerShape(8.dp))) {
        drawRect(rest)
        val whole = maxOf(month.poolPaise, month.categories.sumOf { it.spentPaise }).toFloat()
        val gap = 2.dp.toPx()
        var x = 0f
        month.categories.forEach {
            val width = size.width * it.spentPaise / whole
            drawRect(it.category.colour, Offset(x, 0f), Size((width - gap).coerceAtLeast(1f), size.height))
            x += width
        }
    }
}

val DATE_WIDTH = 44.dp

@Composable
fun BillsScreen(model: MoneyModel) {
    val month = model.month
    val due = model.bills.filterNot { it.paid }.sortedBy { it.dueDay }
    val paid = model.bills.filter { it.paid }.sortedBy { it.dueDay }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenTop("Bills", if (due.isEmpty()) "All paid" else "${rupees(month.fixedDuePaise)} due", "${rupees(month.fixedPaidPaise)} already paid this month")
        BillGroup("Still due", due, model)
        BillGroup("Paid", paid, model)
        if (month.festivals.isNotEmpty()) {
            SectionTitle("Festivals")
            month.festivals.forEachIndexed { i, festival ->
                if (i > 0) Divider(SIDE + DATE_WIDTH + 14.dp)
                FestivalRow(festival, month)
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun BillGroup(title: String, bills: List<DueBill>, model: MoneyModel) {
    if (bills.isEmpty()) return
    SectionTitle(title)
    bills.forEachIndexed { i, bill ->
        if (i > 0) Divider(SIDE + DATE_WIDTH + 14.dp)
        BillRow(bill, model.month) { model.setPaid(bill.name, !bill.paid) }
    }
    Spacer(Modifier.height(20.dp))
}

/** A bill beside its date. With [onToggle], the row has a button that marks it as paid or due. */
@Composable
fun BillRow(bill: DueBill, month: MonthState, onToggle: (() -> Unit)? = null) {
    val days = bill.dueDay - month.today.dayOfMonth
    val detail = when {
        bill.paid -> "Paid"
        days < 0 -> "${-days} ${if (days == -1) "day" else "days"} late"
        days == 0 -> "Due today"
        days == 1 -> "Due tomorrow"
        else -> "Due in $days days"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ItemRow(bill.name, detail, rupees(bill.paise), Modifier.weight(1f), lead = { DateBlock(month.today.withDayOfMonth(minOf(bill.dueDay, month.daysInMonth))) })
        if (onToggle != null) PaidToggle(bill, onToggle)
    }
}

@Composable
private fun PaidToggle(bill: DueBill, onToggle: () -> Unit) {
    val colours = LocalColours.current
    Box(
        Modifier.padding(end = 12.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { contentDescription = if (bill.paid) "Mark ${bill.name} as due" else "Mark ${bill.name} as paid" }
            .padding(10.dp)
            .background(if (bill.paid) Standing.AHEAD.ground else colours.panel, RoundedCornerShape(14.dp)).padding(4.dp),
    ) { Icon(Glyph.CHECK, if (bill.paid) Standing.AHEAD.text else colours.soft, 20.dp, 2.6f) }
}

@Composable
private fun DateBlock(date: LocalDate) = Column(Modifier.widthIn(min = DATE_WIDTH), horizontalAlignment = Alignment.CenterHorizontally) {
    Words("${date.dayOfMonth}", Type.title)
    Words(date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), Type.tiny, colour = LocalColours.current.soft)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FestivalRow(festival: Festival, month: MonthState) {
    val days = ChronoUnit.DAYS.between(month.today, festival.date)
    val months = maxOf(1, ChronoUnit.MONTHS.between(month.month, YearMonth.from(festival.date)) - 1)
    val share = (festival.toGoPaise + months * 100 - 1) / (months * 100) * 100
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 12.dp).semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DateBlock(festival.date)
        Column(Modifier.weight(1f)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Words(festival.name, Type.strong, Modifier.padding(end = 12.dp))
                Words("${rupees(festival.setAsidePaise)} of ${rupees(festival.targetPaise)}", Type.strong)
            }
            Meter(festival.setAsidePaise.toFloat() / festival.targetPaise, Standing.AHEAD.ground, Modifier.padding(vertical = 8.dp))
            val detail = if (festival.toGoPaise == 0L) "Fully set aside. $days days to go" else "${rupees(share)} a month gets you there"
            Words(detail, Type.small, colour = LocalColours.current.soft)
        }
    }
}

@Composable
fun PaymentsScreen(model: MoneyModel) {
    val field = rememberTextFieldState()
    val search = field.text.toString()
    val colours = LocalColours.current
    val found = model.payments.filter { search.isBlank() || search.trim().lowercase() in "${it.payee} ${it.category.label}".lowercase() }
    val byDay = found.groupBy { it.date }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            val count = if (found.size == 1) "1 payment" else "${found.size} payments"
            ScreenTop("Payments", rupees(found.sumOf { it.paise }), if (search.isBlank()) "$count this month" else "$count found")
            SearchField(field)
        }
        if (found.isEmpty()) item {
            Words(if (search.isBlank()) "No payments yet this month." else "No payment matches “$search”.", Type.body, Modifier.padding(SIDE), colours.soft)
        }
        byDay.forEach { (date, all) ->
            item(key = date.toString()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = 24.dp, bottom = 4.dp)) {
                    Words(dayName(date, model.month), Type.small, Modifier.weight(1f).semantics { heading() }, colours.soft)
                    Words(rupees(all.sumOf { it.paise }), Type.small, colour = colours.soft)
                }
            }
            itemsIndexed(all) { i, pay ->
                if (i > 0) Divider(SIDE + 20.dp)
                PaymentRow(pay, pay.category.label)
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun SearchField(state: TextFieldState) {
    val colours = LocalColours.current
    BasicTextField(
        state,
        Modifier.fillMaxWidth().padding(horizontal = SIDE).semantics { contentDescription = "Search payments" },
        textStyle = Type.body.copy(color = colours.ink),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colours.ink),
        decorator = { field ->
            Row(
                Modifier.background(colours.panel, RoundedCornerShape(14.dp)).heightIn(min = 52.dp).padding(start = 14.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Glyph.SEARCH, colours.soft, 20.dp)
                Box(Modifier.weight(1f)) {
                    if (state.text.isEmpty()) Words("Name or category", Type.body, colour = colours.soft)
                    field()
                }
                if (state.text.isNotEmpty()) IconButton(Glyph.CLOSE, "Clear search", colour = colours.soft) { state.clearText() }
            }
        },
    )
}

@Composable
fun PaymentRow(pay: Spend, detail: String) =
    ItemRow(pay.payee, detail, rupees(pay.paise), lead = { CategoryMark(pay.category.colour) })

fun dayName(date: LocalDate, month: MonthState): String = when (ChronoUnit.DAYS.between(date, month.today)) {
    0L -> "Today"
    1L -> "Yesterday"
    else -> "${date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}, ${date.short()}"
}
