package app.subtrack.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.R
import app.subtrack.detection.AmountInput
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.model.AmountRule
import app.subtrack.ui.components.appViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal

class RulesViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.amountRuleRepository

    val amountRules: StateFlow<List<AmountRule>?> = repo.observeAmountRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val ignoreRules: StateFlow<List<AmountRule>?> = repo.observeIgnoreRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(id: Long) { viewModelScope.launch { repo.delete(id) } }
    fun updateAmount(id: Long, amount: Double) { viewModelScope.launch { repo.updateAmount(id, amount) } }
}

private fun appLabel(context: android.content.Context, pkg: String): String {
    if (pkg.isBlank()) return ""
    return try {
        val pm = context.packageManager
        pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
    } catch (_: Exception) {
        pkg
    }
}

/** Settings -> Spending -> "Remembered amounts": list, edit amount, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmountRulesScreen(onBack: () -> Unit) {
    val vm = appViewModel<RulesViewModel>(key = "rules") { RulesViewModel(it) }
    val rules by vm.amountRules.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editing by remember { mutableStateOf<AmountRule?>(null) }
    var deleting by remember { mutableStateOf<AmountRule?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.rules_amounts_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.spend_back))
                    }
                },
            )
        },
    ) { pad ->
        val list = rules
        if (list != null && list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.rules_amounts_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.Top) {
                items(list.orEmpty(), key = { it.id }) { rule ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(rule.label) },
                        supportingContent = {
                            val app = appLabel(context, rule.sourcePackage)
                            val uses = pluralStringResource(R.plurals.rules_uses, rule.useCount, rule.useCount)
                            Text(if (app.isBlank()) uses else "$app · $uses")
                        },
                        trailingContent = {
                            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    MoneyFormatter.format(rule.amount ?: 0.0, rule.currency ?: "KZT"),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                IconButton(onClick = { editing = rule }) {
                                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.spend_edit))
                                }
                                IconButton(onClick = { deleting = rule }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.spend_delete))
                                }
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    editing?.let { rule ->
        var text by remember(rule.id) {
            mutableStateOf(BigDecimal.valueOf(rule.amount ?: 0.0).stripTrailingZeros().toPlainString())
        }
        val parsed = AmountInput.parse(text)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(rule.label) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> if (v.length <= 14 && v.all { it.isDigit() || it == '.' || it == ',' }) text = v },
                    label = { Text(stringResource(R.string.spend_amount) + ", " + (rule.currency ?: "")) },
                    singleLine = true,
                    isError = parsed == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = parsed != null,
                    onClick = {
                        parsed?.let { vm.updateAmount(rule.id, it) }
                        editing = null
                    },
                ) { Text(stringResource(R.string.spend_save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.spend_cancel)) } },
        )
    }
    deleting?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.rules_delete_title)) },
            text = { Text(stringResource(R.string.rules_delete_amount_message, rule.label)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(rule.id)
                    deleting = null
                }) { Text(stringResource(R.string.spend_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.spend_cancel)) } },
        )
    }
}

/** Settings -> Spending -> "Ignored notifications": label, app, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IgnoredRulesScreen(onBack: () -> Unit) {
    val vm = appViewModel<RulesViewModel>(key = "rules") { RulesViewModel(it) }
    val rules by vm.ignoreRules.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.rules_ignored_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.spend_back))
                    }
                },
            )
        },
    ) { pad ->
        val list = rules
        if (list != null && list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.rules_ignored_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(pad)) {
                items(list.orEmpty(), key = { it.id }) { rule ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(rule.label.ifBlank { stringResource(R.string.rules_ignored_unnamed) }) },
                        supportingContent = { Text(appLabel(context, rule.sourcePackage)) },
                        trailingContent = {
                            IconButton(onClick = { vm.delete(rule.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.spend_delete))
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
