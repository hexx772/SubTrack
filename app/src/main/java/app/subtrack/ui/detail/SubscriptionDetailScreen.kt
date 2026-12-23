package app.subtrack.ui.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.domain.BillingCalculator
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.ui.browse.DaysChip
import app.subtrack.ui.browse.Pill
import app.subtrack.ui.browse.SectionCard
import app.subtrack.ui.browse.SectionTitle
import app.subtrack.ui.browse.openUriSafely
import app.subtrack.ui.browse.pluralText
import app.subtrack.ui.browse.statusLabel
import app.subtrack.ui.components.ServiceAvatar
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.components.cycleLabel
import app.subtrack.ui.components.daysLeftLabel
import app.subtrack.ui.components.formatDate
import app.subtrack.ui.components.icon
import app.subtrack.ui.components.label
import java.time.LocalDate

@Composable
fun SubscriptionDetailScreen(id: Long, onBack: () -> Unit, onEdit: (Long) -> Unit) {
    val vm = appViewModel<DetailViewModel>(key = "detail_$id") { DetailViewModel(it, id) }
    val state by vm.state.collectAsStateWithLifecycle()

    // Guard against popping twice (explicit delete + the subscription vanishing from the flow).
    val currentOnBack by rememberUpdatedState(onBack)
    var left by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        if (!left) {
            left = true
            currentOnBack()
        }
    }
    LaunchedEffect(state) {
        if (state is DetailUiState.NotFound) leave()
    }

    DetailContent(
        state = state,
        onBack = leave,
        onEdit = { onEdit(id) },
        onSetStatus = vm::setStatus,
        onDelete = {
            vm.delete()
            leave()
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailContent(
    state: DetailUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onSetStatus: (SubscriptionStatus) -> Unit,
    onDelete: () -> Unit,
) {
    val data = (state as? DetailUiState.Ready)?.data
    val scroll = rememberScrollState()
    val collapsed by remember { derivedStateOf { scroll.value > 260 } }
    val surface = MaterialTheme.colorScheme.surface
    val tint = if (data != null) Color(data.sub.color).copy(alpha = 0.22f).compositeOver(surface) else surface
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    AnimatedVisibility(visible = collapsed && data != null) {
                        Text(data?.sub?.name.orEmpty(), maxLines = 1)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.detail_back))
                    }
                },
                actions = {
                    if (data != null) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.detail_edit))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = tint, scrolledContainerColor = tint),
            )
        },
    ) { padding ->
        if (data == null) {
            Box(Modifier.fillMaxSize().padding(padding))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(scroll),
            ) {
                Header(data, tint)
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (data.sub.status == SubscriptionStatus.ACTIVE) NextPaymentCard(data)
                    CostRow(data)
                    DetailsCard(data)
                    LinksSection(data)
                    if (data.upcoming.isNotEmpty()) TimelineCard(data)
                    ActionsSection(
                        data = data,
                        onEdit = onEdit,
                        onSetStatus = onSetStatus,
                        onDelete = { confirmDelete = true },
                    )
                }
            }
        }
    }

    if (confirmDelete && data != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.detail_delete_title)) },
            text = { Text(stringResource(R.string.detail_delete_message, data.sub.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.detail_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.detail_cancel)) }
            },
        )
    }
}

