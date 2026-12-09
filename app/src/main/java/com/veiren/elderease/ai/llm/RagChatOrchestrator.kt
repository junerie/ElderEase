package com.veiren.elderease.ai.llm

import android.util.Log
import com.veiren.elderease.ai.rag.BilingualTextNormalizer
import com.veiren.elderease.ai.rag.DetectedLanguage
import com.veiren.elderease.ai.rag.HybridRetriever
import com.veiren.elderease.ai.rag.RetrievedChunk
import com.veiren.elderease.ai.rag.SafetyAssessment
import com.veiren.elderease.ai.rag.SafetyGuardrails
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.data.local.ChatMessageDao
import com.veiren.elderease.data.local.ChatMessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class RagStreamUpdate(
    val partialText: String,
    val sources: List<String>,
    val isEmergency: Boolean,
    val detectedLanguage: DetectedLanguage,
    val usedLocalGemma: Boolean,
    val retrievalLatencyMs: Long,
    val isDone: Boolean
)

class RagChatOrchestrator(
    private val retriever: HybridRetriever,
    private val llmEngine: LocalLlmEngine,
    private val chatMessageDao: ChatMessageDao,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    companion object {
        private const val TAG = "RagChatOrchestrator"
    }

    fun observeChatHistory(): Flow<List<ChatMessageEntity>> = chatMessageDao.observeAll()

    suspend fun clearChatHistory() {
        chatMessageDao.clearAll()
    }

    fun askStream(
        userQuery: String,
        persistToChat: Boolean = true
    ): Flow<RagStreamUpdate> = flow {
        val trimmed = userQuery.trim()
        if (trimmed.isEmpty()) return@flow

        val detectedLang = BilingualTextNormalizer.detectLanguage(trimmed)

        if (persistToChat) {
            chatMessageDao.insert(
                ChatMessageEntity(
                    text = trimmed,
                    isUser = true,
                    timestamp = System.currentTimeMillis()
                )
            )
        }

        val safety = SafetyGuardrails.assessSafety(trimmed)
        val retrieval = retriever.retrieveFromDatabase(trimmed, topK = 3)
        val sources = retrieval.chunks.map { it.document.title }.distinct()
        val alias = userPreferencesRepository.getUserAliasOnce()

        val modelReady = llmEngine.state.value is LlmModelState.Ready
        val finalAnswerBuilder = StringBuilder()
        var usedGemma = false

        if (safety.isEmergency && safety.urgentBanner != null) {
            finalAnswerBuilder.append(safety.urgentBanner).append("\n\n")
            emit(
                RagStreamUpdate(
                    partialText = finalAnswerBuilder.toString(),
                    sources = sources,
                    isEmergency = true,
                    detectedLanguage = detectedLang,
                    usedLocalGemma = modelReady,
                    retrievalLatencyMs = retrieval.latencyMs,
                    isDone = false
                )
            )
        }

        if (modelReady) {
            val prompt = buildGroundedPrompt(
                userQuery = trimmed,
                userAlias = alias,
                chunks = retrieval.chunks,
                safety = safety,
                detectedLanguage = detectedLang
            )
            try {
                llmEngine.generateStream(prompt).collect { token ->
                    usedGemma = true
                    finalAnswerBuilder.append(token)
                    emit(
                        RagStreamUpdate(
                            partialText = finalAnswerBuilder.toString().trim(),
                            sources = sources,
                            isEmergency = safety.isEmergency,
                            detectedLanguage = detectedLang,
                            usedLocalGemma = true,
                            retrievalLatencyMs = retrieval.latencyMs,
                            isDone = false
                        )
                    )
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Local Gemma stream failed; falling back to GroundedOfflineResponder", t)
            }
        }

        if (finalAnswerBuilder.toString().removePrefix(safety.urgentBanner.orEmpty()).isBlank()) {
            val fallbackText = GroundedOfflineResponder.buildResponse(
                userQuery = trimmed,
                userAlias = alias,
                retrievedChunks = retrieval.chunks,
                safety = safety
            )
            finalAnswerBuilder.clear()
            finalAnswerBuilder.append(fallbackText)
            usedGemma = false
        }

        val finalAnswer = finalAnswerBuilder.toString().trim()
        if (persistToChat) {
            chatMessageDao.insert(
                ChatMessageEntity(
                    text = finalAnswer,
                    isUser = false,
                    sourcesCsv = sources.joinToString("|"),
                    isEmergencyWarning = safety.isEmergency,
                    timestamp = System.currentTimeMillis()
                )
            )
        }

        emit(
            RagStreamUpdate(
                partialText = finalAnswer,
                sources = sources,
                isEmergency = safety.isEmergency,
                detectedLanguage = detectedLang,
                usedLocalGemma = usedGemma,
                retrievalLatencyMs = retrieval.latencyMs,
                isDone = true
            )
        )
    }.flowOn(Dispatchers.IO)

    fun buildGroundedPrompt(
        userQuery: String,
        userAlias: String?,
        chunks: List<RetrievedChunk>,
        safety: SafetyAssessment,
        detectedLanguage: DetectedLanguage = BilingualTextNormalizer.detectLanguage(userQuery)
    ): String {
        val contextBlock = if (chunks.isEmpty()) {
            "No matching personal records or care guides were retrieved."
        } else {
            chunks.joinToString("\n\n") { chunk ->
                "[${chunk.document.title} | ${chunk.document.category}]\n${chunk.document.content}"
            }
        }

        val languageInstruction = when (detectedLanguage) {
            DetectedLanguage.CEBUANO ->
                "Reply in warm, simple Cebuano/Bisaya; if unsure of a Cebuano medical phrase, use natural Filipino/Taglish instead."
            DetectedLanguage.TAGALOG_TAGLISH ->
                "Reply in warm, respectful Filipino/Taglish (use 'po' gently where natural)."
            DetectedLanguage.ENGLISH ->
                "Reply in warm, clear, simple English."
        }

        val emergencyNote = if (safety.isEmergency) {
            "URGENT: The user may be experiencing a medical emergency (${safety.matchedSignals.joinToString()}). Tell them to use the red SOS button immediately."
        } else ""

        return """
            You are ElderEase, a warm, calm, trustworthy companion for an elderly person${userAlias?.let { " named $it" } ?: ""}.
            Rules:
            - Answer in 2 to 4 short, clear, caring sentences easy for a senior to read and hear.
            - $languageInstruction
            - Use ONLY the facts in [CONTEXT] below. Never invent medication names, dosages, or times.
            - If the context does not contain the answer, honestly say so and suggest checking with their doctor, pharmacist, or caregiver.
            $emergencyNote

            [CONTEXT]
            $contextBlock

            [USER QUESTION]
            $userQuery

            [ANSWER]
        """.trimIndent()
    }
}
