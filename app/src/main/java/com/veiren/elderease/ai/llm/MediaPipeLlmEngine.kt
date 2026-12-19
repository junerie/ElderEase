package com.veiren.elderease.ai.llm

import android.annotation.SuppressLint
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
        private const val PREFS_GUARD = "elderease_llm_guard"
        private const val KEY_PENDING_MODEL_PATH = "pending_model_path"
        private const val KEY_LAST_CRASHED_MODEL = "last_crashed_model"
    }

    private val _state = MutableStateFlow<LlmModelState>(LlmModelState.NotLoaded)
    override val state: StateFlow<LlmModelState> = _state.asStateFlow()

    private val engineMutex = Mutex()
    private var llmInference: LlmInference? = null
    private var loadedModelPath: String? = null

    private val guardPrefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_GUARD, Context.MODE_PRIVATE)
    }

    /**
     * Checks if a previous native C++ / OOM crash occurred mid-load.
     * Clears the pending flag synchronously and switches UI into Safe Mode (Offline Hybrid RAG).
     */
    @SuppressLint("ApplySharedPref")
    fun checkAndRecoverFromPreviousCrash(): String? {
        val pendingPath = guardPrefs.getString(KEY_PENDING_MODEL_PATH, null) ?: return null
        val fileName = File(pendingPath).name
        guardPrefs.edit()
            .remove(KEY_PENDING_MODEL_PATH)
            .putString(KEY_LAST_CRASHED_MODEL, fileName)
            .commit()

        val msg = "Safe Mode: '$fileName' crashed on last load (too large for device RAM or incompatible file). Offline Hybrid RAG is active — please delete it and try a smaller q8/int4 .task file."
        _state.value = LlmModelState.Error(msg)
        Log.e(TAG, msg)
        return pendingPath
    }

    @SuppressLint("ApplySharedPref")
    override suspend fun loadModel(modelPath: String, useGpu: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            val file = File(modelPath)
            val compatibility = ModelFileManager(context).checkModelCompatibility(modelPath)
            if (!compatibility.isCompatible) {
                val msg = compatibility.reason ?: "Model '${file.name}' is incompatible."
                _state.value = LlmModelState.Error(msg)
                return@withContext Result.failure(IllegalArgumentException(msg))
            }

            closeEngineInternal()
            _state.value = LlmModelState.Loading("Loading ${file.name}...")

            // Synchronous commit before touching native C++ so an OOM/SIGABRT triggers Safe Mode on next launch
            guardPrefs.edit().putString(KEY_PENDING_MODEL_PATH, file.absolutePath).commit()

            val requestedBackend = if (useGpu) LlmInference.Backend.GPU else LlmInference.Backend.CPU
            return@withContext try {
                val inference = createInference(file.absolutePath, requestedBackend)
                llmInference = inference
                loadedModelPath = file.absolutePath
                val label = if (useGpu) "GPU" else "CPU"
                _state.value = LlmModelState.Ready(file.name, label)
                Log.i(TAG, "Loaded local model ${file.name} on $label")
                Result.success(Unit)
            } catch (primaryError: Throwable) {
                if (useGpu) {
                    Log.w(TAG, "GPU init failed, retrying on CPU", primaryError)
                    try {
                        val cpuInference = createInference(file.absolutePath, LlmInference.Backend.CPU)
                        llmInference = cpuInference
                        loadedModelPath = file.absolutePath
                        _state.value = LlmModelState.Ready(file.name, "CPU (fallback)")
                        Result.success(Unit)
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
            } finally {
                // Only stays set if the OS killed the process inside native C++
                guardPrefs.edit().remove(KEY_PENDING_MODEL_PATH).commit()
            }
        }
    }

    private fun createInference(modelPath: String, backend: LlmInference.Backend): LlmInference {
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelPath)
            .setMaxTokens(PromptBudget.MODEL_MAX_TOKENS)
            .setPreferredBackend(backend)
            .build()
        return LlmInference.createFromOptions(context.applicationContext, options)
    }

    override fun generateStream(prompt: String, temperature: Float): Flow<String> = callbackFlow {
        val inference = llmInference
        if (inference == null) {
            close(IllegalStateException("Local model is not loaded"))
            return@callbackFlow
        }

        var session: LlmInferenceSession? = null
        try {
            val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTemperature(temperature)
                .setTopK(if (temperature <= GROUNDED_HEALTH_TEMPERATURE) 20 else 40)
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
