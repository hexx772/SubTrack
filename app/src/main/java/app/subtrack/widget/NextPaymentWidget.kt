package app.subtrack.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.compose.ui.unit.sp
import app.subtrack.R

class NextPaymentWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode get() = previewModeFor(WidgetKind.NEXT)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideLookPreview(WidgetKind.NEXT, { previewSnapshot(context) }) { data, look ->
            SubTrackGlanceTheme { NextContent(context, data.next, data.upcoming.filter { it.id != data.next?.id }, look) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideSnapshotContent(context) { data, prefs ->
            SubTrackGlanceTheme { NextContent(context, data.next, data.upcoming.filter { it.id != data.next?.id }, prefs.toLook(WidgetKind.NEXT)) }
        }
    }
}

@Composable
private fun NextContent(context: Context, next: WidgetRow?, more: List<WidgetRow>, look: WidgetLook) {
    val p = widgetPalette(look.bg)
    WidgetRoot(
        background = p.bg,
        onClick = if (next != null) detailAction(context, next.id) else openAppAction(context),
    ) {
        if (next == null) NextEmpty(context, look, p) else NextCard(context, next, more, look, p)
    }
}

@Composable
private fun NextEmpty(context: Context, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val catW = when {
        look.cat == WidgetCat.NONE || size.height < 140.dp -> null
        else -> (size.width * 0.45f).coerceIn(64.dp, 110.dp) / look.cat.heightFactor // keep the same drawn height as a lying cat
    }
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(WD.L),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (catW != null) {
            CatImage(look.cat, catW)
            Spacer(GlanceModifier.height(WD.S))
        }
        Text(
            text = context.getString(R.string.widget_next_empty),
            maxLines = 2,
            style = textStyle(p.onBg, WD.BODY, FontWeight.Medium),
        )
        Spacer(GlanceModifier.height(WD.S))
        AddCircle(context, WD.ButtonH, p)
    }
}

/** Nominal cat width whose drawn size fits [maxH] x [maxW]. */
private fun fitCat(cat: WidgetCat, maxH: Dp, maxW: Dp): Dp {
    val byH = maxH / (0.45f * cat.heightFactor)
    val byW = if (cat.sitting) maxW / (0.45f * cat.heightFactor * (380f / 265f)) else maxW
    return minOf(byH, byW)
}

/**
 * Brand avatar + name, amount, date chip, billing-period progress bar. The cat sits next to the amount on
 * short cards and on the right end of the progress bar (perched on it) on tall ones.
 */
