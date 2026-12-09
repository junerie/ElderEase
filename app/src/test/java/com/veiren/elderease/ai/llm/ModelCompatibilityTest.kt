package com.veiren.elderease.ai.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCompatibilityTest {

    private val mb = 1024L * 1024L
    private val gb = 1024L * mb

    @Test
    fun rejectsFullPrecisionF32AndLitertlmFiles() {
        val f32Result = ModelCompatibilityChecker.evaluate(
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_f32_ekv1280.task",
            fileSizeBytes = 1500L * mb,
            totalRamBytes = 8L * gb,
            availRamBytes = 4L * gb
        )
        assertFalse("Should reject f32 models", f32Result.isCompatible)
        assertTrue(f32Result.reason!!.contains("f32", ignoreCase = true))

        val litertlmResult = ModelCompatibilityChecker.evaluate(
            fileName = "gemma3-1b.litertlm",
            fileSizeBytes = 550L * mb,
            totalRamBytes = 8L * gb,
            availRamBytes = 4L * gb
        )
        assertFalse("Should reject .litertlm files", litertlmResult.isCompatible)
        assertTrue(litertlmResult.reason!!.contains("litertlm", ignoreCase = true))
    }

    @Test
    fun rejectsOversizedModelOnLowRamPhone() {
        val oversized = ModelCompatibilityChecker.evaluate(
            fileName = "Qwen2.5-1.5B-Instruct_q8_ekv1280.task",
            fileSizeBytes = 2500L * mb,
            totalRamBytes = 4L * gb,
            availRamBytes = 2L * gb
        )
        assertFalse("Should reject 2500 MB model on 4 GB phone", oversized.isCompatible)
    }

    @Test
    fun acceptsQuantized05BModelWhenRamIsSufficient() {
        val ok = ModelCompatibilityChecker.evaluate(
            fileName = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            fileSizeBytes = 520L * mb,
            totalRamBytes = 6L * gb,
            availRamBytes = 2500L * mb
        )
        assertTrue("Should accept 520 MB q8 model with 2.5 GB free RAM", ok.isCompatible)
    }

    @Test
    fun directCatalogSpecsUseHttpsResolveUrlsAndFitTargetRamTiers() {
        assertTrue(DirectModelCatalog.ALL.size == 3)
        DirectModelCatalog.ALL.forEach { spec ->
            assertTrue("Spec ${spec.displayName} should support direct download", spec.isDirectDownload)
            assertTrue("Spec ${spec.displayName} should end with .task", spec.fileName.endsWith(".task"))
            assertTrue(
                "Spec ${spec.displayName} URL must use HuggingFace resolve/main",
                spec.downloadUrl.startsWith("https://huggingface.co/") &&
                    spec.downloadUrl.contains("/resolve/main/") &&
                    spec.downloadUrl.endsWith(".task?download=true")
            )
        }

        assertTrue(
            ModelCompatibilityChecker.evaluate(
                fileName = DirectModelCatalog.SMOLLM_135M.fileName,
                fileSizeBytes = 159L * mb,
                totalRamBytes = 2L * gb,
                availRamBytes = 1L * gb
            ).isCompatible
        )
        assertTrue(
            ModelCompatibilityChecker.evaluate(
                fileName = DirectModelCatalog.QWEN_05B.fileName,
                fileSizeBytes = 521L * mb,
                totalRamBytes = 4L * gb,
                availRamBytes = 2L * gb
            ).isCompatible
        )
        assertTrue(
            ModelCompatibilityChecker.evaluate(
                fileName = DirectModelCatalog.QWEN_15B.fileName,
                fileSizeBytes = 1495L * mb,
                totalRamBytes = 8L * gb,
                availRamBytes = 4L * gb
            ).isCompatible
        )
    }
}
