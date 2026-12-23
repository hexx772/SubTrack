package app.subtrack.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import app.subtrack.R
import app.subtrack.appContainer
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.SpendingCalculator
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxType
import app.subtrack.ui.components.formatShortDate
import app.subtrack.ui.components.icon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

data class SpendCatRow(
    val category: SpendCategory,
    val name: String,
    val amount: String,
    /** 0..1 share of the month's expenses. */
    val share: Float,
    val color: Int = 0,
)

data class SpendTxRow(
    val id: Long,
    val title: String,
    val category: SpendCategory,
    val color: Int = 0,
    /** "Продукты · 14:32" */
    val subtitle: String,
    /** Day separator label: "Сегодня" / "Вчера" / "28 нояб." */
    val dayLabel: String,
    /** Epoch day, to group rows under one separator. */
    val epochDay: Long,
    /** Signed: "−1 250 ₽" / "+85 000 ₽". */
    val amount: String,
    val income: Boolean,
    val converted: String?,
)

/** One of today's expenses (newest first in [SpendSnapshot.todayOps]). */
data class DayOp(
    val title: String,
    val category: SpendCategory,
    val color: Int,
    val categoryName: String,
    val time: String,
    /** "1 250 ₽" (base currency, no sign). */
    val amount: String,
)

/** Net total of one calendar day for the operations list: "−1 479 ₽" / "+85 000 ₽". */
data class DaySum(val text: String, val positive: Boolean)

/** Pre-formatted data for the four spending widgets. */
data class SpendSnapshot(
    /** "Декабрь" */
    val monthTitle: String,
    /** "декабре" */
    val monthPrep: String,
    val trackIncome: Boolean,
    val expenseTotal: String,
    /** Whole percent change of the month-to-date expenses vs the same period of the previous month; null = no data. */
    val deltaPercent: Int?,
    /** "ноябрю" */
    val prevMonthDative: String,
    val today: String,
    val incomeText: String,
    val expenseText: String,
    val balanceText: String,
    val balancePositive: Boolean,
    /** income / (income + expense); 0.5 when both are zero. */
    val incomeShare: Float,
    val hasFlow: Boolean,
    val categories: List<SpendCatRow>,
    val recent: List<SpendTxRow>,
    /** "ср, 2 дек." */
    val todayDate: String = "",
    /** Today's expenses with a known amount. */
    val todayCount: Int = 0,
    val todayLastTitle: String = "",
    val todayLastTime: String = "",
    /** Today's expenses that were detected without an amount (excluded from every sum). */
    val todayNoAmount: Int = 0,
    /** Daily expense totals of the last 7 days (oldest first, today last), normalised to 0..1 of the max. */
    val weekBars: List<Float> = List(7) { 0f },
    /** Absolute daily totals in base currency, parallel to [weekBars]. */
    val weekTotal: String = "—",
    /** Calendar heat map: [HEAT_WEEKS] Monday-first weeks, oldest first; 0..4 intensity, -1 = day not yet reached. */
    val heat: List<Int> = List(HEAT_WEEKS * 7) { -1 },
    /** Index of today in [heat]. */
    val heatToday: Int = HEAT_WEEKS * 7 - 1,
    /** Two-letter weekday labels, Monday first. */
    val weekdayLabels: List<String> = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"),
    /** Today's expenses with an amount, newest first (at most 4). */
    val todayOps: List<DayOp> = emptyList(),
    /** Share of the month's income that was not spent, 0..100 (0 without income). */
    val savedPercent: Int = 0,
    /** Net sum per epoch day for the days shown in [recent]. */
    val daySums: Map<Long, DaySum> = emptyMap(),
) {
    companion object {
        const val HEAT_WEEKS = 5
        val EMPTY = SpendSnapshot("—", "—", true, "—", null, "—", "—", "—", "—", "—", true, 0.5f, false, emptyList(), emptyList())
    }
}

internal object SpendDataLoader {
    private const val MAX_RECENT = 20
    private const val MAX_CATS = 6
    private const val MINUS = "\u2212"

    suspend fun load(context: Context): SpendSnapshot {
        val ctx = context.applicationContext
        return try {
            build(ctx)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SpendSnapshot.EMPTY
        }
    }

