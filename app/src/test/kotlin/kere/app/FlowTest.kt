package kere.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kere.app.data.takeAlert
import kere.capture.RawAlert
import kere.money.Category
import kere.money.QuestionState
import kere.money.Sample
import kere.money.addPayment
import kere.money.askAbout
import kere.money.freshStore
import kere.money.monthState
import kere.money.openQuestions
import kere.money.ym
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Uses the real screens the way the owner would: taps, types, and checks what was recorded. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class FlowTest {
    @get:Rule val compose = createComposeRule()

    private fun start(m: KereModel) { compose.mainClock.autoAdvance = false; compose.show(m); settle() }
    private fun settle() = repeat(8) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(250) }
    /** Taps the button with this name. When two layers have one, the one on top is tapped. */
    private fun tap(text: String) {
        val all = compose.onAllNodes((hasText(text) or hasContentDescription(text)) and hasClickAction())
        val count = all.fetchSemanticsNodes().size
        check(count > 0) { "Nothing to tap named $text" }
        val node = all[count - 1]
        runCatching { node.performScrollTo() }
        node.performClick(); settle()
    }
    private fun tapFirst(text: String) { compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick(); settle() }
    private fun press(label: String) = tap(label)
    private fun type(label: String, text: String) { field(label).also { runCatching { it.performScrollTo() } }.performTextReplacement(text); settle() }
    private fun field(label: String): SemanticsNodeInteraction = compose.onNode(hasSetTextAction() and hasContentDescription(label))
    private fun sees(text: String) = compose.onNode(hasText(text, substring = true)).assertIsDisplayed()

    @Test fun setUpFromNothing() {
        val m = modelOf(freshStore())
        start(m)
        tap("Set up Kere")
        tap("Continue")                       // alert access is already on
        tap("I have done this")               // battery
        tap("I have done this")               // bank emails
        type("Income each month, in rupees", "120000"); tap("Continue")
        type("Savings each month, in rupees", "25000"); tap("Continue")
        type("Name of the bill", "Rent"); type("Amount of the bill, in rupees", "28000"); type("Due on day of the month", "1")
        tap("Add this bill")
        tap("Continue")
        tap("Continue")                       // festivals: none
        tap("Skip")                           // spent so far
        tap("Not now")                        // places
        sees("Lock Kere?")
        tap("Not now")                        // password
        tap("Continue without trying")        // test payment
        sees("Kere is ready"); sees("Where things are")
        assertFalse("Setup is not over until the last step", m.store.settings.setupDone)
        tap("Go to Home")
        assertTrue(m.store.settings.setupDone)
        assertTrue(m.pages.isEmpty())
        val plan = m.store.plan(m.today.ym)!!
        assertEquals(120_000_00, plan.incomePaise); assertEquals(25_000_00, plan.savingsPaise)
        assertEquals(listOf("Rent"), m.store.bills.map { it.name })
        assertEquals(67_000_00, m.month.roomPaise)
        compose.onNodeWithContentDescription("₹67,000", substring = true).assertExists()
    }

    @Test fun addCashThenUndo() {
        val m = modelOf(Sample.store); start(m)
        press("Add a payment")
        tap("2"); tap("5"); tap("0")
        tap("Add ₹250")
        assertEquals(16_450_00, m.month.roomPaise)
        assertEquals(250_00, m.store.payments.last().paise)
        press("Undo")
        assertEquals(16_700_00, m.month.roomPaise)
        assertEquals(Sample.store.payments.size, m.store.payments.size)
    }

    @Test fun changeCategoryAndRemember() {
        val m = modelOf(Sample.store); start(m)
        val truffles = m.store.payments.last { it.payee == "Truffles" }
        compose.runOnUiThread { m.show(Panel.Pay(truffles.id)) }; settle()
        tap("Food delivery")
        assertEquals(Category.FOOD_DELIVERY, m.store.payment(truffles.id)!!.category)
        // "Always use this" is on by default, so the payee is remembered and its other payments move too.
        assertEquals(Category.FOOD_DELIVERY, m.store.rules.single { it.payee == "Truffles" }.category)
        assertTrue(m.store.payments.filter { it.payee == "Truffles" }.all { it.category == Category.FOOD_DELIVERY })
    }

    @Test fun markBillPaidThenUndo() {
        val m = modelOf(Sample.store); start(m)
        tap("Bills")
        val due = m.month.fixedDuePaise
        tapFirst("Mark paid")
        assertEquals(due - 2_300_00, m.month.fixedDuePaise)
        assertEquals("Paying a bill never changes what is left", 16_700_00, m.month.roomPaise)
        press("Undo")
        assertEquals(due, m.month.fixedDuePaise)
    }

    @Test fun answerQuestionOnHome() {
        var store = Sample.store.addPayment(Sample.payment("Ravi", 1200, Sample.today, out = false))
        store = store.askAbout(store.payments.last().id, Sample.millis(Sample.today))
        val m = modelOf(store); start(m)
        assertEquals(1, m.store.openQuestions().size)
        sees("₹1,200 from Ravi")
        tap("Extra income")
        assertEquals(0, m.store.openQuestions().size)
        assertEquals(Category.EXTRA_INCOME, m.store.payments.last().category)
        assertEquals(17_900_00, m.month.roomPaise)
    }

    @Test fun alertArrivesWhileOpen() {
        val device = FakeDevice()
        val m = modelOf(Sample.store, device); start(m)
        val alert = RawAlert("com.google.android.apps.messaging", "AD-ICICIB", "ICICI Bank Acct XX123 debited for Rs 650.00 on 19-Jan-27; RAMESH KUMAR credited. UPI:636512345678.", device.time)
        m.repo.update { it.takeAlert(alert, device.zone, "Messages").store }
        settle()
        assertEquals(650_00, m.store.payments.last().paise)
        assertEquals(16_050_00, m.month.roomPaise)
        compose.onNodeWithContentDescription("₹16,050", substring = true).assertExists()
    }

    @Test fun backUpThenRestore() {
        val device = FakeDevice()
        val m = modelOf(Sample.store, device); start(m)
        compose.runOnUiThread { m.open("backup") }; settle()
        tap("Save a backup")
        val file = device.saved.single()
        assertNotNull(m.store.settings.lastBackupAt)
        compose.runOnUiThread { m.edit { copy(payments = emptyList()) } }; settle()
        assertEquals(0, m.store.payments.size)
        device.picked = file
        compose.runOnUiThread { m.closePages(); m.open("restore") }; settle()
        tap("Choose a file")
        tap("Replace with this backup")
        assertEquals(Sample.store.payments.size, m.store.payments.size)
        assertEquals(16_700_00, m.store.monthState(Sample.today).roomPaise)
    }

    @Test fun aBackupNeverCarriesOrSetsTheMapAddress() {
        val device = FakeDevice()
        val own = "https://maps.example/{z}/{x}/{y}.png?key=SECRET"
        val m = modelOf(Sample.store.copy(settings = Sample.store.settings.copy(tileUrl = own)), device); start(m)
        compose.runOnUiThread { m.open("backup") }; settle()
        tap("Save a backup")
        val file = device.saved.single()
        assertFalse("A key in the map address stays on the phone", file.second.decodeToString().contains("SECRET"))
        // A file from somewhere else cannot point the map at another server.
        device.picked = file.first to file.second.decodeToString().replace("tile.openstreetmap.org", "tiles.elsewhere.example").encodeToByteArray()
        compose.runOnUiThread { m.closePages(); m.open("restore") }; settle()
        tap("Choose a file"); tap("Replace with this backup")
        assertEquals(own, m.store.settings.tileUrl)
    }

    @Test fun deleteEverything() {
        val m = modelOf(Sample.store); start(m)
        compose.runOnUiThread { m.open("delete") }; settle()
        type("Type DELETE to confirm", "DELETE")
        tap("Delete everything")
        assertEquals(0, m.store.payments.size); assertEquals(0, m.store.bills.size)
        assertFalse(m.store.settings.setupDone)
        assertEquals("welcome", m.pages.last().id)
        assertEquals("Saved map pictures and reminders go too", listOf(true), (m.device as FakeDevice).forgot)
    }

    @Test fun moveFestivalDate() {
        val m = modelOf(Sample.store); start(m)
        val ugadi = m.store.festivals.first { it.name == "Ugadi" }
        compose.runOnUiThread { m.open("festival", ugadi.id.toString()) }; settle()
        tap("Change the date")
        type("Day", "31"); type("Month, as a number", "2"); tap("Save")
        sees("That date does not exist.")
        type("Day", "8"); type("Month, as a number", "4"); tap("Save")
        assertEquals(java.time.LocalDate.of(2027, 4, 8), m.store.festival(ugadi.id)!!.date)
        assertEquals("The share is still spread over the same three months", 16_700_00, m.month.roomPaise)
    }

    /** Waits for work that runs off the main thread, such as reading a file. */
    private fun until(what: String, done: () -> Boolean) {
        repeat(100) { if (done()) return; Thread.sleep(50); settle() }
        error("Still waiting for: $what")
    }

    @Test fun uploadSheetThenUndo() {
        val device = FakeDevice().apply { picked = "january.xlsx" to Rich.sheet }
        val m = modelOf(Rich.store, device); start(m)
        val before = m.store.payments.size
        compose.runOnUiThread { m.open("upload") }; settle()
        compose.shot("flow-upload-1")
        tap("Choose a file")
        until("the new account question") { m.pages.last().id == "upload-accounts" }
        compose.shot("flow-upload-2")
        tap("Card"); tap("Continue")
        until("balances") { m.pages.last().id == "upload-balances" }
        compose.shot("flow-upload-3")
        tap("Skip")
        until("preview") { m.pages.last().id == "upload-preview" && m.upload.plan != null }
        settle(); compose.shot("flow-upload-4")
        tap("Add 3 payments")
        until("done") { m.pages.last().id == "upload-done" }
        compose.shot("flow-upload-5")
        assertEquals(before + 3, m.store.payments.size)
        assertEquals(listOf("HDFC 1234", "ICICI 9876", "Axis 4321"), m.store.accounts.map { it.name })
        assertEquals(16_700_00 - 265_00 - 180_00 - 1_299_00, m.month.roomPaise)
        tap("Undo this upload")
        assertEquals(before, m.store.payments.size)
        assertEquals(16_700_00, m.month.roomPaise)
    }

    @Test fun uploadWithMistakesAddsNothing() {
        val device = FakeDevice().apply { picked = "bad.xlsx" to Rich.badSheet }
        val m = modelOf(Rich.store, device); start(m)
        compose.runOnUiThread { m.open("upload") }; settle()
        tap("Choose a file")
        until("the list of mistakes") { m.pages.last().id == "upload-mistakes" }
        compose.shot("flow-upload-mistakes")
        assertEquals(Rich.store.payments.size, m.store.payments.size)
        sees("Row 3"); sees("Row 4")
    }
}
