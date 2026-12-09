package com.veiren.elderease.data.local

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey

@Entity(tableName = "medications")
data class MedicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dosage: String = "",
    val instructions: String = "",
    val hour: Int,
    val minute: Int,
    val daysCsv: String = "Daily",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "well_being_logs")
data class WellBeingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val mood: String,
    val notes: String = ""
)

@Entity(tableName = "care_notes")
data class CareNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "personal_note", // personal_note, allergy, doctor_note, family
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val isUser: Boolean,
    val sourcesCsv: String = "",
    val isEmergencyWarning: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "vital_readings")
data class VitalReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val externalId: String? = null,
    val type: String, // BLOOD_PRESSURE, HEART_RATE, SPO2
    val systolicMmHg: Int? = null,
    val diastolicMmHg: Int? = null,
    val heartRateBpm: Int? = null,
    val spo2Percent: Int? = null,
    val source: String = "MANUAL", // HEALTH_CONNECT, MANUAL, VOICE
    val severity: String = "NORMAL", // NORMAL, WATCH, URGENT
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "knowledge_chunks")
data class KnowledgeChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceKey: String,
    val title: String,
    val content: String,
    val category: String, // medication, wellbeing, care_note, care_guide, emergency, profile
    val metadataJson: String = "{}",
    val embeddingBlob: ByteArray,
    val updatedAt: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as KnowledgeChunkEntity
        if (id != other.id) return false
        if (sourceKey != other.sourceKey) return false
        if (title != other.title) return false
        if (content != other.content) return false
        if (category != other.category) return false
        if (metadataJson != other.metadataJson) return false
        if (!embeddingBlob.contentEquals(other.embeddingBlob)) return false
        if (updatedAt != other.updatedAt) return false
        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + sourceKey.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + content.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + metadataJson.hashCode()
        result = 31 * result + embeddingBlob.contentHashCode()
        result = 31 * result + updatedAt.hashCode()
        return result
    }
}

@Fts4(contentEntity = KnowledgeChunkEntity::class)
@Entity(tableName = "knowledge_chunks_fts")
data class KnowledgeChunkFtsEntity(
    val title: String,
    val content: String,
    val category: String
)
