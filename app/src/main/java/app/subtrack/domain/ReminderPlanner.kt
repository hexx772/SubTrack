package app.subtrack.domain

import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** A reminder that should be on screen now. [key] identifies payment + lead time, so it fires once. */
data class DueReminder(val sub: Subscription, val date: LocalDate, val daysLeft: Int, val key: String)

object ReminderPlanner {
    private val EVENING: LocalTime = LocalTime.of(19, 0)
    private val MORNING: LocalTime = LocalTime.of(10, 0)

    /**
     * Everything inside its reminder window that is not in [sent] yet: a run that was late or missed catches up while
     * the payment is still ahead. The day of payment has its own reminder.
     */
    fun due(subs: List<Subscription>, today: LocalDate, sent: Set<String>): List<DueReminder> = subs.mapNotNull { sub ->
        if (sub.status != SubscriptionStatus.ACTIVE || sub.remindDaysBefore < 0) return@mapNotNull null
        val date = BillingCalculator.nextPaymentDate(sub, today)
        val days = BillingCalculator.daysUntil(date, today).toInt()
        if (days < 0 || days > sub.remindDaysBefore) return@mapNotNull null
        val key = key(sub.id, date, if (days == 0) 0 else sub.remindDaysBefore)
        if (key in sent) null else DueReminder(sub, date, days, key)
    }

    fun key(subscriptionId: Long, date: LocalDate, lead: Int): String = "$subscriptionId|$date|$lead"

    /** Keys of past payments are no longer needed. */
    fun prune(sent: Set<String>, today: LocalDate): Set<String> = sent.filterTo(HashSet()) { key ->
        val date = key.split('|').getOrNull(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        date != null && !date.isBefore(today)
    }

    /** "Remind later": this evening, else next morning, never after the payment date. Null = too late to postpone. */
    fun snoozeTime(now: LocalDateTime, paymentDate: LocalDate): LocalDateTime? {
        val today = now.toLocalDate()
        if (today.isAfter(paymentDate)) return null
        val evening = today.atTime(EVENING)
        if (now.isBefore(evening.minusHours(1))) return evening
        val morning = today.plusDays(1).atTime(MORNING)
        return morning.takeIf { !it.toLocalDate().isAfter(paymentDate) }
    }
}
