package kere.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale
import kere.money.Category
import kere.money.Festival
import kere.money.rupees
import kere.scene.Dive
import kere.scene.Layout as SceneLayout
import kere.scene.SceneAnimator
import kere.scene.Vec3
import kere.scene.lerp
import kere.scene.project
import kere.scene.ramp
import kotlin.math.roundToInt

/** One thing in the scene that has words beside it and can be opened. */
class SceneObject(
    val layer: Layer,
    val title: String,
    val amount: String,
    val spoken: String,
    val sheet: Sheet,
    val category: Category? = null,
)

private val dayAndMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

fun Festival.title() = "$name, ${date.format(dayAndMonth)}"
fun Festival.progress() = "${rupees(setAsidePaise)} of ${rupees(targetPaise)}"

/** Objects in the order a screen reader visits them: by layer, then by amount. */
fun sceneObjects(lake: LakeController): List<SceneObject> {
    val month = lake.month
    val lamps = month.festivals.take(3).map {
        SceneObject(Layer.SURFACE, it.title(), it.progress(), "${it.title()}. ${it.progress()} set aside", Sheet.Lamp(it.name))
    }
    val boats = List(lake.frame.boats.size) {
        SceneObject(Layer.SURFACE, "", SampleQuestion.OBJECT_LABEL, "Question. ${SampleQuestion.TEXT}", Sheet.Boat)
    }
    val floats = month.categories.map {
        val plan = lake.plans[it.category]
        val used = plan?.let { p -> "${rupees(lake.usedOfPlan(it.category))} of ${rupees(p.plannedPaise)} used" }
        SceneObject(
            Layer.SHALLOWS, it.category.label, rupees(it.spentPaise) + (used?.let { u -> "\n$u" } ?: ""),
            "${it.category.label}, ${rupees(it.spentPaise)} spent" + (used?.let { u -> ". Plan: $u" } ?: ""),
            Sheet.Float(it.category), it.category,
        )
    }
    return lamps + boats + floats
}

/** Where each object was last drawn, so that touches can find it. Written during layout. */
class HitMap {
    private val areas = ArrayList<Pair<SceneObject, List<Rect>>>()

    fun clear() = areas.clear()

    fun add(item: SceneObject, shape: Rect, label: Rect) {
        areas += item to listOf(shape, label)
    }

    fun find(at: Offset, layer: Layer, smallest: Float): SceneObject? = areas
        .filter { (item, rects) -> item.layer == layer && rects.any { it.grownTo(smallest).contains(at) } }
        .minByOrNull { (_, rects) -> rects.minOf { (it.center - at).getDistance() } }
        ?.first

    private fun Rect.grownTo(smallest: Float): Rect {
        val x = maxOf(0f, smallest - width) / 2
        val y = maxOf(0f, smallest - height) / 2
        return Rect(left - x, top - y, right + x, bottom + y)
    }
}

