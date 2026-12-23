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
import app.subtrack.detection.TransactionDedupe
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
     * Inserts an auto-detected transaction. Returns null when it is a duplicate: the same [Transaction.rawHash], or the
     * same type + amount + currency already recorded from a notification within [CROSS_SOURCE_WINDOW_MS] (another app,
     * e.g. SMS + bank push) / [SAME_APP_WINDOW_MS] (same app posting the same push twice across a minute boundary).
     */
    suspend fun insertDetected(tx: Transaction): Long? = insertLock.withLock {
        val hash = tx.rawHash
        // Amount-less rows have nothing to compare by amount: only the unique rawHash guards them.
        val similar = if (tx.needsAmount) emptyList() else dao.findSimilar(
            type = tx.type.name,
            currency = tx.currency,
            amount = tx.amount,
            from = tx.timestamp - CROSS_SOURCE_WINDOW_MS,
            to = tx.timestamp + CROSS_SOURCE_WINDOW_MS,
        )
        val duplicate = similar.any { e ->
            TransactionDedupe.isDuplicate(
                e.timestamp, e.sourceApp, e.rawHash, e.merchant, e.shapeHash,
                tx.timestamp, tx.sourceApp, hash, tx.merchant, tx.shapeHash,
            )
        }
        if (duplicate) return@withLock null
        val id = dao.insertIgnore(tx.copy(id = 0).toEntity())
        id.takeIf { it > 0 }?.also { WidgetUpdater.requestUpdate(context) }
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
        const val CROSS_SOURCE_WINDOW_MS = 3L * 60 * 1000
        const val SEARCH_LIMIT = 500
    }
}
