package app.subtrack.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.subtrack.R
import app.subtrack.appContainer
import app.subtrack.detection.DetectionController
import app.subtrack.domain.Currencies
import app.subtrack.ui.components.CurrencyPickerSheet
import kotlinx.coroutines.launch

private const val PAGE_COUNT = 3

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val settingsRepo = context.appContainer.settingsRepository
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })

    var currency by rememberSaveable { mutableStateOf(Currencies.defaultForLocale()) }
    var showCurrencySheet by rememberSaveable { mutableStateOf(false) }
    var accessGranted by remember { mutableStateOf(DetectionController.isNotificationAccessGranted(context)) }
    var scanning by remember { mutableStateOf(false) }
    var scanResult by rememberSaveable { mutableStateOf<Int?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessGranted = DetectionController.isNotificationAccessGranted(context)
    }

    fun chooseCurrency(code: String) {
        currency = code
        scope.launch { settingsRepo.setBaseCurrency(code) }
    }

    val isLast = pagerState.currentPage == PAGE_COUNT - 1

    Scaffold { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (page) {
                        0 -> {
                            HeroIcon(Icons.Filled.Subscriptions)
                            PageText(R.string.onboarding_welcome_title, R.string.onboarding_welcome_body)
                        }
                        1 -> {
                            HeroIcon(Icons.Filled.CurrencyExchange)
                            PageText(R.string.onboarding_currency_title, R.string.onboarding_currency_body)
                            Spacer(Modifier.height(20.dp))
                            val info = remember(currency) { Currencies.info(currency) }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Text(info.flag, style = MaterialTheme.typography.headlineMedium)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "${info.code} ${info.symbol}",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(info.name, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    TextButton(onClick = { showCurrencySheet = true }) {
                                        Text(stringResource(R.string.onboarding_currency_change))
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Currencies.popular.take(12).forEach { code ->
                                    FilterChip(
                                        selected = code == currency,
                                        onClick = { chooseCurrency(code) },
                                        label = { Text("${Currencies.flagFor(code)} $code") },
                                    )
                                }
                            }
                        }
                        else -> {
                            HeroIcon(Icons.Filled.AutoAwesome)
                            PageText(R.string.onboarding_detect_title, R.string.onboarding_detect_body)
                            Spacer(Modifier.height(24.dp))
                            if (accessGranted) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        stringResource(R.string.onboarding_access_granted),
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch { settingsRepo.setNotificationDetectionEnabled(true) }
                                        DetectionController.openNotificationAccessSettings(context)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(stringResource(R.string.onboarding_allow_access)) }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    if (!scanning) {
                                        scanning = true
                                        scope.launch {
                                            scanResult = try {
                                                DetectionController.scanInstalledApps(context)
                                            } catch (e: Exception) {
                                                0
                                            }
                                            scanning = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (scanning) {
                                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.size(8.dp))
                                }
                                Text(stringResource(R.string.onboarding_scan_apps))
                            }
                            scanResult?.let { n ->
                                Text(
                                    context.resources.getQuantityString(R.plurals.onboarding_scan_found, n, n),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 12.dp),
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Text(
                                stringResource(R.string.onboarding_optional),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
            }

            // Bottom controls
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (!isLast) {
                        TextButton(onClick = { scope.launch { pagerState.animateScrollToPage(PAGE_COUNT - 1) } }) {
                            Text(stringResource(R.string.onboarding_skip))
                        }
                    }
                }
                PageIndicators(current = pagerState.currentPage)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Button(
                        onClick = {
                            if (isLast) {
                                scope.launch {
                                    settingsRepo.setBaseCurrency(currency)
                                    settingsRepo.setOnboardingDone(true)
                                    onDone()
                                }
                            } else {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            }
                        },
                    ) {
                        Text(stringResource(if (isLast) R.string.onboarding_get_started else R.string.onboarding_next))
                    }
                }
            }
        }
    }

    if (showCurrencySheet) {
        CurrencyPickerSheet(
            selected = currency,
            onSelect = ::chooseCurrency,
            onDismiss = { showCurrencySheet = false },
        )
    }
}

@Composable
private fun HeroIcon(icon: ImageVector) {
    Box(
        Modifier
            .size(144.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
    Spacer(Modifier.height(32.dp))
}

@Composable
private fun PageText(titleRes: Int, bodyRes: Int) {
    Text(
        stringResource(titleRes),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    Text(
        stringResource(bodyRes),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PageIndicators(current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(PAGE_COUNT) { i ->
            val selected = i == current
            val width by animateDpAsState(if (selected) 24.dp else 8.dp, label = "indicatorWidth")
            val color by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                label = "indicatorColor",
            )
            Box(Modifier.height(8.dp).size(width = width, height = 8.dp).clip(CircleShape).background(color))
        }
    }
}
