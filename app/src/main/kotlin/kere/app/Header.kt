package kere.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kere.money.MonthState
import kere.money.easiestToReduce
import kere.money.forecastText
import kere.money.paceText
import kere.money.roomText
import kere.money.rupees
import kere.scene.Dive
import kere.scene.lerp
import kere.scene.ramp
import kere.scene.smooth

/** The words around the main number for one state of the month. */
data class HeaderWords(val number: String, val suffix: String, val lines: List<String>)

fun headerWords(state: MonthState, shownRoomPaise: Long): HeaderWords {
    val over = shownRoomPaise < 0
    return when {
        state.poolPaise <= 0 -> HeaderWords(rupees(state.poolPaise), "short", listOf(roomText(state)))
        over -> HeaderWords(
            rupees(shownRoomPaise), "over",
            listOfNotNull("over", state.easiestToReduce()?.let { "${it.label} is the easiest to reduce." }),
        )
        state.categories.isEmpty() ->
            HeaderWords(rupees(shownRoomPaise), "left", listOf("for ${days(state)}. Payments will appear here."))
        else -> HeaderWords(
            rupees(shownRoomPaise), "left",
            listOf(
                "left for ${days(state)}",
                "${rupees(state.roomPerDayPaise!!)} a day · ${paceText(state.paceGapPaise!!)}",
            ),
        )
    }
}

private fun days(state: MonthState) = if (state.daysLeft == 1) "1 day" else "${state.daysLeft} days"

/** The share of the scene's height that is plain sky at the Surface, above the far pavilion. */
private const val SKY_SHARE = 0.285f

private val SIDE = 20.dp
private val TOP_BAR = 48.dp

/**
 * The main number. During a dive it shrinks and moves to the top edge, and it changes colour where
 * the water line passes over it.
 */
@Composable
fun MovingHeader(lake: LakeController, sceneHeight: Dp, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val words by remember(lake) { derivedStateOf { headerWords(lake.month, lake.shownRoomPaise) } }
    val numberTop = statusTop + 20.dp

    Box(modifier) {
        // Drawn rather than placed, so that it can change colour at the water line.
        Canvas(Modifier.fillMaxSize()) {
            val linesHeight = words.lines.sumOf {
                measurer.measure(it, Type.body, constraints = Constraints(maxWidth = (size.width - 2 * SIDE.toPx()).toInt())).size.height
            } + 10.dp.toPx()
            val room = sceneHeight.toPx() * SKY_SHARE - numberTop.toPx() - linesHeight
            val big = fitNumber(measurer, words.number, Type.mainNumber(lake.frame.level), size.width - 2 * SIDE.toPx(), room)
            val suffix = measurer.measure(words.suffix, Type.movedNumber)
            val t = smooth(lake.dive)
            val smallScale = Type.movedNumber.fontSize.toPx() / big.layoutInput.style.fontSize.toPx()
            val scale = lerp(1f, smallScale, t)
            val gap = 6.dp.toPx()
            val movedWidth = big.size.width * smallScale + gap + suffix.size.width
            val left = lerp((size.width - big.size.width) / 2f, (size.width - movedWidth) / 2f, t)
            val baselineMoved = statusTop.toPx() + TOP_BAR.toPx() / 2 + suffix.size.height * 0.28f
            val top = lerp(numberTop.toPx(), baselineMoved - big.firstBaseline * smallScale, t)
            val waterline = waterlineY(lake, size.height)
            fun draw(colour: Color) {
                withTransform({
                    translate(left, top)
                    scale(scale, scale, Offset.Zero)
                }) { drawText(big, colour) }
                val suffixAlpha = ramp(lake.dive, 0.8f, 1f)
                if (suffixAlpha > 0f) {
                    drawText(
                        suffix, colour,
                        topLeft = Offset(left + big.size.width * scale + gap, baselineMoved - suffix.firstBaseline),
                        alpha = suffixAlpha,
                    )
                }
            }
            clipRect(bottom = waterline) { draw(Ground.ink) }
            clipRect(top = waterline) { draw(Ground.plaster) }
        }

        SurfaceLines(lake, words, sceneHeight, numberTop, measurer)
        ShallowsHeading(lake, Modifier.padding(top = statusTop + TOP_BAR).fillMaxWidth())
        NumberTouch(lake, words, numberTop)
        SampleButton(lake, Modifier.align(Alignment.TopEnd).statusBarsPadding())
    }
}

