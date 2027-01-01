package kere.app.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FloatExponentialDecaySpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kere.app.KereModel
import kere.app.MapAt
import kere.app.Panel
import kere.app.ui.Hint
import kere.app.ui.Ink
import kere.app.ui.LocalCalm
import kere.app.ui.MainButton
import kere.app.ui.Soft
import kere.app.ui.T
import kere.app.ui.Type
import kere.app.ui.colour
import kere.app.ui.press
import kere.money.Category
import kere.money.Place
import kere.money.Store
import kere.money.count
import kere.money.describe
import kere.money.rupees
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// ── The maths. Nothing here draws. ──

/** A map picture is 256 dp wide at its own zoom. */
private const val TILE = 256.0
private const val MIN_ZOOM = 3.0
private const val MAX_ZOOM = 18.0

/** One place is shown about this close. */
private const val PLACE_ZOOM = 16.0

/** All places are never shown closer than this, even when there is only one. */
private const val ALL_ZOOM = 15.0

/** A position on the Web Mercator square: 0,0 is the top-left corner of the world and 1,1 the bottom-right. */
internal data class WorldPoint(val x: Double, val y: Double)

internal fun worldPoint(lat: Double, lon: Double): WorldPoint {
    val s = sin(Math.toRadians(lat.coerceIn(-85.0511, 85.0511)))
    return WorldPoint((lon + 180.0) / 360.0, 0.5 - ln((1 + s) / (1 - s)) / (4 * PI))
}

/** One map picture. Zoom 0 is the whole world on one tile, and each zoom after it has twice as many across. */
internal data class TileKey(val z: Int, val x: Int, val y: Int) {
    fun url(pattern: String): String = pattern.replace("{z}", "$z").replace("{x}", "$x").replace("{y}", "$y")

    /** The tile [up] zooms further out that holds this one. */
    fun parent(up: Int) = TileKey(z - up, x shr up, y shr up)

    /** The part of that parent's picture, [side] pixels wide, that shows this tile. */
    fun within(up: Int, side: Int): IntRect {
        val part = max(1, side shr up)
        return IntRect(IntOffset(((x - (x shr up shl up)) * side) shr up, ((y - (y shr up shl up)) * side) shr up), IntSize(part, part))
    }
}

/** What the map shows: the world point in the middle of the screen, and the zoom. Lengths on screen are in dp. */
internal data class MapView(val x: Double, val y: Double, val zoom: Double) {
    /** The width of the whole world in dp at this zoom. */
    val world: Double get() = TILE * 2.0.pow(zoom)

    /** The zoom of the pictures to draw, so each is shown between 0.7 and 1.4 times its size. */
    val tileZoom: Int get() = zoom.roundToInt().coerceIn(MIN_ZOOM.toInt(), MAX_ZOOM.toInt())

    fun screenX(p: WorldPoint, width: Double): Double = (p.x - x) * world + width / 2
    fun screenY(p: WorldPoint, height: Double): Double = (p.y - y) * world + height / 2

    fun movedBy(dx: Double, dy: Double) = MapView((x - dx / world).coerceIn(0.0, 1.0), (y - dy / world).coerceIn(0.0, 1.0), zoom)

    /** Another zoom, with the point under ([fx], [fy]) staying where it is on a screen of this size. */
    fun zoomedTo(to: Double, fx: Double, fy: Double, width: Double, height: Double): MapView {
        val next = to.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val after = TILE * 2.0.pow(next)
        val ox = fx - width / 2
        val oy = fy - height / 2
        return MapView((x + ox / world - ox / after).coerceIn(0.0, 1.0), (y + oy / world - oy / after).coerceIn(0.0, 1.0), next)
    }

