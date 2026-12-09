package com.veiren.elderease.data

import com.veiren.elderease.data.local.MedicationDao
import com.veiren.elderease.data.local.MedicationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReminderRepository(
    private val medicationDao: MedicationDao,
    private val onChanged: (suspend () -> Unit)? = null
) {
    fun getActiveReminders(): Flow<List<Reminder>> {
        return medicationDao.observeAll().map { list ->
            list.filter { it.isActive }.map { it.toDomain() }
        }
    }

    fun observeAllReminders(): Flow<List<Reminder>> {
        return medicationDao.observeAll().map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getAllActiveReminders(): List<Reminder> {
        return medicationDao.getAllActive().map { it.toDomain() }
    }

    suspend fun saveReminder(reminder: Reminder): Long {
        val insertedId = medicationDao.insert(reminder.toEntity())
        onChanged?.invoke()
        return insertedId
    }

    suspend fun updateReminder(reminder: Reminder) {
        medicationDao.update(reminder.toEntity())
        onChanged?.invoke()
    }

    suspend fun deleteReminder(reminderId: Long) {
        medicationDao.deleteById(reminderId)
        onChanged?.invoke()
    }

    private fun MedicationEntity.toDomain(): Reminder {
        val parsedDays = daysCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("Daily") }
        return Reminder(
            id = id,
            medicationName = name,
            dosage = dosage,
            instructions = instructions,
            hour = hour,
            minute = minute,
            days = parsedDays,
            isActive = isActive
        )
    }

    private fun Reminder.toEntity(): MedicationEntity {
        return MedicationEntity(
            id = id,
            name = medicationName.trim(),
            dosage = dosage.trim(),
            instructions = instructions.trim(),
            hour = hour,
            minute = minute,
            daysCsv = days.joinToString(", ").ifBlank { "Daily" },
            isActive = isActive
        )
    }
}
