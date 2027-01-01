package kere.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import kere.app.ui.*
import kere.money.Category
import androidx.compose.ui.test.performTouchInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every shared part once on each ground, to be looked at. Run with -Dshots=kit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h1400dp-xhdpi", application = android.app.Application::class)
class KitShotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun parts() {
        if ("kit" !in System.getProperty("shots").orEmpty()) return
        var dark by androidx.compose.runtime.mutableStateOf(false)
        run {
            compose.setContent {
                val all = @androidx.compose.runtime.Composable {
                    Column(Modifier.fillMaxSize().background(if (dark) Ink.ink else Ink.paper).padding(20.dp)) {
                        H2("Bills coming up", top = 0.dp); Hint("This money is already kept aside.")
                        ItemRow("Ramesh Kirana", "Groceries, Home", "₹720", dot = Category.GROCERIES.colour(), onClick = {})
                        ItemRow("Electricity", "22 Jan, in 3 days", "₹2,300", trailing = { SideButton("Mark paid") {} })
                        Pills(listOf(1 to "Groceries", 2 to "Food delivery", 3 to "Shopping", 4 to "Transport"), 2, dots = { Category.entries[it].colour() }) {}
                        Pair2(listOf(false to "By type", true to "By place"), false) {}
                        Toggle("Always use this for Truffles", true) {}; Toggle("One time", false, "Leave it out of the estimate") {}
                        Label("Income"); MoneyField("120000", "Income") {}
                        TextInput("", "Name, category or place") {}
                        FlowSlider(40f, 100f, 10f, "Cut") {}
                        FillBar(0.33f, Category.FESTIVALS.colour())
                        KeyValue("Income", "₹1,20,000"); KeyValue("Yours to spend", "₹43,000", total = true)
                        NoteBox { T("₹1,200 from Ravi. What is it?", Type.label); Choices(listOf("Paid back", "Extra income", "Refund", "Own transfer")) {} }
                        Fold("What Kere read", open = true) { Hint("Paid ₹720 to Ramesh Kirana") }
                        Steps(listOf("Battery" to "Set to Unrestricted", "Sleeping apps" to ""))
                        LinkButton("See all payments") {}; LinkButton("Delete", bad = true) {}
                        MainButton("Continue") {}; QuietButton("Skip") {}
                    }
                }
                if (dark) OnInk { all() } else all()
            }
        }
        compose.shot("kit")
        dark = true
        compose.shot("kit-dark")
    }

    /** The buttons by themselves, at rest and held down. Run with -Dshots=buttons. */
    @Test fun buttons() {
        if ("buttons" !in System.getProperty("shots").orEmpty()) return
        compose.setContent {
            val all = @androidx.compose.runtime.Composable { dark: Boolean ->
                Column(Modifier.background(if (dark) Ink.ink else Ink.paper).padding(20.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    MainButton(if (dark) "Continue " else "Continue") {}
                    MainButton(if (dark) "Add ₹250 " else "Add ₹250") {}
                    MainButton("Delete everything", danger = true) {}
                    MainButton("Unlock", enabled = false) {}
                    QuietButton(if (dark) "Not now " else "Not now") {}
                    ItemRow("Electricity", "22 Jan, in 3 days", "₹2,300", trailing = { SideButton("Mark paid") {} })
                    ItemRow("Ramesh Kirana", "Groceries, Home", "₹720", dot = Category.GROCERIES.colour(), onClick = {})
                    LinkButton("See all payments") {}
                }
            }
            Column { all(false); OnInk { all(true) } }
        }
        compose.shot("buttons")
        compose.mainClock.autoAdvance = false
        fun hold(text: String, x: Float) = compose.onNode(androidx.compose.ui.test.hasText(text) and androidx.compose.ui.test.hasClickAction()).performTouchInput { down(androidx.compose.ui.geometry.Offset(width * x, height * 0.5f)) }
        hold("Continue", 0.3f); compose.mainClock.advanceTimeBy(200); compose.shot("buttons-held-1")
        compose.mainClock.autoAdvance = true; compose.waitForIdle()
    }
}