    /** The tiles that cover a screen of this size, those nearest the middle first. */
    fun tiles(width: Double, height: Double): List<TileKey> {
        val z = tileZoom
        val n = 1 shl z
        val side = world / n
        val left = x * world - width / 2
        val top = y * world - height / 2
        val across = max(0, floor(left / side).toInt())..min(n - 1, floor((left + width) / side).toInt())
        val down = max(0, floor(top / side).toInt())..min(n - 1, floor((top + height) / side).toInt())
        return across.flatMap { tx -> down.map { ty -> TileKey(z, tx, ty) } }.sortedBy { (it.x + 0.5 - x * n).pow(2) + (it.y + 0.5 - y * n).pow(2) }
    }

    /**
     * The view part of the way ([t] from 0 to 1) to [goal]. The end that is zoomed further out sets the path,
     * so the place being left or reached stays in sight all the way.
     */
    fun towards(goal: MapView, t: Double): MapView {
        val now = MapView(x, y, zoom + (goal.zoom - zoom) * t)
        val k = if (goal.zoom >= zoom) -world * (1 - t) / now.world else goal.world * t / now.world
        val from = if (goal.zoom >= zoom) goal else this
        return MapView(from.x + (goal.x - x) * k, from.y + (goal.y - y) * k, now.zoom)
    }
}

/** Dp kept free around the pins, for the pin itself and the label beside it. */
internal class Edges(val left: Double, val top: Double, val right: Double, val bottom: Double)

private val INDIA = worldPoint(22.0, 79.0).let { MapView(it.x, it.y, 4.0) }
private val PIN_ROOM = Edges(left = 36.0, top = 72.0, right = 130.0, bottom = 36.0)

/** The view that shows every point with [room] to spare, never closer than [closest]. Without points it shows India. */
internal fun fitView(points: List<WorldPoint>, width: Double, height: Double, room: Edges, closest: Double): MapView {
    if (points.isEmpty()) return INDIA
    val x0 = points.minOf { it.x }
    val x1 = points.maxOf { it.x }
    val y0 = points.minOf { it.y }
    val y1 = points.maxOf { it.y }
    val free = max(48.0, width - room.left - room.right) to max(48.0, height - room.top - room.bottom)
    val zoom = min(closest, min(log2(free.first / (TILE * max(x1 - x0, 1e-12))), log2(free.second / (TILE * max(y1 - y0, 1e-12))))).coerceIn(MIN_ZOOM, MAX_ZOOM)
    val world = TILE * 2.0.pow(zoom)
    return MapView((x0 + x1) / 2 + (room.right - room.left) / 2 / world, (y0 + y1) / 2 + (room.bottom - room.top) / 2 / world, zoom)
}

/** How a falling pin looks at one moment: how far above its place in dp, how squashed, and how solid. */
internal class Pose(val lift: Float, val wide: Float, val tall: Float, val alpha: Float)

/** The fall of a pin: time from 0 to 1, height above its place in dp, width and height as a share of its own. */
private val DROP = listOf(
    floatArrayOf(0f, 340f, 0.9f, 1.12f), floatArrayOf(0.12f, 300f, 0.9f, 1.12f), floatArrayOf(0.5f, 0f, 1f, 1f), floatArrayOf(0.58f, 0f, 1.22f, 0.74f),
    floatArrayOf(0.74f, 15f, 0.95f, 1.07f), floatArrayOf(0.88f, 0f, 1.07f, 0.93f), floatArrayOf(1f, 0f, 1f, 1f),
)

/** A pin falls, squashes as it lands, bounces once and settles. */
internal fun pinPose(time: Float): Pose {
    val t = time.coerceIn(0f, 1f)
    val i = DROP.indexOfFirst { it[0] > t }.takeIf { it > 0 } ?: DROP.lastIndex
    val a = DROP[i - 1]
    val b = DROP[i]
    val part = (t - a[0]) / (b[0] - a[0])
    // Anything on its way down speeds up. Everything else slows into place.
    val eased = if (i <= 2 || i == 5) part * part else 1f - (1f - part) * (1f - part)
    fun mix(k: Int) = a[k] + (b[k] - a[k]) * eased
    return Pose(mix(1), mix(2), mix(3), (t / 0.12f).coerceAtMost(1f))
}

