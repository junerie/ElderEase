package com.veiren.elderease.data

import com.veiren.elderease.data.local.VitalReadingDao
import com.veiren.elderease.data.local.VitalReadingEntity
import kotlinx.coroutines.flow.Flow

class VitalsRepository(
    private val vitalReadingDao: VitalReadingDao,
    private val onChanged: (suspend () -> Unit)? = null
) {
    fun observeRecent(limit: Int = 50): Flow<List<VitalReadingEntity>> =
        vitalReadingDao.observeRecent(limit)

    suspend fun getRecent(limit: Int = 20): List<VitalReadingEntity> =
        vitalReadingDao.getRecent(limit)

    suspend fun saveReading(entity: VitalReadingEntity): Long {
        val insertedId = vitalReadingDao.insert(entity)
        onChanged?.invoke()
        return insertedId
    }

    suspend fun insertIfNew(entity: VitalReadingEntity): Boolean {
        val extId = entity.externalId
        if (!extId.isNullOrBlank() && vitalReadingDao.existsByExternalId(extId)) {
            return false
        }
        vitalReadingDao.insert(entity)
        onChanged?.invoke()
        return true
    }

    suspend fun deleteReading(id: Long) {
        vitalReadingDao.deleteById(id)
        onChanged?.invoke()
    }
}
