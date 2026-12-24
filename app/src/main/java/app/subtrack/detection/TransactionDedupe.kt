package app.subtrack.detection

import kotlin.math.abs

/** A second source that reported [id]; [key] identifies the notification. */
data class Report(
    val id: Long,
    val time: Long,
    val app: String,
    val hash: String?,
    val merchant: String,
    val shape: String?,
    /** Every source that reported this operation, with the key of its notification ("" when unknown). */
    val seen: Map<String, String>,
)

sealed interface Match {
    /** The same source told the same thing again. */
    data object Repeat : Match

    /** Another source reporting the operation [id]. */
    data class SecondSource(val id: Long) : Match
}

/**
 * Duplicate rule for two notification transactions already known to share type + amount + currency (pure, tested):
 * another app within 3 minutes (SMS + bank push); the same app within 1 minute; the same shape or merchant within
 * 2 minutes whatever the arrival time (a re-post of the same message); or an identical raw hash.
 */
object TransactionDedupe {
    const val CROSS_SOURCE_MS = 3L * 60 * 1000
    const val SAME_APP_MS = 60_000L
    const val SAME_TEXT_MS = 2L * 60 * 1000

    /**
     * What the new report [time]/[app] of an already recorded type + amount + currency is; null = a new operation.
     * One record takes at most one report per source, so two purchases that each arrive from a bank and a wallet stay
     * two. From one source, different notification keys are different operations.
     */
    fun match(
        existing: List<Report>,
        time: Long, app: String, hash: String?, merchant: String, shape: String?, key: String,
        generic: Set<String> = emptySet(),
    ): Match? {
        if (hash != null && existing.any { it.hash == hash }) return Match.Repeat
        val repeated = existing.any { e ->
            val previousKey = e.seen[app]
            (e.app == app || previousKey != null) &&
                (key.isEmpty() || previousKey.isNullOrEmpty() || previousKey == key) &&
                isDuplicate(e.time, app, null, e.merchant, e.shape, time, app, hash, merchant, shape)
        }
        if (repeated) return Match.Repeat
        return existing
            .filter { it.app != app && app !in it.seen }
            .filter { abs(it.time - time) <= CROSS_SOURCE_MS && compatible(it.merchant, merchant, generic) }
            .minByOrNull { abs(it.time - time) }
            ?.let { Match.SecondSource(it.id) }
    }

    /** Can two sources mean the same shop by [a] and [b]? Unknown, transliterated or partly equal names can. */
    fun compatible(a: String, b: String, generic: Set<String> = emptySet()): Boolean {
        if (a in generic || b in generic) return true
        val x = RecurringRules.merchantKey(a)
        val y = RecurringRules.merchantKey(b)
        if (x.isEmpty() || y.isEmpty() || x in y || y in x) return true
        if (cyrillic(x) != cyrillic(y)) return true
        val words = x.split(' ').filter { it.length >= 4 }.toSet()
        return y.split(' ').any { it in words }
    }

    private fun cyrillic(s: String) = s.any { it in '\u0400'..'\u04FF' }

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
