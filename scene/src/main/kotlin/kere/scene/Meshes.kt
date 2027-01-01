package kere.scene

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Triangles with one normal per vertex. Positions and normals hold x, y, z in turn. */
class Mesh(val positions: FloatArray, val normals: FloatArray, val indices: IntArray) {
    val vertexCount get() = positions.size / 3
    val triangleCount get() = indices.size / 3

    fun minimum(axis: Int) = (axis until positions.size step 3).minOf { positions[it] }
    fun maximum(axis: Int) = (axis until positions.size step 3).maxOf { positions[it] }
}

private class MeshBuilder {
    private val positions = ArrayList<Float>()
    private val normals = ArrayList<Float>()
    private val indices = ArrayList<Int>()

    val next get() = positions.size / 3

    fun vertex(p: Vec3, n: Vec3 = Vec3(0f, 1f, 0f)) {
        positions += listOf(p.x, p.y, p.z)
        normals += listOf(n.x, n.y, n.z)
    }

    fun triangle(a: Int, b: Int, c: Int) {
        indices += listOf(a, b, c)
    }

    fun quad(a: Int, b: Int, c: Int, d: Int) {
        triangle(a, b, c)
        triangle(a, c, d)
    }

    fun add(mesh: Mesh, offset: Vec3 = Vec3(0f, 0f, 0f)) {
        val base = next
        for (i in 0 until mesh.vertexCount) {
            vertex(mesh.positions.vec(i) + offset, mesh.normals.vec(i))
        }
        mesh.indices.forEach { indices += base + it }
    }

    fun build() = Mesh(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())

    /** Replaces normals with the average of the faces that meet at each position. */
    fun buildSmooth(): Mesh {
        val mesh = build()
        val sums = HashMap<Triple<Int, Int, Int>, Vec3>()
        fun key(i: Int) = mesh.positions.vec(i).let {
            Triple((it.x * 5000).toInt(), (it.y * 5000).toInt(), (it.z * 5000).toInt())
        }
        for (t in mesh.indices.indices step 3) {
            val (a, b, c) = Triple(mesh.indices[t], mesh.indices[t + 1], mesh.indices[t + 2])
            val pa = mesh.positions.vec(a)
            val face = (mesh.positions.vec(b) - pa) cross (mesh.positions.vec(c) - pa)
            for (i in intArrayOf(a, b, c)) sums.merge(key(i), face) { x, y -> x + y }
        }
        for (i in 0 until mesh.vertexCount) {
            val n = (sums[key(i)] ?: Vec3(0f, 1f, 0f)).normalized()
            mesh.normals[3 * i] = n.x
            mesh.normals[3 * i + 1] = n.y
            mesh.normals[3 * i + 2] = n.z
        }
        return mesh
    }
}

private fun FloatArray.vec(i: Int) = Vec3(this[3 * i], this[3 * i + 1], this[3 * i + 2])

private fun hash(x: Int, y: Int, z: Int): Float {
    var h = x * 374761393 + y * 668265263 + z * 1274126177
    h = (h xor (h ushr 13)) * 1103515245
    return ((h xor (h ushr 16)) and 0xFFFF) / 65535f * 2 - 1
}

private fun noise(p: Vec3): Float {
    val (x, y, z) = Triple(floor(p.x).toInt(), floor(p.y).toInt(), floor(p.z).toInt())
    val (u, v, w) = Triple(smooth(p.x - x), smooth(p.y - y), smooth(p.z - z))
    fun edge(dy: Int, dz: Int) = lerp(hash(x, y + dy, z + dz), hash(x + 1, y + dy, z + dz), u)
    return lerp(lerp(edge(0, 0), edge(1, 0), v), lerp(edge(0, 1), edge(1, 1), v), w)
}

