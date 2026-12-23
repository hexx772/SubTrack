package app.subtrack.ui.browse

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.subtrack.AppContainer
import app.subtrack.R
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.Summary
import app.subtrack.domain.SubscriptionItem
import app.subtrack.domain.SummaryCalculator
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.ui.components.ServiceAvatar
import app.subtrack.ui.components.cycleLabel
import app.subtrack.ui.components.daysLeftLabel
import app.subtrack.ui.components.formatShortDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers

/** Everything a browse screen needs, derived from repositories. */
data class BrowseData(
    val subs: List<Subscription>,
    val rates: ExchangeRates,
    val baseCurrency: String,
    val summary: Summary,
)

fun AppContainer.browseDataFlow(): Flow<BrowseData> = combine(
    subscriptionRepository.observeAll(),
    ratesRepository.observeRates(),
    settingsRepository.settings,
) { subs, rates, settings ->
    BrowseData(
        subs = subs,
        rates = rates,
        baseCurrency = settings.baseCurrency,
        summary = SummaryCalculator.build(subs, rates, settings.baseCurrency),
    )
}.flowOn(Dispatchers.Default)

/** Stable per-category palette derived from the color scheme plus fixed harmonious tones. */
@Composable
fun categoryColor(category: Category): Color {
    val s = MaterialTheme.colorScheme
    val palette = remember(s.primary, s.secondary, s.tertiary) {
        listOf(
            s.primary, s.tertiary, s.secondary,
            Color(0xFF4DB6AC), Color(0xFFFFB74D), Color(0xFF7986CB), Color(0xFFE57373),
            Color(0xFF81C784), Color(0xFFBA68C8), Color(0xFF4FC3F7), Color(0xFFF06292),
            Color(0xFFA1887F), Color(0xFFDCE775), Color(0xFF90A4AE),
        )
    }
    return palette[category.ordinal % palette.size]
}

@Composable
fun pluralText(@PluralsRes id: Int, n: Int): String =
    LocalContext.current.resources.getQuantityString(id, n, n)

@Composable
fun SubscriptionStatus.statusLabel(): String = stringResource(
    when (this) {
        SubscriptionStatus.ACTIVE -> R.string.list_status_active
        SubscriptionStatus.PAUSED -> R.string.list_status_paused
        SubscriptionStatus.CANCELLED -> R.string.list_status_cancelled
    },
)

/** "≈ 1 299 ₽" when the subscription currency differs from base and is convertible. */
fun convertedPrice(item: SubscriptionItem, baseCurrency: String): String? {
    val converted = item.priceInBase ?: return null
    if (item.sub.currency == baseCurrency) return null
    return "≈ " + MoneyFormatter.format(converted, baseCurrency)
}

fun openUriSafely(handler: UriHandler, url: String) {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return
    val full = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    try {
        handler.openUri(full)
    } catch (_: Exception) {
        // no browser / malformed uri: ignore
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(20.dp), content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

@Composable
fun Pill(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Surface(color = container, contentColor = content, shape = CircleShape, modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Days-left chip, color-coded by urgency. [onUrgentSurface] when placed on an errorContainer card. */
@Composable
fun DaysChip(days: Long, modifier: Modifier = Modifier, onUrgentSurface: Boolean = false) {
    val s = MaterialTheme.colorScheme
    val (bg, fg) = when {
        days <= 1 && onUrgentSurface -> s.error to s.onError
        days <= 1 -> s.errorContainer to s.onErrorContainer
        days <= 7 -> s.tertiaryContainer to s.onTertiaryContainer
        else -> s.secondaryContainer to s.onSecondaryContainer
    }
    Pill(text = daysLeftLabel(days), container = bg, content = fg, modifier = modifier)
}

/** List card used on Home and Subscriptions. */
@Composable
fun SubscriptionCard(
    item: SubscriptionItem,
    baseCurrency: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sub = item.sub
    val inactive = sub.status != SubscriptionStatus.ACTIVE
    val converted = convertedPrice(item, baseCurrency)
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .alpha(if (inactive) 0.6f else 1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ServiceAvatar(name = sub.name, color = sub.color, size = 48.dp)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    sub.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val cycle = cycleLabel(sub.cycle)
                val first = if (sub.isTrial) cycle + " · " + stringResource(R.string.list_trial) else cycle
                Text(
                    first,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (inactive) sub.status.statusLabel()
                    else stringResource(R.string.list_next_payment, formatShortDate(item.nextPayment)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (inactive) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    MoneyFormatter.format(sub.price, sub.currency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
                if (converted != null) {
                    Text(
                        converted,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
