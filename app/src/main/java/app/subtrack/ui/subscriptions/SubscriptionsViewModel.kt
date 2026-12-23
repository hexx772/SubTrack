package app.subtrack.ui.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.SubscriptionItem
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.ui.browse.browseDataFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class StatusFilter { ALL, ACTIVE, PAUSED, CANCELLED }

enum class SortOrder { NEXT_PAYMENT, PRICE_DESC, NAME }

data class ListFilters(
    val query: String = "",
    val status: StatusFilter = StatusFilter.ALL,
    val category: Category? = null,
    val sort: SortOrder = SortOrder.NEXT_PAYMENT,
) {
    val isDefault: Boolean get() = query.isBlank() && status == StatusFilter.ALL && category == null
}

sealed interface ListUiState {
    data object Loading : ListUiState
    data class Ready(
        val baseCurrency: String,
        val items: List<SubscriptionItem>,
        val totalCount: Int,
        val categories: List<Category>,
        val filters: ListFilters,
    ) : ListUiState
}

class SubscriptionsViewModel(container: AppContainer) : ViewModel() {
    private val filters = MutableStateFlow(ListFilters())

    val state: StateFlow<ListUiState> = combine(container.browseDataFlow(), filters) { data, f ->
        val all = data.summary.items
        val present = all.map { it.sub.category }.distinct().sortedBy { it.ordinal }
        val query = f.query.trim().lowercase()
        val filtered = all.filter { item ->
            val sub = item.sub
            val statusOk = when (f.status) {
                StatusFilter.ALL -> true
                StatusFilter.ACTIVE -> sub.status == SubscriptionStatus.ACTIVE
                StatusFilter.PAUSED -> sub.status == SubscriptionStatus.PAUSED
                StatusFilter.CANCELLED -> sub.status == SubscriptionStatus.CANCELLED
            }
            val catOk = f.category == null || sub.category == f.category
            val queryOk = query.isEmpty() ||
                sub.name.lowercase().contains(query) ||
                sub.notes.lowercase().contains(query)
            statusOk && catOk && queryOk
        }
        val sorted = when (f.sort) {
            SortOrder.NEXT_PAYMENT -> filtered // already: active by date, then paused, then cancelled
            SortOrder.PRICE_DESC -> filtered.sortedByDescending { it.priceInBase ?: it.sub.price }
            SortOrder.NAME -> filtered.sortedBy { it.sub.name.lowercase() }
        }
        ListUiState.Ready(
            baseCurrency = data.baseCurrency,
            items = sorted,
            totalCount = all.size,
            categories = present,
            filters = f,
        ) as ListUiState
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListUiState.Loading)

    fun setQuery(q: String) = filters.update { it.copy(query = q) }
    fun setStatus(s: StatusFilter) = filters.update { it.copy(status = s) }
    fun toggleCategory(c: Category) = filters.update { it.copy(category = if (it.category == c) null else c) }
    fun setSort(s: SortOrder) = filters.update { it.copy(sort = s) }
    fun resetFilters() = filters.update { it.copy(query = "", status = StatusFilter.ALL, category = null) }
}
