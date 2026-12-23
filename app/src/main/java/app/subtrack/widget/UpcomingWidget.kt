package app.subtrack.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
import androidx.glance.layout.ColumnScope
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

class UpcomingWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode get() = previewModeFor(WidgetKind.UPCOMING)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideLookPreview(WidgetKind.UPCOMING, { previewSnapshot(context) }) { data, look ->
            SubTrackGlanceTheme { UpcomingContent(context, data, look) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideSnapshotContent(context) { data, prefs ->
            SubTrackGlanceTheme { UpcomingContent(context, data, prefs.toLook(WidgetKind.UPCOMING)) }
        }
    }
}

private val RowH = 44.dp
private val RowGap = 5.dp
private val CircleD = 38.dp
private val HeaderH = 28.dp

@Composable
private fun UpcomingContent(context: Context, data: WidgetSnapshot, look: WidgetLook) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val p = widgetPalette(look.bg)
    val empty = data.upcoming.isEmpty()
    val padH = 12.dp
    val padTop = 12.dp

    // Footer = "until <date>" on the left + the cat lying on the very bottom edge on the right.
    val catH = (h * 0.14f).coerceIn(40.dp, 52.dp)
    val textRoom = if (w < 200.dp) 70.dp else 88.dp
    // On narrow lists the cat shrinks (never below a recognisable size) instead of being dropped.
    val catNominal = minOf(
        catWidthForHeight(look.cat, catH, 120.dp),
        catNominalForDrawnWidth(look.cat, w - padH * 2 - 8.dp - textRoom),
    )
    val showCat = !empty && h >= 140.dp && look.cat != WidgetCat.NONE && catNominal >= 40.dp
    val showFooter = !empty && h >= 140.dp
    val footerH = if (showCat) maxOf(catHeight(look.cat, catNominal), 30.dp) else 30.dp
    val bottomPad = if (showFooter) 0.dp else 12.dp
    val room = h - padTop - HeaderH - 8.dp - bottomPad - (if (showFooter) footerH + 8.dp else 0.dp)
    val rowCount = ((room + RowGap).value / (RowH + RowGap).value).toInt().coerceIn(1, 10)
    val rows = data.upcoming.take(rowCount)
    // Stretch the rows to use the whole list area (no dead strip above the footer).
    val rowHd = (((room + RowGap).value / rows.size.coerceAtLeast(1)) - RowGap.value).dp.coerceIn(RowH, 60.dp)

    WidgetRoot(background = p.bg, onClick = openAppAction(context)) {
        Column(modifier = GlanceModifier.fillMaxSize().padding(start = padH, end = padH, top = padTop, bottom = bottomPad)) {
            Row(modifier = GlanceModifier.fillMaxWidth().height(HeaderH), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = context.getString(R.string.widget_upcoming_title),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight().padding(start = 4.dp),
                    style = textStyle(p.onBg, WD.BODY, FontWeight.Bold),
                )
                val sum = rows.sumOf { it.baseValue }
                if (!empty && sum > 0.0) {
                    Box(
                        modifier = GlanceModifier.height(24.dp).background(p.tag).cornerRadius(12.dp).padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = WidgetDataLoader.heroMoney(sum, data.baseCurrency),
                            maxLines = 1,
                            style = textStyle(p.onTag, WD.CAPTION, FontWeight.Medium),
                        )
                    }
                }
            }
            Spacer(GlanceModifier.height(8.dp))

            if (empty) {
                EmptyState(context, look, p)
            } else {
                Column(modifier = GlanceModifier.fillMaxWidth()) {
                    // Glance containers take at most 10 children, so every gap + row pair is one child.
                    rows.forEachIndexed { i, row ->
                      Column(modifier = GlanceModifier.fillMaxWidth()) {
                        if (i > 0 && w >= 190.dp) {
                            // Timeline hairline in the gap between two date circles.
                            Row(modifier = GlanceModifier.fillMaxWidth().height(RowGap)) {
                                Spacer(GlanceModifier.width(CircleD / 2 - 1.dp))
                                Box(modifier = GlanceModifier.width(2.dp).fillMaxHeight().background(p.line)) {}
                            }
                        }
                        UpcomingRow(context, row, p, rowHd, highlight = i == 0, compact = w < 190.dp)
                      }
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                if (showFooter) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth().height(footerH).padding(start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = context.getString(R.string.widget_until, rows.last().dateText),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight().padding(bottom = if (showCat) 12.dp else 8.dp),
                            style = textStyle(p.onBgVariant, WD.CAPTION, FontWeight.Medium),
                        )
                        if (showCat) CatImage(look.cat, catNominal)
                    }
                }
            }
        }
    }
}

