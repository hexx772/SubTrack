package app.subtrack.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.composeForPreview
import androidx.glance.appwidget.provideContent
import app.subtrack.R
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.model.SpendCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Generated widget previews: the launcher picker (Android 15+) and the config screen render the REAL Glance
 * composition of each widget, with the kind's default cat / background and real (or sample) data.
 */
internal object PreviewControl {
    /** Set only while the config screen renders its live preview: the look being edited. */
    @Volatile var look: WidgetLook? = null

    /** Set only while the config screen renders: compose at one size instead of the whole responsive set. */
    @Volatile var single: Boolean = false

    /** Debug lab: always use the sample data. */
    @Volatile var forceSample: Boolean = false

    val lock = Mutex()
}

/** The look the picker preview and a freshly placed widget get. */
internal fun WidgetKind.defaultLook(): WidgetLook = WidgetLook(defaultCat, defaultBg)

/** Preview composition for one widget: [load] data once, then the same composable the real widget uses. */
internal suspend fun <T> GlanceAppWidget.provideLookPreview(
    kind: WidgetKind,
    load: suspend () -> T,
    content: @Composable (T, WidgetLook) -> Unit,
) {
    val data = load()
    val look = PreviewControl.look ?: kind.defaultLook()
    provideContent { content(data, look) }
}

/** User's real data when there is any, else representative sample data. */
internal suspend fun previewSnapshot(context: Context): WidgetSnapshot {
    if (PreviewControl.forceSample) return PreviewData.snapshot(context)
    val real = WidgetDataLoader.load(context)
    return if (real.next == null || real.upcoming.isEmpty()) PreviewData.snapshot(context) else real
}

internal suspend fun previewSpend(context: Context): SpendSnapshot {
    if (PreviewControl.forceSample) return PreviewData.spend(context)
    val real = SpendDataLoader.load(context)
    return if (real.recent.isEmpty() || real.categories.isEmpty()) PreviewData.spend(context) else real
}

/** Sizes of the cell a widget is placed into by default on a typical phone (launcher grid). */
internal fun WidgetKind.defaultCell(): DpSize = when (this) {
    WidgetKind.MONTHLY, WidgetKind.NEXT, WidgetKind.CASHFLOW, WidgetKind.SPEND_TODAY -> DpSize(150.dp, 200.dp)
    WidgetKind.CATEGORIES -> DpSize(290.dp, 200.dp)
    WidgetKind.SPEND_MONTH -> DpSize(290.dp, 300.dp)
    WidgetKind.UPCOMING, WidgetKind.RECENT -> DpSize(290.dp, 410.dp)
}

internal fun WidgetKind.newWidget(): GlanceAppWidget = when (this) {
    WidgetKind.MONTHLY -> MonthlyTotalWidget()
    WidgetKind.UPCOMING -> UpcomingWidget()
    WidgetKind.NEXT -> NextPaymentWidget()
    WidgetKind.SPEND_MONTH -> SpendMonthWidget()
    WidgetKind.CASHFLOW -> CashflowWidget()
    WidgetKind.RECENT -> RecentTxWidget()
    WidgetKind.CATEGORIES -> CategoriesWidget()
    WidgetKind.SPEND_TODAY -> SpendTodayWidget()
}

object WidgetPreviews {
    /**
     * Live preview for the config screen: the real composition rendered at the size the launcher would give the
     * widget on placement, with the chosen [look]. Returns the views plus the cell size to show them in.
     */
    suspend fun renderConfigPreview(context: Context, kind: WidgetKind, look: WidgetLook, size: DpSize? = null): RemoteViews? =
        PreviewControl.lock.withLock {
            PreviewControl.look = look
            PreviewControl.single = true
            try {
                val widget = kind.newWidget()
                val composeSize = size ?: kind.defaultCell()
                val dm = context.resources.displayMetrics
                val info = AppWidgetProviderInfo().apply {
                    minWidth = (composeSize.width.value * dm.density).toInt()
                    minHeight = (composeSize.height.value * dm.density).toInt()
                    resizeMode = 0
                }
                widget.composeForPreview(context, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, info)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("WidgetPreviews", "config preview failed", e)
                null
            } finally {
                PreviewControl.look = null
                PreviewControl.single = false
            }
        }

    /**
     * Publishes the generated previews of all widgets (Android 15+). Rate-limited by the system, so call it at most
     * once per app start. Never throws.
     */
    suspend fun publishAll(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val manager = GlanceAppWidgetManager(context.applicationContext)
        val receivers = listOf(
            MonthlyTotalWidgetReceiver::class, UpcomingWidgetReceiver::class, NextPaymentWidgetReceiver::class,
            SpendMonthWidgetReceiver::class, CashflowWidgetReceiver::class, RecentTxWidgetReceiver::class,
            CategoriesWidgetReceiver::class, SpendTodayWidgetReceiver::class,
        )
        PreviewControl.lock.withLock {
            PreviewControl.look = null
            PreviewControl.single = false
            for (receiver in receivers) {
                try {
                    manager.setWidgetPreviews(receiver)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w("WidgetPreviews", "setWidgetPreviews failed for ${receiver.simpleName}", e)
                }
            }
        }
    }
}

