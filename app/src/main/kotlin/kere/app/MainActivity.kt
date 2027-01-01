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
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId

class MainActivity : ComponentActivity(), Device {
    private val repo get() = (application as KereApplication).repo
    private val model: KereModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = KereModel(repo, AppDevice(application as KereApplication)) as T
        }
    }

    private var onPicked: ((String, ByteArray?) -> Unit)? = null
    private var toSave: Pair<ByteArray, (Boolean) -> Unit>? = null
    private var afterAsk: (() -> Unit)? = null

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val done = onPicked ?: return@registerForActivityResult
        onPicked = null
        if (uri == null) return@registerForActivityResult done("", null)
        // Anything above 10 MB is refused by the reader, so there is no need to hold more than that.
        val bytes = runCatching { contentResolver.openInputStream(uri)?.use { it.readNBytes(10 * 1024 * 1024 + 1) } }.getOrNull()
        done(nameOf(uri), bytes)
    }
    private val saver = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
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

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && repo.store.settings.lock) model.locked = true
    }

    override fun onDestroy() {
        (model.device as AppDevice).let { if (it.host === this) it.host = null }
        super.onDestroy()
    }

    private fun nameOf(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: "Sheet"

    // ── The parts of Device that need a screen ──

    override val zone: ZoneId get() = ZoneId.systemDefault()
    override fun now() = System.currentTimeMillis()
    override fun brand() = Build.MANUFACTURER.lowercase()
    override fun tile(url: String): ByteArray? = null

    override fun alertsAllowed(): Boolean =
        Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty().contains(ComponentName(this, AlertListener::class.java).flattenToString())

    private fun start(intent: Intent, fallback: Intent? = null) {
        runCatching { startActivity(intent) }.onFailure { if (fallback != null) runCatching { startActivity(fallback) } }
    }

    private val appSettings get() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    override fun openAlertAccess() = start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), appSettings)
    override fun lastNotificationAt() = kere.app.data.Heartbeat.lastAt(this)
    override fun batteryUnrestricted(): Boolean = getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true
    @SuppressLint("BatteryLife")
    override fun openBatterySettings() = start(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")), appSettings)
    override fun openAppSettings() = start(appSettings)

    private fun has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    override fun placeAccess(): PlaceAccess = when {
        !has(Manifest.permission.ACCESS_COARSE_LOCATION) -> PlaceAccess.NONE
        has(Manifest.permission.ACCESS_BACKGROUND_LOCATION) -> PlaceAccess.ALWAYS
        else -> PlaceAccess.WHILE_OPEN
    }

    /** Android wants the two asked separately: first while the app is open, then all the time. */
    override fun askPlaceAccess(done: () -> Unit) {
        afterAsk = done
        if (placeAccess() == PlaceAccess.NONE) asker.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        else asker.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    }

    override fun canNotify(): Boolean = Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS)
    override fun askNotify(done: () -> Unit) {
        if (Build.VERSION.SDK_INT < 33) return done()
        afterAsk = done
        asker.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
    }

    override fun pickFile(done: (String, ByteArray?) -> Unit) {
        onPicked = done
        runCatching { picker.launch(arrayOf("*/*")) }.onFailure { onPicked = null; done("", null) }
    }

    override fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit) {
        toSave = bytes to done
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name)
        runCatching { saver.launch(intent) }.onFailure { toSave = null; done(false) }
    }

    override fun openMaps(lat: Double, lon: Double, label: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(label)})")))
    override fun buzz() { window.decorView.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }

    private val lockKinds = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    override fun canLock(): Boolean = getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true

    @Suppress("DEPRECATION")
    override fun unlock(done: (Boolean) -> Unit) {
        if (!canLock()) return done(true)
        val builder = BiometricPrompt.Builder(this).setTitle("Unlock Kere")
        if (Build.VERSION.SDK_INT >= 30) builder.setAllowedAuthenticators(lockKinds) else builder.setDeviceCredentialAllowed(true)
        builder.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = done(true)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = done(false)
        })
    }

    override fun hideInRecents(hide: Boolean) {
        if (hide) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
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
    override fun hideInRecents(hide: Boolean) { host?.hideInRecents(hide) }

    /** Map pictures are kept on the phone for 30 days, so a map seen once opens again without a connection. */
    override fun tile(url: String): ByteArray? {
        val file = File(tiles, Integer.toHexString(url.hashCode()) + "-" + url.length)
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < 30L * 86_400_000) return runCatching { file.readBytes() }.getOrNull()
        val bytes = runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "Kere/1.0 (Android; personal money app)")
            try { if (c.responseCode == 200) c.inputStream.use { it.readNBytes(2 * 1024 * 1024) } else null } finally { c.disconnect() }
        }.getOrNull()
        if (bytes != null) runCatching { file.writeBytes(bytes) }
        return bytes ?: runCatching { file.takeIf { it.exists() }?.readBytes() }.getOrNull()
    }
}
