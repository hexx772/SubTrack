package app.subtrack.data.repo

import android.content.Context
import app.subtrack.data.db.SubscriptionDao
import app.subtrack.data.db.toDomain
import app.subtrack.data.db.toEntity
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.widget.WidgetUpdater
import app.subtrack.work.WorkScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SubscriptionRepository(private val context: Context, private val dao: SubscriptionDao) {
    fun observeAll(): Flow<List<Subscription>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observe(id: Long): Flow<Subscription?> = dao.observe(id).map { it?.toDomain() }

    suspend fun get(id: Long): Subscription? = dao.get(id)?.toDomain()

    suspend fun getAll(): List<Subscription> = dao.getAll().map { it.toDomain() }

    suspend fun upsert(sub: Subscription): Long {
        val id = dao.upsert(sub.toEntity())
        WidgetUpdater.requestUpdate(context)
        WorkScheduler.checkRemindersNow(context)
        return id
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        WidgetUpdater.requestUpdate(context)
    }

    suspend fun setStatus(id: Long, status: SubscriptionStatus) {
        dao.setStatus(id, status.name)
        WidgetUpdater.requestUpdate(context)
    }
}
