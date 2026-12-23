package app.subtrack.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Reschedules the workers after a reboot or an app update; the catch-up run then posts anything missed. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            WorkScheduler.scheduleAll(context)
        }
    }
}