private fun waterlineY(lake: LakeController, height: Float): Float =
    if (lake.reducedMotion) (if (lake.dive < 0.5f) height else 0f) else height * (1 - Dive.waterline(lake.dive))

/** The largest size that fits, going down in 4 sp steps. The number is never cut off. */
private fun fitNumber(measurer: TextMeasurer, text: String, style: TextStyle, width: Float, height: Float): TextLayoutResult {
    var size = Type.MAIN_SIZE
    while (true) {
        val result = measurer.measure(text, style.copy(fontSize = size.sp), softWrap = false, maxLines = 1)
        val fits = result.size.width <= width && result.size.height <= height
        if (fits || size <= 24) return result
        size -= 4
    }
}

@Composable
private fun SurfaceLines(lake: LakeController, words: HeaderWords, sceneHeight: Dp, numberTop: Dp, measurer: TextMeasurer) {
    // Bottom-aligned to the sky's edge, so the lines sit under the number at any size.
    Box(Modifier.fillMaxWidth().padding(horizontal = SIDE)) {
        Layout(
            content = {
                words.lines.forEachIndexed { i, line ->
                    BasicText(
                        line,
                        style = (if (i == 0 && line != "over") Type.body else Type.strongBody).copy(color = Ground.ink, textAlign = TextAlign.Center),
                        modifier = Modifier
                            .graphicsLayer {
                                val opening = if (i == 0) 1f else lake.secondLine
                                alpha = opening * Dive.surfaceLabels(lake.dive)
                                translationY = (1 - opening) * 8.dp.toPx()
                            }
                            .semantics { if (lake.layer != Layer.SURFACE) hideFromAccessibility() else traversalIndex = 1f + i },
                    )
                }
            },
        ) { measurables, constraints ->
            val lines = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
            val linesHeight = lines.sumOf { it.height } + 10.dp.toPx()
            val room = sceneHeight.toPx() * SKY_SHARE - numberTop.toPx() - linesHeight
            val number = fitNumber(measurer, words.number, Type.mainNumber(lake.month.waterLevel.toFloat()), constraints.maxWidth.toFloat(), room)
            var y = numberTop.toPx() + number.size.height
            layout(constraints.maxWidth, (y + linesHeight).toInt()) {
                lines.forEach {
                    it.place((constraints.maxWidth - it.width) / 2, y.toInt())
                    y += it.height + 4.dp.toPx()
                }
            }
        }
    }
}

/** "₹26,300 spent of ₹43,000", or the live effect of the plan being pulled. */
@Composable
private fun ShallowsHeading(lake: LakeController, modifier: Modifier) {
    Box(
        modifier
            .graphicsLayer { alpha = Dive.shallowsLabels(lake.dive) }
            .padding(horizontal = SIDE)
            .semantics { if (lake.layer != Layer.SHALLOWS) hideFromAccessibility() else traversalIndex = 1f },
        contentAlignment = Alignment.TopCenter,
    ) {
        // Narrow enough to sit between the cords.
        Box(Modifier.fillMaxWidth(0.5f), contentAlignment = Alignment.TopCenter) {
            ShallowsWords(lake, Alignment.CenterHorizontally, TextAlign.Center)
        }
    }
}

@Composable
private fun ShallowsWords(lake: LakeController, alignment: Alignment.Horizontal, align: TextAlign) {
    val plan = lake.pulling
    Column(horizontalAlignment = alignment) {
        if (plan != null) {
            PlainText("${plan.category.label}: ${rupees(plan.expectedPaise)} → ${rupees(plan.plannedPaise)}", Type.objectNumber, Ground.plaster, align = align)
            PlainText("Month ends with ${forecastText(plan.forecastPaise)}, estimate.", Type.body, Ground.plaster, align = align)
        } else {
            PlainText(rupees(lake.month.spentPaise), Type.layerNumber, Ground.plaster, align = align)
            PlainText("spent of ${rupees(maxOf(0, lake.month.poolPaise))}", Type.body, Ground.plaster, align = align)
        }
    }
}

