package kere.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kere.app.R
import kere.money.Category

/** One palette. The app does not follow the phone's dark mode. */
object Ink {
    val ink = Color(0xFF0B0B10)
    val soft = Color(0xFF565A66)
    val line = Color(0xFFE9EBEF)
    val well = Color(0xFFF1F2F5)
    val go = Color(0xFF2436FF)
    val warn = Color(0xFFD32A0E)
    val paper = Color.White
    val red = Color(0xFFFF3D1F)
    val green = Color(0xFF008A57)
    val off = Color(0xFFA5A9B4)
    val tell = Color(0xFFFFE3DC)

    // On the dark panels.
    val softOnInk = Color(0xFFB9BDC9)
    val goOnInk = Color(0xFF9FB0FF)
    val wellOnInk = Color(0x1FFFFFFF)
    val warnOnInk = Color(0xFFFF8A73)
    val toast = Color(0xFF2A2B35)
    val undo = Color(0xFFFFC94D)
}

private fun baloo(weight: Int) = Font(R.font.baloo2, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
val Baloo = FontFamily(baloo(500), baloo(600), baloo(650), baloo(700))

object Type {
    // Baloo's own line is very tall. Centring the letters in the line we ask for keeps them from being cut off.
    private val base = TextStyle(
        fontFamily = Baloo, fontWeight = FontWeight(500), fontSize = 17.sp, lineHeight = 23.sp, color = Ink.ink,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    val body = base
    val hint = base.copy(fontSize = 15.sp, lineHeight = 19.5.sp, color = Ink.soft)
    val lead = base.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight(600))
    val label = base.copy(fontWeight = FontWeight(650))
    val rowName = base.copy(fontSize = 18.sp, lineHeight = 21.5.sp, fontWeight = FontWeight(650))
    val amount = base.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight(700), fontFeatureSettings = "tnum")
    val h2 = base.copy(fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight(700))
    val title = base.copy(fontSize = 25.sp, lineHeight = 27.5.sp, fontWeight = FontWeight(700))
    val big = base.copy(fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight(700), letterSpacing = (-0.02).em, fontFeatureSettings = "tnum")
    val number = base.copy(fontSize = 58.sp, lineHeight = 62.sp, fontWeight = FontWeight(700), letterSpacing = (-0.025).em, fontFeatureSettings = "tnum")
    val under = base.copy(fontSize = 18.sp, lineHeight = 21.5.sp, fontWeight = FontWeight(600), color = Ink.soft)
    val button = base.copy(fontSize = 19.sp, fontWeight = FontWeight(700))
    val link = base.copy(fontWeight = FontWeight(700), color = Ink.go)
    val day = base.copy(fontSize = 16.sp, fontWeight = FontWeight(700), color = Ink.soft)
    val nav = base.copy(fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight(600), color = Color.White)
    val money = base.copy(fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight(700), fontFeatureSettings = "tnum")
}

/** Each category keeps one colour everywhere. Colour is never the only sign: the name is always beside it. */
fun Category.colour(): Color = when (this) {
    Category.GROCERIES -> Color(0xFF00A76A)
    Category.FOOD_DELIVERY -> Color(0xFFFF3D1F)
    Category.SHOPPING -> Color(0xFF2436FF)
    Category.TRANSPORT -> Color(0xFFFFB300)
    Category.EATING_OUT -> Color(0xFFFF5FA2)
    Category.HEALTH -> Color(0xFF00A8C6)
    Category.ENTERTAINMENT -> Color(0xFF96501F)
    Category.EDUCATION -> Color(0xFF7A4DD8)
    Category.TRAVEL -> Color(0xFF0E7C86)
    Category.FESTIVALS -> Color(0xFFE08600)
    Category.FAMILY -> Color(0xFFB83280)
    Category.CASH -> Color(0xFF4F7A28)
    Category.FEES -> Color(0xFF8C2F1B)
    Category.UNCATEGORISED, Category.UNCATEGORISED_INCOME -> Color(0xFFA3A9B5)
    else -> Color(0xFF6B7487)
}
