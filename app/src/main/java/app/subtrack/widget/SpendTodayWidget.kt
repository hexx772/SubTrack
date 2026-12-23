package app.subtrack.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.compose.ui.unit.sp
import app.subtrack.R

/**
 * «Траты за день» (design C): today's sum, the number of operations and a card with the latest operation(s); the cat
 * lies on the card's top edge. No add button: the whole widget opens the Траты tab.
 */
class SpendTodayWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode get() = previewModeFor(WidgetKind.SPEND_TODAY)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideLookPreview(WidgetKind.SPEND_TODAY, { previewSpend(context) }) { data, look ->
            SubTrackGlanceTheme { SpendTodayContent(context, data, look) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideLoadedContent({ SpendDataLoader.load(context) }) { data, prefs ->
            SubTrackGlanceTheme { SpendTodayContent(context, data, prefs.toLook(WidgetKind.SPEND_TODAY)) }
        }
    }
}

@Composable
private fun SpendTodayContent(context: Context, data: SpendSnapshot, look: WidgetLook) {
    val p = widgetPalette(look.bg)
    val size = LocalSize.current
    WidgetRoot(background = p.bg, onClick = spendingAction(context)) {
        if (size.height < 130.dp) DayShort(context, data, look, p) else DayFull(context, data, look, p)
    }
}

private fun caption(context: Context, data: SpendSnapshot): String = when {
    data.todayCount == 0 && data.todayNoAmount > 0 -> context.getString(R.string.widget_no_amount, data.todayNoAmount)
    data.todayCount == 0 -> context.getString(R.string.widget_today_none)
    else -> context.resources.getQuantityString(R.plurals.widget_ops_count, data.todayCount, data.todayCount)
}

/** "Сегодня" and (when it fits) the date, on one line. */
@Composable
private fun DayHeader(context: Context, data: SpendSnapshot, p: WidgetPalette, avail: Dp) {
    val title = context.getString(R.string.widget_today)
    val withDate = roughWidth(title, 13) + 8.dp + roughWidth(data.todayDate, 11) <= avail
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, maxLines = 1, style = textStyle(p.onBg, 13, FontWeight.Bold))
        if (withDate) {
            Spacer(GlanceModifier.width(6.dp))
            Text(text = data.todayDate, maxLines = 1, style = textStyle(p.onBgVariant, 11, FontWeight.Medium))
        }
    }
}

/** One operation inside the card: badge, name + meta on a shared left edge, amount on the right edge. */
@Composable
private fun OpRow(op: DayOp, meta: String, p: WidgetPalette, badge: Dp, showAmount: Boolean, rowH: Dp) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(rowH), verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(op.category, p, badge)
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = op.title, maxLines = 1, style = textStyle(p.onCard, 13, FontWeight.Medium))
            Text(text = meta, maxLines = 1, style = textStyle(p.onCardVariant, 11))
        }
        if (showAmount) {
            Spacer(GlanceModifier.width(8.dp))
            Text(text = op.amount, maxLines = 1, style = textStyle(p.onCard, 13, FontWeight.Bold))
        }
    }
}

@Composable
private fun OpsCard(context: Context, ops: List<DayOp>, p: WidgetPalette, width: Dp, rowH: Dp, modifier: GlanceModifier = GlanceModifier) {
    val badge = 28.dp
    val maxAmount = ops.maxOfOrNull { roughWidth(it.amount, 13) } ?: 0.dp
    val showAmount = width - 20.dp - badge - 8.dp - maxAmount - 8.dp >= 84.dp
    Column(
        modifier = modifier.fillMaxWidth().background(p.card).cornerRadius(20.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ops.forEachIndexed { i, op ->
            val meta = if (i == 0) context.getString(R.string.widget_last_at, op.time) else op.categoryName + " · " + op.time
            OpRow(op, meta, p, badge, showAmount, rowH)
        }
    }
}

/** Short sizes: text on the left; wide ones add the latest-operation card (and the cat) on the right. */
@Composable
private fun DayShort(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val inner = w - 24.dp
    val wide = w >= 300.dp && data.todayOps.isNotEmpty()
    val cat = catSpec(look.cat, sitH = 44.dp, lieH = 29.dp)
    val cardW = if (wide) (inner * 0.5f).coerceAtMost(200.dp) else 0.dp
    val usable = h - 20.dp
    // Wide: stack lying cat above the card when it fits, else put the cat to the right of the card.
    val catStacked = wide && cat != null && cat.h + 6.dp + 48.dp <= usable
    val catSide = wide && cat != null && !catStacked && inner - cardW - cat.w - 20.dp >= roughWidth(data.today, 22)
    // Narrow short sizes: the cat stands at the right edge when the text leaves it room.
    fun underFits(c: CatSpec) = roughWidth(caption(context, data), 12) * 1.25f + c.w + 8.dp <= inner && 18.dp + 34.dp + c.h <= usable
    val catEdge = !wide && cat != null && cat.h <= usable && inner - cat.w - 8.dp >= roughWidth(data.today, 20) + 6.dp &&
        !underFits(cat)
    val textW = inner - (if (wide) cardW + 12.dp else 0.dp) - (if (catSide && cat != null) cat.w + 8.dp else 0.dp) -
        (if (catEdge && cat != null) cat.w + 8.dp else 0.dp)
    val sum = data.today
    val sumSp = fitSp(sum, textW, if (wide) 30 else 26, 18, 0.6f)
    val cap = caption(context, data)
    val catUnderText = !wide && cat != null && underFits(cat)

    Row(
        modifier = GlanceModifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            DayHeader(context, data, p, textW)
            Text(text = sum, maxLines = 1, style = textStyle(p.onBg, sumSp, FontWeight.Bold))
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = cap, maxLines = 1, style = textStyle(p.onBgVariant, 12, FontWeight.Medium))
                if (catUnderText && cat != null) {
                    Spacer(GlanceModifier.defaultWeight())
                    cat.Draw()
                }
            }
        }
        if (catEdge && cat != null) {
            Spacer(GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.Bottom) { cat.Draw() }
        }
        if (wide) {
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.Bottom, horizontalAlignment = Alignment.End) {
                if (catStacked && cat != null) {
                    cat.Draw(GlanceModifier.padding(end = 14.dp))
                }
                Box(modifier = GlanceModifier.width(cardW).height(48.dp)) {
                    OpsCard(context, data.todayOps.take(1), p, cardW, 36.dp)
                }
            }
            if (catSide && cat != null) {
                Spacer(GlanceModifier.width(8.dp))
                Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.Bottom) { cat.Draw() }
            }
        }
    }
}

