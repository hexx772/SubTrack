package app.subtrack.widget

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.subtrack.R
import kotlin.math.ceil

/**
 * «Категории» (design E): a ranking of the month's top categories (icon, name, bar, amount) on a card; the cat lies on
 * the card's top edge.
 */
class CategoriesWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode get() = previewModeFor(WidgetKind.CATEGORIES)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideLookPreview(WidgetKind.CATEGORIES, { previewSpend(context) }) { data, look ->
            SubTrackGlanceTheme { CategoriesContent(context, data, look) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideLoadedContent({ SpendDataLoader.load(context) }) { data, prefs ->
            SubTrackGlanceTheme { CategoriesContent(context, data, prefs.toLook(WidgetKind.CATEGORIES)) }
        }
    }
}

@Composable
private fun CategoriesContent(context: Context, data: SpendSnapshot, look: WidgetLook) {
    val p = widgetPalette(look.bg)
    val size = LocalSize.current
    WidgetRoot(background = p.bg, onClick = spendingAction(context)) {
        when {
            data.categories.isEmpty() -> CategoriesEmpty(context, look, p)
            size.height < 130.dp -> CategoriesShort(context, data, look, p)
            else -> CategoriesRanking(context, data, look, p)
        }
    }
}

/** The shortest bar still worth showing beside the name. */
private val MIN_INLINE_BAR = 40.dp

/** Real width of a 13sp row text (font scale included): names and amounts are sized first, the bar gets the rest. */
private fun rowTextWidth(context: Context, text: String, bold: Boolean): Dp {
    val dm = context.resources.displayMetrics
    val paint = Paint().apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, dm)
        typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    return (ceil(paint.measureText(text) / dm.density) + 2f).dp
}

/**
 * One ranking row. [twoLine] puts the bar under name + amount (no room for it beside the name); [stacked] also moves
 * the amount down to the bar's line (no room for name + amount on one line). Both are the same for every row.
 */
