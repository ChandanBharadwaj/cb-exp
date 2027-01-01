package kere.scene

import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The lake, as Filament objects. It only draws what a [FrameState] says and has no Android code,
 * so it can be rendered off screen in a test.
 */
class KereScene(private val engine: Engine, shapes: SceneMeshes, private val loadMaterial: (String) -> ByteBuffer) {
    val view: View = engine.createView()
    private val scene: Scene = engine.createScene()
    private val cameraEntity = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private val sun = EntityManager.get().create()
    private val toneMapper = ToneMapper.Linear()
    private val grading: ColorGrading = ColorGrading.Builder().toneMapper(toneMapper).build(engine)
    private val ambient: IndirectLight

    private val materials = HashMap<String, Material>()
    private val instances = ArrayList<MaterialInstance>()
    private val meshes = ArrayList<GpuMesh>()
    private val entities = ArrayList<Int>()
    private var aspect = 0.5f

    private val stone = mesh(shapes.steps)
    private val clayFloat = mesh(shapes.clayFloat)
    private val cord = mesh(shapes.cord)
    private val ring = mesh(shapes.ring)
    private val sphere = mesh(shapes.sphere)
    private val lampBowl = mesh(shapes.lampBowl)
    private val leaf = mesh(shapes.leaf)
    private val boat = mesh(shapes.paperBoat)
    private val quad = mesh(shapes.quad)

    private val waterParts: List<MaterialInstance>
    private val band: Part
    private val meniscus: Part
    private val lamps: List<LampParts>
    private val boats: List<Part>
    private val floats: List<FloatParts>
    private val drops: List<Part>

    private class GpuMesh(val vertices: VertexBuffer, val indices: IndexBuffer, val bounds: Box)
    private inner class Part(val entity: Int, val material: MaterialInstance) {
        private var shown = false

        fun place(matrix: FloatArray) {
            val transforms = engine.transformManager
            transforms.setTransform(transforms.getInstance(entity), matrix)
            if (!shown) scene.addEntity(entity)
            shown = true
        }

        fun hide() {
            if (shown) scene.remove(entity)
            shown = false
        }
    }
    private class LampParts(val bowl: Part, val leaf: Part, val flame: Part)
    private class FloatParts(val body: Part, val cord: Part, val ring: Part)

    /** Triangles sent to the phone with every object in view. */
    var triangleCount = 0
        private set

    init {
        view.scene = scene
        view.camera = camera
        view.colorGrading = grading
        view.antiAliasing = View.AntiAliasing.NONE
        view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply {
            enabled = true
            sampleCount = 4
        }
        view.setShadowingEnabled(true)
        // Colours are authored directly in display light, so exposure stays at 1.
        camera.setExposure(1f)

        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .direction(0.72f, -0.52f, -0.42f)
            .castShadows(true)
            .build(engine, sun)
        scene.addEntity(sun)

        val harmonics = skyHarmonics()
        ambient = IndirectLight.Builder().radiance(3, harmonics).intensity(1f).build(engine)
        scene.indirectLight = ambient

        backdrop()
        fixedStone(shapes)
        waterParts = listOf(
            water(mesh(shapes.waterTop), part = 0f, priority = 5),
            water(mesh(shapes.waterFront), part = 1f, priority = 6),
        )
        band = part(mesh(shapes.waterFront), waterMaterial(2f), priority = 7)
        lamps = List(3) { i ->
            LampParts(
                bowl = part(lampBowl, clay(CLAY_COLOUR, 0.9f, rings = 0.4f)),
                leaf = part(leaf, clay(LEAF_COLOUR, 0.6f)),
                flame = part(quad, instance("flame").apply {
                    colour("colour", Palette.marigold)
                    setParameter("seed", i * 2.4f)
                }, priority = 7, shadows = false),
            )
        }
        boats = List(3) { part(boat, clay(Palette.plaster, 0.95f)) }
        floats = List(MAX_FLOATS) {
            FloatParts(
                body = part(clayFloat, clay(FLOAT_COLOUR, 0.92f, rings = 1f, underwater = true)),
                cord = part(cord, clay(CORD_COLOUR, 1f, underwater = true), shadows = false),
                ring = part(ring, clay(Palette.plaster, 0.9f, underwater = true)),
            )
        }
        drops = List(MAX_DROPS) { part(sphere, clay(lerp(Palette.teal, Palette.plaster, 0.25f), 0.25f), shadows = false) }
        meniscus = part(quad, instance("meniscus").apply { colour("bright", lerp(Palette.sand, Palette.plaster, 0.5f)) }, priority = 7, shadows = false)
    }