object Meshes {
    /** A stone block with softened edges and slightly uneven faces. */
    private fun block(min: Vec3, max: Vec3, cells: Triple<Int, Int, Int>, round: Float, wear: Float): Mesh {
        val builder = MeshBuilder()
        val size = max - min
        fun place(u: Float, v: Float, w: Float): Vec3 {
            val p = Vec3(min.x + size.x * u, min.y + size.y * v, min.z + size.z * w)
            val inner = Vec3(
                p.x.coerceIn(min.x + round, max.x - round),
                p.y.coerceIn(min.y + round, max.y - round),
                p.z.coerceIn(min.z + round, max.z - round),
            )
            val out = p - inner
            val length = sqrt(out dot out)
            val rounded = if (length < 1e-6f) p else inner + out * (round / length)
            val bump = wear * (noise(rounded * 2.3f) + 0.5f * noise(rounded * 6.1f))
            return Vec3(rounded.x + bump * 0.4f, rounded.y + bump, rounded.z + bump * 0.4f)
        }
        // Rows near the edges keep the rounding tight however long the block is.
        fun steps(cells: Int, length: Float): List<Float> {
            val edge = (round / length).coerceAtMost(0.3f)
            val middle = (0..cells).map { lerp(edge, 1 - edge, it / cells.toFloat()) }
            return listOf(0f, edge * 0.35f) + middle + listOf(1 - edge * 0.35f, 1f)
        }
        val xs = steps(cells.first, size.x)
        val ys = steps(cells.second, size.y)
        val zs = steps(cells.third, size.z)
        fun face(us: List<Float>, vs: List<Float>, flip: Boolean, at: (Float, Float) -> Vec3) {
            val base = builder.next
            for (v in vs) for (u in us) builder.vertex(at(u, v))
            for (j in 0 until vs.size - 1) for (i in 0 until us.size - 1) {
                val a = base + j * us.size + i
                if (flip) builder.quad(a, a + us.size, a + us.size + 1, a + 1)
                else builder.quad(a, a + 1, a + us.size + 1, a + us.size)
            }
        }
        face(xs, ys, false) { u, v -> place(u, v, 1f) }
        face(xs, zs, true) { u, w -> place(u, 1f, w) }
        face(zs, ys, false) { w, v -> place(0f, v, w) }
        face(zs, ys, true) { w, v -> place(1f, v, w) }
        return builder.buildSmooth()
    }

    /** Four granite steps on the right, laid as separate stones with fine joints. */
    fun steps(): Mesh {
        val builder = MeshBuilder()
        val risers = floatArrayOf(0.40f, 0.57f, 0.74f, 0.91f)
        for (step in 0 until Layout.STEP_COUNT) {
            // The top step has a low kerb, so a full lake with its small waves never spills over.
            val kerb = if (step == Layout.STEP_COUNT - 1) 0.035f else 0f
            val top = Layout.WATER_FLOOR + Layout.STEP_RISE * (step + 1) + kerb
            var z = Layout.TANK_FRONT + 0.02f
            var stone = 0
            while (z > -24f) {
                val length = (1.0f + 0.25f * hash(step, stone, 3)) * (1 + stone * 0.45f)
                val detail = stone < 3
                builder.add(
                    block(
                        min = Vec3(risers[step], Layout.TANK_FLOOR, z - length + 0.012f),
                        max = Vec3(if (step == 3) 3.5f else risers[step] + 0.3f, top, z),
                        cells = if (detail) Triple(4, 4, 9) else Triple(2, 2, 5),
                        round = 0.022f,
                        wear = if (detail) 0.008f else 0.006f,
                    ),
                )
                z -= length
                stone++
            }
        }
        return builder.build()
    }

    fun tankFloor() = block(
        Vec3(-FAR_HALF_WIDTH, Layout.TANK_FLOOR - 1.2f, -24f), Vec3(FAR_HALF_WIDTH, Layout.WATER_FLOOR, Layout.TANK_FRONT + 0.02f),
        Triple(16, 2, 16), 0.02f, 0.006f,
    )

    /** Reaches past both edges of the widest scene, the short one shown above large text. */
    private const val FAR_HALF_WIDTH = 24f

