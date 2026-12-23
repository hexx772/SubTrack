package app.subtrack.ui.spending

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.data.repo.Ledger
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.DebtTotals
import app.subtrack.domain.SpendingCalculator
import app.subtrack.domain.MonthSpending
import app.subtrack.domain.model.AppSettings
import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class SpendFilter { EXPENSE, INCOME, ALL }

@Immutable
data class DayGroup(
    val date: LocalDate,
    val expense: Double,   // base currency
    val income: Double,    // base currency
    val items: List<TxItem>,
)

@Immutable
data class SpendingReady(
    val month: YearMonth,
    val monthDelta: Int,            // -1 / +1 direction of the last month switch, for animation
    val canGoNext: Boolean,
    val baseCurrency: String,
    val trackExpenses: Boolean,
    val trackIncome: Boolean,
    val autoEnabled: Boolean,
    val filter: SpendFilter,
    val summary: MonthSpending,
    val breakdown: List<Pair<SpendCategory, Double>>,
    val breakdownTotal: Double,
    val monthTxCount: Int,
    val groups: List<DayGroup>,
    val isSearch: Boolean,
    /** Operations saved without an amount (all months), newest first. */
    val needsAmount: List<Transaction> = emptyList(),
    /** Null when nobody owes anything. */
    val debts: DebtTotals? = null,
    val splitTxIds: Set<Long> = emptySet(),
)

sealed interface SpendingUiState {
    data object Loading : SpendingUiState
    data class Ready(val value: SpendingReady) : SpendingUiState
}

private data class Sel(val month: YearMonth, val delta: Int, val filter: SpendFilter)

/** Converts [tx] to [base]: null when it is already in base or there is no rate. */
internal fun convertedOrNull(tx: Transaction, base: String, converter: CurrencyConverter): Double? =
    if (tx.currency == base) null else converter.convert(tx.amount, tx.currency, base)

internal fun amountInBase(tx: Transaction, base: String, converter: CurrencyConverter): Double =
    if (tx.currency == base) tx.amount else converter.convert(tx.amount, tx.currency, base) ?: 0.0

internal fun AppSettings.allows(tx: Transaction): Boolean =
    if (tx.type == TxType.EXPENSE) trackExpenses else trackIncome

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SpendingViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.transactionRepository
    private val rules = container.amountRuleRepository

    var query by mutableStateOf("")
        private set

    var searching by mutableStateOf(false)
        private set

    private val selection = MutableStateFlow(Sel(YearMonth.now(), 0, SpendFilter.EXPENSE))

    private val searchResults: Flow<List<Transaction>?> = snapshotFlow { query.trim() }
        .debounce { if (it.isEmpty()) 0L else 250L }
        .distinctUntilChanged()
        .flatMapLatest { q -> if (q.isEmpty()) flowOf(null) else flow { emit(repo.search(q)) } }

    val state: StateFlow<SpendingUiState> = combine(
        selection.flatMapLatest { sel -> combine(repo.observeMonth(sel.month), repo.observeNeedsAmount()) { m, n -> m to n } },
        searchResults,
        container.ratesRepository.observeRates(),
        combine(container.settingsRepository.settings, container.splitRepository.ledger) { s, l -> s to l },
        selection,
    ) { monthAndPending, search, rates, (settings, ledger), sel ->
        SpendingUiState.Ready(
            build(monthAndPending.first, search, rates, settings, sel, monthAndPending.second, ledger),
        ) as SpendingUiState
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpendingUiState.Loading)

    /** Long-press "not an operation": an ignore rule for the notification shape, then delete. */
    fun notOperation(tx: Transaction, onDone: () -> Unit) {
        viewModelScope.launch {
            rules.ignoreLike(tx)
            repo.delete(tx.id)
            onDone()
        }
    }

    fun shiftMonth(delta: Int) = selection.update {
        val next = it.month.plusMonths(delta.toLong())
        if (next.isAfter(YearMonth.now())) it else it.copy(month = next, delta = if (delta > 0) 1 else -1)
    }

    fun setFilter(f: SpendFilter) = selection.update { it.copy(filter = f) }

    fun onQuery(value: String) { query = value.take(60) }

    fun openSearch() { searching = true }

    fun closeSearch() {
        searching = false
        query = ""
    }

    private fun build(
        monthTxs: List<Transaction>,
        search: List<Transaction>?,
        rates: ExchangeRates,
        settings: AppSettings,
        sel: Sel,
        needsAmount: List<Transaction>,
        ledger: Ledger,
    ): SpendingReady {
        val adjustments = ledger.adjustments
        val base = settings.baseCurrency
        val filter = when {
            settings.trackExpenses && !settings.trackIncome -> SpendFilter.EXPENSE
            !settings.trackExpenses && settings.trackIncome -> SpendFilter.INCOME
            !settings.trackExpenses -> SpendFilter.EXPENSE
            else -> sel.filter
        }
        val txs = monthTxs.filter { settings.allows(it) }
        val summary = SpendingCalculator.month(txs, sel.month, rates, base, adjustments = adjustments)
        val converter = CurrencyConverter(rates)

        val source: List<Transaction> = when {
            search != null -> search.filter { settings.allows(it) }.sortedByDescending { it.timestamp }
            filter == SpendFilter.EXPENSE -> txs.filter { it.type == TxType.EXPENSE }
            filter == SpendFilter.INCOME -> txs.filter { it.type == TxType.INCOME }
            else -> txs
        }

        val groups = ArrayList<DayGroup>()
        var curDate: LocalDate? = null
        var cur = ArrayList<TxItem>()
        var exp = 0.0
        var inc = 0.0
        fun flush() {
            val d = curDate ?: return
            groups += DayGroup(d, exp, inc, cur)
        }
        for (tx in source) {
            val d = txLocalDate(tx.timestamp)
            if (d != curDate) {
                flush()
                curDate = d
                cur = ArrayList()
                exp = 0.0
                inc = 0.0
            }
            cur += TxItem(tx, convertedOrNull(tx, base, converter), adjustments.countedIfSplit(tx))
            val v = amountInBase(tx.copy(amount = adjustments.counted(tx)), base, converter)
            if (tx.type == TxType.EXPENSE) exp += v else inc += v
        }
        flush()

        val breakdown: List<Pair<SpendCategory, Double>> = if (filter == SpendFilter.INCOME) {
            txs.filter { it.type == TxType.INCOME }
                .groupBy { it.category }
                .map { (c, list) -> c to list.sumOf { amountInBase(it.copy(amount = adjustments.counted(it)), base, converter) } }
                .filter { it.second > 0.0 }
                .sortedByDescending { it.second }
        } else {
            summary.byCategory
        }

        return SpendingReady(
            month = sel.month,
            monthDelta = sel.delta,
            canGoNext = sel.month.isBefore(YearMonth.now()),
            baseCurrency = base,
            trackExpenses = settings.trackExpenses,
            trackIncome = settings.trackIncome,
            autoEnabled = settings.spendingTrackingEnabled,
            filter = filter,
            summary = summary,
            breakdown = breakdown,
            breakdownTotal = breakdown.sumOf { it.second },
            monthTxCount = txs.size,
            groups = groups,
            isSearch = search != null,
            needsAmount = needsAmount.filter { settings.allows(it) },
            debts = DebtTotals.of(ledger.balances, rates, base).takeIf { ledger.balances.isNotEmpty() },
            splitTxIds = ledger.splits.mapNotNull { it.transactionId }.toSet(),
        )
    }
}
