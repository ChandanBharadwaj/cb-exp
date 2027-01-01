package kere.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kere.money.Category
import kere.money.Festival
import kere.money.forecastText
import kere.money.rupees
import kotlin.math.roundToInt

@Composable
fun PlainText(text: String, style: TextStyle, colour: Color, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) {
    BasicText(text, modifier.semantics { contentDescription = spoken(text) }, style = style.copy(color = colour, textAlign = align))
}

/** One plain sheet of plaster that rises from the bottom. Tap outside it, or go back, to close. */
@Composable
fun SheetLayer(lake: LakeController) {
    val sheet = lake.sheet ?: return
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .background(Ground.deep.copy(alpha = 0.55f))
                .pointerInput(Unit) { detectTapGestures { lake.sheet = null } }
                .semantics { contentDescription = "Close" },
        )
        val rise = remember(sheet) { Animatable(if (lake.reducedMotion) 1f else 0f) }
        LaunchedEffect(sheet) { rise.animateTo(1f, tween(160)) }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().statusBarsPadding()
                .graphicsLayer {
                    alpha = rise.value
                    translationY = (1 - rise.value) * 8.dp.toPx()
                }
                .background(Ground.plaster)
                .pointerInput(Unit) { detectTapGestures { } }
                .semantics { paneTitle = "Details" }
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            when (sheet) {
                Sheet.Calculation -> CalculationLines(lake)
                Sheet.Today -> TodayLines(lake)
                Sheet.Sample -> SampleControls(lake)
                Sheet.Boat -> Question()
                is Sheet.Lamp -> lake.month.festivals.find { it.name == sheet.name }?.let { LampPlan(it, lake) }
                is Sheet.Float -> FloatPlan(sheet.category, lake)
            }
            Spacer(Modifier.height(12.dp))
            InkButton("Close") { lake.sheet = null }
        }
    }
}

@Composable
private fun Title(text: String) =
    PlainText(text, Type.objectNumber, Ground.ink, Modifier.padding(bottom = 12.dp).semantics { heading() })

private class Line(val label: String, val amount: String, val strong: Boolean = false, val items: List<Pair<String, String>> = emptyList())

/** The calculation, line by line. Each line opens the items behind it. */
@Composable
fun CalculationLines(lake: LakeController) {
    val month = lake.month
    fun minus(paise: Long) = "− ${rupees(paise)}"
    fun bills(paid: Boolean) = lake.bills.filter { it.paid == paid }.map { it.name to rupees(it.paise) }
    fun signed(paise: Long, over: String) = if (paise < 0) "${rupees(paise)} $over" else rupees(paise)
    val lines = listOf(
        Line("Income", rupees(month.incomePaise)),
        Line("Savings", minus(month.savingsPaise)),
        Line("Festivals", minus(month.festivalPaise), items = month.festivals.filter { it.contributionPaise > 0 }.map { it.name to rupees(it.contributionPaise) }),
        Line("Fixed, paid", minus(month.fixedPaidPaise), items = bills(paid = true)),
        Line("Fixed, still due", minus(month.fixedDuePaise), items = bills(paid = false)),
        Line("Money you control", signed(month.poolPaise, "short"), strong = true),
        Line("Spent so far", minus(month.spentPaise), items = month.categories.map { it.category.label to rupees(it.spentPaise) }),
        Line("Room left", signed(month.roomPaise, "over"), strong = true),
    )
    val age = remember { Animatable(if (lake.reducedMotion) lines.size * 60f + 160f else 0f) }
    LaunchedEffect(Unit) {
        val end = lines.size * 60f + 160f
        age.animateTo(end, tween(end.toInt(), easing = LinearEasing))
    }
    Title("How much room is left")
    lines.forEachIndexed { i, line ->
        var open by remember(line.label) { mutableStateOf(false) }
        Column(
            Modifier.graphicsLayer {
                val t = ((age.value - 60f * i) / 160f).coerceIn(0f, 1f)
                alpha = t
                translationY = (t - 1) * 8.dp.toPx()
            },
        ) {
            val touch = if (line.items.isEmpty()) Modifier else Modifier.clickable(onClickLabel = if (open) "hide items" else "show items") { open = !open }
            AmountRow(line.label, line.amount, if (line.strong) Type.strongBody else Type.body, touch.heightIn(min = 48.dp))
            if (open) line.items.forEach { (name, amount) -> AmountRow(name, amount, Type.label, Modifier.padding(start = 16.dp, bottom = 8.dp)) }
        }
    }
    month.forecastPaise?.let { PlainText("Month ends with ${forecastText(it)}, estimate.", Type.body, Ground.ink, Modifier.padding(top = 8.dp)) }
}

@Composable
private fun AmountRow(label: String, amount: String, style: TextStyle, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
        PlainText(label, style, Ground.ink, Modifier.weight(1f).padding(end = 12.dp))
        PlainText(amount, style, Ground.ink, align = TextAlign.End)
    }
}

@Composable
fun CategoryLines(lake: LakeController) {
    Spacer(Modifier.height(20.dp))
    Title("${rupees(lake.month.spentPaise)} spent of ${rupees(maxOf(0, lake.month.poolPaise))}")
    lake.month.categories.forEach { AmountRow(it.category.label, rupees(it.spentPaise), Type.body, Modifier.padding(vertical = 8.dp)) }
}

@Composable
private fun TodayLines(lake: LakeController) {
    Title("Today's payments")
    if (lake.todaysPayments.isEmpty()) PlainText("No payments today.", Type.body, Ground.ink)
    lake.todaysPayments.reversed().forEach { AmountRow(it.payee, rupees(it.paise), Type.body, Modifier.padding(vertical = 8.dp)) }
}