/** Taller sizes: header, hero, caption, optional 7-day bars, then the cat on the edge of the operations card. */
@Composable
private fun DayFull(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val big = h >= 300.dp
    val inner = w - 24.dp
    val sumSp = fitSp(data.today, inner, if (big) 36 else 30, 22, 0.6f)
    val sumH = (sumSp * 1.25f).dp
    val cap = caption(context, data)
    val cat0 = catSpec(look.cat, sitH = if (big) 56.dp else 46.dp, lieH = if (big) 40.dp else 32.dp)
    val rowH = 40.dp
    val hasOps = data.todayOps.isNotEmpty()
    val fixedTop = 24.dp + 18.dp + sumH + 18.dp // padding + header + hero + caption

    // Budget what is left, in priority order: the cat, the latest operation, the 7-day bars, more operations;
    // whatever is still spare makes the bars taller, so there is never a dead strip in the middle.
    val left = h - fixedTop - 8.dp
    // The cat shrinks to the spare height rather than disappearing (a loaf is 46dp tall at full size).
    val cat = if (cat0 != null && cat0.h > left) fitCatSpec(look.cat, cat0.h, left, inner * 0.6f, 26.dp) else cat0
    val showCat = cat != null
    var budget = left - (cat?.h ?: 0.dp)
    val maxRows = data.todayOps.size.coerceAtMost(4)
    var ops = 0
    var barsH = 0.dp
    if (hasOps && budget >= 12.dp + rowH) {
        ops = 1
        budget -= 12.dp + rowH
    }
    if (budget >= 48.dp) {
        barsH = (budget - 8.dp).coerceAtMost(64.dp)
        budget -= barsH + 8.dp
    }
    while (ops in 1 until maxRows && budget >= rowH) {
        ops++
        budget -= rowH
    }
    if (barsH > 0.dp) barsH = (barsH + budget.coerceAtLeast(0.dp)).coerceAtMost(110.dp)

    Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
        DayHeader(context, data, p, inner)
        Text(text = data.today, maxLines = 1, style = textStyle(p.onBg, sumSp, FontWeight.Bold))
        Text(text = cap, maxLines = 1, style = textStyle(p.onBgVariant, 12, FontWeight.Medium))
        Spacer(GlanceModifier.defaultWeight())
        if (barsH > 0.dp) {
            WeekBars(data.weekBars, barsH, p)
            Spacer(GlanceModifier.height(8.dp))
        }
        if (showCat && cat != null) {
            Row(modifier = GlanceModifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.Bottom) {
                Spacer(GlanceModifier.defaultWeight())
                cat.Draw()
            }
        }
        if (ops > 0) {
            OpsCard(context, data.todayOps.take(ops), p, inner, rowH)
        }
    }
}

/** Seven rounded bars (oldest first), today in the accent colour; the row stretches to the full width. */
@Composable
private fun WeekBars(bars: List<Float>, height: Dp, p: WidgetPalette) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(height), verticalAlignment = Alignment.Bottom) {
        for (i in 0 until 7) {
            val v = bars.getOrElse(i) { 0f }
            val today = i == 6
            Box(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(horizontal = 3.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = GlanceModifier.fillMaxWidth().height((height * v).coerceAtLeast(6.dp))
                        .background(if (today) p.accent else p.card).cornerRadius(6.dp),
                ) {}
            }
        }
    }
}
