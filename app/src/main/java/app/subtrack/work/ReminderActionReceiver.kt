package app.subtrack.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate

/** "Remind later" on a payment reminder. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(Reminders.KEY_ID, 0L)
        if (id <= 0L) return
        Reminders.snooze(context, id, LocalDate.ofEpochDay(intent.getLongExtra(Reminders.KEY_DATE, 0L)))
        NotificationHelper.cancelReminder(context, id)
    }
}