@Composable
private fun LampPlan(festival: Festival, lake: LakeController) {
    Title(festival.title())
    PlainText("${festival.progress()} set aside", Type.body, Ground.ink)
    val months = maxOf(1, ChronoUnit.MONTHS.between(lake.month.month, YearMonth.from(festival.date)) - 1)
    val share = (festival.toGoPaise + months * 100 - 1) / (months * 100) * 100
    val text = if (festival.toGoPaise == 0L) "The full amount is set aside." else "${rupees(festival.toGoPaise)} to go. ${rupees(share)} a month gets you there."
    PlainText(text, Type.body, Ground.ink, Modifier.padding(top = 4.dp))
}

@Composable
private fun Question() {
    Title(SampleQuestion.TEXT)
    PlainText("It counts as nothing until it is answered. Answers arrive in a later build step.", Type.body, Ground.ink)
}

/** The tap version of pulling a float: a slider from 0% to 100%. */
@Composable
private fun FloatPlan(category: Category, lake: LakeController) {
    val total = lake.month.categories.find { it.category == category } ?: return
    Title("${category.label}: ${rupees(total.spentPaise)}")
    if (lake.month.forecastPaise != null) {
        var percent by remember(category) { mutableStateOf(lake.plans[category]?.percent ?: 0) }
        DisposableEffect(category) { onDispose { lake.cancelPull() } }
        fun change(to: Int) {
            percent = to
            lake.pull(category, to)
        }
        LaunchedEffect(category) { change(percent) }
        lake.pulling?.let { plan ->
            val change = if (plan.percent == 0) ", estimate" else " → ${rupees(plan.plannedPaise)}"
            PlainText("Rest of the month: ${rupees(plan.expectedPaise)}$change", Type.body, Ground.ink)
            PlainText("Month ends with ${forecastText(plan.forecastPaise)}, estimate.", Type.body, Ground.ink)
        }
        CutSlider(percent, ::change)
        InkButton(if (percent == 0) "Keep no plan" else "Keep a $percent% cut") {
            lake.keepPull()
            lake.sheet = null
        }
    } else {
        PlainText("Planning a cut: Available after 7 days.", Type.body, Ground.ink)
    }
}

@Composable
private fun CutSlider(percent: Int, onChange: (Int) -> Unit) {
    var width by remember { mutableFloatStateOf(1f) }
    fun at(x: Float) = ((x / width).coerceIn(0f, 1f) * 20).roundToInt() * 5
    Box(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).height(48.dp)
            .semantics {
                contentDescription = "Cut"
                stateDescription = "$percent percent"
                progressBarRangeInfo = ProgressBarRangeInfo(percent.toFloat(), 0f..100f, 19)
                setProgress {
                    onChange((it / 5).roundToInt().coerceIn(0, 20) * 5)
                    true
                }
            }
            .pointerInput(Unit) {
                width = size.width.toFloat()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onChange(at(down.position.x))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (change.positionChange() != Offset.Zero) onChange(at(change.position.x))
                        change.consume()
                    }
                }
            }
            .drawBehind {
                val y = size.height / 2
                val x = size.width * percent / 100f
                drawLine(Ground.ink.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                drawLine(Ground.ink, Offset(0f, y), Offset(x, y), 4.dp.toPx())
                drawCircle(Ground.ink, 12.dp.toPx(), Offset(x.coerceIn(12.dp.toPx(), size.width - 12.dp.toPx()), y))
            },
    )
}

@Composable
private fun InkButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Ground.ink).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { PlainText(text, Type.strongBody, Ground.plaster, align = TextAlign.Center) }
}

/** Controls for judging the look and feel in build step 1. */
@Composable
private fun SampleControls(lake: LakeController) {
    Title("Sample controls")
    PlainText("This build shows made-up numbers.", Type.body, Ground.ink)
    Group("Drop a payment")
    samplePayments.forEach { pay -> ChoiceRow("${rupees(pay.rupees * 100)} · ${pay.payee}") { lake.pay(listOf(pay)) } }
    ChoiceRow("5 payments that came while away") { lake.pay(samplePaymentsWhileAway) }
    Group("Month")
    SampleScenario.entries.forEach { item -> ChoiceRow(item.label, lake.scenario == item) { lake.choose(item) } }
    Group("Light")
    val times = listOf("Now" to null, "Morning, 06:30" to 390, "Day, 12:00" to 720, "Evening, 18:30" to 1110, "Night, 22:00" to 1320)
    times.forEach { (label, minute) -> ChoiceRow(label, lake.lightMinute == minute) { lake.useLight(minute) } }
    Group("Motion")
    ChoiceRow("Play the opening again") { lake.replayOpening() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(lake.reducedMotion, role = Role.Switch) { lake.useReducedMotion(it) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        PlainText("Reduced motion", Type.body, Ground.ink, Modifier.weight(1f))
        PlainText(if (lake.reducedMotion) "On" else "Off", Type.strongBody, Ground.ink)
    }
}

@Composable
private fun Group(text: String) =
    PlainText(text, Type.strongBody, Ground.ink, Modifier.padding(top = 16.dp).semantics { heading() })

/** A row that acts at once, or one of several choices when [selected] is given. */
@Composable
private fun ChoiceRow(text: String, selected: Boolean? = null, onClick: () -> Unit) {
    val touch = if (selected == null) Modifier.clickable(role = Role.Button, onClick = onClick)
    else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    Box(
        Modifier.fillMaxWidth().then(touch).heightIn(min = 48.dp).drawBehind {
            if (selected == true) drawRoundRect(Ground.ink, Offset(-12.dp.toPx(), size.height * 0.3f), Size(4.dp.toPx(), size.height * 0.4f), CornerRadius(2.dp.toPx()))
        }.padding(vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) { PlainText(text, if (selected == true) Type.strongBody else Type.body, Ground.ink) }
}
