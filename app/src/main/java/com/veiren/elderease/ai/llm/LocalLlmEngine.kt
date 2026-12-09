package com.veiren.elderease.ai.llm

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed class LlmModelState {
    data object NotLoaded : LlmModelState()
    data class Loading(val statusText: String) : LlmModelState()
    data class Ready(val modelName: String, val backendLabel: String) : LlmModelState()
    data class Error(val message: String) : LlmModelState()
}

interface LocalLlmEngine {
    val state: StateFlow<LlmModelState>
    suspend fun loadModel(modelPath: String, useGpu: Boolean): Result<Unit>
    fun generateStream(prompt: String): Flow<String>
    fun unload()
}
