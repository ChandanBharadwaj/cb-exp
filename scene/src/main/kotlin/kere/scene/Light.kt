package kere.scene

/** Linear-light red, green and blue. */
data class Rgb(val r: Float, val g: Float, val b: Float) {
    operator fun times(s: Float) = Rgb(r * s, g * s, b * s)

    companion object {
        fun hex(value: Int) = Rgb(channel(value shr 16), channel(value shr 8), channel(value))

        private fun channel(value: Int): Float {
            val c = (value and 0xFF) / 255.0
            return (if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)).toFloat()
        }
    }
}

fun lerp(a: Rgb, b: Rgb, t: Float) = Rgb(lerp(a.r, b.r, t), lerp(a.g, b.g, t), lerp(a.b, b.b, t))

/** Scene colours from section 8. */
object Palette {
    val plaster = Rgb.hex(0xF4EFE4)
    val sand = Rgb.hex(0xD9B9A0)
    val teal = Rgb.hex(0x1E5A6B)
    val shallow = Rgb.hex(0x174857)
    val deep = Rgb.hex(0x0E2C38)
    val silt = Rgb.hex(0x1B1A1C)
    val marigold = Rgb.hex(0xF2A93B)
    val laterite = Rgb.hex(0xB4472E)
}

data class Light(val colour: Rgb, val strength: Float)

private class LightPeriod(val startMinute: Int, hex: Int, strength: Float) {
    val light = Light(Rgb.hex(hex), strength)
}

private val periods = listOf(
    LightPeriod(5 * 60, 0xFFD2A6, 1.0f),
    LightPeriod(8 * 60, 0xFFF1DC, 1.1f),
    LightPeriod(17 * 60, 0xFFB98A, 0.9f),
    LightPeriod(20 * 60, 0xB9CBE0, 0.6f),
)

/** The light from the left at a time of day. Each change blends over its first 30 minutes. */
fun lightAt(minuteOfDay: Int): Light {
    val index = periods.indexOfLast { it.startMinute <= minuteOfDay }
    val current = periods[if (index < 0) periods.lastIndex else index]
    if (index < 0) return current.light
    val previous = periods[(index + periods.size - 1) % periods.size].light
    val t = ramp((minuteOfDay - current.startMinute).toFloat(), 0f, 30f)
    return Light(
        lerp(previous.colour, current.light.colour, t),
        lerp(previous.strength, current.light.strength, t),
    )
}