@Composable
private fun Header(data: DetailData, tint: Color) {
    val sub = data.sub
    val s = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(tint)
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ServiceAvatar(name = sub.name, color = sub.color, size = 88.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            sub.name,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(
                text = sub.category.label(),
                container = s.surface.copy(alpha = 0.7f),
                content = s.onSurface,
                icon = sub.category.icon,
            )
            if (sub.status != SubscriptionStatus.ACTIVE) {
                Pill(
                    text = sub.status.statusLabel(),
                    container = if (sub.status == SubscriptionStatus.PAUSED) s.secondaryContainer else s.errorContainer,
                    content = if (sub.status == SubscriptionStatus.PAUSED) s.onSecondaryContainer else s.onErrorContainer,
                )
            }
            if (sub.isTrial) {
                Pill(
                    text = stringResource(R.string.detail_trial),
                    container = s.tertiaryContainer,
                    content = s.onTertiaryContainer,
                    icon = Icons.Filled.Timer,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            MoneyFormatter.format(sub.price, sub.currency),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            cycleLabel(sub.cycle),
            style = MaterialTheme.typography.titleMedium,
            color = s.onSurfaceVariant,
        )
        val inBase = data.priceInBase
        if (inBase != null && sub.currency != data.baseCurrency) {
            Spacer(Modifier.height(4.dp))
            Text(
                "≈ " + MoneyFormatter.format(inBase, data.baseCurrency),
                style = MaterialTheme.typography.titleSmall,
                color = s.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NextPaymentCard(data: DetailData) {
    val s = MaterialTheme.colorScheme
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = s.primaryContainer, contentColor = s.onPrimaryContainer) {
                Icon(Icons.Filled.Event, contentDescription = null, modifier = Modifier.padding(12.dp).size(24.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.detail_next_payment),
                    style = MaterialTheme.typography.labelLarge,
                    color = s.onSurfaceVariant,
                )
                Text(
                    formatDate(data.nextPayment),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            DaysChip(days = data.daysLeft)
        }
    }
}

@Composable
private fun CostRow(data: DetailData) {
    val sub = data.sub
    val monthlyOrig = BillingCalculator.monthlyCost(sub.price, sub.cycle)
    val yearlyOrig = BillingCalculator.yearlyCost(sub.price, sub.cycle)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
        CostCard(
            label = stringResource(R.string.detail_per_month),
            value = data.monthlyInBase?.let { MoneyFormatter.formatCompact(it, data.baseCurrency) }
                ?: MoneyFormatter.formatCompact(monthlyOrig, sub.currency),
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        CostCard(
            label = stringResource(R.string.detail_per_year),
            value = data.yearlyInBase?.let { MoneyFormatter.formatCompact(it, data.baseCurrency) }
                ?: MoneyFormatter.formatCompact(yearlyOrig, sub.currency),
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun CostCard(label: String, value: String, modifier: Modifier = Modifier) {
    SectionCard(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun DetailsCard(data: DetailData) {
    val sub = data.sub
    SectionCard {
        SectionTitle(stringResource(R.string.detail_info))
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            InfoRow(stringResource(R.string.detail_started), formatDate(sub.startDate))
            val trialEnd = sub.trialEndDate
            if (sub.isTrial && trialEnd != null) {
                InfoRow(stringResource(R.string.detail_trial_ends), formatDate(trialEnd))
            }
            val spentText = if (data.paymentsCount == 0) {
                stringResource(R.string.detail_no_payments_yet)
            } else {
                val amount = data.spentInBase?.let { MoneyFormatter.formatCompact(it, data.baseCurrency) }
                    ?: MoneyFormatter.formatCompact(data.spentOriginal, sub.currency)
                amount + " · " + pluralText(R.plurals.detail_payments_count, data.paymentsCount)
            }
            InfoRow(stringResource(R.string.detail_total_spent), spentText)
            if (sub.paymentMethod.isNotBlank()) {
                InfoRow(stringResource(R.string.detail_payment_method), sub.paymentMethod)
            }
            if (sub.notes.isNotBlank()) {
                InfoRow(stringResource(R.string.detail_notes), sub.notes)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LinksSection(data: DetailData) {
    val uriHandler = LocalUriHandler.current
    val url = data.sub.url
    val manage = data.manageUrl
    if (url.isBlank() && manage.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (manage.isNotBlank()) {
            FilledTonalButton(
                onClick = { openUriSafely(uriHandler, manage) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.detail_manage))
            }
        }
        if (url.isNotBlank() && url != manage) {
            OutlinedButton(
                onClick = { openUriSafely(uriHandler, url) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.detail_open_website))
            }
        }
    }
}

@Composable
private fun TimelineCard(data: DetailData) {
    val sub = data.sub
    val today = remember { LocalDate.now() }
    SectionCard {
        SectionTitle(stringResource(R.string.detail_upcoming))
        Spacer(Modifier.height(8.dp))
        data.upcoming.forEachIndexed { index, date ->
            TimelineRow(
                date = date,
                days = BillingCalculator.daysUntil(date, today),
                amount = MoneyFormatter.format(sub.price, sub.currency),
                first = index == 0,
                last = index == data.upcoming.lastIndex,
            )
        }
    }
}

@Composable
private fun TimelineRow(date: LocalDate, days: Long, amount: String, first: Boolean, last: Boolean) {
    val s = MaterialTheme.colorScheme
    val lineColor = s.outlineVariant
    val dotColor = if (first) s.primary else s.outline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(24.dp)
                .fillMaxHeight()
                .drawBehind {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val stroke = 2.dp.toPx()
                    if (!first) drawLine(lineColor, Offset(cx, 0f), Offset(cx, cy), strokeWidth = stroke)
                    if (!last) drawLine(lineColor, Offset(cx, cy), Offset(cx, size.height), strokeWidth = stroke)
                    drawCircle(dotColor, radius = 5.dp.toPx(), center = Offset(cx, cy))
                },
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(formatDate(date), style = MaterialTheme.typography.bodyLarge)
            Text(
                daysLeftLabel(days),
                style = MaterialTheme.typography.bodySmall,
                color = s.onSurfaceVariant,
            )
        }
        Text(amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ActionsSection(
    data: DetailData,
    onEdit: () -> Unit,
    onSetStatus: (SubscriptionStatus) -> Unit,
    onDelete: () -> Unit,
) {
    val status = data.sub.status
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.detail_edit))
            }
            when (status) {
                SubscriptionStatus.ACTIVE -> OutlinedButton(
                    onClick = { onSetStatus(SubscriptionStatus.PAUSED) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.detail_pause))
                }
                SubscriptionStatus.PAUSED -> OutlinedButton(
                    onClick = { onSetStatus(SubscriptionStatus.ACTIVE) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.detail_resume))
                }
                SubscriptionStatus.CANCELLED -> OutlinedButton(
                    onClick = { onSetStatus(SubscriptionStatus.ACTIVE) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.detail_reactivate))
                }
            }
        }
        if (status != SubscriptionStatus.CANCELLED) {
            OutlinedButton(
                onClick = { onSetStatus(SubscriptionStatus.CANCELLED) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.detail_mark_cancelled))
            }
        }
        TextButton(
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.detail_delete))
        }
    }
}