@Composable
private fun DateCircle(row: WidgetRow, p: WidgetPalette, highlight: Boolean) {
    val bg = if (highlight) p.tag else p.inset
    val fg = if (highlight) p.onTag else p.onBg
    Box(
        modifier = GlanceModifier.size(CircleD).background(bg).cornerRadius(CircleD / 2),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = row.dayNum, maxLines = 1, style = textStyle(fg, WD.BODY, FontWeight.Bold))
            Text(text = row.monthShort, maxLines = 1, style = textStyle(if (highlight) p.onTag else p.onBgVariant, 9, FontWeight.Medium))
        }
    }
}

@Composable
private fun UpcomingRow(context: Context, row: WidgetRow, p: WidgetPalette, rowH: androidx.compose.ui.unit.Dp, highlight: Boolean, compact: Boolean) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(rowH).clickable(detailAction(context, row.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Very narrow lists: the date circle and the avatar give way to the name and the amount.
        if (!compact) {
            DateCircle(row, p, highlight)
            Spacer(GlanceModifier.width(8.dp))
        }
        Row(
            modifier = GlanceModifier
                .defaultWeight()
                .fillMaxHeight()
                .background(p.inset)
                .cornerRadius(16.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!compact) {
                LetterAvatar(row.letter, row.letter.firstOrNull()?.code ?: 0, p, 26.dp, 11)
                Spacer(GlanceModifier.width(8.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(text = row.name, maxLines = 1, style = textStyle(p.onBg, 13, FontWeight.Medium))
                Text(text = row.inDaysText, maxLines = 1, style = textStyle(p.onBgVariant, 10, FontWeight.Medium))
            }
            Spacer(GlanceModifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(text = row.amount, maxLines = 1, style = textStyle(p.onBg, 13, FontWeight.Bold))
                if (row.converted != null) {
                    Text(text = row.converted, maxLines = 1, style = textStyle(p.onBgVariant, 10, FontWeight.Medium))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.EmptyState(context: Context, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val catW = when {
        look.cat == WidgetCat.NONE -> null
        size.height >= 200.dp -> (size.width * 0.45f).coerceIn(80.dp, 150.dp) / look.cat.heightFactor
        size.height >= 140.dp -> 72.dp / look.cat.heightFactor
        else -> null
    }
    Column(
        modifier = GlanceModifier.defaultWeight().fillMaxWidth().clickable(addAction(context)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (catW != null) {
            CatImage(look.cat, catW)
            Spacer(GlanceModifier.height(8.dp))
        }
        Text(
            text = context.getString(R.string.widget_empty_upcoming),
            maxLines = 2,
            style = textStyle(p.onBg, WD.BODY, FontWeight.Medium),
        )
        Spacer(GlanceModifier.height(WD.S))
        Box(
            modifier = GlanceModifier
                .height(WD.ButtonH)
                .background(p.accent)
                .cornerRadius(WD.ButtonH / 2)
                .padding(horizontal = WD.L),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = context.getString(R.string.widget_add_subscription),
                maxLines = 1,
                style = textStyle(p.onAccent, WD.LABEL + 1, FontWeight.Medium),
            )
        }
    }
}
