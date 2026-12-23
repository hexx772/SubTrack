package app.subtrack.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.subtrack.R

/**
 * «Последние операции» (design F): operations grouped by day (Сегодня / Вчера) with day subtotals on a card, the −/+
 * buttons at the bottom and a lying cat on the bottom edge.
 */
class RecentTxWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode get() = previewModeFor(WidgetKind.RECENT)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideLookPreview(WidgetKind.RECENT, { previewSpend(context) }) { data, look ->
            SubTrackGlanceTheme { RecentContent(context, data, look) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideLoadedContent({ SpendDataLoader.load(context) }) { data, prefs ->
            SubTrackGlanceTheme { RecentContent(context, data, prefs.toLook(WidgetKind.RECENT)) }
        }
    }
}

private val RowH = 38.dp
private val DayH = 20.dp
private val GroupGap = 9.dp

private class Group(val label: String, val sum: DaySum?, val rows: List<SpendTxRow>)

private fun groupByDay(data: SpendSnapshot, maxRowsTotal: Int, room: Dp): List<Group> {
    val out = ArrayList<Group>()
    var used = 0.dp
    var count = 0
    var lastDay = Long.MIN_VALUE
    var cur: ArrayList<SpendTxRow>? = null
    var curRowsInGroup = 0
    for (r in data.recent) {
        if (count >= maxRowsTotal) break
        val newDay = r.epochDay != lastDay
        val need = RowH + (if (newDay) DayH + (if (out.isNotEmpty() || cur != null) GroupGap else 0.dp) else 0.dp)
        if (used + need > room || (!newDay && curRowsInGroup >= 8)) break
        if (newDay) {
            cur = ArrayList()
            out += Group(r.dayLabel, data.daySums[r.epochDay], cur)
            lastDay = r.epochDay
            curRowsInGroup = 0
        }
        cur!!.add(r)
        curRowsInGroup++
        used += need
        count++
    }
    return out
}

@Composable
private fun RecentContent(context: Context, data: SpendSnapshot, look: WidgetLook) {
    val p = widgetPalette(look.bg)
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val inner = w - 24.dp
    val big = h >= 340.dp
    val buttons = if (data.trackIncome) 2 else 1
    val btn = 36.dp
    val buttonsW = btn * buttons + 8.dp * (buttons - 1)
    val cat0 = catSpec(look.cat, sitH = 46.dp, lieH = if (big) 38.dp else 32.dp)
    // Cat placement: beside the buttons when it fits, otherwise on its own row above them when the height allows,
    // otherwise shrunk to the room beside the buttons (never dropped).
    val roomW = inner - buttonsW - 12.dp
    val fitsBeside = cat0 != null && roomW >= cat0.w
    val ownRow = cat0 != null && !fitsBeside && h >= 300.dp
    val cat = if (cat0 != null && !fitsBeside && !ownRow) {
        fitCatSpec(look.cat, if (look.cat.sitting) 46.dp else 32.dp, 44.dp, roomW, 26.dp)
    } else cat0
    val sameRow = cat != null && !ownRow
    val barH = if (sameRow && cat != null) maxOf(btn, cat.h) else btn
    val catRowH = if (ownRow && cat != null) cat.h else 0.dp

    val headerH = 28.dp
    val narrow = inner - 28.dp < 200.dp
    val cardRoom = h - 24.dp - headerH - 8.dp - 6.dp - barH - catRowH - 4.dp
    val listRoom = cardRoom - 14.dp
    val empty = data.recent.isEmpty()
    val groups = if (empty) emptyList() else groupByDay(data, 24, listRoom)
    val shownRows = groups.sumOf { it.rows.size }

    val longTitle = context.getString(R.string.widget_recent_title)
    val title = if (roughWidth(longTitle, 16) + 110.dp <= inner) longTitle else context.getString(R.string.widget_ops_title)
    val chipText = if (shownRows > 0) context.resources.getQuantityString(R.plurals.widget_ops_days, groups.size, shownRows, groups.size) else null
    val showChip = chipText != null && roughWidth(title, 16) + roughWidth(chipText, 12) + 20.dp + 16.dp <= inner

    WidgetRoot(background = p.bg, onClick = spendingAction(context)) {
        Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
            Row(modifier = GlanceModifier.fillMaxWidth().height(headerH), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title, maxLines = 1, modifier = GlanceModifier.defaultWeight().padding(start = 4.dp),
                    style = textStyle(p.onBg, 16, FontWeight.Bold),
                )
                if (showChip && chipText != null) Chip(chipText, p.card, p.onCard)
            }
            Spacer(GlanceModifier.height(8.dp))
            if (empty) {
                RecentEmpty(context, look, p, GlanceModifier.defaultWeight().fillMaxWidth())
            } else if (groups.isEmpty()) {
                Spacer(GlanceModifier.defaultWeight())
            } else {
                Column(
                    modifier = GlanceModifier.defaultWeight().fillMaxWidth().background(p.card).cornerRadius(20.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    groups.forEachIndexed { gi, g ->
                        Column(modifier = GlanceModifier.fillMaxWidth()) {
                            if (gi > 0) {
                                Spacer(GlanceModifier.height(4.dp))
                                Box(modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(p.bg)) {}
                                Spacer(GlanceModifier.height(4.dp))
                            }
                            DayRow(g, p)
                            g.rows.forEach { RecentRow(context, it, p, narrow) }
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            if (ownRow && cat != null) {
                Row(modifier = GlanceModifier.fillMaxWidth().padding(end = 8.dp)) {
                    Spacer(GlanceModifier.defaultWeight())
                    cat.Draw()
                }
            }
            Row(modifier = GlanceModifier.fillMaxWidth().height(barH), verticalAlignment = Alignment.Bottom) {
                Column(modifier = GlanceModifier.height(barH), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundIconButton(
                            context, R.drawable.widget_ic_remove, context.getString(R.string.widget_add_expense_cd),
                            addTxAction(context, "EXPENSE"), p.card, p.onCard, btn,
                        )
                        if (data.trackIncome) {
                            Spacer(GlanceModifier.width(8.dp))
                            RoundIconButton(
                                context, R.drawable.widget_ic_add, context.getString(R.string.widget_add_income_cd),
                                addTxAction(context, "INCOME"), p.accent, p.onAccent, btn,
                            )
                        }
                    }
                }
                if (sameRow && cat != null) {
                    Spacer(GlanceModifier.defaultWeight())
                    cat.Draw(GlanceModifier.padding(end = 8.dp))
                }
            }
        }
    }
}

/** "СЕГОДНЯ" left (same edge as the row badges), the day's net sum right (same edge as the row amounts). */
@Composable
private fun DayRow(g: Group, p: WidgetPalette) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(DayH), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = g.label.uppercase(), maxLines = 1, modifier = GlanceModifier.defaultWeight(),
            style = textStyle(p.onCardVariant, 11, FontWeight.Bold),
        )
        if (g.sum != null) {
            Text(
                text = g.sum.text, maxLines = 1,
                style = textStyle(if (g.sum.positive) p.positive else p.onCardVariant, 11, FontWeight.Bold),
            )
        }
    }
}

