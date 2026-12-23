package app.subtrack.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.subtrack.R
import app.subtrack.domain.model.BillingCycle
import app.subtrack.domain.model.PeriodUnit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun cycleLabel(cycle: BillingCycle): String {
    val n = cycle.count.coerceAtLeast(1)
    if (n == 1) {
        return stringResource(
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
    return LocalContext.current.resources.getQuantityString(plural, n, n)
}

@Composable
fun daysLeftLabel(days: Long): String = when {
    days < 0 -> stringResource(R.string.common_overdue)
    days == 0L -> stringResource(R.string.common_today)
    days == 1L -> stringResource(R.string.common_tomorrow)
    else -> LocalContext.current.resources.getQuantityString(R.plurals.common_in_days, days.toInt(), days.toInt())
}

// DateTimeFormatter is immutable and thread-safe; building one per list item was a scroll cost.
private val mediumFormatters = java.util.concurrent.ConcurrentHashMap<Locale, DateTimeFormatter>()
private val shortFormatters = java.util.concurrent.ConcurrentHashMap<Locale, DateTimeFormatter>()

fun formatDate(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    mediumFormatters.getOrPut(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }.format(date)

fun formatShortDate(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    shortFormatters.getOrPut(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }.format(date)
