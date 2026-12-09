package com.veiren.elderease.ai.rag

import kotlin.math.sqrt

/**
 * Zero-dependency, deterministic bilingual feature-hashing embedder using Weinberger signed hashing
 * across expanded unigrams, bigrams, and character 4-grams. Runs on any JVM/Android CPU in <1ms.
 */
class BilingualHashingEmbedder(
    override val dimensions: Int = 256
) : TextEmbedder {

    override fun embed(text: String): FloatArray {
        val vector = FloatArray(dimensions)
        val tokens = BilingualTextNormalizer.tokenize(text, expandSynonyms = true)
        if (tokens.isEmpty()) return vector

        // 1. Weighted unigrams
        for (token in tokens) {
            addSignedFeature(vector, "u:$token", weight = 1.6f)
            // Character 4-grams capture typos and Tagalog affixes (e.g. hilo / nahihilo / pagkahilo)
            if (token.length >= 4) {
                for (i in 0..token.length - 4) {
                    addSignedFeature(vector, "c:${token.substring(i, i + 4)}", weight = 0.55f)
                }
            }
        }

        // 2. Word bigrams from non-expanded raw tokens for phrase specificity
        val rawTokens = BilingualTextNormalizer.tokenize(text, expandSynonyms = false)
        for (i in 0 until rawTokens.size - 1) {
            addSignedFeature(vector, "b:${rawTokens[i]}_${rawTokens[i + 1]}", weight = 1.35f)
        }

        return l2Normalize(vector)
    }

    private fun addSignedFeature(vector: FloatArray, feature: String, weight: Float) {
        val hash = fnv1a32(feature)
        val index = (hash and 0x7FFFFFFF) % dimensions
        val sign = if (((hash ushr 31) and 1) == 0) 1f else -1f
        vector[index] += sign * weight
    }

    private fun fnv1a32(value: String): Int {
        var hash = -0x7ee3623b // 0x811c9dc5
        for (ch in value) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return hash
    }

    private fun l2Normalize(vector: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vector) {
            sumSq += (v * v).toDouble()
        }
        if (sumSq <= 1e-12) return vector
        val norm = sqrt(sumSq).toFloat()
        for (i in vector.indices) {
            vector[i] /= norm
        }
        return vector
    }
}
