package app.subtrack.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.BillingCalculator
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.SubscriptionItem
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.ui.browse.BrowseData
import app.subtrack.ui.browse.browseDataFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

enum class StatsPeriod { MONTHLY, YEARLY }

data class CategorySlice(val category: Category, val amount: Double, val fraction: Float)

data class MonthBar(val month: YearMonth, val amount: Double)

data class CurrencyRow(val code: String, val original: Double, val converted: Double?)

data class TopItem(val item: SubscriptionItem, val amount: Double?)

data class DayPayment(val sub: Subscription, val amountInBase: Double?)

data class StatsReady(
    val period: StatsPeriod,
    val baseCurrency: String,
    val hasData: Boolean,
    val total: Double,
    val slices: List<CategorySlice>,
    val forecast: List<MonthBar>,
    val currencies: List<CurrencyRow>,
    val top: List<TopItem>,
    val calendarMonth: YearMonth,
    val dayPayments: Map<LocalDate, List<DayPayment>>,
    val selectedDay: LocalDate?,
    val monthTotal: Double,
)

sealed interface StatsUiState {
    data object Loading : StatsUiState
    data class Ready(val value: StatsReady) : StatsUiState
}

private data class Selection(
    val period: StatsPeriod = StatsPeriod.MONTHLY,
    val month: YearMonth = YearMonth.now(),
    val day: LocalDate? = LocalDate.now(),
)

class StatsViewModel(container: AppContainer) : ViewModel() {
    private val selection = MutableStateFlow(Selection())

    val state: StateFlow<StatsUiState> = combine(container.browseDataFlow(), selection) { data, sel ->
        StatsUiState.Ready(build(data, sel)) as StatsUiState
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StatsUiState.Loading)

    fun setPeriod(p: StatsPeriod) = selection.update { it.copy(period = p) }

    fun shiftMonth(delta: Int) = selection.update {
        val m = it.month.plusMonths(delta.toLong())
        it.copy(month = m, day = if (m == YearMonth.now()) LocalDate.now() else null)
    }

    fun selectDay(day: LocalDate) = selection.update { it.copy(day = if (it.day == day) null else day) }

    private fun build(data: BrowseData, sel: Selection): StatsReady {
        val summary = data.summary
        val base = data.baseCurrency
        val converter = CurrencyConverter(data.rates)
        val factor = if (sel.period == StatsPeriod.MONTHLY) 1.0 else 12.0
        val active = data.subs.filter { it.status == SubscriptionStatus.ACTIVE }

        // Categories
        val catTotal = summary.byCategory.sumOf { it.second }
        val slices = summary.byCategory.map { (cat, amount) ->
            CategorySlice(cat, amount * factor, if (catTotal > 0) (amount / catTotal).toFloat() else 0f)
        }

        // Forecast: next 6 calendar months (starting with the current one)
        val startMonth = YearMonth.now()
        val forecast = (0..5).map { i ->
            val ym = startMonth.plusMonths(i.toLong())
            MonthBar(ym, monthSum(active, converter, base, ym))
        }

        // By currency
        val currencies = active.groupBy { it.currency }.map { (code, list) ->
            val original = list.sumOf { BillingCalculator.monthlyCost(it.price, it.cycle) } * factor
            CurrencyRow(code, original, converter.convert(original, code, base))
        }.sortedByDescending { it.converted ?: -1.0 }

        // Most expensive
        val top = summary.items
            .filter { it.sub.status == SubscriptionStatus.ACTIVE }
            .sortedByDescending { it.monthlyInBase ?: -1.0 }
            .take(5)
            .map { TopItem(it, it.monthlyInBase?.times(factor)) }

        // Calendar
        val first = sel.month.atDay(1)
        val last = sel.month.atEndOfMonth()
        val perDay = HashMap<LocalDate, MutableList<DayPayment>>()
        var monthTotal = 0.0
        for (sub in active) {
            val inBase = converter.convert(sub.price, sub.currency, base)
            for (d in BillingCalculator.paymentsBetween(sub, first, last)) {
                perDay.getOrPut(d) { mutableListOf() }.add(DayPayment(sub, inBase))
                monthTotal += inBase ?: 0.0
            }
        }

        return StatsReady(
            period = sel.period,
            baseCurrency = base,
            hasData = data.subs.isNotEmpty(),
            total = if (sel.period == StatsPeriod.MONTHLY) summary.monthlyTotal else summary.yearlyTotal,
            slices = slices,
            forecast = forecast,
            currencies = currencies,
            top = top,
            calendarMonth = sel.month,
            dayPayments = perDay,
            selectedDay = sel.day,
            monthTotal = monthTotal,
        )
    }

    private fun monthSum(
        subs: List<Subscription>,
        converter: CurrencyConverter,
        base: String,
        month: YearMonth,
        from: LocalDate? = null,
    ): Double {
        val start = from ?: month.atDay(1)
        val end = month.atEndOfMonth()
        var sum = 0.0
        for (sub in subs) {
            val n = BillingCalculator.paymentsBetween(sub, start, end).size
            if (n == 0) continue
            val inBase = converter.convert(sub.price, sub.currency, base) ?: continue
            sum += n * inBase
        }
        return sum
    }
}
