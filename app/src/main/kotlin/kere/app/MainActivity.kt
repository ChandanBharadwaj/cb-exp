package kere.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.PowerManager
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kere.app.data.AlertListener
import kere.app.data.Places
import kere.app.ui.KereApp
import java.io.File
import java.net.URL
import java.security.KeyStore
import java.time.ZoneId
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val BIO_KEY = "kere-bio"
private const val BIO_CIPHER = "AES/GCM/NoPadding"
/** How long choosing a file may take before Kere asks for the password again. */
private const val ERRAND_MILLIS = 120_000L

class MainActivity : ComponentActivity() {
    private val repo get() = (application as KereApplication).repo
    private val gate get() = (application as KereApplication).gate
    private val model: KereModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = KereModel(repo, AppDevice(application as KereApplication), gate) as T
        }
    }

    private var onPicked: ((String, ByteArray?) -> Unit)? = null
    private var toSave: Pair<ByteArray, (Boolean) -> Unit>? = null
    private var afterAsk: (() -> Unit)? = null
    /** Set while Kere itself has sent the owner to choose a file or a place to save, so coming back does not ask for the password again. */
    private var ownErrand = false
    private var leftAt = 0L

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        ownErrand = false
        val done = onPicked ?: return@registerForActivityResult
        onPicked = null
        if (uri == null) return@registerForActivityResult done("", null)
        // Anything above 10 MB is refused by the reader, so there is no need to hold more than that.
        val bytes = runCatching { contentResolver.openInputStream(uri)?.use { it.readUpTo(10 * 1024 * 1024 + 1) } }.getOrNull()
        done(nameOf(uri), bytes)
    }
    private val saver = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        ownErrand = false
        val (bytes, done) = toSave ?: return@registerForActivityResult
        toSave = null
        val uri = result.data?.data ?: return@registerForActivityResult done(false)
        done(runCatching { contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } != null }.getOrDefault(false))
    }
    private val asker = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { afterAsk?.invoke(); afterAsk = null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = true; isAppearanceLightNavigationBars = false }
        (model.device as AppDevice).host = this
        hideInRecents(repo.store.settings.hideInRecents)
        setContent { KereApp(model) }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
        Places.nameNewPlaces(this, repo)
    }

    override fun onStart() {
        super.onStart()
        // Choosing a file is part of using Kere, but only for a short while.
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > ERRAND_MILLIS && lockIsOn()) model.locked = true
        leftAt = 0L
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations || !lockIsOn()) return
        if (ownErrand) leftAt = SystemClock.elapsedRealtime() else model.locked = true
    }

    private fun lockIsOn() = gate.on || repo.store.settings.lock

    override fun onDestroy() {
        (model.device as AppDevice).let { if (it.host === this) it.host = null }
        super.onDestroy()
    }

    private fun nameOf(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: "Sheet"

    // ── What AppDevice asks of the screen that is showing ──

    fun alertsAllowed(): Boolean =
        Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty().contains(ComponentName(this, AlertListener::class.java).flattenToString())

    private fun start(intent: Intent, fallback: Intent? = null) {
        runCatching { startActivity(intent) }.onFailure { if (fallback != null) runCatching { startActivity(fallback) } }
    }

    private val appSettings get() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    fun openAlertAccess() = start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), appSettings)
    fun lastNotificationAt() = kere.app.data.Heartbeat.lastAt(this)
    fun batteryUnrestricted(): Boolean = getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true
    @SuppressLint("BatteryLife")
    fun openBatterySettings() = start(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")), appSettings)
    fun openAppSettings() = start(appSettings)

    private fun has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    fun placeAccess(): PlaceAccess = when {
        !has(Manifest.permission.ACCESS_COARSE_LOCATION) -> PlaceAccess.NONE
        has(Manifest.permission.ACCESS_BACKGROUND_LOCATION) -> PlaceAccess.ALWAYS
        else -> PlaceAccess.WHILE_OPEN
    }

    /** Android wants the two asked separately: first while the app is open, then all the time. */
    fun askPlaceAccess(done: () -> Unit) {
        afterAsk = done
        if (placeAccess() == PlaceAccess.NONE) asker.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        else asker.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    }

    fun canNotify(): Boolean = Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS)
    fun askNotify(done: () -> Unit) {
        if (Build.VERSION.SDK_INT < 33) return done()
        afterAsk = done
        asker.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
    }

    fun pickFile(done: (String, ByteArray?) -> Unit) {
        onPicked = done
        ownErrand = true
        runCatching { picker.launch(arrayOf("*/*")) }.onFailure { ownErrand = false; onPicked = null; done("", null) }
    }

    fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit) {
        toSave = bytes to done
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name)
        ownErrand = true
        runCatching { saver.launch(intent) }.onFailure { ownErrand = false; toSave = null; done(false) }
    }

    fun openMaps(lat: Double, lon: Double, label: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(label)})")))
    fun buzz() { window.decorView.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY) }

    @android.annotation.SuppressLint("InlinedApi") // Only used on Android 11 and later.
    private val strong = BiometricManager.Authenticators.BIOMETRIC_STRONG
    @android.annotation.SuppressLint("InlinedApi") // Only used on Android 11 and later, below.
    private val lockKinds = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    fun canLock(): Boolean = getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true

    @Suppress("DEPRECATION")
    fun unlock(done: (Boolean) -> Unit) {
        if (!canLock()) return done(true)
        val builder = BiometricPrompt.Builder(this).setTitle("Unlock Kere")
        if (Build.VERSION.SDK_INT >= 30) builder.setAllowedAuthenticators(lockKinds) else builder.setDeviceCredentialAllowed(true)
        builder.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = done(true)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = done(false)
        })
    }

    // ── Fingerprint or face ──
    // Kere does not take the phone's word that a finger matched. A random key is locked away under a Keystore key
    // that only a strong fingerprint or face releases, and the lock opens only when that same key comes back.
    // Android throws the Keystore key away if a fingerprint or face is added, so a new finger cannot open Kere.

    fun canBiometric(): Boolean {
        val manager = getSystemService(BiometricManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= 30) manager.canAuthenticate(strong) == BiometricManager.BIOMETRIC_SUCCESS else manager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun bioKey(): SecretKey? = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(BIO_KEY, null) as? SecretKey

    private fun newBioKey(): SecretKey {
        bioForget()
        val spec = KeyGenParameterSpec.Builder(BIO_KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= 30) spec.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec.build()) }.generateKey()
    }

    fun bioForget() {
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(BIO_KEY) }
    }

    /** Shows Android's fingerprint or face sheet. [done] gets the cipher once it may be used, or null. It is called once. */
    private fun askBiometric(title: String, other: String, cipher: Cipher, done: (Cipher?) -> Unit) {
        var answered = false
        fun answer(c: Cipher?) { if (!answered) { answered = true; done(c) } }
        val builder = BiometricPrompt.Builder(this).setTitle(title).setNegativeButton(other, mainExecutor) { _, _ -> answer(null) }
        if (Build.VERSION.SDK_INT >= 30) builder.setAllowedAuthenticators(strong)
        runCatching {
            builder.build().authenticate(BiometricPrompt.CryptoObject(cipher), CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = answer(result?.cryptoObject?.cipher)
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = answer(null)
            })
        }.onFailure { answer(null) }
    }

    /** Android's sheet is only ever put up over Kere itself, never over whatever else is on the screen. */
    private fun inFront() = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)

    fun bioClose(secret: ByteArray, done: (ByteArray?) -> Unit) {
        if (!inFront()) return done(null)
        val cipher = runCatching { Cipher.getInstance(BIO_CIPHER).apply { init(Cipher.ENCRYPT_MODE, newBioKey()) } }.getOrNull() ?: return done(null)
        askBiometric("Confirm it is you", "Cancel", cipher) { ready ->
            val blob = ready?.let { c -> runCatching { byteArrayOf(c.iv.size.toByte()) + c.iv + c.doFinal(secret) }.getOrNull() }
            if (blob == null) bioForget()
            done(blob)
        }
    }

    fun bioOpen(blob: ByteArray, done: (Bio) -> Unit) {
        if (!inFront()) return done(Bio.No)
        val key = runCatching { bioKey() }.getOrNull() ?: return done(Bio.Changed)
        val ivSize = blob.firstOrNull()?.toInt() ?: return done(Bio.Changed)
        if (ivSize <= 0 || blob.size <= 1 + ivSize) return done(Bio.Changed)
        val cipher = try {
            Cipher.getInstance(BIO_CIPHER).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, blob, 1, ivSize)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            return done(Bio.Changed)
        } catch (e: Exception) {
            return done(Bio.No)
        }
        askBiometric("Unlock Kere", "Use password", cipher) { ready ->
            val secret = ready?.let { c -> runCatching { c.doFinal(blob, 1 + ivSize, blob.size - 1 - ivSize) }.getOrNull() }
            done(if (secret != null) Bio.Opened(secret) else Bio.No)
        }
    }

    fun hideInRecents(hide: Boolean) {
        // A locked app is never shown in recent apps or in a screenshot, whatever the other switch says.
        if (hide || lockIsOn()) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/** Reads at most [limit] bytes and stops. Written out because the system's own call for this needs Android 13. */
internal fun java.io.InputStream.readUpTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

/**
 * The Device the screens talk to. It outlives any one screen, and passes on what needs a screen
 * to whichever one is showing.
 */
class AppDevice(private val app: KereApplication) : Device {
    var host: MainActivity? = null
    private val tiles = File(app.cacheDir, "tiles").apply { mkdirs() }

    override val zone: ZoneId get() = ZoneId.systemDefault()
    override fun now() = System.currentTimeMillis()
    override fun brand() = Build.MANUFACTURER.lowercase()
    override fun alertsAllowed() = host?.alertsAllowed() ?: false
    override fun openAlertAccess() { host?.openAlertAccess() }
    override fun lastNotificationAt() = kere.app.data.Heartbeat.lastAt(app)
    override fun batteryUnrestricted() = host?.batteryUnrestricted() ?: false
    override fun openBatterySettings() { host?.openBatterySettings() }
    override fun openAppSettings() { host?.openAppSettings() }
    override fun placeAccess() = host?.placeAccess() ?: PlaceAccess.NONE
    override fun askPlaceAccess(done: () -> Unit) { host?.askPlaceAccess(done) ?: done() }
    override fun canNotify() = host?.canNotify() ?: false
    override fun askNotify(done: () -> Unit) { host?.askNotify(done) ?: done() }
    override fun pickFile(done: (String, ByteArray?) -> Unit) { host?.pickFile(done) ?: done("", null) }
    override fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit) { host?.saveFile(name, mime, bytes, done) ?: done(false) }
    override fun openMaps(lat: Double, lon: Double, label: String) { host?.openMaps(lat, lon, label) }
    override fun buzz() { host?.buzz() }
    override fun canLock() = host?.canLock() ?: false
    override fun unlock(done: (Boolean) -> Unit) { host?.unlock(done) ?: done(false) }
    override fun canBiometric() = host?.canBiometric() ?: false
    override fun bioClose(secret: ByteArray, done: (ByteArray?) -> Unit) { host?.bioClose(secret, done) ?: done(null) }
    override fun bioOpen(blob: ByteArray, done: (Bio) -> Unit) { host?.bioOpen(blob, done) ?: done(Bio.No) }
    override fun bioForget() { runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(BIO_KEY) } }
    override fun hideInRecents(hide: Boolean) { host?.hideInRecents(hide) }

    override fun forget(everything: Boolean) {
        tiles.listFiles()?.forEach { it.delete() }
        if (everything) {
            app.getSystemService(android.app.NotificationManager::class.java)?.cancelAll()
            kere.app.data.Heartbeat.clear(app)
        }
    }

    /** Map pictures are kept on the phone for 30 days, so a map seen once opens again without a connection. */
    override fun tile(url: String): ByteArray? {
        val file = File(tiles, Integer.toHexString(url.hashCode()) + "-" + url.length)
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < 30L * 86_400_000) return runCatching { file.readBytes() }.getOrNull()
        // Only an encrypted connection is ever used, whatever address was saved.
        if (!url.startsWith("https://")) return null
        val bytes = runCatching {
            val c = URL(url).openConnection() as javax.net.ssl.HttpsURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "Kere/1.0 (Android; personal money app)")
            try { if (c.responseCode == 200) c.inputStream.use { it.readUpTo(2 * 1024 * 1024) } else null } finally { c.disconnect() }
        }.getOrNull()
        if (bytes != null) runCatching { file.writeBytes(bytes) }
        return bytes ?: runCatching { file.takeIf { it.exists() }?.readBytes() }.getOrNull()
    }
}
