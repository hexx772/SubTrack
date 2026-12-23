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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import app.subtrack.R

/**
 * «Доходы и расходы» (design D): a ring (green = kept, red = spent; the centre shows the kept percentage), the two
 * sums and the month balance; a sitting cat in the corner.
 */
class CashflowWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode get() = previewModeFor(WidgetKind.CASHFLOW)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideLookPreview(WidgetKind.CASHFLOW, { previewSpend(context) }) { data, look ->
            SubTrackGlanceTheme { CashflowContent(context, data, look) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideLoadedContent({ SpendDataLoader.load(context) }) { data, prefs ->
            SubTrackGlanceTheme { CashflowContent(context, data, prefs.toLook(WidgetKind.CASHFLOW)) }
        }
    }
}

@Composable
private fun CashflowContent(context: Context, data: SpendSnapshot, look: WidgetLook) {
    val p = widgetPalette(look.bg)
    val size = LocalSize.current
    WidgetRoot(background = p.bg, onClick = spendingAction(context)) {
        when {
            !data.trackIncome -> CashflowNoIncome(context, data, look, p)
            size.width >= 300.dp -> CashflowWide(context, data, look, p)
            else -> CashflowStacked(context, data, look, p)
        }
    }
}

@Composable
private fun Dot(color: ColorProvider) {
    Box(modifier = GlanceModifier.size(8.dp).background(color).cornerRadius(4.dp)) {}
}

/** Dot + label above the amount (same left edge). */
@Composable
private fun FlowStat(label: String, amount: String, dot: ColorProvider, p: WidgetPalette, amountSp: Int) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(dot)
            Spacer(GlanceModifier.width(5.dp))
            Text(text = label, maxLines = 1, style = textStyle(p.onBgVariant, 11, FontWeight.Medium))
        }
        Text(text = amount, maxLines = 1, style = textStyle(p.onBg, amountSp, FontWeight.Bold))
    }
}

/** Dot + amount only (short cards): the dot colour says what the amount is. */
@Composable
private fun FlowDot(amount: String, dot: ColorProvider, p: WidgetPalette, amountSp: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(dot)
        Spacer(GlanceModifier.width(5.dp))
        Text(text = amount, maxLines = 1, style = textStyle(p.onBg, amountSp, FontWeight.Bold))
    }
}

/** Dot + label on the left, amount on the right edge of the column. */
@Composable
private fun FlowLine(label: String, amount: String, dot: ColorProvider, p: WidgetPalette) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Dot(dot)
        Spacer(GlanceModifier.width(5.dp))
        Text(text = label, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = textStyle(p.onBgVariant, 12, FontWeight.Medium))
        Text(text = amount, maxLines = 1, style = textStyle(p.onBg, 14, FontWeight.Bold))
    }
}

private fun balanceColor(look: WidgetLook, data: SpendSnapshot, p: WidgetPalette): ColorProvider =
    if (look.bg == WidgetBg.TONAL) p.onBg else if (data.balancePositive) p.positive else p.negative

private fun monthLabel(context: Context, data: SpendSnapshot): String =
    context.getString(R.string.widget_balance_cap) + " · " + data.monthTitle.lowercase()

/** Narrow / compact: label row (cat on the right), balance, then ring + the two sums. */
@Composable
private fun CashflowStacked(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val inner = w - 24.dp
    val big = h >= 300.dp
    val amtSp = if (inner < 150.dp) 12 else 14
    val amtW = maxOf(roughWidth(data.incomeText, amtSp), roughWidth(data.expenseText, amtSp)) + 4.dp
    val balSp = fitSp(data.balanceText, inner, if (big) 30 else 24, 20, 0.6f)
    val balH = (balSp * 1.25f).dp
    // Short cards: the ring gives way so that label row (with the cat, at least 30dp), balance and ring all fit.
    val ringMaxH = h - 24.dp - 30.dp - balH - 8.dp
    val ring = minOf((inner - amtW - 14.dp).coerceIn(46.dp, if (big) 128.dp else 96.dp), ringMaxH).coerceAtLeast(44.dp)
    val ringBlockH = ring

    val needBase = 24.dp + 18.dp + balH + 8.dp + ringBlockH
    // The cat gets its own row beside the label and shrinks to the spare height instead of being dropped.
    val spare = h - (needBase - 18.dp)
    val preferH = if (look.cat.sitting) (if (big) 56.dp else 46.dp) else (if (big) 40.dp else 32.dp)
    val cat = fitCatSpec(look.cat, preferH, spare, inner * 0.5f, 26.dp)
    val catShown = cat != null
    val topH = if (catShown && cat != null) cat.h else 18.dp
    // Narrow but tall: a bigger ring above the sums instead of a small one beside them.
    val ringBig = (inner * 0.5f).coerceIn(64.dp, if (big) 120.dp else 92.dp)
    val ringBelow = ring < 72.dp && h - 24.dp - topH - balH - 8.dp >= ringBig + 8.dp + 18.dp * 2 + 4.dp

    Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth().height(topH), verticalAlignment = Alignment.Top) {
            Text(
                text = if (roughWidth(monthLabel(context, data), 12) <= inner - (cat?.w ?: 0.dp) - 8.dp) monthLabel(context, data)
                else data.monthTitle,
                maxLines = 1, modifier = GlanceModifier.defaultWeight().padding(top = 2.dp),
                style = textStyle(p.onBgVariant, 12, FontWeight.Bold),
            )
            if (catShown && cat != null) cat.Draw()
        }
        Text(text = data.balanceText, maxLines = 1, style = textStyle(balanceColor(look, data, p), balSp, FontWeight.Bold))
        Spacer(GlanceModifier.defaultWeight())
        if (ringBelow) {
            // Too narrow for ring + sums side by side: ring on top (centred), the two sums as full-width lines below.
            Box(modifier = GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SplitRing(ringBig, data.savedPercent, data.hasFlow, p, data.savedPercent.toString() + "%", 18)
            }
            Spacer(GlanceModifier.height(8.dp))
            FlowLine(context.getString(R.string.widget_came_in), data.incomeText, p.positive, p)
            Spacer(GlanceModifier.height(4.dp))
            FlowLine(context.getString(R.string.widget_went_out), data.expenseText, p.negative, p)
        } else {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SplitRing(ring, data.savedPercent, data.hasFlow, p, data.savedPercent.toString() + "%", if (ring >= 80.dp) 17 else 14)
                Spacer(GlanceModifier.width(12.dp))
                Column(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    if (h < 200.dp) {
                        FlowDot(data.incomeText, p.positive, p, amtSp)
                        Spacer(GlanceModifier.height(8.dp))
                        FlowDot(data.expenseText, p.negative, p, amtSp)
                    } else {
                        FlowStat(context.getString(R.string.widget_came_in), data.incomeText, p.positive, p, amtSp)
                        Spacer(GlanceModifier.height(if (ring >= 80.dp) 12.dp else 8.dp))
                        FlowStat(context.getString(R.string.widget_went_out), data.expenseText, p.negative, p, amtSp)
                    }
                }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
    }
}

