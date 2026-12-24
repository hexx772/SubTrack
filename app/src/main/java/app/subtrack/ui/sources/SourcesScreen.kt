package app.subtrack.ui.sources

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.MainActivity
import app.subtrack.R
import app.subtrack.detection.InstalledApp
import app.subtrack.detection.MissReason
import app.subtrack.detection.MissedMessage
import app.subtrack.detection.SampleMask
import app.subtrack.detection.SourceApps
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.navigation.LocalDockPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Settings -> Spending -> "Banks and sources": which apps are counted, plus the opt-in unrecognized messages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourcesScreen(onBack: () -> Unit) {
    val vm = appViewModel<SourcesViewModel> { SourcesViewModel(it) }
    val ui by vm.state.collectAsStateWithLifecycle()
    val diagnostics by vm.diagnostics.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var adding by rememberSaveable { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<String?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.source_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.spend_back))
                    }
                },
            )
        },
    ) { pad ->
        val state = ui ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(bottom = LocalDockPadding.current + 16.dp),
        ) {
            items(state.banks, key = { it.app.packageName }) { row ->
                SourceItem(row) { vm.set(context, row.app.packageName, it) }
            }
            if (state.banks.isEmpty()) {
                item(key = "none") { Hint(stringResource(R.string.source_none)) }
            }
            item(key = "add") {
                OutlinedButton(onClick = { adding = true }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.source_add), modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (state.smsAndWallets.isNotEmpty()) {
                item(key = "h_sms") { SectionHeader(stringResource(R.string.source_sms_wallets)) }
                items(state.smsAndWallets, key = { it.app.packageName }) { row ->
                    SourceItem(row) { vm.set(context, row.app.packageName, it) }
                }
            }
            item(key = "diag") {
                Column {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    ListItem(
                        modifier = Modifier.clickable { vm.setDiagnostics(!diagnostics.enabled) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(stringResource(R.string.source_diag_title)) },
                        supportingContent = { Text(stringResource(R.string.source_diag_hint)) },
                        trailingContent = { Switch(checked = diagnostics.enabled, onCheckedChange = vm::setDiagnostics) },
                    )
                    if (diagnostics.enabled && diagnostics.entries.isEmpty()) Hint(stringResource(R.string.source_diag_empty))
                }
            }
            items(diagnostics.entries, key = { "m_${it.time}_${it.packageName}_${it.text.hashCode()}" }) { message ->
                val header = SourceApps.label(context, message.packageName) + " · " + stringResource(message.reason.label())
                MissedItem(header, message) {
                    sharing = header + "\n" + message.packageName + "\n\n" + SampleMask.mask(message.text)
                }
            }
        }

        if (adding) {
            AddAppSheet(
                apps = state.others,
                onPick = {
                    vm.set(context, it.packageName, true)
                    adding = false
                },
                onDismiss = { adding = false },
            )
        }
    }

    sharing?.let { sample ->
        AlertDialog(
            onDismissRequest = { sharing = null },
            title = { Text(stringResource(R.string.source_share_title)) },
            text = { Text(sample, Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = {
                    share(context, sample)
                    sharing = null
                }) { Text(stringResource(R.string.source_share_send)) }
            },
            dismissButton = { TextButton(onClick = { sharing = null }) { Text(stringResource(R.string.spend_cancel)) } },
        )
    }
}

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    // SubTrack is itself a share target; sending the sample to ourselves makes no sense.
    val chooser = Intent.createChooser(send, null)
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
    context.startActivity(chooser)
}

private fun MissReason.label(): Int = when (this) {
    MissReason.NO_OPERATION -> R.string.source_reason_no_operation
    MissReason.NO_AMOUNT -> R.string.source_reason_no_amount
    MissReason.AD -> R.string.source_reason_ad
    MissReason.NOT_COMPLETED -> R.string.source_reason_not_completed
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun SourceItem(row: SourceRow, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.clickable { onChange(!row.on) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { AppIcon(row.app.packageName) },
        headlineContent = { Text(row.app.label) },
        trailingContent = { Switch(checked = row.on, onCheckedChange = onChange) },
    )
}

@Composable
private fun MissedItem(header: String, message: MissedMessage, onShare: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(header, style = MaterialTheme.typography.titleSmall)
        Text(
            DateUtils.formatDateTime(
                context, message.time,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(message.text, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onShare, contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text(stringResource(R.string.source_share))
        }
    }
}

@Composable
private fun AppIcon(packageName: String) {
    val context = LocalContext.current
    // Lint does not see the assignment below (false positive with `value = withContext`).
    @Suppress("ProduceStateDoesNotAssignValue")
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(120, 120).asImageBitmap() }.getOrNull()
        }
    }
    val bitmap = icon
    if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.size(40.dp))
    else Spacer(Modifier.size(40.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAppSheet(apps: List<InstalledApp>, onPick: (InstalledApp) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(40) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text(stringResource(R.string.source_search)) },
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val shown = remember(apps, query) { apps.filter { it.label.contains(query.trim(), ignoreCase = true) } }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.packageName }) { app ->
                ListItem(
                    modifier = Modifier.clickable { onPick(app) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { AppIcon(app.packageName) },
                    headlineContent = { Text(app.label) },
                )
            }
        }
    }
}
