package app.subtrack.widget

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.ContentScale
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import app.subtrack.R

/** Decorative cat the user can put on a widget: lying (stretched out) or sitting ("loaf"). */
enum class WidgetCat(val id: String, @DrawableRes val drawable: Int?, val sitting: Boolean = false) {
    NONE("none", null),
    CALICO("calico", R.drawable.widget_cat_calico),
    BLACK("black", R.drawable.widget_cat_black),
    GINGER("ginger", R.drawable.widget_cat_ginger),
    GREY("grey", R.drawable.widget_cat_grey),
    LOAF_CALICO("loaf_calico", R.drawable.widget_cat_loaf_calico, sitting = true),
    LOAF_BLACK("loaf_black", R.drawable.widget_cat_loaf_black, sitting = true),
    LOAF_GINGER("loaf_ginger", R.drawable.widget_cat_loaf_ginger, sitting = true),
    LOAF_GREY("loaf_grey", R.drawable.widget_cat_loaf_grey, sitting = true);

    companion object {
        fun fromId(id: String?): WidgetCat = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/** Widget background emphasis. */
enum class WidgetBg(val id: String) {
    TONAL("tonal"),
    SURFACE("surface"),
    SOFT("soft");

    companion object {
        fun fromId(id: String?, default: WidgetBg): WidgetBg = entries.firstOrNull { it.id == id } ?: default
    }
}

/** Which of the widgets (used for per-kind defaults in the config screen). */
enum class WidgetKind(val defaultBg: WidgetBg, val defaultCat: WidgetCat) {
    // Defaults must match what res/layout/widget_preview_*.xml show in the launcher picker.
    MONTHLY(WidgetBg.SURFACE, WidgetCat.LOAF_GINGER),
    UPCOMING(WidgetBg.SURFACE, WidgetCat.GREY),
    NEXT(WidgetBg.TONAL, WidgetCat.LOAF_GREY),
    SPEND_MONTH(WidgetBg.TONAL, WidgetCat.LOAF_GINGER),
    CASHFLOW(WidgetBg.SURFACE, WidgetCat.LOAF_CALICO),
    RECENT(WidgetBg.SURFACE, WidgetCat.GREY),
    CATEGORIES(WidgetBg.SOFT, WidgetCat.CALICO),
    SPEND_TODAY(WidgetBg.SOFT, WidgetCat.BLACK),
}

internal val WidgetCatKey = stringPreferencesKey("widget_cat")
internal val WidgetBgKey = stringPreferencesKey("widget_bg")

data class WidgetLook(val cat: WidgetCat, val bg: WidgetBg)

internal fun Preferences.toLook(kind: WidgetKind): WidgetLook =
    WidgetLook(this[WidgetCatKey]?.let { WidgetCat.fromId(it) } ?: kind.defaultCat, WidgetBg.fromId(this[WidgetBgKey], kind.defaultBg))

/** Resolved Material 3 colours for one background style. */
internal class WidgetPalette(
    val bg: ColorProvider,
    val onBg: ColorProvider,
    val onBgVariant: ColorProvider,
    val hero: ColorProvider,
    val divider: ColorProvider,
    val buttonBg: ColorProvider,
    val buttonFg: ColorProvider,
    /** Tonal strip the cat lies on. */
    val shelf: ColorProvider,
    val chipBg: ColorProvider,
    val chipFg: ColorProvider,
    /** Inner tonal card (stat cards, date tiles, chips): one step away from [bg]. */
    val card: ColorProvider,
    val onCard: ColorProvider,
    val onCardVariant: ColorProvider,
    /** Accent for hero numbers that sit on a [card]. */
    val accent: ColorProvider,
    /** Text/icon colour on [accent] fills (the add circle, progress bar). */
    val onAccent: ColorProvider,
    /** Inner row / chip / track tone one step lighter than the widget background (theme-aware resource). */
    val inset: ColorProvider,
    /** Timeline hairline. */
    val line: ColorProvider,
    /** Small tonal tags (the "+3" bubble, the total chip) and the text on them. */
    val tag: ColorProvider,
    val onTag: ColorProvider,
    /** "Money came in / spending went down": the M3 tertiary role. */
    val positive: ColorProvider,
    /** "Money went out / spending went up": the M3 error role. */
    val negative: ColorProvider,
    val posContainer: ColorProvider,
    val onPosContainer: ColorProvider,
    val negContainer: ColorProvider,
    val onNegContainer: ColorProvider,
    /** Solid accent pairs (fill, on-fill) cycled for avatars, category badges and bars. */
    val accents: List<Pair<ColorProvider, ColorProvider>>,
)

/** Stable accent pair for [key]. */
internal fun WidgetPalette.accentFor(key: Int): Pair<ColorProvider, ColorProvider> = accents[Math.floorMod(key, accents.size)]

@Composable
internal fun widgetPalette(style: WidgetBg): WidgetPalette {
    val c = GlanceTheme.colors
    return when (style) {
        WidgetBg.TONAL -> WidgetPalette(
            bg = c.primaryContainer, onBg = c.onPrimaryContainer, onBgVariant = c.onPrimaryContainer,
            hero = c.onPrimaryContainer, divider = c.widgetBackground,
            buttonBg = c.primary, buttonFg = c.onPrimary,
            shelf = c.surfaceVariant, chipBg = c.widgetBackground, chipFg = c.onSurface,
            card = c.widgetBackground, onCard = c.onSurface, onCardVariant = c.onSurfaceVariant, accent = c.primary,
            onAccent = c.onPrimary, inset = c.widgetBackground, line = c.outline, tag = c.widgetBackground, onTag = c.onSurface,
            positive = c.tertiary, negative = c.error, posContainer = c.tertiaryContainer, onPosContainer = c.onTertiaryContainer,
            negContainer = c.errorContainer, onNegContainer = c.onErrorContainer,
            accents = listOf(c.primary to c.onPrimary, c.secondary to c.onSecondary, c.tertiary to c.onTertiary),
        )
        WidgetBg.SURFACE -> WidgetPalette(
            bg = c.widgetBackground, onBg = c.onSurface, onBgVariant = c.onSurfaceVariant,
            hero = c.primary, divider = c.surfaceVariant,
            buttonBg = c.primaryContainer, buttonFg = c.onPrimaryContainer,
            shelf = c.surfaceVariant, chipBg = c.secondaryContainer, chipFg = c.onSecondaryContainer,
            card = c.secondaryContainer, onCard = c.onSecondaryContainer, onCardVariant = c.onSecondaryContainer, accent = c.primary,
            onAccent = c.onPrimary, inset = c.surfaceVariant, line = c.outline, tag = c.primaryContainer, onTag = c.onPrimaryContainer,
            positive = c.tertiary, negative = c.error, posContainer = c.tertiaryContainer, onPosContainer = c.onTertiaryContainer,
            negContainer = c.errorContainer, onNegContainer = c.onErrorContainer,
            accents = listOf(c.primary to c.onPrimary, c.secondary to c.onSecondary, c.tertiary to c.onTertiary),
        )
        WidgetBg.SOFT -> WidgetPalette(
            bg = c.surfaceVariant, onBg = c.onSurface, onBgVariant = c.onSurfaceVariant,
            hero = c.primary, divider = c.widgetBackground,
            buttonBg = c.secondaryContainer, buttonFg = c.onSecondaryContainer,
            shelf = c.secondaryContainer, chipBg = c.widgetBackground, chipFg = c.onSurface,
            card = c.widgetBackground, onCard = c.onSurface, onCardVariant = c.onSurfaceVariant, accent = c.primary,
            onAccent = c.onPrimary, inset = c.widgetBackground, line = c.outline, tag = c.widgetBackground, onTag = c.onSurface,
            positive = c.tertiary, negative = c.error, posContainer = c.tertiaryContainer, onPosContainer = c.onTertiaryContainer,
            negContainer = c.errorContainer, onNegContainer = c.onErrorContainer,
            accents = listOf(c.primary to c.onPrimary, c.secondary to c.onSecondary, c.tertiary to c.onTertiary),
        )
    }
}

/** Largest font size (sp) in [minSp, maxSp] for which [text] should fit in [widthDp] on one line. */
internal fun fitSp(text: String, widthDp: Dp, maxSp: Int, minSp: Int, factor: Float = 0.62f): Int {
    val n = text.length.coerceAtLeast(1)
    return (widthDp.value / (n * factor)).toInt().coerceIn(minSp, maxSp)
}

/** Aspect ratio of the cat PNGs (height / width). */
private const val CAT_RATIO = 0.45f

/** Sitting cats are drawn this much taller than the lying ones for the same nominal width. */
private const val LOAF_HEIGHT_FACTOR = 1.3f

/** Width / height of the loaf PNGs (380x265). */
private const val LOAF_ASPECT = 380f / 265f

/** Height multiplier vs. a lying cat of the same nominal width; callers divide their height budgets by it. */
internal val WidgetCat.heightFactor: Float get() = if (sitting) LOAF_HEIGHT_FACTOR else 1f

/** Drawn height of [cat] for a nominal (lying-cat) width [width]. */
internal fun catHeight(cat: WidgetCat, width: Dp): Dp = width * (CAT_RATIO * cat.heightFactor)

/** Drawn width of [cat] for a nominal (lying-cat) width [width]; never wider than [width]. */
internal fun catDrawnWidth(cat: WidgetCat, width: Dp): Dp =
    if (cat.sitting) catHeight(cat, width) * LOAF_ASPECT else width

/** Nominal width at which [cat] is drawn exactly [drawnWidth] wide. */
internal fun catNominalForDrawnWidth(cat: WidgetCat, drawnWidth: Dp): Dp =
    if (cat.sitting) drawnWidth / (CAT_RATIO * LOAF_HEIGHT_FACTOR * LOAF_ASPECT) else drawnWidth

/** The cat, scaled to nominal [width] (see [catDrawnWidth]/[catHeight]); renders nothing for [WidgetCat.NONE]. */
@Composable
internal fun CatImage(cat: WidgetCat, width: Dp, modifier: GlanceModifier = GlanceModifier) {
    val res = cat.drawable ?: return
    Image(
        provider = ImageProvider(res),
        contentDescription = null,
        modifier = modifier.size(catDrawnWidth(cat, width), catHeight(cat, width)),
        contentScale = ContentScale.Fit,
    )
}
