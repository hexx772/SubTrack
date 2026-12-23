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
import app.subtrack.R

/**
 * «Траты за месяц» (design F): the month's expense total with a "▲ 12%" chip against the same days of the previous
 * month, and a calendar heat map of the recent weeks (today outlined); a sitting/lying cat on the card edge.
 */
class SpendMonthWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode get() = previewModeFor(WidgetKind.SPEND_MONTH)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideLookPreview(WidgetKind.SPEND_MONTH, { previewSpend(context) }) { data, look ->
            SubTrackGlanceTheme { SpendMonthContent(context, data, look) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideLoadedContent({ SpendDataLoader.load(context) }) { data, prefs ->
            SubTrackGlanceTheme { SpendMonthContent(context, data, prefs.toLook(WidgetKind.SPEND_MONTH)) }
        }
    }
}

@Composable
private fun SpendMonthContent(context: Context, data: SpendSnapshot, look: WidgetLook) {
    val p = widgetPalette(look.bg)
    val h = LocalSize.current.height
    WidgetRoot(background = p.bg, onClick = spendingAction(context)) {
        if (h < 130.dp) MonthShort(context, data, look, p) else MonthHeat(context, data, look, p)
    }
}

private fun deltaChip(context: Context, data: SpendSnapshot, p: WidgetPalette): Triple<String, ColorProviderPair, Unit>? {
    val d = data.deltaPercent ?: return null
    if (d == 0) return null
    val arrow = if (d > 0) "▲" else "▼"
    val text = context.getString(R.string.widget_delta_short, arrow, kotlin.math.abs(d))
    val colors = if (d > 0) ColorProviderPair(p.negContainer, p.onNegContainer) else ColorProviderPair(p.posContainer, p.onPosContainer)
    return Triple(text, colors, Unit)
}

private class ColorProviderPair(val bg: androidx.glance.unit.ColorProvider, val fg: androidx.glance.unit.ColorProvider)

/** One-row sizes: label, hero and chip on the left; the cat beside the chip (narrow) or on the right (wide). */
@Composable
private fun MonthShort(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val padV = 10.dp
    val inner = w - 24.dp
    val label = context.getString(R.string.widget_spent_for, data.monthTitle.lowercase())
    val chip = deltaChip(context, data, p)
    val chipW = if (chip != null) roughWidth(chip.first, 12) + 20.dp else 0.dp

    val wide = w >= 300.dp
    val cat = catSpec(look.cat, sitH = if (wide) 52.dp else 44.dp, lieH = if (wide) 36.dp else 30.dp)
    val textH = 18.dp + 30.dp
    // Wide: the cat stands on the right edge. Narrow: it shares the bottom row with the chip.
    val catRight = wide && cat != null && inner - cat.w - 12.dp >= roughWidth(data.expenseTotal, 24)
    val catBeside = !catRight && cat != null && inner >= chipW + cat.w + 8.dp && textH + maxOf(if (chip != null) 24.dp else 0.dp, cat.h) <= h - padV * 2
    val heroAvail = inner - (if (catRight && cat != null) cat.w + 12.dp else 0.dp)
    val heroSp = fitSp(data.expenseTotal, heroAvail, if (wide) 30 else 26, 18, 0.6f)

    Row(
        modifier = GlanceModifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = padV, bottom = padV),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, maxLines = 1, style = textStyle(p.onBg, 13, FontWeight.Bold))
            Text(text = data.expenseTotal, maxLines = 1, style = textStyle(p.onBg, heroSp, FontWeight.Bold))
            if (chip != null || catBeside) {
                Spacer(GlanceModifier.height(4.dp))
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (chip != null) Chip(chip.first, chip.second.bg, chip.second.fg)
                    if (catBeside && cat != null) {
                        Spacer(GlanceModifier.defaultWeight())
                        cat.Draw()
                    }
                }
            }
        }
        if (catRight && cat != null) {
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.Bottom) { cat.Draw() }
        }
    }
}