/** Representative data for pickers when the user has nothing yet. */
internal object PreviewData {

    fun snapshot(ctx: Context): WidgetSnapshot {
        val base = "RUB"
        val rows = listOf(
            sampleRow(ctx, 1, "Netflix", 3, 799.0),
            sampleRow(ctx, 2, "Spotify", 6, 199.0),
            sampleRow(ctx, 3, "YouTube", 9, 299.0),
            sampleRow(ctx, 4, "iCloud", 14, 149.0),
            sampleRow(ctx, 5, "Яндекс Плюс", 19, 399.0),
        )
        val total = 9480.0
        return WidgetSnapshot(
            monthlyTotal = WidgetDataLoader.heroMoney(total, base),
            yearlyTotal = WidgetDataLoader.heroMoney(total * 12, base),
            activeCount = 7,
            baseCurrency = base,
            avatars = rows.map { WidgetAvatar(it.letter, it.color) } +
                listOf(WidgetAvatar("D", 0), WidgetAvatar("A", 0)),
            next = rows.first(),
            upcoming = rows,
            upcomingIsFallback = false,
        )
    }

    private fun sampleRow(ctx: Context, id: Long, name: String, days: Int, price: Double): WidgetRow {
        val date = LocalDate.now().plusDays(days.toLong())
        val res = ctx.resources
        return WidgetRow(
            id = id,
            name = name,
            letter = name.first().uppercase(),
            color = 0,
            daysLeft = days.toLong(),
            inDaysText = res.getQuantityString(R.plurals.widget_in_days, days, days),
            bigDaysText = res.getQuantityString(R.plurals.widget_days_left, days, days),
            dateText = app.subtrack.ui.components.formatShortDate(date),
            dayNum = date.dayOfMonth.toString(),
            monthShort = date.month
                .getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, java.util.Locale.getDefault())
                .trimEnd('.').lowercase(),
            amount = MoneyFormatter.formatCompact(price, "RUB"),
            converted = null,
            cycleText = ctx.getString(R.string.cycle_monthly),
            baseValue = price,
            periodElapsed = (30 - days).coerceIn(1, 29),
            periodTotal = 30,
            paymentMethod = if (id == 1L) "•• 4421" else "",
        )
    }

    fun spend(ctx: Context): SpendSnapshot {
        val zone = java.time.ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val base = "RUB"
        val months = ctx.resources.getStringArray(R.array.widget_months_nom)
        val monthsPrep = ctx.resources.getStringArray(R.array.widget_months_prep)
        val monthsDat = ctx.resources.getStringArray(R.array.widget_months_dat)
        val prev = today.minusMonths(1)
        fun m(v: Double) = MoneyFormatter.formatCompact(v, base)
        val minus = "−"
        val expense = 41230.0
        val income = 120000.0
        val balance = income - expense
        val cats = listOf(
            Triple(SpendCategory.GROCERIES, 14200.0, 0.34f),
            Triple(SpendCategory.CAFES, 9300.0, 0.23f),
            Triple(SpendCategory.TRANSPORT, 6100.0, 0.15f),
            Triple(SpendCategory.ENTERTAINMENT, 4800.0, 0.12f),
            Triple(SpendCategory.HEALTH, 3900.0, 0.09f),
            Triple(SpendCategory.OTHER, 2930.0, 0.07f),
        ).map { (c, v, s) -> SpendCatRow(c, ctx.getString(c.labelRes()), m(v), s) }
        val timeFmt = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
        fun time(h: Int, min: Int) = timeFmt.format(java.time.LocalTime.of(h, min))
        fun tx(id: Long, title: String, c: SpendCategory, h: Int, min: Int, amount: Double, daysAgo: Int, income: Boolean = false): SpendTxRow {
            val date = today.minusDays(daysAgo.toLong())
            return SpendTxRow(
                id = id, title = title, category = c, subtitle = ctx.getString(c.labelRes()) + " · " + time(h, min),
                dayLabel = when (daysAgo) {
                    0 -> ctx.getString(R.string.widget_today)
                    1 -> ctx.getString(R.string.widget_yesterday_cap)
                    else -> app.subtrack.ui.components.formatShortDate(date)
                },
                epochDay = date.toEpochDay(),
                amount = (if (income) "+" else minus) + m(amount), income = income, converted = null,
            )
        }
        val recent = listOf(
            tx(1, "Пятёрочка", SpendCategory.GROCERIES, 14, 32, 1250.0, 0),
            tx(2, "Кофемания", SpendCategory.CAFES, 9, 10, 420.0, 0),
            tx(3, "Яндекс Go", SpendCategory.TAXI, 22, 5, 380.0, 1),
            tx(4, "Зарплата", SpendCategory.SALARY, 12, 0, 85000.0, 1, income = true),
            tx(5, "Аптека", SpendCategory.HEALTH, 18, 40, 760.0, 2),
            tx(6, "Wildberries", SpendCategory.SHOPPING, 11, 15, 2340.0, 2),
        )
        val daySums = mapOf(
            today.toEpochDay() to DaySum(minus + m(1670.0), false),
            today.minusDays(1).toEpochDay() to DaySum("+" + m(84620.0), true),
            today.minusDays(2).toEpochDay() to DaySum(minus + m(3100.0), false),
        )
        val firstMonday = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks((SpendSnapshot.HEAT_WEEKS - 1).toLong())
        val todayIdx = java.time.temporal.ChronoUnit.DAYS.between(firstMonday, today).toInt()
        val pattern = intArrayOf(1, 3, 0, 2, 4, 2, 1, 2, 0, 1, 3, 2, 0, 4, 1, 2, 3, 0, 2, 1, 4, 2, 1, 0, 3, 2, 1, 2, 3, 1, 0, 2, 4, 1, 2)
        val heat = List(SpendSnapshot.HEAT_WEEKS * 7) { i -> if (i > todayIdx) -1 else pattern[i % pattern.size] }
        val weekdayLabels = (0 until 7).map {
            java.time.DayOfWeek.of(it + 1)
                .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
                .take(2).replaceFirstChar { c -> c.uppercase() }
        }
        return SpendSnapshot(
            monthTitle = months[today.monthValue - 1].replaceFirstChar { it.uppercase() },
            monthPrep = monthsPrep[today.monthValue - 1],
            trackIncome = true,
            expenseTotal = m(expense),
            deltaPercent = 12,
            prevMonthDative = monthsDat[prev.monthValue - 1],
            today = m(1670.0),
            incomeText = "+" + m(income),
            expenseText = minus + m(expense),
            balanceText = "+" + m(balance),
            balancePositive = true,
            incomeShare = (income / (income + expense)).toFloat(),
            hasFlow = true,
            categories = cats,
            recent = recent,
            todayDate = java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale.getDefault())
                .format(today).replaceFirstChar { it.uppercase() },
            todayCount = 3,
            todayLastTitle = "Пятёрочка",
            todayLastTime = time(14, 32),
            weekBars = listOf(0.4f, 0.7f, 0.2f, 0.9f, 0.5f, 1f, 0.45f),
            weekTotal = m(18400.0),
            heat = heat,
            heatToday = todayIdx,
            weekdayLabels = weekdayLabels,
            todayOps = listOf(
                DayOp("Пятёрочка", SpendCategory.GROCERIES, 0, ctx.getString(SpendCategory.GROCERIES.labelRes()), time(14, 32), m(1250.0)),
                DayOp("Кофемания", SpendCategory.CAFES, 0, ctx.getString(SpendCategory.CAFES.labelRes()), time(9, 10), m(420.0)),
                DayOp("Яндекс Go", SpendCategory.TAXI, 0, ctx.getString(SpendCategory.TAXI.labelRes()), time(8, 5), m(380.0)),
            ),
            savedPercent = Math.round((income - expense) / income * 100.0).toInt(),
            daySums = daySums,
        )
    }
}

