package kere.app.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import kere.app.KereApplication
import kere.app.MainActivity
import kere.app.R
import kere.money.DAY_MS
import kere.money.Store
import kere.money.billLines
import kere.money.cleanUp
import kere.money.rollMonth
import kere.money.ym
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/** What to remind the owner of today. No amounts: the words may show on the lock screen. */
fun Store.remindersFor(today: LocalDate, now: Long): List<Pair<Int, String>> = buildList {
    val s = settings
    if (!s.setupDone) return@buildList
    if (s.remindBill) billLines(today.ym).filter { !it.paid && it.due == today.plusDays(1) }.forEach { add(100 + (it.bill.id % 1000).toInt() to "${it.bill.name} is due tomorrow.") }
    if (s.remindFestival) festivals.filter { it.active && ChronoUnit.DAYS.between(today, it.date) == 15L }.forEach { add(2000 + (it.id % 1000).toInt() to "${it.name} is 15 days away.") }
    if (s.remindSheet && today.dayOfMonth == 2) add(1 to "Last month's statements should be ready. Upload your sheet to check the month.")
    val since = s.lastBackupAt ?: s.startedDay?.let { it * DAY_MS }
    if (s.remindBackup && since != null && (now - since) / DAY_MS >= 30 && ((now - since) / DAY_MS) % 7 == 2L) add(2 to "It has been a month since the last backup.")
}

class DailyWork(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val repo = (applicationContext as KereApplication).repo
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val store = repo.update { it.rollMonth(today).cleanUp(now) }
        Places.nameNewPlaces(applicationContext, repo)
        Reminders.show(applicationContext, store.remindersFor(today, now))
        return Result.success()
    }
}

object Reminders {
    private const val CHANNEL = "reminders"

    /** Runs once a day, also when the app has not been opened. */
    fun schedule(context: Context) {
        val work = PeriodicWorkRequestBuilder<DailyWork>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("daily", ExistingPeriodicWorkPolicy.KEEP, work)
    }

    fun show(context: Context, reminders: List<Pair<Int, String>>) {
        if (reminders.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        for ((id, text) in reminders) {
            // A reminder never holds an amount. On a lock screen set to hide private things, it does not name the bill either.
            val hidden = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_launcher_art).setContentTitle("Kere").setContentText("A reminder").build()
            val n = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_launcher_art).setContentTitle("Kere").setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(hidden).build()
            manager.notify(id, n)
        }
    }
}
