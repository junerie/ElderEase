package com.veiren.elderease

import android.app.Application
import android.util.Log
import com.veiren.elderease.ai.llm.MediaPipeLlmEngine
import com.veiren.elderease.ai.llm.ModelFileManager
import com.veiren.elderease.ai.llm.RagChatOrchestrator
import com.veiren.elderease.ai.rag.BilingualHashingEmbedder
import com.veiren.elderease.ai.rag.HybridRetriever
import com.veiren.elderease.ai.rag.RagIngestionManager
import com.veiren.elderease.data.CareNoteRepository
import com.veiren.elderease.data.ReminderRepository
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.data.WellBeingRepository
import com.veiren.elderease.data.local.ElderEaseDatabase
import com.veiren.elderease.service.AutomatedVoiceAssistantScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class AppContainer(application: Application) {
    val database: ElderEaseDatabase by lazy { ElderEaseDatabase.getInstance(application) }
    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(application)
    }
    val embedder by lazy { BilingualHashingEmbedder() }
    val hybridRetriever: HybridRetriever by lazy {
        HybridRetriever(database.knowledgeChunkDao(), embedder)
    }
    val ragIngestionManager: RagIngestionManager by lazy {
        RagIngestionManager(
            context = application,
            chunkDao = database.knowledgeChunkDao(),
            medicationDao = database.medicationDao(),
            wellBeingDao = database.wellBeingDao(),
            careNoteDao = database.careNoteDao(),
            userPreferencesRepository = userPreferencesRepository,
            embedder = embedder
        )
    }
    val reminderRepository: ReminderRepository by lazy {
        ReminderRepository(
            medicationDao = database.medicationDao(),
            onChanged = { ragIngestionManager.syncMedications() }
        )
    }
    val wellBeingRepository: WellBeingRepository by lazy {
        WellBeingRepository(
            wellBeingDao = database.wellBeingDao(),
            onChanged = { ragIngestionManager.syncWellBeing() }
        )
    }
    val careNoteRepository: CareNoteRepository by lazy {
        CareNoteRepository(
            careNoteDao = database.careNoteDao(),
            onNoteSaved = { note -> ragIngestionManager.syncCareNote(note) },
            onNoteDeleted = { noteId -> ragIngestionManager.deleteCareNoteChunk(noteId) }
        )
    }
    val llmEngine: MediaPipeLlmEngine by lazy { MediaPipeLlmEngine(application) }
    val modelFileManager: ModelFileManager by lazy { ModelFileManager(application) }
    val ragChatOrchestrator: RagChatOrchestrator by lazy {
        RagChatOrchestrator(
            retriever = hybridRetriever,
            llmEngine = llmEngine,
            chatMessageDao = database.chatMessageDao(),
            userPreferencesRepository = userPreferencesRepository
        )
    }
}

class ElderEaseApplication : Application() {

    companion object {
        private const val TAG = "ElderEaseApplication"
    }

    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        applicationScope.launch {
            try {
                container.ragIngestionManager.ensureBundledKnowledgeIndexed()
                val settings = container.userPreferencesRepository.getSettingsSnapshot()
                if (settings.isAutomatedVoiceAssistantEnabled) {
                    AutomatedVoiceAssistantScheduler(this@ElderEaseApplication).scheduleDailyChecks()
                }
                val savedModelPath = settings.localModelPath
                if (!savedModelPath.isNullOrBlank() && File(savedModelPath).exists()) {
                    container.llmEngine.loadModel(savedModelPath, settings.useGpuBackend)
                }
                Log.i(TAG, "ElderEase v2.0 initialized successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Error during background initialization", e)
            }
        }
    }
}
