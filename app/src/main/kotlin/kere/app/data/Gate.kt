package kere.app.data

import android.util.AtomicFile
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * What the lock keeps. The password itself is never kept: only a salted hash that is slow to work out,
 * so that trying many passwords takes a long time.
 */
data class GateState(
    val salt: String = "", val hash: String = "", val rounds: Int = 0,
    /** Wrong passwords in a row. */
    val wrong: Int = 0,
    /** A random key that only a fingerprint or face can open, and a hash to know it by. Empty when that is off. */
    val bioBlob: String = "", val bioHash: String = "",
) {
    val on: Boolean get() = hash.isNotEmpty()
    val biometric: Boolean get() = bioBlob.isNotEmpty() && bioHash.isNotEmpty()
}

/** The answer to one try at the password. */
sealed interface Checked {
    data object Right : Checked
    /** Wrong. [waitMillis] is how long before the next try is taken, or 0. */
    data class Wrong(val waitMillis: Long) : Checked
    /** Too many wrong tries: nothing was checked. */
    data class Wait(val millis: Long) : Checked
    /** The phone could not open the lock's own file, so nothing could be checked. */
    data object Unreadable : Checked
}

/**
 * Kere's own password. It is kept apart from the money record, in a file of its own, so that it is never in a
 * backup, never changed by a restore or an undo, and gone only when the owner turns it off or deletes everything.
 *
 * The password decides who may look. It is not the key to the record: alerts are saved while Kere is locked,
 * so the record's key stays with the phone (see [KeystoreSeal]).
 */
class Gate(
    private val file: File, private val seal: Seal = Seal.None, private val rounds: Int = ROUNDS,
    /** Time that only moves forward and cannot be set by hand, in milliseconds. */
    private val tick: () -> Long = { android.os.SystemClock.elapsedRealtime() },
) {
    private val atomic = AtomicFile(file)

    /** Set when the file is there and cannot be opened. Kere then stays locked, because it cannot know the password. */
    var unreadable by mutableStateOf(false)
        private set
    var state by mutableStateOf(load())
        private set

    /**
     * A wait is counted from here. It starts again each time Kere starts, so closing Kere, restarting the phone
     * or changing the phone's clock never shortens it.
     */
    private var waitFrom = tick()

    val on: Boolean get() = unreadable || state.on

    private fun load(): GateState {
        if (!file.exists()) return GateState().also { unreadable = false }
        repeat(3) { attempt ->
            runCatching { fromText(seal.open(atomic.readFully()).decodeToString()) }.onSuccess { unreadable = false; return it }
            if (attempt < 2) Thread.sleep(250)
        }
        unreadable = true
        return GateState()
    }

    /** Keeps [next], and writes it. Returns false if the phone could not write it; it is still in force until Kere closes. */
    private fun save(next: GateState): Boolean {
        state = next
        val out = runCatching { atomic.startWrite() }.getOrNull() ?: return false
        return try {
            out.write(seal.close(toText(next).encodeToByteArray()))
            atomic.finishWrite(out)
            true
        } catch (e: Exception) {
            atomic.failWrite(out)
            false
        }
    }

    /** How long until the next try is taken, in milliseconds. */
    fun waitLeft(): Long = (waitFor(state.wrong) - (tick() - waitFrom)).coerceAtLeast(0)

    /** Sets the password, or changes it. The caller has already checked the old one. Returns false if it could not be saved. */
    suspend fun set(password: String): Boolean {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = withContext(Dispatchers.Default) { slowHash(password, salt, rounds) }
        val before = state
        if (save(state.copy(salt = text(salt), hash = text(hash), rounds = rounds, wrong = 0))) { unreadable = false; return true }
        state = before
        return false
    }

    /** Tries a password. A wrong one is counted, and after five in a row each new try has to wait. */
    suspend fun check(password: String): Checked {
        if (unreadable) state = load()
        if (unreadable || !state.on) return Checked.Unreadable
        waitLeft().let { if (it > 0) return Checked.Wait(it) }
        val now = state
        val hash = withContext(Dispatchers.Default) { slowHash(password, bytes(now.salt), now.rounds) }
        if (MessageDigest.isEqual(hash, bytes(now.hash))) {
            if (now.wrong != 0) save(state.copy(wrong = 0))
            return Checked.Right
        }
        // The count is written before the answer is given, so it cannot be lost by closing Kere.
        save(state.copy(wrong = state.wrong + 1))
        waitFrom = tick()
        return Checked.Wrong(waitLeft())
    }

    /** Keeps what a fingerprint or face will open: [blob] is [secret] locked by the phone, and only a hash of [secret] stays here. */
    fun setBiometric(blob: ByteArray, secret: ByteArray) { save(state.copy(bioBlob = text(blob), bioHash = text(sha(secret)))) }

    fun dropBiometric() { if (state.biometric || state.bioBlob.isNotEmpty()) save(state.copy(bioBlob = "", bioHash = "")) }

    fun bioBlob(): ByteArray? = state.takeIf { it.biometric }?.let { bytes(it.bioBlob) }

    /** Whether the phone handed back the very key that was locked away. A match also forgives earlier wrong passwords. */
    fun bioMatches(secret: ByteArray): Boolean {
        val ok = state.biometric && MessageDigest.isEqual(sha(secret), bytes(state.bioHash))
        if (ok && state.wrong != 0) save(state.copy(wrong = 0))
        return ok
    }

    /** Turns the password off and removes every trace of it. */
    fun clear() {
        atomic.delete()
        unreadable = false
        state = GateState()
    }

    companion object {
        const val MIN_LENGTH = 6
        const val MAX_LENGTH = 64
        /** How many times the hash is turned over. About half a second on a phone; far too slow to guess at speed. */
        const val ROUNDS = 310_000

        /** No wait for the first four wrong tries, then 30 seconds, 1 minute, 5 minutes, and 15 minutes from then on. */
        fun waitFor(wrong: Int): Long = when {
            wrong < 5 -> 0L
            wrong == 5 -> 30_000L
            wrong == 6 -> 60_000L
            wrong == 7 -> 300_000L
            else -> 900_000L
        }

        private fun slowHash(password: String, salt: ByteArray, rounds: Int): ByteArray {
            val spec = PBEKeySpec(password.toCharArray(), salt, rounds, 256)
            try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
        }

        private fun toText(s: GateState): String = buildJsonObject {
            put("salt", s.salt); put("hash", s.hash); put("rounds", s.rounds); put("wrong", s.wrong); put("bioBlob", s.bioBlob); put("bioHash", s.bioHash)
        }.toString()

        private fun fromText(text: String): GateState {
            val o = Json.parseToJsonElement(text).jsonObject
            fun word(name: String) = o[name]?.jsonPrimitive?.content.orEmpty()
            return GateState(word("salt"), word("hash"), o.getValue("rounds").jsonPrimitive.int, o["wrong"]?.jsonPrimitive?.int ?: 0, word("bioBlob"), word("bioHash"))
        }

        private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        private fun text(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
        private fun bytes(text: String) = Base64.decode(text, Base64.NO_WRAP)
    }
}
