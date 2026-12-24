package app.subtrack.detection

import android.content.Context
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Private SharedPreferences store of the [ReportLedger]: row ids, package names and notification keys only. */
class PrefsLedgerStore(context: Context) : BalanceStore {
    private val prefs by lazy { context.applicationContext.getSharedPreferences("report_ledger", Context.MODE_PRIVATE) }
    override fun read(): String? = prefs.getString("rows", null)
    override fun write(json: String) {
        prefs.edit().putString("rows", json).apply()
    }
}

/** Which sources reported each recorded operation. Single reports are only needed for minutes, pairs for weeks. */
class ReportLedger(private val store: BalanceStore) {
    @Serializable
    private data class Row(val t: Long, val seen: Map<String, String>)

    private val serializer = MapSerializer(String.serializer(), Row.serializer())

    private fun load(): Map<String, Row> = try {
        store.read()?.let { Json.decodeFromString(serializer, it) } ?: emptyMap()
    } catch (e: Exception) {
        emptyMap()
    }

    fun seen(id: Long): Map<String, String> = load()[id.toString()]?.seen.orEmpty()

    fun sources(id: Long): Set<String> = seen(id).keys

    fun add(id: Long, app: String, key: String, time: Long) {
        val all = load().toMutableMap()
        all[id.toString()] = Row(time, (all[id.toString()]?.seen.orEmpty()) + (app to key))
        all.entries.removeAll { time - it.value.t > if (it.value.seen.size > 1) PAIR_MS else SINGLE_MS }
        if (all.size > MAX) all.keys.removeAll(all.entries.sortedBy { it.value.t }.take(all.size - MAX).map { it.key }.toSet())
        store.write(Json.encodeToString(serializer, all))
    }

    private companion object {
        const val SINGLE_MS = 60L * 60 * 1000
        const val PAIR_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX = 300
    }
}

/** Stores an auto-detected operation once, however many times and from however many sources it is reported. */
class DetectedInserter(val ledger: ReportLedger) {

    interface Table {
        /** Notification rows of the same type, currency and amount within [window] of [tx]. */
        suspend fun similar(tx: Transaction, window: Long): List<Transaction>

        /** Returns the new id, or a value <= 0 when the raw hash already exists. */
        suspend fun insert(tx: Transaction): Long

        suspend fun update(tx: Transaction)
    }

    /** The id of a new row, or null when the operation was already recorded. */
    suspend fun add(table: Table, tx: Transaction, notificationKey: String?, generic: Set<String>): Long? {
        val key = notificationKey.orEmpty()
        // Amount-less rows have nothing to compare by amount: only the unique rawHash guards them.
        val rows = if (tx.needsAmount) emptyList() else table.similar(tx, TransactionDedupe.CROSS_SOURCE_MS)
        val reports = rows.map {
            Report(it.id, it.timestamp, it.sourceApp, it.rawHash, it.merchant, it.shapeHash, ledger.seen(it.id))
        }
        val match = TransactionDedupe.match(
            reports, tx.timestamp, tx.sourceApp, tx.rawHash, tx.merchant, tx.shapeHash, key, generic,
        )
        when (match) {
            Match.Repeat -> return null
            is Match.SecondSource -> {
                val row = rows.first { it.id == match.id }
                if (ledger.seen(row.id).isEmpty()) ledger.add(row.id, row.sourceApp, "", row.timestamp)
                ledger.add(row.id, tx.sourceApp, key, tx.timestamp)
                val merged = merge(row, tx, generic)
                if (merged != row) table.update(merged)
                return null
            }
            null -> Unit
        }
        val id = table.insert(tx)
        if (id <= 0) return null
        ledger.add(id, tx.sourceApp, key, tx.timestamp)
        return id
    }

    /** Keeps what the better report knows: a bank's source, a real merchant, a real category. */
    private fun merge(row: Transaction, other: Transaction, generic: Set<String>): Transaction {
        val better = PaymentSources.detailRank(other.sourceApp) > PaymentSources.detailRank(row.sourceApp)
        val merchant = if (row.merchant in generic && other.merchant !in generic) other.merchant else row.merchant
        val category = if (row.category == SpendCategory.OTHER) other.category else row.category
        val merged = row.copy(merchant = merchant, category = category)
        return if (!better) {
            merged
        } else {
            merged.copy(sourceApp = other.sourceApp, sourceChannel = other.sourceChannel, shapeHash = other.shapeHash)
        }
    }
}