    fun resize(width: Int, height: Int) {
        view.viewport = Viewport(0, 0, width, height)
        aspect = width.toFloat() / height
    }

    fun apply(frame: FrameState) {
        val pose = frame.camera
        camera.setProjection(pose.verticalFovDegrees.toDouble(), aspect.toDouble(), 0.1, 60.0, Camera.Fov.VERTICAL)
        camera.lookAt(
            pose.position.x.toDouble(), pose.position.y.toDouble(), pose.position.z.toDouble(),
            pose.target.x.toDouble(), pose.target.y.toDouble(), pose.target.z.toDouble(),
            0.0, 1.0, 0.0,
        )
        applyGlobals(frame)
        applyLight(frame)
        lamps.forEachIndexed { i, parts -> placeLamp(parts, frame.lamps.getOrNull(i)) }
        boats.forEachIndexed { i, part ->
            val at = frame.boats.getOrNull(i)
            if (at == null) part.hide() else part.place(matrix(at.position, 0.25f, turn = at.turn, roll = at.roll))
        }
        floats.forEachIndexed { i, parts -> placeFloat(parts, frame.floats.getOrNull(i)) }
        drops.forEachIndexed { i, part ->
            val at = frame.drops.getOrNull(i)
            if (at == null || at.radius < 0.001f) part.hide() else part.place(matrix(at.position, at.radius))
        }
        if (frame.bandLevel - frame.level > 0.0005f) band.place(IDENTITY) else band.hide()
        placeMeniscus(frame)
    }

    private fun applyGlobals(frame: FrameState) {
        val waterY = Layout.waterY(frame.level)
        val ripple = frame.ripple
        val light = frame.light.colour * frame.light.strength
        view.setMaterialGlobal(0, floatArrayOf(frame.waterline, frame.seconds, frame.tiltSlope, if (frame.flatWater) 0f else 1f))
        view.setMaterialGlobal(1, floatArrayOf(waterY, Layout.waterY(frame.paceLevel), Layout.waterY(frame.bandLevel), frame.mist))
        view.setMaterialGlobal(2, floatArrayOf(ripple?.x ?: 0f, ripple?.z ?: 0f, ripple?.progress ?: 0f, ripple?.radius ?: 0f))
        view.setMaterialGlobal(3, floatArrayOf(light.r, light.g, light.b, frame.underwaterLight))

        val glints = FloatArray(12)
        frame.lamps.take(3).forEachIndexed { i, lamp ->
            glints[4 * i] = lamp.position.x
            glints[4 * i + 1] = lamp.position.y + 0.25f
            glints[4 * i + 2] = lamp.position.z
            glints[4 * i + 3] = 0.5f + 2f * lamp.flameHeight
        }
        waterParts.first().setParameter("lamps", MaterialInstance.FloatElement.FLOAT4, glints, 0, 3)
        val empty = smooth(ramp(frame.level, 0f, 0.02f))
        waterParts.forEach { it.setParameter("opacity", empty) }
    }

    private fun applyLight(frame: FrameState) {
        val manager = engine.lightManager
        val instance = manager.getInstance(sun)
        val colour = lerp(frame.light.colour, UNDERWATER_LIGHT, frame.underwaterLight)
        manager.setColor(instance, colour.r, colour.g, colour.b)
        manager.setIntensity(instance, lerp(SUN * frame.light.strength, SUN * 0.9f, frame.underwaterLight))
        ambient.intensity = lerp(0.35f + 0.45f * frame.light.strength, 0.75f, frame.underwaterLight)
    }

