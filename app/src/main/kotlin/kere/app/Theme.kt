package kere.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Colour tokens from section 8. Text may only use the pairs that section lists. */
object Ground {
    val plaster = Color(0xFFF4EFE4)
    val sand = Color(0xFFD9B9A0)
    val teal = Color(0xFF1E5A6B)
    val shallow = Color(0xFF174857)
    val deep = Color(0xFF0E2C38)
    val ink = Color(0xFF10242B)
    val mist = Color(0xFFA9C2C6)
    val laterite = Color(0xFFB4472E)
}

object Type {
    private val families = HashMap<Pair<Int, Int>, FontFamily>()

    @OptIn(ExperimentalTextApi::class)
    private fun family(weight: Int, width: Int) = families.getOrPut(weight to width) {
        FontFamily(
            Font(
                R.font.anek_latin,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight),
                    FontVariation.width(width.toFloat()),
                ),
            ),
        )
    }

    private fun style(size: Int, weight: Int, width: Int = 100) = TextStyle(
        fontFamily = family(weight, width),
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        fontFeatureSettings = "tnum",
    )

    val layerNumber = style(40, 650)
    val movedNumber = style(24, 650)
    val objectNumber = style(20, 600)
    val body = style(16, 400)
    val strongBody = style(16, 600)
    val label = style(14, 500)

    const val MAIN_SIZE = 68

    /** The breathing number: wider when the lake is fuller. */
    fun mainNumber(waterLevel: Float) = style(MAIN_SIZE, 700, (80 + 40 * waterLevel).roundToInt())
}
