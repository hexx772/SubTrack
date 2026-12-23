package app.subtrack.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Fire-and-forget refresh of all widgets. Safe to call from anywhere. */
    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch { updateAllNow(appContext) }
    }

    /** Suspending refresh, for workers (e.g. the daily reminder worker). Never throws. */
    suspend fun updateAllNow(context: Context) {
        val appContext = context.applicationContext
        refresh(appContext, MonthlyTotalWidget())
        refresh(appContext, UpcomingWidget())
        refresh(appContext, NextPaymentWidget())
        refresh(appContext, SpendMonthWidget())
        refresh(appContext, CashflowWidget())
        refresh(appContext, RecentTxWidget())
        refresh(appContext, CategoriesWidget())
        refresh(appContext, SpendTodayWidget())
    }

    private suspend fun refresh(context: Context, widget: GlanceAppWidget) {
        try {
            // A live Glance session is reused on update(); bumping the state stamp makes it reload data.
            GlanceAppWidgetManager(context).getGlanceIds(widget.javaClass).forEach { id ->
                try {
                    touchWidgetState(context, id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            widget.updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}
