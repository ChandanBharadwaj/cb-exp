package kere.scene

import kotlin.math.atan2
import kotlin.math.sin

/**
 * Turns targets (levels, drops, plans) into one [FrameState] per frame. It owns all movement, and
 * any call may arrive while something else is still moving.
 */
class SceneAnimator(private var content: SceneContent) {
    var reducedMotion = false

    /** Battery saver: no idle waves, but everything else still moves. */
    var calmWater = false
    var light: Light = lightAt(6 * 60)

    /** 0 at the Surface, 1 at the Shallows. Set by the finger or by a release animation. */
    var dive = 0f

    /** Width over height of the area the scene is drawn in. */
    var aspect = Layout.TALL_PHONE

    /** Sideways lean of the phone, -1 to 1, already smoothed. */
    var tilt = 0f

    private val water = Spring(SpringToken.WATER, content.level)
    private val band = Spring(SpringToken.WATER, 0f)
    private val pulls = content.floats.associate { it.id to Spring(SpringToken.CLAY, 0f) }.toMutableMap()
    private val rings = mutableSetOf<String>()

    private var clock = 0f
    private var opening: Opening? = null
    private var drops = emptyList<DropTimeline>()
    private var dropClock = 0f
    private var nextToLand = 0
    private var movedWater = 0
    private var onLand: (Int) -> Unit = {}
    private var onWaterMoves: (Int) -> Unit = {}
    private var waterSteps = emptyList<Float>()

    private class Opening(val quick: Boolean, var millis: Float = 0f, var waterStarted: Boolean = false)

    /** True while anything other than idle water is moving. */
    val isBusy: Boolean
        get() = opening != null || drops.isNotEmpty() || water.isMoving || band.isMoving || pulls.values.any { it.isMoving }

    val isOpening get() = opening != null

    fun show(next: SceneContent) {
        content = next
        next.floats.forEach { pulls.getOrPut(it.id) { Spring(SpringToken.CLAY, 0f) } }
        if (opening == null && drops.isEmpty()) moveWater(next.level)
    }

    fun open(fromLevel: Float, quick: Boolean) {
        if (reducedMotion) return finish()
        water.snapTo(fromLevel)
        opening = Opening(quick)
    }

    /**
     * Drops each payment in turn, 90 ms apart, starting with the water at [fromLevel]. [levels] holds the water level after each one.
     * The callbacks receive the index of the payment.
     */
    fun drop(fromLevel: Float, rupees: List<Double>, levels: List<Float>, onLand: (Int) -> Unit, onWaterMoves: (Int) -> Unit) {
        require(rupees.size == levels.size)
        finish()
        if (rupees.isEmpty()) return
        if (reducedMotion) {
            water.snapTo(levels.last())
            onWaterMoves(rupees.lastIndex)
            return
        }
        water.snapTo(fromLevel)
        drops = rupees.mapIndexed { i, r -> DropTimeline(r, startMillis = 90f * i) }
        waterSteps = levels
        dropClock = 0f
        nextToLand = 0
        movedWater = 0
        this.onLand = onLand
        this.onWaterMoves = onWaterMoves
    }

    /** Jumps to the end of any timed animation. A tap does this. */
    fun finish() {
        opening = null
        if (drops.isNotEmpty()) {
            val last = drops.lastIndex
            val report = movedWater <= last
            drops = emptyList()
            if (report) onWaterMoves(last)
        }
        water.snapTo(content.level)
    }

    /** [pull] is how far the float is held down, 0 to 1. [bandShare] is the plan's saving over the pool. */
    fun plan(floatId: String, pull: Float, bandShare: Float) {
        pulls[floatId]?.move(pull)
        band.move(bandShare)
    }

    fun keepPlan(floatId: String, kept: Boolean) {
        if (kept) rings += floatId else rings -= floatId
    }

    private fun Spring.move(to: Float) = if (reducedMotion) snapTo(to) else target = to

    private fun moveWater(level: Float) = water.move(level)

    fun update(seconds: Float): FrameState {
        val dt = seconds.coerceIn(0f, 0.1f)
        if (!reducedMotion && !calmWater) clock += dt
        opening?.let { advanceOpening(it, dt * 1000) }
        if (drops.isNotEmpty()) advanceDrops(dt * 1000)
        water.update(dt)
        band.update(dt)
        pulls.values.forEach { it.update(dt) }
        return frame()
    }

    private fun advanceOpening(opening: Opening, millis: Float) {
        opening.millis += millis
        val waterAt = if (opening.quick) 0f else 200f
        if (!opening.waterStarted && opening.millis >= waterAt) {
            opening.waterStarted = true
            moveWater(content.level)
        }
        if (opening.millis >= if (opening.quick) 400f else 1100f) this.opening = null
    }

    private fun advanceDrops(millis: Float) {
        dropClock += millis
        while (nextToLand < drops.size && dropClock >= drops[nextToLand].lands) onLand(nextToLand++)
        while (movedWater < drops.size && dropClock >= drops[movedWater].waterMoves) {
            moveWater(waterSteps[movedWater])
            onWaterMoves(movedWater++)
        }
        if (dropClock >= drops.last().ends) drops = emptyList()
    }

