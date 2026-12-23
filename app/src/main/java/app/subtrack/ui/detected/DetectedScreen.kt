package app.subtrack.ui.detected

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.catalog.ServiceCatalog
import app.subtrack.domain.model.DetectedCharge
import app.subtrack.domain.model.DetectionKind
import app.subtrack.ui.components.EmptyState
import app.subtrack.ui.components.ServiceAvatar
import app.subtrack.ui.components.appViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectedScreen(onBack: () -> Unit, onAccept: (detectedId: Long) -> Unit) {
    val vm = appViewModel { DetectedViewModel(it) }
    val pending by vm.pending.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.detected_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.detected_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val list = pending
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.Inbox,
                    title = stringResource(R.string.detected_empty_title),
                    message = stringResource(R.string.detected_empty_message),
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = pad.calculateTopPadding() + 8.dp,
                    bottom = pad.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "intro") {
                    Text(
                        stringResource(R.string.detected_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                items(list, key = { it.id }, contentType = { "charge" }) { charge ->
                    DetectedCard(
                        charge = charge,
                        onAdd = { onAccept(charge.id) },
                        onDismiss = {
                            vm.dismiss(charge.id)
                            val msg = context.getString(R.string.detected_dismissed)
                            val undo = context.getString(R.string.detected_undo)
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val r = snackbar.showSnackbar(msg, actionLabel = undo, duration = SnackbarDuration.Short)
                                if (r == SnackbarResult.ActionPerformed) vm.restore(charge.id)
                            }
                        },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(220, easing = LinearOutSlowInEasing),
                            fadeOutSpec = tween(150),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetectedCard(
    charge: DetectedCharge,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(charge.id) { mutableStateOf(false) }
    val service = remember(charge.serviceKey) { ServiceCatalog.byKey(charge.serviceKey) }
    val neutral = MaterialTheme.colorScheme.secondaryContainer.toArgb()
    val avatarColor = service?.color?.toInt() ?: neutral
    val appLabel = remember(charge.sourceApp) { appLabelFor(context, charge.sourceApp) }
    val timeAgo = remember(charge.detectedAt) {
        DateUtils.getRelativeTimeSpanString(
            charge.detectedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    }
    val amountText = remember(charge.amount, charge.currency) {
        charge.amount?.let { a ->
            if (!charge.currency.isNullOrBlank()) MoneyFormatter.format(a, charge.currency)
            else String.format(Locale.getDefault(), "%.2f", a)
        }
    }

    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ServiceAvatar(name = charge.merchant, color = avatarColor, size = 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        charge.merchant,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        timeAgo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (amountText != null) {
                    Text(amountText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = {},
                    label = {
                        Text(
                            stringResource(
                                when (charge.kind) {
                                    DetectionKind.NOTIFICATION -> R.string.detected_source_notification
                                    DetectionKind.INSTALLED_APP -> R.string.detected_source_app
                                    DetectionKind.SHARED_TEXT -> R.string.detected_source_shared
                                },
                            ),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            when (charge.kind) {
                                DetectionKind.NOTIFICATION -> Icons.Filled.Notifications
                                DetectionKind.INSTALLED_APP -> Icons.Filled.Apps
                                DetectionKind.SHARED_TEXT -> Icons.Filled.Share
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
                if (appLabel.isNotBlank()) {
                    Text(
                        appLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (charge.rawText.isNotBlank()) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        stringResource(if (expanded) R.string.detected_hide_text else R.string.detected_show_text),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                AnimatedVisibility(expanded) {
                    Text(
                        charge.rawText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.detected_dismiss)) }
                FilledTonalButton(onClick = onAdd, modifier = Modifier.padding(start = 8.dp)) {
                    Text(stringResource(R.string.detected_add))
                }
            }
        }
    }
}

private fun appLabelFor(context: Context, packageName: String): String {
    if (packageName.isBlank()) return ""
    return try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (e: Exception) {
        packageName
    }
}
