package com.veiren.elderease.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicationDao {
    @Query("SELECT * FROM medications ORDER BY hour ASC, minute ASC")
    fun observeAll(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM medications WHERE isActive = 1 ORDER BY hour ASC, minute ASC")
    suspend fun getAllActive(): List<MedicationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MedicationEntity): Long

    @Update
    suspend fun update(entity: MedicationEntity)

    @Query("DELETE FROM medications WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface WellBeingDao {
    @Query("SELECT * FROM well_being_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 30): Flow<List<WellBeingEntity>>

    @Query("SELECT * FROM well_being_logs ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 14): List<WellBeingEntity>

    @Query("SELECT * FROM well_being_logs ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatest(): WellBeingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: WellBeingEntity): Long
}

@Dao
interface CareNoteDao {
    @Query("SELECT * FROM care_notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CareNoteEntity>>

    @Query("SELECT * FROM care_notes ORDER BY updatedAt DESC")
    suspend fun getAll(): List<CareNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CareNoteEntity): Long

    @Update
    suspend fun update(entity: CareNoteEntity)

    @Query("DELETE FROM care_notes WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 10): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface VitalReadingDao {
    @Query("SELECT * FROM vital_readings ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<VitalReadingEntity>>

    @Query("SELECT * FROM vital_readings ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 20): List<VitalReadingEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM vital_readings WHERE externalId = :externalId)")
    suspend fun existsByExternalId(externalId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: VitalReadingEntity): Long

    @Query("DELETE FROM vital_readings WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface KnowledgeChunkDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(chunks: List<KnowledgeChunkEntity>)

    @Query("DELETE FROM knowledge_chunks WHERE sourceKey = :sourceKey")
    suspend fun deleteBySourceKey(sourceKey: String)

    @Query("DELETE FROM knowledge_chunks WHERE category = :category")
    suspend fun deleteByCategory(category: String)

    @Query("SELECT * FROM knowledge_chunks")
    suspend fun getAll(): List<KnowledgeChunkEntity>

    @Query("SELECT * FROM knowledge_chunks WHERE category = :category")
    suspend fun getByCategory(category: String): List<KnowledgeChunkEntity>

    @Query("SELECT COUNT(*) FROM knowledge_chunks")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM knowledge_chunks")
    fun observeCount(): Flow<Int>

    @Query(
        """
        SELECT knowledge_chunks.* FROM knowledge_chunks
        JOIN knowledge_chunks_fts ON knowledge_chunks.id = knowledge_chunks_fts.rowid
        WHERE knowledge_chunks_fts MATCH :matchQuery
        LIMIT :limit
        """
    )
    suspend fun searchFts(matchQuery: String, limit: Int = 20): List<KnowledgeChunkEntity>

    @Transaction
    suspend fun replaceBySourceKey(sourceKey: String, chunks: List<KnowledgeChunkEntity>) {
        deleteBySourceKey(sourceKey)
        if (chunks.isNotEmpty()) {
            insertAll(chunks)
        }
    }

    @Transaction
    suspend fun replaceByCategories(categories: List<String>, chunks: List<KnowledgeChunkEntity>) {
        for (category in categories) {
            deleteByCategory(category)
        }
        if (chunks.isNotEmpty()) {
            insertAll(chunks)
        }
    }
}
