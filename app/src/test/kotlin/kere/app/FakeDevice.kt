package kere.app

import kere.money.Sample
import java.time.ZoneId

/** Stands in for the phone in tests. Everything is allowed unless a test says otherwise. */
class FakeDevice(var time: Long = Sample.millis(Sample.today)) : Device {
    var reading = true
    var battery = true
    var places = PlaceAccess.ALWAYS
    var lastNotification: Long? = time
    var picked: Pair<String, ByteArray?>? = null
    val saved = mutableListOf<Pair<String, ByteArray>>()
    val opened = mutableListOf<String>()

    override val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    override fun now() = time
    override fun alertsAllowed() = reading
    override fun openAlertAccess() { opened += "alerts" }
    override fun lastNotificationAt() = lastNotification
    override fun batteryUnrestricted() = battery
    override fun openBatterySettings() { opened += "battery" }
    override fun openAppSettings() { opened += "app" }
    override fun brand() = "samsung"
    override fun placeAccess() = places
    override fun askPlaceAccess(done: () -> Unit) { opened += "places"; done() }
    override fun canNotify() = true
    override fun askNotify(done: () -> Unit) = done()
    override fun pickFile(done: (String, ByteArray?) -> Unit) { picked?.let { done(it.first, it.second) } ?: done("", null) }
    override fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit) { saved += name to bytes; done(true) }
    override fun openMaps(lat: Double, lon: Double, label: String) { opened += "maps" }
    override fun buzz() = Unit
    override fun canLock() = true
    override fun unlock(done: (Boolean) -> Unit) = done(true)
    override fun hideInRecents(hide: Boolean) = Unit
    /** Time that only moves forward, as the lock counts its waits. */
    var ticks = 0L
    var fingerprint = true
    /** What the next touch of the sensor does: the finger is known, not known, or the phone's fingerprints have changed. */
    var finger = "known"
    var bioKey = false
    override fun canBiometric() = fingerprint
    override fun bioClose(secret: ByteArray, done: (ByteArray?) -> Unit) { if (finger == "known") { bioKey = true; done(secret.reversedArray()) } else done(null) }
    override fun bioOpen(blob: ByteArray, done: (Bio) -> Unit) = done(when { !bioKey || finger == "changed" -> Bio.Changed; finger == "known" -> Bio.Opened(blob.reversedArray()); else -> Bio.No })
    override fun bioForget() { bioKey = false }
    var forgot = mutableListOf<Boolean>()
    override fun forget(everything: Boolean) { forgot += everything }
    /** What the map service would send. Nothing, unless a test gives pictures. */
    var tiles: ((String) -> ByteArray?)? = null
    override fun tile(url: String): ByteArray? = tiles?.invoke(url)
}
