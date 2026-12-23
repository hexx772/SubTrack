package app.subtrack.data.repo

import app.subtrack.data.db.DetectedChargeDao
import app.subtrack.data.db.toDomain
import app.subtrack.data.db.toEntity
import app.subtrack.domain.model.DetectedCharge
import app.subtrack.domain.model.DetectionKind
import app.subtrack.domain.model.DetectionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DetectedChargeRepository(private val dao: DetectedChargeDao) {
    fun observePending(): Flow<List<DetectedCharge>> = dao.observePending().map { l -> l.map { it.toDomain() } }

    fun observePendingCount(): Flow<Int> = dao.observePendingCount()

    suspend fun get(id: Long): DetectedCharge? = dao.get(id)?.toDomain()

    /** Returns the new id, or null if a duplicate already exists. */
    suspend fun add(charge: DetectedCharge): Long? {
        val existing = if (charge.serviceKey != null) {
            dao.findByServiceKey(charge.serviceKey)
        } else {
            dao.findByMerchant(charge.merchant)
        }
        val duplicate = if (charge.kind == DetectionKind.INSTALLED_APP && charge.serviceKey != null) {
            existing.any { it.kind == DetectionKind.INSTALLED_APP }
        } else {
            val cutoff = charge.detectedAt - DUPLICATE_WINDOW_MS
            existing.any {
                (it.status == DetectionStatus.PENDING || it.status == DetectionStatus.DISMISSED) &&
                    it.detectedAt >= cutoff
            }
        }
        if (duplicate) return null
        return dao.insert(charge.copy(id = 0).toEntity())
    }

    suspend fun setStatus(id: Long, status: DetectionStatus) = dao.setStatus(id, status.name)

    private companion object {
        const val DUPLICATE_WINDOW_MS = 25L * 24 * 60 * 60 * 1000
    }
}
