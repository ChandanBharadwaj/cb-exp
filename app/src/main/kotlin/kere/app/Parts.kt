package kere.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val SIDE = 20.dp

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
fun LocalDate.short(): String = format(dayMonth)

@Composable
fun Words(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    colour: Color = LocalColours.current.ink,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(
    text,
    modifier.semantics { contentDescription = spoken(text) },
    style = style.copy(color = colour, textAlign = align),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** Screen readers say "rupees" after the number instead of the symbol. */
fun spoken(text: String): String =
    Regex("₹([0-9,]+)").replace(text) { "${it.groupValues[1]} rupees" }.replace("→", "to").replace(" · ", ", ")

/** The top of Spending, Bills and Payments: a name, one large figure and a line about it. */
@Composable
fun ScreenTop(title: String, figure: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = 20.dp, bottom = 24.dp)) {
        Words(title, Type.small, colour = LocalColours.current.soft)
        Words(figure, Type.display, Modifier.padding(top = 4.dp).semantics { heading() })
        Words(detail, Type.body, Modifier.padding(top = 2.dp), LocalColours.current.soft)
    }
}

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = SIDE, end = SIDE - 12.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Words(text, Type.title, Modifier.weight(1f).semantics { heading() })
        if (action != null) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onAction)
                    .heightIn(min = 48.dp).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Words(action, Type.strong) }
        }
    }
}

/** Two lines on the left and an amount on the right. */
@Composable
fun ItemRow(
    title: String,
    detail: String?,
    amount: String,
    modifier: Modifier = Modifier,
    amountDetail: String? = null,
    lead: (@Composable RowScope.() -> Unit)? = null,
) {
    val colours = LocalColours.current
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.padding(horizontal = SIDE, vertical = 12.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        lead?.invoke(this)
        Column(Modifier.weight(1f)) {
            Words(title, Type.strong)
            if (detail != null) Words(detail, Type.small, colour = colours.soft)
        }
        Column(horizontalAlignment = Alignment.End) {
            Words(amount, Type.strong, align = TextAlign.End)
            if (amountDetail != null) Words(amountDetail, Type.small, colour = colours.soft, align = TextAlign.End)
        }
    }
}

@Composable
fun Divider(inset: Dp = SIDE) =
    Box(Modifier.padding(start = inset, end = SIDE).fillMaxWidth().height(1.dp).background(LocalColours.current.line))

/** A short upright bar that ties a payment to its category. */
@Composable
fun CategoryMark(colour: Color) = Box(Modifier.size(6.dp, 36.dp).background(colour, RoundedCornerShape(3.dp)))

/** A level from 0 to 1. */
@Composable
fun Meter(share: Float, colour: Color, modifier: Modifier = Modifier) {
    val track = LocalColours.current.panel
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val r = size.height / 2
        fun bar(width: Float, c: Color) = drawLine(c, Offset(r, r), Offset((width - r).coerceAtLeast(r), r), size.height, StrokeCap.Round)
        bar(size.width, track)
        if (share > 0f) bar(size.width * share.coerceIn(0f, 1f), colour)
    }
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val colours = LocalColours.current
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (enabled) colours.ink else colours.panel)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Words(text, Type.strong, colour = if (enabled) colours.onInk else colours.soft, align = TextAlign.Center) }
}

@Composable
fun Chip(text: String, selected: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colours = LocalColours.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.clip(shape).background(if (selected) colours.ink else colours.ground)
            .border(1.5.dp, if (selected) colours.ink else colours.line, shape)
            .clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Words(text, Type.strong, colour = if (selected) colours.onInk else colours.ink) }
}

@Composable
fun StatusBarGround(colour: Color) = Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(colour))

/** Line icons on a 24 by 24 grid. */
enum class Glyph(path: String) {
    HOME("M4 11 L12 4 L20 11 V20 H14.5 V14.5 H9.5 V20 H4 Z"),
    SPENDING("M5 20 V12 M12 20 V4 M19 20 V9"),
    BILLS("M6 3.5 H18 V20.5 L15 18.5 L12 20.5 L9 18.5 L6 20.5 Z M9.5 8.5 H14.5 M9.5 12.5 H14.5"),
    PAYMENTS("M4 8 H19 M15 4 L19 8 L15 12 M20 16 H5 M9 12.5 L5 16 L9 20"),
    PLUS("M12 5 V19 M5 12 H19"),
    SETTINGS("M4 8 H13 M17 8 H20 M4 16 H7 M11 16 H20 M15 6 A2 2 0 1 1 15 10 A2 2 0 1 1 15 6 M9 14 A2 2 0 1 1 9 18 A2 2 0 1 1 9 14"),
    NEXT("M9.5 6 L15.5 12 L9.5 18"),
    CHECK("M5 12.5 L10 17.5 L19.5 7"),
    DELETE("M9 6 H20 V18 H9 L3.5 12 Z M12 9.5 L17 14.5 M17 9.5 L12 14.5"),
    SEARCH("M10.5 4.5 A6 6 0 1 1 10.5 16.5 A6 6 0 1 1 10.5 4.5 M15 15 L20 20"),
    CLOSE("M6 6 L18 18 M18 6 L6 18"),
    ;

    val path by lazy(LazyThreadSafetyMode.NONE) { PathParser().parsePathString(path).toPath() }
}

@Composable
fun Icon(glyph: Glyph, colour: Color = LocalColours.current.ink, size: Dp = 24.dp, weight: Float = 2f) = Canvas(Modifier.size(size)) {
    scale(this.size.width / 24f, Offset.Zero) {
        drawPath(glyph.path, SolidColor(colour), style = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun IconButton(glyph: Glyph, label: String, modifier: Modifier = Modifier, colour: Color = LocalColours.current.ink, onClick: () -> Unit) = Box(
    modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { Icon(glyph, colour) }
