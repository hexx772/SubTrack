package app.subtrack.ui.spending

import app.subtrack.ui.navigation.LocalDockPadding
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.R
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.MonthSpending
import app.subtrack.domain.SpendingCalculator
import app.subtrack.domain.model.TxType
import app.subtrack.ui.browse.SectionCard
import app.subtrack.ui.browse.SectionTitle
import app.subtrack.ui.components.EmptyState
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.theme.AnimatedMoney
import app.subtrack.ui.theme.Motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.YearMonth
import java.time.ZoneId

@Immutable
data class TrendBar(val month: YearMonth, val amount: Double)

@Immutable
data class SpendingStatsReady(
    val baseCurrency: String,
    val bars: List<TrendBar>,
    val selected: YearMonth,
    val summary: MonthSpending,
    val hasData: Boolean,
)

sealed interface SpendingStatsUiState {
    data object Loading : SpendingStatsUiState
    data class Ready(val value: SpendingStatsReady) : SpendingStatsUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class SpendingStatsViewModel(container: AppContainer) : ViewModel() {
    private val selected = MutableStateFlow<YearMonth?>(null)

    private val range: Pair<Long, Long> = run {
        val zone = ZoneId.systemDefault()
        val now = YearMonth.now()
        val from = now.minusMonths(5).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = now.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        from to to
    }

    val state: StateFlow<SpendingStatsUiState> = combine(
        container.transactionRepository.observeRange(range.first, range.second),
        container.ratesRepository.observeRates(),
        container.settingsRepository.settings,
        selected,
        container.splitRepository.adjustments,
    ) { txs, rates, settings, sel, adjustments ->
        val base = settings.baseCurrency
        val now = YearMonth.now()
        val allowed = txs.filter { settings.allows(it) }
        val byMonth = allowed.groupBy { YearMonth.from(txLocalDate(it.timestamp)) }
        val months = (5 downTo 0).map { now.minusMonths(it.toLong()) }
        val summaries = months.associateWith { m ->
            SpendingCalculator.month(byMonth[m].orEmpty(), m, rates, base, adjustments = adjustments)
        }
        val current = (sel ?: now).takeIf { it in summaries } ?: now
        SpendingStatsUiState.Ready(
            SpendingStatsReady(
                baseCurrency = base,
                bars = months.map { TrendBar(it, summaries.getValue(it).expenseTotal) },
                selected = current,
                summary = summaries.getValue(current),
                hasData = allowed.any { it.type == TxType.EXPENSE },
            ),
        ) as SpendingStatsUiState
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpendingStatsUiState.Loading)

    fun select(month: YearMonth) = selected.update { month }
}

/** The "Spending" half of the Stats tab: 6-month trend, categories of the selected month, top merchants. */
@Composable
fun SpendingStatsContent(modifier: Modifier = Modifier) {
    val vm = appViewModel<SpendingStatsViewModel> { SpendingStatsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val ready = (state as? SpendingStatsUiState.Ready)?.value
    when {
        ready == null -> Box(modifier.fillMaxSize())
        !ready.hasData -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                title = stringResource(R.string.spend_stats_empty_title),
                message = stringResource(R.string.spend_stats_empty_message),
            )
        }
        else -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalDockPadding.current + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "trend", contentType = "card") { TrendCard(ready, vm::select) }
            if (ready.summary.byCategory.isNotEmpty()) {
                item(key = "cats", contentType = "card") {
                    SectionCard {
                        SectionTitle(stringResource(R.string.spend_stats_by_category))
                        Spacer(Modifier.height(16.dp))
                        CategoryBars(
                            items = ready.summary.byCategory,
                            total = ready.summary.byCategory.sumOf { it.second },
                            currency = ready.baseCurrency,
                            maxRows = 6,
                        )
                    }
                }
            }
            if (ready.summary.topMerchants.isNotEmpty()) {
                item(key = "merchants", contentType = "card") { MerchantsCard(ready) }
            }
        }
    }
}

@Composable
private fun TrendCard(ready: SpendingStatsReady, onSelect: (YearMonth) -> Unit) {
    val max = remember(ready.bars) { ready.bars.maxOf { it.amount }.coerceAtLeast(0.0001) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    SectionCard {
        SectionTitle(stringResource(R.string.spend_stats_trend))
        Spacer(Modifier.height(4.dp))
        Text(
            monthYearTitle(ready.selected),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AnimatedMoney(
            amount = ready.bars.firstOrNull { it.month == ready.selected }?.amount ?: 0.0,
            currency = ready.baseCurrency,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            compact = true,
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ready.bars.forEachIndexed { index, bar ->
                val isSel = bar.month == ready.selected
                val target = if (entered) (bar.amount / max).toFloat() else 0f
                val fraction by animateFloatAsState(
                    targetValue = target,
                    animationSpec = tween(650, delayMillis = index * 50, easing = Motion.EmphasizedDecelerate),
                    label = "trendBar",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelect(bar.month) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.6f)
                                .fillMaxHeight(fraction.coerceAtLeast(0.02f))
                                .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(
                                    if (isSel) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        shortMonthName(bar.month),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MerchantsCard(ready: SpendingStatsReady) {
    SectionCard {
        SectionTitle(stringResource(R.string.spend_stats_top_merchants))
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ready.summary.topMerchants.forEachIndexed { i, (name, amount) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${i + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        MoneyFormatter.formatCompact(amount, ready.baseCurrency),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
