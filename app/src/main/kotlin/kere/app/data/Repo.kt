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

/**
 * The one place the app's data lives. The whole record is kept in memory and written to one file,
 * first to a new file and then swapped in, so a crash can never leave half a save.
 */
class Repo(private val file: File, private val writer: ExecutorService = Executors.newSingleThreadExecutor()) {
    private val atomic = AtomicFile(file)
    private val state = MutableStateFlow(load())
    val flow: StateFlow<Store> get() = state
    val store: Store get() = state.value

    /** Set when the saved file could not be read. The unreadable file is kept beside it, never deleted. */
    var damaged: Boolean = false
        private set

    private fun load(): Store {
        if (!file.exists()) return freshStore()
        return try {
            storeFromJson(atomic.readFully().decodeToString())
        } catch (e: Exception) {
            damaged = true
            file.copyTo(File(file.parentFile, "kere-unreadable-${System.currentTimeMillis()}.json"), overwrite = true)
            freshStore()
        }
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
        val out = atomic.startWrite()
        try {
            out.write(store.toJson().encodeToByteArray())
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
        }
    }
}
