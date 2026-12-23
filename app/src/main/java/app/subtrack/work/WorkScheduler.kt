package app.subtrack.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object WorkScheduler {
    private const val RATES_PERIODIC = "rates_refresh"
    private const val RATES_NOW = "rates_refresh_now"
    private const val DAILY_REMINDER = "daily_reminder"
    private const val REMINDER_NOW = "reminder_now"
    private const val REMINDER_HOUR = 10
    private const val REMINDER_EVERY_HOURS = 4L

    fun scheduleAll(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)

        val rates = PeriodicWorkRequestBuilder<RatesRefreshWorker>(12, TimeUnit.HOURS)
            .setConstraints(networkConstraints())
            .build()
        wm.enqueueUniquePeriodicWork(RATES_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, rates)

        // Runs a few times a day so a late or skipped run is caught up; ReminderPlanner sends each reminder once.
        // UPDATE moves installs that still have the old once-a-day schedule to this one.
        val reminder = PeriodicWorkRequestBuilder<ReminderWorker>(REMINDER_EVERY_HOURS, TimeUnit.HOURS)
            .setInitialDelay(delayUntilNextReminder(ZonedDateTime.now()))
            .build()
        wm.enqueueUniquePeriodicWork(DAILY_REMINDER, ExistingPeriodicWorkPolicy.UPDATE, reminder)
        checkRemindersNow(context)
    }

    /** Catch-up run: after start, reboot or update, and when a subscription changes. */
    fun checkRemindersNow(context: Context) {
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            REMINDER_NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReminderWorker>().build(),
        )
    }

    fun refreshRatesNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<RatesRefreshWorker>()
            .setConstraints(networkConstraints())
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(RATES_NOW, ExistingWorkPolicy.REPLACE, request)
    }

    internal fun delayUntilNextReminder(now: ZonedDateTime): Duration {
        var next = now.toLocalDate().atTime(REMINDER_HOUR, 0).atZone(now.zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next)
    }

    private fun networkConstraints(): Constraints =
        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
}
