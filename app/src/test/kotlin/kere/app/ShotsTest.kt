package kere.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kere.money.Sample
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws screens with the sample month and saves pictures of them. Run with -Dshots=home,spending. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class ShotsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pictures() {
        val wanted = System.getProperty("shots").orEmpty().split(',').filter { it.isNotBlank() }
        if (wanted.isEmpty()) return
        val m = modelOf(Sample.store)
        compose.show(m)
        for (name in wanted) {
            m.closePages(); m.closePanel(); m.map = null
            when (name) {
                in Tab.entries.map { it.name.lowercase() } -> m.go(Tab.valueOf(name.uppercase()))
                "pay" -> m.show(Panel.Pay(m.store.payments.last().id))
                "cat" -> m.show(Panel.Cat(m.month.categories.first().category))
                "add" -> m.show(Panel.Add)
                "map" -> m.map = MapAt(null, false)
                else -> m.open(name.substringBefore(':'), name.substringAfter(':', ""))
            }
            compose.mainClock.advanceTimeBy(1500)
            compose.shot(name.replace(':', '-'))
        }
    }
}
