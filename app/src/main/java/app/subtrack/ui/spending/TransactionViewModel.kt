package app.subtrack.ui.spending

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.Split
import kotlinx.coroutines.flow.map
import app.subtrack.domain.model.AppSettings
import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TransactionViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.transactionRepository
    private val subs = container.subscriptionRepository
    private val rules = container.amountRuleRepository
    private val splits = container.splitRepository

    val settings: StateFlow<AppSettings?> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val rates: StateFlow<ExchangeRates?> = container.ratesRepository.observeRates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var saving by mutableStateOf(false)
        private set

    fun observe(id: Long): Flow<Transaction?> = repo.observe(id)

    fun observeSplit(transactionId: Long): Flow<Split?> =
        splits.ledger.map { l -> l.splits.firstOrNull { it.transactionId == transactionId } }

    fun observeSubscription(id: Long): Flow<Subscription?> = subs.observe(id)

    fun save(tx: Transaction, onSaved: (Long) -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                val id = repo.upsert(tx)
                onSaved(if (tx.id != 0L) tx.id else id)
            } finally {
                saving = false
            }
        }
    }

    /** Creates / updates the AMOUNT rule of [tx]; [onDone] gets the number of other operations filled in. */
    fun remember(tx: Transaction, amount: Double, currency: String, category: SpendCategory, onDone: (Int) -> Unit) {
        viewModelScope.launch { onDone(rules.remember(tx, amount, currency, category)) }
    }

    /** "This is not an operation": stores an IGNORE rule for the notification shape and deletes the transaction. */
    fun notOperation(tx: Transaction, onDone: () -> Unit) {
        viewModelScope.launch {
            rules.ignoreLike(tx)
            repo.delete(tx.id)
            onDone()
        }
    }

    fun delete(id: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repo.delete(id)
            onDeleted()
        }
    }
}
