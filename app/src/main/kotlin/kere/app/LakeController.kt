package kere.app

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kere.money.Category
import kere.money.CutPlan
import kere.money.MonthInput
import kere.money.MonthState
import kere.money.Spend
import kere.money.monthState
import kere.money.planCut
import kere.money.rupees
import kere.scene.BoatItem
import kere.scene.Dive
import kere.scene.FloatItem
import kere.scene.FrameState
import kere.scene.LampItem
import kere.scene.Layout
import kere.scene.SceneAnimator
import kere.scene.SceneContent
import kere.scene.fallMillis
import kere.scene.lightAt
import kere.scene.ramp
import kotlin.math.abs
import kotlin.math.roundToLong

enum class Layer(val label: String, val dive: Float) { SURFACE("Surface", 0f), SHALLOWS("Shallows", 1f) }

enum class Haptic { LIGHT, TICK, CLICK }

/** What is open above the scene. */
sealed interface Sheet {
    data object Calculation : Sheet
    data object Today : Sheet
    data object Sample : Sheet
    data class Lamp(val name: String) : Sheet
    data object Boat : Sheet
    data class Float(val category: Category) : Sheet
}

/** The payment slip that turns into a drop. */
data class Slip(val text: String, val ageMillis: Float, val lifeMillis: Float, val falls: Boolean)

/** The question on the sample boat. Money in like this counts as nothing until it is answered. */
object SampleQuestion {
    const val OBJECT_LABEL = "₹1,200 from Ravi"
    const val TEXT = "₹1,200 from Ravi. What is it?"
}

/**
 * Holds the sample month and moves everything on the Surface and the Shallows. All calls come from
 * the main thread. [tick] advances time, and the screen only reads.
 */
