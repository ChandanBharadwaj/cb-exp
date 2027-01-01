package kere.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.swipeUp
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xhdpi")
class LakeScreenTest {
    @get:Rule val compose = createComposeRule()
    private val lake = LakeController(MemoryLastSeen(), {}, { 390 })

    @Before fun start() {
        // The clock is stepped by hand because idle water never lets the screen settle.
        compose.mainClock.autoAdvance = false
        lake.openWithoutScene()
    }

    private fun show(scene: SceneStatus = SceneStatus.Loading) {
        compose.setContent { LakeScreen(lake, scene, picture = { }) }
        pass(200)
    }

    private fun pass(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    private fun see(words: String) = compose.onNodeWithContentDescription(words, substring = true)

    @Test fun `the number opens the calculation`() {
        show()
        see("16,700 rupees left").performClick()
        pass(1_000)
        see("How much room is left").assertIsDisplayed()
        see("Money you control").assertExists()
    }

    @Test fun `a swipe up dives and the top number rises again`() {
        show()
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.3f, durationMillis = 200) }
        pass(1_500)
        assertEquals(Layer.SHALLOWS, lake.layer)
        see("Food delivery, 6,840 rupees spent").assertExists()
        see("16,700 rupees left").performClick()
        pass(1_500)
        assertEquals(Layer.SURFACE, lake.layer)
    }

    @Test fun `a screen reader can open a float and plan a cut without a gesture`() {
        show()
        see("Shallows").performClick()
        pass(1_500)
        see("Food delivery, 6,840").performSemanticsAction(SemanticsActions.OnClick)
        pass(400)
        see("Cut").performSemanticsAction(SemanticsActions.SetProgress) { it(50f) }
        pass(200)
        see("Month ends with 176 rupees left, estimate.").assertExists()
        see("Keep a 50% cut").performClick()
        pass(400)
        see("Plan: 0 rupees of 2,470 rupees used").assertExists()
    }

    @Test fun `without 3D the numbers are still there`() {
        show(SceneStatus.Unavailable)
        pass(1_000)
        see("3D is not available on this phone.").assertIsDisplayed()
        see("Room left").assertExists()
    }

    @Test @Config(fontScale = 2f) fun `large text lists the objects below the scene`() {
        show()
        see("Ugadi, 7 Apr").assertExists()
        see("Shallows").performClick()
        pass(1_500)
        see("Groceries, 7,250 rupees spent").assertExists()
    }
}