/** Words that follow their objects. Text is never drawn inside the 3D. */
@Composable
fun ObjectLabels(lake: LakeController, hits: HitMap, modifier: Modifier) {
    val objects = sceneObjects(lake)
    Layout(
        modifier = modifier,
        content = {
            objects.forEachIndexed { i, item ->
                Column(
                    Modifier
                        .graphicsLayer {
                            alpha = when (item.layer) {
                                Layer.SURFACE -> Dive.surfaceLabels(lake.dive) * lake.secondLine
                                Layer.SHALLOWS -> Dive.shallowsLabels(lake.dive)
                            }
                        }
                        // Words on the lake need the plain water colour behind them to stay readable.
                        .then(if (item.layer == Layer.SURFACE) Modifier.background(Ground.teal).padding(horizontal = 6.dp, vertical = 2.dp) else Modifier)
                        .clearAndSetSemantics {
                            if (item.layer != lake.layer) {
                                hideFromAccessibility()
                            } else {
                                contentDescription = spoken(item.spoken)
                                role = Role.Button
                                traversalIndex = 10f + i
                                onClick("open") {
                                    lake.sheet = item.sheet
                                    true
                                }
                            }
                        },
                ) {
                    if (item.title.isNotEmpty()) PlainText(item.title, Type.label, Ground.plaster)
                    val (amount, used) = item.amount.split("\n").let { it[0] to it.getOrNull(1) }
                    PlainText(amount, if (item.layer == Layer.SURFACE) Type.strongBody else Type.objectNumber, Ground.plaster)
                    if (used != null) PlainText(used, Type.label, Ground.mist)
                }
            }
            if (lake.month.poolPaise > 0) WaterLevelLabel(lake)
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val labels = measurables.map { it.measure(Constraints(maxWidth = (width * 0.52f).toInt())) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            // Reading the frame here moves labels without composing them again.
            val frame = lake.frame
            fun shapeOf(centre: Vec3, radius: Float): Rect {
                val at = frame.camera.project(centre, width / height)
                return Rect(Offset(at.x * width, at.y * height), radius * at.metre * height)
            }
            val shapes = objects.map { item ->
                when (val sheet = item.sheet) {
                    is Sheet.Lamp -> frame.lamps.find { it.id == sheet.name }?.let { shapeOf(it.position + Vec3(0f, 0.08f, 0f), 0.22f) }
                    is Sheet.Float -> frame.floats.find { it.id == sheet.category.name }?.let { shapeOf(it.centre, it.radius) }
                    Sheet.Boat -> frame.boats.firstOrNull()?.let { shapeOf(it.position + Vec3(0f, 0.1f, 0f), 0.2f) }
                    else -> null
                } ?: Rect.Zero
            }
            val gap = 8.dp.toPx()
            val wanted = objects.indices.map { i ->
                val (shape, label) = shapes[i] to labels[i]
                val category = objects[i].category
                // A planned float hangs lower and has a third line, so its words start higher.
                val lift = if (category != null && category in lake.plans) 12.dp.toPx() else 0f
                when {
                    category == null -> LabelBox(shape.center.x - label.width / 2f, shape.bottom + gap / 2, label.width.toFloat(), label.height.toFloat())
                    lake.floatLabelGoesRight(category) ->
                        LabelBox(shape.right + gap, shape.center.y - label.height / 2f - lift, label.width.toFloat(), label.height.toFloat())
                    else -> LabelBox(shape.left - gap - label.width, shape.center.y - label.height / 2f - lift, label.width.toFloat(), label.height.toFloat())
                }
            }
            // Under the bright front edge of the water, or above it when the water is too shallow.
            fun percentBox(label: Placeable): LabelBox {
                fun frontEdge(y: Float) = frame.camera.project(Vec3(0f, y, SceneLayout.TANK_FRONT), width / height).y * height
                val edge = frontEdge(SceneLayout.waterY(frame.level))
                val fits = frontEdge(SceneLayout.WATER_FLOOR) - edge > label.height + gap
                val top = if (fits) edge + gap / 2 else edge - gap / 2 - label.height
                return LabelBox(gap, top, label.width.toFloat(), label.height.toFloat())
            }
            hits.clear()
            for (layer in Layer.entries) {
                val members = objects.indices.filter { objects[it].layer == layer }
                val percent = if (layer == Layer.SURFACE) labels.getOrNull(objects.size) else null
                val boxes = members.map { wanted[it] } + listOfNotNull(percent?.let { percentBox(it) })
                separateLabels(boxes, width, gap, gap).forEachIndexed { k, box ->
                    if (k == members.size) {
                        percent?.place(box.left.roundToInt(), box.top.roundToInt())
                        return@forEachIndexed
                    }
                    val i = members[k]
                    labels[i].place(box.left.roundToInt(), box.top.roundToInt())
                    hits.add(objects[i], shapes[i], Rect(box.left, box.top, box.right, box.bottom))
                }
            }
        }
    }
}

@Composable
private fun WaterLevelLabel(lake: LakeController) {
    val percent = (lake.month.waterLevel * 100).roundToInt()
    Box(
        Modifier
            .graphicsLayer { alpha = Dive.surfaceLabels(lake.dive) * lake.secondLine }
            .background(Ground.teal)
            .padding(horizontal = 6.dp)
            .clearAndSetSemantics {
                if (lake.layer == Layer.SURFACE) {
                    contentDescription = "Water level $percent percent"
                    traversalIndex = 40f
                } else {
                    hideFromAccessibility()
                }
            },
    ) { PlainText("$percent%", Type.strongBody, Ground.plaster) }
}

/** A payment on a slip of paper. A single one shrinks into the drop that falls. */
@Composable
fun SlipLabel(lake: LakeController, modifier: Modifier) {
    val slip = lake.slip ?: return
    Layout(
        modifier = modifier,
        content = {
            Box(
                Modifier
                    .graphicsLayer {
                        val now = lake.slip ?: return@graphicsLayer
                        if (now.falls && !lake.reducedMotion) {
                            val t = ramp(now.ageMillis, 0f, now.lifeMillis * 0.55f)
                            val scale = lerp(1f, 0.05f, t * t)
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - ramp(t, 0.8f, 1f)
                            transformOrigin = TransformOrigin.Center
                        } else {
                            alpha = ramp(now.ageMillis, 0f, 160f) * (1 - ramp(now.ageMillis, now.lifeMillis - 160f, now.lifeMillis))
                        }
                    }
                    .background(Ground.plaster)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .semantics { contentDescription = spoken(slip.text) },
            ) { PlainText(slip.text, Type.strongBody, Ground.ink) }
        },
    ) { measurables, constraints ->
        val label = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val aspect = constraints.maxWidth.toFloat() / constraints.maxHeight
            val at = SceneLayout.surfaceCamera.project(Vec3(SceneAnimator.DROP_X, SceneAnimator.DROP_TOP, SceneAnimator.DROP_Z), aspect)
            val x = (at.x * constraints.maxWidth - label.width / 2f).coerceIn(8.dp.toPx(), constraints.maxWidth - label.width - 8.dp.toPx())
            label.place(x.roundToInt(), (at.y * constraints.maxHeight - label.height / 2f).roundToInt())
        }
    }
}

