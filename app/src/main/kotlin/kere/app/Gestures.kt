package kere.app

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kere.scene.Dive
import kotlin.math.abs
import kotlin.math.roundToInt

private const val HOLD_MILLIS = 200L
private const val WATER_HOLD_MILLIS = 500L
private const val CANCEL_DP_PER_SECOND = 800f
private val PULL_TRAVEL = 160.dp

/** A pull of 0 to 160 dp is a cut of 0% to 100%, in steps of 5%. */
fun cutPercent(pulledDp: Float): Int = ((pulledDp / PULL_TRAVEL.value).coerceIn(0f, 1f) * 20).roundToInt() * 5

/**
 * Every touch on the scene: swipe between layers, hold and pull a float, hold the water, or tap.
 * A drag that starts on a float before 200 ms is a swipe. A second finger cancels.
 */
fun Modifier.lakeGestures(lake: LakeController, hits: HitMap): Modifier = pointerInput(lake, hits) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val layer = lake.layer
        val target = hits.find(down.position, layer, smallest = 48.dp.toPx())
        lake.touchStarted()
        try {
            val hold = if (target?.category != null) HOLD_MILLIS else WATER_HOLD_MILLIS
            when (val start = waitForStart(down.id, down.position, hold)) {
                Start.Tap -> {
                    lake.finishAnimations()
                    if (target != null) lake.sheet = target.sheet
                }
                Start.Held -> when {
                    target?.category != null -> pullFloat(lake, target, down.id, down.position)
                    // Everything below the sky at the Surface is water or the stone around it.
                    target == null && layer == Layer.SURFACE && down.position.y > size.height * 0.4f -> {
                        lake.sheet = Sheet.Today
                        waitForRelease()
                    }
                }
                is Start.Drag -> dive(lake, layer, down.id, start.at)
                Start.Cancelled -> Unit
            }
        } finally {
            lake.touchEnded()
        }
    }
}

private sealed interface Start {
    data object Tap : Start
    data object Held : Start
    data object Cancelled : Start
    data class Drag(val at: Offset) : Start
}

private fun PointerEvent.hasSecondFinger() = changes.count { it.pressed } > 1

private suspend fun AwaitPointerEventScope.waitForStart(id: PointerId, from: Offset, hold: Long): Start =
    withTimeoutOrNull(hold) {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == id }
            if (change == null || event.hasSecondFinger() || change.isConsumed) return@withTimeoutOrNull Start.Cancelled
            if (!change.pressed) return@withTimeoutOrNull Start.Tap
            val moved = change.position - from
            if (moved.getDistance() > viewConfiguration.touchSlop) {
                return@withTimeoutOrNull if (abs(moved.y) > abs(moved.x)) Start.Drag(change.position) else Start.Cancelled
            }
        }
        @Suppress("UNREACHABLE_CODE")
        Start.Cancelled
    } ?: Start.Held

private suspend fun AwaitPointerEventScope.waitForRelease() {
    while (awaitPointerEvent().changes.any { it.pressed }) Unit
}

private suspend fun AwaitPointerEventScope.dive(lake: LakeController, from: Layer, id: PointerId, start: Offset) {
    val fullTravel = size.height * Dive.TRAVEL
    val speed = VelocityTracker()
    var last = start.y
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == id }
        if (change == null || event.hasSecondFinger()) return lake.goTo(from)
        speed.addPosition(change.uptimeMillis, change.position)
        if (!change.pressed) {
            val upSpeed = -speed.calculateVelocity().y / density
            return lake.releaseDive(from, (start.y - change.position.y) / fullTravel, upSpeed)
        }
        lake.dragDive((last - change.position.y) / fullTravel)
        last = change.position.y
        change.consume()
    }
}

private suspend fun AwaitPointerEventScope.pullFloat(lake: LakeController, target: SceneObject, id: PointerId, start: Offset) {
    val category = target.category ?: return
    if (!lake.pull(category, lake.plans[category]?.percent ?: 0)) {
        lake.sheet = target.sheet
        return waitForRelease()
    }
    val already = (lake.plans[category]?.percent ?: 0) / 100f * PULL_TRAVEL.value
    val speed = VelocityTracker()
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == id }
        if (change == null || event.hasSecondFinger()) return lake.cancelPull()
        speed.addPosition(change.uptimeMillis, change.position)
        if (!change.pressed) {
            val upSpeed = -speed.calculateVelocity().y / density
            return if (upSpeed > CANCEL_DP_PER_SECOND) lake.cancelPull() else lake.keepPull()
        }
        lake.pull(category, cutPercent(already + (change.position.y - start.y) / density))
        change.consume()
    }
}