    /** The opposite bank: low stone terraces and one small open pavilion. */
    fun farBank(): Mesh {
        val builder = MeshBuilder()
        for (step in 0..3) {
            builder.add(
                block(
                    Vec3(-FAR_HALF_WIDTH, -1.3f, -32f), Vec3(FAR_HALF_WIDTH, 0.18f + 0.26f * step, -24f - 0.9f * step),
                    Triple(28, 1, 2), 0.05f, 0.03f,
                ),
            )
        }
        val (x, y, z) = Triple(-2.9f, 0.9f, -28f)
        fun box(a: Vec3, b: Vec3) = builder.add(block(Vec3(x, y, z) + a, Vec3(x, y, z) + b, Triple(2, 2, 2), 0.03f, 0.01f))
        for (px in floatArrayOf(-0.75f, -0.25f, 0.25f, 0.75f)) {
            box(Vec3(px - 0.06f, 0f, 0f), Vec3(px + 0.06f, 0.75f, 0.14f))
        }
        box(Vec3(-1.0f, 0.72f, -0.5f), Vec3(1.0f, 0.86f, 0.3f))
        box(Vec3(-0.75f, 0.84f, -0.4f), Vec3(0.75f, 0.98f, 0.2f))
        box(Vec3(-0.45f, 0.96f, -0.3f), Vec3(0.45f, 1.12f, 0.1f))
        return builder.build()
    }

    /** Spins a profile of (radius, height) points, listed from bottom to top. */
    private fun lathe(profile: List<Pair<Float, Float>>, sides: Int, pinch: (Float) -> Float = { 1f }): Mesh {
        val builder = MeshBuilder()
        for ((radius, height) in profile) for (s in 0..sides) {
            val a = 2 * PI.toFloat() * (s % sides) / sides
            val r = radius * pinch(a)
            builder.vertex(Vec3(r * cos(a), height, r * sin(a)))
        }
        for (j in 0 until profile.size - 1) for (i in 0 until sides) {
            val a = j * (sides + 1) + i
            builder.quad(a, a + sides + 1, a + sides + 2, a + 1)
        }
        return builder.buildSmooth()
    }

    /** A hand-thrown clay float of radius 1, with a small neck for its cord. */
    fun clayFloat(): Mesh {
        val body = (0..20).map { i ->
            val a = PI.toFloat() * (-0.5f + 0.93f * i / 20f)
            val radius = cos(a).coerceAtLeast(0.001f).pow(0.92f)
            val ridge = 1f + 0.006f * sin(i * 2.1f)
            radius * ridge to sin(a) * 0.94f
        }
        val neck = listOf(0.17f to 0.95f, 0.15f to 1.02f, 0.20f to 1.07f, 0.20f to 1.11f, 0.13f to 1.14f, 0.001f to 1.14f)
        return lathe(body + neck, 36)
    }

    /** A cord of radius 1 from y = 0 to y = 1. */
    fun cord() = lathe((0..8).map { 1f to it / 8f }, 8)

    fun sphere() = lathe(
        (0..14).map { val a = PI.toFloat() * (it / 14f - 0.5f); cos(a).coerceAtLeast(0.0005f) to sin(a) },
        20,
    )

    /** The plaster ring that marks a kept plan. Radius 1 around the y axis. */
    fun ring(): Mesh = lathe(
        (0..12).map { val a = -2 * PI.toFloat() * it / 12f + PI.toFloat(); 1f + 0.28f * cos(a) to 0.28f * sin(a) }.reversed(),
        28,
    )

    /** A small clay lamp about 1 wide, pinched towards its spout at +x. */
    fun lampBowl(): Mesh {
        val spout = { a: Float -> 1f + 0.38f * maxOf(0f, cos(a)).pow(7) }
        return lathe(
            listOf(
                0.001f to 0f, 0.24f to 0f, 0.28f to 0.03f, 0.40f to 0.13f, 0.48f to 0.25f, 0.50f to 0.30f,
                0.47f to 0.315f, 0.43f to 0.28f, 0.34f to 0.20f, 0.001f to 0.18f,
            ),
            40, spout,
        )
    }

    /** The round leaf under a lamp, about 2 wide, with a notch and a raised rim. */
    fun leaf() = lathe(
        listOf(0.001f to -0.02f, 0.5f to -0.015f, 0.92f to 0.02f, 1.0f to 0.07f, 0.97f to 0.085f, 0.90f to 0.04f, 0.5f to 0.01f, 0.001f to 0.0f),
        48,
    ) { a -> 1f - 0.55f * maxOf(0f, 1f - abs(a - PI.toFloat()) / 0.16f) }

