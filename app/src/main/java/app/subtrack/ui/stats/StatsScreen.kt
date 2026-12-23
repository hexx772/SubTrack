package app.subtrack.ui.stats

import app.subtrack.ui.navigation.LocalDockPadding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import app.subtrack.ui.spending.SpendingStatsContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import app.subtrack.ui.theme.AnimatedMoney
import app.subtrack.ui.theme.Motion
import kotlinx.coroutines.delay
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.subtrack.R
import app.subtrack.domain.Currencies
import app.subtrack.domain.MoneyFormatter
import app.subtrack.ui.browse.SectionCard
import app.subtrack.ui.browse.SectionTitle
import app.subtrack.ui.browse.categoryColor
import app.subtrack.ui.browse.pluralText
import app.subtrack.ui.components.EmptyState
import app.subtrack.ui.components.ServiceAvatar
import app.subtrack.ui.components.appViewModel
import app.subtrack.ui.components.formatShortDate
import app.subtrack.ui.components.icon
import app.subtrack.ui.components.label
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StatsScreen(onOpenSubscription: (Long) -> Unit, onOpenYear: () -> Unit) {
    val vm = appViewModel<StatsViewModel> { StatsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    StatsContent(
        state = state,
        onOpenSubscription = onOpenSubscription,
        onPeriod = vm::setPeriod,
        onShiftMonth = vm::shiftMonth,
        onSelectDay = vm::selectDay,
        onOpenYear = onOpenYear,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatsContent(
    state: StatsUiState,
    onOpenSubscription: (Long) -> Unit,
    onPeriod: (StatsPeriod) -> Unit,
    onShiftMonth: (Int) -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onOpenYear: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val ready = (state as? StatsUiState.Ready)?.value
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats_title)) },
                actions = {
                    androidx.compose.material3.TextButton(onClick = onOpenYear) { Text(stringResource(R.string.year_title)) }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { outerPadding ->
        var mode by rememberSaveable { mutableIntStateOf(0) }
        Column(Modifier.fillMaxSize().padding(outerPadding)) {
        StatsModeToggle(mode) { mode = it }
        Crossfade(
            targetState = mode,
            animationSpec = tween(Motion.FadeInMs),
            label = "statsMode",
            modifier = Modifier.weight(1f),
        ) { m ->
        if (m == 1) {
            SpendingStatsContent()
        } else {
        val padding = PaddingValues(0.dp)
        when {
            ready == null -> Box(Modifier.fillMaxSize().padding(padding))
            !ready.hasData -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.PieChart,
                    title = stringResource(R.string.stats_empty_title),
                    message = stringResource(R.string.stats_empty_message),
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalDockPadding.current + 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "period", contentType = "period") { PeriodToggle(ready.period, onPeriod) }
                item(key = "donut", contentType = "card") {
                    CategoryCard(ready.slices, ready.total, ready.baseCurrency, ready.period)
                }
                item(key = "forecast", contentType = "card") { ForecastCard(ready.forecast, ready.baseCurrency) }
                if (ready.currencies.isNotEmpty()) {
                    item(key = "currencies", contentType = "card") {
                        CurrenciesCard(ready.currencies, ready.baseCurrency)
                    }
                }
                if (ready.top.isNotEmpty()) {
                    item(key = "top", contentType = "card") { TopCard(ready.top, ready.baseCurrency, onOpenSubscription) }
                }
                item(key = "calendar", contentType = "calendar") {
                    CalendarCard(ready, onShiftMonth, onSelectDay, onOpenSubscription)
                }
            }
        }
        }
        }
        }
    }
}

@Composable
private fun StatsModeToggle(mode: Int, onSelect: (Int) -> Unit) {
    val options = listOf(R.string.spend_stats_subscriptions, R.string.spend_stats_spending)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        options.forEachIndexed { index, label ->
            SegmentedButton(
                selected = mode == index,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) { Text(stringResource(label)) }
        }
    }
}

