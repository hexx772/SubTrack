package app.subtrack.domain

import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxType
import java.time.Instant
import java.time.ZoneId

data class YearCost(val item: SubscriptionItem, val perYear: Double)

/** Forecast (from active subscriptions) kept apart from what was actually paid (from recorded operations). */
data class YearRecap(
    val year: Int,
    val baseCurrency: String,
    val forecastYear: Double,
    val forecastMonth: Double,
    val top: List<YearCost>,
    val paidSubscriptions: Double,
    val paidCount: Int,
    val spentTotal: Double,
    val hasSpending: Boolean,
    val unconvertible: Set<String>,
) {
    companion object {
        private const val TOP = 5

        fun build(
            summary: Summary,
            txs: List<Transaction>,
            adjustments: SpendAdjustments,
            rates: ExchangeRates,
            year: Int,
            zone: ZoneId = ZoneId.systemDefault(),
        ): YearRecap {
            val base = summary.baseCurrency
            val converter = CurrencyConverter(rates)
            val missing = sortedSetOf<String>().apply { addAll(summary.unconvertibleCurrencies) }
            var paid = 0.0
            var count = 0
            var spent = 0.0
            var hasSpending = false
            for (tx in txs) {
                if (tx.type != TxType.EXPENSE || tx.needsAmount) continue
                if (Instant.ofEpochMilli(tx.timestamp).atZone(zone).year != year) continue
                val value = converter.convert(adjustments.counted(tx), tx.currency, base)
                if (value == null) {
                    missing += tx.currency.uppercase()
                    continue
                }
                hasSpending = true
                spent += value
                if (tx.subscriptionId != null || tx.category == SpendCategory.SUBSCRIPTIONS) {
                    paid += value
                    count++
                }
            }
            val top = summary.items
                .filter { it.sub.status == SubscriptionStatus.ACTIVE }
                .mapNotNull { item -> item.monthlyInBase?.let { YearCost(item, it * 12.0) } }
                .sortedByDescending { it.perYear }
                .take(TOP)
            return YearRecap(
                year, base, summary.yearlyTotal, summary.monthlyTotal, top, paid, count, spent, hasSpending, missing,
            )
        }
    }
}
