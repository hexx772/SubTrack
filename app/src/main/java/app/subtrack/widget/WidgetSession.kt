package app.subtrack.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState

/** Bumped by [WidgetUpdater] / the config screen so that live Glance sessions reload the data. */
internal val WidgetStampKey = longPreferencesKey("widget_stamp")

/**
 * Provides widget content whose data is (re)loaded *inside* the composition.
 *
 * Glance reuses a running session on [GlanceAppWidget.update]: `provideGlance` is NOT called again,
 * only the widget state is re-read. Data loaded once before `provideContent` would therefore stay
 * stale forever; here a change of [WidgetStampKey] re-triggers the load.
 */
internal suspend fun GlanceAppWidget.provideSnapshotContent(
    context: Context,
    content: @Composable (data: WidgetSnapshot, prefs: Preferences) -> Unit,
) = provideLoadedContent({ WidgetDataLoader.load(context) }, content)

/** Same as [provideSnapshotContent] for any data type (the spending widgets use [SpendSnapshot]). */
internal suspend fun <T> GlanceAppWidget.provideLoadedContent(
    load: suspend () -> T,
    content: @Composable (data: T, prefs: Preferences) -> Unit,
) {
    val initial = load()
    provideContent {
        val prefs = currentState<Preferences>()
        val stamp = prefs[WidgetStampKey] ?: 0L
        var data by remember { mutableStateOf(initial) }
        LaunchedEffect(stamp) { data = load() }
        content(data, prefs)
    }
}

internal suspend fun touchWidgetState(context: Context, id: GlanceId) {
    updateAppWidgetState(context, id) { it[WidgetStampKey] = System.nanoTime() }
}
