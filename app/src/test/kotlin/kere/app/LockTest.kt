package kere.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kere.money.Sample
import kere.money.toBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The password and the fingerprint, used on the real screens the way the owner would. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class LockTest {
    @get:Rule val compose = createComposeRule()
    private val device = FakeDevice()
    private var record = Sample.store
    private val m by lazy { modelOf(record, device) }

    private fun start() { compose.mainClock.autoAdvance = false; compose.show(m); settle() }
    private fun settle() = repeat(8) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(250) }
    /** Waits for work done off the screen's thread, such as checking a password. */
    private fun until(what: String, done: () -> Boolean) {
        repeat(200) { if (done()) return; Thread.sleep(15); settle() }
        error("Never happened: $what")
    }
    private fun tap(text: String) {
        val all = compose.onAllNodes((hasText(text) or hasContentDescription(text, substring = true)) and hasClickAction())
        val count = all.fetchSemanticsNodes().size
        check(count > 0) { "Nothing to tap named $text" }
        val node = all[count - 1]
        runCatching { node.performScrollTo() }
        node.performClick(); settle()
    }
    private fun field(label: String): SemanticsNodeInteraction = compose.onNode(hasSetTextAction() and hasContentDescription(label))
    private fun type(label: String, text: String) { field(label).also { runCatching { it.performScrollTo() } }.performTextReplacement(text); settle() }
    private fun sees(text: String) = compose.onNode(hasText(text, substring = true)).assertIsDisplayed()
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun setPassword(password: String = "river-stone-42") {
        compose.runOnUiThread { m.open("privacy") }; settle()
        tap("Set a password")
        type("Password", password); type("Type it again", password)
        tap("Set a password")
        until("the password is set") { m.gate.state.on && m.pages.lastOrNull()?.id == "privacy" }
    }
    /** What happens when the owner leaves Kere and comes back. */
    private fun leaveAndReturn() { compose.runOnUiThread { m.closePages(); m.locked = true }; settle() }
    private fun unlock(password: String) { type("Password", password); tap("Unlock") }

    @Test fun aPasswordIsSetAndThenAsked() {
        start()
        assertFalse(m.locked)
        setPassword()
        sees("Kere asks for your password each time it opens.")
        assertFalse("Setting it does not lock the owner out at once", m.locked)
        leaveAndReturn()
        sees("Kere is locked")
        unlock("river-stone-24")
        until("the wrong password is refused") { shows("That is not the password.") }
        assertTrue(m.locked)
        unlock("river-stone-42")
        until("the right password opens Kere") { !m.locked }
        assertFalse(shows("Kere is locked"))
    }

    @Test fun aShortOrMistypedPasswordIsNotTaken() {
        start()
        compose.runOnUiThread { m.open("password") }; settle()
        type("Password", "abc12"); type("Type it again", "abc12")
        tap("Set a password"); settle()
        assertFalse(m.gate.on)
        type("Password", "abc123"); type("Type it again", "abc124")
        sees("The two are not the same.")
        tap("Set a password"); settle()
        assertFalse(m.gate.on)
    }

    @Test fun wrongTriesMeanAWait() {
        start(); setPassword(); leaveAndReturn()
        repeat(5) { n -> unlock("guess-number-$n"); until("try $n is counted") { m.gate.state.wrong == n + 1 } }
        until("the wait is shown") { shows("Too many wrong tries. Try again in 30 seconds.") }
        // Even the right password waits.
        type("Password", "river-stone-42"); tap("Unlock"); settle()
        assertTrue(m.locked)
        device.ticks += 31_000
        compose.mainClock.advanceTimeBy(1_000); settle()
        unlock("river-stone-42")
        until("Kere opens after the wait") { !m.locked }
    }

    @Test fun aFingerprintOpensKereAndAChangedOneDoesNot() {
        start(); setPassword()
        tap("Unlock with fingerprint or face")
        assertTrue(m.gate.state.biometric)
        leaveAndReturn()
        until("the fingerprint opens Kere without typing") { !m.locked }

        // A finger that is not known leaves Kere locked, and the password still works.
        device.finger = "unknown"
        leaveAndReturn()
        assertTrue(m.locked)
        tap("Use fingerprint or face")
        assertTrue(m.locked)
        unlock("river-stone-42")
        until("the password opens Kere") { !m.locked }

        // Someone adds their own finger to the phone: Android throws the key away, and Kere wants the password.
        device.finger = "changed"
        leaveAndReturn()
        until("the owner is told") { shows("have changed, so Kere needs the password") }
        assertTrue(m.locked)
        assertFalse(m.gate.state.biometric)
        assertFalse(device.bioKey)
        unlock("river-stone-42")
        until("the password opens Kere") { !m.locked }
    }

    @Test fun theFingerprintIsNotOfferedWhereThePhoneHasNone() {
        device.fingerprint = false
        start(); setPassword()
        sees("This phone has no fingerprint or face set up")
        leaveAndReturn()
        assertFalse(shows("Use fingerprint or face"))
    }

    @Test fun changingOrTurningOffNeedsTheCurrentPassword() {
        start(); setPassword()
        tap("Change the password")
        type("Current password", "not-the-one"); type("New password", "green-ladder-7"); type("Type it again", "green-ladder-7")
        tap("Change the password")
        until("the wrong current password is refused") { shows("That is not the current password.") }
        type("Current password", "river-stone-42")
        tap("Change the password")
        until("the password is changed") { m.pages.lastOrNull()?.id == "privacy" }
        leaveAndReturn()
        unlock("river-stone-42")
        until("the old password is refused") { shows("That is not the password.") }
        unlock("green-ladder-7")
        until("the new password opens Kere") { !m.locked }

        compose.runOnUiThread { m.open("privacy") }; settle()
        tap("Turn off the password")
        type("Current password", "green-ladder-7")
        tap("Turn off the password")
        until("the password is off") { !m.gate.on }
        sees("Set a password")
    }

    @Test fun forgettingThePasswordCostsEverythingOnThePhone() {
        start(); setPassword()
        tap("Unlock with fingerprint or face")
        device.finger = "unknown"
        leaveAndReturn()
        tap("Forgot the password")
        sees("Kere cannot show your password or reset it.")
        tap("Delete everything"); settle()
        assertTrue("Nothing happens until DELETE is typed", m.locked && m.store.payments.isNotEmpty())
        type("Type DELETE to confirm", "DELETE")
        tap("Delete everything")
        assertFalse(m.locked)
        assertFalse(m.gate.on)
        assertFalse(device.bioKey)
        assertEquals(0, m.store.payments.size)
        assertEquals(listOf(true), device.forgot)
        sees("Welcome to Kere")
    }

    @Test fun thePasswordIsNeverInABackupAndARestoreDoesNotRemoveIt() {
        start(); setPassword()
        val backup = m.store.toBackup()
        assertFalse(backup.contains(m.gate.state.hash)); assertFalse(backup.contains(m.gate.state.salt)); assertFalse(backup.contains("river"))
        compose.runOnUiThread { m.edit { kere.money.freshStore() } }; settle()
        assertTrue("Replacing the record leaves the password in place", m.gate.on)
    }

    @Test fun setupOffersThePasswordAndTheFingerprint() {
        record = kere.money.freshStore()
        start()
        sees("It starts from today")
        compose.runOnUiThread { m.open("set-lock") }; settle()
        sees("Lock Kere?")
        tap("Set a password")
        type("Password", "river-stone-42"); type("Type it again", "river-stone-42")
        tap("Set a password")
        until("setup shows the password is set") { shows("Kere is locked with your password") }
        tap("Unlock with fingerprint or face")
        assertTrue(m.gate.state.biometric)
        tap("Continue")
        sees("Try it once")
        // Leaving to make the test payment locks Kere; coming back, the fingerprint opens it on the same step.
        compose.runOnUiThread { m.locked = true }; settle()
        until("the fingerprint opens Kere") { !m.locked }
        sees("Try it once")
    }
}
