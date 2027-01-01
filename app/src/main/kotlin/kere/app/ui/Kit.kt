package kere.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kere.money.grouped
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.max

/** True inside the dark panels, so the same parts pick colours that can be read there. */
val LocalDark = compositionLocalOf { false }

/** True when the owner or the phone asked for less movement. Springs and drops become plain changes. */
val LocalCalm = compositionLocalOf { false }

@Composable fun onGround(): Color = if (LocalDark.current) Color.White else Ink.ink
@Composable fun softOnGround(): Color = if (LocalDark.current) Ink.softOnInk else Ink.soft
@Composable fun wellOnGround(): Color = if (LocalDark.current) Ink.wellOnInk else Ink.well
@Composable fun goOnGround(): Color = if (LocalDark.current) Ink.goOnInk else Ink.go
@Composable fun warnOnGround(): Color = if (LocalDark.current) Ink.warnOnInk else Ink.warn

/** Slightly uneven corners, so buttons look poured rather than stamped. */
val Poured: Shape = RoundedCornerShape(30.dp, 26.dp, 25.dp, 31.dp)
val PouredSmall: Shape = RoundedCornerShape(22.dp, 24.dp, 25.dp, 21.dp)
val Soft: Shape = RoundedCornerShape(22.dp)

/** A spring for things that land, or a plain snap when movement is reduced. */
@Composable fun <T> landing(): androidx.compose.animation.core.AnimationSpec<T> =
    if (LocalCalm.current) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)

