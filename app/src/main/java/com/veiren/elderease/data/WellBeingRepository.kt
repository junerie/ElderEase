package com.veiren.elderease.data

import com.veiren.elderease.data.local.WellBeingDao
import com.veiren.elderease.data.local.WellBeingEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Date

class WellBeingRepository(
    private val wellBeingDao: WellBeingDao,
    private val onChanged: (suspend () -> Unit)? = null
) {
    suspend fun saveResponse(response: WellBeingResponse): Long {
        val id = wellBeingDao.insert(
            WellBeingEntity(
                timestamp = response.date.time,
                mood = response.mood.name,
                notes = response.notes.trim()
            )
        )
        onChanged?.invoke()
        return id
    }

    fun getLatestResponse(): Flow<WellBeingResponse?> {
        return wellBeingDao.observeRecent(1).map { list ->
            list.firstOrNull()?.toDomain()
        }
    }

    fun observeRecentResponses(limit: Int = 30): Flow<List<WellBeingResponse>> {
        return wellBeingDao.observeRecent(limit).map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getRecentResponses(limit: Int = 14): List<WellBeingResponse> {
        return wellBeingDao.getRecent(limit).map { it.toDomain() }
    }

    private fun WellBeingEntity.toDomain(): WellBeingResponse {
        val parsedMood = try {
            Mood.valueOf(mood)
        } catch (_: IllegalArgumentException) {
            Mood.OKAY
        }
        return WellBeingResponse(
            id = id,
            date = Date(timestamp),
            mood = parsedMood,
            notes = notes
        )
    }
}
