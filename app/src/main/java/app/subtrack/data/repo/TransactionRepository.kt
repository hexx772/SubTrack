package app.subtrack.data.repo

import android.content.Context
import app.subtrack.data.db.SplitDao
import app.subtrack.data.db.TransactionDao
import app.subtrack.data.db.toDomain
import app.subtrack.data.db.toEntity
import app.subtrack.domain.model.AmountSource
import app.subtrack.domain.model.Transaction
import app.subtrack.widget.WidgetUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.YearMonth
import java.time.ZoneId
import app.subtrack.detection.DetectedInserter
import app.subtrack.detection.PrefsLedgerStore
import app.subtrack.detection.ReportLedger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TransactionRepository(private val context: Context, private val dao: TransactionDao, private val splits: SplitDao) {
    private val insertLock = Mutex()

    /** Transactions of [month] in the device time zone, newest first. */
    fun observeMonth(month: YearMonth): Flow<List<Transaction>> {
        val zone = ZoneId.systemDefault()
        val from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return observeRange(from, to)
    }

    /** [fromMillis] inclusive, [toMillis] exclusive; newest first. */
    fun observeRange(fromMillis: Long, toMillis: Long): Flow<List<Transaction>> =
        dao.observeRange(fromMillis, toMillis).map { l -> l.map { it.toDomain() } }

    fun observeRecent(limit: Int): Flow<List<Transaction>> =
        dao.observeRecent(limit).map { l -> l.map { it.toDomain() } }

    fun observe(id: Long): Flow<Transaction?> = dao.observe(id).map { it?.toDomain() }

    /** Transactions saved without an amount (amount = 0), newest first. */
    fun observeNeedsAmount(): Flow<List<Transaction>> = dao.observeNeedsAmount().map { l -> l.map { it.toDomain() } }

    fun observeNeedsAmountCount(): Flow<Int> = dao.observeNeedsAmountCount()

    /** Fills in the amount of a row saved without one and clears [Transaction.needsAmount]. */
    suspend fun setAmount(id: Long, amount: Double, currency: String, source: AmountSource = AmountSource.MANUAL) {
        if (dao.setAmount(id, amount, currency, source.name) > 0) WidgetUpdater.requestUpdate(context)
    }

    suspend fun get(id: Long): Transaction? = dao.get(id)?.toDomain()

    suspend fun upsert(tx: Transaction): Long {
        val id = dao.upsert(tx.toEntity())
        WidgetUpdater.requestUpdate(context)
        return id
    }

    /**
     * Inserts an auto-detected transaction. Returns null when nothing new was added: a re-post, or a second source
     * reporting an operation that is already recorded (see [DetectedInserter]). [notificationKey] tells a re-post of
     * one notification from a second purchase; [genericNames] are default labels that match any merchant.
     */
    suspend fun insertDetected(tx: Transaction, notificationKey: String?, genericNames: Set<String>): Long? =
        insertLock.withLock {
            val id = inserter.add(table, tx, notificationKey, genericNames)
            if (id != null) WidgetUpdater.requestUpdate(context)
            id
        }

    /**
     * "Don't count this app": removes what was auto-recorded from [sourceApp] since [since]. An operation that another
     * source (not in [blocked]) also reported stays and is handed over to that source.
     */
    suspend fun removeRecordedFrom(sourceApp: String, since: Long, blocked: Set<String>) = insertLock.withLock {
        dao.recordedFrom(sourceApp, since).forEach { row ->
            val other = inserter.ledger.sources(row.id).firstOrNull { it != sourceApp && it !in blocked }
            if (other != null) dao.upsert(row.copy(sourceApp = other)) else splits.deleteTransaction(row.id)
        }
        WidgetUpdater.requestUpdate(context)
    }

    private val inserter = DetectedInserter(ReportLedger(PrefsLedgerStore(context)))

    private val table = object : DetectedInserter.Table {
        override suspend fun similar(tx: Transaction, window: Long): List<Transaction> = dao.findSimilar(
            type = tx.type.name,
            currency = tx.currency,
            amount = tx.amount,
            from = tx.timestamp - window,
            to = tx.timestamp + window,
        ).map { it.toDomain() }

        override suspend fun insert(tx: Transaction): Long = dao.insertIgnore(tx.copy(id = 0).toEntity())

        override suspend fun update(tx: Transaction) {
            dao.upsert(tx.toEntity())
        }
    }

    suspend fun delete(id: Long) {
        splits.deleteTransaction(id)
        WidgetUpdater.requestUpdate(context)
    }

    /** Case-insensitive (incl. Cyrillic) search over merchant, note and amount, newest first. */
    suspend fun search(query: String): List<Transaction> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return dao.getAll().asSequence()
            .map { it.toDomain() }
            .filter { t ->
                t.merchant.lowercase().contains(q) || t.note.lowercase().contains(q) ||
                    t.amount.toString().contains(q) || t.category.name.lowercase().contains(q)
            }
            .take(SEARCH_LIMIT)
            .toList()
    }

    private companion object {
        const val SEARCH_LIMIT = 500
    }
}