    /** A folded paper boat 2 long, with flat facets so every crease shows. */
    fun paperBoat(): Mesh {
        val builder = MeshBuilder()
        fun facet(vararg p: Vec3) {
            for (flip in booleanArrayOf(false, true)) {
                val points = if (flip) p.reversed() else p.toList()
                val n = ((points[1] - points[0]) cross (points[2] - points[0])).normalized()
                val base = builder.next
                points.forEach { builder.vertex(it + n * 0.006f, n) }
                for (i in 1 until points.size - 1) builder.triangle(base, base + i, base + i + 1)
            }
        }
        for (side in floatArrayOf(-1f, 1f)) {
            val bow = Vec3(1.0f, 0.46f, 0f)
            val stern = Vec3(-1.0f, 0.46f, 0f)
            val keelBow = Vec3(0.52f, 0f, 0f)
            val keelStern = Vec3(-0.52f, 0f, 0f)
            val rim = Vec3(0f, 0.36f, 0.42f * side)
            val middle = Vec3(0f, 0f, 0.13f * side)
            facet(bow, rim, middle, keelBow)
            facet(stern, rim, middle, keelStern)
            val peak = Vec3(0f, 0.98f, 0f)
            val foot = Vec3(0f, 0.20f, 0.17f * side)
            facet(peak, Vec3(0.50f, 0.26f, 0f), foot)
            facet(peak, Vec3(-0.50f, 0.26f, 0f), foot)
        }
        return builder.build()
    }

    /** The flat top of the water. y is 1, which the material turns into the water height. */
    fun waterTop(): Mesh {
        val builder = MeshBuilder()
        val columns = 52
        val rows = 60
        for (j in 0..rows) for (i in 0..columns) {
            val u = i / columns.toFloat() * 2 - 1
            val v = j / rows.toFloat()
            val away = v.pow(2.2f)
            val halfWidth = lerp(9f, FAR_HALF_WIDTH, away)
            builder.vertex(Vec3(halfWidth * (0.18f * u + 0.82f * u * u * u), 1f, Layout.TANK_FRONT - 24.4f * away))
        }
        for (j in 0 until rows) for (i in 0 until columns) {
            val a = j * (columns + 1) + i
            builder.quad(a, a + 1, a + columns + 2, a + columns + 1)
        }
        return builder.build()
    }

    /** The cut front face of the water. y runs from 0 at the floor to 1 at the surface. */
    fun waterFront(): Mesh {
        val builder = MeshBuilder()
        val columns = 120
        for (j in 0..1) for (i in 0..columns) {
            builder.vertex(Vec3(lerp(-4.5f, 4.5f, i / columns.toFloat()), j.toFloat(), Layout.TANK_FRONT), Vec3(0f, 0f, 1f))
        }
        for (i in 0 until columns) builder.quad(i, i + 1, i + columns + 2, i + columns + 1)
        return builder.build()
    }

    /** A flat square from -1 to 1 facing +z. */
    fun quad(): Mesh {
        val n = Vec3(0f, 0f, 1f)
        val builder = MeshBuilder()
        for ((x, y) in listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)) builder.vertex(Vec3(x, y, 0f), n)
        builder.quad(0, 1, 2, 3)
        return builder.build()
    }
}

/** Every shape in the scene. Slow to build, so make it away from the main thread. */
class SceneMeshes {
    val steps = Meshes.steps()
    val tankFloor = Meshes.tankFloor()
    val farBank = Meshes.farBank()
    val waterTop = Meshes.waterTop()
    val waterFront = Meshes.waterFront()
    val clayFloat = Meshes.clayFloat()
    val cord = Meshes.cord()
    val ring = Meshes.ring()
    val sphere = Meshes.sphere()
    val lampBowl = Meshes.lampBowl()
    val leaf = Meshes.leaf()
    val paperBoat = Meshes.paperBoat()
    val quad = Meshes.quad()
}
