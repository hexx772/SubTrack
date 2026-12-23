package app.subtrack.data.repo

import android.content.Context
import app.subtrack.data.db.AmountRuleDao
import app.subtrack.data.db.TransactionDao
import app.subtrack.data.db.toDomain
import app.subtrack.data.db.toEntity
import app.subtrack.detection.RecurringRules
import app.subtrack.domain.model.AmountRule
import app.subtrack.domain.model.AmountSource
import app.subtrack.domain.model.RuleKind
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxType
import app.subtrack.widget.WidgetUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** v4: user-taught rules ("remember this amount" / "this is not an operation"). Only normalized keys are stored. */
class AmountRuleRepository(
    private val context: Context,
    private val dao: AmountRuleDao,
    private val txDao: TransactionDao,
) {
    private val lock = Mutex()

    fun observeAmountRules(): Flow<List<AmountRule>> = dao.observeByKind(RuleKind.AMOUNT.name).map { l -> l.map { it.toDomain() } }

    fun observeIgnoreRules(): Flow<List<AmountRule>> = dao.observeByKind(RuleKind.IGNORE.name).map { l -> l.map { it.toDomain() } }

    suspend fun amountRules(): List<AmountRule> = dao.getByKind(RuleKind.AMOUNT.name).map { it.toDomain() }

    suspend fun ignoreRules(): List<AmountRule> = dao.getByKind(RuleKind.IGNORE.name).map { it.toDomain() }

    suspend fun markUsed(id: Long) = dao.incrementUse(id)

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun updateAmount(id: Long, amount: Double) {
        if (amount > 0.0 && amount.isFinite()) dao.setAmount(id, amount)
    }

    /**
     * Creates or updates the AMOUNT rule of [tx] (merchant + source app) and fills every other amount-less operation of
     * the same merchant from the same app. Returns how many other operations were filled in.
     */
    suspend fun remember(tx: Transaction, amount: Double, currency: String, category: SpendCategory): Int = lock.withLock {
        val key = RecurringRules.merchantKey(tx.merchant)
        if (key.isEmpty() || amount <= 0.0) return@withLock 0
        val existing = dao.getByKind(RuleKind.AMOUNT.name)
            .firstOrNull { it.sourcePackage == tx.sourceApp && it.merchantKey == key }
        val rule = AmountRule(
            id = existing?.id ?: 0,
            kind = RuleKind.AMOUNT,
            merchantKey = key,
            sourcePackage = tx.sourceApp,
            label = tx.merchant.take(LABEL_MAX),
            amount = amount,
            currency = currency,
            category = category,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            useCount = existing?.useCount ?: 0,
        )
        dao.upsert(rule.toEntity())
        fillPending(rule, exceptId = tx.id)
    }

    /** Fills amount-less expenses matching [rule]. Returns the number of filled rows. */
    private suspend fun fillPending(rule: AmountRule, exceptId: Long): Int {
        val amount = rule.amount ?: return 0
        val currency = rule.currency ?: return 0
        var n = 0
        for (row in txDao.getNeedsAmount()) {
            if (row.id == exceptId || row.type != TxType.EXPENSE) continue
            if (row.sourceApp != rule.sourcePackage || RecurringRules.merchantKey(row.merchant) != rule.merchantKey) continue
            if (txDao.setAmount(row.id, amount, currency, AmountSource.RULE.name) > 0) n++
        }
        if (n > 0) WidgetUpdater.requestUpdate(context)
        return n
    }

    /**
     * "This is not an operation": stores an IGNORE rule for the shape of [tx]'s notification. Returns false when the
     * transaction carries no shape (manual / older rows), in which case no rule is created.
     */
    suspend fun ignoreLike(tx: Transaction): Boolean = lock.withLock {
        val shape = tx.shapeHash ?: return@withLock false
        if (tx.sourceApp.isBlank()) return@withLock false
        val key = RecurringRules.merchantKey(tx.merchant)
        val existing = dao.getByKind(RuleKind.IGNORE.name).firstOrNull {
            it.sourcePackage == tx.sourceApp && it.merchantKey == key && it.shapeHash == shape
        }
        dao.upsert(
            AmountRule(
                id = existing?.id ?: 0,
                kind = RuleKind.IGNORE,
                merchantKey = key,
                sourcePackage = tx.sourceApp,
                channelId = tx.sourceChannel,
                shapeHash = shape,
                label = tx.merchant.take(LABEL_MAX),
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                useCount = existing?.useCount ?: 0,
            ).toEntity(),
        )
        true
    }

    private companion object {
        const val LABEL_MAX = 60
    }
}
