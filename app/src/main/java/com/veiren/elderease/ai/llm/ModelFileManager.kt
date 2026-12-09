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

data class DeviceRamInfo(
    val totalRamGb: Double,
    val availableRamGb: Double,
    val recommendedModelHint: String
)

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

    fun getDeviceRamInfo(): DeviceRamInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val hint = when {
            totalGb >= 7.5 -> "Gemma 2 2B / Gemma 3n INT4 (.task)"
            totalGb >= 3.5 -> "Gemma 3 1B INT4 (.task)"
            else -> "Lite / 1B INT4 (.task) or Offline Hybrid RAG mode"
        }
        return DeviceRamInfo(totalGb, availGb, hint)
    }
}
