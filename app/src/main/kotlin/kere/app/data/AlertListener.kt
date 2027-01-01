package kere.app.data

import android.app.Notification
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kere.app.KereApplication
import kere.capture.RawAlert
import kere.money.attachSpot
import java.time.ZoneId
import java.util.concurrent.Executors

/**
 * Reads payment alerts as they arrive. Android starts this by itself once the owner allows it in
 * Settings, and it runs while the app is closed. Nothing read here is ever written to the system log.
 */
class AlertListener : NotificationListenerService() {
    private val worker = Executors.newSingleThreadExecutor()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Heartbeat.beat(this, sbn.postTime)
        if (sbn.packageName == packageName || sbn.isOngoing) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val alerts = read(sbn, n.extras ?: return)
        if (alerts.isEmpty()) return
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        worker.execute { for (alert in alerts) take(alert, label) }
    }

    private fun take(alert: RawAlert, label: String) {
        val repo = (application as KereApplication).repo
        var placeFor: Long? = null
        repo.update { store -> store.takeAlert(alert, ZoneId.systemDefault(), label).also { placeFor = it.placeFor }.store }
        val id = placeFor ?: return
        Places.read(this) { spot ->
            if (spot != null) {
                repo.update { it.attachSpot(id, spot) }
                Places.nameNewPlaces(this, repo)
            }
        }
    }

    /** A chat-style notification holds several messages: each one is its own alert. Anything else is one alert. */
    private fun read(sbn: StatusBarNotification, extras: Bundle): List<RawAlert> {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.filterIsInstance<Bundle>().orEmpty()
        if (messages.isNotEmpty()) {
            // Earlier messages come again with each new one. Their fingerprints are known, so they are skipped.
            val group = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString() ?: title
            return messages.mapNotNull { message ->
                val text = message.getCharSequence("text")?.toString().orEmpty()
                val sender = message.getCharSequence("sender")?.toString()?.takeIf { it.isNotBlank() } ?: group
                if (text.isBlank()) null
                else RawAlert(sbn.packageName, sender, text, message.getLong("time").takeIf { it > 0 } ?: sbn.postTime, sbn.key, fromMessageList = true)
            }
        }
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val short = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val text = if (big.length >= short.length) big else short
        if (text.isBlank() && title.isBlank()) return emptyList()
        return listOf(RawAlert(sbn.packageName, title, text, sbn.postTime, sbn.key))
    }
}

/** Remembers when any notification was last seen, so Home can say when reading seems to have stopped. Only the time is kept. */
object Heartbeat {
    private const val KEY = "lastNotificationAt"
    private const val EVERY = 30 * 60_000L
    @Volatile private var last = 0L

    private fun prefs(context: android.content.Context) = context.getSharedPreferences("heartbeat", android.content.Context.MODE_PRIVATE)

    fun beat(context: android.content.Context, at: Long) {
        if (at - last < EVERY) return
        last = at
        prefs(context).edit().putLong(KEY, at).apply()
    }

    fun clear(context: android.content.Context) { last = 0; prefs(context).edit().clear().apply() }

    fun lastAt(context: android.content.Context): Long? = maxOf(last, prefs(context).getLong(KEY, 0)).takeIf { it > 0 }
}
