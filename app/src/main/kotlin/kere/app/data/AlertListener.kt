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
            // Only the newest message is new: the earlier ones were read when they arrived.
            val last = messages.last()
            val text = last.getCharSequence("text")?.toString().orEmpty()
            val sender = last.getCharSequence("sender")?.toString()?.takeIf { it.isNotBlank() } ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString() ?: title
            if (text.isBlank()) return emptyList()
            return listOf(RawAlert(sbn.packageName, sender, text, last.getLong("time", sbn.postTime).takeIf { it > 0 } ?: sbn.postTime, sbn.key, fromMessageList = true))
        }
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (text.isBlank() && title.isBlank()) return emptyList()
        return listOf(RawAlert(sbn.packageName, title, text, sbn.postTime, sbn.key))
    }
}
