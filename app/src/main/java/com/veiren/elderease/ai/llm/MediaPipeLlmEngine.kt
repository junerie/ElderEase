package com.veiren.elderease.ai.llm

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class MediaPipeLlmEngine(private val context: Context) : LocalLlmEngine {

    companion object {
        private const val TAG = "MediaPipeLlmEngine"
        private const val MAX_TOKENS = 1024
    }

    private val _state = MutableStateFlow<LlmModelState>(LlmModelState.NotLoaded)
    override val state: StateFlow<LlmModelState> = _state.asStateFlow()

    private val engineMutex = Mutex()
    private var llmInference: LlmInference? = null
    private var loadedModelPath: String? = null

    override suspend fun loadModel(modelPath: String, useGpu: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            val file = File(modelPath)
            if (!file.exists() || file.length() <= 0L) {
                val msg = "Model file not found or empty: ${file.name}"
                _state.value = LlmModelState.Error(msg)
                return@withContext Result.failure(IllegalArgumentException(msg))
            }

            closeEngineInternal()
            _state.value = LlmModelState.Loading("Loading ${file.name}...")

            val requestedBackend = if (useGpu) LlmInference.Backend.GPU else LlmInference.Backend.CPU
            return@withContext try {
                val inference = createInference(file.absolutePath, requestedBackend)
                llmInference = inference
                loadedModelPath = file.absolutePath
                val label = if (useGpu) "GPU" else "CPU"
                _state.value = LlmModelState.Ready(file.name, label)
                Log.i(TAG, "Loaded local Gemma model ${file.name} on $label")
                Result.success(Unit)
            } catch (primaryError: Throwable) {
                if (useGpu) {
                    Log.w(TAG, "GPU init failed, retrying on CPU", primaryError)
                    try {
                        val cpuInference = createInference(file.absolutePath, LlmInference.Backend.CPU)
                        llmInference = cpuInference
                        loadedModelPath = file.absolutePath
                        _state.value = LlmModelState.Ready(file.name, "CPU (fallback)")
                        return@withContext Result.success(Unit)
                    } catch (cpuError: Throwable) {
                        val msg = "Failed to load model on GPU & CPU: ${cpuError.message ?: cpuError::class.java.simpleName}"
                        _state.value = LlmModelState.Error(msg)
                        Result.failure(cpuError)
                    }
                } else {
                    val msg = "Failed to load model: ${primaryError.message ?: primaryError::class.java.simpleName}"
                    _state.value = LlmModelState.Error(msg)
                    Result.failure(primaryError)
                }
            }
        }
    }

    private fun createInference(modelPath: String, backend: LlmInference.Backend): LlmInference {
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelPath)
            .setMaxTokens(MAX_TOKENS)
            .setPreferredBackend(backend)
            .build()
        return LlmInference.createFromOptions(context.applicationContext, options)
    }

    override fun generateStream(prompt: String): Flow<String> = callbackFlow {
        val inference = llmInference
        if (inference == null) {
            close(IllegalStateException("Local Gemma model is not loaded"))
            return@callbackFlow
        }

        var session: LlmInferenceSession? = null
        try {
            val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTemperature(0.4f)
                .setTopK(40)
                .setTopP(0.9f)
                .build()
            session = LlmInferenceSession.createFromOptions(inference, sessionOptions)
            session.addQueryChunk(prompt)
            session.generateResponseAsync { partialResult, done ->
                if (!partialResult.isNullOrEmpty()) {
                    trySend(partialResult)
                }
                if (done) {
                    try {
                        session?.close()
                    } catch (e: Exception) {
                        Log.w(TAG, "Error closing session on completion", e)
                    }
                    close()
                }
            }
        } catch (t: Throwable) {
            try {
                session?.close()
            } catch (_: Exception) {
            }
            close(t)
        }

        awaitClose {
            try {
                session?.close()
            } catch (_: Exception) {
            }
        }
    }

    override fun unload() {
        closeEngineInternal()
        _state.value = LlmModelState.NotLoaded
    }

    private fun closeEngineInternal() {
        try {
            llmInference?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing LlmInference", e)
        } finally {
            llmInference = null
            loadedModelPath = null
        }
    }
}
