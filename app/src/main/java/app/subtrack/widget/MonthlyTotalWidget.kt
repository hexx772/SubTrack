package app.subtrack.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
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
import app.subtrack.R

class MonthlyTotalWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode get() = previewModeFor(WidgetKind.MONTHLY)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideLookPreview(WidgetKind.MONTHLY, { previewSnapshot(context) }) { data, look ->
            SubTrackGlanceTheme { MonthlyContent(context, data, look) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideSnapshotContent(context) { data, prefs ->
            SubTrackGlanceTheme { MonthlyContent(context, data, prefs.toLook(WidgetKind.MONTHLY)) }
        }
    }
}

@Composable
private fun MonthlyContent(context: Context, data: WidgetSnapshot, look: WidgetLook) {
    val p = widgetPalette(look.bg)
    val h = LocalSize.current.height
    WidgetRoot(background = p.bg, onClick = openAppAction(context)) {
        if (h < 100.dp) MonthlyOneRow(context, data, look, p) else MonthlyCard(context, data, look, p)
    }
}

/** How many avatars (+ optional "+N" bubble) fit in [avail]; at most 4 faces like the design. */
private fun avatarSlots(avail: Dp): Int {
    var n = 0
    while (n < 5 && avatarStackWidth(n + 1) <= avail) n++
    return n
}

private fun splitAvatars(data: WidgetSnapshot, slots: Int): Pair<List<WidgetAvatar>, Int> {
    val total = data.activeCount
    if (slots <= 0 || total <= 0) return emptyList<WidgetAvatar>() to 0
    val faces = if (total <= slots && total <= 5) total else minOf(4, slots - 1).coerceAtLeast(1)
    val shown = data.avatars.take(faces)
    return shown to (total - shown.size).coerceAtLeast(0)
}

/** Height in the "label row" that holds the cat: label at the left, cat peeking from the top-right corner. */
@Composable
private fun MonthlyCard(context: Context, data: WidgetSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val s = minOf(w.value / 160f, h.value / 160f).coerceIn(1f, 1.5f)
    val compact = h < 130.dp
    val pad = if (compact) 8.dp else if (w >= 240.dp) 16.dp else 12.dp
    val inner = w - pad * 2
    var heroSp = fitSp(data.monthlyTotal, inner, (26 * s).toInt(), 16, 0.6f)
    val labelSp = if (s > 1.25f) 14 else 12
    val plus = if (compact) 28.dp else 32.dp

    // The cat shrinks to at most half of the inner width instead of disappearing on narrow cards.
    val catNominal = minOf(64.dp * s, catNominalForDrawnWidth(look.cat, inner * 0.5f))
    val catH = catHeight(look.cat, catNominal)
    val catDrawn = catDrawnWidth(look.cat, catNominal)
    val labelH = (labelSp + if (compact) 4 else 8).dp

    // Drop details (year line, then the cat) until everything fits the height; never overlap text.
    var year = !compact
    // Compact (short 2x2): the cat peeks from the top-right corner NEXT to the label and the hero instead of above them.
    val besideHero = compact && look.cat != WidgetCat.NONE &&
        fitSp(data.monthlyTotal, inner - catDrawn - 6.dp, heroSp, 16, 0.6f) >= 20
    if (besideHero) heroSp = fitSp(data.monthlyTotal, inner - catDrawn - 6.dp, heroSp, 16, 0.6f)
    var cat = !compact && look.cat != WidgetCat.NONE && catNominal >= 40.dp
    fun need(): Dp = pad * 2 + (if (cat) maxOf(labelH, catH) else labelH) + 2.dp + (heroSp * 1.2f).dp + (if (year) 20.dp else 0.dp) + 6.dp + plus
    if (need() > h) year = false
    if (need() > h) heroSp = (heroSp - ((need() - h).value / 1.2f).toInt() - 1).coerceAtLeast(18)
    if (need() > h && cat) cat = false
    val topH = if (cat) maxOf(labelH, catH) else labelH

    val slots = avatarSlots(inner - plus - 6.dp)
    val (faces, extra) = splitAvatars(data, slots)

    Column(modifier = GlanceModifier.fillMaxSize().padding(pad)) {
        if (besideHero) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(text = context.getString(R.string.widget_per_month), maxLines = 1, style = textStyle(p.onBgVariant, labelSp, FontWeight.Medium))
                    Text(text = data.monthlyTotal, maxLines = 1, style = textStyle(p.onBg, heroSp, FontWeight.Bold))
                }
                CatImage(look.cat, catNominal)
            }
        } else {
        Row(modifier = GlanceModifier.fillMaxWidth().height(topH), verticalAlignment = Alignment.Top) {
            Text(
                text = context.getString(R.string.widget_per_month),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight().padding(top = if (compact) 0.dp else 4.dp),
                style = textStyle(p.onBgVariant, labelSp, FontWeight.Medium),
            )
            if (cat) CatImage(look.cat, catNominal)
        }
        Spacer(GlanceModifier.height(2.dp))
        Text(
            text = data.monthlyTotal,
            maxLines = 1,
            style = textStyle(p.onBg, heroSp, FontWeight.Bold),
        )
        }
        if (year) {
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = context.getString(R.string.widget_per_year_only, data.yearlyTotal),
                maxLines = 1,
                style = textStyle(p.onBgVariant, if (s > 1.25f) 13 else 11, FontWeight.Medium),
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = GlanceModifier.defaultWeight()) {
                if (faces.isNotEmpty()) AvatarStack(faces, extra, p)
            }
            AddCircle(context, plus, p)
        }
    }
}

