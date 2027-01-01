package kere.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kere.money.MonthState
import kere.money.forecastText
import kere.money.rupees
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Money left, day by day. The solid line is what happened, the dashed line is a steady pace and the
 * dots are where the month is heading. Drag across it to read any day so far.
 */
@Composable
fun RoomChart(month: MonthState, modifier: Modifier) {
    val text = month.standing.text
    val ground = month.standing.ground
    val measurer = rememberTextMeasurer()
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    // Today's point glides to its new height after a payment.
    val room by animateFloatAsState(month.roomPaise.toFloat(), tween(600, easing = FastOutSlowInEasing), label = "room")
    var picked: Int? by remember(month.today) { mutableStateOf(null) }
    val days = month.roomByDayPaise
    val small = Type.tiny.copy(color = text)
    val forecast = month.forecastPaise

    val summary = buildString {
        append("Money left by day. Started with ${rupees(month.poolPaise)}, now ${rupees(month.roomPaise)}")
        append(if (month.roomPaise < 0) " over." else " left.")
        if (forecast != null) append(" Heading for ${forecastText(forecast)} at month end, estimate.")
    }
    Canvas(
        modifier
            .semantics { contentDescription = spoken(summary) }
            .pointerInput(days.size, month.daysInMonth) {
                fun day(x: Float) = (x / size.width * month.daysInMonth).roundToInt().coerceIn(0, days.size - 1)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    picked = day(down.position.x)
                    // Sideways movement reads the chart. Up and down still scrolls the page.
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (drag != null) horizontalDrag(drag.id) {
                        picked = day(it.position.x)
                        it.consume()
                    }
                    picked = null
                }
            },
    ) {
        val labels = 24.dp.toPx()
        val head = 32.dp.toPx()
        val highest = month.poolPaise.toFloat()
        val lowest = minOf(0f, room, (forecast ?: 0).toFloat())
        val bottom = size.height - labels
        fun x(day: Float) = size.width * day / month.daysInMonth
        fun y(paise: Float) = head + (bottom - 6.dp.toPx() - head) * (highest - paise) / (highest - lowest).coerceAtLeast(1f)
        val last = days.size - 1
        fun value(day: Int) = if (day == last) room else days[day].toFloat()

        val line = Path().apply {
            moveTo(x(0f), y(value(0)))
            for (day in 1..last) lineTo(x(day.toFloat()), y(value(day)))
        }
        val area = Path().apply {
            addPath(line)
            lineTo(x(last.toFloat()), y(0f))
            lineTo(x(0f), y(0f))
            close()
        }
        drawLine(text.copy(alpha = 0.35f), Offset(0f, y(0f)), Offset(size.width, y(0f)), 1.dp.toPx())
        drawLine(
            text.copy(alpha = 0.55f), Offset(0f, y(highest)), Offset(size.width, y(0f)), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
        )
        clipRect(left = -20f, top = -20f, right = x(last.toFloat()) * drawn.value + 2, bottom = size.height) {
            drawPath(area, text.copy(alpha = 0.12f))
            drawPath(line, text, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val now = Offset(x(last.toFloat()), y(room))
        val end = ((drawn.value - 0.8f) / 0.2f).coerceIn(0f, 1f)
        if (forecast != null) {
            drawLine(
                text, now, Offset(size.width, y(forecast.toFloat())), 3.dp.toPx(), StrokeCap.Round,
                PathEffect.dashPathEffect(floatArrayOf(0.1f, 8.dp.toPx())), alpha = end,
            )
        }

        fun label(words: String, centre: Float) {
            val m = measurer.measure(words, small)
            drawText(m, topLeft = Offset((centre - m.size.width / 2).coerceIn(0f, size.width - m.size.width), size.height - m.size.height))
        }
        val monthName = month.today.short().substringAfter(' ')
        label("1 $monthName", 0f)
        if (month.today.dayOfMonth in 5..month.daysInMonth - 4) label("Today", now.x)
        label("${month.daysInMonth} $monthName", size.width)

        val at = picked
        if (at == null) {
            drawCircle(text, 7.dp.toPx() * end, now)
            drawCircle(ground, 3.dp.toPx() * end, now)
        } else {
            val spot = Offset(x(at.toFloat()), y(value(at)))
            drawLine(text, Offset(spot.x, head - 6.dp.toPx()), Offset(spot.x, bottom), 1.5.dp.toPx())
            drawCircle(text, 7.dp.toPx(), spot)
            drawCircle(ground, 3.dp.toPx(), spot)
            val left = value(at).toLong()
            val day = if (at == 0) "Start" else month.today.withDayOfMonth(at).short()
            val words = measurer.measure("$day · ${rupees(abs(left))} ${if (left < 0) "over" else "left"}", Type.tiny.copy(color = ground))
            val pad = 10.dp.toPx()
            val width = words.size.width + 2 * pad
            val start = (spot.x - width / 2).coerceIn(0f, size.width - width)
            drawRoundRect(text, Offset(start, 0f), Size(width, 28.dp.toPx()), CornerRadius(14.dp.toPx()))
            drawText(words, topLeft = Offset(start + pad, 14.dp.toPx() - words.size.height / 2))
        }
    }
}