/**
 * Badge | name over category · time | amount over "≈ converted". Both text blocks have two lines of the same sizes,
 * so the name and the amount share a baseline, as do the meta line and the converted line.
 */
@Composable
private fun RecentRow(context: Context, row: SpendTxRow, p: WidgetPalette, narrow: Boolean) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(RowH).clickable(transactionAction(context, row.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(row.category, p, if (narrow) 28.dp else 30.dp)
        Spacer(GlanceModifier.width(if (narrow) 8.dp else 10.dp))
        if (narrow) {
            // Narrow card: the name keeps the whole width, the amount sits under it (same left edge).
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(text = row.title, maxLines = 1, style = textStyle(p.onCard, 14, FontWeight.Medium))
                Text(
                    text = row.amount, maxLines = 1,
                    style = textStyle(if (row.income) p.positive else p.onCardVariant, 12, FontWeight.Bold),
                )
            }
        } else {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(text = row.title, maxLines = 1, style = textStyle(p.onCard, 14, FontWeight.Medium))
                Text(text = row.subtitle, maxLines = 1, style = textStyle(p.onCardVariant, 11))
            }
            Spacer(GlanceModifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = row.amount, maxLines = 1,
                    style = textStyle(if (row.income) p.positive else p.onCard, 14, FontWeight.Bold),
                )
                Text(text = row.converted ?: " ", maxLines = 1, style = textStyle(p.onCardVariant, 11))
            }
        }
    }
}

@Composable
private fun RecentEmpty(context: Context, look: WidgetLook, p: WidgetPalette, modifier: GlanceModifier) {
    val size = LocalSize.current
    val cat = catSpec(look.cat, sitH = 50.dp, lieH = 36.dp)
    Column(
        modifier = modifier.background(p.card).cornerRadius(20.dp).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (cat != null && size.height >= 230.dp) {
            cat.Draw()
            Spacer(GlanceModifier.height(8.dp))
        }
        Text(
            text = context.getString(R.string.widget_recent_empty),
            maxLines = 4,
            style = TextStyle(color = p.onCard, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
        )
    }
}