@Composable
fun T(text: String, style: TextStyle = Type.body, modifier: Modifier = Modifier, color: Color? = null, maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null) {
    val ground = onGround()
    val soft = softOnGround()
    // A style written for the light ground keeps its meaning on the dark one.
    val c = color ?: when (style.color) { Ink.soft -> soft; Ink.go -> goOnGround(); Ink.warn -> warnOnGround(); Color.White -> Color.White; else -> ground }
    BasicText(text, modifier, style.copy(color = c, textAlign = align ?: TextAlign.Unspecified), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable fun H2(text: String, modifier: Modifier = Modifier, top: Dp = 28.dp) = T(text, Type.h2, modifier.padding(top = top, bottom = 3.dp).semantics { heading() })
@Composable fun Hint(text: String, modifier: Modifier = Modifier) = T(text, Type.hint, modifier)
@Composable fun Lead(text: String, modifier: Modifier = Modifier) = T(text, Type.lead, modifier.padding(top = 8.dp, bottom = 12.dp))
@Composable fun Label(text: String, modifier: Modifier = Modifier) = T(text, Type.label, modifier.padding(top = 18.dp, bottom = 2.dp))
@Composable fun Gap(height: Dp = 12.dp) = Spacer(Modifier.height(height))

/**
 * What every press in Kere shows: ink that blooms from under the finger and soaks away.
 * It is drawn over the thing pressed, and kept inside [shape].
 */
private class InkWash(private val color: Color, private val shape: Shape, private val calm: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = WashNode(interactionSource, color, shape, calm)
    override fun equals(other: Any?) = other is InkWash && other.color == color && other.shape == shape && other.calm == calm
    override fun hashCode() = 31 * (31 * color.hashCode() + shape.hashCode()) + calm.hashCode()
}

private class WashNode(private val source: InteractionSource, private val color: Color, private val shape: Shape, private val calm: Boolean) : Modifier.Node(), DrawModifierNode {
    private val spread = Animatable(0f)
    private val strength = Animatable(0f)
    private var at = Offset.Unspecified

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { what ->
                when (what) {
                    is PressInteraction.Press -> {
                        at = what.pressPosition
                        strength.snapTo(1f)
                        // With less movement the ink is simply there, and then not.
                        spread.snapTo(if (calm) 1f else 0f)
                        if (!calm) launch { spread.animateTo(1f, tween(460, easing = FastOutSlowInEasing)) }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> launch { strength.animateTo(0f, tween(if (calm) 0 else 380)) }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val now = strength.value
        if (now <= 0f || !at.isSpecified || size.minDimension <= 0f) return
        val reach = hypot(max(at.x, size.width - at.x), max(at.y, size.height - at.y))
        val radius = (reach * (0.2f + 0.8f * spread.value)).coerceAtLeast(1f)
        val ink = color.copy(alpha = color.alpha * now)
        clipPath(Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@draw)) }) {
            drawCircle(Brush.radialGradient(0f to ink, 0.7f to ink.copy(alpha = ink.alpha * 0.8f), 1f to Color.Transparent, center = at, radius = radius), radius, at)
        }
    }
}

/** The ink a press leaves on this ground when nothing else is said. */
@Composable private fun washOnGround(): Color = if (LocalDark.current) Color.White.copy(alpha = 0.15f) else Ink.ink.copy(alpha = 0.075f)

/** Shows the ink bloom for presses that [source] reports. For a button whose coloured part is smaller than its touch target. */
@Composable
fun Modifier.inkWash(source: InteractionSource, shape: Shape, color: Color = washOnGround()): Modifier {
    val calm = LocalCalm.current
    return indication(source, remember(color, shape, calm) { InkWash(color, shape, calm) })
}

/**
 * Makes anything a button: it dips under the finger, ink blooms from the touch, and it springs back.
 * Targets are at least 48 dp. [squash] is for the large buttons, which spread a little as they are pushed down,
 * the way something soft does. [wash] is the colour of the ink; transparent leaves it out.
 */
@Composable
fun Modifier.press(
    label: String? = null, enabled: Boolean = true, role: Role = Role.Button, shape: Shape = CircleShape, wash: Color = Color.Unspecified,
    squash: Boolean = false, source: MutableInteractionSource? = null, onClick: () -> Unit,
): Modifier {
    val presses = source ?: remember { MutableInteractionSource() }
    val pressed by presses.collectIsPressedAsState()
    val calm = LocalCalm.current
    val dip by animateFloatAsState(if (pressed && !calm) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "press")
    val ink = if (wash == Color.Unspecified) washOnGround() else wash
    val bloom = remember(ink, shape, calm) { if (ink.alpha == 0f) null else InkWash(ink, shape, calm) }
    return this.graphicsLayer {
        if (squash) { scaleX = 1f + 0.012f * dip; scaleY = 1f - 0.07f * dip } else { scaleX = 1f - 0.045f * dip; scaleY = scaleX }
        alpha = if (enabled) 1f else 0.45f
        // A button drawn as ink can reach a little past its own edges. Fading it must not cut that off.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
        .clickable(presses, bloom, enabled, null, role, onClick)
        // A button that is only a drawing is read out by its label.
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

/** Buttons that take the owner onward carry an arrow. */
private fun goesOn(text: String) = text.startsWith("Continue") || text.startsWith("Go to") || text.startsWith("Set up") || text == "Next"

/**
 * How Kere's buttons are made. None is a stock shape: each is drawn as ink.
 * POUR: ink poured by hand, its edge a little uneven, with a drop that is squeezed out when it is pressed.
 * BLOT: ink pressed onto paper, with a rough edge and two flecks beside it that jump when it is pressed.
 * SWELL: a bar of ink with the same swell as the bar at the bottom of the screen, which sinks when pressed.
 */
enum class ButtonLook { POUR, BLOT, SWELL }

val LocalButtonLook = compositionLocalOf { ButtonLook.POUR }

/** Walks once round a rounded bar, handing each point and the way out from the ink at that point. */
private inline fun walkRound(w: Float, h: Float, r: Float, steps: Int, visit: (x: Float, y: Float, nx: Float, ny: Float, part: Float, top: Boolean) -> Unit) {
    val across = (w - 2 * r).coerceAtLeast(0f)
    val down = (h - 2 * r).coerceAtLeast(0f)
    val bend = (PI / 2 * r).toFloat()
    val whole = 2 * across + 2 * down + 4 * bend
    for (i in 0 until steps) {
        val part = i / steps.toFloat()
        var s = whole * part
        if (s < across) { visit(r + s, 0f, 0f, -1f, part, true); continue }
        s -= across
        if (s < bend) { val a = s / r; visit(w - r + sin(a) * r, r - cos(a) * r, sin(a), -cos(a), part, false); continue }
        s -= bend
        if (s < down) { visit(w, r + s, 1f, 0f, part, false); continue }
        s -= down
        if (s < bend) { val a = s / r; visit(w - r + cos(a) * r, h - r + sin(a) * r, cos(a), sin(a), part, false); continue }
        s -= bend
        if (s < across) { visit(w - r - s, h, 0f, 1f, part, false); continue }
        s -= across
        if (s < bend) { val a = s / r; visit(r - sin(a) * r, h - r + cos(a) * r, -sin(a), cos(a), part, false); continue }
        s -= bend
        if (s < down) { visit(0f, h - r - s, -1f, 0f, part, false); continue }
        s -= down
        val a = s / r
        visit(r - cos(a) * r, r - sin(a) * r, -cos(a), -sin(a), part, false)
    }
}

/**
 * The outline of a button, as ink. [dp] is the size of one dp in pixels and [press] runs from 0 to 1 as the
 * button is held down: the edge of the ink moves with it, the way the surface of a liquid does.
 */
private fun inkBody(size: Size, look: ButtonLook, dp: Float, press: Float, small: Boolean = false): Path {
    val w = size.width
    val h = size.height
    val path = Path()
    val turn = (2 * PI).toFloat()
    val radius = if (look == ButtonLook.SWELL) minOf(h / 2, (if (small) 13f else 19f) * dp) else h / 2
    val reach = (if (small) 0.55f else 1f) * dp
    var first = true
    walkRound(w, h, radius, if (small) 90 else 150) { x, y, nx, ny, part, top ->
        val out = when (look) {
            // Slow, shallow waves: a line no hand pours quite straight.
            ButtonLook.POUR -> reach * (1.5f * sin(turn * 2 * part + 0.9f + press * 2.4f) + 0.9f * sin(turn * 3 * part + 2.3f - press * 3.3f))
            // Shorter, rougher waves: ink that crept along the grain of the paper.
            ButtonLook.BLOT -> reach * (1.9f * sin(turn * 3 * part + 0.4f + press * 2.8f) + 1.5f * sin(turn * 7 * part + 1.9f - press * 4.1f) + 0.8f * sin(turn * 13 * part + 4.2f + press * 5.5f))
            // Flat all round, and a swell in the middle of the top edge.
            ButtonLook.SWELL -> if (top && !small) { val from = (x - w / 2) / (44f * dp); 7.5f * dp * (1f - press) * exp(-from * from) } else 0f
        }
        val px = x + nx * out
        val py = y + ny * out
        if (first) { path.moveTo(px, py); first = false } else path.lineTo(px, py)
    }
    path.close()
    return path
}

/** The same outline, at rest, as a shape: the bloom of a press is kept inside it. */
private data class InkShape(val look: ButtonLook, val small: Boolean = false) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(inkBody(size, look, density.density, 0f, small))
}

/** The arrow on a button that moves on. */
private fun DrawScope.arrow(color: Color, centre: Offset, half: Float, width: Float) {
    drawLine(color, Offset(centre.x - half, centre.y), Offset(centre.x + half, centre.y), width, StrokeCap.Round)
    drawLine(color, Offset(centre.x + half * 0.2f, centre.y - half * 0.8f), Offset(centre.x + half, centre.y), width, StrokeCap.Round)
    drawLine(color, Offset(centre.x + half * 0.2f, centre.y + half * 0.8f), Offset(centre.x + half, centre.y), width, StrokeCap.Round)
}

/**
 * The one main action of a screen, drawn as ink and not as a stock shape. Pressed, it gives like something wet:
 * the edge moves, ink blooms from the finger, and on a button that moves on, the drop at its end is squeezed out.
 */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false, arrow: Boolean = !danger && goesOn(text), onClick: () -> Unit) {
    val look = LocalButtonLook.current
    val dark = LocalDark.current
    val calm = LocalCalm.current
    val presses = remember { MutableInteractionSource() }
    val pressed by presses.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed && !calm) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium), label = "sink")
    val ground = when { danger -> Ink.warn; dark -> Color.White; else -> Ink.ink }
    val onIt = if (dark && !danger) Ink.ink else Color.White
    val shape = remember(look) { InkShape(look) }
    Box(
        modifier.fillMaxWidth()
            .press(enabled = enabled, shape = shape, wash = onIt.copy(alpha = if (onIt == Color.White) 0.16f else 0.1f), squash = true, source = presses, onClick = onClick)
            .heightIn(min = 58.dp)
            .drawBehind {
                val dp = density
                drawPath(inkBody(size, look, dp, sink), ground)
                if (look == ButtonLook.BLOT) {
                    // Two flecks that landed beside the blot. They jump away as it is pressed.
                    drawCircle(ground, 3.1f * dp, Offset(size.width + (5f + 6f * sink) * dp, size.height * 0.27f - 3f * sink * dp))
                    drawCircle(ground, 1.8f * dp, Offset(size.width + (1.5f + 9f * sink) * dp, size.height * 0.82f + 2f * sink * dp))
                    drawCircle(ground, 2.2f * dp, Offset(-(3.5f + 5f * sink) * dp, size.height * 0.7f))
                }
                if (arrow) {
                    val y = size.height / 2
                    if (look == ButtonLook.POUR) {
                        // A drop of the ink Kere uses for "go". Pressing squeezes it out past the end of the button.
                        val r = 19f * dp
                        val x = size.width - 10f * dp - r + sink * 10f * dp
                        drawOval(Ink.go, Offset(x - r * (1f + 0.2f * sink), y - r * (1f - 0.07f * sink)), Size(2 * r * (1f + 0.2f * sink), 2 * r * (1f - 0.07f * sink)))
                        arrow(Color.White, Offset(x + sink * 2f * dp, y), 7.5f * dp, 2.4f * dp)
                    } else arrow(onIt, Offset(size.width - 30f * dp + sink * 6f * dp, y), 8f * dp, 2.5f * dp)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, Modifier.padding(horizontal = if (arrow) 58.dp else 22.dp, vertical = 8.dp), style = Type.button.copy(color = onIt, textAlign = TextAlign.Center))
    }
}

