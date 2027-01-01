package kere.app

import java.time.LocalDate
import kere.money.Category
import kere.money.rupees
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

class MemoryLastSeen : LastSeen {
    override var level: Float? = null
    override var openedOn: LocalDate? = null
}

@RunWith(RobolectricTestRunner::class)
class LakeControllerTest {
    private val lake = LakeController(MemoryLastSeen(), {}, { 390 })

    private fun run(millis: Int) = repeat(millis / 10) { lake.tick(0.010f) }

    private val words get() = headerWords(lake.month, lake.shownRoomPaise)

    @Test fun `the sample header matches section 10`() {
        assertEquals(HeaderWords("₹16,700", "left", listOf("left for 13 days", "₹1,284 a day · ₹1,332 behind pace")), words)
    }

    @Test fun `every sample month has its words`() {
        fun lines(scenario: SampleScenario): String {
            lake.choose(scenario)
            run(3_000)
            return "${words.number} | ${words.lines.joinToString(" | ")}"
        }
        assertEquals("₹43,000 | for 31 days. Payments will appear here.", lines(SampleScenario.NO_PAYMENTS))
        assertEquals("₹2,100 | over | Food delivery is the easiest to reduce.", lines(SampleScenario.OVER))
        assertTrue(lines(SampleScenario.COMMITTED).endsWith("Commitments are ₹7,000 more than income."))
        lake.choose(SampleScenario.LOW)
        assertTrue(lake.month.waterLevel < 0.15)
    }

    @Test fun `a cab payment counts down to the new room`() {
        lake.pay(listOf(samplePayments[1]))
        assertEquals("₹260 · Cab", lake.slip!!.text)
        run(300)
        assertEquals("₹16,700", rupees(lake.shownRoomPaise))
        run(2_000)
        assertEquals("₹16,440", rupees(lake.shownRoomPaise))
        assertEquals(0.3823f, lake.frame.level, 1e-3f)
        assertNull(lake.slip)
    }

    @Test fun `five payments end on the same total as the money rules`() {
        lake.pay(samplePaymentsWhileAway)
        assertEquals("5 payments, ₹1,840", lake.slip!!.text)
        run(5_000)
        assertEquals(lake.month.roomPaise, lake.shownRoomPaise)
        assertEquals("₹14,860", rupees(lake.shownRoomPaise))
    }

    @Test fun `paying again before the first drop lands loses nothing`() {
        lake.pay(listOf(samplePayments[1]))
        run(100)
        lake.pay(listOf(samplePayments[0]))
        run(3_000)
        assertEquals("₹16,390", rupees(lake.shownRoomPaise))
    }

    @Test fun `a short slow drag goes back and a long one dives`() {
        lake.dragDive(0.3f)
        lake.releaseDive(Layer.SURFACE, 0.3f, 0f)
        run(1_000)
        assertEquals(0f, lake.dive, 0f)
        lake.dragDive(0.45f)
        lake.releaseDive(Layer.SURFACE, 0.45f, 0f)
        run(1_000)
        assertEquals(Layer.SHALLOWS, lake.layer)
        assertEquals(1f, lake.dive, 0f)
    }

    @Test fun `a touch takes over a running dive`() {
        lake.goTo(Layer.SHALLOWS)
        run(400)
        val midway = lake.dive
        lake.dragDive(0f)
        run(400)
        assertEquals(midway, lake.dive, 0f)
    }

    @Test fun `reduced motion still dives by swipe`() {
        lake.useReducedMotion(true)
        lake.dragDive(0.5f)
        assertEquals(0f, lake.dive, 0f)
        lake.releaseDive(Layer.SURFACE, 0.5f, 0f)
        run(200)
        assertEquals(1f, lake.dive, 0f)
        assertEquals(0f, lake.fade, 0f)
    }

    @Test fun `a kept cut shows its effect and does not change room`() {
        assertTrue(lake.pull(Category.FOOD_DELIVERY, 50))
        assertEquals("₹176", rupees(lake.pulling!!.forecastPaise))
        lake.keepPull()
        run(3_000)
        assertNull(lake.pulling)
        assertEquals("₹2,470", rupees(lake.plans.getValue(Category.FOOD_DELIVERY).plannedPaise))
        assertEquals("₹16,700", rupees(lake.month.roomPaise))
        assertEquals(2_470f / 43_000, lake.frame.bandLevel - lake.frame.level, 1e-3f)
    }

    @Test fun `planning is off until the forecast shows`() {
        lake.choose(SampleScenario.NO_PAYMENTS)
        assertFalse(lake.pull(Category.GROCERIES, 50))
    }

    @Test fun `drawing rests after ten idle seconds and a touch wakes it`() {
        lake.open()
        run(9_000)
        assertFalse(lake.canRest)
        run(5_000)
        assertTrue(lake.canRest)
        var woken = false
        lake.onWake { woken = true }
        lake.touchStarted()
        assertTrue(woken)
        assertFalse(lake.canRest)
    }

    @Test fun `a pull of 160 dp is a full cut in steps of five`() {
        assertEquals(listOf(0, 0, 50, 100, 100), listOf(-20f, 3f, 80f, 160f, 400f).map(::cutPercent))
        assertTrue((0..160).all { cutPercent(it.toFloat()) % 5 == 0 })
    }

    @Test fun `labels never touch and stay inside the screen`() {
        val boxes = listOf(LabelBox(-10f, 100f, 120f, 40f), LabelBox(40f, 120f, 120f, 40f), LabelBox(50f, 130f, 400f, 40f))
        val placed = separateLabels(boxes, screenWidth = 412f, margin = 8f, gap = 8f)
        assertTrue(placed.all { it.left >= 8f })
        for (i in placed.indices) for (j in 0 until i) assertFalse(placed[i].crosses(placed[j], 7.9f))
        assertEquals(100f, placed[0].top, 0f)
    }

    @Test fun `screen readers hear rupees`() {
        assertEquals("1,284 rupees a day, 1,332 rupees behind pace", spoken("₹1,284 a day · ₹1,332 behind pace"))
    }
}