// ── What is on the map ──

/** One pin: where it stands, what its label says, and what a screen reader says. [placeId] is set when tapping it looks closer. */
private class Pin(val id: String, val at: WorldPoint, val text: String, val sub: String, val colour: Color, val say: String, val placeId: Long? = null)

/** The two lines on top and the pins, for all places or for one. */
private class MapContent(val title: String, val sub: String, val pins: List<Pin>)

/** The colour of what is paid for most often at a place. */
private fun Store.colourAt(place: Place): Color = (usualAt(place.id) ?: Category.UNCATEGORISED).colour()

/** One pin for each place that has a position and was paid at this month. The sums are the ones "By place" lists. */
private fun allPlaces(m: KereModel): MapContent {
    val paid = m.monthSpending().groupBy { it.placeId }
    var total = 0L
    val pins = m.store.places.mapNotNull { place ->
        val here = paid[place.id] ?: return@mapNotNull null
        val at = worldPoint(place.lat ?: return@mapNotNull null, place.lon ?: return@mapNotNull null)
        val spent = here.sumOf { it.paise }
        total += spent
        Pin("place ${place.id}", at, rupees(spent), "", m.store.colourAt(place), "${m.store.describe(place)}, ${rupees(spent)}", place.id)
    }
    return MapContent("Where you paid", if (pins.isEmpty()) "No places this month yet" else "${rupees(total)} at ${count(pins.size, "place")}", pins.sortedBy { it.at.y })
}

/** One pin for each payee paid at a place this month. When the exact positions are gone, the place itself gets the pin. */
private fun onePlace(m: KereModel, place: Place): MapContent {
    val here = m.paymentsAt(place.id)
    val name = m.store.describe(place)
    val spent = rupees(here.sumOf { it.paise })
    val payees = here.filter { it.spot != null }.groupBy { it.payee }.map { (payee, all) ->
        val at = worldPoint(all.mapNotNull { it.spot?.lat }.average(), all.mapNotNull { it.spot?.lon }.average())
        val sum = rupees(all.sumOf { it.paise })
        Pin("payee $payee", at, payee, sum, all.first().category.colour(), "$payee, $sum")
    }
    val lat = place.lat
    val lon = place.lon
    val sum = if (here.isEmpty()) "" else spent
    val own = if (lat != null && lon != null) listOf(Pin("place ${place.id}", worldPoint(lat, lon), name, sum, m.store.colourAt(place), listOf(name, sum).filter { it.isNotEmpty() }.joinToString())) else emptyList()
    val sub = if (here.isEmpty()) "Nothing paid here this month" else "$spent in ${count(here.size, "payment")}"
    return MapContent(name, sub, payees.ifEmpty { own }.sortedBy { it.at.y })
}

// ── Map pictures ──

private const val MOST_TILES = 60
private const val AT_ONCE = 4
private const val RETRY_MS = 12_000L
private val GROUND = Color(0xFFF3F2EE)

/** Fetches map pictures, four at a time, and keeps the most recently drawn ones in memory. */
private class TileStore(private val scope: CoroutineScope, private val pattern: String, private val fetch: (String) -> ByteArray?) {
    private val pictures = LinkedHashMap<TileKey, ImageBitmap>(MOST_TILES * 2, 0.75f, true)
    private val loading = HashMap<TileKey, Job>()
    private val failedAt = HashMap<TileKey, Long>()
    private val gate = Semaphore(AT_ONCE)
    private var wanted: List<TileKey> = emptyList()
    private var arrived by mutableIntStateOf(0)

    /** True when nothing on screen could be fetched, so there is no map to draw. */
    var stuck by mutableStateOf(false)
        private set

    /** Read while drawing, so that a picture which arrives later draws the map again. */
    fun watch(): Int = arrived

    operator fun get(key: TileKey): ImageBitmap? = pictures[key]

