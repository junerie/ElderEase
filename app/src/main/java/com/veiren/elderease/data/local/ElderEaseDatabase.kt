package com.veiren.elderease.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MedicationEntity::class,
        WellBeingEntity::class,
        CareNoteEntity::class,
        ChatMessageEntity::class,
        KnowledgeChunkEntity::class,
        KnowledgeChunkFtsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ElderEaseDatabase : RoomDatabase() {

    abstract fun medicationDao(): MedicationDao
    abstract fun wellBeingDao(): WellBeingDao
    abstract fun careNoteDao(): CareNoteDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun knowledgeChunkDao(): KnowledgeChunkDao

    companion object {
        @Volatile
        private var INSTANCE: ElderEaseDatabase? = null

        fun getInstance(context: Context): ElderEaseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ElderEaseDatabase::class.java,
                    "elderease.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
