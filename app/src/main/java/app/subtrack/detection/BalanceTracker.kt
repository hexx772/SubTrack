package app.subtrack.detection

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.math.abs

/** Persistence of [BalanceTracker]; a single JSON document. */
interface BalanceStore {
    fun read(): String?
    fun write(json: String)
}

/** Private SharedPreferences store. Holds only numbers, currencies and timestamps - never notification text. */
class PrefsBalanceStore(context: Context) : BalanceStore {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun read(): String? = prefs.getString(KEY, null)

    override fun write(json: String) {
        prefs.edit().putString(KEY, json).apply()
    }

    private companion object {
        const val FILE = "balance_tracker"
        const val KEY = "balances"
    }
}

class InMemoryBalanceStore(private var json: String? = null) : BalanceStore {
    override fun read(): String? = json
    override fun write(json: String) {
        this.json = json
    }
}

/** Change of a card / account balance between two notifications; [delta] = new - previous (0 when unchanged). */
data class BalanceChange(val delta: Double, val currency: String) {
    val amount: Double get() = abs(delta)
}

/**
 * Remembers the last balance announced per card / account (key = package + optional card mask) so that a later
 * notification that has a balance but no amount can be turned into |previous - new|.
 */
class BalanceTracker(private val store: BalanceStore) {

    @Serializable
    private data class Entry(val v: Double, val c: String, val t: Long)

    private val serializer = MapSerializer(String.serializer(), Entry.serializer())
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    private fun load(): MutableMap<String, Entry> = try {
        store.read()?.let { json.decodeFromString(serializer, it).toMutableMap() } ?: mutableMapOf()
    } catch (e: Exception) {
        mutableMapOf()
    }

    /** Currency of the last remembered balance for [key], if any. */
    @Synchronized
    fun lastCurrency(key: String): String? = load()[key]?.c

    /**
     * Records [value] as the current balance of [key] and returns how it differs from the previous one - or null when
     * there is no usable previous balance (none, older than [MAX_AGE_MS], or in another currency).
     */
    @Synchronized
    fun observe(key: String, value: Double, currency: String, now: Long): BalanceChange? {
        val all = load()
        val prev = all[key]
        // A replayed older notification must neither overwrite nor be compared with a newer balance.
        if (prev != null && now < prev.t) return null
        val change = if (prev != null && prev.c == currency && now - prev.t <= MAX_AGE_MS) {
            BalanceChange(value - prev.v, currency)
        } else {
            null
        }
        all[key] = Entry(value, currency, now)
        // Keep the document small: drop entries nobody updates any more.
        all.entries.removeAll { now - it.value.t > FORGET_AFTER_MS }
        if (all.size > MAX_KEYS) {
            val oldest = all.entries.sortedBy { it.value.t }.take(all.size - MAX_KEYS).map { it.key }.toSet()
            all.keys.removeAll(oldest)
        }
        try {
            store.write(json.encodeToString(serializer, all))
        } catch (e: Exception) {
            // Persisting is best effort.
        }
        return change
    }

    companion object {
        const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
        private const val FORGET_AFTER_MS = 90L * 24 * 60 * 60 * 1000
        private const val MAX_KEYS = 64

        /** package + "*1234" when a card mask is known, else just the package. */
        fun key(sourcePackage: String, mask: String?): String =
            if (mask.isNullOrBlank()) sourcePackage else "$sourcePackage*$mask"
    }
}
