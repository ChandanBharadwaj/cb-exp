package kere.scene

import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneTest {
    private val amounts = listOf(7_250L, 6_840L, 5_400L, 3_910L, 2_900L)
    private val content = SceneContent(
        level = 0.4f,
        paceLevel = 0.42f,
        lamps = listOf(LampItem("Ugadi", 78, 0.12f)),
        boats = listOf(BoatItem("b")),
        floats = amounts.mapIndexed { i, a -> FloatItem("f$i", amounts.size - 1 - i, Layout.floatRadius(a, 7_250)) },
    )

    @Test fun `float radii match section 9`() {
        assertEquals(listOf("0.45", "0.44", "0.41", "0.37", "0.33"), amounts.map { "%.2f".format(Layout.floatRadius(it, 7_250)) })
        assertEquals(0.16f, Layout.floatRadius(1, 7_250), 0f)
        assertEquals(0.16f, Layout.floatRadius(0, 0), 0f)
    }

    @Test fun `falls and ripples match section 11`() {
        val rows = listOf(50.0, 260.0, 1_000.0, 8_499.0).map { fallMillis(it).roundToInt() to "%.2f".format(rippleRadius(it)) }
        assertEquals(listOf(318 to "0.81", 347 to "0.98", 370 to "1.12", 407 to "1.34"), rows)
        assertEquals(450f, fallMillis(1e9), 0f)
        assertEquals(1.6f, rippleRadius(1e9), 0f)
    }

    @Test fun `water, flame and lamp follow their formulas`() {
        assertEquals(-1.2f, Layout.waterY(0f), 1e-6f)
        assertEquals(0f, Layout.waterY(1f), 1e-6f)
        assertEquals(0.25f, Layout.flameHeight(20, 10), 1e-6f)
        assertEquals(Layout.lampZ(60), Layout.lampZ(78), 0f)
        assertEquals(Layout.lampZ(15), Layout.lampZ(3), 0f)
        assertTrue(Layout.lampZ(15) < Layout.TANK_FRONT)
        assertTrue(Layout.lampZ(30) > Layout.lampZ(45))
    }

    @Test fun `the sky leaves room for the number and the tank stays in view`() {
        val aspect = 412f / 836f
        val horizon = Layout.surfaceCamera.project(Vec3(0f, 1.6f, -1000f), aspect).y
        assertTrue("horizon at $horizon", horizon in 0.30f..0.40f)
        assertTrue(Layout.surfaceCamera.project(Vec3(0f, Layout.WATER_FLOOR, 0f), aspect).y < 1f)
    }

    @Test fun `floats fit on screen and do not touch`() {
        for (width in listOf(360f, 412f)) {
            val placed = content.floats.map { it to Layout.shallowsCamera.project(Layout.floatCentre(it.slot, 5, width / 800f), width / 800f) }
            for ((item, at) in placed) {
                val radius = item.radius * at.metre * 800f
                assertTrue(at.x * width - radius > 0 && at.x * width + radius < width)
                assertTrue(at.y * 800f + radius < 800f)
            }
            for ((a, pa) in placed) for ((b, pb) in placed) if (a.slot < b.slot && (a.slot - b.slot) % 2 == 0) {
                assertTrue((pb.y - pa.y) > (a.radius + b.radius) * pa.metre)
            }
        }
    }

    @Test fun `the dive starts and ends at the two cameras`() {
        for ((progress, pose) in listOf(0f to Layout.surfaceCamera, 1f to Layout.shallowsCamera)) {
            val at = Dive.camera(progress)
            assertEquals(pose.position, at.position)
            assertEquals(pose.project(Vec3(0.2f, -1f, -2f), 0.5f).y, at.project(Vec3(0.2f, -1f, -2f), 0.5f).y, 1e-4f)
        }
        assertTrue(Dive.waterline(0.25f) < 0f && Dive.waterline(0.40f) > 1f)
        assertEquals(0f, Dive.shallowsLabels(0.7f), 0f)
        assertEquals(1f, Dive.floatArrival(1f, 6), 0f)
    }

    @Test fun `a released dive finishes past 40 percent or when fast`() {
        assertTrue(Dive.finishes(0.41f, 0f, fromTop = true))
        assertFalse(Dive.finishes(0.39f, 0f, fromTop = true))
        assertTrue(Dive.finishes(0.1f, 900f, fromTop = true))
        assertFalse(Dive.finishes(0.9f, -900f, fromTop = true))
        assertTrue(Dive.finishes(0.9f, -900f, fromTop = false))
        assertTrue(Dive.finishes(0.55f, 0f, fromTop = false))
    }

    @Test fun `light blends over 30 minutes`() {
        assertEquals(1.0f, lightAt(6 * 60).strength, 1e-6f)
        assertEquals(1.1f, lightAt(12 * 60).strength, 1e-6f)
        assertEquals(1.0f, lightAt(17 * 60 + 15).strength, 1e-5f)
        assertEquals(0.6f, lightAt(0).strength, 1e-6f)
        for (minute in 0 until 24 * 60) {
            assertTrue(abs(lightAt(minute).strength - lightAt((minute + 1) % 1440).strength) < 0.02f)
        }
    }

    @Test fun `springs settle on their target`() {
        for (token in SpringToken.entries) {
            val spring = Spring(token, 0f).apply { target = 1f }
            repeat(180) { spring.update(1 / 60f) }
            assertFalse("$token", spring.isMoving)
            assertEquals(1f, spring.value, 0f)
        }
    }

    @Test fun `meshes have unit normals and fit the triangle budget`() {
        val m = SceneMeshes()
        val all = listOf(m.steps, m.tankFloor, m.farBank, m.waterTop, m.waterFront, m.clayFloat, m.cord, m.ring, m.sphere, m.lampBowl, m.leaf, m.paperBoat, m.quad)
        for (mesh in all) {
            assertTrue(mesh.indices.all { it in 0 until mesh.vertexCount })
            for (i in 0 until mesh.vertexCount) {
                val n = Vec3(mesh.normals[3 * i], mesh.normals[3 * i + 1], mesh.normals[3 * i + 2])
                assertEquals(1f, n dot n, 0.01f)
            }
        }
    }

    private fun SceneAnimator.run(millis: Int): FrameState {
        var frame = update(0f)
        repeat(millis / 5) { frame = update(0.005f) }
        return frame
    }

    @Test fun `a drop lands on time and the water follows`() {
        val animator = SceneAnimator(content)
        var landed = 0
        var moved = 0
        animator.drop(0.4f, listOf(260.0), listOf(0.3f), { landed++ }, { moved++ })
        assertEquals(0.4f, animator.run(340).level, 1e-3f)
        assertEquals(0 to 0, landed to moved)
        animator.run(20)
        assertEquals(1, landed)
        assertNotNull(animator.update(0f).ripple)
        animator.run(50)
        assertEquals(1, moved)
        animator.show(content.copy(level = 0.3f))
        val end = animator.run(2_500)
        assertEquals(0.3f, end.level, 1e-3f)
        assertTrue(end.drops.isEmpty())
        assertNull(end.ripple)
        assertFalse(animator.isBusy)
    }

    @Test fun `a tap finishes falling drops and still reports the last one`() {
        val animator = SceneAnimator(content)
        var last = -1
        animator.drop(0.4f, listOf(50.0, 60.0, 70.0), listOf(0.39f, 0.38f, 0.37f), {}, { last = it })
        animator.run(100)
        animator.finish()
        assertEquals(2, last)
        assertFalse(animator.isBusy)
    }

    @Test fun `reduced motion changes numbers at once and keeps the water still`() {
        val animator = SceneAnimator(content).apply { reducedMotion = true }
        var moved = -1
        animator.drop(0.4f, listOf(260.0), listOf(0.3f), {}, { moved = it })
        assertEquals(0, moved)
        assertFalse(animator.isBusy)
        val before = animator.update(0f)
        val after = animator.run(1_000)
        assertEquals(before.lamps[0].position, after.lamps[0].position)
        assertTrue(after.flatWater)
    }

    @Test fun `the opening moves from the last seen level`() {
        val animator = SceneAnimator(content)
        animator.open(0.9f, quick = false)
        val start = animator.run(150)
        assertEquals(0.9f, start.level, 1e-3f)
        assertTrue(start.mist > 0f)
        assertEquals(0.4f, animator.run(1_800).level, 0.01f)
    }
}
