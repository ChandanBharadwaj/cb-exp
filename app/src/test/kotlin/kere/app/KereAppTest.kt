package kere.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xhdpi")
class KereAppTest {
    @get:Rule val compose = createComposeRule()
    private val model = MoneyModel()

    private fun show() = compose.setContent { KereTheme { KereApp(model) } }
    private fun see(words: String) = compose.onNodeWithContentDescription(words, substring = true)
    private fun exactly(words: String) = compose.onNodeWithContentDescription(words)
    private fun button(words: String) = compose.onNode(hasContentDescription(words) and hasClickAction())
    private fun tap(words: String) = compose.onAllNodesWithContentDescription(words).onFirst().performClick()

    @Test fun `the number opens how it is worked out`() {
        show()
        see("1,284 rupees a day for 13 days").assertIsDisplayed()
        see("1,332 rupees behind pace").assertIsDisplayed()
        tap("16,700 rupees")
        see("How it is worked out").assertIsDisplayed()
        see("Yours to spend").assertIsDisplayed()
    }

    @Test fun `a payment is typed in and taken off`() {
        show()
        tap("Add a payment")
        see("Enter an amount").performScrollTo().assertIsDisplayed()
        "260".forEach { tap("$it") }
        button("Paid to").performTextInput("Cab")
        see("Choose a category").assertIsNotEnabled()
        tap("Transport")
        see("Add 260 rupees").performScrollTo().performClick()
        compose.waitForIdle()
        assertNull(model.sheet)
        see("260 rupees to Cab added").assertIsDisplayed()
        exactly("16,440 rupees").assertIsDisplayed()
        tap("Undo")
        exactly("16,700 rupees").assertIsDisplayed()
    }

    @Test fun `a cut is planned with the slider`() {
        show()
        tap("Spending")
        compose.onNode(hasClickAction() and hasContentDescription("Food delivery", substring = true)).performClick()
        see("Cut").performSemanticsAction(SemanticsActions.SetProgress) { it(50f) }
        see("Month ends with 176 rupees left, estimate").assertExists()
        tap("Keep this plan")
        compose.waitForIdle()
        see("Plan: 0 rupees of 2,470 rupees used").assertExists()
    }

    @Test fun `bills are ticked off and payments are searched`() {
        show()
        tap("Bills")
        see("6,500 rupees due").assertIsDisplayed()
        see("Mark Electricity as paid").performClick()
        see("4,200 rupees due").assertIsDisplayed()
        tap("Payments")
        button("Search payments").performTextInput("swiggy")
        see("4 payments found").assertIsDisplayed()
        see("4,400 rupees").assertIsDisplayed()
    }

    @Test fun `every sample month opens on every tab`() {
        show()
        for (scenario in SampleScenario.entries) {
            compose.runOnUiThread { model.choose(scenario) }
            for (tab in Tab.entries) {
                compose.runOnUiThread { model.tab = tab }
                compose.waitForIdle()
            }
            assertEquals(Tab.PAYMENTS, model.tab)
        }
    }

    @Test @Config(fontScale = 2f) fun `large text keeps the number and the tabs`() {
        show()
        exactly("16,700 rupees").assertIsDisplayed()
        tap("Payments")
        see("25 payments this month").assertExists()
    }
}