@Composable
private fun PeriodToggle(selected: StatsPeriod, onSelect: (StatsPeriod) -> Unit) {
    val options = listOf(
        StatsPeriod.MONTHLY to R.string.stats_monthly,
        StatsPeriod.YEARLY to R.string.stats_yearly,
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (period, label) ->
            SegmentedButton(
                selected = selected == period,
                onClick = { onSelect(period) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) { Text(stringResource(label)) }
        }
    }
}

// ---------------------------------------------------------------- categories

@Composable
private fun CategoryCard(slices: List<CategorySlice>, total: Double, baseCurrency: String, period: StatsPeriod) {
    SectionCard {
        SectionTitle(stringResource(R.string.stats_by_category))
        Spacer(Modifier.height(16.dp))
        val colors = slices.map { categoryColor(it.category) }
        val fractions = remember(slices) { slices.map { it.fraction } }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DonutChart(
                fractions = fractions,
                colors = colors,
                centerAmount = total,
                currency = baseCurrency,
                centerBottom = stringResource(
                    if (period == StatsPeriod.MONTHLY) R.string.stats_per_month else R.string.stats_per_year,
                ),
            )
        }
        Spacer(Modifier.height(16.dp))
        if (slices.isEmpty()) {
            Text(
                stringResource(R.string.stats_no_active),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            slices.forEachIndexed { i, slice ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = colors[i].copy(alpha = 0.2f)) {
                        Icon(
                            slice.category.icon,
                            contentDescription = null,
                            tint = colors[i],
                            modifier = Modifier.padding(8.dp).size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        slice.category.label(),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        MoneyFormatter.formatCompact(slice.amount, baseCurrency),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "${(slice.fraction * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(44.dp),
                    )
                }
            }
        }
    }
}

private class DonutMorph(initial: FloatArray) {
    var from: FloatArray = initial
    var to: FloatArray = initial

    fun at(t: Float, i: Int): Float {
        val a = from.getOrElse(i) { 0f }
        val b = to.getOrElse(i) { 0f }
        return a + (b - a) * t
    }

    fun snapshot(t: Float): FloatArray = FloatArray(maxOf(from.size, to.size)) { at(t, it) }
}

