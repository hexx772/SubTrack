package app.subtrack.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.action.Action
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.Spacer
import androidx.glance.layout.Row
import androidx.glance.layout.width
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.subtrack.MainActivity
import app.subtrack.R
import app.subtrack.ui.theme.DarkColors
import app.subtrack.ui.theme.LightColors

/** Fallback (pre-Android 12) colors: the app's own handcrafted scheme. */
internal val SubTrackGlanceColors = ColorProviders(light = LightColors, dark = DarkColors)

@Composable
internal fun SubTrackGlanceTheme(content: @Composable () -> Unit) {
    val colors = if (Build.VERSION.SDK_INT >= 31) GlanceTheme.colors else SubTrackGlanceColors
    GlanceTheme(colors = colors, content = content)
}

// ---------- Actions ----------

private fun baseIntent(context: Context, data: String): Intent =
    Intent(context, MainActivity::class.java).apply {
        // Unique data keeps PendingIntents for different targets distinct.
        this.data = Uri.parse(data)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

internal fun openAppAction(context: Context): Action =
    actionStartActivity(baseIntent(context, "subtrack://widget/open"))

internal fun addAction(context: Context): Action =
    actionStartActivity(
        baseIntent(context, "subtrack://widget/add").putExtra(MainActivity.EXTRA_OPEN_ADD, true),
    )

internal fun detailAction(context: Context, id: Long): Action =
    actionStartActivity(
        baseIntent(context, "subtrack://widget/subscription/$id")
            .putExtra(MainActivity.EXTRA_SUBSCRIPTION_ID, id),
    )

internal fun spendingAction(context: Context): Action =
    actionStartActivity(
        baseIntent(context, "subtrack://widget/spending").putExtra(MainActivity.EXTRA_OPEN_SPENDING, true),
    )

internal fun transactionAction(context: Context, id: Long): Action =
    actionStartActivity(
        baseIntent(context, "subtrack://widget/transaction/$id")
            .putExtra(MainActivity.EXTRA_TRANSACTION_ID, id),
    )

/** [type] is "EXPENSE" or "INCOME". */
internal fun addTxAction(context: Context, type: String): Action =
    actionStartActivity(
        baseIntent(context, "subtrack://widget/add-tx/$type").putExtra(MainActivity.EXTRA_ADD_TX_TYPE, type),
    )

// ---------- Building blocks ----------

internal fun textStyle(color: ColorProvider, sizeSp: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = color, fontSize = sizeSp.sp, fontWeight = weight)

/** Rounded widget root. Uses the system radius on Android 12+, a tinted rounded drawable below. */
@Composable
internal fun WidgetRoot(
    background: ColorProvider,
    onClick: Action,
    content: @Composable () -> Unit,
) {
    var modifier = GlanceModifier.fillMaxSize().appWidgetBackground().clickable(onClick)
    if (Build.VERSION.SDK_INT >= 31) {
        modifier = modifier
            .background(background)
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
    }
    Box(modifier = modifier) {
        if (Build.VERSION.SDK_INT < 31) {
            Image(
                provider = ImageProvider(R.drawable.widget_bg_round),
                contentDescription = null,
                modifier = GlanceModifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.tint(background),
            )
        }
        content()
    }
}

/** Tonal M3 circle (primary / secondary / tertiary by [key]) with the first letter of the service. */
@Composable
internal fun LetterAvatar(letter: String, key: Int, p: WidgetPalette, size: Dp, textSizeSp: Int) {
    val (fill, on) = p.accentFor(key)
    Box(
        modifier = GlanceModifier
            .size(size)
            .background(fill)
            .cornerRadius(size / 2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            maxLines = 1,
            style = textStyle(on, textSizeSp, FontWeight.Bold),
        )
    }
}

/** The "+" action pill used in every widget header (same shape as [PillIconButton]). */
@Composable
internal fun AddButton(
    context: Context,
    size: Dp = WD.ButtonH,
    background: ColorProvider = GlanceTheme.colors.primaryContainer,
    foreground: ColorProvider = GlanceTheme.colors.onPrimaryContainer,
) {
    Box(
        modifier = GlanceModifier
            .width(size * 1.25f)
            .height(size)
            .background(background)
            .cornerRadius(size / 2)
            .clickable(addAction(context)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_ic_add),
            contentDescription = context.getString(R.string.widget_add_cd),
            modifier = GlanceModifier.size(WD.IconS),
            colorFilter = ColorFilter.tint(foreground),
        )
    }
}

/** Thin 1dp separator line. */
@Composable
internal fun Divider(color: ColorProvider) {
    Box(modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(color)) {}
}

/** Fully rounded chip (24dp high, 12sp), e.g. "in 3 days". */
@Composable
internal fun Pill(text: String, bg: ColorProvider, fg: ColorProvider, sizeSp: Int = WD.LABEL) {
    Box(
        modifier = GlanceModifier
            .height(WD.ChipH)
            .background(bg)
            .cornerRadius(WD.ChipH / 2)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, maxLines = 1, style = textStyle(fg, sizeSp, FontWeight.Medium))
    }
}

/** Width of the cat for a widget of [widgetWidth]: ~45% of the width, within sensible bounds. */
internal fun catWidthFor(widgetWidth: Dp, fraction: Float = 0.55f, max: Dp = 140.dp): Dp =
    (widgetWidth * fraction).coerceIn(56.dp, max)
