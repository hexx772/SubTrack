package app.subtrack.detection

import kotlin.math.abs

/**
 * Duplicate rule for two notification transactions already known to share type + amount + currency (pure, tested):
 * another app within 3 minutes (SMS + bank push); the same app within 1 minute; the same shape or merchant within
 * 2 minutes whatever the arrival time (a re-post of the same message); or an identical raw hash.
 */
object TransactionDedupe {
    const val CROSS_SOURCE_MS = 3L * 60 * 1000
    const val SAME_APP_MS = 60_000L
    const val SAME_TEXT_MS = 2L * 60 * 1000

    fun isDuplicate(
        eTime: Long, eApp: String, eHash: String?, eMerchant: String, eShape: String?,
        time: Long, app: String, hash: String?, merchant: String, shape: String?,
    ): Boolean {
        val gap = abs(eTime - time)
        if (hash != null && eHash == hash) return true
        if (eApp != app) return gap <= CROSS_SOURCE_MS
        if (gap <= SAME_APP_MS) return true
        val sameText = (shape != null && shape == eShape) || RecurringRules.merchantKey(eMerchant) == RecurringRules.merchantKey(merchant)
        return sameText && gap <= SAME_TEXT_MS
    }
}
