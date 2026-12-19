package com.veiren.elderease.ai.llm

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed class LlmModelState {
    data object NotLoaded : LlmModelState()
    data class Loading(val statusText: String) : LlmModelState()
    data class Ready(val modelName: String, val backendLabel: String) : LlmModelState()
    data class Error(val message: String) : LlmModelState()
}

/** Everyday companion chat. Was 0.4 before the anti-hallucination update. */
const val DEFAULT_TEMPERATURE = 0.3f

/** Health, medicine, vitals and emergency answers: stay as close to the context as possible. */
const val GROUNDED_HEALTH_TEMPERATURE = 0.15f

interface LocalLlmEngine {
    val state: StateFlow<LlmModelState>
    suspend fun loadModel(modelPath: String, useGpu: Boolean): Result<Unit>
    /**
     * @param temperature lower = more literal, fewer invented details. The orchestrator uses
     *   [GROUNDED_HEALTH_TEMPERATURE] for health, medicine and emergency questions.
     */
    fun generateStream(prompt: String, temperature: Float = DEFAULT_TEMPERATURE): Flow<String>
    fun unload()
}
