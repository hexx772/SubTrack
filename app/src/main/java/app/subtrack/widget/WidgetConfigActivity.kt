package app.subtrack.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.widthIn
import android.util.Log
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import app.subtrack.R
import app.subtrack.ui.theme.SubTrackTheme
import kotlinx.coroutines.launch

/**
 * Per-widget settings (cat + background style). Launched by the launcher when a widget is placed
 * and from the widget's "Reconfigure" menu. Back = RESULT_CANCELED, so the launcher drops a widget
 * that was just being added; "Done" = RESULT_OK.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Transparent bars; icon colour follows the system light/dark theme (matches SubTrackTheme).
        enableEdgeToEdge()
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Back / cancel => RESULT_CANCELED: the launcher removes a widget that was just being added.
        setResult(RESULT_CANCELED, resultIntent())
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val cls = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)
            ?.provider?.className.orEmpty()
        val kind = when {
            cls.endsWith("UpcomingWidgetReceiver") -> WidgetKind.UPCOMING
            cls.endsWith("NextPaymentWidgetReceiver") -> WidgetKind.NEXT
            cls.endsWith("SpendMonthWidgetReceiver") -> WidgetKind.SPEND_MONTH
            cls.endsWith("CashflowWidgetReceiver") -> WidgetKind.CASHFLOW
            cls.endsWith("RecentTxWidgetReceiver") -> WidgetKind.RECENT
            cls.endsWith("CategoriesWidgetReceiver") -> WidgetKind.CATEGORIES
            cls.endsWith("SpendTodayWidgetReceiver") -> WidgetKind.SPEND_TODAY
            else -> WidgetKind.MONTHLY
        }
                val appContext = applicationContext

        setContent {
            SubTrackTheme {
                var loaded by remember { mutableStateOf(false) }
                var cat by remember { mutableStateOf(kind.defaultCat) }
                var bg by remember { mutableStateOf(kind.defaultBg) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    try {
                        val gid = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                        val look = getAppWidgetState(appContext, PreferencesGlanceStateDefinition, gid).toLook(kind)
                        cat = look.cat
                        bg = look.bg
                    } catch (_: Exception) {
                    }
                    loaded = true
                }

                ConfigScreen(
                    kind = kind,
                    cat = cat,
                    bg = bg,
                    ready = loaded,
                    onCat = { cat = it },
                    onBg = { bg = it },
                    onDone = {
                        scope.launch {
                            try {
                                val gid: GlanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, gid) { prefs ->
                                    prefs.toMutablePreferences().apply {
                                        this[WidgetCatKey] = cat.id
                                        this[WidgetBgKey] = bg.id
                                        this[WidgetStampKey] = System.nanoTime()
                                    }
                                }
                            } catch (_: Exception) {
                            }
                            // Re-render every widget with fresh data and the new look.
                            WidgetUpdater.updateAllNow(appContext)
                            setResult(RESULT_OK, resultIntent())
                            finish()
                        }
                    },
                )
            }
        }
    }

    private fun resultIntent(): Intent =
        Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)

    companion object {
        /** Not used internally; handy for deep links/tests. */
        fun intent(context: Context, appWidgetId: Int): Intent =
            Intent(context, WidgetConfigActivity::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
    }
}

@Composable
private fun ConfigScreen(
    kind: WidgetKind,
    cat: WidgetCat,
    bg: WidgetBg,
    ready: Boolean,
    onCat: (WidgetCat) -> Unit,
    onBg: (WidgetBg) -> Unit,
    onDone: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.widget_config_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(16.dp))
                WidgetPreview(kind, cat, bg)

                Spacer(Modifier.height(24.dp))
                SectionTitle(stringResource(R.string.widget_config_cat))
                Spacer(Modifier.height(8.dp))
                CatGroupLabel(stringResource(R.string.widget_cat_group_lying))
                CatGrid(WidgetCat.entries.filter { !it.sitting }, cat, onCat)
                CatGroupLabel(stringResource(R.string.widget_cat_group_sitting))
                CatGrid(WidgetCat.entries.filter { it.sitting }, cat, onCat)

                Spacer(Modifier.height(14.dp))
                SectionTitle(stringResource(R.string.widget_config_bg))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetBg.entries.forEach { b ->
                        FilterChip(
                            selected = b == bg,
                            onClick = { onBg(b) },
                            label = { Text(bgLabel(b)) },
                        )
                    }
                }
            }
            Button(
                onClick = onDone,
                enabled = ready,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.widget_config_done))
            }
        }
    }
}

@Composable
private fun CatGroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
    )
}

/** 3-column grid of cat tiles. */
@Composable
private fun CatGrid(cats: List<WidgetCat>, selected: WidgetCat, onCat: (WidgetCat) -> Unit) {
    cats.chunked(3).forEach { rowItems ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            rowItems.forEach { c ->
                CatCard(c, selected = c == selected, modifier = Modifier.weight(1f)) { onCat(c) }
            }
            repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun bgLabel(b: WidgetBg): String = stringResource(
    when (b) {
        WidgetBg.TONAL -> R.string.widget_bg_tonal
        WidgetBg.SURFACE -> R.string.widget_bg_surface
        WidgetBg.SOFT -> R.string.widget_bg_soft
    },
)

@Composable
private fun catLabel(c: WidgetCat): String = stringResource(
    when (c) {
        WidgetCat.NONE -> R.string.widget_cat_none
        WidgetCat.CALICO -> R.string.widget_cat_calico
        WidgetCat.BLACK -> R.string.widget_cat_black
        WidgetCat.GINGER -> R.string.widget_cat_ginger
        WidgetCat.GREY -> R.string.widget_cat_grey
        WidgetCat.LOAF_CALICO -> R.string.widget_cat_loaf_calico
        WidgetCat.LOAF_BLACK -> R.string.widget_cat_loaf_black
        WidgetCat.LOAF_GINGER -> R.string.widget_cat_loaf_ginger
        WidgetCat.LOAF_GREY -> R.string.widget_cat_loaf_grey
    },
)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun CatCard(cat: WidgetCat, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) scheme.primaryContainer else scheme.surfaceVariant)
            .then(if (selected) Modifier.border(BorderStroke(2.dp, scheme.primary), shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1.7f), contentAlignment = Alignment.Center) {
            val res = cat.drawable
            if (res != null) {
                Image(
                    painter = painterResource(res),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text("—", style = MaterialTheme.typography.headlineMedium, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = catLabel(cat),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        )
    }
}

// ---------- Live preview: the REAL widget composition, rendered like the launcher renders the widget ----------

@Composable
private fun WidgetPreview(kind: WidgetKind, cat: WidgetCat, style: WidgetBg) {
    val context = LocalContext.current
    var views by remember { mutableStateOf<RemoteViews?>(null) }
    LaunchedEffect(kind, cat, style) {
        views = WidgetPreviews.renderConfigPreview(context.applicationContext, kind, WidgetLook(cat, style))
    }
    val cell = kind.defaultCell()
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.widthIn(max = cell.width).fillMaxWidth().height(cell.height),
            factory = { FrameLayout(it) },
            update = { frame ->
                val rv = views
                if (rv != null) {
                    try {
                        val v = rv.apply(frame.context, frame)
                        frame.removeAllViews()
                        frame.addView(v, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                    } catch (e: Exception) {
                        Log.w("WidgetConfig", "preview apply failed", e)
                    }
                }
            },
        )
    }
}