/** Header (label, hero, chip, cat on the card edge) above a heat-map card. */
@Composable
private fun MonthHeat(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val big = h >= 300.dp
    val inner = w - 24.dp
    val label = context.getString(R.string.widget_spent_for, data.monthTitle.lowercase())
    val chip = deltaChip(context, data, p)
    val chipW = if (chip != null) roughWidth(chip.first, 12) + 20.dp else 0.dp
    val cat = catSpec(look.cat, sitH = if (big) 56.dp else 46.dp, lieH = if (big) 38.dp else 32.dp)

    val heroMax = if (w >= 300.dp) 28 else 24
    // Wide: label / (hero + chip) on the left, cat right. Narrow: label, hero, then chip + cat share a row.
    val wideHeader = inner - (cat?.w ?: 0.dp) - 8.dp >= roughWidth(data.expenseTotal, heroMax) + 8.dp + chipW
    val heroSp = fitSp(data.expenseTotal, if (wideHeader) inner - (cat?.w ?: 0.dp) - chipW - 16.dp else inner, heroMax, 18, 0.6f)
    val heroH = (heroSp * 1.25f).dp
    val headerH = if (wideHeader) maxOf(18.dp + heroH + 2.dp, cat?.h ?: 0.dp)
    else 18.dp + heroH + 4.dp + maxOf(if (chip != null) 24.dp else 0.dp, cat?.h ?: 0.dp)

    // Heat card geometry: cells keep a sensible height; spare height on tall widgets goes to two stat tiles.
    val cardH = h - 24.dp - headerH - 4.dp
    val body = cardH - 20.dp - 18.dp
    val minRow = 22.dp
    val maxRow = 38.dp
    val tileH = 52.dp
    var rows = (body.value / (minRow.value)).toInt().coerceIn(0, SpendSnapshot.HEAT_WEEKS)
    var footer = false
    var tiles = false
    if (rows >= 3 && body - 18.dp >= minRow * 3) {
        footer = true
        rows = ((body - 18.dp).value / minRow.value).toInt().coerceIn(3, SpendSnapshot.HEAT_WEEKS)
    }
    val footerH = if (footer) 18.dp else 0.dp
    // Spare height beyond comfortably tall cells becomes two stat tiles.
    if (rows == SpendSnapshot.HEAT_WEEKS && body - footerH - maxRow * rows >= tileH + 8.dp) tiles = true
    val rowsArea = body - footerH - (if (tiles) tileH + 8.dp else 0.dp)
    val rowH = if (rows > 0) (rowsArea / rows).coerceIn(minRow, maxRow) else minRow
    val showCard = rows >= 1

    Column(modifier = GlanceModifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
        if (wideHeader) {
            Row(modifier = GlanceModifier.fillMaxWidth().height(headerH), verticalAlignment = Alignment.Bottom) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(text = label, maxLines = 1, style = textStyle(p.onBg, 13, FontWeight.Bold))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = data.expenseTotal, maxLines = 1, style = textStyle(p.onBg, heroSp, FontWeight.Bold))
                        if (chip != null) {
                            Spacer(GlanceModifier.width(8.dp))
                            Chip(chip.first, chip.second.bg, chip.second.fg)
                        }
                    }
                }
                if (cat != null) cat.Draw()
            }
        } else {
            Column(modifier = GlanceModifier.fillMaxWidth().height(headerH)) {
                Text(text = label, maxLines = 1, style = textStyle(p.onBg, 13, FontWeight.Bold))
                Text(text = data.expenseTotal, maxLines = 1, style = textStyle(p.onBg, heroSp, FontWeight.Bold))
                Spacer(GlanceModifier.height(4.dp))
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Box(modifier = GlanceModifier.defaultWeight().padding(bottom = 0.dp)) {
                        if (chip != null) Chip(chip.first, chip.second.bg, chip.second.fg)
                    }
                    if (cat != null) cat.Draw()
                }
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        if (showCard) {
            HeatCard(context, data, p, rows, rowH, footer, tiles, tileH, w >= 350.dp, GlanceModifier.defaultWeight().fillMaxWidth())
        } else {
            Spacer(GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun HeatCard(
    context: Context,
    data: SpendSnapshot,
    p: WidgetPalette,
    rows: Int,
    rowH: Dp,
    footer: Boolean,
    tiles: Boolean,
    tileH: Dp,
    legend: Boolean,
    modifier: GlanceModifier,
) {
    val first = SpendSnapshot.HEAT_WEEKS - rows
    Column(modifier = modifier.background(p.card).cornerRadius(20.dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until 7) {
                Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                    Text(text = data.weekdayLabels.getOrElse(i) { "" }, maxLines = 1, style = textStyle(p.onCardVariant, 11, FontWeight.Medium))
                }
            }
        }
        for (wk in first until SpendSnapshot.HEAT_WEEKS) {
            // The row stretches with the widget; the cell keeps its height and sits in the middle.
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                for (d in 0 until 7) {
                    val idx = wk * 7 + d
                    Box(
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(modifier = GlanceModifier.fillMaxWidth().height(rowH - 4.dp)) {
                            HeatCell(data.heat.getOrElse(idx) { -1 }, idx == data.heatToday, p)
                        }
                    }
                }
            }
        }
        if (tiles) {
            Row(modifier = GlanceModifier.fillMaxWidth().height(tileH).padding(bottom = 6.dp)) {
                StatTile(context.getString(R.string.widget_today), data.today, p, GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(8.dp))
                StatTile(context.getString(R.string.widget_week_label), data.weekTotal, p, GlanceModifier.defaultWeight())
            }
        }
        if (footer) {
            Row(modifier = GlanceModifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.Bottom) {
                val weeks = context.resources.getQuantityString(R.plurals.widget_weeks_n, rows, rows)
                val note = context.getString(R.string.widget_heat_today)
                Text(
                    text = if (legend) "$weeks · $note" else note,
                    maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                    style = textStyle(p.onCardVariant, 11, FontWeight.Medium),
                )
                if (legend) {
                    Text(text = context.getString(R.string.widget_heat_less), maxLines = 1, style = textStyle(p.onCardVariant, 11))
                    Spacer(GlanceModifier.width(4.dp))
                    for (lv in 1..4) {
                        Box(modifier = GlanceModifier.size(10.dp).padding(end = 1.dp, start = 1.dp)) { TintCell(intensityAlpha(lv), p.accent) }
                    }
                    Spacer(GlanceModifier.width(4.dp))
                    Text(text = context.getString(R.string.widget_heat_more), maxLines = 1, style = textStyle(p.onCardVariant, 11))
                }
            }
        }
    }
}

@Composable
private fun HeatCell(level: Int, today: Boolean, p: WidgetPalette) {
    when {
        level < 0 -> Box(modifier = GlanceModifier.fillMaxSize().background(p.line).cornerRadius(7.dp).padding(1.dp)) {
            Box(modifier = GlanceModifier.fillMaxSize().background(p.card).cornerRadius(6.dp)) {}
        }
        today -> Box(modifier = GlanceModifier.fillMaxSize().background(p.onCard).cornerRadius(7.dp).padding(2.dp)) {
            Box(modifier = GlanceModifier.fillMaxSize().background(p.card).cornerRadius(5.dp)) {
                TintCell(intensityAlpha(level), p.accent)
            }
        }
        else -> TintCell(intensityAlpha(level), p.accent)
    }
}

@Composable
private fun StatTile(label: String, value: String, p: WidgetPalette, modifier: GlanceModifier) {
    Column(
        modifier = modifier.fillMaxHeight().background(p.bg).cornerRadius(14.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, maxLines = 1, style = textStyle(p.onBgVariant, 11, FontWeight.Medium))
        Text(text = value, maxLines = 1, style = textStyle(p.onBg, 16, FontWeight.Bold))
    }
}
