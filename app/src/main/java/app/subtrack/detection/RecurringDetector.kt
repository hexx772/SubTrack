package app.subtrack.detection

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.abs

/** One remembered (non-subscription) charge. Only a normalized merchant key is kept, never raw text. */
data class ChargeRecord(
    val merchantKey: String,
    val amount: Double,
    val currency: String,
    val timestamp: Long,
)

/** Pure rules of the recurring-charge heuristic (unit tested). */
object RecurringRules {
    const val DAY_MS = 86_400_000L
    const val MAX_ENTRIES = 200
    const val MAX_AGE_DAYS = 400
    private const val AMOUNT_TOLERANCE = 0.10

    private val DOMAIN_SUFFIX = Regex("""\.(?:com|ru|net|org|kz|by|io|app)(?![\p{L}])""")
    private val NON_ALNUM = Regex("""[^\p{L}\p{N}]""")

    fun merchantKey(merchant: String): String =
        merchant.lowercase().replace('ё', 'е').replace(DOMAIN_SUFFIX, "").replace(NON_ALNUM, "")

    /** Same merchant + currency, amount within +-10%, previous charge 26-35 days or 360-370 days ago. */
    fun isRecurring(history: List<ChargeRecord>, candidate: ChargeRecord): Boolean =
        history.any { e ->
            if (e.merchantKey != candidate.merchantKey || e.currency != candidate.currency) return@any false
            if (abs(e.amount - candidate.amount) > AMOUNT_TOLERANCE * candidate.amount) return@any false
            val days = (candidate.timestamp - e.timestamp) / DAY_MS
            days in 26..35 || days in 360..370
        }

    /** Adds [candidate] (skipping same-day duplicates), drops old entries, caps the size. */
    fun append(history: List<ChargeRecord>, candidate: ChargeRecord): List<ChargeRecord> {
        val cutoff = candidate.timestamp - MAX_AGE_DAYS * DAY_MS
        val duplicate = history.any {
            it.merchantKey == candidate.merchantKey && it.currency == candidate.currency &&
                abs(it.timestamp - candidate.timestamp) < DAY_MS / 2 && it.amount == candidate.amount
        }
        val all = if (duplicate) history else history + candidate
        return all.filter { it.timestamp >= cutoff }.sortedBy { it.timestamp }.takeLast(MAX_ENTRIES)
    }
}

/** Keeps a lightweight on-device history of charges and flags monthly / yearly repeats. */
class RecurringDetector(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    /** Records the charge and returns true when it looks like a recurring (subscription) payment. */
    suspend fun recordAndCheck(
        merchant: String,
        amount: Double,
        currency: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean = mutex.withLock {
        val key = RecurringRules.merchantKey(merchant)
        if (key.isEmpty()) return@withLock false
        val candidate = ChargeRecord(key, amount, currency, now)
        val history = load()
        val recurring = RecurringRules.isRecurring(history, candidate)
        save(RecurringRules.append(history, candidate))
        recurring
    }

    private fun load(): List<ChargeRecord> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let { o ->
                    ChargeRecord(o.getString("m"), o.getDouble("a"), o.getString("c"), o.getLong("t"))
                }
            }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    private fun save(records: List<ChargeRecord>) {
        val array = JSONArray()
        records.forEach { r ->
            array.put(JSONObject().put("m", r.merchantKey).put("a", r.amount).put("c", r.currency).put("t", r.timestamp))
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    private companion object {
        const val PREFS_NAME = "recurring_history"
        const val KEY_HISTORY = "history"
    }
}