/** Wide: ring on the left, label / balance / the two sums in the middle, the cat on the right edge. */
@Composable
private fun CashflowWide(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val big = h >= 300.dp
    val cat = catSpec(look.cat, sitH = if (big) 60.dp else 48.dp, lieH = if (big) 44.dp else 34.dp)
    val ring = (h - 40.dp).coerceIn(64.dp, if (big) 136.dp else 112.dp)
    val inner = w - 24.dp
    // Tall enough: the cat rests on the bottom-right corner below the (vertically centred) text block.
    val overlay = cat != null && (h - 24.dp - 104.dp) / 2 >= cat.h
    val catW = if (overlay) 0.dp else (cat?.w ?: 0.dp)
    val midW = inner - ring - 12.dp - catW - (if (cat != null && !overlay) 8.dp else 0.dp)
    val balSp = fitSp(data.balanceText, midW, if (big) 30 else 26, 20, 0.6f)

    Box(modifier = GlanceModifier.fillMaxSize()) {
        Row(
            modifier = GlanceModifier.fillMaxSize().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SplitRing(ring, data.savedPercent, data.hasFlow, p, data.savedPercent.toString() + "%", if (ring >= 90.dp) 20 else 16)
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = monthLabel(context, data), maxLines = 1, style = textStyle(p.onBgVariant, 12, FontWeight.Bold))
                Text(text = data.balanceText, maxLines = 1, style = textStyle(balanceColor(look, data, p), balSp, FontWeight.Bold))
                Spacer(GlanceModifier.height(if (h >= 130.dp) 10.dp else 4.dp))
                val amtW = maxOf(roughWidth(data.incomeText, 14), roughWidth(data.expenseText, 14)) + 6.dp
                if (midW >= amtW * 2 + 12.dp) {
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        Box(modifier = GlanceModifier.defaultWeight()) {
                            FlowStat(context.getString(R.string.widget_came_in), data.incomeText, p.positive, p, 14)
                        }
                        Box(modifier = GlanceModifier.defaultWeight()) {
                            FlowStat(context.getString(R.string.widget_went_out), data.expenseText, p.negative, p, 14)
                        }
                    }
                } else {
                    FlowLine(context.getString(R.string.widget_came_in), data.incomeText, p.positive, p)
                    Spacer(GlanceModifier.height(if (h >= 130.dp) 6.dp else 2.dp))
                    FlowLine(context.getString(R.string.widget_went_out), data.expenseText, p.negative, p)
                }
            }
            if (cat != null && !overlay) {
                Spacer(GlanceModifier.width(8.dp))
                Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.Bottom) { cat.Draw() }
            }
        }
        if (cat != null && overlay) {
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(end = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Bottom, horizontalAlignment = Alignment.End,
            ) { cat.Draw() }
        }
    }
}

/** Income tracking is off: just the month's spending. */
@Composable
private fun CashflowNoIncome(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val inner = size.width - 24.dp
    val cat = catSpec(look.cat)
    val showCat = cat != null && size.height >= 130.dp
    Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(
                text = context.getString(R.string.widget_went_out) + " · " + data.monthTitle.lowercase(),
                maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                style = textStyle(p.onBgVariant, 12, FontWeight.Bold),
            )
            if (showCat && cat != null) cat.Draw()
        }
        Text(
            text = data.expenseText, maxLines = 1,
            style = textStyle(p.onBg, fitSp(data.expenseText, inner, 30, 20, 0.6f), FontWeight.Bold),
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(text = context.getString(R.string.widget_income_off), maxLines = 1, style = textStyle(p.onBgVariant, 12))
    }
}
