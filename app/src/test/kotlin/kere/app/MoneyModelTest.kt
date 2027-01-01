package kere.app

import kere.money.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyModelTest {
    private val model = MoneyModel()

    @Test fun `a payment lowers what is left and can be undone`() {
        model.pay(" Cab ", Category.TRANSPORT, 260_00)
        assertEquals(16_440_00, model.month.roomPaise)
        assertEquals("Cab", model.payments.first().payee)
        assertEquals("₹260 to Cab added", model.notice?.text)
        model.notice!!.undo()
        assertEquals(16_700_00, model.month.roomPaise)
        assertNull(model.notice)
    }

    @Test fun `a payment without a name uses its category`() {
        model.pay("  ", Category.GROCERIES, 90_00)
        assertEquals("Groceries", model.payments.first().payee)
    }

    @Test fun `each answer moves the right number`() {
        val room = mapOf(Answer.PAID_BACK to 17_900_00L, Answer.REFUND to 17_900_00L, Answer.EXTRA_INCOME to 17_900_00L, Answer.OWN_TRANSFER to 16_700_00L)
        for ((answer, left) in room) {
            val fresh = MoneyModel()
            fresh.answer(answer)
            assertEquals("$answer", left, fresh.month.roomPaise)
            assertNull(fresh.question)
            fresh.notice!!.undo()
            assertEquals(16_700_00, fresh.month.roomPaise)
            assertNotNull(fresh.question)
        }
        model.answer(Answer.EXTRA_INCOME)
        assertEquals(26_300_00, model.month.spentPaise)
    }

    @Test fun `paying a bill keeps the money left the same`() {
        model.setPaid("Electricity", true)
        assertEquals(4_200_00, model.month.fixedDuePaise)
        assertEquals(16_700_00, model.month.roomPaise)
    }

    @Test fun `a plan counts spending from the day it is made`() {
        model.keepPlan(Category.FOOD_DELIVERY, 50)
        assertEquals(2_470_00, model.plans.getValue(Category.FOOD_DELIVERY).plannedPaise)
        assertEquals(0, model.usedOfPlan(Category.FOOD_DELIVERY))
        model.pay("Swiggy", Category.FOOD_DELIVERY, 310_00)
        assertEquals(310_00, model.usedOfPlan(Category.FOOD_DELIVERY))
        model.keepPlan(Category.FOOD_DELIVERY, 0)
        assertEquals(emptyMap<Category, Any>(), model.plans)
    }

    @Test fun `home is painted for how the month is going`() {
        val expected = mapOf(
            SampleScenario.NORMAL to Standing.BEHIND, SampleScenario.AHEAD to Standing.AHEAD, SampleScenario.OVER to Standing.OVER,
            SampleScenario.NO_PAYMENTS to Standing.AHEAD, SampleScenario.COMMITTED to Standing.OVER,
        )
        for ((scenario, standing) in expected) {
            model.choose(scenario)
            assertEquals("$scenario", standing, model.month.standing)
        }
    }
}