@Composable
private fun NextCard(context: Context, next: WidgetRow, more: List<WidgetRow>, look: WidgetLook, p: WidgetPalette) {
    val size = LocalSize.current
    val w = size.width
    val h = size.height
    val s = minOf(w.value / 160f, h.value / 160f).coerceIn(1f, 1.5f)
    val full = h >= 150.dp
    val pad = if (w >= 240.dp) 16.dp else 12.dp
    val inner = w - pad * 2
    val avatar = when {
        !full && h < 130.dp -> 26.dp
        !full -> 30.dp
        else -> 34.dp * minOf(s, 1.25f)
    }
    val nameSp = if (s > 1.25f) 16 else 14
    val subSp = if (s > 1.25f) 12 else 10
    val amountMax = if (full) (27 * s).toInt() else if (h < 130.dp) 22 else 24
    val amountSp0 = fitSp(next.amount, inner, amountMax, 16, 0.6f)

    val percent = (next.periodElapsed * 100f / next.periodTotal.coerceAtLeast(1)).toInt().coerceIn(0, 100)
    val daysOf = context.getString(R.string.widget_days_of, next.periodElapsed, next.periodTotal)
    val hasCat = look.cat != WidgetCat.NONE

    // Tall: cat perched on the progress bar (right end), text on its left. Short: cat beside the amount.
    val barCatH = (h * 0.16f).coerceIn(30.dp, 44.dp)
    val barCat = fitCat(look.cat, barCatH, (inner * 0.4f))
    val onBar = hasCat && h >= 190.dp && showCatAt(look.cat, barCat)

    val amountCat = fitCat(look.cat, maxOf((amountSp0 * 1.2f).dp, 30.dp), 52.dp * s)
    // The cat next to the amount is never dropped: a long amount gets a smaller font instead.
    val byAmount = hasCat && !onBar && amountCat >= 36.dp
    val amountSp = if (byAmount) fitSp(next.amount, inner - catDrawnWidth(look.cat, amountCat) - 8.dp, amountMax, 14, 0.6f) else amountSp0
    val amountH = (amountSp * 1.2f).dp

    Column(modifier = GlanceModifier.fillMaxSize().padding(pad)) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LetterAvatar(next.letter, next.letter.firstOrNull()?.code ?: 0, p, avatar, (avatar.value * 0.44f).toInt())
            Spacer(GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(text = next.name, maxLines = 1, style = textStyle(p.onBg, nameSp, FontWeight.Bold))
                Text(
                    text = if (full) next.cycleText else next.inDaysText,
                    maxLines = 1,
                    style = textStyle(p.onBgVariant, subSp + if (full) 1 else 0, FontWeight.Medium),
                )
            }
        }
        Spacer(GlanceModifier.height(if (full) 8.dp else 4.dp))
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                text = next.amount,
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
                style = textStyle(p.onBg, amountSp, FontWeight.Bold),
            )
            if (byAmount) {
                Box(modifier = GlanceModifier.padding(bottom = 3.dp)) { CatImage(look.cat, amountCat) }
            }
        }
        if (full) {
            Spacer(GlanceModifier.height(6.dp))
            DateChip(next, p, subSp + 1, inner)
        }
        Spacer(GlanceModifier.defaultWeight())

        // Tall cards: the next few payments after this one fill the middle instead of leaving it empty.
        val bottomBlock = (if (onBar) maxOf(34.dp, catHeight(look.cat, barCat)) else 22.dp) + 6.dp + 8.dp
        val topBlock = pad * 2 + avatar + 8.dp + amountH + (if (full) 6.dp + 26.dp else 4.dp)
        val moreRows = if (full) ((h - topBlock - bottomBlock).value / 34f).toInt().coerceIn(0, minOf(4, more.size)) else 0
        if (moreRows > 0) {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                more.take(moreRows).forEachIndexed { i, r ->
                    Row(
                        modifier = GlanceModifier.fillMaxWidth().height(34.dp).clickable(detailAction(context, r.id)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LetterAvatar(r.letter, r.letter.firstOrNull()?.code ?: 0, p, 24.dp, 11)
                        Spacer(GlanceModifier.width(8.dp))
                        Text(text = r.name, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = textStyle(p.onBg, 13, FontWeight.Medium))
                        if (inner >= 230.dp) {
                            Text(text = r.dateText, maxLines = 1, style = textStyle(p.onBgVariant, 11, FontWeight.Medium))
                            Spacer(GlanceModifier.width(10.dp))
                        } else {
                            Spacer(GlanceModifier.width(6.dp))
                        }
                        Text(text = r.amount, maxLines = 1, style = textStyle(p.onBg, 13, FontWeight.Bold))
                    }
                }
            }
            Spacer(GlanceModifier.height(6.dp))
        }

        val method = next.paymentMethod
        if (onBar) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(modifier = GlanceModifier.defaultWeight().padding(bottom = 6.dp)) {
                    Text(text = daysOf, maxLines = 1, style = textStyle(p.onBgVariant, subSp + 1, FontWeight.Medium))
                    if (method.isNotEmpty()) {
                        Text(text = method, maxLines = 1, style = textStyle(p.onBgVariant, subSp + 1, FontWeight.Medium))
                    }
                }
                CatImage(look.cat, barCat)
            }
        } else {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = daysOf, maxLines = 1, style = textStyle(p.onBgVariant, subSp + 1, FontWeight.Medium))
                if (method.isNotEmpty()) {
                    Spacer(GlanceModifier.width(8.dp))
                    Text(
                        text = method,
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight(),
                        style = TextStyle(
                            color = p.onBgVariant,
                            fontSize = (subSp + 1).sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End,
                        ),
                    )
                }
            }
            Spacer(GlanceModifier.height(4.dp))
        }
        ProgressBar(percent, track = p.inset, fill = p.accent, height = if (full) 8.dp else 6.dp)
    }
}

@Composable
private fun DateChip(next: WidgetRow, p: WidgetPalette, sp: Int, maxWidth: Dp) {
    val both = next.dateText + " · " + next.inDaysText
    val text = if ((both.length * sp * 0.54f).dp + 32.dp <= maxWidth) both else next.dateText
    Row(
        modifier = GlanceModifier.background(p.inset).cornerRadius(99.dp).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_ic_calendar),
            contentDescription = null,
            modifier = GlanceModifier.size(12.dp),
            colorFilter = ColorFilter.tint(p.onBg),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(
            text = text,
            maxLines = 1,
            style = textStyle(p.onBg, sp, FontWeight.Medium),
        )
    }
}
