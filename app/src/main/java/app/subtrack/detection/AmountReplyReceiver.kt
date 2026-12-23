package app.subtrack.detection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import app.subtrack.appContainer
import app.subtrack.domain.MoneyFormatter
import app.subtrack.work.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Parses what the user types into a free-form amount field: "350", "350,50", "350р", "1 250.5", "$12". */
object AmountInput {
    private val NUMBER = Regex("""\d[\d\s.,]*""")

    fun parse(input: CharSequence?): Double? {
        val s = input?.toString()?.replace(' ', ' ')?.replace(' ', ' ')?.trim().orEmpty()
        if (s.isEmpty()) return null
        val raw = NUMBER.find(s)?.value?.trim()?.trimEnd('.', ',') ?: return null
        return ChargeParser.parseNumber(raw)?.takeIf { it > 0.0 && it < MAX_AMOUNT }
    }

    private const val MAX_AMOUNT = 1.0e12
}

/**
 * Receives the inline reply of the "how much did you spend" notification, fills in the amount of the stored
 * transaction and replaces the notification by a short confirmation.
 */
class AmountReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val remember = when (intent.action) {
            ACTION_REPLY -> false
            ACTION_REPLY_REMEMBER -> true
            else -> return
        }
        val txId = intent.getLongExtra(EXTRA_TX_ID, 0L)
        if (txId <= 0L) return
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_AMOUNT)
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(appContext, txId, reply, remember)
            } catch (e: Exception) {
                // Never crash a receiver; the notification stays as it is.
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, txId: Long, reply: CharSequence?, remember: Boolean) {
        val repo = context.appContainer.transactionRepository
        val tx = repo.get(txId)
        if (tx == null || !tx.needsAmount) {
            NotificationHelper.cancelAmountPrompt(context, txId)
            return
        }
        val amount = AmountInput.parse(reply)
        if (amount == null) {
            // Re-post the prompt (this also stops the "sending" spinner on the reply action).
            NotificationHelper.postAmountPrompt(context, txId, tx.merchant, tx.currency, invalidInput = true)
            return
        }
        repo.setAmount(txId, amount, tx.currency)
        if (remember) context.appContainer.amountRuleRepository.remember(tx, amount, tx.currency, tx.category)
        NotificationHelper.postAmountConfirmation(
            context, txId, MoneyFormatter.format(amount, tx.currency), tx.merchant, remembered = remember,
        )
    }

    companion object {
        const val ACTION_REPLY = "app.subtrack.action.REPLY_AMOUNT"
        const val ACTION_REPLY_REMEMBER = "app.subtrack.action.REPLY_AMOUNT_REMEMBER"
        const val EXTRA_TX_ID = "app.subtrack.extra.AMOUNT_TX_ID"
        const val KEY_AMOUNT = "app.subtrack.key.AMOUNT"
    }
}
