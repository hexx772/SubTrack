package app.subtrack.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY id")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    fun observe(id: Long): Flow<SubscriptionEntity?>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    suspend fun get(id: Long): SubscriptionEntity?

    @Query("SELECT * FROM subscriptions ORDER BY id")
    suspend fun getAll(): List<SubscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SubscriptionEntity): Long

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE subscriptions SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)
}

@Dao
interface DetectedChargeDao {
    @Query("SELECT * FROM detected_charges WHERE status = 'PENDING' ORDER BY detectedAt DESC")
    fun observePending(): Flow<List<DetectedChargeEntity>>

    @Query("SELECT COUNT(*) FROM detected_charges WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM detected_charges WHERE id = :id")
    suspend fun get(id: Long): DetectedChargeEntity?

    @Query("SELECT * FROM detected_charges WHERE serviceKey = :serviceKey")
    suspend fun findByServiceKey(serviceKey: String): List<DetectedChargeEntity>

    @Query("SELECT * FROM detected_charges WHERE merchant = :merchant COLLATE NOCASE")
    suspend fun findByMerchant(merchant: String): List<DetectedChargeEntity>

    @Insert
    suspend fun insert(entity: DetectedChargeEntity): Long

    @Query("UPDATE detected_charges SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)
}

@Dao
interface RatesDao {
    @Query("SELECT * FROM rates_cache WHERE id = 1")
    fun observe(): Flow<RatesCacheEntity?>

    @Query("SELECT * FROM rates_cache WHERE id = 1")
    suspend fun get(): RatesCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: RatesCacheEntity)
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE timestamp >= :from AND timestamp < :to ORDER BY timestamp DESC, id DESC")
    fun observeRange(from: Long, to: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observe(id: Long): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE type = :type AND currency = :currency AND amount = :amount " +
            "AND source = 'NOTIFICATION' AND timestamp BETWEEN :from AND :to",
    )
    suspend fun findSimilar(type: String, currency: String, amount: Double, from: Long, to: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE sourceApp = :sourceApp AND source = 'NOTIFICATION' AND timestamp >= :since")
    suspend fun recordedFrom(sourceApp: String, since: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE needsAmount = 1 ORDER BY timestamp DESC, id DESC")
    fun observeNeedsAmount(): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions WHERE needsAmount = 1")
    fun observeNeedsAmountCount(): Flow<Int>

    @Query("SELECT * FROM transactions WHERE needsAmount = 1")
    suspend fun getNeedsAmount(): List<TransactionEntity>

    @Query(
        "UPDATE transactions SET amount = :amount, currency = :currency, needsAmount = 0, amountSource = :source " +
            "WHERE id = :id",
    )
    suspend fun setAmount(id: Long, amount: Double, currency: String, source: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransactionEntity): Long

    /** Returns -1 when the unique rawHash already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: TransactionEntity): Long

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface AmountRuleDao {
    @Query("SELECT * FROM amount_rules WHERE kind = :kind ORDER BY createdAt DESC, id DESC")
    fun observeByKind(kind: String): Flow<List<AmountRuleEntity>>

    @Query("SELECT * FROM amount_rules WHERE kind = :kind")
    suspend fun getByKind(kind: String): List<AmountRuleEntity>

    @Query("SELECT * FROM amount_rules WHERE id = :id")
    suspend fun get(id: Long): AmountRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AmountRuleEntity): Long

    @Query("UPDATE amount_rules SET amount = :amount WHERE id = :id")
    suspend fun setAmount(id: Long, amount: Double)

    @Query("UPDATE amount_rules SET useCount = useCount + 1 WHERE id = :id")
    suspend fun incrementUse(id: Long)

    @Query("DELETE FROM amount_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
abstract class SplitDao {
    @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE")
    abstract fun observePeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM splits ORDER BY timestamp DESC, id DESC")
    abstract fun observeSplits(): Flow<List<SplitEntity>>

    @Query("SELECT * FROM split_shares")
    abstract fun observeShares(): Flow<List<SplitShareEntity>>

    @Query("SELECT * FROM settlements ORDER BY timestamp DESC, id DESC")
    abstract fun observeSettlements(): Flow<List<SettlementEntity>>

    @Query("SELECT * FROM people")
    abstract suspend fun getPeople(): List<PersonEntity>

    @Insert
    abstract suspend fun insertPerson(entity: PersonEntity): Long

    @Query("SELECT * FROM splits WHERE id = :id")
    abstract suspend fun getSplit(id: Long): SplitEntity?

    @Query("SELECT * FROM split_shares WHERE splitId = :splitId")
    abstract suspend fun getShares(splitId: Long): List<SplitShareEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putSplit(entity: SplitEntity): Long

    @Insert
    abstract suspend fun insertShares(entities: List<SplitShareEntity>)

    @Query("DELETE FROM split_shares WHERE splitId = :splitId")
    abstract suspend fun deleteShares(splitId: Long)

    @Query("DELETE FROM split_shares WHERE splitId IN (SELECT id FROM splits WHERE transactionId = :txId)")
    abstract suspend fun deleteSharesOfTransaction(txId: Long)

    @Query("DELETE FROM splits WHERE id = :id")
    abstract suspend fun deleteSplitRow(id: Long)

    @Query("DELETE FROM splits WHERE transactionId = :txId")
    abstract suspend fun deleteSplitOfTransaction(txId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putSettlement(entity: SettlementEntity): Long

    @Query("DELETE FROM settlements WHERE id = :id")
    abstract suspend fun deleteSettlement(id: Long)

    @Query("UPDATE settlements SET incomeTransactionId = NULL WHERE incomeTransactionId = :txId")
    abstract suspend fun detachIncome(txId: Long)

    @Query("DELETE FROM transactions WHERE id = :id")
    abstract suspend fun deleteTransactionRow(id: Long)

    /** Writes the split and its shares together; an existing [SplitEntity.id] is replaced. */
    @Transaction
    open suspend fun saveSplit(split: SplitEntity, shares: Map<Long, Long>): Long {
        if (split.id != 0L) deleteShares(split.id)
        split.transactionId?.let { deleteSharesOfTransaction(it) }
        val id = putSplit(split)
        insertShares(shares.map { SplitShareEntity(splitId = id, personId = it.key, amountMinor = it.value) })
        return id
    }

    @Transaction
    open suspend fun deleteSplit(id: Long) {
        deleteShares(id)
        deleteSplitRow(id)
    }

    /** Deleting an operation removes its split; a repayment stays, only unlinked. */
    @Transaction
    open suspend fun deleteTransaction(txId: Long) {
        deleteSharesOfTransaction(txId)
        deleteSplitOfTransaction(txId)
        detachIncome(txId)
        deleteTransactionRow(txId)
    }
}
