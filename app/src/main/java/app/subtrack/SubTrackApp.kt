package app.subtrack

import android.app.Application
import android.os.Build
import app.subtrack.widget.WidgetPreviews
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import app.subtrack.work.NotificationHelper
import app.subtrack.work.WorkScheduler

class SubTrackApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannels(this)
        WorkScheduler.scheduleAll(this)
        // Expired diagnostics messages go even if the screen is never opened.
        appScope.launch(Dispatchers.IO) { container.diagnostics.prune() }
        // Android 15+: publish the generated widget-picker previews (the real widget composition).
        if (Build.VERSION.SDK_INT >= 35) {
            appScope.launch {
                try {
                    WidgetPreviews.publishAll(this@SubTrackApp)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                }
            }
        }
    }
}
