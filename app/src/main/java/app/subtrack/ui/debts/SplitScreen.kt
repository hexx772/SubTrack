package app.subtrack.ui.debts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.subtrack.R
import app.subtrack.domain.MinorUnits
import app.subtrack.domain.MoneyFormatter
import app.subtrack.ui.browse.SectionCard
import app.subtrack.ui.browse.SectionTitle
import app.subtrack.ui.components.CurrencyPickerSheet
import app.subtrack.ui.components.appViewModel

/** Split an expense: from a bank operation ([transactionId]), an existing split ([splitId]) or from scratch. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SplitScreen(transactionId: Long, splitId: Long, onBack: () -> Unit) {
    val vm = appViewModel<SplitViewModel>(key = "split_${transactionId}_$splitId") {
        SplitViewModel(it, transactionId, splitId)
    }
    val form = vm.form
    val defaultTitle = stringResource(R.string.debt_default_title)
    var newName by rememberSaveable { mutableStateOf("") }
    var pickCurrency by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (vm.editing) R.string.debt_split_title_edit else R.string.debt_split_title_new))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.debt_back))
                    }
                },
                actions = {
                    TextButton(
                        onClick = { vm.save(defaultTitle, onBack) },
                        enabled = form?.myShare() != null,
                    ) { Text(stringResource(R.string.debt_save)) }
                },
            )
        },
    ) { pad ->
        if (form == null) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                if (vm.missing) Text(stringResource(R.string.debt_not_found))
            }
            return@Scaffold
        }
        val shares = form.shares()
        val mine = form.myShare()
        fun money(minor: Long) = MoneyFormatter.format(MinorUnits.toAmount(minor, form.currency), form.currency)

        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = form.title,
                onValueChange = { vm.update { copy(title = it.take(60)) } },
                label = { Text(stringResource(R.string.debt_field_title)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = form.amount,
                    onValueChange = { vm.update { copy(amount = it.take(14)) } },
                    label = { Text(stringResource(R.string.debt_field_total)) },
                    enabled = !vm.fromTransaction,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { pickCurrency = true }, enabled = !vm.fromTransaction) { Text(form.currency) }
            }

            SectionTitle(stringResource(R.string.debt_with))
            if (vm.knownNames.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.knownNames.forEach { name ->
                        val selected = name in form.selected
                        FilterChip(
                            selected = selected,
                            onClick = { vm.toggle(name) },
                            label = { Text(name) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Filled.Check, contentDescription = null) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
            val add = {
                vm.addName(newName)
                newName = ""
            }
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it.take(40) },
                label = { Text(stringResource(R.string.debt_add_name)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                trailingIcon = {
                    IconButton(onClick = add, enabled = newName.isNotBlank()) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.debt_add))
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (form.selected.isNotEmpty()) {
                if (!vm.fromTransaction) {
                    SectionTitle(stringResource(R.string.debt_who_paid))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = form.payer == null,
                            onClick = { vm.update { copy(payer = null) } },
                            label = { Text(stringResource(R.string.debt_me)) },
                        )
                        form.selected.forEach { name ->
                            FilterChip(
                                selected = form.payer == name,
                                onClick = { vm.update { copy(payer = name) } },
                                label = { Text(name) },
                            )
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false to R.string.debt_mode_equal, true to R.string.debt_mode_custom)
                        .forEachIndexed { index, (custom, label) ->
                            SegmentedButton(
                                selected = form.custom == custom,
                                onClick = { vm.update { copy(custom = custom) } },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                            ) { Text(stringResource(label)) }
                        }
                }

                SectionCard {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(stringResource(R.string.debt_my_share), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text(mine?.let { money(it) } ?: "—", fontWeight = FontWeight.SemiBold)
                    }
                    form.selected.forEach { name ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (form.custom) {
                                OutlinedTextField(
                                    value = form.customAmounts[name].orEmpty(),
                                    onValueChange = {
                                        vm.update { copy(customAmounts = customAmounts + (name to it.take(14))) }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.width(140.dp),
                                )
                            } else {
                                Text(money(shares[name] ?: 0L))
                            }
                        }
                    }
                    if (form.custom && form.totalMinor > 0 && shares.values.sum() > form.totalMinor) {
                        Text(
                            stringResource(R.string.debt_too_much),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Button(
                onClick = { vm.save(defaultTitle, onBack) },
                enabled = mine != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.debt_save)) }
        }
    }
    if (pickCurrency) {
        CurrencyPickerSheet(
            selected = form?.currency.orEmpty(),
            onSelect = { code ->
                vm.update { copy(currency = code) }
                pickCurrency = false
            },
            onDismiss = { pickCurrency = false },
        )
    }
}
