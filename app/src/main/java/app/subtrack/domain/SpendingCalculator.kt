package app.subtrack.domain

import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class MonthSpending(
    val month: YearMonth,
    val baseCurrency: String,
    val expenseTotal: Double,
    val incomeTotal: Double,                                   // converted to base; 0 when income is excluded
    val byCategory: List<Pair<SpendCategory, Double>>,         // expenses only, desc
    val byDay: List<Pair<LocalDate, Double>>,                  // expenses per day of month (all days, 0-filled)
    val topMerchants: List<Pair<String, Double>>,              // expenses, top 5
    val unconvertibleCurrencies: Set<String>,
)

object SpendingCalculator {
    private const val TOP_MERCHANTS = 5

    /**
     * Aggregates [txs] that fall into [month] (in [zone]). Amounts are converted to [baseCurrency]; transactions in a
     * currency without a rate are skipped and reported in [MonthSpending.unconvertibleCurrencies].
     * [includeIncome] = false (Settings: "Учитывать доходы" off) yields `incomeTotal == 0`.
     */
    fun month(
        txs: List<Transaction>,
        month: YearMonth,
        rates: ExchangeRates,
        baseCurrency: String,
        zone: ZoneId = ZoneId.systemDefault(),
        includeIncome: Boolean = true,
        adjustments: SpendAdjustments = SpendAdjustments.NONE,
    ): MonthSpending {
        val converter = CurrencyConverter(rates)
        val unconvertible = sortedSetOf<String>()
        var expenseTotal = 0.0
        var incomeTotal = 0.0
        val byCategory = HashMap<SpendCategory, Double>()
        val byDay = HashMap<LocalDate, Double>()
        val byMerchant = HashMap<String, Double>()
        val merchantDisplay = HashMap<String, String>()

        for (tx in txs) {
            val date = Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate()
            if (YearMonth.from(date) != month) continue
            if (tx.needsAmount) continue // amount unknown: not part of any sum or breakdown
            if (tx.type == TxType.INCOME && !includeIncome) continue
            val converted = converter.convert(adjustments.counted(tx), tx.currency, baseCurrency)
            if (converted == null) {
                unconvertible += tx.currency.uppercase()
                continue
            }
            when (tx.type) {
                TxType.INCOME -> incomeTotal += converted
                TxType.EXPENSE -> if (converted > 0.0) {
                    expenseTotal += converted
                    byCategory.merge(tx.category, converted, Double::plus)
                    byDay.merge(date, converted, Double::plus)
                    val name = tx.merchant.trim()
                    if (name.isNotEmpty()) {
                        val key = name.lowercase()
                        byMerchant.merge(key, converted, Double::plus)
                        merchantDisplay.putIfAbsent(key, name)
                    }
                }
            }
        }

        val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
        return MonthSpending(
            month = month,
            baseCurrency = baseCurrency,
            expenseTotal = expenseTotal,
            incomeTotal = incomeTotal,
            byCategory = byCategory.entries
                .sortedWith(compareByDescending<Map.Entry<SpendCategory, Double>> { it.value }.thenBy { it.key.ordinal })
                .map { it.key to it.value },
            byDay = days.map { it to (byDay[it] ?: 0.0) },
            topMerchants = byMerchant.entries
                .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
                .take(TOP_MERCHANTS)
                .map { (merchantDisplay.getValue(it.key)) to it.value },
            unconvertibleCurrencies = unconvertible,
        )
    }
}
