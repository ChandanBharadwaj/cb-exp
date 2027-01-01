package kere.scene

import kotlin.math.cbrt

/** Sizes and positions from section 9. 1 unit is about 1 metre. */
object Layout {
    const val WATER_FLOOR = -1.2f
    const val TANK_FLOOR = -1.3f
    const val STEP_RISE = 0.3f
    const val STEP_COUNT = 4

    /**
     * The spec's start value looks at y = 0.2, which leaves only the top 18% of a phone screen as
     * sky. The main number must sit on plain sky, so the camera looks higher and the horizon
     * falls about a third of the way down.
     */
    val surfaceCamera = CameraPose(Vec3(0f, 1.6f, 6f), Vec3(0f, 0.82f, 0f), 40f)
    val shallowsCamera = CameraPose(Vec3(0f, -2.4f, 5.5f), Vec3(0f, -2.8f, 0f), 42f)

    /** Where the near edge of the cut-away tank is. Everything that floats stays behind it. */
    const val TANK_FRONT = 0f

    private const val LAMP_FAR_Z = -8f
    private const val LAMP_NEAR_Z = -0.7f
    private const val LAMP_FAR_DAYS = 60f
    private const val LAMP_NEAR_DAYS = 15f

    /** Width over height of the scene on a common tall phone. */
    const val TALL_PHONE = 0.49f

    const val FLOAT_Z = -3f
    private const val FLOAT_TOP_Y = -1.98f
    private const val FLOAT_BOTTOM_Y = -5.2f

    fun waterY(level: Float) = WATER_FLOOR + 1.2f * level

    fun floatRadius(amount: Long, largest: Long): Float {
        if (largest <= 0) return 0.16f
        return maxOf(0.16f, 0.45f * cbrt(amount.toDouble() / largest).toFloat())
    }

    fun flameHeight(setAside: Long, target: Long): Float {
        if (target <= 0) return 0.05f
        return 0.05f + 0.20f * (setAside.toFloat() / target).coerceIn(0f, 1f)
    }

    fun lampZ(daysAway: Int): Float =
        lerp(LAMP_NEAR_Z, LAMP_FAR_Z, ramp(daysAway.toFloat(), LAMP_NEAR_DAYS, LAMP_FAR_DAYS))

    /** Lamps spread sideways by slot, and further apart when they are further away. */
    fun lampPosition(slot: Int, daysAway: Int): Vec3 {
        val z = lampZ(daysAway)
        val spread = 0.11f * (surfaceCamera.position.z - z)
        return Vec3(floatArrayOf(-0.72f, 0.1f, -0.3f)[slot % 3] * spread, 0f, z)
    }

    fun boatPosition(slot: Int): Vec3 = when (slot % 3) {
        0 -> Vec3(0.02f, 0f, -1.0f)
        1 -> Vec3(-0.15f, 0f, -2.6f)
        else -> Vec3(-0.9f, 0f, -3.4f)
    }

    /**
     * Floats hang in two staggered columns so each has room for its label on the inner side.
     * A slot belongs to a category for the whole month, so floats never swap places.
     */
    fun floatCentre(slot: Int, count: Int, aspect: Float = TALL_PHONE): Vec3 {
        val t = if (count <= 1) 0.4f else slot.toFloat() / (count - 1)
        val side = if (slot % 2 == 0) -1f else 1f
        val wobble = 0.05f * ((slot * 7 % 5) - 2) / 2f
        // Columns move apart on wider screens, so cords stay clear of the words between them.
        val column = (1.62f * aspect).coerceIn(0.72f, 1.1f)
        return Vec3(side * column + wobble, lerp(FLOAT_TOP_Y, FLOAT_BOTTOM_Y, t), FLOAT_Z - 0.03f * slot)
    }

    fun labelGoesRight(slot: Int) = slot % 2 == 0
}
