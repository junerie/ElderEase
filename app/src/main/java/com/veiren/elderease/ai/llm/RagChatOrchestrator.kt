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
        private val HEALTH_CATEGORIES = setOf("medication", "emergency", "vitals", "care_note")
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

        val modelState = llmEngine.state.value
        val modelReady = modelState is LlmModelState.Ready
        val modelFileName = (modelState as? LlmModelState.Ready)?.modelName
        val bannerPrefix = if (safety.isEmergency && safety.urgentBanner != null) {
            safety.urgentBanner + "\n\n"
        } else ""
        var usedGemma = false
        var answerText = ""

        if (bannerPrefix.isNotEmpty()) {
            emit(
                RagStreamUpdate(
                    partialText = bannerPrefix,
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
            val grounded = buildGroundedPromptWithSource(
                userQuery = trimmed,
                userAlias = alias,
                chunks = retrieval.chunks,
                safety = safety,
                detectedLanguage = detectedLang,
                modelFileName = modelFileName
            )
            val temperature = chooseTemperature(trimmed, retrieval.chunks, safety)
            val rawModelOutput = StringBuilder()
            // Once the live check finds an unsupported number or medicine name, we stop
            // showing tokens and let the model finish quietly (closing a MediaPipe session
            // mid-generation is not safe), then show the grounded fallback instead.
            var blockedByGroundingCheck = false
            try {
                llmEngine.generateStream(grounded.prompt, temperature).collect { token ->
                    rawModelOutput.append(token)
                    if (blockedByGroundingCheck) return@collect
                    val visible = PromptFormatter.cleanModelOutput(rawModelOutput.toString())
                    val liveCheck = AnswerGroundingVerifier.verify(
                        answer = visible,
                        groundingSource = grounded.groundingSource,
                        ignoreTrailingPartial = true
                    )
                    if (!liveCheck.isGrounded) {
                        blockedByGroundingCheck = true
                        Log.w(TAG, "Grounding check blocked live answer: $liveCheck")
                        return@collect
                    }
                    if (visible.isNotEmpty()) {
                        emit(
                            RagStreamUpdate(
                                partialText = bannerPrefix + visible,
                                sources = sources,
                                isEmergency = safety.isEmergency,
                                detectedLanguage = detectedLang,
                                usedLocalGemma = true,
                                retrievalLatencyMs = retrieval.latencyMs,
                                isDone = false
                            )
                        )
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Local model stream failed; falling back to GroundedOfflineResponder", t)
            }

            val candidate = PromptFormatter.cleanModelOutput(rawModelOutput.toString())
            val finalCheck = AnswerGroundingVerifier.verify(candidate, grounded.groundingSource)
            if (!blockedByGroundingCheck && finalCheck.isGrounded && candidate.isNotBlank()) {
                answerText = bannerPrefix + candidate
                usedGemma = true
            } else if (candidate.isNotBlank()) {
                Log.w(TAG, "Model answer replaced by grounded fallback: $finalCheck")
            }
        }

        if (answerText.isBlank()) {
            answerText = GroundedOfflineResponder.buildResponse(
                userQuery = trimmed,
                userAlias = alias,
                retrievedChunks = retrieval.chunks,
                safety = safety
            )
            usedGemma = false
        }

        val finalAnswer = answerText.trim()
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

    /** The prompt sent to the model, plus the text its answer is checked against. */
    data class GroundedPrompt(
        val prompt: String,
        val groundingSource: String
    )

    fun buildGroundedPrompt(
        userQuery: String,
        userAlias: String?,
        chunks: List<RetrievedChunk>,
        safety: SafetyAssessment,
        detectedLanguage: DetectedLanguage = BilingualTextNormalizer.detectLanguage(userQuery),
        modelFileName: String? = null
    ): String = buildGroundedPromptWithSource(
        userQuery, userAlias, chunks, safety, detectedLanguage, modelFileName
    ).prompt

    fun buildGroundedPromptWithSource(
        userQuery: String,
        userAlias: String?,
        chunks: List<RetrievedChunk>,
        safety: SafetyAssessment,
        detectedLanguage: DetectedLanguage = BilingualTextNormalizer.detectLanguage(userQuery),
        modelFileName: String? = null
    ): GroundedPrompt {
        val fittedChunks = PromptBudget.fitChunks(
            chunks.map { chunk ->
                "[${chunk.document.title} | ${chunk.document.category}]\n${chunk.document.content}"
            }
        )
        val contextBlock = if (fittedChunks.isEmpty()) {
            "No matching personal records or care guides were retrieved."
        } else {
            fittedChunks.joinToString("\n\n")
        }
        val question = PromptBudget.truncateQuery(userQuery)

        val languageInstruction = when (detectedLanguage) {
            DetectedLanguage.CEBUANO ->
                "Reply in warm, simple Cebuano/Bisaya; if unsure of a Cebuano medical phrase, use natural Filipino/Taglish instead."
            DetectedLanguage.TAGALOG_TAGLISH ->
                "Reply in warm, respectful Filipino/Taglish (use 'po' gently where natural)."
            DetectedLanguage.ENGLISH ->
                "Reply in warm, clear, simple English."
        }

        val emergencyNote = if (safety.isEmergency) {
            "- URGENT: The user may be experiencing a medical emergency (${safety.matchedSignals.joinToString()}). Tell them to use the red SOS button immediately."
        } else ""

        // Built line by line: trimIndent() on a template with multi-line interpolated context
        // would keep the source indentation, because the inserted lines have no indent.
        val systemText = listOfNotNull(
            "You are ElderEase, a warm, calm, trustworthy companion for an elderly person" +
                (userAlias?.let { " named $it" } ?: "") + ".",
            "Rules:",
            "- Answer in 2 to 4 short, clear, caring sentences easy for a senior to read and hear.",
            "- $languageInstruction",
            "- Use ONLY the facts in [CONTEXT]. Never invent medicine names, doses, times, or health readings.",
            "- Copy any number exactly as written in [CONTEXT]. Do not use numbered lists.",
            "- If [CONTEXT] does not contain the answer, say honestly that you do not know and suggest asking their doctor, pharmacist, or caregiver.",
            "- Never diagnose and never tell them to start, stop, or change a medicine.",
            emergencyNote.ifBlank { null }
        ).joinToString("\n")

        val userText = "[CONTEXT]\n$contextBlock\n\n[USER QUESTION]\n$question"

        val family = PromptFormatter.detectFamily(modelFileName)
        return GroundedPrompt(
            prompt = PromptFormatter.format(family, systemText, userText),
            groundingSource = buildString {
                append(contextBlock).append('\n').append(userQuery)
                userAlias?.let { append('\n').append(it) }
            }
        )
    }

    private fun chooseTemperature(
        query: String,
        chunks: List<RetrievedChunk>,
        safety: SafetyAssessment
    ): Float {
        val healthTopic = safety.isEmergency ||
            GroundedOfflineResponder.isMedicationOrMedicalQuestion(query) ||
            chunks.any { it.document.category in HEALTH_CATEGORIES }
        return if (healthTopic) GROUNDED_HEALTH_TEMPERATURE else DEFAULT_TEMPERATURE
    }
}
