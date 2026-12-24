package app.subtrack.ui.spending

import app.subtrack.ui.navigation.LocalDockPadding
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import app.subtrack.ui.debts.DebtsCard
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.detection.DetectionController
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.model.TxType
import app.subtrack.ui.browse.SectionCard
import app.subtrack.ui.browse.SectionTitle
import app.subtrack.ui.components.EmptyState
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.components.label
import app.subtrack.ui.theme.AnimatedMoney
import app.subtrack.ui.theme.Motion
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun SpendingScreen(
    onOpenTransaction: (Long) -> Unit,
    onAdd: (TxType) -> Unit,
    onOpenDebts: () -> Unit,
    onSplit: (transactionId: Long) -> Unit,
) {
    val vm = appViewModel<SpendingViewModel> { SpendingViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var accessGranted by remember { mutableStateOf(DetectionController.isNotificationAccessGranted(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessGranted = DetectionController.isNotificationAccessGranted(context)
    }
    SpendingContent(
        state = state,
        query = vm.query,
        searching = vm.searching,
        accessGranted = accessGranted,
        onQuery = vm::onQuery,
        onOpenSearch = vm::openSearch,
        onCloseSearch = vm::closeSearch,
        onShiftMonth = vm::shiftMonth,
        onFilter = vm::setFilter,
        onOpenTransaction = onOpenTransaction,
        onAdd = onAdd,
        onOpenAccessSettings = { DetectionController.openNotificationAccessSettings(context) },
        onNotOperation = vm::notOperation,
        onOpenDebts = onOpenDebts,
        onSplit = onSplit,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SpendingContent(
    state: SpendingUiState,
    query: String,
    searching: Boolean,
    accessGranted: Boolean,
    onQuery: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onShiftMonth: (Int) -> Unit,
    onFilter: (SpendFilter) -> Unit,
    onOpenTransaction: (Long) -> Unit,
    onAdd: (TxType) -> Unit,
    onOpenAccessSettings: () -> Unit,
    onNotOperation: (app.subtrack.domain.model.Transaction, () -> Unit) -> Unit,
    onOpenDebts: () -> Unit,
    onSplit: (Long) -> Unit,
) {
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val notOperationDone = stringResource(R.string.spend_not_operation_done)
    val ready = (state as? SpendingUiState.Ready)?.value
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    var fabOpen by rememberSaveable { mutableStateOf(false) }
    val today = remember { LocalDate.now() }

    BackHandler(enabled = searching) { onCloseSearch() }
    BackHandler(enabled = fabOpen && !searching) { fabOpen = false }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (searching) {
                        IconButton(onClick = onCloseSearch) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.spend_search_close))
                        }
                    }
                },
                title = {
                    if (searching) {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        TextField(
                            value = query,
                            onValueChange = onQuery,
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.spend_search_hint)) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    } else {
                        Text(stringResource(R.string.spend_title))
                    }
                },
                actions = {
                    if (!searching) {
                        IconButton(onClick = onOpenSearch) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.spend_search))
                        }
                        SpendingMenu(onOpenDebts = onOpenDebts, onNewSplit = { onSplit(0L) })
                    } else if (query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.spend_search_clear))
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (ready != null && !searching && ready.groups.isNotEmpty()) {
                val both = ready.trackExpenses && ready.trackIncome
                AddFab(
                    open = fabOpen && both,
                    expanded = fabExpanded,
                    both = both,
                    onToggle = {
                        if (both) fabOpen = !fabOpen
                        else onAdd(if (ready.trackIncome) TxType.INCOME else TxType.EXPENSE)
                    },
                    onPick = { type ->
                        fabOpen = false
                        onAdd(type)
                    },
                )
            }
        },
    ) { padding ->
        if (ready == null) {
            Column(Modifier.fillMaxSize().padding(padding)) {}
            return@Scaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(top = 4.dp, bottom = LocalDockPadding.current + 88.dp),
        ) {
            if (!ready.isSearch && !searching) {
                item(key = "month", contentType = "month") {
                    Column {
                        // Without access nothing is recorded; the empty state says so itself. Part of this item, so
                        // the banner cannot end up scrolled off above the month.
                        if (!accessGranted && ready.autoEnabled && ready.groups.isNotEmpty()) {
                            AccessBanner(onOpenAccessSettings, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                        MonthSwitcher(
                            month = ready.month,
                            delta = ready.monthDelta,
                            canGoNext = ready.canGoNext,
                            onShift = onShiftMonth,
                        )
                    }
                }
                if (ready.needsAmount.isNotEmpty()) {
                    item(key = "needs_amount", contentType = "banner") {
                        NeedsAmountBanner(
                            items = ready.needsAmount,
                            onOpen = onOpenTransaction,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                item(key = "hero", contentType = "hero") {
                    HeroCard(ready, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                ready.debts?.let { totals ->
                    item(key = "debts", contentType = "debts") {
                        DebtsCard(totals, ready.baseCurrency, onOpenDebts, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
                if (ready.trackExpenses && ready.trackIncome) {
                    item(key = "filter", contentType = "filter") {
                        FilterRow(ready.filter, onFilter, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
                if (ready.breakdown.isNotEmpty()) {
                    item(key = "cats", contentType = "card") {
                        SectionCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            SectionTitle(stringResource(R.string.spend_categories))
                            Spacer(Modifier.height(16.dp))
                            CategoryBars(
                                items = ready.breakdown,
                                total = ready.breakdownTotal,
                                currency = ready.baseCurrency,
                            )
                        }
                    }
                }
                if (ready.filter != SpendFilter.INCOME && ready.summary.expenseTotal > 0.0) {
                    item(key = "daily", contentType = "card") {
                        SectionCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            SectionTitle(stringResource(R.string.spend_by_day))
                            Spacer(Modifier.height(16.dp))
                            DailyBars(ready.summary.byDay)
                        }
                    }
                }
            }

            if (ready.groups.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    EmptyBlock(
                        ready = ready,
                        searching = ready.isSearch,
                        accessGranted = accessGranted,
                        onOpenAccessSettings = onOpenAccessSettings,
                        onAddManual = { onAdd(if (ready.trackExpenses) TxType.EXPENSE else TxType.INCOME) },
                    )
                }
            } else {
                ready.groups.forEach { group ->
                    stickyHeader(key = "h_${group.date.toEpochDay()}", contentType = "header") {
                        DayHeader(group, ready, today)
                    }
                    items(group.items, key = { "t_${it.tx.id}" }, contentType = { "tx" }) { item ->
                        TransactionRow(
                            item = item,
                            baseCurrency = ready.baseCurrency,
                            onClick = { onOpenTransaction(item.tx.id) },
                            onSplit = { onSplit(item.tx.id) },
                            onNotOperation = {
                                onNotOperation(item.tx) { scope.launch { snackbar.showSnackbar(notOperationDone) } }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpendingMenu(onOpenDebts: () -> Unit, onNewSplit: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.debt_menu))
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(R.string.debt_title)) },
                leadingIcon = { Icon(Icons.Filled.Group, contentDescription = null) },
                onClick = {
                    open = false
                    onOpenDebts()
                },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(R.string.debt_new_split)) },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                onClick = {
                    open = false
                    onNewSplit()
                },
            )
        }
    }
}

// ---------------------------------------------------------------- notification access missing or revoked

@Composable
private fun AccessBanner(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.NotificationsActive, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.source_access_banner),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Filled.ChevronRight, contentDescription = null)
        }
    }
}

// ---------------------------------------------------------------- operations without an amount

/** Tonal banner "N operations without an amount - clarify"; every listed operation opens its screen with the amount focused. */
@Composable
private fun NeedsAmountBanner(items: List<app.subtrack.domain.model.Transaction>, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    val shown = items.take(BANNER_MAX_ROWS)
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(items.first().id) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Info, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(
                    pluralStringResource(R.plurals.spend_needs_amount_banner, items.size, items.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.ChevronRight, contentDescription = null)
            }
            shown.forEach { tx ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(tx.id) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpendIcon(tx.category, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            tx.merchant.ifBlank { tx.category.label() },
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            txLocalDate(tx.timestamp).let { d ->
                                app.subtrack.ui.components.formatShortDate(d) + ", " + formatTxTime(tx.timestamp)
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        stringResource(R.string.spend_fill_amount),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (items.size > shown.size) {
                Text(
                    stringResource(R.string.spend_needs_amount_more, items.size - shown.size),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private const val BANNER_MAX_ROWS = 4

// ---------------------------------------------------------------- month switcher

@Composable
private fun MonthSwitcher(month: YearMonth, delta: Int, canGoNext: Boolean, onShift: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onShift(-1) }) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = stringResource(R.string.spend_prev_month))
        }
        AnimatedContent(
            targetState = month,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                val dir = if (delta >= 0) 1 else -1
                (slideInHorizontally(tween(Motion.SlideMs, easing = Motion.EmphasizedDecelerate)) { w -> dir * w / 3 } +
                    fadeIn(tween(Motion.FadeInMs, delayMillis = Motion.FadeOutMs))) togetherWith
                    (slideOutHorizontally(tween(Motion.SlideOutMs, easing = Motion.EmphasizedAccelerate)) { w -> -dir * w / 3 } +
                        fadeOut(tween(Motion.FadeOutMs))) using SizeTransform(clip = false)
            },
            label = "month",
        ) { m ->
            Text(
                monthYearTitle(m),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        IconButton(onClick = { onShift(1) }, enabled = canGoNext) {
            Icon(Icons.Filled.ChevronRight, contentDescription = stringResource(R.string.spend_next_month))
        }
    }
}

// ---------------------------------------------------------------- hero

@Composable
private fun HeroCard(ready: SpendingReady, modifier: Modifier = Modifier) {
    val incomeOnly = ready.filter == SpendFilter.INCOME
    val s = ready.summary
    val monthLabel = monthName(ready.month)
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
                stringResource(if (incomeOnly) R.string.spend_received_in else R.string.spend_spent_in, monthLabel),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(4.dp))
            AnimatedMoney(
                amount = if (incomeOnly) s.incomeTotal else s.expenseTotal,
                currency = ready.baseCurrency,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                compact = true,
            )
            Text(
                pluralStringResource(R.plurals.spend_tx_count, ready.monthTxCount, ready.monthTxCount),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (ready.trackIncome && ready.trackExpenses) {
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HeroStat(
                        label = stringResource(R.string.spend_income),
                        amount = s.incomeTotal,
                        currency = ready.baseCurrency,
                        signed = false,
                        modifier = Modifier.weight(1f),
                    )
                    HeroStat(
                        label = stringResource(R.string.spend_balance),
                        amount = s.incomeTotal - s.expenseTotal,
                        currency = ready.baseCurrency,
                        signed = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (s.unconvertibleCurrencies.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.spend_unconvertible, s.unconvertibleCurrencies.sorted().joinToString(", ")),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, amount: Double, currency: String, signed: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AnimatedMoney(
                amount = amount,
                currency = currency,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                compact = true,
            )
        }
    }
}

// ---------------------------------------------------------------- filter

@Composable
private fun FilterRow(selected: SpendFilter, onSelect: (SpendFilter) -> Unit, modifier: Modifier = Modifier) {
    val options = remember {
        listOf(
            SpendFilter.EXPENSE to R.string.spend_expenses,
            SpendFilter.INCOME to R.string.spend_income,
            SpendFilter.ALL to R.string.spend_all,
        )
    }
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (filter, label) ->
            SegmentedButton(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
}

// ---------------------------------------------------------------- daily bars

@Composable
private fun DailyBars(byDay: List<Pair<LocalDate, Double>>) {
    if (byDay.isEmpty()) return
    val values = remember(byDay) { byDay.map { it.second.toFloat() } }
    val max = remember(values) { values.maxOrNull() ?: 0f }
    val todayIndex = remember(byDay) { byDay.indexOfFirst { it.first == LocalDate.now() } }
    val progress = remember(byDay) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(750, easing = Motion.EmphasizedDecelerate)) }
    val bar = MaterialTheme.colorScheme.primary
    val todayColor = MaterialTheme.colorScheme.tertiary
    val stub = MaterialTheme.colorScheme.outlineVariant

    Canvas(Modifier.fillMaxWidth().height(96.dp)) {
        val n = values.size
        val gap = 3.dp.toPx()
        val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
        val minH = 3.dp.toPx()
        val radius = (w / 2f).coerceAtMost(4.dp.toPx())
        val p = progress.value
        values.forEachIndexed { i, v ->
            val frac = if (max > 0f) v / max else 0f
            val h = (frac * size.height * p).coerceAtLeast(minH).coerceAtMost(size.height)
            val color = when {
                v <= 0f -> stub
                i == todayIndex -> todayColor
                else -> bar
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val labelStyle = MaterialTheme.typography.labelSmall
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(byDay.first().first.dayOfMonth.toString(), style = labelStyle, color = color)
        Text(byDay[byDay.size / 2].first.dayOfMonth.toString(), style = labelStyle, color = color)
        Text(byDay.last().first.dayOfMonth.toString(), style = labelStyle, color = color)
    }
}

// ---------------------------------------------------------------- list header

@Composable
private fun DayHeader(group: DayGroup, ready: SpendingReady, today: LocalDate) {
    val title = when (group.date) {
        today -> stringResource(R.string.spend_day_today)
        today.minusDays(1) -> stringResource(R.string.spend_day_yesterday)
        else -> remember(group.date) { formatDayHeader(group.date) }
    }
    val cur = ready.baseCurrency
    val mode = if (ready.isSearch) SpendFilter.ALL else ready.filter
    val totalText = when (mode) {
        SpendFilter.EXPENSE -> "\u2212" + MoneyFormatter.formatCompact(group.expense, cur)
        SpendFilter.INCOME -> "+" + MoneyFormatter.formatCompact(group.income, cur)
        SpendFilter.ALL -> signedCompact(group.income - group.expense, cur)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Text(
            totalText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------- empty states

@Composable
private fun EmptyBlock(
    ready: SpendingReady,
    searching: Boolean,
    accessGranted: Boolean,
    onOpenAccessSettings: () -> Unit,
    onAddManual: () -> Unit,
) {
    when {
        searching -> EmptyState(
            icon = Icons.Filled.SearchOff,
            title = stringResource(R.string.spend_no_results_title),
            message = stringResource(R.string.spend_no_results_message),
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
        !accessGranted -> EmptyState(
            icon = Icons.Filled.NotificationsActive,
            title = stringResource(R.string.spend_access_off_title),
            message = stringResource(R.string.spend_access_off_message),
            modifier = Modifier.fillMaxWidth(),
            action = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenAccessSettings) { Text(stringResource(R.string.spend_access_open)) }
                    OutlinedButton(onClick = onAddManual) { Text(stringResource(R.string.spend_add_manual)) }
                }
            },
        )
        !ready.autoEnabled -> EmptyState(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = stringResource(R.string.spend_empty_title),
            message = stringResource(R.string.spend_tracking_off_message),
            modifier = Modifier.fillMaxWidth(),
            action = { FilledTonalButton(onClick = onAddManual) { Text(stringResource(R.string.spend_add_manual)) } },
        )
        else -> EmptyState(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = stringResource(if (ready.canGoNext) R.string.spend_empty_month_title else R.string.spend_empty_title),
            message = stringResource(if (ready.canGoNext) R.string.spend_empty_month_message else R.string.spend_empty_message),
            modifier = Modifier.fillMaxWidth(),
            action = { FilledTonalButton(onClick = onAddManual) { Text(stringResource(R.string.spend_add_manual)) } },
        )
    }
}

// ---------------------------------------------------------------- FAB

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun AddFab(
    open: Boolean,
    expanded: Boolean,
    both: Boolean,
    onToggle: () -> Unit,
    onPick: (TxType) -> Unit,
) {
    Column(
        modifier = Modifier.padding(bottom = LocalDockPadding.current),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(Motion.FadeInMs)) +
                slideInVertically(tween(Motion.SlideOutMs, easing = Motion.EmphasizedDecelerate)) { it / 2 } +
                scaleIn(tween(Motion.SlideOutMs, easing = Motion.EmphasizedDecelerate), initialScale = 0.8f),
            exit = fadeOut(tween(Motion.FadeOutMs)) +
                slideOutVertically(tween(Motion.FadeInMs, easing = Motion.EmphasizedAccelerate)) { it / 2 } +
                scaleOut(tween(Motion.FadeInMs), targetScale = 0.8f),
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExtendedFloatingActionButton(
                    onClick = { onPick(TxType.INCOME) },
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    icon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null) },
                    text = { Text(stringResource(R.string.spend_add_income)) },
                )
                ExtendedFloatingActionButton(
                    onClick = { onPick(TxType.EXPENSE) },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    icon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null) },
                    text = { Text(stringResource(R.string.spend_add_expense)) },
                )
            }
        }
        ExtendedFloatingActionButton(
            onClick = onToggle,
            expanded = expanded && !open,
            icon = { Icon(if (open) Icons.Filled.Close else Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.spend_add)) },
        )
    }
}

