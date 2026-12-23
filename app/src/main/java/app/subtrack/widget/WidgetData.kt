package app.subtrack.widget

import android.content.Context
import app.subtrack.R
import app.subtrack.appContainer
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.SubscriptionItem
import app.subtrack.domain.SummaryCalculator
import app.subtrack.domain.model.BillingCycle
import app.subtrack.domain.model.PeriodUnit
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.ui.components.formatShortDate
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Plain, pre-formatted data handed to the Glance composables. */
data class WidgetRow(
    val id: Long,
    val name: String,
    val letter: String,
    val color: Int,
    val daysLeft: Long,
    /** "in 3 days" / "today" / "tomorrow" */
    val inDaysText: String,
    /** "3 days" / "Today" / "Tomorrow" */
    val bigDaysText: String,
    val dateText: String,
    /** Day of month ("4") and short month ("дек") for the date tiles. */
    val dayNum: String,
    val monthShort: String,
    val amount: String,
    val converted: String?,
    /** "monthly" / "every 2 weeks". */
    val cycleText: String,
    /** Price converted to the base currency (0 when no rate is known); used for list totals. */
    val baseValue: Double,
    /** Whole days elapsed in the current billing period, and the period length (prev payment -> next payment). */
    val periodElapsed: Int,
    val periodTotal: Int,
    /** Payment method label as typed by the user; empty when none. */
    val paymentMethod: String,
)

/** Brand-coloured letter circle for the avatar stack. */
data class WidgetAvatar(val letter: String, val color: Int)

data class WidgetSnapshot(
    val monthlyTotal: String,
    val yearlyTotal: String,
    val activeCount: Int,
    val baseCurrency: String,
    /** Active subscriptions, biggest monthly cost first (for the avatar stack). */
    val avatars: List<WidgetAvatar>,
    val next: WidgetRow?,
    val upcoming: List<WidgetRow>,
    /** True when [upcoming] is the "next payments of all active subs" fallback. */
    val upcomingIsFallback: Boolean,
)

internal object WidgetDataLoader {
    private const val MAX_ROWS = 20

