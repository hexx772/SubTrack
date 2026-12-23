package app.subtrack.ui.subscriptions

import app.subtrack.ui.navigation.LocalDockPadding
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.domain.model.Category
import app.subtrack.ui.browse.SubscriptionCard
import app.subtrack.ui.components.EmptyState
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.components.icon
import app.subtrack.ui.components.label

@Composable
fun SubscriptionsScreen(onOpenSubscription: (Long) -> Unit, onAdd: () -> Unit) {
    val vm = appViewModel<SubscriptionsViewModel> { SubscriptionsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    SubscriptionsContent(
        state = state,
        onOpenSubscription = onOpenSubscription,
        onAdd = onAdd,
        onQuery = vm::setQuery,
        onStatus = vm::setStatus,
        onCategory = vm::toggleCategory,
        onSort = vm::setSort,
        onReset = vm::resetFilters,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubscriptionsContent(
    state: ListUiState,
    onOpenSubscription: (Long) -> Unit,
    onAdd: () -> Unit,
    onQuery: (String) -> Unit,
    onStatus: (StatusFilter) -> Unit,
    onCategory: (Category) -> Unit,
    onSort: (SortOrder) -> Unit,
    onReset: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { onQuery(query) }
    LaunchedEffect(searching) { if (searching) runCatching { focus.requestFocus() } }

    fun closeSearch() {
        searching = false
        query = ""
        onQuery("")
    }
    BackHandler(enabled = searching) { closeSearch() }

    val ready = state as? ListUiState.Ready

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (searching) {
                        IconButton(onClick = { closeSearch() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.list_close_search),
                            )
                        }
                    }
                },
                title = {
                    if (searching) {
                        TextField(
                            value = query,
                            onValueChange = { query = it; onQuery(it) },
                            placeholder = { Text(stringResource(R.string.list_search_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focus),
                        )
                    } else {
                        Text(stringResource(R.string.list_title))
                    }
                },
                actions = {
                    if (searching) {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = ""; onQuery("") }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.list_clear))
                            }
                        }
                    } else {
                        IconButton(onClick = { searching = true }) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.list_search))
                        }
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) {
                            Icon(Icons.Filled.FilterList, contentDescription = stringResource(R.string.list_sort))
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SortOrder.entries.forEach { order ->
                                val selected = ready?.filters?.sort == order
                                DropdownMenuItem(
                                    text = { Text(sortLabel(order)) },
                                    onClick = { onSort(order); sortMenu = false },
                                    leadingIcon = {
                                        if (selected) Icon(Icons.Filled.Check, contentDescription = null)
                                        else Spacer(Modifier.size(24.dp))
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (ready != null && ready.totalCount > 0) {
                FloatingActionButton(onClick = onAdd, modifier = Modifier.padding(bottom = LocalDockPadding.current)) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.list_add))
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                ready == null -> Unit
                ready.totalCount == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = Icons.Filled.Subscriptions,
                        title = stringResource(R.string.list_empty_title),
                        message = stringResource(R.string.list_empty_message),
                        action = {
                            Button(onClick = onAdd) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.list_add))
                            }
                        },
                    )
                }
                else -> {
                    FilterRows(ready, onStatus, onCategory)
                    if (ready.items.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyState(
                                icon = Icons.Filled.SearchOff,
                                title = stringResource(R.string.list_no_results_title),
                                message = stringResource(R.string.list_no_results_message),
                                action = {
                                    OutlinedButton(onClick = {
                                        query = ""
                                        onReset()
                                    }) { Text(stringResource(R.string.list_reset_filters)) }
                                },
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalDockPadding.current + 88.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(ready.items, key = { it.sub.id }, contentType = { "sub" }) { item ->
                                SubscriptionCard(
                                    item = item,
                                    baseCurrency = ready.baseCurrency,
                                    onClick = { onOpenSubscription(item.sub.id) },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220, easing = LinearOutSlowInEasing),
                                        placementSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                            visibilityThreshold = IntOffset.VisibilityThreshold,
                                        ),
                                        fadeOutSpec = tween(150),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterRows(
    state: ListUiState.Ready,
    onStatus: (StatusFilter) -> Unit,
    onCategory: (Category) -> Unit,
) {
    Column {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(StatusFilter.entries, key = { it.name }) { filter ->
                val selected = state.filters.status == filter
                FilterChip(
                    selected = selected,
                    onClick = { onStatus(filter) },
                    label = { Text(statusFilterLabel(filter)) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                )
            }
        }
        if (state.categories.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.categories, key = { it.name }) { cat ->
                    val selected = state.filters.category == cat
                    FilterChip(
                        selected = selected,
                        onClick = { onCategory(cat) },
                        label = { Text(cat.label()) },
                        leadingIcon = {
                            Icon(
                                cat.icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun statusFilterLabel(f: StatusFilter): String = stringResource(
    when (f) {
        StatusFilter.ALL -> R.string.list_filter_all
        StatusFilter.ACTIVE -> R.string.list_status_active
        StatusFilter.PAUSED -> R.string.list_status_paused
        StatusFilter.CANCELLED -> R.string.list_status_cancelled
    },
)

@Composable
private fun sortLabel(o: SortOrder): String = stringResource(
    when (o) {
        SortOrder.NEXT_PAYMENT -> R.string.list_sort_next
        SortOrder.PRICE_DESC -> R.string.list_sort_price
        SortOrder.NAME -> R.string.list_sort_name
    },
)
