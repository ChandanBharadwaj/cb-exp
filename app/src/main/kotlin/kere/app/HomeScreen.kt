package kere.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.TextStyle
import java.util.Locale
import kere.money.MonthState
import kere.money.easiestToReduce
import kere.money.forecastText
import kere.money.paceText
import kere.money.rupees

@Composable
fun HomeScreen(model: MoneyModel) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Hero(model)
        QuestionBlock(model)
        ComingUp(model)
        Recent(model)
        Spacer(Modifier.height(32.dp))
    }
}

/** The words of the painted block for one state of the month. */
class HeroWords(val label: String, val detail: String, val status: String?)

fun heroWords(month: MonthState): HeroWords {
    val days = if (month.daysLeft == 1) "today" else "for ${month.daysLeft} days"
    return when {
        month.poolPaise <= 0 -> HeroWords("Short this month", "Bills and savings are more than your income.", null)
        month.roomPaise < 0 -> HeroWords(
            "Over your limit",
            month.easiestToReduce()?.let { "${it.label} is the easiest to reduce." } ?: "There is nothing left to spend.",
            null,
        )
        month.categories.isEmpty() -> HeroWords("Left to spend", "${rupees(month.roomPerDayPaise!!)} a day $days", null)
        else -> HeroWords("Left to spend", "${rupees(month.roomPerDayPaise!!)} a day $days", paceText(month.paceGapPaise!!))
    }
}

@Composable
private fun Hero(model: MoneyModel) {
    val month = model.month
    val words = heroWords(month)
    val ground by animateColorAsState(month.standing.ground, tween(500), label = "ground")
    val text = month.standing.text
    val target = if (month.poolPaise <= 0) month.poolPaise else month.roomPaise
    // Counted in whole rupees, which a Float holds exactly at these sizes.
    val shown by animateFloatAsState((target / 100).toFloat(), tween(600, easing = FastOutSlowInEasing), label = "number")

    Column(Modifier.fillMaxWidth().background(ground).padding(bottom = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = SIDE, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(month.today.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH), Type.title, Modifier.weight(1f), text)
            IconButton(Glyph.SETTINGS, "Sample controls", colour = text) { model.sheet = Sheet.Sample }
        }
        Column(
            Modifier.fillMaxWidth().clickable(onClickLabel = "see how it is worked out", role = Role.Button) { model.sheet = Sheet.Calculation }
                .padding(horizontal = SIDE).padding(top = 20.dp, bottom = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Words(words.label, Type.strong, colour = text)
                Icon(Glyph.NEXT, text, 18.dp, 2.4f)
            }
            BasicText(
                rupees(shown.toLong() * 100),
                Modifier.fillMaxWidth().semantics {
                    heading()
                    contentDescription = spoken(rupees(target))
                },
                style = Type.hero.copy(color = text),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 72.sp, stepSize = 2.sp),
            )
            Words(words.detail, Type.body.copy(fontSize = 18.sp, lineHeight = 24.sp), colour = text)
        }
        if (month.poolPaise > 0) {
            FlowLine(words.status, month.forecastPaise?.let { "${forecastText(it)} by month end, estimate" }, month)
            RoomChart(month, Modifier.fillMaxWidth().padding(horizontal = SIDE).height(184.dp))
        }
    }
}

/** Pace in a solid tag, then where the month is heading. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowLine(status: String?, forecast: String?, month: MonthState) {
    if (status == null && forecast == null) return
    val text = month.standing.text
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (status != null) {
            Box(Modifier.background(text, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                Words(status.replaceFirstChar(Char::uppercase), Type.small, colour = month.standing.ground)
            }
        }
        if (forecast != null) Words(forecast, Type.small, colour = text)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionBlock(model: MoneyModel) {
    AnimatedVisibility(model.question != null) {
        val asked = model.question ?: return@AnimatedVisibility
        Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
            Words("${rupees(asked.paise)} from ${asked.payee}. What is it?", Type.title, Modifier.padding(horizontal = SIDE).semantics { heading() })
            Words("It is not counted until you answer.", Type.small, Modifier.padding(horizontal = SIDE), LocalColours.current.soft)
            FlowRow(
                Modifier.padding(horizontal = SIDE).padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { Answer.entries.forEach { Chip(it.label) { model.answer(it) } } }
        }
    }
}

@Composable
private fun ComingUp(model: MoneyModel) {
    val month = model.month
    val due = model.bills.filterNot { it.paid }.sortedBy { it.dueDay }.take(3)
    val festival = month.festivals.firstOrNull()
    if (due.isEmpty() && festival == null) return
    Spacer(Modifier.height(20.dp))
    SectionTitle("Coming up", "All bills") { model.tab = Tab.BILLS }
    due.forEachIndexed { i, bill ->
        if (i > 0) Divider(SIDE + DATE_WIDTH + 14.dp)
        BillRow(bill, month)
    }
    if (festival != null) {
        if (due.isNotEmpty()) Divider(SIDE + DATE_WIDTH + 14.dp)
        FestivalRow(festival, month)
    }
}

@Composable
private fun Recent(model: MoneyModel) {
    Spacer(Modifier.height(20.dp))
    if (model.payments.isEmpty()) {
        SectionTitle("Payments")
        Words("None yet this month. Tap + to add the first one.", Type.body, Modifier.padding(horizontal = SIDE), LocalColours.current.soft)
        return
    }
    SectionTitle("Latest payments", "See all") { model.tab = Tab.PAYMENTS }
    model.payments.take(4).forEachIndexed { i, pay ->
        if (i > 0) Divider(SIDE + 20.dp)
        PaymentRow(pay, dayName(pay.date, month = model.month))
    }
}