    /** A loaded picture from further out that covers this tile, with the part of it to stretch. */
    fun standIn(key: TileKey): Pair<ImageBitmap, IntRect>? {
        for (up in 1..min(key.z, 6)) {
            val picture = pictures[key.parent(up)] ?: continue
            return picture to key.within(up, picture.width)
        }
        return null
    }

    /** Says which tiles the screen needs now. Fetches for tiles that have left the screen are dropped. */
    fun want(keys: List<TileKey>, again: Boolean = false) {
        wanted = keys
        loading.keys.filter { it !in keys }.forEach { loading.remove(it)?.cancel() }
        val now = System.nanoTime() / 1_000_000
        for (key in keys) {
            val failedLately = !again && failedAt[key]?.let { now - it < RETRY_MS } == true
            if (!pictures.containsKey(key) && key !in loading && !failedLately) loading[key] = scope.launch { load(key) }
        }
        review()
    }

    /** Tries once more for everything on screen. */
    fun retry() = want(wanted, again = true)

    private suspend fun load(key: TileKey) {
        val picture = gate.withPermit {
            withContext(Dispatchers.IO) { runCatching { fetch(key.url(pattern))?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }.getOrNull() }
        }
        loading.remove(key)
        if (picture == null) failedAt[key] = System.nanoTime() / 1_000_000
        else {
            failedAt.remove(key)
            pictures[key] = picture
            forgetOldest()
            arrived++
        }
        review()
    }

    private fun forgetOldest() {
        val keep = max(MOST_TILES, wanted.size * 2)
        val oldest = pictures.keys.iterator()
        while (pictures.size > keep && oldest.hasNext()) if (oldest.next() !in wanted) oldest.remove()
    }

    private fun review() {
        val nothingToDraw = wanted.isNotEmpty() && wanted.none { pictures.containsKey(it) || standIn(it) != null }
        stuck = nothingToDraw && wanted.any { it in failedAt } && (stuck || loading.isEmpty())
    }
}

/** Draws the ground, then every tile on screen: its own picture, or until that arrives a stretched one from another zoom. */
private fun DrawScope.drawTiles(view: MapView, tiles: TileStore) {
    drawRect(GROUND)
    tiles.watch()
    val d = density.toDouble()
    val width = size.width / d
    val height = size.height / d
    val side = view.world / (1 shl view.tileZoom)
    val left = view.x * view.world - width / 2
    val top = view.y * view.world - height / 2
    for (key in view.tiles(width, height)) {
        val x0 = ((key.x * side - left) * d).roundToInt()
        val y0 = ((key.y * side - top) * d).roundToInt()
        val span = IntSize((((key.x + 1) * side - left) * d).roundToInt() - x0, (((key.y + 1) * side - top) * d).roundToInt() - y0)
        val own = tiles[key]
        if (own != null) drawImage(own, dstOffset = IntOffset(x0, y0), dstSize = span)
        else {
            tiles.standIn(key)?.let { (picture, part) -> drawImage(picture, part.topLeft, part.size, IntOffset(x0, y0), span) }
            drawCloser(key, tiles, x0, y0, span)
        }
    }
}

/** After zooming out, the four sharper pictures of a tile may still be in memory. Each covers a quarter of it. */
private fun DrawScope.drawCloser(key: TileKey, tiles: TileStore, x0: Int, y0: Int, span: IntSize) {
    val half = IntSize(span.width / 2, span.height / 2)
    for (i in 0..3) {
        val picture = tiles[TileKey(key.z + 1, key.x * 2 + i % 2, key.y * 2 + i / 2)] ?: continue
        val size = IntSize(if (i % 2 == 0) half.width else span.width - half.width, if (i / 2 == 0) half.height else span.height - half.height)
        drawImage(picture, dstOffset = IntOffset(x0 + half.width * (i % 2), y0 + half.height * (i / 2)), dstSize = size)
    }
}

// ── The camera ──

