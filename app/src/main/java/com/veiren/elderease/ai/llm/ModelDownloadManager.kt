package com.veiren.elderease.ai.llm

import android.content.Context
import android.util.Log
import com.veiren.elderease.data.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

sealed class ModelDownloadState {
    data object Idle : ModelDownloadState()
    data class Downloading(
        val modelName: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : ModelDownloadState()

    data class Installing(val modelName: String) : ModelDownloadState()
    data class Completed(val modelName: String, val filePath: String) : ModelDownloadState()
    data class Failed(val modelName: String, val errorMessage: String) : ModelDownloadState()
}

/**
 * Downloads verified ungated LiteRT `.task` models directly inside ElderEase over HTTPS,
 * resolving cross-host CDN redirects cleanly and auto-loading the downloaded model on completion.
 */
class ModelDownloadManager(
    @Suppress("unused") private val context: Context,
    private val modelFileManager: ModelFileManager,
    private val llmEngine: MediaPipeLlmEngine,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    companion object {
        private const val TAG = "ModelDownloadManager"
        private const val MAX_REDIRECTS = 6
        private const val MIN_FREE_SPACE_BYTES = 250L * 1024L * 1024L
        private const val SAFETY_HEADROOM_BYTES = 100L * 1024L * 1024L
        private const val BUFFER_BYTES = 256 * 1024
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _state = MutableStateFlow<ModelDownloadState>(ModelDownloadState.Idle)
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    fun startDownload(spec: RecommendedModelSpec) {
        activeJob?.cancel()
        activeJob = scope.launch {
            val modelsDir = modelFileManager.getModelsDirectory()
            val targetName = spec.fileName.ifBlank {
                spec.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".task"
            }
            val destFile = File(modelsDir, targetName)
            val tempFile = File(modelsDir, "$targetName.tmp")

            try {
                if (modelsDir.usableSpace < MIN_FREE_SPACE_BYTES) {
                    _state.value = ModelDownloadState.Failed(
                        spec.displayName,
                        "Not enough free phone storage. Free up space and try again."
                    )
                    return@launch
                }

                _state.value = ModelDownloadState.Downloading(spec.displayName, 0L, -1L, 0)

                val connection = openConnectionFollowingRedirects(spec.downloadUrl)
                try {
                    val responseCode = connection.responseCode
                    if (responseCode !in 200..299) {
                        _state.value = ModelDownloadState.Failed(
                            spec.displayName,
                            "Download server returned HTTP $responseCode. Please check your internet connection."
                        )
                        return@launch
                    }

                    val totalBytes = connection.contentLengthLong
                    if (totalBytes > 0L && modelsDir.usableSpace < (totalBytes + SAFETY_HEADROOM_BYTES)) {
                        _state.value = ModelDownloadState.Failed(
                            spec.displayName,
                            "Not enough storage for ${spec.sizeHint}. Need at least ${(totalBytes + SAFETY_HEADROOM_BYTES) / (1024 * 1024)} MB free."
                        )
                        return@launch
                    }

                    if (tempFile.exists()) tempFile.delete()

                    connection.inputStream.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(BUFFER_BYTES)
                            var downloaded = 0L
                            var lastPercent = -1
                            var lastEmitBytes = 0L

                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read

                                if (totalBytes > 0L) {
                                    val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    if (pct != lastPercent) {
                                        lastPercent = pct
                                        _state.value = ModelDownloadState.Downloading(
                                            modelName = spec.displayName,
                                            downloadedBytes = downloaded,
                                            totalBytes = totalBytes,
                                            progressPercent = pct
                                        )
                                    }
                                } else if (downloaded - lastEmitBytes >= 512L * 1024L) {
                                    lastEmitBytes = downloaded
                                    _state.value = ModelDownloadState.Downloading(
                                        modelName = spec.displayName,
                                        downloadedBytes = downloaded,
                                        totalBytes = -1L,
                                        progressPercent = 0
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                } finally {
                    connection.disconnect()
                }

                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }

                _state.value = ModelDownloadState.Installing(spec.displayName)
                val settings = userPreferencesRepository.getSettingsSnapshot()
                val loadResult = llmEngine.loadModel(destFile.absolutePath, settings.useGpuBackend)
                if (loadResult.isSuccess) {
                    userPreferencesRepository.setLocalModelPath(destFile.absolutePath)
                    _state.value = ModelDownloadState.Completed(spec.displayName, destFile.absolutePath)
                } else {
                    val reason = loadResult.exceptionOrNull()?.message
                        ?: "Downloaded file could not be activated on this device."
                    _state.value = ModelDownloadState.Failed(spec.displayName, reason)
                }
            } catch (_: CancellationException) {
                if (tempFile.exists()) tempFile.delete()
                _state.value = ModelDownloadState.Idle
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                Log.e(TAG, "Direct download failed for ${spec.displayName}", e)
                _state.value = ModelDownloadState.Failed(
                    spec.displayName,
                    e.message ?: "Download failed. Check your Wi-Fi/data connection and try again."
                )
            }
        }
    }

    fun cancelDownload() {
        activeJob?.cancel()
        activeJob = null
        _state.value = ModelDownloadState.Idle
    }

    fun resetState() {
        if (_state.value !is ModelDownloadState.Downloading && _state.value !is ModelDownloadState.Installing) {
            _state.value = ModelDownloadState.Idle
        }
    }

    private fun openConnectionFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "ElderEase/2.5 (Android)")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Empty redirect location from server (HTTP $code)")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading AI model")
    }
}