    private suspend fun build(ctx: Context): SpendSnapshot {
        val c = ctx.appContainer
        val settings = c.settingsRepository.current()
        val rates = c.ratesRepository.current()
        val base = settings.baseCurrency
        val repo = c.transactionRepository
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val month = YearMonth.from(today)
        val prev = month.minusMonths(1)
        val includeIncome = settings.trackIncome
        val adjustments = c.splitRepository.currentAdjustments()

        val txs = repo.observeMonth(month).first()
        val cur = SpendingCalculator.month(txs, month, rates, base, zone, includeIncome, adjustments)
        // Same period (1st .. today's day-of-month) of the previous month, so early in the month it is not "-90%".
        val prevTxs = repo.observeMonth(prev).first().filter {
            Instant.ofEpochMilli(it.timestamp).atZone(zone).dayOfMonth <= today.dayOfMonth
        }
        val prevSpent = SpendingCalculator.month(prevTxs, prev, rates, base, zone, includeIncome, adjustments).expenseTotal
        val delta = if (prevSpent > 0.0) Math.round((cur.expenseTotal - prevSpent) / prevSpent * 100.0).toInt() else null

        val income = cur.incomeTotal
        val expense = cur.expenseTotal
        val balance = income - expense
        val flowTotal = income + expense

        val months = ctx.resources.getStringArray(R.array.widget_months_nom)
        val monthsPrep = ctx.resources.getStringArray(R.array.widget_months_prep)
        val monthsDat = ctx.resources.getStringArray(R.array.widget_months_dat)

        val cats = cur.byCategory.take(MAX_CATS).map { (cat, value) ->
            SpendCatRow(
                category = cat,
                name = ctx.getString(cat.labelRes()),
                amount = MoneyFormatter.formatCompact(value, base),
                share = if (expense > 0.0) (value / expense).toFloat().coerceIn(0f, 1f) else 0f,
                color = cat.widgetColor(),
            )
        }

        val converter = CurrencyConverter(rates)
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        val recent = repo.observeRecent(MAX_RECENT * 2).first()
            .filter { includeIncome || it.type != TxType.INCOME }
            .take(MAX_RECENT)
            .map { tx -> txRow(ctx, tx, base, converter, zone, today, timeFmt) }

        // Last 7 days of expenses (amount known only), for the "spending today" widget.
        val weekFrom = today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        val weekTo = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val weekTxs = repo.observeRange(weekFrom, weekTo).first()
        val perDay = DoubleArray(7)
        var todayCount = 0
        var todayNoAmount = 0
        var lastTx: Transaction? = null
        for (tx in weekTxs) {
            if (tx.type != TxType.EXPENSE) continue
            val at = Instant.ofEpochMilli(tx.timestamp).atZone(zone)
            val idx = 6 - java.time.temporal.ChronoUnit.DAYS.between(at.toLocalDate(), today).toInt()
            if (idx !in 0..6) continue
            val isToday = idx == 6
            if (tx.needsAmount || tx.amount <= 0.0) {
                if (isToday) todayNoAmount++
                continue
            }
            val conv = converter.convert(adjustments.counted(tx), tx.currency, base) ?: continue
            perDay[idx] += conv
            if (isToday) {
                todayCount++
                if (lastTx == null || tx.timestamp > lastTx.timestamp) lastTx = tx
            }
        }
        // Calendar heat map: the last HEAT_WEEKS Monday-first weeks.
        val firstMonday = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks((SpendSnapshot.HEAT_WEEKS - 1).toLong())
        val heatTxs = repo.observeRange(
            firstMonday.atStartOfDay(zone).toInstant().toEpochMilli(), weekTo,
        ).first()
        val heatDays = DoubleArray(SpendSnapshot.HEAT_WEEKS * 7)
        val todayOps = ArrayList<Pair<Transaction, Double>>()
        for (tx in heatTxs) {
            if (tx.type != TxType.EXPENSE || tx.needsAmount || tx.amount <= 0.0) continue
            val date = Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate()
            val idx = java.time.temporal.ChronoUnit.DAYS.between(firstMonday, date).toInt()
            val conv = converter.convert(adjustments.counted(tx), tx.currency, base) ?: continue
            if (idx in heatDays.indices) heatDays[idx] += conv
            if (date == today) todayOps += tx to conv
        }
        val todayIdx = java.time.temporal.ChronoUnit.DAYS.between(firstMonday, today).toInt()
        val heatMax = heatDays.max()
        val heat = heatDays.mapIndexed { i, v ->
            when {
                i > todayIdx -> -1
                v <= 0.0 -> 0
                else -> Math.ceil(v / heatMax * 4.0).toInt().coerceIn(1, 4)
            }
        }
        val weekdayLabels = (0 until 7).map {
            java.time.DayOfWeek.of(it + 1)
                .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
                .take(2).replaceFirstChar { c -> c.uppercase() }
        }
        val todayOpList = todayOps.sortedByDescending { it.first.timestamp }.take(4).map { (tx, conv) ->
            DayOp(
                title = tx.merchant.trim().ifEmpty { ctx.getString(tx.category.labelRes()) },
                category = tx.category,
                color = tx.category.widgetColor(),
                categoryName = ctx.getString(tx.category.labelRes()),
                time = timeFmt.format(Instant.ofEpochMilli(tx.timestamp).atZone(zone)),
                amount = MoneyFormatter.formatCompact(conv, base),
            )
        }

        // Net per day for the days the operations list shows (whole days, not just the listed rows).
        val daySums = HashMap<Long, DaySum>()
        if (recent.isNotEmpty()) {
            val oldest = recent.minOf { it.epochDay }
            val sumTxs = repo.observeRange(
                LocalDate.ofEpochDay(oldest).atStartOfDay(zone).toInstant().toEpochMilli(), weekTo,
            ).first()
            val net = HashMap<Long, Double>()
            for (tx in sumTxs) {
                if (tx.needsAmount || tx.amount <= 0.0) continue
                if (tx.type == TxType.INCOME && !includeIncome) continue
                val conv = converter.convert(adjustments.counted(tx), tx.currency, base) ?: continue
                val day = Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate().toEpochDay()
                net[day] = (net[day] ?: 0.0) + (if (tx.type == TxType.INCOME) conv else -conv)
            }
            recent.map { it.epochDay }.distinct().forEach { day ->
                val v = net[day] ?: 0.0
                daySums[day] = DaySum(
                    (if (v >= 0) "+" else MINUS) + MoneyFormatter.formatCompact(kotlin.math.abs(v), base), v >= 0,
                )
            }
        }
        val savedPercent = if (income > 0.0) Math.round((income - expense) / income * 100.0).toInt().coerceIn(0, 100) else 0

        val weekMax = perDay.max()
        val weekBars = perDay.map { if (weekMax > 0.0) (it / weekMax).toFloat() else 0f }
        val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale.getDefault())

