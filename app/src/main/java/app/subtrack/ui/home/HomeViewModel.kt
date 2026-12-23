package app.subtrack.ui.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.Summary
import app.subtrack.domain.SpendingCalculator
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.TxType
import app.subtrack.ui.browse.browseDataFlow
import app.subtrack.ui.spending.TxItem
import app.subtrack.ui.spending.convertedOrNull
import app.subtrack.ui.spending.txLocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth
import java.time.ZoneId

/** Data for the "Spending this month" card on Home. */
@Immutable
data class HomeSpending(
    val baseCurrency: String,
    val total: Double,
    val previousTotal: Double,
    val hasPrevious: Boolean,
    val topCategories: List<Pair<SpendCategory, Double>>,
    val recent: List<TxItem>,
    val hasAny: Boolean,
)

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(
        val summary: Summary,
        val pendingCount: Int,
        /** null when both expense and income tracking are switched off. */
        val spending: HomeSpending? = null,
    ) : HomeUiState
}

class HomeViewModel(container: AppContainer) : ViewModel() {
    private val spendingFlow = run {
        val zone = ZoneId.systemDefault()
        val now = YearMonth.now()
        val from = now.minusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = now.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        combine(
            container.transactionRepository.observeRange(from, to),
            container.transactionRepository.observeRecent(12),
            container.ratesRepository.observeRates(),
            container.settingsRepository.settings,
            container.splitRepository.adjustments,
        ) { range, recent, rates, settings, adjustments ->
            if (!settings.trackExpenses && !settings.trackIncome) {
                null
            } else {
                val base = settings.baseCurrency
                val converter = CurrencyConverter(rates)
                val month = YearMonth.now()
                val prev = month.minusMonths(1)
                val allowed = range.filter { if (it.type == TxType.EXPENSE) settings.trackExpenses else settings.trackIncome }
                val byMonth = allowed.filter { it.type == TxType.EXPENSE }.groupBy { YearMonth.from(txLocalDate(it.timestamp)) }
                val cur = SpendingCalculator.month(byMonth[month].orEmpty(), month, rates, base, adjustments = adjustments)
                val old = SpendingCalculator.month(byMonth[prev].orEmpty(), prev, rates, base, adjustments = adjustments)
                val items = recent
                    .filter { if (it.type == TxType.EXPENSE) settings.trackExpenses else settings.trackIncome }
                    .take(3)
                    .map { TxItem(it, convertedOrNull(it, base, converter), adjustments.countedIfSplit(it)) }
                HomeSpending(
                    baseCurrency = base,
                    total = cur.expenseTotal,
                    previousTotal = old.expenseTotal,
                    hasPrevious = byMonth[prev].orEmpty().isNotEmpty(),
                    topCategories = cur.byCategory.take(3),
                    recent = items,
                    hasAny = items.isNotEmpty() || cur.expenseTotal > 0.0,
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    val state: StateFlow<HomeUiState> = combine(
        container.browseDataFlow(),
        container.detectedChargeRepository.observePendingCount(),
        spendingFlow,
    ) { data, pending, spending ->
        HomeUiState.Ready(data.summary, pending, spending) as HomeUiState
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState.Loading)
}
