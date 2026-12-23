package app.subtrack.ui.debts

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.domain.Balance
import app.subtrack.domain.DebtTotals
import app.subtrack.domain.MinorUnits
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.Settlement
import app.subtrack.domain.Split
import app.subtrack.domain.model.Transaction
import app.subtrack.ui.browse.SectionCard
import app.subtrack.ui.browse.SectionTitle
import app.subtrack.ui.components.EmptyState
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.components.formatShortDate
import app.subtrack.ui.spending.txLocalDate
import kotlinx.coroutines.launch

private fun money(minor: Long, currency: String): String =
    MoneyFormatter.format(MinorUnits.toAmount(kotlin.math.abs(minor), currency), currency)

/** "owes you 5 000 ₸" / "you owe 2 000 ₸" (gender-neutral in Russian). */
@Composable
private fun balanceText(balance: Balance): String = stringResource(
    if (balance.amountMinor > 0) R.string.debt_owes_you else R.string.debt_you_owe,
    money(balance.amountMinor, balance.currency),
)

/** The same as a standalone headline. */
@Composable
private fun balanceTitle(balance: Balance): String = balanceText(balance).replaceFirstChar { it.uppercase() }

@Composable
private fun TotalsBlock(totals: DebtTotals, base: String) {
    val approx = if (totals.approximate) "≈ " else ""
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(R.string.debt_owed_to_me to totals.owedToMe, R.string.debt_i_owe to totals.iOwe)
            .filter { it.second > 0.0 }
            .forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                    Text(
                        approx + MoneyFormatter.formatCompact(value, base),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
    }
    if (totals.unconvertible.isNotEmpty()) {
        Text(
            stringResource(R.string.debt_unconvertible, totals.unconvertible.joinToString(", ")),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** Compact entry point on the Spending tab; shown only while something is owed. */
@Composable
fun DebtsCard(totals: DebtTotals, base: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Group, contentDescription = stringResource(R.string.debt_title))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { TotalsBlock(totals, base) }
            Icon(Icons.Filled.ChevronRight, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.debt_back))
            }
        },
    )
}

