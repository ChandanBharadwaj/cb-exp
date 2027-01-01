package kere.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kere.money.Category
import kere.money.forecastText
import kere.money.planCut
import kere.money.rupees
import kotlin.math.roundToInt

private val settle = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** One sheet at a time, rising from the bottom. Tap outside, drag it down or go back to close it. */
@Composable
fun SheetLayer(model: MoneyModel) {
    val open = model.sheet
    // Keeps the last sheet on screen while it slides away.
    var shown by remember { mutableStateOf(open) }
    if (open != null) shown = open
    AnimatedVisibility(open != null, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                .pointerInput(Unit) { detectTapGestures { model.sheet = null } }
                .semantics { contentDescription = "Close" },
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            open != null,
            enter = slideInVertically(tween(320, easing = settle)) { it },
            exit = slideOutVertically(tween(200)) { it },
        ) {
            val sheet = shown ?: return@AnimatedVisibility
            var pulled by remember(open) { mutableFloatStateOf(0f) }
            val colours = LocalColours.current
            Column(
                Modifier.statusBarsPadding().padding(top = 16.dp).widthIn(max = 640.dp).fillMaxWidth()
                    .offset { IntOffset(0, pulled.roundToInt()) }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(colours.ground)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = "Details" },
            ) {
                Box(
                    Modifier.fillMaxWidth().height(28.dp).draggable(
                        rememberDraggableState { pulled = (pulled + it).coerceAtLeast(0f) },
                        Orientation.Vertical,
                        onDragStopped = { speed -> if (pulled > 240f || speed > 1500f) model.sheet = null else pulled = 0f },
                    ),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(36.dp, 4.dp).background(colours.line, RoundedCornerShape(2.dp))) }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(bottom = 20.dp),
                ) {
                    when (sheet) {
                        Sheet.Calculation -> Calculation(model)
                        Sheet.AddPayment -> AddPayment(model)
                        Sheet.Sample -> SampleControls(model)
                        is Sheet.CategoryDetail -> CategoryDetail(sheet.category, model)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) =
    Words(text, Type.title, Modifier.padding(horizontal = SIDE).padding(top = 4.dp, bottom = 12.dp).semantics { heading() })

private class Line(val label: String, val amount: String, val total: Boolean = false, val items: List<Pair<String, String>> = emptyList())

/** From income to what is left. Lines with items open to show them. */
@Composable
private fun Calculation(model: MoneyModel) {
    val month = model.month
    val colours = LocalColours.current
    fun minus(paise: Long) = "− ${rupees(paise)}"
    fun bills(paid: Boolean) = model.bills.filter { it.paid == paid }.map { it.name to rupees(it.paise) }
    fun signed(paise: Long, below: String) = if (paise < 0) "${rupees(paise)} $below" else rupees(paise)
    val lines = listOf(
        Line("Income", rupees(month.incomePaise)),
        Line("Savings", minus(month.savingsPaise)),
        Line("Festivals", minus(month.festivalPaise), items = month.festivals.filter { it.contributionPaise > 0 }.map { it.name to rupees(it.contributionPaise) }),
        Line("Bills paid", minus(month.fixedPaidPaise), items = bills(paid = true)),
        Line("Bills still due", minus(month.fixedDuePaise), items = bills(paid = false)),
        Line("Yours to spend", signed(month.poolPaise, "short"), total = true),
        Line(
            "Spent so far", minus(month.spentPaise),
            items = month.categories.map { it.category.label to rupees(it.spentPaise) } +
                if (model.moneyBackPaise > 0) listOf("Money back" to minus(model.moneyBackPaise)) else emptyList(),
        ),
        Line("Left to spend", signed(month.roomPaise, "over"), total = true),
    )
    SheetTitle("How it is worked out")
    lines.forEach { line ->
        var open by remember(line.label) { mutableStateOf(false) }
        val touch = if (line.items.isEmpty()) Modifier else Modifier.clickable(onClickLabel = if (open) "hide items" else "show items") { open = !open }
        val style = if (line.total) Type.strong else Type.body
        Row(
            touch.fillMaxWidth().background(if (line.total) colours.panel else Color.Transparent)
                .semantics(mergeDescendants = true) { }.heightIn(min = 52.dp).padding(horizontal = SIDE, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Words(line.label, style, Modifier.weight(1f).padding(end = 12.dp))
            Words(line.amount, style, align = TextAlign.End)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(bottom = 10.dp)) {
                line.items.forEach { (name, amount) ->
                    Row(Modifier.fillMaxWidth().padding(start = SIDE + 16.dp, end = SIDE, top = 4.dp, bottom = 4.dp)) {
                        Words(name, Type.small, Modifier.weight(1f), colours.soft)
                        Words(amount, Type.small, colour = colours.soft)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDetail(category: Category, model: MoneyModel) {
    val colours = LocalColours.current
    val total = model.month.categories.find { it.category == category } ?: return
    Column(Modifier.padding(horizontal = SIDE)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(12.dp).background(category.colour, RoundedCornerShape(4.dp)))
            Words(category.label, Type.strong)
        }
        Words(rupees(total.spentPaise), Type.display, Modifier.padding(top = 4.dp, bottom = 16.dp).semantics { heading() })
    }
    var percent by remember(category) { mutableIntStateOf(model.plans[category]?.percent ?: 0) }
    val plan = model.month.planCut(category, percent)
    if (plan == null) {
        Words("You can plan a cut after 7 days of the month.", Type.body, Modifier.padding(horizontal = SIDE), colours.soft)
    } else {
        Column(Modifier.padding(horizontal = 12.dp).background(colours.panel, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 16.dp)) {
            Words(if (percent == 0) "Spend less on this?" else "Spend $percent% less", Type.strong)
            Words(
                "Rest of the month: ${rupees(plan.expectedPaise)}" + if (percent == 0) ", estimate" else " → ${rupees(plan.plannedPaise)}",
                Type.small, Modifier.padding(top = 2.dp), colours.soft,
            )
            CutSlider(percent, category.colour) { percent = it }
            Words(
                "Month ends with ${forecastText(plan.forecastPaise)}, estimate", Type.strong,
                colour = if (plan.forecastPaise < 0) colours.warning else colours.ink,
            )
            val kept = model.plans[category]?.percent ?: 0
            if (percent != kept) {
                MainButton(if (percent == 0) "Remove the plan" else "Keep this plan", Modifier.padding(top = 14.dp)) { model.keepPlan(category, percent) }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    model.paymentsIn(category).forEachIndexed { i, pay ->
        if (i > 0) Divider()
        ItemRow(pay.payee, dayName(pay.date, model.month), rupees(pay.paise))
    }
}

@Composable
private fun CutSlider(percent: Int, colour: Color, onChange: (Int) -> Unit) {
    val colours = LocalColours.current
    val haptics = LocalHapticFeedback.current
    var last by remember { mutableIntStateOf(percent) }
    fun change(to: Int) {
        if (to == last) return
        last = to
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onChange(to)
    }
    Box(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).height(48.dp)
            .semantics {
                contentDescription = "Cut"
                stateDescription = "$percent percent"
                progressBarRangeInfo = ProgressBarRangeInfo(percent.toFloat(), 0f..100f, 19)
                setProgress {
                    change((it / 5).roundToInt().coerceIn(0, 20) * 5)
                    true
                }
            }
            .pointerInput(Unit) {
                fun at(x: Float): Int {
                    val edge = 14.dp.toPx()
                    return (((x - edge) / (size.width - 2 * edge)).coerceIn(0f, 1f) * 20).roundToInt() * 5
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    change(at(down.position.x))
                    while (true) {
                        val move = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!move.pressed) break
                        change(at(move.position.x))
                        move.consume()
                    }
                }
            }
            .drawBehind {
                val y = size.height / 2
                val edge = 14.dp.toPx()
                val x = edge + (size.width - 2 * edge) * percent / 100f
                drawLine(colours.soft.copy(alpha = 0.35f), Offset(edge, y), Offset(size.width - edge, y), 8.dp.toPx(), StrokeCap.Round)
                drawLine(colour, Offset(edge, y), Offset(x, y), 8.dp.toPx(), StrokeCap.Round)
                drawCircle(colours.ink, 14.dp.toPx(), Offset(x, y))
                drawCircle(colours.ground, 5.dp.toPx(), Offset(x, y))
            },
    )
}

private const val MAX_DIGITS = 7

/** An amount, who it went to and a category. Amounts are whole rupees here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPayment(model: MoneyModel) {
    val colours = LocalColours.current
    val haptics = LocalHapticFeedback.current
    var digits by rememberSaveable { mutableStateOf("") }
    val payee = rememberTextFieldState()
    var category: Category? by rememberSaveable { mutableStateOf(null) }
    val amount = (digits.toLongOrNull() ?: 0) * 100

    SheetTitle("Add a payment")
    BasicText(
        rupees(amount),
        Modifier.fillMaxWidth().padding(horizontal = SIDE).semantics { contentDescription = spoken(rupees(amount)) },
        style = Type.hero.copy(color = if (amount == 0L) colours.soft else colours.ink, textAlign = TextAlign.Center),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(32.sp, 60.sp, 2.sp),
    )
    BasicTextField(
        payee,
        Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 12.dp).semantics { contentDescription = "Paid to" },
        textStyle = Type.body.copy(color = colours.ink),
        inputTransformation = InputTransformation.maxLengthTrim(40),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colours.ink),
        decorator = { field ->
            Box(Modifier.background(colours.panel, RoundedCornerShape(14.dp)).heightIn(min = 52.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (payee.text.isEmpty()) Words("Paid to (optional)", Type.body, colour = colours.soft)
                field()
            }
        },
    )
    FlowRow(
        Modifier.padding(horizontal = SIDE),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { Category.entries.forEach { Chip(it.label, selected = category == it) { category = it } } }

    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        for (row in listOf("123", "456", "789", " 0<")) Row {
            for (key in row) {
                val act: () -> Unit = {
                    haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                    digits = if (key == '<') digits.dropLast(1) else (digits + key).trimStart('0').take(MAX_DIGITS)
                }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .then(if (key == ' ') Modifier else Modifier.clickable(role = Role.Button, onClick = act))
                        .then(if (key == '<') Modifier.semantics { contentDescription = "Delete" } else Modifier)
                        .heightIn(min = 54.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when (key) {
                        ' ' -> Unit
                        '<' -> Icon(Glyph.DELETE)
                        else -> Words("$key", Type.title)
                    }
                }
            }
        }
    }
    val chosen = category
    val text = if (amount == 0L) "Enter an amount" else if (chosen == null) "Choose a category" else "Add ${rupees(amount)}"
    MainButton(text, Modifier.padding(horizontal = SIDE), enabled = amount > 0 && chosen != null) {
        if (chosen != null) model.pay(payee.text.toString(), chosen, amount)
    }
}

/** Made-up months, for judging the design. */
@Composable
private fun SampleControls(model: MoneyModel) {
    SheetTitle("Sample months")
    Words("This version shows made-up numbers and keeps nothing when it closes.", Type.body, Modifier.padding(horizontal = SIDE).padding(bottom = 8.dp), LocalColours.current.soft)
    SampleScenario.entries.forEach { item ->
        val current = model.scenario == item
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { model.choose(item) }
                .semantics { stateDescription = if (current) "Selected" else "Not selected" }
                .heightIn(min = 56.dp).padding(horizontal = SIDE),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Words(item.label, if (current) Type.strong else Type.body, Modifier.weight(1f))
            if (current) Icon(Glyph.CHECK)
        }
    }
}
