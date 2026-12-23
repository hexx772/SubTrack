package app.subtrack.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider

/** Responsive size grid; at most 16 sizes (RemoteViews limit). */
internal fun responsiveSizes(widths: List<Int>, heights: List<Int>): SizeMode.Responsive =
    SizeMode.Responsive(buildSet { for (w in widths) for (h in heights) add(DpSize(w.dp, h.dp)) })

/** A cat at a fixed readable drawn height: [nominal] is the width argument for [CatImage]. */
internal class CatSpec(val cat: WidgetCat, val nominal: Dp) {
    val w: Dp get() = catDrawnWidth(cat, nominal)
    val h: Dp get() = catHeight(cat, nominal)

    @Composable
    fun Draw(modifier: GlanceModifier = GlanceModifier) = CatImage(cat, nominal, modifier)
}

/** Spec for [cat] drawn [sitH] tall when sitting / [lieH] tall when lying; null for "no cat". */
internal fun catSpec(cat: WidgetCat, sitH: Dp = 46.dp, lieH: Dp = 32.dp): CatSpec? {
    if (cat == WidgetCat.NONE) return null
    val h = if (cat.sitting) sitH else lieH
    return CatSpec(cat, h / (0.45f * cat.heightFactor))
}

/**
 * The cat at [preferH] tall, shrunk until it fits [maxH] x [maxW] (never below [minH]); null when it cannot fit even
 * at [minH] or no cat is chosen. Use instead of hiding the cat.
 */
internal fun fitCatSpec(cat: WidgetCat, preferH: Dp, maxH: Dp, maxW: Dp = 1000.dp, minH: Dp = 28.dp): CatSpec? {
    if (cat == WidgetCat.NONE) return null
    val aspectWH = if (cat.sitting) 380f / 265f else 1f / 0.45f
    val h = minOf(preferH, maxH, maxW / aspectWH)
    if (h < minH) return null
    return CatSpec(cat, h / (0.45f * cat.heightFactor))
}

/** Round icon button used by the spending widgets. */
@Composable
internal fun RoundIconButton(
    context: Context,
    @DrawableRes icon: Int,
    description: String,
    action: Action,
    bg: ColorProvider,
    fg: ColorProvider,
    size: Dp = 36.dp,
) {
    Box(
        modifier = GlanceModifier.size(size).background(bg).cornerRadius(size / 2).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = description,
            modifier = GlanceModifier.size(size * 0.5f),
            colorFilter = ColorFilter.tint(fg),
        )
    }
}

/** Fully rounded text chip (height 24dp) in the given M3 container colours. */
@Composable
internal fun Chip(text: String, bg: ColorProvider, fg: ColorProvider, sizeSp: Int = 12) {
    Box(
        modifier = GlanceModifier.height(24.dp).background(bg).cornerRadius(12.dp).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, maxLines = 1, style = textStyle(fg, sizeSp, FontWeight.Medium))
    }
}

/** White masks with baked alpha / corners; tinted by an M3 role at the call site (the tint keeps the alpha). */
internal object MaskBitmaps {
    private val cache = HashMap<String, Bitmap>()

    /** Rounded square, [alpha] 0..1. */
    @Synchronized
    fun cell(alpha: Float): Bitmap = cache.getOrPut("c$alpha") {
        val bmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; this.alpha = (alpha * 255).toInt() }
        Canvas(bmp).drawRoundRect(RectF(0f, 0f, 48f, 48f), 16f, 16f, paint)
        bmp
    }

    /** Ring segment from [startPct] to [endPct] (0..100, clockwise from 12 o'clock), butt caps. */
    @Synchronized
    fun ringSegment(startPct: Int, endPct: Int): Bitmap = cache.getOrPut("r$startPct-$endPct") {
        val px = 288
        val stroke = 34f
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = android.graphics.Color.WHITE
        }
        val inset = stroke / 2f + 2f
        val rect = RectF(inset, inset, px - inset, px - inset)
        val sweep = 360f * (endPct - startPct) / 100f
        if (sweep >= 359.5f) Canvas(bmp).drawOval(rect, paint)
        else if (sweep > 0.5f) Canvas(bmp).drawArc(rect, -90f + 360f * startPct / 100f, sweep, false, paint)
        bmp
    }
}

/** A rounded cell of [role] at intensity [alpha]. Fills its parent. */
@Composable
internal fun TintCell(alpha: Float, role: ColorProvider, modifier: GlanceModifier = GlanceModifier.fillMaxSize()) {
    Image(
        provider = ImageProvider(MaskBitmaps.cell(alpha)),
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.FillBounds,
        colorFilter = ColorFilter.tint(role),
    )
}

/**
 * Income / expense ring of fixed [size]; the centre [text] sits in the same Box as the ring bitmaps, so it is centred
 * exactly, both ways. Green (positive) = saved share, red (negative) = spent share.
 */
@Composable
internal fun SplitRing(
    size: Dp,
    savedPct: Int,
    hasFlow: Boolean,
    p: WidgetPalette,
    text: String,
    textSp: Int,
) {
    Box(modifier = GlanceModifier.size(size), contentAlignment = Alignment.Center) {
        Image(
            provider = ImageProvider(MaskBitmaps.ringSegment(0, 100)),
            contentDescription = null,
            modifier = GlanceModifier.size(size),
            colorFilter = ColorFilter.tint(p.divider),
        )
        if (hasFlow) {
            val saved = savedPct.coerceIn(0, 100)
            val gap = 2
            when {
                saved >= 100 -> Image(
                    provider = ImageProvider(MaskBitmaps.ringSegment(0, 100)), contentDescription = null,
                    modifier = GlanceModifier.size(size), colorFilter = ColorFilter.tint(p.positive),
                )
                saved <= 0 -> Image(
                    provider = ImageProvider(MaskBitmaps.ringSegment(0, 100)), contentDescription = null,
                    modifier = GlanceModifier.size(size), colorFilter = ColorFilter.tint(p.negative),
                )
                else -> {
                    Image(
                        provider = ImageProvider(MaskBitmaps.ringSegment(0, (saved - gap).coerceAtLeast(1))),
                        contentDescription = null, modifier = GlanceModifier.size(size),
                        colorFilter = ColorFilter.tint(p.positive),
                    )
                    Image(
                        provider = ImageProvider(MaskBitmaps.ringSegment(saved + gap, 100 - gap)),
                        contentDescription = null, modifier = GlanceModifier.size(size),
                        colorFilter = ColorFilter.tint(p.negative),
                    )
                }
            }
        }
        Text(text = text, maxLines = 1, style = textStyle(p.onBg, textSp, FontWeight.Bold))
    }
}

internal fun intensityAlpha(level: Int): Float = when (level) {
    0 -> 0.12f
    1 -> 0.32f
    2 -> 0.56f
    3 -> 0.78f
    else -> 1f
}
