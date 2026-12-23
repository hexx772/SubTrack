package app.subtrack.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import app.subtrack.R
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.unit.ColorProvider

/**
 * SubTrack widget design system (Material 3).
 *
 * - spacing scale 16 / 12 / 8 / 4 (screen padding / card padding / gaps / hairlines);
 * - one type scale in sp ([HERO] .. [CAPTION]), weights: hero Bold, titles Medium, body Normal;
 * - shapes: widget = system radius, inner [TonalCard] = 16dp, chips and action pills = fully rounded;
 * - tonal palette via [WidgetPalette] (`bg` -> `card` -> `shelf`), accents `hero`/`accent`/`positive`/`negative`;
 * - icons 16dp inside action pills (40x32), 14dp inside stat labels.
 *
 * Every widget uses these building blocks but composes them differently (and places the cat differently).
 */
internal object WD {
    val L = 16.dp
    val M = 12.dp
    val S = 8.dp
    val XS = 4.dp

    val CardRadius = 16.dp
    val ChipH = 24.dp
    val ButtonH = 32.dp
    val IconS = 16.dp
    val ShelfH = 48.dp

    // Type scale (sp).
    const val HERO = 44
    const val DISPLAY = 32
    const val HEADLINE = 24
    const val TITLE = 16
    const val BODY = 14
    const val LABEL = 12
    const val CAPTION = 11
}

/** Height-limited cat: the nominal width at which the drawn cat is exactly [maxHeight] tall (capped by [maxWidth]). */
internal fun catWidthForHeight(cat: WidgetCat, maxHeight: Dp, maxWidth: Dp): Dp =
    minOf(maxWidth, maxHeight / (0.45f * cat.heightFactor))

/** True when a cat is chosen and at least this wide to stay recognisable. */
internal fun showCatAt(cat: WidgetCat, catW: Dp): Boolean = cat != WidgetCat.NONE && catW >= 44.dp

/** Rounded inner card in the palette's [WidgetPalette.card] tone. */
@Composable
internal fun TonalCard(
    color: ColorProvider,
    modifier: GlanceModifier = GlanceModifier,
    padding: Dp = WD.M,
    radius: Dp = WD.CardRadius,
    alignment: Alignment = Alignment.TopStart,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.background(color).cornerRadius(radius).padding(padding),
        contentAlignment = alignment,
        content = content,
    )
}

/**
 * Bottom tonal strip with a fixed height. [content] is centred vertically on the left, the cat rests on the
 * strip's bottom edge on the right (fully inside the strip, so it can never overlap the body above).
 * Below Android 12 the strip fill is skipped (the root has no rounded bottom corners to clip it).
 */
@Composable
internal fun ShelfRow(
    p: WidgetPalette,
    cat: WidgetCat,
    catW: Dp,
    content: (@Composable () -> Unit)? = null,
) {
    val shelf = if (Build.VERSION.SDK_INT >= 31) p.shelf else null
    var rowMod = GlanceModifier.fillMaxWidth().height(WD.ShelfH)
    if (shelf != null) rowMod = rowMod.background(shelf)
    Row(modifier = rowMod, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(start = WD.L),
            contentAlignment = Alignment.CenterStart,
        ) { content?.invoke() }
        if (cat != WidgetCat.NONE) {
            Box(
                modifier = GlanceModifier.fillMaxHeight().padding(end = WD.L, bottom = 3.dp),
                contentAlignment = Alignment.BottomEnd,
            ) { CatImage(cat, catW) }
        }
    }
}

/** Cat sitting/lying on the top edge of whatever is placed right below this box. */
@Composable
internal fun CatPerch(cat: WidgetCat, catW: Dp, atEnd: Boolean = true, inset: Dp = WD.L) {
    Box(
        modifier = GlanceModifier.fillMaxWidth().padding(start = inset, end = inset),
        contentAlignment = if (atEnd) Alignment.BottomEnd else Alignment.BottomStart,
    ) { CatImage(cat, catW) }
}

/** Anti-aliased white ring / arc masks for the countdown ring; tinted at the call site so they follow the theme. */
internal object RingBitmaps {
    private const val PX = 288
    private const val STROKE = 30f
    private val cache = HashMap<Int, Bitmap>()