    suspend fun load(context: Context): WidgetSnapshot {
        val ctx = context.applicationContext
        return try {
            val container = ctx.appContainer
            val subs = container.subscriptionRepository.getAll()
            val rates = container.ratesRepository.current()
            val settings = container.settingsRepository.current()
            val summary = SummaryCalculator.build(subs, rates, settings.baseCurrency)
            val base = summary.baseCurrency
            val active = summary.items.filter { it.sub.status == SubscriptionStatus.ACTIVE }
            val upcoming = summary.upcoming
            val source = upcoming.ifEmpty { active }
            WidgetSnapshot(
                monthlyTotal = heroMoney(summary.monthlyTotal, base),
                yearlyTotal = heroMoney(summary.yearlyTotal, base),
                activeCount = summary.activeCount,
                baseCurrency = base,
                avatars = active.sortedByDescending { it.monthlyInBase ?: 0.0 }.take(8)
                    .map { WidgetAvatar(it.sub.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?", it.sub.color) },
                next = active.firstOrNull()?.let { row(ctx, it, base) },
                upcoming = source.take(MAX_ROWS).map { row(ctx, it, base) },
                upcomingIsFallback = upcoming.isEmpty() && active.isNotEmpty(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            WidgetSnapshot("—", "—", 0, "", emptyList(), null, emptyList(), false)
        }
    }

    /** Hero numbers: no decimals from 100 up, so they stay short ("1 675 ₽"). */
    internal fun heroMoney(amount: Double, currency: String): String =
        if (kotlin.math.abs(amount) >= 100.0) {
            val nf = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.getDefault())
            try {
                nf.currency = java.util.Currency.getInstance(currency)
            } catch (_: IllegalArgumentException) {
            }
            nf.minimumFractionDigits = 0
            nf.maximumFractionDigits = 0
            nf.format(amount)
        } else {
            MoneyFormatter.format(amount, currency)
        }

    private fun row(ctx: Context, item: SubscriptionItem, base: String): WidgetRow {
        val sub = item.sub
        val res = ctx.resources
        val days = item.daysLeft
        val inText = when {
            days < 0 -> ctx.getString(R.string.widget_overdue)
            days == 0L -> ctx.getString(R.string.widget_today_lower)
            days == 1L -> ctx.getString(R.string.widget_tomorrow_lower)
            else -> res.getQuantityString(R.plurals.widget_in_days, days.toInt(), days.toInt())
        }
        val bigText = when {
            days < 0 -> ctx.getString(R.string.widget_overdue)
            days == 0L -> ctx.getString(R.string.widget_today)
            days == 1L -> ctx.getString(R.string.widget_tomorrow)
            else -> res.getQuantityString(R.plurals.widget_days_left, days.toInt(), days.toInt())
        }
        val prev = previousPayment(sub, item.nextPayment)
        val total = ChronoUnit.DAYS.between(prev, item.nextPayment).toInt().coerceAtLeast(1)
        val elapsed = ChronoUnit.DAYS.between(prev, LocalDate.now()).toInt().coerceIn(0, total)
        val converted = if (sub.currency != base && item.priceInBase != null) {
            "≈ " + MoneyFormatter.formatCompact(item.priceInBase, base)
        } else null
        return WidgetRow(
            id = sub.id,
            name = sub.name,
            letter = sub.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
            color = sub.color,
            daysLeft = days,
            inDaysText = inText,
            bigDaysText = bigText,
            dateText = formatShortDate(item.nextPayment),
            dayNum = item.nextPayment.dayOfMonth.toString(),
            monthShort = item.nextPayment.month
                .getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, java.util.Locale.getDefault())
                .trimEnd('.').lowercase(),
            amount = MoneyFormatter.formatCompact(sub.price, sub.currency),
            converted = converted,
            cycleText = cycleText(ctx, sub.cycle),
            baseValue = item.priceInBase ?: if (sub.currency == base) sub.price else 0.0,
            periodElapsed = elapsed,
            periodTotal = total,
            paymentMethod = sub.paymentMethod.trim(),
        )
    }

    private fun cycleText(ctx: Context, cycle: BillingCycle): String {
        val n = cycle.count.coerceAtLeast(1)
        if (n == 1) {
            return ctx.getString(
                when (cycle.unit) {
                    PeriodUnit.DAY -> R.string.cycle_daily
                    PeriodUnit.WEEK -> R.string.cycle_weekly
                    PeriodUnit.MONTH -> R.string.cycle_monthly
                    PeriodUnit.YEAR -> R.string.cycle_yearly
                },
            )
        }
        val plural = when (cycle.unit) {
            PeriodUnit.DAY -> R.plurals.cycle_every_days
            PeriodUnit.WEEK -> R.plurals.cycle_every_weeks
            PeriodUnit.MONTH -> R.plurals.cycle_every_months
            PeriodUnit.YEAR -> R.plurals.cycle_every_years
        }
        return ctx.resources.getQuantityString(plural, n, n)
    }

    /** Previous payment date = one cycle before [next] (the trial start for a trial that ends on [next]). */
    private fun previousPayment(sub: Subscription, next: LocalDate): LocalDate {
        val trialEnd = sub.trialEndDate
        if (sub.isTrial && trialEnd != null && trialEnd == next) return sub.startDate
        val n = sub.cycle.count.coerceAtLeast(1).toLong()
        return when (sub.cycle.unit) {
            PeriodUnit.DAY -> next.minusDays(n)
            PeriodUnit.WEEK -> next.minusWeeks(n)
            PeriodUnit.MONTH -> next.minusMonths(n)
            PeriodUnit.YEAR -> next.minusYears(n)
        }
    }
}
