package com.veiren.elderease.ai.llm

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class InstalledModel(
    val name: String,
    val path: String,
    val sizeMb: Long
)

data class RecommendedModelSpec(
    val displayName: String,
    val sizeHint: String,
    val downloadUrl: String,
    val notes: String,
    val fileName: String = "",
    val isDirectDownload: Boolean = true
)

/**
 * Verified ungated Apache-2.0 LiteRT .task models on Hugging Face that can be downloaded
 * directly inside ElderEase over HTTPS without any account login.
 */
object DirectModelCatalog {
    val QWEN_05B = RecommendedModelSpec(
        displayName = "Qwen 2.5 0.5B AI (Fast & Phone-Safe)",
        fileName = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
        sizeHint = "521 MB",
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task?download=true",
        notes = "521 MB • 1-tap direct download inside ElderEase (no account needed). Great for 4 GB+ RAM phones."
    )

    val QWEN_15B = RecommendedModelSpec(
        displayName = "Qwen 2.5 1.5B AI (Smart / High RAM)",
        fileName = "Qwen2.5-1.5B-Instruct_seq128_q8_ekv1280.task",
        sizeHint = "1.5 GB",
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_seq128_q8_ekv1280.task?download=true",
        notes = "1.5 GB • 1-tap direct download inside ElderEase (no account needed). Best for 8 GB+ RAM phones."
    )

    val SMOLLM_135M = RecommendedModelSpec(
        displayName = "SmolLM 135M AI (Ultra-Light)",
        fileName = "SmolLM-135M-Instruct_multi-prefill-seq_q8_ekv1280.task",
        sizeHint = "159 MB",
        downloadUrl = "https://huggingface.co/litert-community/SmolLM-135M-Instruct/resolve/main/SmolLM-135M-Instruct_multi-prefill-seq_q8_ekv1280.task?download=true",
        notes = "159 MB • Ultra-fast direct download for older or low-RAM phones (no account needed)."
    )

    val ALL = listOf(QWEN_05B, QWEN_15B, SMOLLM_135M)
}

data class DeviceRamInfo(
    val totalRamGb: Double,
    val availableRamGb: Double,
    val recommendedModelHint: String,
    val recommendedModel: RecommendedModelSpec,
    val openAlternativeModel: RecommendedModelSpec
)

data class ModelCompatibilityResult(
    val isCompatible: Boolean,
    val reason: String? = null
)

/**
 * Pure-Kotlin pre-flight model safety evaluator to catch incompatible formats (e.g. .litertlm, f32)
 * or models too large for the phone's RAM BEFORE invoking MediaPipe native C++ initialization.
 */
object ModelCompatibilityChecker {

    private const val BYTES_PER_MB = 1024L * 1024L

    fun evaluate(
        fileName: String,
        fileSizeBytes: Long,
        totalRamBytes: Long,
        availRamBytes: Long
    ): ModelCompatibilityResult {
        if (fileSizeBytes <= 0L) {
            return ModelCompatibilityResult(
                isCompatible = false,
                reason = "Model file '$fileName' is missing or empty."
            )
        }

        val lower = fileName.lowercase()
        if (lower.endsWith(".litertlm")) {
            return ModelCompatibilityResult(
                isCompatible = false,
                reason = "Unsupported .litertlm format. Please download a .task or .bin file (q8 or int4)."
            )
        }

        if (lower.contains("_f32") || lower.contains("-f32") || lower.contains("fp32")) {
            return ModelCompatibilityResult(
                isCompatible = false,
                reason = "Full-precision f32 models are too large for phones. Please download a q8 or int4 .task file instead."
            )
        }

        val fileSizeMb = (fileSizeBytes / BYTES_PER_MB).coerceAtLeast(1L)
        val totalRamMb = (totalRamBytes / BYTES_PER_MB).coerceAtLeast(1L)
        val availRamMb = (availRamBytes / BYTES_PER_MB).coerceAtLeast(1L)

        // Android kills foreground processes via LMK once model weights + KV cache + runtime exceed safe RAM share
        val maxSafeModelMb = (totalRamMb * 0.42).toLong()
        if (fileSizeMb > maxSafeModelMb) {
            return ModelCompatibilityResult(
                isCompatible = false,
                reason = "'$fileName' (${fileSizeMb} MB) is too large for this phone's ${totalRamMb / 1024.0} GB RAM. Try Qwen 2.5 0.5B q8 (~520 MB) or Gemma 3 1B int4 (~550 MB)."
            )
        }

        val estimatedRequiredMb = (fileSizeMb * 1.45 + 300.0).toLong()
        if (estimatedRequiredMb > availRamMb) {
            return ModelCompatibilityResult(
                isCompatible = false,
                reason = "Not enough free RAM right now (${availRamMb} MB free, need ~${estimatedRequiredMb} MB for '$fileName'). Close background apps or use a smaller q8/int4 .task file."
            )
        }

        return ModelCompatibilityResult(isCompatible = true, reason = null)
    }
}

class ModelFileManager(private val context: Context) {

    private val modelsDir: File
        get() = File(context.filesDir, "models").apply {
            if (!exists()) mkdirs()
        }

    suspend fun importModelFromUri(
        uri: Uri,
        displayName: String,
        onProgress: (Int) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "gemma_local_model.task" }
            val destFile = File(modelsDir, safeName)
            val tempFile = File(modelsDir, "$safeName.tmp")

            val totalBytes = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length
            } ?: -1L

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(1024 * 256)
                    var copied = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (totalBytes > 0L) {
                            val pct = ((copied * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPercent) {
                                lastPercent = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to open selected model file"))

            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            onProgress(100)
            Result.success(destFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun checkModelCompatibility(modelPath: String): ModelCompatibilityResult {
        val file = File(modelPath)
        if (!file.exists()) {
            return ModelCompatibilityResult(
                isCompatible = false,
                reason = "Model file not found: ${file.name}"
            )
        }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        return ModelCompatibilityChecker.evaluate(
            fileName = file.name,
            fileSizeBytes = file.length(),
            totalRamBytes = memInfo.totalMem,
            availRamBytes = memInfo.availMem
        )
    }

    fun listInstalledModels(): List<InstalledModel> {
        return modelsDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                InstalledModel(
                    name = file.name,
                    path = file.absolutePath,
                    sizeMb = (file.length() / (1024L * 1024L)).coerceAtLeast(1L)
                )
            } ?: emptyList()
    }

    fun deleteModel(path: String): Boolean {
        val file = File(path)
        return file.exists() && file.delete()
    }

    fun getModelsDirectory(): File = modelsDir

    fun getDeviceRamInfo(): DeviceRamInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)

        val (recommendedModel, openAlternative) = when {
            totalGb >= 7.5 -> DirectModelCatalog.QWEN_15B to DirectModelCatalog.QWEN_05B
            totalGb >= 3.5 -> DirectModelCatalog.QWEN_05B to DirectModelCatalog.SMOLLM_135M
            else -> DirectModelCatalog.SMOLLM_135M to DirectModelCatalog.QWEN_05B
        }

        return DeviceRamInfo(
            totalRamGb = totalGb,
            availableRamGb = availGb,
            recommendedModelHint = recommendedModel.displayName,
            recommendedModel = recommendedModel,
            openAlternativeModel = openAlternative
        )
    }
}