/** Holds the view and the size of the map, and moves the view: at once under a finger, or gliding to a new one. */
private class MapCamera(private val scope: CoroutineScope) {
    var view by mutableStateOf(INDIA)
        private set

    /** The size of the map on screen in dp. */
    var width by mutableDoubleStateOf(0.0)
    var height by mutableDoubleStateOf(0.0)
    private var motion: Job? = null

    fun stop() {
        motion?.cancel()
        motion = null
    }

    fun jumpTo(goal: MapView) {
        stop()
        view = goal
    }

    /** Follows fingers: [dx] and [dy] of movement, and a pinch of [factor] around ([fx], [fy]). */
    fun drag(dx: Double, dy: Double, factor: Double, fx: Double, fy: Double) {
        val moved = view.movedBy(dx, dy)
        view = moved.zoomedTo(moved.zoom + log2(factor), fx, fy, width, height)
    }

    fun glideTo(goal: MapView, calm: Boolean, millis: Int = 520) {
        stop()
        val from = view
        if (calm) view = goal
        else motion = scope.launch { animate(0f, 1f, animationSpec = tween(millis)) { t, _ -> view = from.towards(goal, t.toDouble()) } }
    }

    /** One step closer or further away, around a point on the screen. */
    fun zoomBy(steps: Double, fx: Double, fy: Double, calm: Boolean) = glideTo(view.zoomedTo(view.zoom + steps, fx, fy, width, height), calm, 260)

    /** Lets the map run on after a flick and slow to a stop. Speeds are in dp a second. */
    fun coast(vx: Double, vy: Double) {
        stop()
        val speed = hypot(vx, vy)
        motion = scope.launch {
            var gone = 0f
            animateDecay(0f, speed.toFloat(), FloatExponentialDecaySpec(frictionMultiplier = 1.4f)) { far, _ ->
                view = view.movedBy((far - gone) * vx / speed, (far - gone) * vy / speed)
                gone = far
            }
        }
    }
}

/** Drag to move, pinch or double tap to zoom, flick to let the map run on. A finger on the map stops any movement. */
private fun Modifier.mapGestures(camera: MapCamera, calm: Boolean): Modifier = this
    .pointerInput(calm) { detectTapGestures(onDoubleTap = { camera.zoomBy(1.0, (it.x / density).toDouble(), (it.y / density).toDouble(), calm) }) }
    .pointerInput(Unit) {
        detectTransformGestures { centre, pan, zoom, _ ->
            camera.drag((pan.x / density).toDouble(), (pan.y / density).toDouble(), zoom.toDouble(), (centre.x / density).toDouble(), (centre.y / density).toDouble())
        }
    }
    .pointerInput(calm) {
        awaitEachGesture {
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(awaitFirstDown(requireUnconsumed = false))
            camera.stop()
            var oneFinger = true
            do {
                val event = awaitPointerEvent()
                if (event.changes.size > 1) oneFinger = false
                tracker.addPointerInputChange(event.changes.first())
            } while (event.changes.any { it.pressed })
            val speed = tracker.calculateVelocity()
            if (oneFinger && !calm && hypot(speed.x, speed.y) > 300 * density) camera.coast((speed.x / density).toDouble(), (speed.y / density).toDouble())
        }
    }

// ── The screen ──

private val PIN_BOX = 48.dp
private val TAG_SHAPE = RoundedCornerShape(14.dp)
private val TOOLS_SHAPE = RoundedCornerShape(24.dp)
private val TAG_TEXT = Type.label.copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight(700), fontFeatureSettings = "tnum")
private val TAG_SMALL = Type.hint.copy(fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight(600))

/** How long a pin takes from the start of its fall until its ring has faded, in milliseconds. */
private const val DROP_MS = 1010f
private const val FALL_MS = 760f

