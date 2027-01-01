package kere.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** How the saved file is locked on its way to the disk and opened on its way back. */
interface Seal {
    fun close(plain: ByteArray): ByteArray
    /** Gives back the bytes that were closed. A file saved before there was a seal is given back as it is. */
    fun open(stored: ByteArray): ByteArray
    fun isClosed(stored: ByteArray): Boolean

    /** No lock, for tests that run without a phone. */
    object None : Seal {
        override fun close(plain: ByteArray) = plain
        override fun open(stored: ByteArray) = stored
        override fun isClosed(stored: ByteArray) = true
    }
}

/**
 * Locks the file with AES-256-GCM. The key is made and kept by the phone's Android Keystore, in its secure
 * hardware where the phone has it, and can never be copied out: the file is unreadable anywhere but on this phone.
 * The key needs no fingerprint, because payment alerts are saved while the phone is in a pocket.
 */
class KeystoreSeal(private val alias: String = "kere-data") : Seal {
    private val mark = "KERE1".encodeToByteArray()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    override fun isClosed(stored: ByteArray) = stored.size > mark.size && stored.copyOfRange(0, mark.size).contentEquals(mark)

    override fun close(plain: ByteArray): ByteArray {
        // The Keystore picks a fresh starting value for every save, which GCM needs.
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val locked = cipher.doFinal(plain)
        return mark + byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + locked
    }

    override fun open(stored: ByteArray): ByteArray {
        if (!isClosed(stored)) return stored
        val ivSize = stored[mark.size].toInt()
        val from = mark.size + 1
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, stored, from, ivSize)) }
        return cipher.doFinal(stored, from + ivSize, stored.size - from - ivSize)
    }
}