/** An unseen touch area and spoken label over the drawn number. */
@Composable
private fun NumberTouch(lake: LakeController, words: HeaderWords, numberTop: Dp) {
    val onSurface = lake.layer == Layer.SURFACE
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .padding(top = if (onSurface) numberTop else numberTop - 20.dp, start = 56.dp, end = 56.dp)
                .fillMaxWidth()
                .heightIn(min = if (onSurface) 80.dp else TOP_BAR)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = if (onSurface) "see the calculation" else "go to the Surface",
                    role = Role.Button,
                ) {
                    lake.finishAnimations()
                    if (onSurface) lake.sheet = Sheet.Calculation else lake.rise()
                }
                .semantics {
                    heading()
                    traversalIndex = 0f
                    contentDescription = spoken("${words.number} ${words.suffix}")
                },
        )
    }
}

@Composable
fun SampleButton(lake: LakeController, modifier: Modifier) {
    Box(
        modifier
            .size(48.dp)
            .clickable(onClickLabel = "open", role = Role.Button) {
                lake.finishAnimations()
                lake.sheet = Sheet.Sample
            }
            .semantics {
                contentDescription = "Sample controls"
                traversalIndex = 50f
            }
            .drawBehind {
                // The waterline passes this corner at about 38% of the dive.
                val colour = if (waterlineY(lake, 1f) < 0.08f) Ground.plaster else Ground.ink
                for (i in 0..1) {
                    val y = size.height * (0.43f + 0.14f * i)
                    val knob = size.width * (if (i == 0) 0.58f else 0.42f)
                    drawLine(colour, Offset(size.width * 0.32f, y), Offset(size.width * 0.68f, y), 1.5.dp.toPx(), StrokeCap.Round)
                    drawCircle(colour, 3.dp.toPx(), Offset(knob, y))
                }
            },
    )
}

/** Header for large text: plain words on a plain ground, with nothing drawn over the scene. */
@Composable
fun StaticHeader(lake: LakeController) {
    val onSurface = lake.layer == Layer.SURFACE
    val ground = if (onSurface) Ground.sand else Ground.shallow
    val text = if (onSurface) Ground.ink else Ground.plaster
    val words = headerWords(lake.month, lake.shownRoomPaise)
    val measurer = rememberTextMeasurer()
    Row(Modifier.fillMaxWidth().background(ground).statusBarsPadding().padding(start = SIDE, top = 8.dp, bottom = 16.dp)) {
        Column(
            Modifier.weight(1f).clickable(onClickLabel = if (onSurface) "see the calculation" else "go to the Surface") {
                lake.finishAnimations()
                if (onSurface) lake.sheet = Sheet.Calculation else lake.rise()
            },
        ) {
            if (onSurface) {
                FittedNumber(words.number, Type.mainNumber(lake.month.waterLevel.toFloat()).copy(color = text), measurer)
                words.lines.forEach { PlainText(it, Type.body, text) }
            } else {
                PlainText("${words.number} ${words.suffix}", Type.movedNumber, text)
                ShallowsWords(lake, Alignment.Start, TextAlign.Start)
            }
        }
        SampleButton(lake, Modifier)
    }
}

@Composable
private fun FittedNumber(text: String, style: TextStyle, measurer: TextMeasurer) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fitted = fitNumber(measurer, text, style, constraints.maxWidth.toFloat(), Float.MAX_VALUE)
        BasicText(
            text,
            Modifier.semantics {
                heading()
                contentDescription = spoken(text)
            },
            style = fitted.layoutInput.style,
            softWrap = false,
        )
    }
}

/** Screen readers say "rupees" after the number instead of the symbol. */
fun spoken(text: String): String =
    Regex("₹([0-9,]+)").replace(text) { "${it.groupValues[1]} rupees" }.replace("→", "to").replace(" · ", ", ")