    private fun placeLamp(parts: LampParts, lamp: PlacedLamp?) {
        if (lamp == null) {
            parts.bowl.hide()
            parts.leaf.hide()
            parts.flame.hide()
            return
        }
        val at = lamp.position
        parts.leaf.place(matrix(at + Vec3(0f, 0.015f, 0f), 0.34f, turn = 0.7f))
        parts.bowl.place(matrix(at + Vec3(0f, 0.02f, 0f), 0.40f, turn = -0.5f))
        // Light from the flame warms the bowl.
        val glow = Palette.marigold * (0.10f + 0.5f * lamp.flameHeight)
        parts.bowl.material.colour("glow", glow)
        parts.leaf.material.colour("glow", glow * 0.25f)
        parts.flame.material.setParameter("height", lamp.flameHeight)
        parts.flame.material.setParameter("centre", 0.16f, 0.14f + lamp.flameHeight / 2, 0.08f)
        parts.flame.place(matrix(at, 1f))
    }

    private fun placeFloat(parts: FloatParts, float: PlacedFloat?) {
        if (float == null || float.arrival <= 0.01f) {
            parts.body.hide()
            parts.cord.hide()
            parts.ring.hide()
            return
        }
        val top = float.centre + Vec3(0f, float.radius * 1.12f, 0f)
        for (part in listOf(parts.body, parts.cord, parts.ring)) part.material.setParameter("fade", float.arrival)
        parts.body.place(matrix(float.centre, float.radius, turn = float.centre.x * 3))
        parts.cord.place(matrix(top, Vec3(0.011f, 9f, 0.011f)))
        if (float.ring) parts.ring.place(matrix(top + Vec3(0f, 0.10f, 0f), 0.045f)) else parts.ring.hide()
    }

    /** A strip of water just in front of the camera. Looking through it bends the scene. */
    private fun placeMeniscus(frame: FrameState) {
        if (frame.waterline <= -0.1f || frame.waterline >= 1.1f) return meniscus.hide()
        val pose = frame.camera
        val forward = (pose.target - pose.position).normalized()
        val right = (forward cross Vec3(0f, 1f, 0f)).normalized()
        val up = right cross forward
        val halfHeight = tan(pose.verticalFovDegrees * PI.toFloat() / 360f)
        val centre = pose.position + forward + up * (halfHeight * (2 * frame.waterline - 1))
        val across = right * (halfHeight * aspect * 1.1f)
        val tall = up * (halfHeight * 0.09f)
        meniscus.place(
            floatArrayOf(
                across.x, across.y, across.z, 0f,
                tall.x, tall.y, tall.z, 0f,
                -forward.x, -forward.y, -forward.z, 0f,
                centre.x, centre.y, centre.z, 1f,
            ),
        )
    }

    private fun backdrop() {
        val material = instance("backdrop")
        material.colour("sky", Palette.sand)
        material.colour("waterTop", Palette.teal)
        material.colour("waterDeep", Palette.shallow)
        part(quad, material, priority = 0, shadows = false, culled = false).place(IDENTITY)
    }

    private fun fixedStone(shapes: SceneMeshes) {
        fun stoneMaterial(colour: Rgb, grain: Float, paceMark: Float, mist: Float) = instance("stone").apply {
            colour("colour", colour)
            colour("mistColour", Palette.sand)
            setParameter("grain", grain)
            setParameter("paceMark", paceMark)
            setParameter("distanceMist", mist)
        }
        part(stone, stoneMaterial(GRANITE, 1f, 1f, 0f)).place(IDENTITY)
        part(mesh(shapes.tankFloor), stoneMaterial(GRANITE * 0.8f, 0.6f, 0f, 0f)).place(IDENTITY)
        part(mesh(shapes.farBank), stoneMaterial(Palette.laterite * 0.45f, 0f, 0f, 0.30f), shadows = false).place(IDENTITY)
    }

