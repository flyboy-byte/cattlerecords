package com.flyboybyte.cattlerecords

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** How many days ahead each reminder speaks up. */
private val NOTICE = mapOf("Watch for heat" to 1L, "Preg check" to 0L, "Dry off" to 3L, "Calf due" to 7L)

/** The milk cow dates worth a notification today. */
fun remindersFor(herd: Herd, today: LocalDate, wanted: Set<String>): List<MilkDate> =
    milkDates(herd, today).filter { it.what in wanted && !it.date.isAfter(today.plusDays(NOTICE[it.what] ?: 0)) }

/** A quiet check a couple of times a day. Each date is told once. */
object Reminders {
    private const val WORK = "reminders"
    private const val CHANNEL = "cow_dates"

    fun schedule(context: Context) {
        val work = WorkManager.getInstance(context)
        if (Settings.reminders.isEmpty()) work.cancelUniqueWork(WORK)
        else work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<ReminderWorker>(12, TimeUnit.HOURS).build())
    }

    fun tell(context: Context, herd: Herd, today: LocalDate) {
        val store = context.getSharedPreferences("reminded", Context.MODE_PRIVATE)
        val told = store.getStringSet("told", emptySet())!!
        fun key(d: MilkDate) = "${d.animal.id}|${d.what}|${d.date}"
        val due = remindersFor(herd, today, Settings.reminders)
        val fresh = due.filter { key(it) !in told }
        if (fresh.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Cow dates", NotificationManager.IMPORTANCE_DEFAULT))
        val lines = fresh.joinToString("\n") { "${it.animal.label}: ${it.what.lowercase()} ${it.date.format(DateTimeFormatter.ofPattern("MMM d"))}" }
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            1,
            android.app.Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_note).setContentTitle("Cow Records")
                .setContentText(lines).setStyle(android.app.Notification.BigTextStyle().bigText(lines))
                .setContentIntent(open).setAutoCancel(true).build(),
        )
        // Only keys still live are kept, so the list can't grow forever.
        store.edit().putStringSet("told", due.map(::key).toSet()).apply()
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Settings.load(applicationContext)
        val dao = HerdDatabase.get(applicationContext).dao()
        Reminders.tell(applicationContext, Herd(dao.animals().first(), dao.events().first()), LocalDate.now())
        return Result.success()
    }
}
