package kere.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kere.money.Sample
import kere.money.addPayment
import kere.money.askAbout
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
        var store = Sample.store
        if (System.getProperty("store") == "q") {
            val now = Sample.millis(Sample.today)
            for ((payee, rupees, out) in listOf(Triple("Ravi", 1200L, false), Triple("Croma", 18500L, true), Triple("9876543210@ybl", 900L, true), Triple("LIC", 3400L, true))) {
                store = store.addPayment(Sample.payment(payee, rupees, Sample.today, out = out))
                store = store.askAbout(store.payments.last().id, now)
            }
        }
        val device = FakeDevice()
        if (System.getProperty("store") == "fresh") store = kere.money.freshStore()
        if (System.getProperty("store") == "rich") { store = Rich.store; device.tiles = Rich::tile }
        val m = modelOf(store, device)
        // Some screens have an animation that never ends, so the clock is moved by hand.
        // -Dscreen=small draws a small phone with large text, the hardest case for fitting things in.
        if (System.getProperty("screen") == "small") { org.robolectric.RuntimeEnvironment.setQualifiers("w360dp-h640dp-xhdpi"); org.robolectric.RuntimeEnvironment.setFontScale(1.3f) }
        compose.mainClock.autoAdvance = false
        compose.show(m)
        for (name in wanted) {
            compose.runOnUiThread {
                m.closePages(); m.closePanel(); m.map = null
                when (name) {
                    in Tab.entries.map { it.name.lowercase() } -> m.go(Tab.valueOf(name.uppercase()))
                    "pay" -> m.show(Panel.Pay(m.store.payments.last().id))
                    "cat" -> m.show(Panel.Cat(m.month.categories.first().category))
                    "add" -> m.show(Panel.Add)
                    "map" -> m.map = MapAt(null, false)
                    "map-place" -> m.map = MapAt(m.store.places.first { it.name == "Home" }.id, true)
                    "place" -> m.show(Panel.PlaceAt(m.store.places.first { it.name == "Home" }.id))
                    "by-place" -> { m.byPlace = true; m.go(Tab.SPENDING) }
                    "month-end" -> m.open(name, "2026-12")
                    "bill", "edit-bill" -> m.open(name, m.store.bills.first { it.name == "Electricity" }.id.toString())
                    "festival" -> m.open(name, m.store.festivals.first { it.name == "Ugadi" }.id.toString())
                    "account" -> m.open(name, m.store.accounts.first().id.toString())
                    "locked", "locked-finger", "privacy-on", "password-change", "set-lock-on" -> {
                        // These are drawn as they look once a password is set.
                        kotlinx.coroutines.runBlocking { m.gate.set("river-stone-42") }
                        device.finger = "unknown"; device.bioKey = true
                        if (name == "locked-finger" || name == "privacy-on" || name == "set-lock-on") m.gate.setBiometric(byteArrayOf(1), byteArrayOf(2))
                        when (name) { "privacy-on" -> m.open("privacy"); "password-change" -> m.open("password"); "set-lock-on" -> m.open("set-lock"); else -> m.locked = true }
                    }
                    else -> m.open(name.substringBefore(':'), name.substringAfter(':', ""))
                }
            }
            repeat(8) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(250) }
            compose.shot(name.replace(':', '-'))
        }
    }
}