/** The small dark button at the end of a row, such as "Mark paid". It is made of the same ink as the large one. */
@Composable
fun SideButton(text: String, label: String = text, onClick: () -> Unit) {
    val look = LocalButtonLook.current
    val dark = LocalDark.current
    val calm = LocalCalm.current
    val presses = remember { MutableInteractionSource() }
    val pressed by presses.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed && !calm) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium), label = "sink")
    val ground = if (dark) Color.White else Ink.ink
    val shape = remember(look) { InkShape(look, small = true) }
    Box(Modifier.press(label, wash = Color.Transparent, source = presses, onClick = onClick).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        BasicText(
            text,
            Modifier.inkWash(presses, shape, if (dark) Ink.ink.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.2f))
                .drawBehind { drawPath(inkBody(size, look, density, sink, small = true), ground) }
                .padding(horizontal = 15.dp, vertical = 10.dp),
            Type.label.copy(color = if (dark) Ink.ink else Color.White), maxLines = 1,
        )
    }
}

@Composable
fun LinkButton(text: String, modifier: Modifier = Modifier, bad: Boolean = false, onClick: () -> Unit) {
    Box(modifier.press(onClick = onClick).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        T(text, Type.link, color = if (bad) warnOnGround() else goOnGround())
    }
}

/**
 * The second choice under a main button, such as "Skip". It is the same ink, used more lightly:
 * an outline drawn with a pen for POUR, and a pale wash for the others.
 */
