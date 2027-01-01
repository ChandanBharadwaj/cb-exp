package kere.scene

import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.math.tan

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun normalized(): Vec3 {
        val length = sqrt(this dot this)
        return if (length < 1e-9f) Vec3(0f, 1f, 0f) else this * (1f / length)
    }
}

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
fun lerp(a: Vec3, b: Vec3, t: Float) = a + (b - a) * t

/** How far [value] is from [from] to [to], held between 0 and 1. */
fun ramp(value: Float, from: Float, to: Float) = ((value - from) / (to - from)).coerceIn(0f, 1f)

fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

data class CameraPose(val position: Vec3, val target: Vec3, val verticalFovDegrees: Float)

/** A point on screen as fractions of its width and height, from the top left. */
data class ScreenPoint(
    val x: Float,
    val y: Float,
    /** Height of one metre at this depth, as a fraction of the screen height. */
    val metre: Float,
    val visible: Boolean,
)

fun CameraPose.project(point: Vec3, aspect: Float): ScreenPoint {
    val forward = (target - position).normalized()
    val right = (forward cross Vec3(0f, 1f, 0f)).normalized()
    val up = right cross forward
    val offset = point - position
    val depth = offset dot forward
    if (depth <= 0.05f) return ScreenPoint(0f, 0f, 0f, visible = false)
    val halfHeight = depth * tan(verticalFovDegrees * PI.toFloat() / 360f)
    return ScreenPoint(
        x = 0.5f + (offset dot right) / (2 * halfHeight * aspect),
        y = 0.5f - (offset dot up) / (2 * halfHeight),
        metre = 1f / (2 * halfHeight),
        visible = true,
    )
}
