package app.subtrack.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.domain.BillingCalculator
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.Currencies
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.PeriodUnit
import app.subtrack.ui.components.CurrencyPickerSheet
import app.subtrack.ui.components.ServiceAvatar
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.components.cycleLabel
import app.subtrack.ui.components.formatDate
import app.subtrack.ui.components.icon
import app.subtrack.ui.components.label

@Composable
fun EditSubscriptionScreen(
    id: Long,
    detectedId: Long,
    serviceKey: String?,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val vm = appViewModel(key = "edit-$id-$detectedId-$serviceKey") {
        EditViewModel(it, id, detectedId, serviceKey)
    }
    LaunchedEffect(vm.missing) { if (vm.missing) onBack() }

    when {
        vm.loading -> Scaffold { pad ->
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        vm.showPicker -> ServicePickerStep(onClose = onBack, onPick = vm::pickService)
        else -> EditFormScreen(vm = vm, isEdit = id > 0, onBack = onBack, onSaved = onSaved)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditFormScreen(
    vm: EditViewModel,
    isEdit: Boolean,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val context = LocalContext.current
    val form = vm.form
    val rates by vm.rates.collectAsStateWithLifecycle()
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showCurrency by rememberSaveable { mutableStateOf(false) }
    var showStartPicker by rememberSaveable { mutableStateOf(false) }
    var showTrialPicker by rememberSaveable { mutableStateOf(false) }

    val dirty = form != vm.initial
    BackHandler(enabled = dirty) { showDiscard = true }
    val requestClose = { if (dirty) showDiscard = true else onBack() }

    val price = vm.price
    val nextPayment = remember(form.startDate, form.choice, form.customCount, form.customUnit, form.isTrial, form.trialEnd) {
        BillingCalculator.nextPaymentDate(vm.buildSubscription())
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (isEdit) R.string.edit_title_edit else R.string.edit_title_new))
                },
                navigationIcon = {
                    IconButton(onClick = { requestClose() }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.edit_close))
                    }
                },
                actions = {
                    TextButton(onClick = { vm.save(onSaved) }, enabled = !vm.saving) {
                        Text(stringResource(R.string.edit_save))
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { vm.save(onSaved) },
                    enabled = !vm.saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(52.dp),
                ) {
                    Text(stringResource(R.string.edit_save), style = MaterialTheme.typography.titleMedium)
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
            PreviewCard(
                name = form.name,
                color = form.color,
                priceText = MoneyFormatter.format(price ?: 0.0, form.currency),
                cycleText = cycleLabel(form.cycle),
            )

            OutlinedTextField(
                value = form.name,
                onValueChange = { v -> vm.update { copy(name = v.take(80)) } },
                label = { Text(stringResource(R.string.edit_name)) },
                singleLine = true,
                isError = vm.nameError,
                supportingText = if (vm.nameError) {
                    { Text(stringResource(R.string.edit_error_name)) }
                } else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            // Price + currency
            val converted = remember(rates, price, form.currency, vm.baseCurrency) {
                val r = rates
                if (r != null && price != null && price > 0 && form.currency != vm.baseCurrency) {
                    CurrencyConverter(r).convert(price, form.currency, vm.baseCurrency)
                } else null
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                OutlinedTextField(
                    value = form.priceText,
                    onValueChange = vm::setPrice,
                    label = { Text(stringResource(R.string.edit_price)) },
                    singleLine = true,
                    isError = vm.priceError,
                    supportingText = when {
                        vm.priceError -> ({ Text(stringResource(R.string.edit_error_price)) })
                        form.currency != vm.baseCurrency && price != null && price > 0 -> ({
                            Text(
                                if (converted != null) {
                                    stringResource(R.string.edit_approx_in_base, MoneyFormatter.format(converted, vm.baseCurrency))
                                } else {
                                    stringResource(R.string.edit_rate_unavailable, form.currency)
                                },
                            )
                        })
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = { showCurrency = true },
                    modifier = Modifier.height(56.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) {
                    Text(Currencies.flagFor(form.currency), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(form.currency, fontWeight = FontWeight.SemiBold)
                }
            }

            // Billing cycle
            Section(stringResource(R.string.edit_section_cycle)) {
                val choices = CycleChoice.entries
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    choices.forEachIndexed { index, c ->
                        SegmentedButton(
                            selected = form.choice == c,
                            onClick = { vm.update { copy(choice = c) } },
                            shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                            icon = {},
                            label = {
                                Text(
                                    stringResource(
                                        when (c) {
                                            CycleChoice.WEEKLY -> R.string.edit_cycle_weekly
                                            CycleChoice.MONTHLY -> R.string.edit_cycle_monthly
                                            CycleChoice.YEARLY -> R.string.edit_cycle_yearly
                                            CycleChoice.CUSTOM -> R.string.edit_cycle_custom
                                        },
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
                AnimatedVisibility(form.choice == CycleChoice.CUSTOM) {
                    Row(
                        Modifier.padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.edit_every), style = MaterialTheme.typography.bodyLarge)
                        FilledTonalIconButton(
                            onClick = { vm.update { copy(customCount = (customCount - 1).coerceAtLeast(1)) } },
                            enabled = form.customCount > 1,
                        ) { Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.edit_decrease)) }
                        Text(
                            form.customCount.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.width(36.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        FilledTonalIconButton(
                            onClick = { vm.update { copy(customCount = (customCount + 1).coerceAtMost(365)) } },
                        ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.edit_increase)) }
                        DropdownField(
                            label = null,
                            valueLabel = periodUnitLabel(context, form.customUnit, form.customCount),
                            options = PeriodUnit.entries,
                            optionLabel = { periodUnitLabel(context, it, form.customCount) },
                            onSelect = { u -> vm.update { copy(customUnit = u) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Dates
            ClickableField(
                label = stringResource(R.string.edit_first_payment),
                value = formatDate(form.startDate),
                leadingIcon = Icons.Filled.CalendarMonth,
                onClick = { showStartPicker = true },
                supportingText = stringResource(R.string.edit_next_payment, formatDate(nextPayment)),
            )

            Section(stringResource(R.string.edit_section_category)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Category.entries, key = { it.name }) { c ->
                        FilterChip(
                            selected = form.category == c,
                            onClick = { vm.update { copy(category = c) } },
                            label = { Text(c.label()) },
                            leadingIcon = { Icon(c.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                    }
                }
            }

            Section(stringResource(R.string.edit_section_color)) {
                val colors = remember(vm.brandColor) { (listOfNotNull(vm.brandColor) + EditPalette).distinct() }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                    items(colors, key = { it }) { c ->
                        val selected = form.color == c
                        val swatch = Color(c)
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .then(
                                    if (selected) Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface), CircleShape)
                                    else Modifier,
                                )
                                .clickable(role = Role.RadioButton) { vm.update { copy(color = c) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = stringResource(R.string.edit_color_selected),
                                    tint = if (swatch.luminance() > 0.5f) Color.Black else Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // Trial
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.edit_trial), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.edit_trial_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = form.isTrial, onCheckedChange = vm::setTrial)
            }
            AnimatedVisibility(form.isTrial) {
                ClickableField(
                    label = stringResource(R.string.edit_trial_end),
                    value = form.trialEnd?.let { formatDate(it) }.orEmpty(),
                    leadingIcon = Icons.Filled.Event,
                    onClick = { showTrialPicker = true },
                )
            }

            // Reminder
            val reminderOptions = remember(form.remindDays) { (ReminderOptions + form.remindDays).distinct().sorted() }
            DropdownField(
                label = stringResource(R.string.edit_reminder),
                valueLabel = reminderLabel(form.remindDays),
                options = reminderOptions,
                optionLabel = { reminderLabel(it) },
                onSelect = { d -> vm.update { copy(remindDays = d) } },
                leadingIcon = Icons.Filled.Notifications,
            )

            OutlinedTextField(
                value = form.paymentMethod,
                onValueChange = { v -> vm.update { copy(paymentMethod = v.take(60)) } },
                label = { Text(stringResource(R.string.edit_payment_method)) },
                leadingIcon = { Icon(Icons.Filled.CreditCard, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.url,
                onValueChange = { v -> vm.update { copy(url = v.take(200)) } },
                label = { Text(stringResource(R.string.edit_website)) },
                leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.notes,
                onValueChange = { v -> vm.update { copy(notes = v.take(1000)) } },
                label = { Text(stringResource(R.string.edit_notes)) },
                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showCurrency) {
        CurrencyPickerSheet(
            selected = form.currency,
            onSelect = { code -> vm.update { copy(currency = code) } },
            onDismiss = { showCurrency = false },
        )
    }
    if (showStartPicker) {
        AppDatePickerDialog(
            initial = form.startDate,
            onDismiss = { showStartPicker = false },
            onPick = { d -> vm.update { copy(startDate = d) } },
        )
    }
    if (showTrialPicker) {
        AppDatePickerDialog(
            initial = form.trialEnd ?: java.time.LocalDate.now(),
            onDismiss = { showTrialPicker = false },
            onPick = { d -> vm.update { copy(trialEnd = d) } },
        )
    }
    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.edit_discard_title)) },
            text = { Text(stringResource(R.string.edit_discard_message)) },
            confirmButton = {
                TextButton(onClick = { showDiscard = false; onBack() }) {
                    Text(stringResource(R.string.edit_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.edit_keep_editing)) }
            },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun PreviewCard(name: String, color: Int, priceText: String, cycleText: String) {
    val accent = Color(color)
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    Surface(shape = MaterialTheme.shapes.extraLarge, color = surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.30f), surface)))
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ServiceAvatar(name = name, color = color, size = 64.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    name.ifBlank { stringResource(R.string.edit_preview_placeholder) },
                    style = MaterialTheme.typography.titleLarge,
                    color = if (name.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    cycleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                priceText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