@Composable
fun QuietButton(text: String, onClick: () -> Unit) {
    val look = LocalButtonLook.current
    val calm = LocalCalm.current
    val presses = remember { MutableInteractionSource() }
    val pressed by presses.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed && !calm) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium), label = "sink")
    val line = onGround()
    val pale = wellOnGround()
    val shape = remember(look) { InkShape(look) }
    Box(
        Modifier.fillMaxWidth().press(shape = shape, squash = true, source = presses, onClick = onClick).heightIn(min = 52.dp)
            .drawBehind {
                val body = inkBody(size, if (look == ButtonLook.SWELL) ButtonLook.SWELL else look, density, sink, small = look == ButtonLook.SWELL)
                if (look == ButtonLook.POUR) drawPath(body, line, style = Stroke(2.1f * density, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                else drawPath(body, pale)
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, Type.link, color = line, align = TextAlign.Center) }
}

/** An ink blot in a category's colour. [scale] lets a list show size by amount. */
@Composable
fun Blot(color: Color, size: Dp = 38.dp, scale: Float = 0.62f, turn: Float = 0f) {
    val s by animateFloatAsState(scale, landing(), label = "blot")
    Canvas(Modifier.size(size)) { blot(color, s, turn) }
}

fun DrawScope.blot(color: Color, scale: Float = 1f, turn: Float = 0f, centre: Offset = center, radius: Float = size.minDimension / 2) {
    val u = radius / 16f
    val p = Path().apply {
        moveTo(1f, -15f); cubicTo(9f, -15f, 16f, -8f, 15f, 1f); cubicTo(14f, 9f, 9f, 14f, 1f, 15f)
        cubicTo(-7f, 16f, -15f, 10f, -15f, 1f); cubicTo(-15f, -6f, -9f, -14f, 1f, -15f); close()
    }
    rotate(turn, centre) { scale(scale * u, scale * u, centre) { translate(centre.x, centre.y) { drawPath(p, color) } } }
}

private inline fun DrawScope.translate(x: Float, y: Float, block: DrawScope.() -> Unit) { drawContext.transform.translate(x, y); block(); drawContext.transform.translate(-x, -y) }

/** One line of a list: a name, a smaller line under it, and an amount at the right edge. */
@Composable
fun ItemRow(
    title: String, sub: String = "", amount: String = "", modifier: Modifier = Modifier, dot: Color? = null, dotScale: Float = 0.62f,
    icon: (@Composable () -> Unit)? = null, more: Boolean = false, onClick: (() -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val say = listOf(title, sub, amount).filter { it.isNotEmpty() }.joinToString(", ")
    val base = modifier.fillMaxWidth().heightIn(min = 58.dp)
    Row((if (onClick != null) base.press(say, onClick = onClick) else base).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (dot != null) Blot(dot, scale = dotScale, turn = title.length * 41f)
        icon?.invoke()
        Column(Modifier.weight(1f)) {
            T(title, Type.rowName, maxLines = 2)
            if (sub.isNotEmpty()) T(sub, Type.hint)
        }
        if (amount.isNotEmpty()) T(amount, Type.amount, maxLines = 1)
        trailing?.invoke(this)
        if (more) Chevron()
    }
}

@Composable
fun Chevron(color: Color = Color(0xFF7B808D)) = Canvas(Modifier.size(20.dp)) {
    val w = 2.4.dp.toPx()
    drawLine(color, Offset(size.width * .38f, size.height * .22f), Offset(size.width * .68f, size.height * .5f), w, StrokeCap.Round)
    drawLine(color, Offset(size.width * .68f, size.height * .5f), Offset(size.width * .38f, size.height * .78f), w, StrokeCap.Round)
}

/** A name on the left and a figure on the right, as in "Income ... ₹1,20,000". */
@Composable
fun KeyValue(key: String, value: String, strong: Boolean = false, total: Boolean = false, onClick: (() -> Unit)? = null) {
    val line = onGround()
    var m = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
    if (total) m = m.padding(top = 8.dp).drawBehind { drawLine(line, Offset.Zero, Offset(size.width, 0f), 2.dp.toPx()) }
    if (onClick != null) m = m.press(onClick = onClick)
    Row(m.padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        T(key, if (total) Type.rowName else Type.body, Modifier.weight(1f))
        T(value, if (strong || total) Type.amount else Type.label)
    }
}

/** Rounded choices where one is picked, such as categories or "Bank, Card, Wallet". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <V> Pills(options: List<Pair<V, String>>, picked: V?, modifier: Modifier = Modifier, scroll: Boolean = false, dots: ((V) -> Color?)? = null, onPick: (V) -> Unit) {
    val content: @Composable () -> Unit = {
        for ((value, text) in options) {
            val on = value == picked
            val dark = LocalDark.current
            val ground = when { on && dark -> Color.White; on -> Ink.ink; else -> wellOnGround() }
            Row(
                Modifier.press(onClick = { onPick(value) }).semantics { selected = on }.heightIn(min = 48.dp).padding(vertical = 2.dp)
                    .background(ground, PouredSmall).padding(start = if (dots?.invoke(value) != null) 7.dp else 16.dp, end = 16.dp).heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                dots?.invoke(value)?.let { Blot(it, 30.dp, 0.55f, text.length * 41f) }
                BasicText(text, style = Type.label.copy(color = when { on && dark -> Ink.ink; on -> Color.White; dark -> Color.White; else -> Ink.ink }), maxLines = 1)
            }
        }
    }
    if (scroll) Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    else FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
}

/** Two choices side by side where one is always picked, such as "By type, By place". */
@Composable
fun <V> Pair2(options: List<Pair<V, String>>, picked: V, onPick: (V) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).background(wellOnGround(), RoundedCornerShape(26.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((value, text) in options) {
            val on = value == picked
            Box(
                Modifier.weight(1f).press(onClick = { onPick(value) }).semantics { selected = on }.heightIn(min = 48.dp).background(if (on) onGround() else Color.Transparent, RoundedCornerShape(23.dp)),
                contentAlignment = Alignment.Center,
            ) { BasicText(text, style = Type.label.copy(color = if (!on) onGround() else if (LocalDark.current) Ink.ink else Color.White)) }
        }
    }
}

/** A switch with its words. The whole line is the target. */
@Composable
fun Toggle(text: String, on: Boolean, sub: String = "", onChange: (Boolean) -> Unit) {
    val knob by animateDpAsState(if (on) 26.dp else 4.dp, landing(), label = "knob")
    val offColour = if (LocalDark.current) Color(0x47FFFFFF) else Ink.off
    Row(
        Modifier.fillMaxWidth().press(role = Role.Switch, onClick = { onChange(!on) }).semantics(mergeDescendants = true) { stateDescription = if (on) "On" else "Off" }.heightIn(min = 54.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            T(text, Type.label)
            if (sub.isNotEmpty()) T(sub, Type.hint)
        }
        Box(Modifier.size(54.dp, 32.dp).background(if (on) Ink.green else offColour, CircleShape)) {
            Box(Modifier.offset(x = knob, y = 4.dp).size(24.dp).background(Color.White, CircleShape))
        }
    }
}

/** A rupee amount typed with the number keys. [value] holds digits only. */
@Composable
fun MoneyField(value: String, label: String, modifier: Modifier = Modifier, small: Boolean = false, onChange: (String) -> Unit) {
    val style = if (small) Type.money.copy(fontSize = 24.sp, lineHeight = 28.sp) else Type.money
    val line = onGround()
    var focused by remember { mutableStateOf(false) }
    val edge = if (focused) goOnGround() else line
    Row(modifier.fillMaxWidth().drawBehind { drawLine(edge, Offset(0f, size.height), Offset(size.width, size.height), 3.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
        T("₹", style, Modifier.alignByBaseline())
        val shown = value.toLongOrNull()?.let(::grouped) ?: ""
        BasicTextField(
            // The caret always sits at the end, so the commas that appear while typing never move it.
            value = TextFieldValue(shown, TextRange(shown.length)),
            onValueChange = { typed -> onChange(typed.text.filter(Char::isDigit).trimStart('0').take(8)) },
            modifier = Modifier.weight(1f).alignByBaseline().heightIn(min = if (small) 48.dp else 54.dp).padding(start = 3.dp).semantics { contentDescription = label }
                .onFocusChanged { focused = it.isFocused },
            textStyle = style.copy(color = line), singleLine = true, cursorBrush = SolidColor(goOnGround()),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (value.isEmpty()) T("0", style, color = Color(0xFF8D919C)); inner() } },
        )
    }
}

/** One line of text, such as a name or a search. */
@Composable
fun TextInput(value: String, placeholder: String, modifier: Modifier = Modifier, label: String = placeholder, search: Boolean = false, onChange: (String) -> Unit) {
    val ink = onGround()
    BasicTextField(
        value = value, onValueChange = { onChange(it.take(60)) },
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp).background(wellOnGround(), Poured).padding(horizontal = 18.dp).semantics { contentDescription = label },
        textStyle = Type.body.copy(fontSize = 18.sp, color = ink), singleLine = true, cursorBrush = SolidColor(goOnGround()),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = if (search) ImeAction.Search else ImeAction.Done),
        decorationBox = { inner -> Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) { if (value.isEmpty()) T(placeholder, Type.body.copy(fontSize = 18.sp), color = softOnGround()); inner() } },
    )
}

