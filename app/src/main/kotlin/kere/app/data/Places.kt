package kere.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kere.money.Spot
import kere.money.setArea
import java.util.Locale
import java.util.concurrent.Executors

/** Reads where the phone is, once, for one payment. Positions are never written to the system log. */
object Places {
    private val worker = Executors.newSingleThreadExecutor()
    private const val FRESH_NANOS = 2 * 60 * 1_000_000_000L

    fun allowed(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Gives a position accurate to 200 m, or null. Never waits longer than 20 seconds. */
    @SuppressLint("MissingPermission")
    fun read(context: Context, done: (Spot?) -> Unit) {
        if (!allowed(context)) return done(null)
        val manager = context.getSystemService(LocationManager::class.java) ?: return done(null)
        val providers = manager.getProviders(true)
        val last = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < FRESH_NANOS && it.hasAccuracy() && it.accuracy <= 100f }
            .minByOrNull { it.accuracy }
        if (last != null) return done(last.spot())
        val provider = listOf("fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { it in providers }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || provider == null) return done(null)
        val cancel = CancellationSignal()
        var answered = false
        val main = Handler(Looper.getMainLooper())
        fun answer(location: Location?) {
            if (answered) return
            answered = true
            cancel.cancel()
            done(location?.takeIf { it.hasAccuracy() && it.accuracy <= 200f }?.spot())
        }
        main.postDelayed({ answer(null) }, 20_000)
        runCatching { manager.getCurrentLocation(provider, cancel, context.mainExecutor) { main.post { answer(it) } } }.onFailure { answer(null) }
    }

    private fun Location.spot() = Spot(latitude, longitude, accuracy, System.currentTimeMillis())

    /** Finds the area name of each place that has none yet. Only the position is sent, and only to the phone's own map service. */
    fun nameNewPlaces(context: Context, repo: Repo) {
        if (!Geocoder.isPresent()) return
        worker.execute {
            for (place in repo.store.places.filter { it.area.isBlank() && it.lat != null && it.lon != null }) {
                val area = areaOf(context, place.lat!!, place.lon!!) ?: continue
                repo.update { it.setArea(place.id, area) }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun areaOf(context: Context, lat: Double, lon: Double): String? = runCatching {
        val a = Geocoder(context, Locale.ENGLISH).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return null
        a.subLocality ?: a.locality ?: a.thoroughfare
    }.getOrNull()
}
