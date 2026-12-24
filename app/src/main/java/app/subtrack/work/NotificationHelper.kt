package app.subtrack.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import app.subtrack.MainActivity
import app.subtrack.R
import app.subtrack.detection.AmountReplyReceiver
import app.subtrack.detection.SourceOffReceiver

object NotificationHelper {
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_DETECTION = "detection"
    const val CHANNEL_SPENDING_AMOUNT = "spending_amount"

    const val CHANNEL_SOURCES = "sources"

    private const val TAG_SOURCE = "source"
    private const val TAG_REMINDER = "reminder"
    private const val TAG_DETECTED = "detected"
    private const val TAG_AMOUNT = "amount"
    private const val CONFIRMATION_TIMEOUT_MS = 5_000L

    fun ensureChannels(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_REMINDERS, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.notif_channel_reminders))
                .setDescription(context.getString(R.string.notif_channel_reminders_desc))
                .build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_DETECTION, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.notif_channel_detection))
                .setDescription(context.getString(R.string.notif_channel_detection_desc))
                .build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_SPENDING_AMOUNT, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.notif_channel_amount))
                .setDescription(context.getString(R.string.notif_channel_amount_desc))
                .build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_SOURCES, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.source_channel))
                .build(),
        )
    }

    /** POST_NOTIFICATIONS granted (API 33+) and notifications not blocked for the app. */
    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * Payment / trial reminder; tapping opens the subscription detail. "Cancel subscription" opens the service's own
     * management page ([manageUrl]) or, without one, the detail screen.
     */
    fun postReminder(
        context: Context,
        subscriptionId: Long,
        title: String,
        text: String,
        manageUrl: String,
        paymentDay: Long,
        canSnooze: Boolean,
    ) {
        ensureChannels(context)
        val requestCode = subscriptionId.toInt()
        val intent = openAppIntent(context, "subscription/$subscriptionId")
            .putExtra(MainActivity.EXTRA_SUBSCRIPTION_ID, subscriptionId)
        val manage = if (manageUrl.isBlank()) intent else Intent(Intent.ACTION_VIEW, Uri.parse(manageUrl))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val cancel = PendingIntent.getActivity(
            context, requestCode + CANCEL_REQUEST_OFFSET, manage,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = baseBuilder(context, CHANNEL_REMINDERS, title, text, intent, requestCode)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(R.drawable.ic_notification, context.getString(R.string.notif_action_cancel_sub), cancel)
        if (canSnooze) {
            val later = Intent(context, ReminderActionReceiver::class.java)
                .putExtra(Reminders.KEY_ID, subscriptionId)
                .putExtra(Reminders.KEY_DATE, paymentDay)
            val snooze = PendingIntent.getBroadcast(
                context, requestCode, later, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(R.drawable.ic_notification, context.getString(R.string.notif_action_later), snooze)
        }
        notifySafely(context, TAG_REMINDER, requestCode, builder.build())
    }

    fun cancelReminder(context: Context, subscriptionId: Long) {
        NotificationManagerCompat.from(context).cancel(TAG_REMINDER, subscriptionId.toInt())
    }

    /** "Recording spending from <App>", once per app, with "Don't count". Tapping opens Spending. */
    fun postSourceAdded(context: Context, sourcePackage: String, appName: String) {
        ensureChannels(context)
        val open = openAppIntent(context, "source/$sourcePackage")
            .putExtra(MainActivity.EXTRA_OPEN_SPENDING, true)
        val off = Intent(context, SourceOffReceiver::class.java)
            .setData(Uri.parse("subtrack://source/$sourcePackage"))
            .putExtra(SourceOffReceiver.EXTRA_PACKAGE, sourcePackage)
        val pending = PendingIntent.getBroadcast(
            context, 0, off, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = baseBuilder(
            context, CHANNEL_SOURCES, context.getString(R.string.source_added_title, appName),
            context.getString(R.string.source_added_text), open, sourcePackage.hashCode(),
        )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_notification, context.getString(R.string.source_dont_count), pending)
            .build()
        notifySafely(context, TAG_SOURCE, sourcePackage.hashCode(), notification)
    }

    fun cancelSourceAdded(context: Context, sourcePackage: String) {
        NotificationManagerCompat.from(context).cancel(TAG_SOURCE, sourcePackage.hashCode())
    }

    /** "New subscription detected"; tapping opens the Detected inbox. */
    fun postDetected(context: Context, detectedId: Long, merchant: String, amountText: String?) {
        val title = context.getString(R.string.notif_detected_title)
        val text = if (amountText != null) {
            context.getString(R.string.notif_detected_text_amount, merchant, amountText)
        } else {
            context.getString(R.string.notif_detected_text, merchant)
        }
        val intent = openAppIntent(context, "detected/$detectedId")
            .putExtra(MainActivity.EXTRA_OPEN_DETECTED, true)
        val notification = baseBuilder(context, CHANNEL_DETECTION, title, text, intent, detectedId.toInt())
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        notifySafely(context, TAG_DETECTED, detectedId.toInt(), notification)
    }

    /**
     * "How much did you spend at <merchant>?" with an inline-reply action for a transaction saved without an amount.
     * [invalidInput] re-asks after an unreadable answer. Tapping the notification opens the transaction.
     */
    fun postAmountPrompt(context: Context, txId: Long, merchant: String, currency: String, invalidInput: Boolean = false) {
        ensureChannels(context)
        val question = context.getString(R.string.notif_amount_title, merchant)
        val text = context.getString(if (invalidInput) R.string.notif_amount_invalid else R.string.notif_amount_text)
        val open = openAppIntent(context, "transaction/$txId")
            .putExtra(MainActivity.EXTRA_TRANSACTION_ID, txId)

        // The replies go to our own receiver by explicit component. A RemoteInput needs a MUTABLE PendingIntent (the
        // system fills in the typed text), so exactly the two reply actions are mutable; every other one is immutable.
        val action = replyAction(
            context, txId, AmountReplyReceiver.ACTION_REPLY, txId.toInt(),
            R.string.notif_amount_action, R.string.notif_amount_hint, currency,
        )
        val rememberAction = replyAction(
            context, txId, AmountReplyReceiver.ACTION_REPLY_REMEMBER, txId.toInt() + REMEMBER_REQUEST_OFFSET,
            R.string.notif_amount_action_remember, R.string.notif_amount_hint, currency,
        )

        val notification = baseBuilder(context, CHANNEL_SPENDING_AMOUNT, question, text, open, txId.toInt() + AMOUNT_REQUEST_OFFSET)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .addAction(action)
            .addAction(rememberAction)
            .build()
        notifySafely(context, TAG_AMOUNT, txId.toInt(), notification)
    }

    /** Replaces the prompt by "Recorded: 350 RUB - Merchant"; it dismisses itself after a few seconds. */
    fun postAmountConfirmation(
        context: Context,
        txId: Long,
        amountText: String,
        merchant: String,
        remembered: Boolean = false,
    ) {
        ensureChannels(context)
        val title = context.getString(
            if (remembered) R.string.notif_amount_saved_remembered else R.string.notif_amount_saved, amountText, merchant,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SPENDING_AMOUNT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter(CONFIRMATION_TIMEOUT_MS)
            .build()
        notifySafely(context, TAG_AMOUNT, txId.toInt(), notification)
    }

    fun cancelAmountPrompt(context: Context, txId: Long) {
        NotificationManagerCompat.from(context).cancel(TAG_AMOUNT, txId.toInt())
    }

    private const val AMOUNT_REQUEST_OFFSET = 1_000_000
    private const val REMEMBER_REQUEST_OFFSET = 2_000_000
    private const val CANCEL_REQUEST_OFFSET = 3_000_000

    private fun replyAction(
        context: Context,
        txId: Long,
        intentAction: String,
        requestCode: Int,
        label: Int,
        hint: Int,
        currency: String,
    ): NotificationCompat.Action {
        val replyIntent = Intent(context, AmountReplyReceiver::class.java)
            .setPackage(context.packageName)
            .setAction(intentAction)
            .putExtra(AmountReplyReceiver.EXTRA_TX_ID, txId)
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val replyPending = PendingIntent.getBroadcast(
            context, requestCode, replyIntent, PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
        val remoteInput = RemoteInput.Builder(AmountReplyReceiver.KEY_AMOUNT)
            .setLabel(context.getString(hint, currency))
            .build()
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(label), replyPending)
            .addRemoteInput(remoteInput)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    private fun openAppIntent(context: Context, path: String): Intent =
        Intent(context, MainActivity::class.java).apply {
            // A distinct data URI keeps PendingIntents for different targets from being merged.
            data = Uri.parse("subtrack://open/$path")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

    private fun baseBuilder(
        context: Context,
        channel: String,
        title: String,
        text: String,
        intent: Intent,
        requestCode: Int,
    ): NotificationCompat.Builder {
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
    }

    @SuppressLint("MissingPermission") // guarded by canPost()
    private fun notifySafely(context: Context, tag: String, id: Int, notification: Notification) {
        if (!canPost(context)) return
        try {
            NotificationManagerCompat.from(context).notify(tag, id, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call; nothing to do.
        }
    }
}