/** The outline of a pin, 34 wide and 44 tall, with its tip at 17, 42.5. */
private val PIN_SHAPE = Path().apply {
    moveTo(17f, 42.5f)
    cubicTo(8f, 31.5f, 2f, 24.5f, 2f, 16.5f)
    arcTo(Rect(2f, 1.5f, 32f, 31.5f), 180f, 180f, false)
    cubicTo(32f, 24.5f, 26f, 31.5f, 17f, 42.5f)
    close()
}

/** Screen 19: a street map with a pin for each place, or for each payee at one place. */
@Composable
fun MapScreen(m: KereModel, at: MapAt) {
    val place = m.store.place(at.placeId)
    val content = remember(m.store.payments, m.store.places, place?.id, m.today) { if (place != null) onePlace(m, place) else allPlaces(m) }
    val calm = LocalCalm.current
    val scope = rememberCoroutineScope()
    val camera = remember { MapCamera(scope) }
    val tiles = remember(m.store.settings.tileUrl) { TileStore(scope, m.store.settings.tileUrl, m.device::tile) }
    val points by rememberUpdatedState(content.pins.map { it.at })
    val closest by rememberUpdatedState(if (place != null) PLACE_ZOOM else ALL_ZOOM)
    fun fitted() = fitView(points, camera.width, camera.height, PIN_ROOM, closest)

    var fittedFor by remember { mutableStateOf(place?.id) }
    LaunchedEffect(place?.id) {
        if (fittedFor != place?.id) {
            fittedFor = place?.id
            camera.glideTo(fitted(), calm)
        }
    }
    LaunchedEffect(tiles) { snapshotFlow { if (camera.width > 0) camera.view.tiles(camera.width, camera.height) else emptyList() }.collect { tiles.want(it) } }
    LaunchedEffect(tiles) {
        while (true) {
            delay(RETRY_MS)
            if (tiles.stuck) tiles.retry()
        }
    }

    Column(
        Modifier.fillMaxSize().background(Ink.paper).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars)),
    ) {
        MapHeader(m, content.title, content.sub)
        val density = LocalDensity.current.density
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged {
                val first = camera.width == 0.0
                camera.width = it.width / density.toDouble()
                camera.height = it.height / density.toDouble()
                if (first && it.width > 0) camera.jumpTo(fitted())
            }.mapGestures(camera, calm),
        ) {
            Canvas(Modifier.matchParentSize().semantics { contentDescription = "Map of where you paid" }) { drawTiles(camera.view, tiles) }
            key(place?.id) { Pins(content.pins, camera) { m.map = MapAt(it, false) } }
            if (tiles.stuck) MapNotice("The map needs a connection. Your places are in the list.", Modifier.align(Alignment.TopCenter))
            T(
                "© OpenStreetMap", TAG_SMALL,
                Modifier.align(Alignment.BottomStart).padding(6.dp).background(Color(0xD9FFFFFF), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            MapTools(
                Modifier.align(Alignment.BottomEnd),
                onZoom = { camera.zoomBy(it, camera.width / 2, camera.height / 2, calm) },
                onAll = { if (place != null) m.map = MapAt(null, false) else camera.glideTo(fitted(), calm) },
            )
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp)) {
            if (place != null) MainButton("See payments") {
                m.map = null
                m.show(Panel.PlaceAt(place.id))
            } else Hint(if (content.pins.isEmpty()) "Places appear here after you pay somewhere. Online payments have no place." else "Tap a pin to look closer. Online payments have no place.")
        }
    }
}

/** Back, a title and a line under it, as on every full page. */
@Composable
private fun MapHeader(m: KereModel, title: String, sub: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(start = 8.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(48.dp).press("Back") { m.onBack() }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(27.dp)) {
                stroke(Ink.ink, 14.9f, 4.8f, 7.7f, 12f)
                stroke(Ink.ink, 7.7f, 12f, 14.9f, 19.2f)
            }
        }
        Column(Modifier.weight(1f)) {
            T(title, Type.title, Modifier.semantics { heading() })
            T(sub, Type.label, color = Ink.soft)
        }
    }
}

