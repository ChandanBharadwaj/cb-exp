package kere.app

import kere.app.data.Repo
import kere.app.data.Seal
import kere.money.Sample
import kere.money.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit

/** A lock that a test can break, standing in for the phone's key store. */
private class TestSeal : Seal {
    var failures = 0
    private val mark = "LOCKED".encodeToByteArray()
    override fun isClosed(stored: ByteArray) = stored.size >= mark.size && stored.copyOfRange(0, mark.size).contentEquals(mark)
    override fun close(plain: ByteArray) = mark + plain.map { (it.toInt() xor 0x5A).toByte() }
    override fun open(stored: ByteArray): ByteArray {
        if (!isClosed(stored)) return stored
        if (failures > 0) { failures--; error("The key store did not answer") }
        return stored.drop(mark.size).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

private class Now : AbstractExecutorService() {
    override fun execute(command: Runnable) = command.run()
    override fun shutdown() = Unit
    override fun shutdownNow(): MutableList<Runnable> = mutableListOf()
    override fun isShutdown() = false
    override fun isTerminated() = false
    override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
}

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class RepoTest {
    private fun folder() = File.createTempFile("kere", "").let { it.delete(); it.mkdirs(); it }
    private fun payments(repo: Repo) = repo.store.payments.size

    @Test fun aFileSavedOpenIsLockedAtOnce() {
        val file = File(folder(), "kere.json").apply { writeText(Sample.store.toJson()) }
        val seal = TestSeal()
        val repo = Repo(file, Now(), seal)
        assertEquals(Sample.store.payments.size, payments(repo))
        assertTrue("The file is locked after the first start", seal.isClosed(file.readBytes()))
        assertFalse("No amount can be read in the file", file.readText().contains("paise"))
        assertEquals(Sample.store.payments.size, payments(Repo(file, Now(), seal)))
    }

    @Test fun aKeyStoreThatFailsForAMomentLosesNothing() {
        val file = File(folder(), "kere.json")
        val seal = TestSeal()
        Repo(file, Now(), seal).update { Sample.store }
        seal.failures = 2
        val repo = Repo(file, Now(), seal)
        assertFalse(repo.damaged)
        assertEquals(Sample.store.payments.size, payments(repo))
    }

    @Test fun aFileThatCannotBeOpenedIsKeptAndComesBack() {
        val dir = folder()
        val file = File(dir, "kere.json")
        val seal = TestSeal()
        Repo(file, Now(), seal).update { Sample.store }

        seal.failures = 100
        val broken = Repo(file, Now(), seal)
        assertTrue(broken.damaged)
        assertEquals("It starts empty", 0, payments(broken))
        assertEquals("The file is put aside, not lost", 1, dir.listFiles()!!.count { it.name.startsWith("kere-unreadable-") })
        broken.update { it.copy(nextId = it.nextId + 1) } // The empty record is saved over the file.

        seal.failures = 0
        val later = Repo(file, Now(), seal)
        assertFalse(later.damaged)
        assertEquals("With the key back, the record returns by itself", Sample.store.payments.size, payments(later))
    }

    @Test fun deletingEverythingRemovesTheFilesPutAside() {
        val dir = folder()
        val file = File(dir, "kere.json")
        val seal = TestSeal()
        Repo(file, Now(), seal).update { Sample.store }
        seal.failures = 100
        val repo = Repo(file, Now(), seal)
        repo.wipe()
        seal.failures = 0
        assertEquals(listOf("kere.json"), dir.listFiles()!!.map { it.name }.filter { it.endsWith(".json") }.sorted())
        assertEquals("Nothing comes back after a delete", 0, payments(Repo(file, Now(), seal)))
    }
}
