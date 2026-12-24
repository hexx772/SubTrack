package app.subtrack.detection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.subtrack.appContainer
import app.subtrack.work.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** "Don't count" on the "recording spending from <App>" notification: switches the app off and undoes its records. */
class SourceOffReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val source = intent.getStringExtra(EXTRA_PACKAGE) ?: return
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = appContext.appContainer
                val before = container.sourceRepository.reject(source)
                if (before != null && before.auto) {
                    container.transactionRepository.removeRecordedFrom(
                        source, before.addedAt, container.sourceRepository.blocked(),
                    )
                }
                NotificationHelper.cancelSourceAdded(appContext, source)
            } catch (e: Exception) {
                // Never crash a receiver; the switch in Settings still works.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_PACKAGE = "app.subtrack.extra.SOURCE_PACKAGE"
    }
}
