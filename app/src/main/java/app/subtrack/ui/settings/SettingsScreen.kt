package app.subtrack.ui.settings

import app.subtrack.ui.navigation.LocalDockPadding
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.detection.DetectionController
import app.subtrack.domain.Currencies
import app.subtrack.domain.model.ThemeMode
import app.subtrack.ui.components.CurrencyPickerSheet
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.edit.reminderLabel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenDetected: () -> Unit,
    onOpenAmountRules: () -> Unit = {},
    onOpenIgnoredRules: () -> Unit = {},
    onOpenSources: () -> Unit = {},
) {
    val vm = appViewModel { SettingsViewModel(it) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val pending by vm.pendingCount.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var showCurrency by rememberSaveable { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var accessGranted by remember { mutableStateOf(DetectionController.isNotificationAccessGranted(context)) }
    var postGranted by remember { mutableStateOf(isPostNotificationsGranted(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessGranted = DetectionController.isNotificationAccessGranted(context)
        postGranted = isPostNotificationsGranted(context)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        postGranted = isPostNotificationsGranted(context)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val s = settings
        if (s == null) return@Scaffold
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalDockPadding.current + 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // ---- Currency
            SettingsSection(stringResource(R.string.settings_section_currency)) {
                val info = remember(s.baseCurrency) { Currencies.info(s.baseCurrency) }
                SettingsItem(
                    icon = Icons.Filled.Payments,
                    title = stringResource(R.string.settings_base_currency),
                    subtitle = "${info.flag} ${info.code} · ${info.name}",
                    onClick = { showCurrency = true },
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                )
                val updatedAt = rates?.updatedAt ?: 0L
                SettingsItem(
                    icon = Icons.Filled.Sync,
                    title = stringResource(R.string.settings_rates),
                    subtitle = if (updatedAt == 0L) stringResource(R.string.settings_rates_bundled)
                    else stringResource(
                        R.string.settings_rates_updated,
                        DateUtils.formatDateTime(
                            context, updatedAt,
                            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                        ),
                    ),
                    trailing = {
                        if (vm.refreshing) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        } else {
                            TextButton(onClick = {
                                val ok = context.getString(R.string.settings_rates_ok)
                                val fail = context.getString(R.string.settings_rates_failed)
                                vm.refreshRates { success ->
                                    scope.launch { snackbar.showSnackbar(if (success) ok else fail) }
                                }
                            }) { Text(stringResource(R.string.settings_rates_update)) }
                        }
                    },
                )
            }

            // ---- Appearance
            SettingsSection(stringResource(R.string.settings_section_appearance)) {
                ListItem(
                    colors = transparentItemColors(),
                    leadingContent = { Icon(Icons.Filled.DarkMode, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.settings_theme)) },
                    supportingContent = {
                        val modes = ThemeMode.entries
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            modes.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = s.themeMode == mode,
                                    onClick = { vm.setThemeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                                    label = {
                                        Text(
                                            stringResource(
                                                when (mode) {
                                                    ThemeMode.SYSTEM -> R.string.settings_theme_system
                                                    ThemeMode.LIGHT -> R.string.settings_theme_light
                                                    ThemeMode.DARK -> R.string.settings_theme_dark
                                                },
                                            ),
                                            maxLines = 1,
                                        )
                                    },
                                )
                            }
                        }
                    },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingsItem(
                        icon = Icons.Filled.Palette,
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = stringResource(R.string.settings_dynamic_color_hint),
                        onClick = { vm.setDynamicColor(!s.dynamicColor) },
                        trailing = { Switch(checked = s.dynamicColor, onCheckedChange = vm::setDynamicColor) },
                    )
                }
            }

            // ---- Reminders
            SettingsSection(stringResource(R.string.settings_section_reminders)) {
                SettingsItem(
                    icon = Icons.Filled.NotificationsActive,
                    title = stringResource(R.string.settings_reminders),
                    subtitle = stringResource(R.string.settings_reminders_hint),
                    onClick = { vm.setRemindersEnabled(!s.remindersEnabled) },
                    trailing = { Switch(checked = s.remindersEnabled, onCheckedChange = vm::setRemindersEnabled) },
                )
                ListItem(
                    colors = transparentItemColors(),
                    leadingContent = { Icon(Icons.Filled.Schedule, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.settings_default_reminder)) },
                    supportingContent = {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(0, 1, 2, 3, 7).forEach { d ->
                                FilterChip(
                                    selected = s.defaultReminderDays == d,
                                    onClick = { vm.setDefaultReminderDays(d) },
                                    enabled = s.remindersEnabled,
                                    label = { Text(reminderLabel(d)) },
                                )
                            }
                        }
                    },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !postGranted) {
                    SettingsItem(
                        icon = Icons.Filled.Notifications,
                        title = stringResource(R.string.settings_post_permission),
                        subtitle = stringResource(R.string.settings_post_permission_hint),
                        trailing = {
                            FilledTonalButton(onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }) { Text(stringResource(R.string.settings_allow)) }
                        },
                    )
                }
            }

            // ---- Spending
            SettingsSection(stringResource(R.string.spend_settings_section)) {
                Text(
                    stringResource(R.string.spend_settings_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                SettingsItem(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = stringResource(R.string.spend_settings_auto),
                    subtitle = stringResource(R.string.spend_settings_auto_hint),
                    onClick = { vm.setSpendingTracking(!s.spendingTrackingEnabled) },
                    trailing = { Switch(checked = s.spendingTrackingEnabled, onCheckedChange = vm::setSpendingTracking) },
                )
                SettingsItem(
                    icon = Icons.Filled.AccountBalance,
                    title = stringResource(R.string.source_title),
                    subtitle = stringResource(R.string.source_settings_hint),
                    onClick = onOpenSources,
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                )
                SettingsItem(
                    icon = Icons.Filled.ArrowUpward,
                    title = stringResource(R.string.spend_settings_expenses),
                    subtitle = stringResource(R.string.spend_settings_expenses_hint),
                    onClick = { vm.setTrackExpenses(!s.trackExpenses) },
                    trailing = { Switch(checked = s.trackExpenses, onCheckedChange = vm::setTrackExpenses) },
                )
                SettingsItem(
                    icon = Icons.Filled.ArrowDownward,
                    title = stringResource(R.string.spend_settings_income),
                    subtitle = stringResource(R.string.spend_settings_income_hint),
                    onClick = { vm.setTrackIncome(!s.trackIncome) },
                    trailing = { Switch(checked = s.trackIncome, onCheckedChange = vm::setTrackIncome) },
                )
                SettingsItem(
                    icon = Icons.Filled.Payments,
                    title = stringResource(R.string.rules_amounts_title),
                    subtitle = stringResource(R.string.rules_amounts_hint),
                    onClick = onOpenAmountRules,
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                )
                SettingsItem(
                    icon = Icons.Filled.Block,
                    title = stringResource(R.string.rules_ignored_title),
                    subtitle = stringResource(R.string.rules_ignored_hint),
                    onClick = onOpenIgnoredRules,
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                )
                SettingsItem(
                    icon = Icons.Filled.NotificationsActive,
                    title = stringResource(R.string.spend_settings_access),
                    subtitle = stringResource(
                        if (accessGranted) R.string.spend_settings_access_granted else R.string.spend_settings_access_missing,
                    ),
                    onClick = { DetectionController.openNotificationAccessSettings(context) },
                    trailing = {
                        if (accessGranted) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    },
                )
            }

            // ---- Auto-detection
            SettingsSection(stringResource(R.string.settings_section_detection)) {
                Text(
                    stringResource(R.string.settings_detection_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                val notifOn = s.notificationDetectionEnabled && accessGranted
                SettingsItem(
                    icon = Icons.Filled.AutoAwesome,
                    title = stringResource(R.string.settings_read_notifications),
                    subtitle = stringResource(
                        when {
                            accessGranted && s.notificationDetectionEnabled -> R.string.settings_access_granted
                            accessGranted -> R.string.settings_access_paused
                            else -> R.string.settings_access_missing
                        },
                    ),
                    onClick = {
                        val target = !notifOn
                        vm.setNotificationDetection(target)
                        if (target && !accessGranted) DetectionController.openNotificationAccessSettings(context)
                    },
                    trailing = {
                        Switch(
                            checked = notifOn,
                            onCheckedChange = { target ->
                                vm.setNotificationDetection(target)
                                if (target && !accessGranted) DetectionController.openNotificationAccessSettings(context)
                            },
                        )
                    },
                )
                SettingsItem(
                    icon = Icons.Filled.Apps,
                    title = stringResource(R.string.settings_scan_apps),
                    subtitle = stringResource(R.string.settings_scan_apps_hint),
                    trailing = {
                        if (scanning) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        } else {
                            FilledTonalButton(onClick = {
                                scanning = true
                                scope.launch {
                                    val n = try {
                                        DetectionController.scanInstalledApps(context)
                                    } catch (e: Exception) {
                                        -1
                                    }
                                    scanning = false
                                    val msg = when {
                                        n < 0 -> context.getString(R.string.settings_scan_failed)
                                        n == 0 -> context.getString(R.string.settings_scan_none)
                                        else -> context.resources.getQuantityString(R.plurals.settings_scan_found, n, n)
                                    }
                                    snackbar.showSnackbar(msg)
                                }
                            }) { Text(stringResource(R.string.settings_scan)) }
                        }
                    },
                )
                SettingsItem(
                    icon = Icons.Filled.Share,
                    title = stringResource(R.string.settings_share_receipt),
                    subtitle = stringResource(R.string.settings_share_receipt_hint),
                )
                SettingsItem(
                    icon = Icons.Filled.Inbox,
                    title = stringResource(R.string.settings_detected),
                    subtitle = stringResource(R.string.settings_detected_hint),
                    onClick = onOpenDetected,
                    trailing = {
                        if (pending > 0) {
                            Badge { Text(pending.toString()) }
                        } else {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    },
                )
            }

            // ---- About
            SettingsSection(stringResource(R.string.settings_section_about)) {
                val version = remember {
                    try {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
                    } catch (e: Exception) {
                        ""
                    }
                }
                SettingsItem(
                    icon = Icons.Filled.Info,
                    title = stringResource(R.string.settings_version),
                    subtitle = version.ifBlank { "—" },
                )
                SettingsItem(
                    icon = Icons.Filled.Lock,
                    title = stringResource(R.string.settings_privacy),
                    subtitle = stringResource(R.string.settings_privacy_hint),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showCurrency) {
        settings?.let { s ->
            CurrencyPickerSheet(
                selected = s.baseCurrency,
                onSelect = vm::setBaseCurrency,
                onDismiss = { showCurrency = false },
            )
        }
    }
}

private fun isPostNotificationsGranted(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

@Composable
private fun transparentItemColors() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 4.dp)) { content() }
        }
    }
}

@Composable
private fun SettingsItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        colors = transparentItemColors(),
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { t -> { Text(t) } },
        trailingContent = trailing,
    )
}