        return SpendSnapshot(
            monthTitle = months[month.monthValue - 1].replaceFirstChar { it.uppercase() },
            monthPrep = monthsPrep[month.monthValue - 1],
            trackIncome = includeIncome,
            expenseTotal = MoneyFormatter.formatCompact(expense, base),
            deltaPercent = delta,
            prevMonthDative = monthsDat[prev.monthValue - 1],
            today = MoneyFormatter.formatCompact(perDay[6], base),
            incomeText = "+" + MoneyFormatter.formatCompact(income, base),
            expenseText = MINUS + MoneyFormatter.formatCompact(expense, base),
            balanceText = (if (balance >= 0) "+" else MINUS) + MoneyFormatter.formatCompact(kotlin.math.abs(balance), base),
            balancePositive = balance >= 0,
            incomeShare = if (flowTotal > 0.0) (income / flowTotal).toFloat().coerceIn(0f, 1f) else 0.5f,
            hasFlow = flowTotal > 0.0,
            categories = cats,
            recent = recent,
            todayDate = dateFmt.format(today).replaceFirstChar { it.uppercase() },
            todayCount = todayCount,
            todayLastTitle = lastTx?.let { it.merchant.trim().ifEmpty { ctx.getString(it.category.labelRes()) } }.orEmpty(),
            todayLastTime = lastTx?.let { timeFmt.format(Instant.ofEpochMilli(it.timestamp).atZone(zone)) }.orEmpty(),
            todayNoAmount = todayNoAmount,
            weekBars = weekBars,
            weekTotal = MoneyFormatter.formatCompact(perDay.sum(), base),
            heat = heat,
            heatToday = todayIdx,
            weekdayLabels = weekdayLabels,
            todayOps = todayOpList,
            savedPercent = savedPercent,
            daySums = daySums,
        )
    }

    private fun txRow(
        ctx: Context, tx: Transaction, base: String, converter: CurrencyConverter,
        zone: ZoneId, today: LocalDate, timeFmt: DateTimeFormatter,
    ): SpendTxRow {
        val income = tx.type == TxType.INCOME
        val at = Instant.ofEpochMilli(tx.timestamp).atZone(zone)
        val date = at.toLocalDate()
        val dayLabel = when (date) {
            today -> ctx.getString(R.string.widget_today)
            today.minusDays(1) -> ctx.getString(R.string.widget_yesterday_cap)
            else -> formatShortDate(date)
        }
        val whenText = timeFmt.format(at)
        val catName = ctx.getString(tx.category.labelRes())
        val converted = if (!tx.currency.equals(base, ignoreCase = true)) {
            converter.convert(tx.amount, tx.currency, base)?.let { "≈ " + MoneyFormatter.formatCompact(it, base) }
        } else null
        return SpendTxRow(
            id = tx.id,
            title = tx.merchant.trim().ifEmpty { catName },
            category = tx.category,
            color = tx.category.widgetColor(),
            subtitle = "$catName · $whenText",
            dayLabel = dayLabel,
            epochDay = date.toEpochDay(),
            amount = (if (income) "+" else MINUS) + MoneyFormatter.formatCompact(tx.amount, tx.currency),
            income = income,
            converted = converted,
        )
    }
}

