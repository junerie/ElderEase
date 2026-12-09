package com.veiren.elderease.ai.rag

import kotlin.math.ln

/**
 * Pure-Kotlin Okapi BM25 scorer with bilingual synonym expansion for exact medication names,
 * dosages, and Filipino/Taglish symptom terms.
 */
object Bm25Scorer {

    private const val K1 = 1.5
    private const val B = 0.75

    fun scoreCorpus(query: String, documentTexts: List<String>): DoubleArray {
        val scores = DoubleArray(documentTexts.size)
        if (documentTexts.isEmpty()) return scores

        val queryTerms = BilingualTextNormalizer.tokenize(query, expandSynonyms = true).distinct()
        if (queryTerms.isEmpty()) return scores

        val tokenizedDocs = documentTexts.map { doc ->
            BilingualTextNormalizer.tokenize(doc, expandSynonyms = true)
        }
        val avgDocLen = tokenizedDocs.sumOf { it.size }.toDouble() / tokenizedDocs.size.coerceAtLeast(1)
        if (avgDocLen <= 0.0) return scores

        val docFreq = HashMap<String, Int>()
        for (tokens in tokenizedDocs) {
            for (term in tokens.distinct()) {
                docFreq[term] = (docFreq[term] ?: 0) + 1
            }
        }

        val totalDocs = tokenizedDocs.size.toDouble()
        for (docIndex in tokenizedDocs.indices) {
            val docTokens = tokenizedDocs[docIndex]
            if (docTokens.isEmpty()) continue
            val termCounts = HashMap<String, Int>()
            for (t in docTokens) {
                termCounts[t] = (termCounts[t] ?: 0) + 1
            }

            val docLen = docTokens.size.toDouble()
            var score = 0.0
            for (term in queryTerms) {
                val tf = termCounts[term]?.toDouble() ?: continue
                val df = docFreq[term]?.toDouble() ?: continue
                val idf = ln(1.0 + (totalDocs - df + 0.5) / (df + 0.5))
                val numerator = tf * (K1 + 1.0)
                val denominator = tf + K1 * (1.0 - B + B * (docLen / avgDocLen))
                score += idf * (numerator / denominator)
            }
            scores[docIndex] = score
        }
        return scores
    }
}
