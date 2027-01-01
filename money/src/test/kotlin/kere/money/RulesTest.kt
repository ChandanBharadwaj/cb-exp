package kere.money

import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RulesTest {
    private val today = Sample.today
    private val store = Sample.store
    private val sample = store.monthState(today)
    private fun Store.with(payee: String, rupees: Long, date: LocalDate = today, category: Category? = null, out: Boolean = true) =
        addPayment(Sample.payment(payee, rupees, date, category, out))

    @Test fun `sample month matches section 16`() {
        assertEquals(43_000_00, sample.poolPaise)
        assertEquals(26_300_00, sample.spentPaise)
        assertEquals(16_700_00, sample.roomPaise)
        assertEquals(1_284_00, sample.perDayPaise)
        assertEquals("₹1,332", rupees(sample.paceGapPaise!!))
        assertEquals(-2_294_00, divideHalfUp(sample.forecastPaise!!, 100) * 100)
        assertEquals(4_000_00, sample.festivalPaise)
        assertEquals(41_500_00, sample.fixedPaidPaise)
        assertEquals(6_500_00, sample.fixedDuePaise)
        assertEquals(
            listOf("Groceries ₹7,250", "Food delivery ₹6,840", "Shopping ₹5,400", "Transport ₹3,910", "Eating out ₹2,900"),
            sample.categories.map { "${it.category.label} ${rupees(it.spentPaise)}" },
        )
    }

    @Test fun `cutting food delivery by half leaves 176`() {
        assertEquals(4_940_00, sample.category(Category.FOOD_DELIVERY)!!.restPaise)
        val cut = store.setCut(today.ym, Category.FOOD_DELIVERY, 50).monthState(today)
        assertEquals("₹176", rupees(cut.forecastPaise!!))
        assertTrue(cut.forecastPaise!! > 0)
        assertEquals(sample.forecastPaise, store.setCut(today.ym, Category.FOOD_DELIVERY, 50).clearCuts(today.ym).monthState(today).forecastPaise)
    }

    @Test fun `a cab today moves the room and nothing else`() {
        val after = store.with("Cab", 260, category = Category.TRANSPORT).monthState(today)
        assertEquals(16_440_00, after.roomPaise)
        assertEquals(sample.perDayPaise, after.perDayPaise)
        assertEquals(sample.paceGapPaise, after.paceGapPaise)
        assertEquals(sample.forecastPaise, after.forecastPaise)
        assertEquals(1_024_00, after.todayPaise)
    }

    @Test fun `ugadi is 4000 in each of three months`() {
        val ugadi = store.festivals.first { it.name == "Ugadi" }
        var s = store
        for (m in 2..3) s = s.rollMonth(LocalDate.of(2027, m, 1))
        assertEquals(listOf(4_000_00L, 4_000_00L, 4_000_00L), s.contributions.filter { it.festivalId == ugadi.id }.sortedBy { it.month }.map { it.paise })
        assertEquals(s, s.rollMonth(LocalDate.of(2027, 3, 20)))
        assertEquals(0, s.rollMonth(LocalDate.of(2027, 5, 1)).contributions.count { it.month == "2027-05" })
    }

    @Test fun `months of every length`() {
        for ((date, left) in listOf("2027-02-01" to 28, "2028-02-29" to 1, "2027-04-30" to 1, "2027-01-01" to 31, "2027-01-31" to 1)) {
            val s = Store().setPlan(YearMonth.parse(date.take(7)), 31_000_00, 0).monthState(LocalDate.parse(date))
            assertEquals(left, s.daysLeft, date)
            assertEquals(31_000_00L / left / 100 * 100, s.perDayPaise, date)
            assertEquals(s.today.dayOfMonth > 7, s.forecastPaise != null, date)
        }
    }

    @Test fun `commitments above income hide the daily figures`() {
        val s = store.setPlan(today.ym, 50_000_00).monthState(today)
        assertTrue(s.poolPaise < 0)
        assertNull(s.perDayPaise); assertNull(s.paceGapPaise); assertNull(s.forecastPaise)
        assertNull(Store().monthState(today).perDayPaise)
    }

    @Test fun `a refund larger than spending is kept, and uncategorised money in counts as nothing`() {
        val s = Store().setPlan(today.ym, 10_000_00).with("Shop", 500).with("Shop refund", 800, out = false)
        assertEquals(Category.REFUND, s.payments.last().category)
        assertEquals(-300_00, s.monthState(today).spentPaise)
        assertEquals(10_300_00, s.monthState(today).roomPaise)
        assertEquals(sample.roomPaise, store.with("Ravi K", 200, out = false).monthState(today).roomPaise)
        assertEquals(sample.roomPaise + 200_00, store.with("Ravi K", 200, category = Category.PAID_BACK, out = false).monthState(today).roomPaise)
        assertEquals(sample.poolPaise + 200_00, store.with("Ravi K", 200, category = Category.EXTRA_INCOME, out = false).monthState(today).poolPaise)
    }

    @Test fun `festival spending uses its own money first`() {
        val ugadi = store.festivals.first { it.name == "Ugadi" }
        var s = store.rollMonth(LocalDate.of(2027, 2, 1)).rollMonth(LocalDate.of(2027, 3, 1)).rollMonth(LocalDate.of(2027, 4, 1))
        val day = LocalDate.of(2027, 4, 5)
        s = s.addPayment(Sample.payment("Silk House", 12_000, day, Category.SHOPPING).copy(festivalId = ugadi.id))
        assertEquals(0, s.monthState(day).spentPaise)
        s = s.addPayment(Sample.payment("Flowers", 1_000, day, Category.FESTIVALS).copy(festivalId = ugadi.id))
        assertEquals(1_000_00, s.monthState(day).spentPaise)
        assertEquals(1_000_00, s.monthState(day).category(Category.FESTIVALS)!!.spentPaise)
        assertEquals(13_000_00, s.festivalLines(day).first().spentPaise)
    }

    @Test fun `cash from the machine is not counted twice`() {
        var s = Store().setPlan(today.ym, 10_000_00).with("ATM", 2_000, today.minusDays(3), Category.CASH)
        assertTrue(s.cashOnHand(today))
        s = s.addManual(300_00, "Vegetables", Category.GROCERIES, today, 0, fromCash = true)
        val m = s.monthState(today)
        assertEquals(2_000_00, m.spentPaise)
        assertEquals(1_700_00, m.category(Category.CASH)!!.spentPaise)
        assertEquals(300_00, m.category(Category.GROCERIES)!!.spentPaise)
        val more = s.addManual(2_000_00, "Gift", Category.FAMILY, today, 0, fromCash = true).monthState(today)
        assertEquals(2_300_00, more.spentPaise)
        assertNull(more.category(Category.CASH))
    }

    @Test fun `bill payments and transfers and savings are not spending`() {
        val insurance = store.bills.first { it.name == "Insurance" }
        var s = store.with("LIC", 3_650).with("Zerodha", 5_000).with("Card bill", 9_000, category = Category.TRANSFER)
        assertEquals(Category.SAVINGS, s.payments[s.payments.size - 2].category)
        s = s.linkBill(s.payments.first { it.payee == "LIC" }.id, insurance.id)
        val m = s.monthState(today)
        assertEquals(sample.spentPaise, m.spentPaise)
        assertEquals(sample.roomPaise - 150_00, m.roomPaise)
        assertEquals(sample.fixedDuePaise - 3_500_00, m.fixedDuePaise)
        val back = s.deletePayment(s.payments.first { it.payee == "LIC" }.id).monthState(today)
        assertEquals(sample.fixedDuePaise + 150_00, back.fixedDuePaise)
    }

    @Test fun `bills are found by payee, amount and date`() {
        assertEquals("Electricity" to BillFit.YES, store.billFor("BESCOM Electricity", 2_450_00, today)?.let { it.first.name to it.second })
        assertEquals("Electricity" to BillFit.ASK, store.billFor("Unknown", 2_300_00, today)?.let { it.first.name to it.second })
        assertNull(store.billFor("Electricity", 5_000_00, today))
        assertNull(store.billFor("Rent", 28_000_00, today), "already paid")
        val line = store.monthState(today).bills.first { it.bill.name == "Electricity" }
        assertEquals(LocalDate.of(2027, 1, 22), line.due)
        assertEquals(3, line.daysLate(LocalDate.of(2027, 1, 25)))
        assertEquals(LocalDate.of(2027, 2, 28), store.bills.first().copy(dueDay = 31).dueDate(YearMonth.of(2027, 2)))
    }

    @Test fun `a stopped bill leaves from this month and stays in earlier ones`() {
        val rent = store.bills.first { it.name == "Rent" }
        val feb = LocalDate.of(2027, 2, 3)
        val s = store.rollMonth(feb).stopBill(rent.id, feb)
        assertTrue(s.monthState(feb).bills.none { it.bill.id == rent.id })
        assertTrue(s.monthState(today).bills.any { it.bill.id == rent.id })
        assertEquals(sample.roomPaise, s.monthState(today).roomPaise)
    }

    @Test fun `always for this payee updates earlier payments but not ones set by hand`() {
        var s = Store().setPlan(today.ym, 1_00_000_00).with("Ramesh Kumar", 650, today.minusDays(2)).with("Ramesh Kumar", 300, today.minusDays(1)).with("Ramesh Kumar", 900)
        val (a, b, c) = s.payments.map { it.id }
        s = s.setCategory(a, Category.HEALTH, always = false).setCategory(c, Category.EATING_OUT, always = true)
        assertEquals(listOf(Category.HEALTH, Category.EATING_OUT, Category.EATING_OUT), listOf(a, b, c).map { s.payment(it)!!.category })
        assertEquals(Category.EATING_OUT, s.chooseCategory("RAMESH KUMAR", true, 100))
    }

    @Test fun `categories come from whole words in order`() {
        assertEquals(Category.GROCERIES, keywordCategory("Swiggy Instamart"))
        assertEquals(Category.FOOD_DELIVERY, keywordCategory("SWIGGY"))
        assertNull(keywordCategory("Steakhouse"), "tea must be a whole word")
        assertEquals(Category.TRANSPORT, keywordCategory("Namma Yatri Auto"))
        assertEquals(Category.CASH, Store().chooseCategory("ATM WDL", true, 2_000_00, atm = true))
        assertEquals(Category.SALARY, Store().chooseCategory("ACME", false, 1_18_000_00, planIncomePaise = 1_20_000_00))
        assertTrue(isOnlinePayee("Amazon Pay In")); assertTrue(!isOnlinePayee("Ramesh Kirana"))
    }

    @Test fun `questions open only when an answer would change something`() {
        var s = store.with("Ramesh Kumar", 4_200)
        s = s.askAbout(s.payments.last().id, 0)
        assertEquals(QuestionType.UNKNOWN_PAYEE, s.openQuestions().single().type)
        assertEquals(s, s.askAbout(s.payments.last().id, 0), "never two questions for one payment")
        s = s.with("Tea", 150).let { it.askAbout(it.payments.last().id, 0) }
        assertEquals(1, s.openQuestions().size)
        s = s.with("Ravi", 1_200, out = false).let { it.askAbout(it.payments.last().id, 0) }
        assertEquals(listOf(QuestionType.MONEY_IN, QuestionType.UNKNOWN_PAYEE), s.openQuestions().map { it.type })
        s = s.with("Croma", 8_499).let { it.askAbout(it.payments.last().id, 0) }
        assertTrue(s.openQuestions().none { it.type == QuestionType.LARGE }, "needs 5 earlier payments in the category")
        s = s.with("Amazon", 500, today.minusDays(1)).with("Ajio", 900, today.minusDays(1)).with("Decathlon", 9_200).let { it.askAbout(it.payments.last().id, 0) }
        assertEquals(listOf(QuestionType.MONEY_IN, QuestionType.LARGE, QuestionType.UNKNOWN_PAYEE), s.openQuestions().map { it.type })
        val sorted = s.setCategory(s.payments.first { it.payee == "Ramesh Kumar" }.id, Category.FAMILY, always = true)
        assertTrue(sorted.openQuestions().none { it.type == QuestionType.UNKNOWN_PAYEE })
        assertEquals(3, s.tidyQuestions(8 * DAY_MS).asideQuestions().size)
        assertTrue(s.tidyQuestions(8 * DAY_MS).openQuestions().isEmpty())
    }

    @Test fun `the same amount twice asks, and one merges them`() {
        var s = Store().with("Chai Point", 499).with("Chai Point", 499)
        s = s.copy(payments = s.payments.mapIndexed { i, p -> p.copy(at = p.at + i * 240_000) })
        s = s.askAbout(s.payments.last().id, 0)
        val q = s.openQuestions().single()
        assertEquals(QuestionType.TWO_OR_ONE, q.type)
        assertEquals(1, s.mergeTwo(q.id).payments.size)
        assertEquals(2, s.closeQuestion(q.id).payments.size)
        assertTrue(s.closeQuestion(q.id).openQuestions().isEmpty())
    }

    @Test fun `places join within 150 metres and can be forgotten`() {
        var s = store
        val (a, b, c) = s.payments.takeLast(3).map { it.id }
        s = s.attachSpot(a, Spot(12.9716, 77.5946, 20f, 0)).attachSpot(b, Spot(12.9720, 77.5950, 20f, 0)).attachSpot(c, Spot(12.9352, 77.6245, 20f, 0))
        assertEquals(2, s.places.size)
        assertEquals(s.payment(a)!!.placeId, s.payment(b)!!.placeId)
        s = s.renamePlace(s.payment(a)!!.placeId!!, "Office")
        assertEquals("5 km south of Office", s.describe(s.place(s.payment(c)!!.placeId)!!))
        assertEquals(1, s.renamePlace(s.payment(c)!!.placeId!!, "office").places.size)
        val gone = s.forgetPlace(s.payment(a)!!.placeId!!)
        assertNull(gone.payment(a)!!.spot); assertNotNull(gone.payment(c)!!.spot)
        assertTrue(s.forgetAllPlaces().payments.none { it.spot != null || it.placeId != null })
        assertNull(s.cleanUp(121 * DAY_MS).payment(a)!!.spot)
        assertEquals(2, s.cleanUp(121 * DAY_MS).places.size)
    }

    @Test fun `a backup holds everything except positions, and a bad file changes nothing`() {
        var s = store
        s = s.attachSpot(s.payments.last().id, Spot(12.9716, 77.5946, 20f, 0)).renamePlace(s.nextId, "Office")
        val text = s.toBackup()
        assertTrue("12.97" !in text && "77.59" !in text)
        val back = (readBackup(text) as Restored.Ok).store
        assertEquals(s.monthState(today), back.monthState(today))
        assertEquals("Office", back.places.single().name)
        assertEquals(s, storeFromJson(s.toJson()))
        assertTrue(readBackup("{\"payments\": 5}") is Restored.Refused)
        assertTrue(readBackup(Store(formatVersion = 2).toJson()) is Restored.Refused)
        assertTrue(readBackup(s.copy(nextId = 3).toJson()) is Restored.Refused)
    }

    @Test fun `account names refuse long numbers, and alerts find their account`() {
        assertTrue(nameIsSafe("HDFC 1234")); assertTrue(!nameIsSafe("HDFC 5012 3456 7890"))
        assertEquals("ICICI 9876", store.accountFor("9876", "ICICI")?.name)
        assertEquals("HDFC 1234", store.accountFor("234", "")?.name)
        assertNull(store.accountFor("", "HDFC"))
    }

    @Test fun `wording`() {
        assertEquals("₹1,20,000", rupees(1_20_000_00)); assertEquals("₹0", rupees(49)); assertEquals("₹1", rupees(50)); assertEquals("₹2,294", rupees(-2_294_00))
        assertEquals(listOf("1st", "2nd", "3rd", "11th", "22nd", "13th"), listOf(1, 2, 3, 11, 22, 13).map(::ordinal))
        assertEquals("1 payment", count(1, "payment")); assertEquals("0 payments", count(0, "payment"))
    }
}
