package app.subtrack.data.repo

import android.content.Context
import app.subtrack.data.db.PersonEntity
import app.subtrack.data.db.SettlementEntity
import app.subtrack.data.db.SplitDao
import app.subtrack.data.db.SplitEntity
import app.subtrack.domain.Balance
import app.subtrack.domain.DebtCalculator
import app.subtrack.domain.Person
import app.subtrack.domain.Settlement
import app.subtrack.domain.SpendAdjustments
import app.subtrack.domain.Split
import app.subtrack.widget.WidgetUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Everything about shared expenses. */
data class Ledger(
    val people: List<Person> = emptyList(),
    val splits: List<Split> = emptyList(),
    val settlements: List<Settlement> = emptyList(),
) {
    val balances: List<Balance> = DebtCalculator.balances(splits, settlements)
    val adjustments: SpendAdjustments = SpendAdjustments.of(splits, settlements)
    fun name(personId: Long): String = people.firstOrNull { it.id == personId }?.name.orEmpty()
}

class SplitRepository(private val context: Context, private val dao: SplitDao) {
    private val peopleLock = Mutex()

    val ledger: Flow<Ledger> = combine(
        dao.observePeople(),
        dao.observeSplits(),
        dao.observeShares(),
        dao.observeSettlements(),
    ) { people, splits, shares, settlements ->
        val bySplit = shares.groupBy { it.splitId }
        Ledger(
            people = people.map { Person(it.id, it.name) },
            splits = splits.map { s ->
                s.toDomain(bySplit[s.id].orEmpty().associate { it.personId to it.amountMinor })
            },
            settlements = settlements.map {
                Settlement(it.id, it.personId, it.currency, it.amountMinor, it.timestamp, it.incomeTransactionId)
            },
        )
    }.distinctUntilChanged()

    val adjustments: Flow<SpendAdjustments> = ledger.map { it.adjustments }

    suspend fun currentAdjustments(): SpendAdjustments = adjustments.first()

    /** Id of the person called [name] (case-insensitive), created on first use. */
    suspend fun person(name: String): Long = peopleLock.withLock {
        val clean = name.trim()
        dao.getPeople().firstOrNull { it.name.equals(clean, ignoreCase = true) }?.id
            ?: dao.insertPerson(PersonEntity(name = clean, createdAt = System.currentTimeMillis()))
    }

    suspend fun save(split: Split): Long {
        val id = dao.saveSplit(
            SplitEntity(
                id = split.id, transactionId = split.transactionId, title = split.title, currency = split.currency,
                totalMinor = split.totalMinor, myShareMinor = split.myShareMinor, payerId = split.payerId,
                timestamp = split.timestamp,
            ),
            split.shares,
        )
        changed()
        return id
    }

    suspend fun deleteSplit(id: Long) {
        dao.deleteSplit(id)
        changed()
    }

    suspend fun settle(settlement: Settlement): Long {
        val id = dao.putSettlement(
            SettlementEntity(
                settlement.id, settlement.personId, settlement.currency, settlement.amountMinor,
                settlement.timestamp, settlement.incomeTransactionId,
            ),
        )
        changed()
        return id
    }

    suspend fun deleteSettlement(id: Long) {
        dao.deleteSettlement(id)
        changed()
    }

    private fun changed() = WidgetUpdater.requestUpdate(context)

    private fun SplitEntity.toDomain(shares: Map<Long, Long>) =
        Split(id, transactionId, title, currency, totalMinor, myShareMinor, payerId, timestamp, shares)
}