    private fun waterMaterial(part: Float) = instance("water").apply {
        setParameter("part", part)
        setParameter("opacity", 1f)
        colour("sky", Palette.sand)
        colour("body", Palette.teal)
        colour("bodyDeep", Palette.shallow)
        colour("lampColour", Palette.marigold)
        setParameter("lamps", MaterialInstance.FloatElement.FLOAT4, FloatArray(12), 0, 3)
    }

    private fun water(mesh: GpuMesh, part: Float, priority: Int): MaterialInstance {
        val material = waterMaterial(part)
        part(mesh, material, priority, shadows = false).place(IDENTITY)
        return material
    }

    private fun clay(colour: Rgb, roughness: Float, rings: Float = 0f, underwater: Boolean = false) =
        instance("clay").apply {
            colour("colour", colour)
            setParameter("roughness", roughness)
            setParameter("rings", rings)
            setParameter("underwater", if (underwater) 1f else 0f)
            setParameter("glow", 0f, 0f, 0f)
            setParameter("fade", 1f)
        }

    private fun MaterialInstance.colour(name: String, value: Rgb) = setParameter(name, value.r, value.g, value.b)

    private fun instance(name: String): MaterialInstance {
        val material = materials.getOrPut(name) {
            val data = loadMaterial(name)
            Material.Builder().payload(data, data.remaining()).build(engine)
        }
        return material.createInstance().also { instances += it }
    }

