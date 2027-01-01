package kere.app.data

import android.util.AtomicFile
import kere.money.Store
import kere.money.freshStore
import kere.money.storeFromJson
import kere.money.toJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

private const val ASIDE = "kere-unreadable-"

/**
 * The one place the app's data lives. The whole record is kept in memory and written to one file,
 * first to a new file and then swapped in, so a crash can never leave half a save. On a phone the file is locked
 * with a key only that phone holds ([KeystoreSeal]).
 */
class Repo(private val file: File, private val writer: ExecutorService = Executors.newSingleThreadExecutor(), private val seal: Seal = Seal.None) {
    private val atomic = AtomicFile(file)
    /** Set when the file on the disk was saved before it was locked, so it is saved again, locked. */
    private var savedOpen = false

    /** Set when the saved file could not be read. The unreadable file is kept beside it, never deleted by itself. */
    var damaged: Boolean = false
        private set
    private val state = MutableStateFlow(load())

    init {
        if (savedOpen) writer.execute { save(state.value) }
    }

    val flow: StateFlow<Store> get() = state
    val store: Store get() = state.value

    private fun load(): Store {
        val main = if (!file.exists()) null else try {
            val stored = atomic.readFully()
            savedOpen = !seal.isClosed(stored)
            storeFromJson(opened(stored).decodeToString())
        } catch (e: Exception) {
            damaged = true
            savedOpen = false
            file.copyTo(File(file.parentFile, "$ASIDE${System.currentTimeMillis()}.json"), overwrite = true)
            null
        }
        if (main != null && main.settings.setupDone) return main
        return recovered() ?: main ?: freshStore()
    }

    /** The phone's key store can fail for a moment, mostly just after the phone starts, so opening is tried three times. */
    private fun opened(stored: ByteArray): ByteArray {
        var last: Exception? = null
        repeat(3) { turn ->
            try { return seal.open(stored) } catch (e: Exception) { last = e; if (turn < 2) Thread.sleep(250) }
        }
        throw last!!
    }

    private fun copies(): List<File> = file.parentFile?.listFiles { f -> f.name.startsWith(ASIDE) }?.sortedByDescending { it.name }.orEmpty()

    /** A file that was put aside because it could not be opened is tried again when there is nothing else: the key may be back. */
    private fun recovered(): Store? = copies().firstNotNullOfOrNull { copy ->
        runCatching { storeFromJson(seal.open(copy.readBytes()).decodeToString()) }.getOrNull()?.takeIf { it.settings.setupDone }
    }?.also { savedOpen = true; damaged = false }

    /**
     * Empties the record and removes every file that held it, for "Delete everything". The file is always written,
     * even when the record in memory was empty already: the file on the disk may still hold the old one.
     */
    fun wipe(): Store = synchronized(this) {
        state.value = freshStore()
        damaged = false
        writer.execute { write(state.value); copies().forEach { it.delete() } }
        state.value
    }

    /** Applies a change and saves it. Changes are applied one at a time, in order. */
    fun update(change: (Store) -> Store): Store = synchronized(this) {
        val next = change(state.value)
        if (next !== state.value) {
            state.value = next
            writer.execute { save(next) }
        }
        next
    }

    private fun save(store: Store) {
        if (store !== state.value) return // A newer one is already waiting to be written.
        write(store)
    }

    private fun write(store: Store) {
        val out = atomic.startWrite()
        try {
            out.write(seal.close(store.toJson().encodeToByteArray()))
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
        }
    }
}
