package app.subtrack.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.subtrack.R
import app.subtrack.appContainer
import app.subtrack.domain.BillingCalculator
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.ReminderPlanner
import app.subtrack.domain.catalog.ServiceCatalog
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.ui.components.formatShortDate
import app.subtrack.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import app.subtrack.appContainer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Periodic worker: payment / trial-end reminders and a widget refresh so "days left" stays correct. */
class ReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            Reminders.sendDue(applicationContext)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best effort; the next run tries again.
        }
        try {
            // Retention of diagnostics messages.
            applicationContext.appContainer.diagnostics.prune()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best effort.
        }
        WidgetUpdater.requestUpdate(applicationContext)
        return Result.success()
    }
}

/** Re-posts one reminder after "Remind later". */
class ReminderSnoozeWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(Reminders.KEY_ID, 0L)
        val date = LocalDate.ofEpochDay(inputData.getLong(Reminders.KEY_DATE, 0L))
        Reminders.repost(applicationContext, id, date)
        return Result.success()
    }
}

object Reminders {
    const val KEY_ID = "subscription_id"
    const val KEY_DATE = "payment_day"

    private const val PREFS = "reminders_sent"
    private const val PREF_KEYS = "keys"
    private val SEND_FROM: LocalTime = LocalTime.of(10, 0)
    private val lock = Mutex()

    /** Posts every reminder that is due and not sent yet, from 10:00 on. */
    suspend fun sendDue(context: Context, now: LocalDateTime = LocalDateTime.now()) = lock.withLock {
        val container = context.appContainer
        val settings = container.settingsRepository.current()
        if (!settings.remindersEnabled || !NotificationHelper.canPost(context)) return@withLock
        if (now.toLocalTime().isBefore(SEND_FROM)) return@withLock

        val today = now.toLocalDate()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val sent = ReminderPlanner.prune(prefs.getStringSet(PREF_KEYS, emptySet()).orEmpty(), today)
        val due = ReminderPlanner.due(container.subscriptionRepository.getAll(), today, sent)
        if (due.isEmpty()) return@withLock
        for (reminder in due) post(context, reminder.sub, reminder.date, now)
        prefs.edit().putStringSet(PREF_KEYS, sent + due.map { it.key }).apply()
    }

    suspend fun repost(context: Context, subscriptionId: Long, date: LocalDate) {
        val container = context.appContainer
        if (!container.settingsRepository.current().remindersEnabled) return
        val sub = container.subscriptionRepository.get(subscriptionId) ?: return
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        // Cancelled, paused or moved in the meantime, or the payment has passed: nothing to remind of.
        if (sub.status != SubscriptionStatus.ACTIVE || today.isAfter(date)) return
        if (BillingCalculator.nextPaymentDate(sub, today) != date) return
        post(context, sub, date, now)
    }

    /** Schedules "Remind later"; returns false when it is already too late for that. */
    fun snooze(context: Context, subscriptionId: Long, date: LocalDate): Boolean {
        val now = LocalDateTime.now()
        val at = ReminderPlanner.snoozeTime(now, date) ?: return false
        val request = OneTimeWorkRequestBuilder<ReminderSnoozeWorker>()
            .setInitialDelay(Duration.between(now, at).toMillis(), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_ID to subscriptionId, KEY_DATE to date.toEpochDay()))
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork("reminder_snooze_$subscriptionId", ExistingWorkPolicy.REPLACE, request)
        return true
    }

    private suspend fun post(context: Context, sub: Subscription, date: LocalDate, now: LocalDateTime) {
        val container = context.appContainer
        val base = container.settingsRepository.current().baseCurrency
        val res = context.resources
        val today = now.toLocalDate()
        val days = BillingCalculator.daysUntil(date, today).toInt()
        val isTrialEnd = sub.isTrial && sub.trialEndDate == date

        var price = safeFormat(sub.price, sub.currency)
        if (sub.currency != base) {
            CurrencyConverter(container.ratesRepository.current()).convert(sub.price, sub.currency, base)?.let {
                price = res.getString(R.string.notif_price_converted, price, safeFormat(it, base))
            }
        }
        val title: String
        val text: String
        if (isTrialEnd) {
            title = res.getString(R.string.notif_trial_title, sub.name)
            val warning = if (days <= 0) {
                res.getString(R.string.notif_trial_text_today)
            } else {
                res.getQuantityString(R.plurals.notif_trial_text, days, days)
            }
            text = warning + "\n" + res.getString(R.string.notif_reminder_text, price, formatShortDate(date))
        } else {
            title = when (days) {
                0 -> res.getString(R.string.notif_reminder_title_today, sub.name)
                1 -> res.getString(R.string.notif_reminder_title_tomorrow, sub.name)
                else -> res.getQuantityString(R.plurals.notif_reminder_title_days, days, sub.name, days)
            }
            text = res.getString(R.string.notif_reminder_text, price, formatShortDate(date))
        }
        NotificationHelper.postReminder(
            context = context,
            subscriptionId = sub.id,
            title = title,
            text = text,
            manageUrl = ServiceCatalog.byKey(sub.serviceKey)?.manageUrl.orEmpty(),
            paymentDay = date.toEpochDay(),
            canSnooze = ReminderPlanner.snoozeTime(now, date) != null,
        )
    }

    private fun safeFormat(amount: Double, currency: String): String =
        runCatching { MoneyFormatter.format(amount, currency) }.getOrDefault("%.2f %s".format(amount, currency))
}
