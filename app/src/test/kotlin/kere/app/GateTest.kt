package kere.app

import kere.app.data.Checked
import kere.app.data.Gate
import kere.app.data.Seal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Kere's own password: what is kept, what a wrong try costs, and what cannot be got round. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class GateTest {
    private var now = 0L
    private val file = File.createTempFile("kere", ".lock").apply { delete(); deleteOnExit() }
    private val seal = object : Seal {
        var broken = false
        override fun close(plain: ByteArray) = "SEALED".encodeToByteArray() + plain.map { (it + 1).toByte() }
        override fun open(stored: ByteArray): ByteArray { check(!broken); return stored.drop(6).map { (it - 1).toByte() }.toByteArray() }
        override fun isClosed(stored: ByteArray) = true
    }
    private fun gate() = Gate(file, seal, rounds = 1000, tick = { now })
    private fun Gate.tryIt(password: String) = runBlocking { check(password) }

    @Test fun thePasswordOpensAndNothingElseDoes() {
        val g = gate()
        assertFalse(g.on)
        runBlocking { assertTrue(g.set("river-stone-42")) }
        assertTrue(g.on)
        assertEquals(Checked.Right, g.tryIt("river-stone-42"))
        assertEquals(Checked.Wrong(0), g.tryIt("river-stone-43"))
        assertEquals(Checked.Wrong(0), g.tryIt("River-Stone-42"))
        assertEquals(Checked.Wrong(0), g.tryIt(""))
    }

    @Test fun thePasswordIsNotInTheFile() {
        runBlocking { gate().set("river-stone-42") }
        val stored = file.readBytes().decodeToString()
        val opened = seal.open(file.readBytes()).decodeToString()
        assertFalse(stored.contains("river")); assertFalse(opened.contains("river"))
        assertTrue("The file is locked like the record", stored.startsWith("SEALED"))
        assertFalse(stored.contains("salt"))
    }

    @Test fun itIsStillThereAfterKereCloses() {
        runBlocking { gate().set("river-stone-42") }
        val later = gate()
        assertTrue(later.on)
        assertEquals(Checked.Right, later.tryIt("river-stone-42"))
    }

    @Test fun fiveWrongTriesMeanAWaitThatGrows() {
        val g = gate()
        runBlocking { g.set("river-stone-42") }
        repeat(4) { assertEquals(Checked.Wrong(0), g.tryIt("guess $it")) }
        assertEquals(Checked.Wrong(30_000), g.tryIt("guess 5"))
        // During the wait nothing is checked, not even the right password.
        assertEquals(Checked.Wait(30_000), g.tryIt("river-stone-42"))
        now += 29_000
        assertEquals(Checked.Wait(1_000), g.tryIt("river-stone-42"))
        now += 1_000
        assertEquals(Checked.Wrong(60_000), g.tryIt("guess 6"))
        now += 60_000
        assertEquals(Checked.Wrong(300_000), g.tryIt("guess 7"))
        now += 300_000
        assertEquals(Checked.Wrong(900_000), g.tryIt("guess 8"))
        now += 900_000
        assertEquals(Checked.Wrong(900_000), g.tryIt("guess 9"))
        now += 900_000
        assertEquals(Checked.Right, g.tryIt("river-stone-42"))
        assertEquals("The right password clears the count", Checked.Wrong(0), g.tryIt("guess again"))
    }

    @Test fun closingKereDoesNotShortenTheWait() {
        val g = gate()
        runBlocking { g.set("river-stone-42") }
        repeat(5) { g.tryIt("guess $it") }
        now += 20_000
        // Kere is closed and opened again: the count was saved, and the wait begins again in full.
        val reopened = gate()
        assertEquals(30_000, reopened.waitLeft())
        assertEquals(Checked.Wait(30_000), reopened.tryIt("river-stone-42"))
        now += 30_000
        assertEquals(Checked.Right, reopened.tryIt("river-stone-42"))
    }

    @Test fun aFileThatCannotBeOpenedKeepsKereLocked() {
        runBlocking { gate().set("river-stone-42") }
        seal.broken = true
        val g = gate()
        assertTrue("Locked, not open", g.on)
        assertEquals(Checked.Unreadable, g.tryIt("river-stone-42"))
        // The phone's key store answers again: no restart is needed.
        seal.broken = false
        assertEquals(Checked.Right, g.tryIt("river-stone-42"))
    }

    @Test fun turningItOffLeavesNothing() {
        val g = gate()
        runBlocking { g.set("river-stone-42") }
        g.setBiometric(byteArrayOf(1, 2, 3), byteArrayOf(9, 9))
        g.clear()
        assertFalse(g.on); assertFalse(file.exists()); assertFalse(gate().on)
    }

    @Test fun aFingerprintOpensOnlyWithTheKeyThatWasLockedAway() {
        val g = gate()
        runBlocking { g.set("river-stone-42") }
        val secret = ByteArray(32) { it.toByte() }
        g.setBiometric(byteArrayOf(5, 6, 7), secret)
        assertTrue(g.state.biometric)
        assertFalse("The key itself is not kept", seal.open(file.readBytes()).decodeToString().contains(android.util.Base64.encodeToString(secret, android.util.Base64.NO_WRAP)))
        assertFalse(g.bioMatches(ByteArray(32)))
        assertTrue(g.bioMatches(secret))
        g.dropBiometric()
        assertFalse(g.bioMatches(secret))
        assertEquals("The password is untouched", Checked.Right, g.tryIt("river-stone-42"))
    }
}
