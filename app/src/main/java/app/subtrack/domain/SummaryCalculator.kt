package app.subtrack.domain

import app.subtrack.domain.model.Category
import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import java.time.LocalDate

data class SubscriptionItem(
    val sub: Subscription,
    val nextPayment: LocalDate,
    val daysLeft: Long,
    val priceInBase: Double?,
    val monthlyInBase: Double?,
)

data class Summary(
    val baseCurrency: String,
    val monthlyTotal: Double,
    val yearlyTotal: Double,
    val activeCount: Int,
    val items: List<SubscriptionItem>,
    val upcoming: List<SubscriptionItem>,
    val byCategory: List<Pair<Category, Double>>,
    val unconvertibleCurrencies: Set<String>,
)

object SummaryCalculator {
    fun build(
        subs: List<Subscription>,
        rates: ExchangeRates,
        baseCurrency: String,
        today: LocalDate = LocalDate.now(),
    ): Summary {
        val converter = CurrencyConverter(rates)
        val all = subs.map { sub ->
            val next = BillingCalculator.nextPaymentDate(sub, today)
            val monthly = BillingCalculator.monthlyCost(sub.price, sub.cycle)
            SubscriptionItem(
                sub = sub,
                nextPayment = next,
                daysLeft = BillingCalculator.daysUntil(next, today),
                priceInBase = converter.convert(sub.price, sub.currency, baseCurrency),
                monthlyInBase = converter.convert(monthly, sub.currency, baseCurrency),
            )
        }
        val active = all.filter { it.sub.status == SubscriptionStatus.ACTIVE }
        val paused = all.filter { it.sub.status == SubscriptionStatus.PAUSED }
        val cancelled = all.filter { it.sub.status == SubscriptionStatus.CANCELLED }
        val sortedActive = active.sortedBy { it.nextPayment }
        val monthlyTotal = active.sumOf { it.monthlyInBase ?: 0.0 }
        val byCategory = active
            .filter { it.monthlyInBase != null }
            .groupBy { it.sub.category }
            .map { (cat, list) -> cat to list.sumOf { it.monthlyInBase ?: 0.0 } }
            .sortedByDescending { it.second }
        return Summary(
            baseCurrency = baseCurrency,
            monthlyTotal = monthlyTotal,
            yearlyTotal = monthlyTotal * 12.0,
            activeCount = active.size,
            items = sortedActive + paused.sortedBy { it.nextPayment } + cancelled.sortedBy { it.nextPayment },
            upcoming = sortedActive.filter { it.daysLeft in 0..30 },
            byCategory = byCategory,
            unconvertibleCurrencies = active.filter { it.monthlyInBase == null }.map { it.sub.currency }.toSet(),
        )
    }
}
