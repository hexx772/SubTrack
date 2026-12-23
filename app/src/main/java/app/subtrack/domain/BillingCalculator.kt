package app.subtrack.domain

import app.subtrack.domain.model.BillingCycle
import app.subtrack.domain.model.PeriodUnit
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object BillingCalculator {
    private const val DAYS_PER_MONTH = 30.436875
    private const val WEEKS_PER_MONTH = 4.348125

    /** The k-th payment date: startDate + k*cycle, always computed from startDate (no drift). */
    private fun dateAt(start: LocalDate, cycle: BillingCycle, k: Long): LocalDate {
        val n = cycle.count.coerceAtLeast(1) * k
        return when (cycle.unit) {
            PeriodUnit.DAY -> start.plusDays(n)
            PeriodUnit.WEEK -> start.plusWeeks(n)
            PeriodUnit.MONTH -> start.plusMonths(n)
            PeriodUnit.YEAR -> start.plusYears(n)
        }
    }

    fun nextPaymentDate(sub: Subscription, today: LocalDate = LocalDate.now()): LocalDate {
        val trialEnd = sub.trialEndDate
        if (sub.isTrial && trialEnd != null && !trialEnd.isBefore(today)) return trialEnd
        val start = sub.startDate
        if (!start.isBefore(today)) return start
        val cycle = sub.cycle
        val count = cycle.count.coerceAtLeast(1)
        // Estimate k from elapsed time, then adjust.
        val approxDays = when (cycle.unit) {
            PeriodUnit.DAY -> count.toDouble()
            PeriodUnit.WEEK -> count * 7.0
            PeriodUnit.MONTH -> count * DAYS_PER_MONTH
            PeriodUnit.YEAR -> count * 365.2425
        }
        val elapsed = ChronoUnit.DAYS.between(start, today)
        var k = (elapsed / approxDays).toLong().coerceAtLeast(0)
        while (k > 0 && dateAt(start, cycle, k - 1) >= today) k--
        while (dateAt(start, cycle, k) < today) k++
        return dateAt(start, cycle, k)
    }

    fun paymentsBetween(sub: Subscription, from: LocalDate, to: LocalDate): List<LocalDate> {
        if (sub.status != SubscriptionStatus.ACTIVE || to.isBefore(from)) return emptyList()
        val result = mutableListOf<LocalDate>()
        val trialEnd = sub.trialEndDate
        if (sub.isTrial && trialEnd != null) {
            if (trialEnd in from..to) result += trialEnd
            return result
        }
        var k = 0L
        var d = dateAt(sub.startDate, sub.cycle, k)
        while (d <= to) {
            if (d >= from) result += d
            k++
            d = dateAt(sub.startDate, sub.cycle, k)
        }
        return result
    }

    fun monthlyCost(price: Double, cycle: BillingCycle): Double {
        val c = cycle.count.coerceAtLeast(1)
        return when (cycle.unit) {
            PeriodUnit.DAY -> price / c * DAYS_PER_MONTH
            PeriodUnit.WEEK -> price / c * WEEKS_PER_MONTH
            PeriodUnit.MONTH -> price / c
            PeriodUnit.YEAR -> price / (12.0 * c)
        }
    }

    fun yearlyCost(price: Double, cycle: BillingCycle): Double = monthlyCost(price, cycle) * 12.0

    fun daysUntil(date: LocalDate, today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, date)
}
