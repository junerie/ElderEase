package com.veiren.elderease.ai.rag

import android.content.Context
import android.util.Log
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.data.local.CareNoteDao
import com.veiren.elderease.data.local.CareNoteEntity
import com.veiren.elderease.data.local.KnowledgeChunkDao
import com.veiren.elderease.data.local.KnowledgeChunkEntity
import com.veiren.elderease.data.local.MedicationDao
import com.veiren.elderease.data.local.VitalReadingDao
import com.veiren.elderease.data.local.WellBeingDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RagIngestionManager(
    private val context: Context,
    private val chunkDao: KnowledgeChunkDao,
    private val medicationDao: MedicationDao,
    private val wellBeingDao: WellBeingDao,
    private val careNoteDao: CareNoteDao,
    private val vitalReadingDao: VitalReadingDao? = null,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val embedder: TextEmbedder = BilingualHashingEmbedder()
) {
    companion object {
        private const val TAG = "RagIngestionManager"
        const val CURRENT_KNOWLEDGE_VERSION = 2
        private const val GUIDES_ASSET_PATH = "knowledge/senior_care_guides.json"
    }

    suspend fun ensureBundledKnowledgeIndexed() = withContext(Dispatchers.IO) {
        try {
            val settings = userPreferencesRepository.getSettingsSnapshot()
            val existingCount = chunkDao.countAll()
            if (settings.bundledKnowledgeVersion >= CURRENT_KNOWLEDGE_VERSION && existingCount > 0) {
                return@withContext
            }

            val jsonText = context.assets.open(GUIDES_ASSET_PATH).bufferedReader().use { it.readText() }
            val jsonArray = JSONArray(jsonText)
            val allChunks = mutableListOf<KnowledgeChunkEntity>()

            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.getJSONObject(i)
                val sourceKey = item.getString("sourceKey")
                val title = item.getString("title")
                val category = item.getString("category")
                val content = item.getString("content")

                val drafts = DocumentChunker.chunkDocument(
                    sourceKey = sourceKey,
                    title = title,
                    text = content,
                    category = category,
                    metadataJson = """{"source":"bundled_guide","guideKey":"$sourceKey"}"""
                )
                for (draft in drafts) {
                    allChunks += draftToEntity(draft)
                }
            }

            chunkDao.replaceByCategories(listOf("care_guide", "emergency"), allChunks)
            userPreferencesRepository.setBundledKnowledgeVersion(CURRENT_KNOWLEDGE_VERSION)

            // Sync personal records on initial index as well
            syncMedications()
            syncWellBeing()
            syncAllCareNotes()
            syncUserProfile()
            syncVitals()
            Log.i(TAG, "Indexed ${allChunks.size} bundled senior care chunks")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to index bundled knowledge", e)
        }
    }

    suspend fun syncMedications() = withContext(Dispatchers.IO) {
        try {
            chunkDao.deleteByCategory("medication")
            val meds = medicationDao.getAllActive()
            if (meds.isEmpty()) return@withContext

            val chunks = mutableListOf<KnowledgeChunkEntity>()
            val summaryLines = mutableListOf<String>()

            for (med in meds) {
                val timeStr = String.format(Locale.getDefault(), "%02d:%02d", med.hour, med.minute)
                val dosageText = if (med.dosage.isNotBlank()) " (${med.dosage})" else ""
                val instrText = if (med.instructions.isNotBlank()) " Instructions: ${med.instructions}." else ""
                val text = "Medication: ${med.name}$dosageText. Scheduled daily at $timeStr (${med.daysCsv}).$instrText"

                summaryLines += "- ${med.name}$dosageText at $timeStr${if (med.instructions.isNotBlank()) " - ${med.instructions}" else ""}"

                val drafts = DocumentChunker.chunkDocument(
                    sourceKey = "med_${med.id}",
                    title = "Medication: ${med.name}",
                    text = text,
                    category = "medication",
                    metadataJson = """{"medId":${med.id},"time":"$timeStr"}"""
                )
                drafts.forEach { chunks += draftToEntity(it) }
            }

            val scheduleDrafts = DocumentChunker.chunkDocument(
                sourceKey = "med_schedule_summary",
                title = "My Medication Schedule Today",
                text = "Active daily medications:\n" + summaryLines.joinToString("\n"),
                category = "medication"
            )
            scheduleDrafts.forEach { chunks += draftToEntity(it) }

            chunkDao.insertAll(chunks)
        } catch (e: Exception) {
            Log.e(TAG, "Failed syncing medications to RAG", e)
        }
    }

    suspend fun syncWellBeing() = withContext(Dispatchers.IO) {
        try {
            val recent = wellBeingDao.getRecent(limit = 7)
            if (recent.isEmpty()) {
                chunkDao.deleteBySourceKey("wellbeing_recent")
                return@withContext
            }

            val fmt = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
            val lines = recent.map { log ->
                val dateStr = fmt.format(Date(log.timestamp))
                val notesPart = if (log.notes.isNotBlank()) " (${log.notes})" else ""
                "- $dateStr: Mood was ${log.mood}$notesPart"
            }
            val text = "Recent daily well-being and mood check-ins:\n" + lines.joinToString("\n")
            val drafts = DocumentChunker.chunkDocument(
                sourceKey = "wellbeing_recent",
                title = "Recent Well-Being & Mood History",
                text = text,
                category = "wellbeing"
            )
            chunkDao.replaceBySourceKey("wellbeing_recent", drafts.map { draftToEntity(it) })
        } catch (e: Exception) {
            Log.e(TAG, "Failed syncing well-being logs to RAG", e)
        }
    }

    suspend fun syncCareNote(note: CareNoteEntity) = withContext(Dispatchers.IO) {
        try {
            val sourceKey = "note_${note.id}"
            val fullText = "${note.title} (${note.category.replace('_', ' ')}): ${note.content}"
            val drafts = DocumentChunker.chunkDocument(
                sourceKey = sourceKey,
                title = note.title,
                text = fullText,
                category = "care_note",
                metadataJson = """{"noteId":${note.id},"noteType":"${note.category}"}"""
            )
            chunkDao.replaceBySourceKey(sourceKey, drafts.map { draftToEntity(it) })
        } catch (e: Exception) {
            Log.e(TAG, "Failed syncing care note ${note.id}", e)
        }
    }

    suspend fun deleteCareNoteChunk(noteId: Long) = withContext(Dispatchers.IO) {
        chunkDao.deleteBySourceKey("note_$noteId")
    }

    private suspend fun syncAllCareNotes() {
        val notes = careNoteDao.getAll()
        for (note in notes) {
            syncCareNote(note)
        }
    }

    suspend fun syncUserProfile() = withContext(Dispatchers.IO) {
        try {
            val settings = userPreferencesRepository.getSettingsSnapshot()
            val alias = settings.userAlias
            val contact = settings.emergencyContact
            if (alias.isNullOrBlank() && contact == null) {
                chunkDao.deleteBySourceKey("user_profile")
                return@withContext
            }

            val profileText = buildString {
                if (!alias.isNullOrBlank()) {
                    append("User preferred name / alias: $alias. ")
                }
                if (contact != null) {
                    append("Emergency contact is ${contact.name} at phone number ${contact.phoneNumber}.")
                }
            }
            val drafts = DocumentChunker.chunkDocument(
                sourceKey = "user_profile",
                title = "User Profile & Emergency Contact",
                text = profileText.trim(),
                category = "profile"
            )
            chunkDao.replaceBySourceKey("user_profile", drafts.map { draftToEntity(it) })
        } catch (e: Exception) {
            Log.e(TAG, "Failed syncing user profile to RAG", e)
        }
    }

    suspend fun syncVitals() = withContext(Dispatchers.IO) {
        val dao = vitalReadingDao ?: return@withContext
        try {
            val recent = dao.getRecent(limit = 10)
            if (recent.isEmpty()) {
                chunkDao.deleteBySourceKey("vitals_recent")
                return@withContext
            }

            val fmt = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
            val lines = recent.map { r ->
                val dateStr = fmt.format(Date(r.timestamp))
                val readingText = when (r.type) {
                    "BLOOD_PRESSURE" -> "Blood Pressure ${r.systolicMmHg ?: "-"}/${r.diastolicMmHg ?: "-"} mmHg"
                    "HEART_RATE" -> "Heart Rate ${r.heartRateBpm ?: "-"} bpm"
                    "SPO2" -> "Oxygen SpO2 ${r.spo2Percent ?: "-"}%"
                    else -> r.type
                }
                "- $dateStr: $readingText (${r.severity}, source: ${r.source})"
            }
            val text = "Recent smartwatch and manual health vitals:\n" + lines.joinToString("\n")
            val drafts = DocumentChunker.chunkDocument(
                sourceKey = "vitals_recent",
                title = "Recent Blood Pressure, Heart Rate & Oxygen Readings",
                text = text,
                category = "vitals"
            )
            chunkDao.replaceBySourceKey("vitals_recent", drafts.map { draftToEntity(it) })
        } catch (e: Exception) {
            Log.e(TAG, "Failed syncing vitals to RAG", e)
        }
    }

    private fun draftToEntity(draft: ChunkDraft): KnowledgeChunkEntity {
        val embedding = embedder.embed("${draft.title}\n${draft.content}")
        return KnowledgeChunkEntity(
            sourceKey = draft.sourceKey,
            title = draft.title,
            content = draft.content,
            category = draft.category,
            metadataJson = draft.metadataJson,
            embeddingBlob = EmbeddingCodec.toByteArray(embedding),
            updatedAt = System.currentTimeMillis()
        )
    }
}