    /** How far lamps and boats have drifted in, 0 to 1. */
    private fun arrival(): Float {
        val now = opening ?: return 1f
        return if (now.quick) smooth(ramp(now.millis, 0f, 400f)) else smooth(ramp(now.millis, 500f, 900f))
    }

    private fun mist(): Float {
        val now = opening ?: return 0f
        return if (now.quick) 0f else 1f - smooth(ramp(now.millis, 0f, 300f))
    }

    private fun frame(): FrameState {
        val waterY = Layout.waterY(water.value)
        val drift = 1f - arrival()
        val lean = if (reducedMotion) 0f else tilt.coerceIn(-1f, 1f)
        val slope = lean * MAX_TILT_SLOPE
        fun bob(x: Float, phase: Float) =
            waterY + slope * x + if (reducedMotion) 0f else 0.007f * sin(clock * 1.1f + phase)

        val pose = Dive.camera(dive)
        val shift = Vec3(lean * CAMERA_SHIFT, 0f, 0f)
        val ripple = currentRipple()
        // Floats nearest the camera arrive first.
        val order = content.floats.sortedByDescending { Layout.floatCentre(it.slot, content.floats.size, aspect).z }
            .mapIndexed { i, item -> item.id to i }.toMap()

        return FrameState(
            camera = pose.copy(position = pose.position + shift, target = pose.target + shift),
            seconds = clock,
            level = water.value,
            paceLevel = content.paceLevel,
            bandLevel = water.value + band.value.coerceAtLeast(0f),
            mist = mist(),
            tiltSlope = slope,
            waterline = Dive.waterline(dive),
            underwaterLight = Dive.underwaterLight(dive),
            light = light,
            flatWater = reducedMotion || calmWater,
            lamps = content.lamps.take(3).mapIndexed { i, lamp ->
                val at = Layout.lampPosition(i, lamp.daysAway)
                val x = at.x - drift * 0.5f
                PlacedLamp(lamp.id, Vec3(x, bob(x, i * 1.9f), at.z - drift * 1.2f), lamp.flameHeight)
            },
            boats = content.boats.take(3).mapIndexed { i, boat ->
                val at = Layout.boatPosition(i)
                val x = at.x + drift * 0.7f
                val sway = if (reducedMotion) 0f else sin(clock * 0.8f + i)
                PlacedBoat(boat.id, Vec3(x, bob(x, 1f + i * 2.3f) - 0.012f, at.z), 0.55f + 0.05f * sway, atan2(slope, 1f) + 0.035f * sway)
            },
            floats = content.floats.map { item ->
                val arrival = if (reducedMotion) 1f else Dive.floatArrival(dive, order.getValue(item.id))
                val pull = pulls.getValue(item.id).value
                val at = Layout.floatCentre(item.slot, content.floats.size, aspect)
                val sway = if (reducedMotion) 0f else 0.012f * sin(clock * 0.6f + item.slot * 1.7f)
                PlacedFloat(
                    id = item.id,
                    centre = Vec3(at.x + sway, at.y - PULL_DEPTH * pull - 0.9f * (1f - arrival), at.z),
                    radius = item.radius,
                    arrival = arrival,
                    ring = item.id in rings,
                )
            },
            drops = drops.mapNotNull { placeDrop(it, waterY) },
            ripple = ripple,
        )
    }

    private fun placeDrop(drop: DropTimeline, waterY: Float): PlacedDrop? {
        if (dropClock < drop.startMillis || dropClock >= drop.ends) return null
        val size = 0.035f + 0.045f * (drop.radius - 0.4f) / 1.2f
        val falling = drop.falling(dropClock)
        if (dropClock < drop.lands) {
            return PlacedDrop(Vec3(DROP_X, lerp(DROP_TOP, waterY, falling), DROP_Z), size * ramp(dropClock - drop.startMillis, 0f, 120f))
        }
        val sinking = drop.sinking(dropClock)
        val under = ramp(dropClock, drop.lands, drop.ends)
        return PlacedDrop(Vec3(DROP_X, waterY - 0.05f - 0.35f * under, DROP_Z), size * (1f - sinking))
    }

    private fun currentRipple(): Ripple? {
        val drop = drops.lastOrNull { dropClock >= it.lands && it.ripple(dropClock) < 1f } ?: return null
        return Ripple(DROP_X, DROP_Z, drop.ripple(dropClock), drop.radius)
    }

    companion object {
        /** Where payments fall, and the height their text shrinks from. */
        const val DROP_X = -0.45f
        const val DROP_Z = -0.45f
        const val DROP_TOP = 1.15f
        private const val PULL_DEPTH = 0.24f
        private const val CAMERA_SHIFT = 0.057f
        private const val MAX_TILT_SLOPE = 0.105f
    }
}
