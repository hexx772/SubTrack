package app.subtrack.ui.debts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.MinorUnits
import app.subtrack.domain.Split
import app.subtrack.domain.SplitMath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** Accepts "1 250", "1250,50"; null for anything else. */
internal fun parseAmount(text: String): Double? {
    val clean = text.filterNot { it.isWhitespace() }.replace(',', '.')
    if (!clean.matches(Regex("\\d{1,11}(\\.\\d*)?"))) return null
    return clean.toDoubleOrNull()
}

internal fun amountText(amount: Double): String = BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString()

data class SplitForm(
    val title: String = "",
    val amount: String = "",
    val currency: String = "",
    /** Names chosen for this split, in the order they were picked. */
    val selected: List<String> = emptyList(),
    val custom: Boolean = false,
    val customAmounts: Map<String, String> = emptyMap(),
    /** Null = I paid. */
    val payer: String? = null,
) {
    val totalMinor: Long get() = parseAmount(amount)?.let { MinorUnits.of(it, currency) } ?: 0L

    /** Shares of the others in minor units, keyed by name; a missing custom amount is 0. */
    fun shares(): Map<String, Long> {
        if (selected.isEmpty()) return emptyMap()
        return if (custom) {
            selected.associateWith { name ->
                parseAmount(customAmounts[name].orEmpty())?.let { MinorUnits.of(it, currency) } ?: 0L
            }
        } else {
            val parts = SplitMath.equal(totalMinor, selected.size + 1, currency)
            selected.mapIndexed { i, name -> name to parts[i + 1] }.toMap()
        }
    }

    /** My share, or null while the split is not valid. */
    fun myShare(): Long? = SplitMath.myShare(totalMinor, shares().values)
}

class SplitViewModel(container: AppContainer, private val transactionId: Long, private val splitId: Long) : ViewModel() {
    private val splits = container.splitRepository
    private val transactions = container.transactionRepository
    private val settings = container.settingsRepository

    var form by mutableStateOf<SplitForm?>(null)
        private set
    var knownNames by mutableStateOf<List<String>>(emptyList())
        private set

    /** True when the total comes from a bank operation: I paid it, amount and currency are fixed. */
    var fromTransaction by mutableStateOf(transactionId != 0L)
        private set
    var editing by mutableStateOf(splitId != 0L)
        private set
    var missing by mutableStateOf(false)
        private set
    private var existing: Split? = null
    private var timestamp = System.currentTimeMillis()
    private var saving = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val ledger = splits.ledger.first()
        knownNames = ledger.people.map { it.name }
        val split = ledger.splits.firstOrNull {
            if (splitId != 0L) it.id == splitId else transactionId != 0L && it.transactionId == transactionId
        }
        val txId = split?.transactionId ?: transactionId.takeIf { it != 0L }
        val tx = txId?.let { transactions.get(it) }
        if ((splitId != 0L && split == null) || (transactionId != 0L && tx == null)) {
            missing = true
            return
        }
        existing = split
        editing = split != null
        fromTransaction = tx != null
        timestamp = split?.timestamp ?: tx?.timestamp ?: timestamp
        val currency = tx?.currency ?: split?.currency ?: settings.current().baseCurrency
        val totalMinor = tx?.let { MinorUnits.of(it.amount, it.currency) } ?: split?.totalMinor
        var result = SplitForm(
            title = split?.title ?: tx?.merchant.orEmpty(),
            amount = totalMinor?.let { amountText(MinorUnits.toAmount(it, currency)) }.orEmpty(),
            currency = currency,
        )
        if (split != null) {
            val names = split.shares.keys.associateWith { ledger.name(it) }
            val equal = SplitMath.equal(split.totalMinor, split.shares.size + 1, split.currency)
            result = result.copy(
                selected = names.values.toList(),
                payer = split.payerId?.let { ledger.name(it) },
                custom = split.shares.values.sorted() != equal.drop(1).sorted(),
                customAmounts = split.shares.map { (id, share) ->
                    names.getValue(id) to amountText(MinorUnits.toAmount(share, split.currency))
                }.toMap(),
            )
        }
        form = result
    }

    fun update(change: SplitForm.() -> SplitForm) {
        form = form?.change()
    }

    fun toggle(name: String) = update {
        if (name in selected) copy(selected = selected - name, payer = payer.takeIf { it != name })
        else copy(selected = selected + name)
    }

    fun addName(raw: String) {
        val name = raw.trim().take(40)
        if (name.isEmpty()) return
        val known = knownNames.firstOrNull { it.equals(name, ignoreCase = true) }
        if (known == null) knownNames = knownNames + name
        val chosen = known ?: name
        update { if (chosen in selected) this else copy(selected = selected + chosen) }
    }

    fun save(defaultTitle: String, onSaved: () -> Unit) {
        val f = form ?: return
        val mine = f.myShare() ?: return
        val shares = f.shares()
        if (saving) return
        saving = true
        viewModelScope.launch {
            val ids = shares.keys.associateWith { splits.person(it) }
            splits.save(
                Split(
                    id = existing?.id ?: 0L,
                    transactionId = existing?.transactionId ?: transactionId.takeIf { it != 0L },
                    title = f.title.trim().ifEmpty { defaultTitle },
                    currency = f.currency,
                    totalMinor = f.totalMinor,
                    myShareMinor = mine,
                    payerId = if (fromTransaction) null else f.payer?.let { ids[it] },
                    timestamp = timestamp,
                    shares = shares.map { (name, share) -> ids.getValue(name) to share }.toMap(),
                ),
            )
            onSaved()
        }
    }
}