@StringRes
internal fun SpendCategory.labelRes(): Int = when (this) {
    SpendCategory.GROCERIES -> R.string.spend_cat_groceries
    SpendCategory.CAFES -> R.string.spend_cat_cafes
    SpendCategory.TRANSPORT -> R.string.spend_cat_transport
    SpendCategory.TAXI -> R.string.spend_cat_taxi
    SpendCategory.FUEL -> R.string.spend_cat_fuel
    SpendCategory.SHOPPING -> R.string.spend_cat_shopping
    SpendCategory.MARKETPLACES -> R.string.spend_cat_marketplaces
    SpendCategory.HEALTH -> R.string.spend_cat_health
    SpendCategory.BEAUTY -> R.string.spend_cat_beauty
    SpendCategory.ENTERTAINMENT -> R.string.spend_cat_entertainment
    SpendCategory.SUBSCRIPTIONS -> R.string.spend_cat_subscriptions
    SpendCategory.MOBILE_INTERNET -> R.string.spend_cat_mobile_internet
    SpendCategory.UTILITIES -> R.string.spend_cat_utilities
    SpendCategory.TRAVEL -> R.string.spend_cat_travel
    SpendCategory.EDUCATION -> R.string.spend_cat_education
    SpendCategory.PETS -> R.string.spend_cat_pets
    SpendCategory.HOME -> R.string.spend_cat_home
    SpendCategory.GIFTS -> R.string.spend_cat_gifts
    SpendCategory.TRANSFERS -> R.string.spend_cat_transfers
    SpendCategory.CASH -> R.string.spend_cat_cash
    SpendCategory.FEES -> R.string.spend_cat_fees
    SpendCategory.OTHER -> R.string.spend_cat_other
    SpendCategory.SALARY -> R.string.spend_cat_salary
    SpendCategory.INCOME_TRANSFER -> R.string.spend_cat_income_transfer
    SpendCategory.CASHBACK -> R.string.spend_cat_cashback
    SpendCategory.REFUND -> R.string.spend_cat_refund
    SpendCategory.INCOME_OTHER -> R.string.spend_cat_income_other
}

internal fun SpendCategory.widgetColor(): Int = 0

/** The app's own category icons rasterised for Glance (which cannot use Compose ImageVectors). */
internal object CategoryIconBitmaps {
    private const val PX = 72
    private val cache = HashMap<Pair<SpendCategory, Int>, Bitmap>()

    @Synchronized
    fun get(cat: SpendCategory): Bitmap =
        cache.getOrPut(cat to 0) { render(cat.icon, android.graphics.Color.WHITE) }

    private fun render(icon: ImageVector, color: Int): Bitmap {
        val bmp = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(PX / icon.viewportWidth, PX / icon.viewportHeight)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        fun draw(node: VectorNode) {
            when (node) {
                is VectorPath -> {
                    val path = node.pathData.toPath()
                    path.fillType = node.pathFillType
                    canvas.drawPath(path.asAndroidPath(), paint)
                }
                is VectorGroup -> node.forEach { draw(it) }
            }
        }
        draw(icon.root)
        return bmp
    }
}
