package app.subtrack.ui.spending

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.subtrack.R
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxType
import app.subtrack.ui.components.color
import app.subtrack.ui.components.icon
import app.subtrack.ui.components.label
import app.subtrack.ui.theme.Motion
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** A transaction plus its amount converted to the base currency (null when same currency or no rate). */
@Immutable
/** [counted] is set when only part of the operation counts in totals (my share of a split, a repaid debt). */
data class TxItem(val tx: Transaction, val converted: Double?, val counted: Double? = null)

private val timeFormatters = ConcurrentHashMap<Locale, DateTimeFormatter>()
private val dayFormatters = ConcurrentHashMap<Locale, DateTimeFormatter>()
private val monthFormatters = ConcurrentHashMap<Locale, DateTimeFormatter>()
private val monthYearFormatters = ConcurrentHashMap<Locale, DateTimeFormatter>()

fun txLocalDate(timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()

fun formatTxTime(timestamp: Long, locale: Locale = Locale.getDefault()): String =
    timeFormatters.getOrPut(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
        .format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))

fun formatDayHeader(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    dayFormatters.getOrPut(locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM", locale) }.format(date)
        .replaceFirstChar { it.titlecase(locale) }

/** Standalone month name, lower-case where the language does so ("декабрь"). */
fun monthName(month: YearMonth, locale: Locale = Locale.getDefault()): String =
    monthFormatters.getOrPut(locale) { DateTimeFormatter.ofPattern("LLLL", locale) }.format(month)

/** "Декабрь 2026" */
fun monthYearTitle(month: YearMonth, locale: Locale = Locale.getDefault()): String =
    monthYearFormatters.getOrPut(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }.format(month)
        .replaceFirstChar { it.titlecase(locale) }

/** Short month name for charts ("дек"). */
fun shortMonthName(month: YearMonth, locale: Locale = Locale.getDefault()): String =
    month.month.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, locale)
        .removeSuffix(".")

private const val MINUS = "\u2212"

fun signedAmount(type: TxType, amount: Double, currency: String): String =
    (if (type == TxType.INCOME) "+" else MINUS) + MoneyFormatter.format(amount, currency)

fun signedCompact(value: Double, currency: String): String = when {
    value > 0.005 -> "+" + MoneyFormatter.formatCompact(value, currency)
    value < -0.005 -> MINUS + MoneyFormatter.formatCompact(-value, currency)
    else -> MoneyFormatter.formatCompact(0.0, currency)
}

/** Positive-amount tone for income, readable on both light and dark surfaces. */
@Composable
fun incomeColor(): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
}

@Composable
fun SpendIcon(category: SpendCategory, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val c = category.color()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val tint = remember(c, onSurface) { lerp(c, onSurface, 0.35f) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(c.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(category.icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** Error-container pill marking an operation saved without an amount. */
@Composable
fun NoAmountPill(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.spend_no_amount),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onErrorContainer,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Small tertiary pill marking an amount that came from a remembered rule ("по правилу"). */
@Composable
fun ByRulePill(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.spend_by_rule),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TransactionRow(
    item: TxItem,
    baseCurrency: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
    /** When set, a long press opens a menu with "This is not an operation". */
    onNotOperation: (() -> Unit)? = null,
    /** When set, a long press offers to split an expense. */
    onSplit: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val tx = item.tx
    val income = tx.type == TxType.INCOME
    val subtitle = stringResource(
        R.string.spend_row_subtitle,
        tx.category.label(),
        if (showDate) {
            txLocalDate(tx.timestamp).let { d -> app.subtrack.ui.components.formatShortDate(d) + ", " + formatTxTime(tx.timestamp) }
        } else {
            formatTxTime(tx.timestamp)
        },
    ) + item.counted?.let {
        " · " + stringResource(
            if (income) R.string.debt_row_counted_income else R.string.debt_row_my_share,
            MoneyFormatter.format(it, tx.currency),
        )
    }.orEmpty()
    val canDismiss = onNotOperation != null && tx.source == app.subtrack.domain.model.TxSource.NOTIFICATION
    val canSplit = onSplit != null && !income && !tx.needsAmount
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (canDismiss || canSplit) {
                    { menuOpen = true }
                } else {
                    null
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpendIcon(tx.category)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tx.merchant.ifBlank { tx.category.label() },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        if (tx.needsAmount) {
            NoAmountPill()
        } else Column(horizontalAlignment = Alignment.End) {
            Text(
                signedAmount(tx.type, tx.amount, tx.currency),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (income) incomeColor() else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
            if (item.converted != null && tx.currency != baseCurrency) {
                Text(
                    stringResource(R.string.spend_approx, MoneyFormatter.format(item.converted, baseCurrency)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
            if (tx.amountSource == app.subtrack.domain.model.AmountSource.RULE) {
                Spacer(Modifier.height(2.dp))
                ByRulePill()
            }
        }
        if (canDismiss || canSplit) {
            androidx.compose.foundation.layout.Box {
                androidx.compose.material3.DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (canSplit) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(R.string.debt_split_action)) },
                            onClick = {
                                menuOpen = false
                                onSplit?.invoke()
                            },
                        )
                    }
                    if (canDismiss) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(R.string.spend_not_operation)) },
                            onClick = {
                                menuOpen = false
                                onNotOperation?.invoke()
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Horizontal bars per category with animated fill. [items] amounts are in [currency].
 * Rows beyond [maxRows] are folded into an "Others" row when [foldRest] is set.
 */
@Composable
fun CategoryBars(
    items: List<Pair<SpendCategory, Double>>,
    total: Double,
    currency: String,
    modifier: Modifier = Modifier,
    maxRows: Int = 5,
    foldRest: Boolean = true,
) {
    if (total <= 0.0 || items.isEmpty()) return
    val shown = remember(items, maxRows) { items.take(maxRows) }
    val rest = remember(items, maxRows) { items.drop(maxRows).sumOf { it.second } }
    val max = remember(items) { items.maxOf { it.second }.coerceAtLeast(0.0001) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        shown.forEach { (cat, amount) ->
            CategoryBarRow(
                icon = { SpendIcon(cat, size = 36.dp) },
                name = cat.label(),
                amountText = MoneyFormatter.formatCompact(amount, currency),
                percent = (amount / total * 100).roundToInt(),
                fraction = (amount / max).toFloat(),
                color = cat.color(),
            )
        }
        if (foldRest && rest > 0.0) {
            CategoryBarRow(
                icon = null,
                name = stringResource(R.string.spend_others),
                amountText = MoneyFormatter.formatCompact(rest, currency),
                percent = (rest / total * 100).roundToInt(),
                fraction = (rest / max).toFloat().coerceAtMost(1f),
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun CategoryBarRow(
    icon: (@Composable () -> Unit)?,
    name: String,
    amountText: String,
    percent: Int,
    fraction: Float,
    color: Color,
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(650, easing = Motion.EmphasizedDecelerate),
        label = "catBar",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            icon()
        } else {
            Spacer(Modifier.size(36.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(amountText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(
                    "  $percent%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(animated.coerceAtLeast(0.02f))
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}