/** 2x1-ish: label + hero on the left; avatars / cat when there is room; round "+" on the right. */
@Composable
private fun MonthlyOneRow(context: Context, data: WidgetSnapshot, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val plus = 32.dp
    val pad = 16.dp
    val catW = catWidthForHeight(look.cat, h - 12.dp, minOf(w * 0.3f, 110.dp))
    val catDrawn = catDrawnWidth(look.cat, catW)
    val showCat = showCatAt(look.cat, catW) && w >= 200.dp
    val slots = if (w >= 240.dp) avatarSlots(w * 0.28f) else 0
    var (faces, extra) = splitAvatars(data, slots)
    fun stackWidth() = if (faces.isNotEmpty()) avatarStackWidth(faces.size + if (extra > 0) 1 else 0) + 12.dp else 0.dp
    fun reservedWidth() = plus + 8.dp + stackWidth() + (if (showCat) catDrawn + 12.dp else 0.dp)
    // The cat has priority over the avatars: they go first when the amount would get too little room.
    if (w - pad * 2 - reservedWidth() < 110.dp) { faces = emptyList(); extra = 0 }
    val avail = w - pad * 2 - reservedWidth()

    Row(
        modifier = GlanceModifier.fillMaxSize().padding(start = pad, end = pad, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = context.getString(R.string.widget_per_month),
                maxLines = 1,
                style = textStyle(p.onBgVariant, WD.LABEL, FontWeight.Medium),
            )
            Text(
                text = data.monthlyTotal,
                maxLines = 1,
                style = textStyle(p.onBg, fitSp(data.monthlyTotal, avail, 30, 14, 0.6f), FontWeight.Bold),
            )
        }
        if (faces.isNotEmpty()) {
            Spacer(GlanceModifier.width(8.dp))
            AvatarStack(faces, extra, p)
            Spacer(GlanceModifier.width(4.dp))
        }
        if (showCat) {
            Spacer(GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.fillMaxHeight(), verticalAlignment = Alignment.Bottom) {
                CatImage(look.cat, catW)
            }
        }
        Spacer(GlanceModifier.width(8.dp))
        AddCircle(context, plus, p)
    }
}
