package app.subtrack.ui.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.data.repo.Ledger
import app.subtrack.domain.Balance
import app.subtrack.domain.DebtCalculator
import app.subtrack.domain.DebtTotals
import app.subtrack.domain.MinorUnits
import app.subtrack.domain.Settlement
import app.subtrack.domain.Split
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxType
import app.subtrack.domain.model.SpendCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DebtsState(
    val ledger: Ledger,
    val base: String,
    val totals: DebtTotals,
    /** Recent incoming operations that can be chosen as a repayment. */
    val incoming: List<Transaction>,
)

class DebtsViewModel(container: AppContainer) : ViewModel() {
    private val splits = container.splitRepository

    val state: StateFlow<DebtsState?> = combine(
        splits.ledger,
        container.ratesRepository.observeRates(),
        container.settingsRepository.settings,
        container.transactionRepository.observeRange(System.currentTimeMillis() - INCOMING_WINDOW_MS, Long.MAX_VALUE),
    ) { ledger, rates, settings, recent ->
        val used = ledger.settlements.mapNotNull { it.incomeTransactionId }.toSet()
        DebtsState(
            ledger = ledger,
            base = settings.baseCurrency,
            totals = DebtTotals.of(ledger.balances, rates, settings.baseCurrency),
            incoming = recent
                // Transfers only: salary or cashback is never somebody paying a debt back.
                .filter {
                    it.type == TxType.INCOME && !it.needsAmount && it.amount > 0 && it.id !in used &&
                        (it.category == SpendCategory.INCOME_TRANSFER || it.category == SpendCategory.INCOME_OTHER)
                },
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Records a full or partial repayment of [balance]; [onDone] gets the new settlement id for undo. */
    fun settle(balance: Balance, amount: Double, transfer: Transaction?, onDone: (Long) -> Unit) {
        val signed = DebtCalculator.settlementAmount(
            balance.amountMinor, MinorUnits.of(amount, balance.currency),
        ) ?: return
        viewModelScope.launch {
            val id = splits.settle(
                Settlement(
                    personId = balance.personId,
                    currency = balance.currency,
                    amountMinor = signed,
                    timestamp = System.currentTimeMillis(),
                    incomeTransactionId = transfer?.id?.takeIf { signed > 0 },
                ),
            )
            onDone(id)
        }
    }

    fun deleteSettlement(id: Long) {
        viewModelScope.launch { splits.deleteSettlement(id) }
    }

    fun restoreSettlement(settlement: Settlement) {
        viewModelScope.launch { splits.settle(settlement) }
    }

    fun deleteSplit(id: Long) {
        viewModelScope.launch { splits.deleteSplit(id) }
    }

    fun restoreSplit(split: Split) {
        viewModelScope.launch { splits.save(split) }
    }

    private companion object {
        const val INCOMING_WINDOW_MS = 60L * 24 * 60 * 60 * 1000
    }
}