@Composable
fun DebtsScreen(onBack: () -> Unit, onOpenPerson: (Long) -> Unit, onNewSplit: () -> Unit) {
    val vm = appViewModel<DebtsViewModel> { DebtsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { BackBar(stringResource(R.string.debt_title), onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewSplit,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.debt_new_split)) },
            )
        },
    ) { pad ->
        val s = state ?: return@Scaffold
        val balances = s.ledger.balances.groupBy { it.personId }
        // People with open balances first; settled ones stay reachable for their history.
        val withHistory = s.ledger.splits.flatMap { it.shares.keys + listOfNotNull(it.payerId) }.toSet() +
            s.ledger.settlements.map { it.personId }
        val people = s.ledger.people.filter { it.id in withHistory }.sortedBy { if (it.id in balances) 0 else 1 }
        if (people.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.Group,
                    title = stringResource(R.string.debt_empty_title),
                    message = stringResource(R.string.debt_empty_message),
                )
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (s.ledger.balances.isNotEmpty()) {
                item(key = "totals") {
                    SectionCard(Modifier.padding(bottom = 8.dp)) {
                        TotalsBlock(s.totals, s.base)
                        if (s.totals.approximate) {
                            Text(
                                stringResource(R.string.debt_approx_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
            items(people, key = { it.id }) { person ->
                Surface(
                    onClick = { onOpenPerson(person.id) },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        PersonAvatar(person.name)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                person.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val open = balances[person.id]
                            if (open == null) {
                                Text(
                                    stringResource(R.string.debt_settled),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                open.forEach { Text(balanceText(it), style = MaterialTheme.typography.bodyMedium) }
                            }
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PersonAvatar(name: String) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
        Box(Modifier.heightIn(min = 44.dp).width(44.dp), contentAlignment = Alignment.Center) {
            Text(
                name.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

private sealed interface HistoryRow {
    val timestamp: Long
    val key: String

    data class Expense(val split: Split, val signed: Long) : HistoryRow {
        override val timestamp get() = split.timestamp
        override val key get() = "s${split.id}"
    }

    data class Repayment(val settlement: Settlement) : HistoryRow {
        override val timestamp get() = settlement.timestamp
        override val key get() = "r${settlement.id}"
    }
}

@Composable
fun DebtPersonScreen(personId: Long, onBack: () -> Unit, onOpenSplit: (Long) -> Unit) {
    val vm = appViewModel<DebtsViewModel> { DebtsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var settleCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    val doneText = stringResource(R.string.debt_return_done)
    val deletedText = stringResource(R.string.debt_deleted)
    val undoText = stringResource(R.string.debt_undo)

    fun offerUndo(message: String, undo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, undoText, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }

    Scaffold(
        topBar = { BackBar(state?.ledger?.name(personId).orEmpty(), onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val s = state ?: return@Scaffold
        val balances = s.ledger.balances.filter { it.personId == personId }
        val rows = remember(s.ledger, personId) {
            val expenses = s.ledger.splits.mapNotNull { split ->
                val share = split.shares[personId]
                when {
                    split.payerId == null && share != null -> HistoryRow.Expense(split, share)
                    split.payerId == personId -> HistoryRow.Expense(split, -split.myShareMinor)
                    else -> null
                }
            }
            val repayments = s.ledger.settlements.filter { it.personId == personId }.map { HistoryRow.Repayment(it) }
            (expenses + repayments).sortedByDescending { it.timestamp }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (balances.isEmpty()) {
                item(key = "settled") {
                    SectionCard { Text(stringResource(R.string.debt_settled), style = MaterialTheme.typography.titleMedium) }
                }
            }
            items(balances, key = { "b_" + it.currency }) { balance ->
                SectionCard {
                    Text(balanceTitle(balance), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(onClick = { settleCurrency = balance.currency }) {
                        Text(stringResource(if (balance.amountMinor > 0) R.string.debt_returned else R.string.debt_return_mine))
                    }
                }
            }
            if (rows.isNotEmpty()) {
                item(key = "history") {
                    SectionTitle(stringResource(R.string.debt_history), Modifier.padding(top = 16.dp))
                }
            }
            items(rows, key = { it.key }) { row ->
                val title: String
                val detail: String
                val amount: String
                when (row) {
                    is HistoryRow.Expense -> {
                        title = row.split.title
                        val payer = row.split.payerId
                        detail = if (payer == null) stringResource(R.string.debt_history_paid_by_me)
                        else stringResource(R.string.debt_history_paid_by_other, s.ledger.name(payer))
                        amount = (if (row.signed >= 0) "+" else "−") + money(row.signed, row.split.currency)
                    }
                    is HistoryRow.Repayment -> {
                        val back = row.settlement.amountMinor > 0
                        title = stringResource(if (back) R.string.debt_history_returned else R.string.debt_history_paid)
                        detail = ""
                        amount = (if (back) "−" else "+") + money(row.settlement.amountMinor, row.settlement.currency)
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier
                            .clickable(enabled = row is HistoryRow.Expense) {
                                (row as? HistoryRow.Expense)?.let { onOpenSplit(it.split.id) }
                            }
                            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(formatShortDate(txLocalDate(row.timestamp)), detail)
                                    .filter { it.isNotEmpty() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(amount, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        IconButton(onClick = {
                            when (row) {
                                is HistoryRow.Expense -> {
                                    vm.deleteSplit(row.split.id)
                                    offerUndo(deletedText) { vm.restoreSplit(row.split) }
                                }
                                is HistoryRow.Repayment -> {
                                    vm.deleteSettlement(row.settlement.id)
                                    offerUndo(deletedText) { vm.restoreSettlement(row.settlement) }
                                }
                            }
                        }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.debt_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        balances.firstOrNull { it.currency == settleCurrency }?.let { balance ->
            SettleDialog(
                balance = balance,
                incoming = if (balance.amountMinor > 0) {
                    s.incoming.filter { it.currency == balance.currency }.take(5)
                } else {
                    emptyList()
                },
                onDismiss = { settleCurrency = null },
                onConfirm = { amount, transfer ->
                    settleCurrency = null
                    vm.settle(balance, amount, transfer) { id -> offerUndo(doneText) { vm.deleteSettlement(id) } }
                },
            )
        }
    }
}

@Composable
private fun SettleDialog(
    balance: Balance,
    incoming: List<Transaction>,
    onDismiss: () -> Unit,
    onConfirm: (Double, Transaction?) -> Unit,
) {
    val full = MinorUnits.toAmount(kotlin.math.abs(balance.amountMinor), balance.currency)
    var text by rememberSaveable { mutableStateOf(amountText(full)) }
    var transferId by rememberSaveable { mutableStateOf(0L) }
    val amount = parseAmount(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(balanceTitle(balance)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(14) },
                    label = { Text(stringResource(R.string.debt_return_amount) + ", " + balance.currency) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (incoming.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.debt_return_from), style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(transferId == 0L, stringResource(R.string.debt_return_no_transfer)) { transferId = 0L }
                    incoming.forEach { tx ->
                        ChoiceRow(
                            selected = transferId == tx.id,
                            label = MoneyFormatter.format(tx.amount, tx.currency) + " · " +
                                formatShortDate(txLocalDate(tx.timestamp)) +
                                if (tx.merchant.isBlank()) "" else " · " + tx.merchant,
                        ) {
                            transferId = tx.id
                            text = amountText(minOf(tx.amount, full))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = amount != null && amount > 0.0,
                onClick = {
                    val transfer = incoming.firstOrNull { it.id == transferId }
                    // A repayment cannot exclude more than the chosen transfer brought in.
                    onConfirm(if (transfer == null) amount!! else minOf(amount!!, transfer.amount), transfer)
                },
            ) { Text(stringResource(R.string.debt_return_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.debt_cancel)) } },
    )
}

@Composable
private fun ChoiceRow(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
