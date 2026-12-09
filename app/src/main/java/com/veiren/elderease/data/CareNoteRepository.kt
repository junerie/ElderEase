package com.veiren.elderease.data

import com.veiren.elderease.data.local.CareNoteDao
import com.veiren.elderease.data.local.CareNoteEntity
import kotlinx.coroutines.flow.Flow

class CareNoteRepository(
    private val careNoteDao: CareNoteDao,
    private val onNoteSaved: (suspend (CareNoteEntity) -> Unit)? = null,
    private val onNoteDeleted: (suspend (Long) -> Unit)? = null
) {
    fun observeAllNotes(): Flow<List<CareNoteEntity>> = careNoteDao.observeAll()

    suspend fun getAllNotes(): List<CareNoteEntity> = careNoteDao.getAll()

    suspend fun saveNote(
        title: String,
        content: String,
        category: String = "personal_note"
    ): Long {
        val entity = CareNoteEntity(
            title = title.trim(),
            content = content.trim(),
            category = category,
            updatedAt = System.currentTimeMillis()
        )
        val insertedId = careNoteDao.insert(entity)
        val saved = entity.copy(id = insertedId)
        onNoteSaved?.invoke(saved)
        return insertedId
    }

    suspend fun deleteNote(noteId: Long) {
        careNoteDao.deleteById(noteId)
        onNoteDeleted?.invoke(noteId)
    }
}
