package app.subtrack.widget

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import app.subtrack.R
import app.subtrack.domain.model.SpendCategory

/** Category icon (the app's own vector, rasterised white and tinted) on a tonal M3 circle chosen by the category. */
@Composable
internal fun CategoryBadge(category: SpendCategory, p: WidgetPalette, size: Dp, key: Int = category.ordinal) {
    val (fill, on) = p.accentFor(key)
    Box(
        modifier = GlanceModifier
            .size(size)
            .background(fill)
            .cornerRadius(size / 2),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(CategoryIconBitmaps.get(category)),
            contentDescription = null,
            modifier = GlanceModifier.size(size * 0.58f),
            colorFilter = ColorFilter.tint(on),
        )
    }
}

/** Rounded horizontal progress bar of fixed [width]; [share] in 0..1. */
@Composable
internal fun ShareBar(share: Float, width: Dp, height: Dp, fill: ColorProvider, track: ColorProvider) {
    val r = height / 2
    Box(modifier = GlanceModifier.width(width).height(height).background(track).cornerRadius(r)) {
        if (share > 0f) {
            Box(
                modifier = GlanceModifier
                    .width((width * share.coerceIn(0f, 1f)).coerceAtLeast(height))
                    .height(height)
                    .background(fill)
                    .cornerRadius(r),
            ) {}
        }
    }
}

/** Income-vs-expense proportion bar made of two rounded segments with a 2dp gap. */
@Composable
internal fun FlowBar(incomeShare: Float, hasFlow: Boolean, width: Dp, height: Dp, p: WidgetPalette) {
    val r = height / 2
    Box(modifier = GlanceModifier.width(width).height(height).background(p.divider).cornerRadius(r)) {
        if (hasFlow) {
            val gap = 2.dp
            val inner = width - gap
            val minSeg = height
            val incomeW = when {
                incomeShare <= 0f -> 0.dp
                incomeShare >= 1f -> width
                else -> (inner * incomeShare).coerceIn(minSeg, inner - minSeg)
            }
            val expenseW = when {
                incomeShare >= 1f -> 0.dp
                incomeShare <= 0f -> width
                else -> inner - incomeW
            }
            Row(modifier = GlanceModifier.height(height)) {
                if (incomeW > 0.dp) {
                    Box(modifier = GlanceModifier.width(incomeW).height(height).background(p.positive).cornerRadius(r)) {}
                }
                if (incomeW > 0.dp && expenseW > 0.dp) Box(modifier = GlanceModifier.width(gap).height(height)) {}
                if (expenseW > 0.dp) {
                    Box(modifier = GlanceModifier.width(expenseW).height(height).background(p.negative).cornerRadius(r)) {}
                }
            }
        }
    }
}

/** Pill-shaped icon button (header "−" / "+" of the operations widget). */
@Composable
internal fun PillIconButton(
    context: Context,
    @DrawableRes icon: Int,
    description: String,
    action: Action,
    p: WidgetPalette,
) {
    Box(
        modifier = GlanceModifier
            .width(40.dp)
            .height(32.dp)
            .background(p.buttonBg)
            .cornerRadius(16.dp)
            .clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = description,
            modifier = GlanceModifier.size(16.dp),
            colorFilter = ColorFilter.tint(p.buttonFg),
        )
    }
}

/** Rough text width in dp for single-line fit decisions (same heuristic the existing widgets use). */
internal fun roughWidth(text: String, sizeSp: Int): Dp = (text.length * sizeSp * 0.5f).dp

@Composable
internal fun StatLine(text: String, color: ColorProvider, sizeSp: Int, weight: FontWeight = FontWeight.Normal) {
    Text(text = text, maxLines = 1, style = textStyle(color, sizeSp, weight))
}

/**
 * Segmented category stripe: one rounded segment per top category (its own colour, widths by share), a tonal tail
 * for "everything else". Widths are computed in dp because Glance rows have no weights.
 */
@Composable
internal fun CategoryStripe(cats: List<SpendCatRow>, width: Dp, height: Dp, p: WidgetPalette, track: ColorProvider) {
    val gap = 2.dp
    val r = height / 2
    val top = cats.take(4).filter { it.share >= 0.03f }
    if (top.isEmpty()) {
        Box(modifier = GlanceModifier.width(width).height(height).background(track).cornerRadius(r)) {}
        return
    }
    val minSeg = height
    val usable = width - gap * top.size // a gap after every segment, the last one before the tail
    var widths = top.map { (width * it.share).coerceAtLeast(minSeg) }
    val sum = widths.fold(0.dp) { a, b -> a + b }
    if (sum > usable) widths = widths.map { it * (usable.value / sum.value) }
    val tail = usable - widths.fold(0.dp) { a, b -> a + b }
    Row(modifier = GlanceModifier.height(height)) {
        top.forEachIndexed { i, c ->
            Box(
                modifier = GlanceModifier.width(widths[i]).height(height)
                    .background(p.accentFor(i).first).cornerRadius(r),
            ) {}
            Box(modifier = GlanceModifier.width(gap).height(height)) {}
        }
        if (tail >= minSeg) {
            Box(modifier = GlanceModifier.width(tail).height(height).background(track).cornerRadius(r)) {}
        }
    }
}
