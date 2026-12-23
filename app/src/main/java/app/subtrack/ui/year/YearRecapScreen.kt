package app.subtrack.ui.year

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.R
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.YearRecap
import app.subtrack.ui.browse.SectionCard
import app.subtrack.ui.browse.SectionTitle
import app.subtrack.ui.browse.browseDataFlow
import app.subtrack.ui.components.EmptyState
import app.subtrack.ui.components.ServiceAvatar
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.theme.AnimatedMoney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId

class YearViewModel(container: AppContainer) : ViewModel() {
    private val year = LocalDate.now().year
    private val zone = ZoneId.systemDefault()

    val state: StateFlow<YearRecap?> = combine(
        container.browseDataFlow(),
        container.transactionRepository.observeRange(
            LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(),
            LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(),
        ),
        container.splitRepository.adjustments,
        container.settingsRepository.settings,
    ) { data, txs, adjustments, settings ->
        // Spending that is not tracked is not summed up.
        YearRecap.build(
            data.summary, if (settings.trackExpenses) txs else emptyList(), adjustments, data.rates, year, zone,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearRecapScreen(onBack: () -> Unit, onOpenSubscription: (Long) -> Unit) {
    val vm = appViewModel<YearViewModel> { YearViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.year_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.year_back))
                    }
                },
            )
        },
    ) { pad ->
        val recap = state ?: return@Scaffold
        if (recap.top.isEmpty() && !recap.hasSpending && recap.unconvertible.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.PieChart,
                    title = stringResource(R.string.year_empty_title),
                    message = stringResource(R.string.year_empty_message),
                )
            }
            return@Scaffold
        }
        val base = recap.baseCurrency
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "forecast") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(24.dp)) {
                        Text(stringResource(R.string.year_forecast_label), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(4.dp))
                        AnimatedMoney(
                            amount = recap.forecastYear,
                            currency = base,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.SemiBold,
                            compact = true,
                        )
                        Text(
                            stringResource(
                                R.string.year_monthly_average, MoneyFormatter.formatCompact(recap.forecastMonth, base),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            item(key = "paid") {
                SectionCard {
                    Text(stringResource(R.string.year_paid_label, recap.year), style = MaterialTheme.typography.labelLarge)
                    if (recap.paidCount == 0) {
                        Text(
                            stringResource(R.string.year_paid_none),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            MoneyFormatter.formatCompact(recap.paidSubscriptions, base),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            pluralStringResource(R.plurals.year_paid_count, recap.paidCount, recap.paidCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (recap.hasSpending) {
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.year_spent_label, recap.year), style = MaterialTheme.typography.labelLarge)
                        Text(
                            MoneyFormatter.formatCompact(recap.spentTotal, base),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (recap.top.isNotEmpty()) {
                item(key = "top") {
                    SectionCard {
                        SectionTitle(stringResource(R.string.year_top))
                        Spacer(Modifier.height(8.dp))
                        recap.top.forEach { cost ->
                            val sub = cost.item.sub
                            Row(
                                Modifier.fillMaxWidth().clickable { onOpenSubscription(sub.id) }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ServiceAvatar(name = sub.name, color = sub.color, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    sub.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.year_per_year, MoneyFormatter.formatCompact(cost.perYear, base)),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            if (recap.unconvertible.isNotEmpty()) {
                item(key = "unconvertible") {
                    Text(
                        stringResource(R.string.year_unconvertible, recap.unconvertible.joinToString(", ")),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