/** A line of an icon drawn on a grid 24 wide. */
private fun DrawScope.stroke(colour: Color, x1: Float, y1: Float, x2: Float, y2: Float) {
    val u = size.width / 24f
    drawLine(colour, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 2.3.dp.toPx(), StrokeCap.Round)
}

/** Only the pins that are there when the map opens, or when it changes between all places and one, drop in. */
@Composable
private fun Pins(pins: List<Pin>, camera: MapCamera, onPick: (Long) -> Unit) {
    val turn = remember { pins.mapIndexed { i, pin -> pin.id to i }.toMap() }
    pins.forEachIndexed { i, pin -> key(pin.id) { PinMark(pin, camera, turn[pin.id], pins.take(i), pin.placeId?.let { id -> { onPick(id) } }) } }
}

/** A pin with its label. It follows the map without being composed again. [turn] is its place in the line of falling pins. */
@Composable
private fun PinMark(pin: Pin, camera: MapCamera, turn: Int?, earlier: List<Pin>, onClick: (() -> Unit)?) {
    val calm = LocalCalm.current
    val clock = remember { Animatable(if (calm || turn == null) DROP_MS else 0f) }
    LaunchedEffect(Unit) {
        if (clock.value < DROP_MS) clock.animateTo(DROP_MS, tween(DROP_MS.toInt(), delayMillis = 120 + 110 * (turn ?: 0), easing = LinearEasing))
    }
    val density = LocalDensity.current.density
    var tagWidth by remember { mutableIntStateOf(0) }
    // The label moves to the left when the right side would leave the screen.
    val onLeft by remember(pin.at, earlier) {
        derivedStateOf {
            val x = camera.view.screenX(pin.at, camera.width)
            val reach = 19 + tagWidth / density
            // It also moves when a pin drawn before this one stands so close that the two labels would cover each other.
            val y = camera.view.screenY(pin.at, camera.height)
            val crowded = earlier.any { other ->
                val dx = x - camera.view.screenX(other.at, camera.width)
                dx > -24 && dx < reach + 24 && kotlin.math.abs(y - camera.view.screenY(other.at, camera.height)) < 40
            }
            (x + reach > camera.width || crowded) && x - reach >= 0
        }
    }
    val tap = if (onClick != null) Modifier.press(onClick = onClick) else Modifier
    Row(
        Modifier.graphicsLayer {
            val half = PIN_BOX.toPx() / 2
            translationX = (camera.view.screenX(pin.at, camera.width) * density).toFloat() - (if (onLeft) size.width - half else half)
            translationY = (camera.view.screenY(pin.at, camera.height) * density).toFloat() - size.height + 2.dp.toPx()
        }.then(tap).clearAndSetSemantics { contentDescription = pin.say },
        verticalAlignment = Alignment.Bottom,
    ) {
        if (onLeft) PinTag(pin, clock, left = true) { tagWidth = it }
        PinBody(pin.colour, clock)
        if (!onLeft) PinTag(pin, clock, left = false) { tagWidth = it }
    }
}

/** The pin itself, 48 dp square with its tip 2 dp above the bottom edge, and the ring it pushes out as it lands. */
@Composable
private fun PinBody(colour: Color, clock: Animatable<Float, *>) {
    Box(
        Modifier.size(PIN_BOX).drawBehind {
            val t = (clock.value - 390f) / 620f
            if (t > 0f && t < 1f) {
                val out = 1f - (1f - t) * (1f - t)
                val wide = 68.dp.toPx() * (0.1f + 0.9f * out)
                drawOval(colour.copy(alpha = 0.55f * (1f - out)), Offset(center.x - wide / 2, size.height - 2.dp.toPx() - wide / 4), Size(wide, wide / 2))
            }
        },
    ) {
        Canvas(
            Modifier.matchParentSize().graphicsLayer {
                val pose = pinPose(clock.value / FALL_MS)
                translationY = -pose.lift.dp.toPx()
                scaleX = pose.wide
                scaleY = pose.tall
                alpha = pose.alpha
                transformOrigin = TransformOrigin(0.5f, 0.96f)
            },
        ) {
            val u = 1.dp.toPx()
            withTransform({ translate(7 * u, 3.5f * u); scale(u, u, Offset.Zero) }) {
                translate(0f, 1.5f) { drawPath(PIN_SHAPE, Color(0x33000000)) }
                drawPath(PIN_SHAPE, colour)
                drawPath(PIN_SHAPE, Color.White, style = Stroke(2.4f))
                drawCircle(Color.White, 5.6f, Offset(17f, 16.5f))
            }
        }
    }
}