    /** [percent] in 0..100 of the ring that is filled, clockwise from 12 o'clock. */
    @Synchronized
    fun arc(percent: Int): Bitmap = cache.getOrPut(percent.coerceIn(0, 100)) {
        val bmp = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = STROKE
            strokeCap = Paint.Cap.ROUND
            color = android.graphics.Color.WHITE
        }
        val inset = STROKE / 2f + 2f
        val rect = RectF(inset, inset, PX - inset, PX - inset)
        if (percent >= 100) canvas.drawOval(rect, paint) else canvas.drawArc(rect, -90f, 360f * percent / 100f, false, paint)
        bmp
    }
}

/** Filled round "+" button (primary fill) that opens the add-subscription screen. */
@Composable
internal fun AddCircle(context: android.content.Context, size: Dp, p: WidgetPalette) {
    Box(
        modifier = GlanceModifier
            .size(size)
            .background(p.accent)
            .cornerRadius(size / 2)
            .clickable(addAction(context)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_ic_add),
            contentDescription = context.getString(R.string.widget_add_cd),
            modifier = GlanceModifier.size(size / 2),
            colorFilter = ColorFilter.tint(p.onAccent),
        )
    }
}

/** Width of an [AvatarStack] with [slots] circles (avatars + optional "+N" bubble). */
internal fun avatarStackWidth(slots: Int, d: Dp = 22.dp): Dp =
    if (slots <= 0) 0.dp else (d + 4.dp) + (d - 3.dp) * (slots - 1)

/**
 * Overlapping brand circles with a ring in the widget background colour, followed by a "+N" bubble when
 * [extra] > 0. Glance has no negative margins, so every circle sits in a wrapper whose start padding is its offset.
 */
@Composable
internal fun AvatarStack(avatars: List<WidgetAvatar>, extra: Int, p: WidgetPalette, d: Dp = 22.dp) {
    val ring = d + 4.dp
    val step = d - 3.dp
    Box {
        avatars.forEachIndexed { i, a ->
            Box(modifier = GlanceModifier.padding(start = step * i)) {
                Box(
                    modifier = GlanceModifier.size(ring).background(p.bg).cornerRadius(ring / 2),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(d)
                            .background(p.accentFor(a.letter.firstOrNull()?.code ?: 0).first)
                            .cornerRadius(d / 2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = a.letter,
                            maxLines = 1,
                            style = textStyle(p.accentFor(a.letter.firstOrNull()?.code ?: 0).second, (d.value * 0.45f).toInt(), FontWeight.Bold),
                        )
                    }
                }
            }
        }
        if (extra > 0) {
            Box(modifier = GlanceModifier.padding(start = step * avatars.size)) {
                Box(
                    modifier = GlanceModifier.size(ring).background(p.bg).cornerRadius(ring / 2),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = GlanceModifier.size(d).background(p.tag).cornerRadius(d / 2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "+$extra", maxLines = 1, style = textStyle(p.onTag, (d.value * 0.4f).toInt(), FontWeight.Bold))
                    }
                }
            }
        }
    }
}

/** Anti-aliased white pill masks for the billing-period progress bar; tinted at the call site. */
internal object BarBitmaps {
    private const val W = 480
    private const val H = 24
    private val cache = HashMap<Int, Bitmap>()

    /** Full-width bitmap whose left [percent] % is a filled pill (the rest transparent); 100 = the whole track. */
    @Synchronized
    fun fill(percent: Int): Bitmap = cache.getOrPut(percent.coerceIn(0, 100)) {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        val right = (W * percent.coerceIn(0, 100) / 100f).coerceAtLeast(H.toFloat())
        canvas.drawRoundRect(RectF(0f, 0f, right, H.toFloat()), H / 2f, H / 2f, paint)
        bmp
    }
}

/** Rounded progress bar: [track] behind, [fill] over the first [percent] % of the width. */
@Composable
internal fun ProgressBar(percent: Int, track: ColorProvider, fill: ColorProvider, height: Dp = 8.dp) {
    Box(modifier = GlanceModifier.fillMaxWidth().height(height)) {
        Image(
            provider = ImageProvider(BarBitmaps.fill(100)),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = androidx.glance.layout.ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(track),
        )
        Image(
            provider = ImageProvider(BarBitmaps.fill(percent)),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = androidx.glance.layout.ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(fill),
        )
    }
}
