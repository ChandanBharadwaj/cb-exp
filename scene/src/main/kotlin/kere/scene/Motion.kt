package kere.scene

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** Spring settings from section 11, with a mass of 1. */
enum class SpringToken(val damping: Float, val stiffness: Float) {
    WATER(0.75f, 80f),
    CLAY(0.70f, 250f),
    PAPER(0.80f, 400f),
    STONE(1.0f, 300f),
}

class Spring(private val token: SpringToken, start: Float) {
    var value = start
        private set
    var velocity = 0f
        private set
    var target = start

    val isMoving get() = abs(target - value) > 0.0004f || abs(velocity) > 0.002f

    fun snapTo(to: Float) {
        value = to
        target = to
        velocity = 0f
    }

    fun update(seconds: Float) {
        if (!isMoving) return snapTo(target)
        val damping = 2 * token.damping * sqrt(token.stiffness)
        var left = seconds.coerceAtMost(0.1f)
        while (left > 0f) {
            val step = minOf(left, 1f / 240f)
            velocity += (token.stiffness * (target - value) - damping * velocity) * step
            value += velocity * step
            left -= step
        }
    }
}

fun fallMillis(rupees: Double): Float =
    (250 + 40 * log10(maxOf(1.0, rupees))).coerceAtMost(450.0).toFloat()

fun rippleRadius(rupees: Double): Float =
    (0.4 + 1.2 * log10(maxOf(1.0, rupees)) / 5).coerceAtMost(1.6).toFloat()

/** Where a dive from the Surface to the Shallows has got to. Progress runs from 0 to 1. */
object Dive {
    private const val LINE_START = 0.25f
    private const val LINE_END = 0.40f

    fun camera(progress: Float): CameraPose {
        val t = smooth(progress)
        val look = smooth(ramp(progress, 0f, 0.9f))
        val from = Layout.surfaceCamera
        val to = Layout.shallowsCamera
        val position = lerp(from.position, to.position, t)
        // Blend directions, not targets, so the camera tips down smoothly from the first touch.
        val direction = lerp(from.target - from.position, to.target - to.position, look)
        return CameraPose(position, position + direction, lerp(from.verticalFovDegrees, to.verticalFovDegrees, t))
    }

    /** Height of the water line on screen, as a fraction from the bottom. Outside 0..1 is off screen. */
    fun waterline(progress: Float) =
        lerp(-0.12f, 1.12f, (progress - LINE_START) / (LINE_END - LINE_START)).coerceIn(-0.12f, 1.12f)

    /** 0 until this float starts to rise into view, then 1 once it hangs in place. */
    fun floatArrival(progress: Float, order: Int): Float {
        val start = 0.36f + 0.05f * order
        return smooth(ramp(progress, start, start + 0.2f))
    }

    fun surfaceLabels(progress: Float) = 1f - ramp(progress, 0f, 0.15f)
    fun shallowsLabels(progress: Float) = ramp(progress, 0.8f, 1f)
    fun underwaterLight(progress: Float) = smooth(ramp(progress, 0.30f, 0.75f))

    fun finishes(progress: Float, towardsEndDpPerSecond: Float, fromTop: Boolean): Boolean {
        val travelled = if (fromTop) progress else 1f - progress
        val speed = if (fromTop) towardsEndDpPerSecond else -towardsEndDpPerSecond
        return when {
            speed > FLING_DP_PER_SECOND -> true
            speed < -FLING_DP_PER_SECOND -> false
            else -> travelled > 0.40f
        }
    }

    /** Full travel as a share of the screen height. */
    const val TRAVEL = 0.45f
    private const val FLING_DP_PER_SECOND = 800f
}

/** Times of one falling payment, in milliseconds from when it appears. */
class DropTimeline(val rupees: Double, val startMillis: Float = 0f) {
    val fall = fallMillis(rupees)
    val radius = rippleRadius(rupees)
    val lands get() = startMillis + fall
    val waterMoves get() = lands + 50
    val ends get() = lands + 1050

    /** 0 at the text, 1 at the water. Falls with gravity, so it starts slowly. */
    fun falling(now: Float) = ramp(now, startMillis, lands).let { it * it }
    fun ripple(now: Float) = ramp(now, lands, lands + 750)
    fun sinking(now: Float) = ramp(now, lands + 650, ends)
}
