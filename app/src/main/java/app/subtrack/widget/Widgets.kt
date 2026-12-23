package app.subtrack.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Also refreshes every widget on `onUpdate` so a freshly placed widget never shows stale data. */
abstract class SubTrackWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetUpdater.requestUpdate(context)
    }
}

class MonthlyTotalWidgetReceiver : SubTrackWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonthlyTotalWidget()
}

class UpcomingWidgetReceiver : SubTrackWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingWidget()
}

class NextPaymentWidgetReceiver : SubTrackWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextPaymentWidget()
}

class SpendMonthWidgetReceiver : SubTrackWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpendMonthWidget()
}

class CashflowWidgetReceiver : SubTrackWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CashflowWidget()
}

class RecentTxWidgetReceiver : SubTrackWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RecentTxWidget()
}

class CategoriesWidgetReceiver : SubTrackWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CategoriesWidget()
}

class SpendTodayWidgetReceiver : SubTrackWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpendTodayWidget()
}
