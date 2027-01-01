package kere.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.exp

private const val SMOOTHING_SECONDS = 0.120f
private const val FULL_LEAN = 0.35f

/** Reports sideways lean from -1 to 1, smoothed over 120 ms. */
class TiltSensor(context: Context, private val onLean: (Float) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravity: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private var lean = 0f
    private var lastNanos = 0L

    fun start() {
        lastNanos = 0L
        gravity?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val raw = (event.values[0] / SensorManager.GRAVITY_EARTH / FULL_LEAN).coerceIn(-1f, 1f)
        val seconds = if (lastNanos == 0L) 1f else (event.timestamp - lastNanos) / 1e9f
        lastNanos = event.timestamp
        lean += (raw - lean) * (1 - exp(-seconds / SMOOTHING_SECONDS))
        onLean(lean)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}