/** The labels as rows, for large text. */
@Composable
fun ObjectList(lake: LakeController) {
    val onSurface = lake.layer == Layer.SURFACE
    val ground = if (onSurface) Ground.teal else Ground.shallow
    Column(Modifier.fillMaxWidth().background(ground).padding(horizontal = 20.dp, vertical = 8.dp)) {
        lake.slip?.let { PlainText(it.text, Type.strongBody, Ground.plaster) }
        sceneObjects(lake).filter { it.layer == lake.layer }.forEach { item ->
            Column(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(onClickLabel = "open", role = Role.Button) { lake.sheet = item.sheet }
                    .padding(vertical = 8.dp)
                    .clearAndSetSemantics {
                        contentDescription = spoken(item.spoken)
                        role = Role.Button
                        onClick("open") {
                            lake.sheet = item.sheet
                            true
                        }
                    },
            ) {
                if (item.title.isNotEmpty()) PlainText(item.title, Type.body, Ground.plaster)
                item.amount.split("\n").forEach { PlainText(it, Type.objectNumber, Ground.plaster) }
            }
        }
    }
}

@Composable
fun LayerRow(lake: LakeController, modifier: Modifier) {
    Row(modifier) {
        Layer.entries.forEachIndexed { i, layer ->
            val current = lake.layer == layer
            Box(
                Modifier.weight(1f).heightIn(min = 56.dp)
                    .selectable(current, role = Role.Tab) {
                        lake.finishAnimations()
                        lake.goTo(layer)
                    }
                    .semantics { traversalIndex = 100f + i }
                    .drawBehind {
                        // The current layer has a line as well as brighter text.
                        if (current) drawRect(Ground.plaster, Offset(size.width * 0.35f, 0f), Size(size.width * 0.3f, 2.dp.toPx()))
                    },
                contentAlignment = Alignment.Center,
            ) { PlainText(layer.label, Type.label, if (current) Ground.plaster else Ground.mist) }
        }
    }
}