/** The white label beside a pin. It pops out of the pin once that has landed. */
@Composable
private fun RowScope.PinTag(pin: Pin, clock: Animatable<Float, *>, left: Boolean, onWidth: (Int) -> Unit) {
    Column(
        Modifier.align(Alignment.Top).padding(top = 4.dp).offset(x = if (left) 5.dp else (-5).dp).onSizeChanged { onWidth(it.width) }
            .graphicsLayer {
                val t = ((clock.value - 560f) / 260f).coerceIn(0f, 1f)
                val out = 1f + 2.7f * (t - 1f) * (t - 1f) * (t - 1f) + 1.7f * (t - 1f) * (t - 1f)
                alpha = t
                translationX = (if (left) 10 else -10).dp.toPx() * (1f - out)
                scaleX = 0.7f + 0.3f * out
                scaleY = scaleX
                transformOrigin = TransformOrigin(if (left) 1f else 0f, 0.5f)
            }
            .shadow(3.dp, TAG_SHAPE).background(Color.White, TAG_SHAPE).widthIn(max = 170.dp).padding(start = 8.dp, end = 9.dp, top = 4.dp, bottom = 3.dp),
    ) {
        T(pin.text, TAG_TEXT)
        if (pin.sub.isNotEmpty()) T(pin.sub, TAG_SMALL)
    }
}

@Composable
private fun MapNotice(text: String, modifier: Modifier) {
    T(
        text, Type.label,
        modifier.padding(16.dp).shadow(3.dp, Soft).background(Color.White, Soft).padding(horizontal = 16.dp, vertical = 11.dp).semantics { liveRegion = LiveRegionMode.Polite },
        align = TextAlign.Center,
    )
}

/** Closer, further away and "show all", for anyone who does not pinch. */
@Composable
private fun MapTools(modifier: Modifier, onZoom: (Double) -> Unit, onAll: () -> Unit) {
    Column(modifier.padding(end = 10.dp, bottom = 12.dp).shadow(3.dp, TOOLS_SHAPE).background(Color.White, TOOLS_SHAPE)) {
        MapTool("Zoom in", { onZoom(1.0) }) {
            stroke(Ink.ink, 12f, 5f, 12f, 19f)
            stroke(Ink.ink, 5f, 12f, 19f, 12f)
        }
        MapTool("Zoom out", { onZoom(-1.0) }) { stroke(Ink.ink, 5f, 12f, 19f, 12f) }
        MapTool("Show every pin", onAll) {
            for ((x, y) in listOf(4f to 4f, 20f to 4f, 20f to 20f, 4f to 20f)) {
                stroke(Ink.ink, x, y, if (x < 12f) x + 5f else x - 5f, y)
                stroke(Ink.ink, x, y, x, if (y < 12f) y + 5f else y - 5f)
            }
            drawCircle(Ink.ink, size.width * 2.2f / 24f, center)
        }
    }
}

@Composable
private fun MapTool(label: String, onClick: () -> Unit, icon: DrawScope.() -> Unit) {
    Box(Modifier.size(48.dp).press(label, onClick = onClick), contentAlignment = Alignment.Center) { Canvas(Modifier.size(24.dp)) { icon() } }
}