/** The liquid slider: ink fills the track up to the thumb, which swells while it is held. */
@Composable
fun FlowSlider(value: Float, max: Float, step: Float, label: String, modifier: Modifier = Modifier, valueText: String = "", onChange: (Float) -> Unit) {
    val ink = onGround()
    val track = if (LocalDark.current) Color(0x3DFFFFFF) else Color(0xFFDCDFE6)
    var held by remember { mutableStateOf(false) }
    val swell by animateFloatAsState(if (held) 1.35f else 1f, landing(), label = "thumb")
    val shown by animateFloatAsState(if (max > 0) (value / max).coerceIn(0f, 1f) else 0f, if (held) androidx.compose.animation.core.snap() else landing(), label = "fill")
    val change by rememberUpdatedState(onChange)
    fun at(x: Float, width: Float): Float {
        val raw = (x / width).coerceIn(0f, 1f) * max
        return (Math.round(raw / step) * step).coerceIn(0f, max)
    }
    Canvas(
        modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = label
                if (valueText.isNotEmpty()) stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..max.coerceAtLeast(0.0001f))
                setProgress { v -> change((Math.round(v / step) * step).coerceIn(0f, max)); true }
            }
            .pointerInput(max, step) { detectTapGestures(onPress = { held = true; change(at(it.x, size.width.toFloat())); tryAwaitRelease(); held = false }) }
            .pointerInput(max, step) {
                detectHorizontalDragGestures(onDragStart = { held = true }, onDragEnd = { held = false }, onDragCancel = { held = false }) { c, _ -> change(at(c.position.x, size.width.toFloat())) }
            },
    ) {
        val y = size.height / 2
        val r = 13.dp.toPx()
        val x = r + (size.width - 2 * r) * shown
        drawLine(track, Offset(r, y), Offset(size.width - r, y), 6.dp.toPx(), StrokeCap.Round)
        if (shown > 0f) drawLine(ink, Offset(r, y), Offset(x, y), 10.dp.toPx(), StrokeCap.Round)
        blot(ink, swell, shown * 240f, Offset(x, y), r)
    }
}

