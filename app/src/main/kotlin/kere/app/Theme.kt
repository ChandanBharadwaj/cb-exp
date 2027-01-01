package kere.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kere.money.Category
import kere.money.MonthState

@Immutable
class Colours(
    val ground: Color,
    /** Fields, chips and tracks. */
    val panel: Color,
    val line: Color,
    val ink: Color,
    val soft: Color,
    /** Text on [ink]. */
    val onInk: Color,
    val warning: Color,
)

private val light = Colours(
    ground = Color(0xFFFFFFFF), panel = Color(0xFFF1F3EF), line = Color(0xFFE3E6E0),
    ink = Color(0xFF10161A), soft = Color(0xFF586168), onInk = Color(0xFFFFFFFF), warning = Color(0xFFC62B1B),
)
private val dark = Colours(
    ground = Color(0xFF0E1214), panel = Color(0xFF1B2124), line = Color(0xFF2A3135),
    ink = Color(0xFFF3F6F3), soft = Color(0xFFA3ADB2), onInk = Color(0xFF10161A), warning = Color(0xFFFF8A78),
)

val LocalColours = staticCompositionLocalOf { light }

/** How the month is going. Home is painted in its colour, so it reads before any number does. */
enum class Standing(val ground: Color, val text: Color) {
    AHEAD(Color(0xFF35D583), Color(0xFF10161A)),
    BEHIND(Color(0xFFFFC72C), Color(0xFF10161A)),
    OVER(Color(0xFFC92A1A), Color(0xFFFFFFFF)),
}

val MonthState.standing: Standing
    get() = when {
        poolPaise <= 0 || roomPaise < 0 -> Standing.OVER
        (paceGapPaise ?: 0) > ON_PACE_PAISE -> Standing.BEHIND
        else -> Standing.AHEAD
    }

private const val ON_PACE_PAISE = 50_00L

val Category.colour: Color
    get() = when (this) {
        Category.GROCERIES -> Color(0xFF1FA866)
        Category.FOOD_DELIVERY -> Color(0xFFF2603C)
        Category.SHOPPING -> Color(0xFF2F6BFF)
        Category.TRANSPORT -> Color(0xFFF2AE00)
        Category.EATING_OUT -> Color(0xFF12A5B8)
    }

object Type {
    @OptIn(ExperimentalTextApi::class)
    private fun face(weight: Int) = Font(
        R.font.schibsted_grotesk,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )

    private val family = FontFamily(face(400), face(500), face(600), face(700), face(800))

    private fun style(size: Int, line: Int, weight: Int, spacing: Float = 0f) = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = spacing.em,
    )

    val hero = style(72, 76, 800, -0.035f)
    val display = style(40, 44, 800, -0.03f)
    val title = style(22, 28, 700, -0.015f)
    val strong = style(16, 22, 600)
    val body = style(16, 22, 400)
    val small = style(14, 20, 500)
    val tiny = style(12, 16, 600)
}

@Composable
fun KereTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalColours provides if (dark) kere.app.dark else light, content = content)
