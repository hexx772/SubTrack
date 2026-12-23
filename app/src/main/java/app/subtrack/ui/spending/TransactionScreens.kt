package app.subtrack.ui.spending

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.Currencies
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.MinorUnits
import androidx.compose.material.icons.filled.Group
import app.subtrack.domain.model.AmountSource
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxSource
import app.subtrack.domain.model.TxType
import app.subtrack.ui.components.CurrencyPickerSheet
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.components.color
import app.subtrack.ui.components.expenseCategories
import app.subtrack.ui.components.formatDate
import app.subtrack.ui.components.icon
import app.subtrack.ui.components.incomeCategories
import app.subtrack.ui.components.label
import app.subtrack.ui.edit.AppDatePickerDialog
import app.subtrack.work.NotificationHelper
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// ---------------------------------------------------------------- Add

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(type: TxType, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val vm = appViewModel<TransactionViewModel>(key = "tx_add") { TransactionViewModel(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings
    if (s == null) {
        Scaffold { pad -> Box(Modifier.fillMaxSize().padding(pad)) }
        return
    }
    TransactionForm(
        initial = null,
        initialType = type,
        baseCurrency = s.baseCurrency,
        saving = vm.saving,
        onClose = onBack,
        onSubmit = { r ->
            vm.save(
                Transaction(
                    type = r.type,
                    amount = r.amount,
                    currency = r.currency,
                    merchant = r.merchant,
                    category = r.category,
                    timestamp = r.timestamp,
                    note = r.note,
                    source = TxSource.MANUAL,
                ),
                onSaved,
            )
        },
    )
}

// ---------------------------------------------------------------- View / edit / delete

private sealed interface TxLoad {
    data object Loading : TxLoad
    data object Missing : TxLoad
    data class Found(val tx: Transaction) : TxLoad
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionScreen(id: Long, onBack: () -> Unit, onSplit: (Long) -> Unit) {
    val vm = appViewModel<TransactionViewModel>(key = "tx_$id") { TransactionViewModel(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    // An operation without an amount opens straight in the form (amount focused) until the user backs out of it once.
    var autoFillDismissed by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val loadFlow = remember(id) {
        vm.observe(id).map<_, TxLoad> { if (it == null) TxLoad.Missing else TxLoad.Found(it) }
    }
    val load by loadFlow.collectAsStateWithLifecycle(TxLoad.Loading)

    when (val l = load) {
        TxLoad.Loading -> Scaffold { pad -> Box(Modifier.fillMaxSize().padding(pad)) }
        TxLoad.Missing -> Scaffold(
            topBar = { TxTopBar(stringResource(R.string.spend_transaction), onBack) },
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.spend_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        is TxLoad.Found -> {
            val tx = l.tx
            val base = settings?.baseCurrency ?: tx.currency
            if (editing || (tx.needsAmount && !autoFillDismissed)) {
                TransactionForm(
                    initial = tx,
                    initialType = tx.type,
                    baseCurrency = base,
                    saving = vm.saving,
                    focusAmount = tx.needsAmount,
                    rememberFor = tx.merchant.takeIf {
                        tx.needsAmount && tx.type == TxType.EXPENSE && tx.sourceApp.isNotBlank() && tx.merchant.isNotBlank()
                    },
                    onClose = {
                        editing = false
                        autoFillDismissed = true
                    },
                    onSubmit = { r ->
                        vm.save(
                            tx.copy(
                                type = r.type,
                                amount = r.amount,
                                currency = r.currency,
                                merchant = r.merchant,
                                category = r.category,
                                timestamp = r.timestamp,
                                note = r.note,
                                needsAmount = false, // saving a valid amount completes the operation
                                amountSource = if (tx.needsAmount || r.amount != tx.amount) AmountSource.MANUAL else tx.amountSource,
                            ),
                        ) {
                            if (tx.needsAmount) NotificationHelper.cancelAmountPrompt(context, tx.id)
                            editing = false
                            if (r.remember && tx.needsAmount) {
                                vm.remember(tx, r.amount, r.currency, r.category) { filled ->
                                    scope.launch {
                                        snackbar.showSnackbar(
                                            if (filled > 0) {
                                                context.resources.getQuantityString(R.plurals.spend_filled_more, filled, filled)
                                            } else {
                                                context.getString(
                                                    R.string.spend_remembered, tx.merchant, MoneyFormatter.format(r.amount, r.currency),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            } else {
                val converted = remember(tx, rates, base) {
                    val r = rates
                    if (r == null || tx.currency == base) null
                    else CurrencyConverter(r).convert(tx.amount, tx.currency, base)
                }
                TransactionDetail(
                    tx = tx,
                    baseCurrency = base,
                    converted = converted,
                    vm = vm,
                    onBack = onBack,
                    onEdit = { editing = true },
                    onSplit = { onSplit(tx.id) },
                    onDelete = { confirmDelete = true },
                    snackbar = snackbar,
                    onNotOperation = {
                        vm.notOperation(tx) {
                            // the transaction is gone; the confirmation outlives this screen as a toast
                            android.widget.Toast.makeText(context, R.string.spend_not_operation_done, android.widget.Toast.LENGTH_LONG).show()
                            onBack()
                        }
                    },
                )
            }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text(stringResource(R.string.spend_delete_title)) },
                    text = {
                        val split by vm.observeSplit(tx.id).collectAsStateWithLifecycle(initialValue = null)
                        Text(
                            stringResource(R.string.spend_delete_message) +
                                if (split != null) "\n\n" + stringResource(R.string.debt_delete_tx_note) else "",
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmDelete = false
                            vm.delete(tx.id) { onBack() }
                        }) { Text(stringResource(R.string.spend_delete), color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.spend_cancel)) }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TxTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.spend_back))
            }
        },
        actions = actions,
    )
}

@Composable
private fun TransactionDetail(
    tx: Transaction,
    baseCurrency: String,
    converted: Double?,
    vm: TransactionViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSplit: () -> Unit,
    snackbar: SnackbarHostState,
    onNotOperation: () -> Unit,
) {
    val income = tx.type == TxType.INCOME
    val context = LocalContext.current
    val appLabel = remember(tx.sourceApp) {
        if (tx.sourceApp.isBlank()) {
            null
        } else {
            try {
                val pm = context.packageManager
                pm.getApplicationInfo(tx.sourceApp, 0).loadLabel(pm).toString()
            } catch (_: Exception) {
                null
            }
        }
    }
    val date = remember(tx.timestamp) { txLocalDate(tx.timestamp) }
    val sourceText = when (tx.source) {
        TxSource.NOTIFICATION ->
            if (appLabel != null) stringResource(R.string.spend_source_notification, appLabel)
            else stringResource(R.string.spend_source_notification_plain)
        TxSource.MANUAL -> stringResource(R.string.spend_source_manual)
        TxSource.SHARED_TEXT -> stringResource(R.string.spend_source_shared)
    }
    val linkedFlow = remember(tx.subscriptionId) {
        val sid = tx.subscriptionId
        if (sid == null) flowOf<Subscription?>(null) else vm.observeSubscription(sid)
    }
    val linked by linkedFlow.collectAsStateWithLifecycle(initialValue = null)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TxTopBar(
                title = stringResource(R.string.spend_transaction),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.spend_edit))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.spend_delete))
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = if (income) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (income) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SpendIcon(tx.category, size = 64.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        tx.merchant.ifBlank { tx.category.label() },
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (tx.needsAmount) {
                        NoAmountPill()
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(onClick = onEdit) { Text(stringResource(R.string.spend_fill_amount)) }
                    } else Text(
                        signedAmount(tx.type, tx.amount, tx.currency),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    if (converted != null && !tx.needsAmount) {
                        Text(
                            stringResource(R.string.spend_approx, MoneyFormatter.format(converted, baseCurrency)),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    if (!tx.needsAmount && tx.amountSource == AmountSource.RULE) {
                        Spacer(Modifier.height(8.dp))
                        ByRulePill()
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    DetailRow(Icons.Filled.CalendarMonth, stringResource(R.string.spend_date), formatDate(date))
                    DetailRow(Icons.Filled.Schedule, stringResource(R.string.spend_time), formatTxTime(tx.timestamp))
                    DetailRow(tx.category.icon, stringResource(R.string.spend_category), tx.category.label())
                    if (tx.note.isNotBlank()) {
                        DetailRow(Icons.Filled.Notes, stringResource(R.string.spend_note), tx.note)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AssistChip(
                    onClick = {},
                    label = { Text(sourceText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = {
                        Icon(
                            if (tx.source == TxSource.MANUAL) Icons.Filled.Edit else Icons.Filled.Notes,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
                val sub = linked
                if (sub != null) {
                    AssistChip(
                        onClick = {},
                        label = { Text(sub.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = {
                            Icon(Icons.Filled.Subscriptions, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                    )
                }
            }
            if (!income && !tx.needsAmount) {
                val splitFlow = remember(tx.id) { vm.observeSplit(tx.id) }
                val split by splitFlow.collectAsStateWithLifecycle(initialValue = null)
                FilledTonalButton(onClick = onSplit, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        split?.let {
                            stringResource(
                                R.string.debt_split_done,
                                MoneyFormatter.format(MinorUnits.toAmount(it.myShareMinor, it.currency), it.currency),
                            )
                        } ?: stringResource(R.string.debt_split_action),
                    )
                }
            }
            if (tx.source == TxSource.NOTIFICATION) {
                OutlinedButton(onClick = onNotOperation, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.spend_not_operation))
                }
            }
        }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

// ---------------------------------------------------------------- Form

private data class FormResult(
    val type: TxType,
    val amount: Double,
    val currency: String,
    val merchant: String,
    val category: SpendCategory,
    val timestamp: Long,
    val note: String,
    val remember: Boolean = false,
)

private fun amountToText(amount: Double): String =
    BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionForm(
    initial: Transaction?,
    initialType: TxType,
    baseCurrency: String,
    saving: Boolean,
    onClose: () -> Unit,
    onSubmit: (FormResult) -> Unit,
    focusAmount: Boolean = false,
    /** Merchant name when "remember this amount" can be offered (an amount-less purchase); null hides the switch. */
    rememberFor: String? = null,
) {
    val zone = remember { ZoneId.systemDefault() }
    val initialDateTime = remember(initial) {
        val z = Instant.ofEpochMilli(initial?.timestamp ?: System.currentTimeMillis()).atZone(zone)
        z.toLocalDate() to z.toLocalTime()
    }
    var type by rememberSaveable { mutableStateOf(initialType) }
    var amountText by rememberSaveable {
        mutableStateOf(initial?.takeIf { !it.needsAmount }?.let { amountToText(it.amount) } ?: "")
    }
    val amountFocus = remember { FocusRequester() }
    LaunchedEffect(focusAmount) { if (focusAmount) amountFocus.requestFocus() }
    var currency by rememberSaveable { mutableStateOf(initial?.currency ?: baseCurrency) }
    var merchant by rememberSaveable { mutableStateOf(initial?.merchant ?: "") }
    var category by rememberSaveable {
        mutableStateOf(
            initial?.category ?: if (initialType == TxType.INCOME) SpendCategory.INCOME_OTHER else SpendCategory.OTHER,
        )
    }
    var epochDay by rememberSaveable { mutableLongStateOf(initialDateTime.first.toEpochDay()) }
    var minuteOfDay by rememberSaveable {
        mutableIntStateOf(initialDateTime.second.hour * 60 + initialDateTime.second.minute)
    }
    var note by rememberSaveable { mutableStateOf(initial?.note ?: "") }
    var showAmountError by rememberSaveable { mutableStateOf(false) }
    var rememberAmount by rememberSaveable { mutableStateOf(false) }
    var showCurrency by rememberSaveable { mutableStateOf(false) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }

    val date = LocalDate.ofEpochDay(epochDay)
    val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    val parsedAmount = amountText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 && it.isFinite() }
    val cats = if (type == TxType.INCOME) incomeCategories else expenseCategories
    val errorText = stringResource(R.string.spend_invalid_amount)

    val submit: () -> Unit = {
        if (parsedAmount == null) {
            showAmountError = true
        } else {
            val ts = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
            onSubmit(FormResult(type, parsedAmount, currency, merchant.trim(), category, ts, note.trim(), rememberAmount && rememberFor != null && type == TxType.EXPENSE))
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when {
                                focusAmount -> R.string.spend_fill_amount_title
                                initial != null -> R.string.spend_edit_title
                                type == TxType.INCOME -> R.string.spend_new_income
                                else -> R.string.spend_new_expense
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.spend_cancel))
                    }
                },
                actions = {
                    TextButton(onClick = { submit() }, enabled = !saving) { Text(stringResource(R.string.spend_save)) }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { submit() },
                    enabled = !saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(52.dp),
                ) {
                    Text(stringResource(R.string.spend_save), style = MaterialTheme.typography.titleMedium)
                }
            }
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val types = remember { listOf(TxType.EXPENSE, TxType.INCOME) }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                types.forEachIndexed { index, t ->
                    SegmentedButton(
                        selected = type == t,
                        onClick = {
                            if (type != t) {
                                type = t
                                category = if (t == TxType.INCOME) SpendCategory.INCOME_OTHER else SpendCategory.OTHER
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = types.size),
                    ) {
                        Text(stringResource(if (t == TxType.EXPENSE) R.string.spend_add_expense else R.string.spend_add_income))
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { v ->
                    if (v.length <= 14 && v.all { it.isDigit() || it == '.' || it == ',' }) {
                        amountText = v
                        showAmountError = false
                    }
                },
                label = { Text(stringResource(R.string.spend_amount)) },
                singleLine = true,
                isError = showAmountError,
                supportingText = if (showAmountError) {
                    { Text(errorText) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.headlineSmall,
                trailingIcon = {
                    val info = remember(currency) { Currencies.info(currency) }
                    TextButton(onClick = { showCurrency = true }) {
                        Text("${info.flag} ${info.code}", maxLines = 1)
                        Icon(Icons.Filled.ExpandMore, contentDescription = stringResource(R.string.spend_currency))
                    }
                },
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
            )

            if (rememberFor != null && type == TxType.EXPENSE) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.spend_remember_for, rememberFor),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(stringResource(R.string.spend_remember_hint), style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = rememberAmount, onCheckedChange = { rememberAmount = it })
                    }
                }
            }

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it.take(80) },
                label = {
                    Text(stringResource(if (type == TxType.INCOME) R.string.spend_merchant_income else R.string.spend_merchant))
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                stringResource(R.string.spend_category),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            CategoryGrid(categories = cats, selected = category, onSelect = { category = it })

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { showDate = true },
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(formatDate(date), maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showTime = true },
                    modifier = Modifier.weight(0.7f).height(56.dp),
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    val timeText = remember(minuteOfDay) {
                        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(time)
                    }
                    Text(timeText, maxLines = 1)
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(200) },
                label = { Text(stringResource(R.string.spend_note)) },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showCurrency) {
        CurrencyPickerSheet(
            selected = currency,
            onSelect = { currency = it },
            onDismiss = { showCurrency = false },
        )
    }
    if (showDate) {
        AppDatePickerDialog(
            initial = date,
            onDismiss = { showDate = false },
            onPick = { epochDay = it.toEpochDay() },
        )
    }
    if (showTime) {
        val state = rememberTimePickerState(
            initialHour = minuteOfDay / 60,
            initialMinute = minuteOfDay % 60,
            is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current),
        )
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    minuteOfDay = state.hour * 60 + state.minute
                    showTime = false
                }) { Text(stringResource(R.string.spend_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.spend_cancel)) }
            },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state = state) } },
        )
    }
}

/** 4-column grid of category tiles; the selected tile gets the category color. */
@Composable
private fun CategoryGrid(categories: List<SpendCategory>, selected: SpendCategory, onSelect: (SpendCategory) -> Unit) {
    val rows = remember(categories) { categories.chunked(4) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { cat ->
                    CategoryTile(cat, cat == selected, { onSelect(cat) }, Modifier.weight(1f))
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CategoryTile(category: SpendCategory, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = category.color()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val bg by animateColorAsState(
        if (selected) c.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerLow,
        tween(200),
        label = "tileBg",
    )
    val tint = remember(c, onSurface) { lerp(c, onSurface, 0.35f) }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = bg,
        border = if (selected) BorderStroke(2.dp, c) else null,
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(category.icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                category.label(),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