/** A thick bar that fills with ink, for "kept aside so far". */
@Composable
fun FillBar(share: Float, color: Color = Ink.ink, modifier: Modifier = Modifier) {
    val s by animateFloatAsState(share.coerceIn(0f, 1f), landing(), label = "bar")
    val well = wellOnGround()
    Canvas(modifier.fillMaxWidth().padding(vertical = 8.dp).height(30.dp).clip(RoundedCornerShape(16.dp))) {
        drawRect(well)
        if (s > 0f) drawRoundRect(color, size = Size(size.width * s, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
    }
}

/** A grey box that sets a question or a note apart from the list around it. */
@Composable
fun NoteBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(top = 12.dp).background(wellOnGround(), Soft).padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 15.dp), content = content)

/** A warning band across the screen, with one thing to do about it. */
@Composable
fun Tell(title: String, text: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Ink.tell, Soft).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) { BasicText(title, style = Type.label); BasicText(text, style = Type.body.copy(lineHeight = 21.sp)) }
        CompositionLocalProvider(LocalDark provides false) { SideButton(action, onClick = onClick) }
    }
}

/** Answers to a question, two to a line. */
@Composable
fun Choices(options: List<String>, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val ground = if (LocalDark.current) Ink.wellOnInk else Color.White
    Column(modifier.padding(top = 11.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        options.chunked(2).forEachIndexed { r, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                pair.forEachIndexed { i, text ->
                    Box(Modifier.weight(1f).press(onClick = { onPick(r * 2 + i) }).heightIn(min = 52.dp).background(ground, if (i == 0) Poured else PouredSmall).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        T(text, Type.label, align = TextAlign.Center)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Numbered steps, such as the ones for a phone's battery settings. */
@Composable
fun Steps(steps: List<Pair<String, String>>) = Column(Modifier.padding(top = 8.dp, bottom = 14.dp)) {
    steps.forEachIndexed { i, (title, detail) ->
        Row(Modifier.padding(vertical = 9.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T("${i + 1}.", Type.label, Modifier.width(22.dp))
            Column { T(title, Type.label.copy(fontWeight = Type.h2.fontWeight)); if (detail.isNotEmpty()) T(detail, Type.hint) }
        }
    }
}

/** A heading that opens and closes what is under it. */
@Composable
fun Fold(title: String, open: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var isOpen by rememberSaveable(title) { mutableStateOf(open) }
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, landing(), label = "fold")
    val line = if (LocalDark.current) Color(0x2BFFFFFF) else Ink.line
    Column(Modifier.fillMaxWidth().drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }) {
        Row(Modifier.fillMaxWidth().press(onClick = { isOpen = !isOpen }).semantics { stateDescription = if (isOpen) "Open" else "Closed" }.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
            T(title, Type.label, Modifier.weight(1f))
            Box(Modifier.graphicsLayer { rotationZ = turn + 90f }) { Chevron(onGround()) }
        }
        AnimatedVisibility(isOpen, enter = expandVertically(), exit = shrinkVertically()) { Column(Modifier.padding(bottom = 12.dp), content = content) }
    }
}

/** The slow beating blot shown while something is being read. */
@Composable
fun Waiting(text: String) {
    val beat = remember { Animatable(1f) }
    val calm = LocalCalm.current
    LaunchedEffect(calm) { if (!calm) while (true) { beat.animateTo(0.72f, androidx.compose.animation.core.tween(900)); beat.animateTo(1f, androidx.compose.animation.core.tween(900)) } }
    Column(Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val ink = onGround()
        Canvas(Modifier.size(46.dp)) { blot(ink, beat.value, (1f - beat.value) * 140f) }
        Gap(14.dp)
        T(text, Type.label, color = softOnGround())
    }
}

/** Shows [content] in the light colours, whatever the surroundings. */
@Composable fun OnPaper(content: @Composable () -> Unit) = CompositionLocalProvider(LocalDark provides false, content = content)
@Composable fun OnInk(content: @Composable () -> Unit) = CompositionLocalProvider(LocalDark provides true, content = content)