/** Preview size handling shared by all widgets: the responsive set for the picker, one size for the config screen. */
internal fun previewModeFor(kind: WidgetKind): androidx.glance.appwidget.PreviewSizeMode =
    if (PreviewControl.single) SizeMode.Single else SizeMode.Responsive(kind.sizes())

/**
 * Picker preview entries. The launcher shows the biggest entry that fits its preview cell, so there are fine height
 * steps around the default cell sizes of 4- and 5-column phone grids (the placed widget uses the exact cell size, which
 * therefore lands within ~15dp of the entry), plus a few small ones.
 */
internal fun WidgetKind.sizes(): Set<DpSize> {
    val widths: List<Int>
    val heights: List<Int>
    when (this) {
        WidgetKind.MONTHLY, WidgetKind.NEXT, WidgetKind.CASHFLOW, WidgetKind.SPEND_TODAY -> {
            widths = listOf(140, 170); heights = listOf(100, 160, 190, 205, 220, 235, 250)
        }
        WidgetKind.CATEGORIES -> { widths = listOf(270, 330); heights = listOf(100, 160, 190, 205, 220, 235, 250) }
        WidgetKind.SPEND_MONTH -> { widths = listOf(270, 330); heights = listOf(150, 230, 270, 290, 305, 320, 335) }
        WidgetKind.UPCOMING, WidgetKind.RECENT -> { widths = listOf(270, 330); heights = listOf(190, 300, 360, 385, 405, 425, 445) }
    }
    return buildSet { for (w in widths) for (h in heights) add(DpSize(w.dp, h.dp)) }
}