class LakeController(
    private val lastSeen: LastSeen,
    private val haptic: (Haptic) -> Unit,
    private val clockMinute: () -> Int = { LocalTime.now().let { it.hour * 60 + it.minute } },
) {
    var scenario by mutableStateOf(SampleScenario.NORMAL)
        private set
    private var input: MonthInput by mutableStateOf(scenario.input)
    val month: MonthState by derivedStateOf { monthState(input) }
    val todaysPayments: List<Spend> by derivedStateOf { input.spends.filter { it.date == input.today } }
    val bills get() = input.bills

    /** A category keeps its place for the whole month, so floats never swap. */
    private var slots = assignSlots(month)

    private val animator = SceneAnimator(content())
    var frame: FrameState by mutableStateOf(animator.update(0f), neverEqualPolicy())
        private set

    /** 0 at the Surface, 1 at the Shallows. */
    var dive by mutableFloatStateOf(0f)
        private set
    var sheet: Sheet? by mutableStateOf(null)
    var shownRoomPaise by mutableStateOf(month.roomPaise)
        private set
    var slip: Slip? by mutableStateOf(null)
        private set

    /** Opacity of the second line of numbers while the app opens. */
    var secondLine by mutableFloatStateOf(0f)
        private set

    /** Cover that fades one layer into the other when motion is reduced. */
    var fade by mutableFloatStateOf(0f)
        private set

    /** The cut being pulled right now, or the kept one. */
    var pulling: CutPlan? by mutableStateOf(null)
        private set
    private var keptCuts by mutableStateOf(mapOf<Category, Int>())
    val plans: Map<Category, CutPlan> by derivedStateOf {
        keptCuts.mapNotNull { (category, percent) -> month.planCut(category, percent)?.let { category to it } }.toMap()
    }

    var reducedMotion by mutableStateOf(false)
        private set
    var lightMinute: Int? by mutableStateOf(null)
        private set

    val layer: Layer get() = if ((diveMove?.to ?: dive) < 0.5f) Layer.SURFACE else Layer.SHALLOWS

    private var diveMove: DiveMove? = null
    private var count: Count? = null
    private var opened = false
    val hasOpened get() = opened
    private var openMillis = 0f
    private var quickOpening = false
    private var idleSeconds = 0f
    private var wake: () -> Unit = {}

    private class DiveMove(val from: Float, val to: Float, val millis: Float, var age: Float = 0f)
    private class Count(val from: Long, val to: Long, var age: Float = 0f)

    fun sceneShape(aspect: Float) {
        animator.aspect = aspect
    }

    fun onWake(action: () -> Unit) {
        wake = action
    }

    /** True while the screen must draw as often as it can. Idle water needs only half as often. */
    val isBusy: Boolean
        get() = animator.isBusy || diveMove != null || count != null || slip != null || touching ||
            (opened && secondLine < 1f)

    /** True once the water has been idle for 10 seconds, or at once if nothing can move. */
    val canRest: Boolean get() = !isBusy && (reducedMotion || idleSeconds > IDLE_SECONDS)

    private var touching = false

    fun touchStarted() {
        touching = true
        stir()
    }

    fun touchEnded() {
        touching = false
        stir()
    }

    /** A new or resized surface is blank until it is drawn again. */
    fun surfaceChanged() = stir()

    private fun stir() {
        idleSeconds = 0f
        wake()
    }

    /** Plays the opening once the scene can be seen. */
    fun open() {
        if (opened) return
        opened = true
        quickOpening = lastSeen.openedOn == input.today
        animator.open(lastSeen.level ?: 1f, quickOpening)
        if (reducedMotion) secondLine = 1f
        remember()
        stir()
    }

    fun replayOpening() {
        sheet = null
        diveMove = null
        moveDive(0f)
        opened = true
        openMillis = 0f
        secondLine = if (reducedMotion) 1f else 0f
        quickOpening = false
        animator.open((month.waterLevel.toFloat() + 0.3f).coerceAtMost(1f), quick = false)
        stir()
    }

    /** Shows everything at once when there is no 3D scene to wait for. */
    fun openWithoutScene() {
        opened = true
        secondLine = 1f
    }

    private fun remember() {
        lastSeen.level = month.waterLevel.toFloat()
        lastSeen.openedOn = input.today
    }

    fun tick(seconds: Float) {
        val millis = seconds * 1000
        idleSeconds = if (isBusy) 0f else idleSeconds + seconds
        if (opened && secondLine < 1f) {
            openMillis += millis
            secondLine = if (quickOpening) ramp(openMillis, 200f, 400f) else ramp(openMillis, 900f, 1100f)
        }
        diveMove?.let { advanceDive(it, millis) }
        count?.let { move ->
            move.age += millis
            val t = ramp(move.age, 0f, COUNT_MILLIS)
            val eased = 1 - (1 - t) * (1 - t) * (1 - t)
            shownRoomPaise = move.from + ((move.to - move.from) * eased.toDouble()).roundToLong()
            if (t >= 1f) count = null
        }
        slip?.let { slip = it.copy(ageMillis = it.ageMillis + millis).takeIf { next -> next.ageMillis < next.lifeMillis } }
        animator.light = lightAt(lightMinute ?: clockMinute())
        animator.dive = dive
        frame = animator.update(seconds)
    }

    private fun moveDive(value: Float) {
        dive = value
        animator.dive = value
    }

    private fun advanceDive(move: DiveMove, millis: Float) {
        move.age += millis
        val t = ramp(move.age, 0f, move.millis)
        if (reducedMotion) {
            if (t >= 0.5f) moveDive(move.to)
            fade = 1f - abs(2 * t - 1)
        } else {
            moveDive(move.from + (move.to - move.from) * cameraCurve.transform(t))
        }
        if (t >= 1f) {
            moveDive(move.to)
            fade = 0f
            diveMove = null
        }
    }

    /** [change] is the finger's travel as a share of a full dive. Up is positive. */
    fun dragDive(change: Float) {
        if (diveMove != null) {
            diveMove = null
            fade = 0f
        }
        if (!reducedMotion) moveDive((dive + change).coerceIn(0f, 1f))
        stir()
    }

    /** [travel] is the whole drag as a share of a full dive. Speed is in dp per second. Up is positive. */
    fun releaseDive(from: Layer, travel: Float, upSpeed: Float) {
        val fromTop = from == Layer.SURFACE
        val progress = if (reducedMotion) (from.dive + travel).coerceIn(0f, 1f) else dive
        val other = if (fromTop) Layer.SHALLOWS else Layer.SURFACE
        goTo(if (Dive.finishes(progress, upSpeed, fromTop)) other else from)
    }

    fun goTo(layer: Layer, fullMillis: Float = CAMERA_MILLIS) {
        val distance = abs(layer.dive - dive)
        diveMove = when {
            distance < 0.001f -> null
            reducedMotion -> DiveMove(dive, layer.dive, FADE_MILLIS)
            else -> DiveMove(dive, layer.dive, (fullMillis * distance).coerceAtLeast(MIN_DIVE_MILLIS))
        }
        if (diveMove == null) moveDive(layer.dive)
        stir()
    }

    fun rise() = goTo(Layer.SURFACE, RISE_MILLIS)

    /** Ends timed animations at once. Any tap does this first. */
    fun finishAnimations() {
        openMillis = 2000f
        slip = null
        animator.finish()
        count = null
        shownRoomPaise = month.roomPaise
    }

    fun pay(payments: List<SamplePayment>) {
        sheet = null
        finishAnimations()
        diveMove = null
        moveDive(0f)
        val before = input
        val spends = payments.map { Spend(it.payee, it.category, it.rupees * 100, input.today) }
        // The state after each payment gives the water level it should settle at.
        val steps = spends.indices.map { i -> monthState(before.copy(spends = before.spends + spends.take(i + 1))) }
        input = before.copy(spends = before.spends + spends)
        animator.show(content())
        val start = monthState(before)
        shownRoomPaise = start.roomPaise
        val total = payments.sumOf { it.rupees }
        slip = if (payments.size == 1) {
            Slip("${rupeeText(total)} · ${payments[0].payee}", 0f, fallMillis(total.toDouble()), falls = true)
        } else {
            Slip("${payments.size} payments, ${rupeeText(total)}", 0f, LINE_MILLIS, falls = false)
        }
        animator.drop(
            fromLevel = start.waterLevel.toFloat(),
            rupees = payments.map { it.rupees.toDouble() },
            levels = steps.map { it.waterLevel.toFloat() },
            onLand = { haptic(Haptic.LIGHT) },
            onWaterMoves = { i -> countTo(steps[i].roomPaise) },
        )
        remember()
        stir()
    }

    private fun rupeeText(rupees: Long) = rupees(rupees * 100)

    private fun countTo(paise: Long) {
        if (reducedMotion) {
            count = null
            shownRoomPaise = paise
        } else {
            count = Count(shownRoomPaise, paise)
        }
    }

    fun choose(next: SampleScenario) {
        sheet = null
        finishAnimations()
        scenario = next
        input = next.input
        keptCuts.keys.forEach { animator.keepPlan(it.name, kept = false) }
        keptCuts = emptyMap()
        pulling = null
        slots = assignSlots(month)
        animator.show(content())
        showPlanBand(null)
        countTo(month.roomPaise)
        remember()
        stir()
    }

    fun useReducedMotion(on: Boolean) {
        reducedMotion = on
        animator.reducedMotion = on
        if (on) {
            finishAnimations()
            secondLine = 1f
        }
        stir()
    }

    fun useBatterySaver(on: Boolean) {
        animator.calmWater = on
        if (on) animator.tilt = 0f
        stir()
    }

    fun useLight(minute: Int?) {
        lightMinute = minute
        stir()
    }

    fun tilt(lean: Float) {
        if (reducedMotion || animator.calmWater) return
        if (abs(lean - lastLean) > 0.04f) {
            lastLean = lean
            stir()
        }
        animator.tilt = lean
    }

    private var lastLean = 0f

    /** Starts or continues a pull. Returns false while planning is not available. */
    fun pull(category: Category, percent: Int): Boolean {
        val plan = month.planCut(category, percent) ?: return false
        if (pulling?.category == category && pulling?.percent != percent) haptic(Haptic.TICK)
        pulling = plan
        showPlanBand(plan)
        stir()
        return true
    }

    fun keepPull() {
        val plan = pulling ?: return
        keptCuts = if (plan.percent == 0) keptCuts - plan.category else keptCuts + (plan.category to plan.percent)
        animator.keepPlan(plan.category.name, kept = plan.percent > 0)
        if (plan.percent > 0) haptic(Haptic.CLICK)
        endPull()
    }

    fun cancelPull() = endPull()

    private fun endPull() {
        pulling = null
        showPlanBand(null)
        stir()
    }

    /** The lighter band adds up every kept plan, with [live] in place of the same category's. */
    private fun showPlanBand(live: CutPlan?) {
        val active = plans.values.filter { it.category != live?.category } + listOfNotNull(live)
        val band = active.sumOf { it.bandLevel }.toFloat()
        for (category in Category.entries) {
            val percent = if (category == live?.category) live.percent else keptCuts[category] ?: 0
            animator.plan(category.name, percent / 100f, band)
        }
    }

    /** Spending counted against a plan since the day it was made, which is today in the sample. */
    fun usedOfPlan(category: Category): Long =
        todaysPayments.filter { it.category == category && !it.oneTime }.sumOf { it.paise }

    fun floatLabelGoesRight(category: Category) = Layout.labelGoesRight(slots[category] ?: 0)

    private fun assignSlots(state: MonthState): Map<Category, Int> {
        // Larger amounts hang lower when the month's places are given out.
        val bySize = state.categories.map { it.category }.reversed()
        return (bySize + Category.entries.filterNot { it in bySize }).mapIndexed { i, c -> c to i }.toMap()
    }

    private fun content(): SceneContent {
        val state = month
        val largest = state.categories.maxOfOrNull { it.spentPaise } ?: 0
        return SceneContent(
            level = state.waterLevel.toFloat(),
            paceLevel = state.paceLevel.toFloat(),
            lamps = state.festivals.take(3).map {
                LampItem(
                    id = it.name,
                    daysAway = ChronoUnit.DAYS.between(state.today, it.date).toInt(),
                    flameHeight = Layout.flameHeight(it.setAsidePaise, it.targetPaise),
                )
            },
            boats = if (state.categories.isEmpty()) emptyList() else listOf(BoatItem("sample")),
            floats = state.categories.map {
                FloatItem(it.category.name, slots.getValue(it.category), Layout.floatRadius(it.spentPaise, largest))
            },
        )
    }

    private companion object {
        val cameraCurve = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
        const val CAMERA_MILLIS = 900f
        const val RISE_MILLIS = 700f
        const val FADE_MILLIS = 150f
        const val MIN_DIVE_MILLIS = 250f
        const val COUNT_MILLIS = 600f
        const val LINE_MILLIS = 3000f
        const val IDLE_SECONDS = 10f
    }
}
