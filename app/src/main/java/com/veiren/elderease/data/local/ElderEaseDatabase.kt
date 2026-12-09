package com.veiren.elderease.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MedicationEntity::class,
        WellBeingEntity::class,
        CareNoteEntity::class,
        ChatMessageEntity::class,
        VitalReadingEntity::class,
        KnowledgeChunkEntity::class,
        KnowledgeChunkFtsEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ElderEaseDatabase : RoomDatabase() {

    abstract fun medicationDao(): MedicationDao
    abstract fun wellBeingDao(): WellBeingDao
    abstract fun careNoteDao(): CareNoteDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun vitalReadingDao(): VitalReadingDao
    abstract fun knowledgeChunkDao(): KnowledgeChunkDao

    companion object {
        @Volatile
        private var INSTANCE: ElderEaseDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS vital_readings (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        externalId TEXT,
                        type TEXT NOT NULL,
                        systolicMmHg INTEGER,
                        diastolicMmHg INTEGER,
                        heartRateBpm INTEGER,
                        spo2Percent INTEGER,
                        source TEXT NOT NULL,
                        severity TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): ElderEaseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ElderEaseDatabase::class.java,
                    "elderease.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