@Composable
private fun DonutChart(
    fractions: List<Float>,
    colors: List<Color>,
    centerAmount: Double,
    currency: String,
    centerBottom: String,
) {
    // First appearance: arcs sweep in with an emphasized-decelerate tween.
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(1100, easing = Motion.EmphasizedDecelerate)) }
    // Data change: slices morph from their current shape to the new one.
    val morph = remember { DonutMorph(fractions.toFloatArray()) }
    val t = remember { Animatable(1f) }
    LaunchedEffect(fractions) {
        val target = fractions.toFloatArray()
        if (!target.contentEquals(morph.to)) {
            morph.from = morph.snapshot(t.value)
            morph.to = target
            t.snapTo(0f)
            t.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
        }
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.size(216.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 28.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val count = maxOf(morph.from.size, morph.to.size)
            if (count == 0) {
                drawArc(
                    color = track,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke),
                )
            } else {
                val progress = reveal.value
                val tt = t.value
                val style = Stroke(width = stroke, cap = StrokeCap.Butt)
                val gap = if (count > 1) 4f else 0f
                var start = -90f
                for (i in 0 until count) {
                    val full = morph.at(tt, i) * 360f
                    val sweep = ((full - gap) * progress).coerceAtLeast(0f)
                    if (sweep > 0f) {
                        drawArc(
                            color = colors.getOrElse(i) { colors.lastOrNull() ?: track },
                            startAngle = start + gap / 2f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = style,
                        )
                    }
                    start += full
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 40.dp)) {
            AnimatedMoney(
                amount = centerAmount,
                currency = currency,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                compact = true,
            )
            Text(
                centerBottom,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------- forecast

@Composable
private fun ForecastCard(forecast: List<MonthBar>, baseCurrency: String) {
    val locale = remember { Locale.getDefault() }
    val max = remember(forecast) { forecast.maxOfOrNull { it.amount } ?: 0.0 }
    val suffix = stringResource(R.string.stats_thousand_suffix)
    val primary = MaterialTheme.colorScheme.primary
    SectionCard {
        SectionTitle(stringResource(R.string.stats_forecast))
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            forecast.forEachIndexed { index, bar ->
                val target = if (max > 0) (bar.amount / max).toFloat() else 0f
                val label = remember(bar.amount, suffix) { shortAmount(bar.amount, suffix, locale) }
                val month = remember(bar.month) { bar.month.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale) }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    GrowBar(
                        target = target,
                        index = index,
                        color = if (index == 0) primary else primary.copy(alpha = 0.4f),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(month, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.stats_forecast_note, baseCurrency),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val BarShape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 3.dp, bottomEnd = 3.dp)

/**
 * Bar that grows from zero on first appearance (staggered) and eases to new heights when data
 * changes. The animated height is read in the layout phase, so nothing recomposes per frame.
 */
@Composable
private fun GrowBar(target: Float, index: Int, color: Color) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(target) {
        val first = progress.value == 0f
        progress.animateTo(
            target,
            tween(
                durationMillis = 650,
                delayMillis = if (first) index * 60 else 0,
                easing = Motion.EmphasizedDecelerate,
            ),
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val h = maxOf(4.dp.roundToPx(), (120.dp.toPx() * progress.value).roundToInt())
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .clip(BarShape)
            .background(color),
    )
}

private fun shortAmount(amount: Double, suffix: String, locale: Locale): String = when {
    amount <= 0.0 -> "–"
    amount >= 10_000 -> "${(amount / 1000).roundToInt()}$suffix"
    amount >= 1_000 -> String.format(locale, "%.1f", amount / 1000) + suffix
    else -> amount.roundToInt().toString()
}

// ---------------------------------------------------------------- currencies

@Composable
private fun CurrenciesCard(currencies: List<CurrencyRow>, baseCurrency: String) {
    SectionCard {
        SectionTitle(stringResource(R.string.stats_by_currency))
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            currencies.forEach { row ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(remember(row.code) { Currencies.flagFor(row.code) }, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(row.code, style = MaterialTheme.typography.titleMedium)
                        val currencyName = remember(row.code) { Currencies.info(row.code).name }
                        Text(
                            currencyName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            MoneyFormatter.formatCompact(row.original, row.code),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (row.code != baseCurrency) {
                            Text(
                                row.converted?.let { "≈ " + MoneyFormatter.formatCompact(it, baseCurrency) } ?: "—",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- top

@Composable
private fun TopCard(top: List<TopItem>, baseCurrency: String, onOpen: (Long) -> Unit) {
    SectionCard {
        SectionTitle(stringResource(R.string.stats_most_expensive))
        Spacer(Modifier.height(8.dp))
        top.forEachIndexed { index, entry ->
            val sub = entry.item.sub
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onOpen(sub.id) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(24.dp),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.width(8.dp))
                ServiceAvatar(name = sub.name, color = sub.color, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    sub.name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    entry.amount?.let { MoneyFormatter.format(it, baseCurrency) } ?: "—",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- calendar

@Composable
private fun CalendarCard(
    r: StatsReady,
    onShiftMonth: (Int) -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onOpen: (Long) -> Unit,
) {
    val locale = remember { Locale.getDefault() }
    val month = r.calendarMonth
    val today = remember { LocalDate.now() }
    val firstDow: DayOfWeek = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val weekdayNames = remember(locale, firstDow) {
        List(7) { firstDow.plus(it.toLong()).getDisplayName(TextStyle.NARROW, locale) }
    }
    val titleFormatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(
                targetState = month,
                transitionSpec = { monthTransition(targetState > initialState) },
                modifier = Modifier.weight(1f),
                label = "calendarTitle",
            ) { m ->
                Text(
                    titleFormatter.format(m).replaceFirstChar { it.titlecase(locale) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            IconButton(onClick = { onShiftMonth(-1) }) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.stats_prev_month),
                )
            }
            IconButton(onClick = { onShiftMonth(1) }) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.stats_next_month),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            for (i in 0..6) {
                Text(
                    weekdayNames[i],
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        AnimatedContent(
            targetState = month,
            transitionSpec = { monthTransition(targetState > initialState) },
            label = "calendarGrid",
        ) { m ->
            // The outgoing month keeps its grid but must not show the new month's payments.
            val live = m == r.calendarMonth
            val offset = (m.atDay(1).dayOfWeek.value - firstDow.value + 7) % 7
            val length = m.lengthOfMonth()
            val rows = (offset + length + 6) / 7
            Column {
                for (row in 0 until rows) {
                    Row(Modifier.fillMaxWidth()) {
                        for (col in 0..6) {
                            val day = row * 7 + col - offset + 1
                            if (day in 1..length) {
                                val date = m.atDay(day)
                                DayCell(
                                    day = day,
                                    payments = if (live) r.dayPayments[date].orEmpty() else emptyList(),
                                    isToday = date == today,
                                    isSelected = live && date == r.selectedDay,
                                    onClick = { onSelectDay(date) },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(Modifier.weight(1f).aspectRatio(1f))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))

        val selected = r.selectedDay
        Column(Modifier.animateContentSize(spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))) {
        if (selected == null || YearMonth.from(selected) != month) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.stats_month_total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    MoneyFormatter.formatCompact(r.monthTotal, r.baseCurrency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.stats_tap_day),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val list = r.dayPayments[selected].orEmpty()
            Text(
                stringResource(R.string.stats_payments_on, formatShortDate(selected)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            AnimatedVisibility(visible = list.isEmpty()) {
                Text(
                    stringResource(R.string.stats_no_payments_day),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            list.forEach { p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onOpen(p.sub.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ServiceAvatar(name = p.sub.name, color = p.sub.color, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        p.sub.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            MoneyFormatter.format(p.sub.price, p.sub.currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val inBase = p.amountInBase
                        if (inBase != null && p.sub.currency != r.baseCurrency) {
                            Text(
                                "≈ " + MoneyFormatter.format(inBase, r.baseCurrency),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (list.size > 1) {
                Spacer(Modifier.height(4.dp))
                Text(
                    pluralText(R.plurals.stats_payments_count, list.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        }
    }
}

private fun monthTransition(forward: Boolean): ContentTransform {
    val sign = if (forward) 1 else -1
    return ContentTransform(
        targetContentEnter = fadeIn(tween(210, delayMillis = 60, easing = LinearOutSlowInEasing)) +
            slideInHorizontally(tween(320, easing = Motion.EmphasizedDecelerate)) { sign * it / 5 },
        initialContentExit = fadeOut(tween(90, easing = LinearEasing)) +
            slideOutHorizontally(tween(250, easing = Motion.EmphasizedAccelerate)) { -sign * it / 5 },
        sizeTransform = SizeTransform(clip = true) { _, _ ->
            spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
        },
    )
}

@Composable
private fun DayCell(
    day: Int,
    payments: List<DayPayment>,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (isSelected) s.primaryContainer else Color.Transparent,
        animationSpec = tween(200),
        label = "dayBg",
    )
    val fg by animateColorAsState(
        if (isSelected) s.onPrimaryContainer else s.onSurface,
        animationSpec = tween(200),
        label = "dayFg",
    )
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(bg) }
            .then(if (isToday) Modifier.border(1.5.dp, s.primary, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$day",
                style = MaterialTheme.typography.bodyMedium,
                color = fg,
                fontWeight = if (payments.isNotEmpty() || isToday) FontWeight.Bold else FontWeight.Normal,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.height(6.dp),
            ) {
                payments.take(3).forEach { p ->
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(p.sub.color)),
                    )
                }
            }
        }
    }
}
