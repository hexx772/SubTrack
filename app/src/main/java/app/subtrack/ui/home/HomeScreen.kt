package app.subtrack.ui.home

import app.subtrack.ui.navigation.LocalDockPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.Summary
import app.subtrack.domain.SubscriptionItem
import app.subtrack.ui.browse.DaysChip
import app.subtrack.ui.browse.SectionCard
import app.subtrack.ui.browse.SectionTitle
import app.subtrack.ui.browse.SubscriptionCard
import app.subtrack.ui.browse.categoryColor
import app.subtrack.ui.browse.convertedPrice
import app.subtrack.ui.browse.pluralText
import app.subtrack.ui.components.EmptyState
import app.subtrack.ui.components.ServiceAvatar
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.components.cycleLabel
import app.subtrack.ui.components.label
import app.subtrack.ui.spending.CategoryBars
import app.subtrack.ui.spending.TransactionRow
import app.subtrack.ui.spending.incomeColor
import app.subtrack.ui.theme.AnimatedMoney
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    onOpenSubscription: (Long) -> Unit,
    onAdd: () -> Unit,
    onOpenDetected: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSpending: () -> Unit = {},
    onOpenTransaction: (Long) -> Unit = {},
    onOpenYear: () -> Unit = {},
) {
    val vm = appViewModel<HomeViewModel> { HomeViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    HomeContent(
        state = state,
        onOpenSubscription = onOpenSubscription,
        onAdd = onAdd,
        onOpenDetected = onOpenDetected,
        onOpenStats = onOpenStats,
        onOpenSpending = onOpenSpending,
        onOpenTransaction = onOpenTransaction,
        onOpenYear = onOpenYear,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    state: HomeUiState,
    onOpenSubscription: (Long) -> Unit,
    onAdd: () -> Unit,
    onOpenDetected: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSpending: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    onOpenYear: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val ready = state as? HomeUiState.Ready
    val isEmpty = ready != null && ready.summary.items.isEmpty()
    val topItems = remember(ready?.summary) { ready?.summary?.items?.take(5).orEmpty() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = {
            LargeTopAppBar(
                title = { Text(greeting(), fontWeight = FontWeight.SemiBold) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (ready != null && !isEmpty) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    modifier = Modifier.padding(bottom = LocalDockPadding.current),
                    expanded = fabExpanded,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.home_add)) },
                )
            }
        },
    ) { padding ->
        when {
            ready == null -> Box(Modifier.fillMaxSize().padding(padding))
            isEmpty && ready.spending?.hasAny != true -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.Subscriptions,
                    title = stringResource(R.string.home_empty_title),
                    message = stringResource(R.string.home_empty_message),
                    action = {
                        Button(onClick = onAdd) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.home_empty_action))
                        }
                    },
                )
            }
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = LocalDockPadding.current + 88.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val summary = ready.summary
                if (!isEmpty) {
                    item(key = "hero", contentType = "hero") {
                        HeroCard(summary, onOpenYear, Modifier.padding(horizontal = 16.dp))
                    }
                }
                if (ready.pendingCount > 0) {
                    item(key = "banner", contentType = "banner") {
                        DetectedBanner(ready.pendingCount, onOpenDetected, Modifier.padding(horizontal = 16.dp))
                    }
                }
                ready.spending?.let { sp ->
                    item(key = "spending", contentType = "spending") {
                        SpendingCard(sp, onOpenSpending, onOpenTransaction, Modifier.padding(horizontal = 16.dp))
                    }
                }
                if (isEmpty) {
                    item(key = "empty_subs", contentType = "empty") {
                        EmptyState(
                            icon = Icons.Filled.Subscriptions,
                            title = stringResource(R.string.home_empty_title),
                            message = stringResource(R.string.home_empty_message),
                            modifier = Modifier.fillMaxWidth(),
                            action = {
                                Button(onClick = onAdd) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.home_empty_action))
                                }
                            },
                        )
                    }
                } else {
                item(key = "upcoming", contentType = "upcoming") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionTitle(
                            text = stringResource(R.string.home_upcoming),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        if (summary.upcoming.isEmpty()) {
                            SectionCard(Modifier.padding(horizontal = 16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.Event,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        stringResource(R.string.home_upcoming_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            LazyRow(
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(summary.upcoming, key = { it.sub.id }, contentType = { "upcoming_card" }) { item ->
                                    UpcomingCard(item, summary.baseCurrency) { onOpenSubscription(item.sub.id) }
                                }
                            }
                        }
                    }
                }
                if (summary.byCategory.isNotEmpty()) {
                    item(key = "categories", contentType = "categories") {
                        CategoryBreakdownCard(summary, onOpenStats, Modifier.padding(horizontal = 16.dp))
                    }
                }
                item(key = "all_title", contentType = "title") {
                    SectionTitle(
                        text = stringResource(R.string.home_all_subscriptions),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                items(topItems, key = { "sub_${it.sub.id}" }, contentType = { "sub" }) { item ->
                    SubscriptionCard(
                        item = item,
                        baseCurrency = summary.baseCurrency,
                        onClick = { onOpenSubscription(item.sub.id) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun greeting(): String {
    val hour = remember { LocalTime.now().hour }
    return stringResource(
        when (hour) {
            in 5..11 -> R.string.home_greeting_morning
            in 12..17 -> R.string.home_greeting_afternoon
            in 18..22 -> R.string.home_greeting_evening
            else -> R.string.home_greeting_night
        },
    )
}

@Composable
private fun HeroCard(summary: Summary, onOpenYear: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(24.dp)) {
            Text(
                stringResource(R.string.home_spending_per_month),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(4.dp))
            AnimatedMoney(
                amount = summary.monthlyTotal,
                currency = summary.baseCurrency,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                compact = true,
            )
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(onClickLabel = stringResource(R.string.year_title), onClick = onOpenYear),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.home_per_year), style = MaterialTheme.typography.labelMedium)
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    AnimatedMoney(
                        amount = summary.yearlyTotal,
                        currency = summary.baseCurrency,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        compact = true,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_active_label), style = MaterialTheme.typography.labelMedium)
                    Text(
                        pluralText(R.plurals.home_active_count, summary.activeCount),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            if (summary.unconvertibleCurrencies.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            R.string.home_unconvertible,
                            summary.unconvertibleCurrencies.sorted().joinToString(", "),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetectedBanner(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(14.dp))
            Text(
                pluralText(R.plurals.home_detected_banner, count),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.home_review),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun UpcomingCard(item: SubscriptionItem, base: String, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val urgent = item.daysLeft <= 1
    val sub = item.sub
    Card(
        onClick = onClick,
        modifier = Modifier.width(176.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (urgent) s.errorContainer else s.surfaceContainerHigh,
            contentColor = if (urgent) s.onErrorContainer else s.onSurface,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            ServiceAvatar(name = sub.name, color = sub.color, size = 44.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                sub.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                app.subtrack.domain.MoneyFormatter.format(sub.price, sub.currency),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                convertedPrice(item, base) ?: cycleLabel(sub.cycle),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            DaysChip(days = item.daysLeft, onUrgentSurface = urgent)
        }
    }
}

@Composable
private fun CategoryBreakdownCard(summary: Summary, onOpenStats: () -> Unit, modifier: Modifier = Modifier) {
    val total = summary.byCategory.sumOf { it.second }
    if (total <= 0.0) return
    val top = summary.byCategory.take(4)
    val restSum = summary.byCategory.drop(4).sumOf { it.second }
    SectionCard(modifier) {
        SectionTitle(
            text = stringResource(R.string.home_categories),
            trailing = {
                TextButton(onClick = onOpenStats) { Text(stringResource(R.string.home_see_stats)) }
            },
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(CircleShape),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            top.forEach { (cat, amount) ->
                Box(
                    Modifier
                        .weight((amount / total).toFloat().coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .background(categoryColor(cat)),
                )
            }
            if (restSum > 0.0) {
                Box(
                    Modifier
                        .weight((restSum / total).toFloat().coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            top.forEach { (cat, amount) ->
                LegendRow(
                    color = categoryColor(cat),
                    name = cat.label(),
                    amount = MoneyFormatter.formatCompact(amount, summary.baseCurrency),
                    percent = (amount / total * 100).roundToInt(),
                )
            }
            if (restSum > 0.0) {
                LegendRow(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    name = stringResource(R.string.home_others),
                    amount = MoneyFormatter.formatCompact(restSum, summary.baseCurrency),
                    percent = (restSum / total * 100).roundToInt(),
                )
            }
        }
    }
}

@Composable
private fun LegendRow(color: androidx.compose.ui.graphics.Color, name: String, amount: String, percent: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color),
        )
        Spacer(Modifier.width(12.dp))
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
        Text(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(12.dp))
        Text(
            "$percent%",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(36.dp),
        )
    }
}

@Composable
private fun SpendingCard(
    sp: HomeSpending,
    onOpenSpending: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val diff = sp.total - sp.previousTotal
    Card(
        onClick = onOpenSpending,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionTitle(
                    text = stringResource(R.string.spend_home_title),
                    trailing = {
                        TextButton(onClick = onOpenSpending) { Text(stringResource(R.string.spend_home_more)) }
                    },
                )
                AnimatedMoney(
                    amount = sp.total,
                    currency = sp.baseCurrency,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    compact = true,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val up = diff > 0.5
                    val down = diff < -0.5
                    if (sp.hasPrevious && (up || down)) {
                        Icon(
                            if (up) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (up) MaterialTheme.colorScheme.error else incomeColor(),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    val amountText = MoneyFormatter.formatCompact(kotlin.math.abs(diff), sp.baseCurrency)
                    Text(
                        text = when {
                            !sp.hasPrevious -> stringResource(R.string.spend_home_first)
                            up -> stringResource(R.string.spend_home_up, amountText)
                            down -> stringResource(R.string.spend_home_down, amountText)
                            else -> stringResource(R.string.spend_home_same)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (sp.topCategories.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    CategoryBars(
                        items = sp.topCategories,
                        total = sp.total,
                        currency = sp.baseCurrency,
                        maxRows = 3,
                        foldRest = false,
                    )
                }
            }
            if (sp.recent.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.spend_home_recent),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                sp.recent.forEach { item ->
                    TransactionRow(
                        item = item,
                        baseCurrency = sp.baseCurrency,
                        onClick = { onOpenTransaction(item.tx.id) },
                        showDate = true,
                    )
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.spend_home_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}