    private fun part(
        mesh: GpuMesh,
        material: MaterialInstance,
        priority: Int = 4,
        shadows: Boolean = true,
        culled: Boolean = true,
    ): Part {
        val entity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, mesh.vertices, mesh.indices)
            .material(0, material)
            .boundingBox(mesh.bounds)
            .priority(priority)
            .culling(culled)
            .castShadows(shadows)
            .receiveShadows(shadows)
            .build(engine, entity)
        entities += entity
        triangleCount += mesh.indices.indexCount / 3
        return Part(entity, material)
    }

    private fun mesh(source: Mesh): GpuMesh {
        val stride = 7 * 4
        val data = ByteBuffer.allocateDirect(source.vertexCount * stride).order(ByteOrder.nativeOrder())
        for (i in 0 until source.vertexCount) {
            for (axis in 0..2) data.putFloat(source.positions[3 * i + axis])
            val n = Vec3(source.normals[3 * i], source.normals[3 * i + 1], source.normals[3 * i + 2])
            tangentFrame(n).forEach { data.putFloat(it) }
        }
        data.flip()
        val vertices = VertexBuffer.Builder()
            .vertexCount(source.vertexCount)
            .bufferCount(1)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, stride)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 0, VertexBuffer.AttributeType.FLOAT4, 12, stride)
            .build(engine)
        vertices.setBufferAt(engine, 0, data)

        val order = ByteBuffer.allocateDirect(source.indices.size * 4).order(ByteOrder.nativeOrder())
        source.indices.forEach { order.putInt(it) }
        order.flip()
        val indices = IndexBuffer.Builder()
            .indexCount(source.indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.UINT)
            .build(engine)
        indices.setBuffer(engine, order)

        val low = FloatArray(3) { source.minimum(it) }
        val high = FloatArray(3) { source.maximum(it) }
        // The water moves its own vertices, so its box covers the whole tank.
        if (high[1] - low[1] < 1.01f && high[1] == 1f) low[1] = -1.4f
        val bounds = Box(
            FloatArray(3) { (low[it] + high[it]) / 2 },
            FloatArray(3) { ((high[it] - low[it]) / 2).coerceAtLeast(0.01f) },
        )
        return GpuMesh(vertices, indices, bounds).also { meshes += it }
    }

    fun destroy() {
        entities.forEach { engine.destroyEntity(it) }
        engine.destroyEntity(sun)
        instances.forEach { engine.destroyMaterialInstance(it) }
        materials.values.forEach { engine.destroyMaterial(it) }
        meshes.forEach {
            engine.destroyVertexBuffer(it.vertices)
            engine.destroyIndexBuffer(it.indices)
        }
        engine.destroyIndirectLight(ambient)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyColorGrading(grading)
        engine.destroyCameraComponent(cameraEntity)
        val all = entities + sun + cameraEntity
        all.forEach { EntityManager.get().destroy(it) }
    }

    private companion object {
        const val SUN = 2.6f
        const val MAX_FLOATS = 7
        const val MAX_DROPS = 5
        val GRANITE = Rgb.hex(0xA3958A)
        val CLAY_COLOUR = Rgb.hex(0xA85B3C)
        val FLOAT_COLOUR = Rgb.hex(0xD58E68)
        val LEAF_COLOUR = Rgb.hex(0x35563F)
        val CORD_COLOUR = Rgb.hex(0xB9A98C)
        val UNDERWATER_LIGHT = Rgb.hex(0xD5F0EE)
        val IDENTITY = matrix(Vec3(0f, 0f, 0f), 1f)

        fun matrix(at: Vec3, scale: Float, turn: Float = 0f, roll: Float = 0f) =
            matrix(at, Vec3(scale, scale, scale), turn, roll)

        /** Scale, then [turn] about y, then [roll] about z, then move. Column-major. */
        fun matrix(at: Vec3, scale: Vec3, turn: Float = 0f, roll: Float = 0f): FloatArray {
            val (ct, st) = cos(turn) to sin(turn)
            val (cr, sr) = cos(roll) to sin(roll)
            return floatArrayOf(
                cr * ct * scale.x, sr * ct * scale.x, -st * scale.x, 0f,
                -sr * scale.y, cr * scale.y, 0f, 0f,
                cr * st * scale.z, sr * st * scale.z, ct * scale.z, 0f,
                at.x, at.y, at.z, 1f,
            )
        }

        /** The quaternion Filament expects: it turns +z onto the normal. */
        fun tangentFrame(n: Vec3): FloatArray {
            if (n.z < -0.9999f) return floatArrayOf(1f, 0f, 0f, 1e-4f)
            val w = 1 + n.z
            val length = sqrt(n.x * n.x + n.y * n.y + w * w)
            return floatArrayOf(-n.y / length, n.x / length, 0f, w / length)
        }

        /** Sky light as 3 bands: warm at the horizon, cooler above, dim from below, brighter on the left. */
        fun skyHarmonics(): FloatArray {
            val result = FloatArray(27)
            val steps = 48
            for (i in 0 until steps) for (j in 0 until 2 * steps) {
                val theta = PI * (i + 0.5) / steps
                val phi = PI * (j + 0.5) / steps
                val x = (sin(theta) * cos(phi)).toFloat()
                val y = cos(theta).toFloat()
                val z = (sin(theta) * sin(phi)).toFloat()
                val weight = (sin(theta) * (PI / steps) * (PI / steps)).toFloat()
                val sky = lerp(Palette.sand * 1.15f, Rgb.hex(0xA9B7BE), smooth(y * 1.4f))
                val ground = lerp(Palette.sand * 0.55f, Palette.teal, smooth(-y * 2f))
                val colour = (if (y >= 0) sky else ground) * (1f - 0.35f * x)
                val basis = floatArrayOf(
                    0.282095f,
                    0.488603f * y, 0.488603f * z, 0.488603f * x,
                    1.092548f * x * y, 1.092548f * y * z, 0.315392f * (3 * z * z - 1),
                    1.092548f * x * z, 0.546274f * (x * x - y * y),
                )
                basis.forEachIndexed { k, b ->
                    result[3 * k] += colour.r * b * weight
                    result[3 * k + 1] += colour.g * b * weight
                    result[3 * k + 2] += colour.b * b * weight
                }
            }
            return result
        }
    }
}