@Composable
private fun RankRow(
    row: SpendCatRow, rank: Int, top: Float, p: WidgetPalette, cardInner: Dp,
    badge: Dp, nameW: Dp, amtW: Dp, barW: Dp, twoLine: Boolean, stacked: Boolean, modifier: GlanceModifier,
) {
    val frac = if (top > 0f) (row.share / top).coerceIn(0.04f, 1f) else 0f
    val fill = p.accentFor(rank).first
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (badge > 0.dp) {
            CategoryBadge(row.category, p, badge, rank)
            Spacer(GlanceModifier.width(8.dp))
        }
        if (twoLine) {
            val avail = if (badge > 0.dp) cardInner - badge - 8.dp else cardInner
            Column(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                if (!stacked) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(text = row.name, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = textStyle(p.onCard, 13, FontWeight.Medium))
                        Spacer(GlanceModifier.width(6.dp))
                        Text(text = row.amount, maxLines = 1, style = textStyle(p.onCard, 13, FontWeight.Bold))
                    }
                    Spacer(GlanceModifier.height(4.dp))
                    ShareBar(frac, avail, 6.dp, fill, p.bg)
                } else {
                    // Not enough width for name + amount on one line: name above, bar + amount below.
                    Text(text = row.name, maxLines = 1, style = textStyle(p.onCard, 13, FontWeight.Medium))
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = GlanceModifier.defaultWeight()) {
                            val w = avail - amtW - 6.dp
                            if (w >= 16.dp) ShareBar(frac, w, 6.dp, fill, p.bg)
                        }
                        Spacer(GlanceModifier.width(6.dp))
                        Box(modifier = GlanceModifier.width(amtW), contentAlignment = Alignment.CenterEnd) {
                            Text(text = row.amount, maxLines = 1, style = textStyle(p.onCard, 13, FontWeight.Bold))
                        }
                    }
                }
            }
        } else {
            Box(modifier = GlanceModifier.width(nameW)) {
                Text(text = row.name, maxLines = 1, style = textStyle(p.onCard, 13, FontWeight.Medium))
            }
            Spacer(GlanceModifier.width(8.dp))
            Box(modifier = GlanceModifier.defaultWeight()) {
                ShareBar(frac, barW, 8.dp, fill, p.bg)
            }
            Spacer(GlanceModifier.width(8.dp))
            Box(modifier = GlanceModifier.width(amtW), contentAlignment = Alignment.CenterEnd) {
                Text(text = row.amount, maxLines = 1, style = textStyle(p.onCard, 13, FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun RankCard(context: Context, data: SpendSnapshot, p: WidgetPalette, rows: Int, cardInner: Dp, modifier: GlanceModifier) {
    val narrow = cardInner < 230.dp
    val cats = data.categories.take(rows)
    val top = cats.maxOfOrNull { it.share } ?: 0f
    val amtW = cats.maxOfOrNull { rowTextWidth(context, it.amount, bold = true) } ?: 40.dp
    val nameW = cats.maxOfOrNull { rowTextWidth(context, it.name, bold = false) } ?: 60.dp
    // Very narrow cards: the icon gives way so that no amount is ever cut.
    val badge = when {
        !narrow -> 26.dp
        amtW <= cardInner - 32.dp -> 24.dp
        else -> 0.dp
    }
    val barW = cardInner - badge - nameW - amtW - 24.dp
    val twoLine = narrow || barW < MIN_INLINE_BAR
    val stacked = nameW + amtW + 6.dp > cardInner - (if (badge > 0.dp) badge + 8.dp else 0.dp)
    Column(
        modifier = modifier.fillMaxWidth().background(p.card).cornerRadius(20.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cats.forEachIndexed { i, c ->
            RankRow(c, i, top, p, cardInner, badge, nameW, amtW, barW, twoLine, stacked, GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun CategoriesRanking(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val big = h >= 300.dp
    val inner = w - 24.dp
    val cardInner = inner - 28.dp
    val cat = catSpec(look.cat, sitH = if (big) 56.dp else 46.dp, lieH = if (big) 40.dp else 32.dp)
    val wideHeader = inner - (cat?.w ?: 0.dp) - 8.dp >= 150.dp
    val label = context.getString(R.string.widget_categories_short) + " · " + data.monthTitle.lowercase()
    val totalSp = fitSp(data.expenseTotal, if (wideHeader) inner - (cat?.w ?: 0.dp) - 8.dp else inner, if (big) 26 else 22, 18, 0.6f)
    val headerH = if (wideHeader) maxOf(16.dp + (totalSp * 1.25f).dp, cat?.h ?: 0.dp)
    else maxOf(16.dp, cat?.h ?: 0.dp) + (totalSp * 1.25f).dp

    val twoLine = cardInner < 230.dp
    val rowH = if (twoLine) 42.dp else 36.dp
    val cardAvail = h - 24.dp - headerH - 4.dp
    val rows = ((cardAvail - 12.dp).value / rowH.value).toInt().coerceIn(1, minOf(data.categories.size, 6))

    Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
        if (wideHeader) {
            Row(modifier = GlanceModifier.fillMaxWidth().height(headerH), verticalAlignment = Alignment.Bottom) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(text = label, maxLines = 1, style = textStyle(p.onBgVariant, 12, FontWeight.Bold))
                    Text(text = data.expenseTotal, maxLines = 1, style = textStyle(p.onBg, totalSp, FontWeight.Bold))
                }
                if (cat != null) cat.Draw(GlanceModifier.padding(end = 8.dp))
            }
        } else {
            Column(modifier = GlanceModifier.fillMaxWidth().height(headerH)) {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(
                        text = context.getString(R.string.widget_categories_short), maxLines = 1,
                        modifier = GlanceModifier.defaultWeight().padding(top = 2.dp),
                        style = textStyle(p.onBgVariant, 12, FontWeight.Bold),
                    )
                    if (cat != null) cat.Draw()
                }
                Text(text = data.expenseTotal, maxLines = 1, style = textStyle(p.onBg, totalSp, FontWeight.Bold))
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        RankCard(context, data, p, rows, cardInner, GlanceModifier.defaultWeight())
    }
}

/** One-row sizes: label + total on the left; wide ones add a two-row ranking card, narrow ones the top category. */
@Composable
private fun CategoriesShort(context: Context, data: SpendSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val inner = w - 24.dp
    val wide = w >= 300.dp
    val cat = catSpec(look.cat, sitH = 44.dp, lieH = 30.dp)
    val leftW = if (wide) inner * 0.38f else inner
    val totalSp = fitSp(data.expenseTotal, leftW, 24, 18, 0.6f)
    val usable = h - 20.dp
    val catUnder = wide && cat != null && 16.dp + (totalSp * 1.25f).dp + cat.h <= usable && cat.w <= leftW
    Row(
        modifier = GlanceModifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = (if (wide) GlanceModifier.width(leftW) else GlanceModifier.defaultWeight()).fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = context.getString(R.string.widget_categories_short) + " · " + data.monthTitle.lowercase(),
                maxLines = 1, style = textStyle(p.onBgVariant, 12, FontWeight.Bold),
            )
            Text(text = data.expenseTotal, maxLines = 1, style = textStyle(p.onBg, totalSp, FontWeight.Bold))
            if (catUnder && cat != null) cat.Draw()
            if (!wide) {
                Spacer(GlanceModifier.height(4.dp))
                val c = data.categories.first()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(c.category, p, 22.dp, 0)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(text = c.name, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = textStyle(p.onBg, 13, FontWeight.Medium))
                }
            }
        }
        if (wide) {
            Spacer(GlanceModifier.width(12.dp))
            RankCard(context, data, p, 2.coerceAtMost(data.categories.size), inner - leftW - 12.dp - 28.dp, GlanceModifier.defaultWeight().fillMaxHeight())
        }
    }
}

@Composable
private fun CategoriesEmpty(context: Context, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val cat = catSpec(look.cat, sitH = 50.dp, lieH = 36.dp)
    val showCat = cat != null && size.height >= 130.dp
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showCat && cat != null) {
            cat.Draw()
            Spacer(GlanceModifier.height(8.dp))
        }
        Text(
            text = context.getString(R.string.widget_categories_empty),
            maxLines = 2,
            style = TextStyle(color = p.onBg, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
        )
    }
}
