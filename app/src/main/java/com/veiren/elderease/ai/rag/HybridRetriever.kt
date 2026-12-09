package com.veiren.elderease.ai.rag

import com.veiren.elderease.data.local.KnowledgeChunkDao
import com.veiren.elderease.data.local.KnowledgeChunkEntity

data class RagDocument(
    val id: Long,
    val sourceKey: String,
    val title: String,
    val content: String,
    val category: String,
    val metadataJson: String,
    val embedding: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as RagDocument
        return id == other.id && sourceKey == other.sourceKey && title == other.title &&
            content == other.content && category == other.category
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + sourceKey.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + content.hashCode()
        result = 31 * result + category.hashCode()
        return result
    }
}

data class RetrievedChunk(
    val document: RagDocument,
    val rrfScore: Double,
    val denseScore: Float,
    val bm25Score: Double
)

data class RetrievalResult(
    val chunks: List<RetrievedChunk>,
    val latencyMs: Long,
    val appliedCategoryFilter: String?
)

/**
 * On-device Hybrid Retriever combining Dense Cosine Similarity + Sparse Okapi BM25
 * via Reciprocal Rank Fusion (RRF), plus optional soft category intent boosting.
 */
class HybridRetriever(
    private val chunkDao: KnowledgeChunkDao?,
    private val embedder: TextEmbedder = BilingualHashingEmbedder()
) {

    suspend fun retrieveFromDatabase(
        query: String,
        categoryFilter: String? = null,
        topK: Int = 3,
        alpha: Float = 0.55f
    ): RetrievalResult {
        val dao = chunkDao ?: return RetrievalResult(emptyList(), 0L, categoryFilter)
        val entities: List<KnowledgeChunkEntity> = if (!categoryFilter.isNullOrBlank()) {
            dao.getByCategory(categoryFilter)
        } else {
            dao.getAll()
        }

        val documents = entities.map { entity ->
            RagDocument(
                id = entity.id,
                sourceKey = entity.sourceKey,
                title = entity.title,
                content = entity.content,
                category = entity.category,
                metadataJson = entity.metadataJson,
                embedding = EmbeddingCodec.toFloatArray(entity.embeddingBlob)
            )
        }
        return rankDocuments(
            query = query,
            documents = documents,
            categoryFilter = categoryFilter,
            topK = topK,
            alpha = alpha
        )
    }

    fun rankDocuments(
        query: String,
        documents: List<RagDocument>,
        categoryFilter: String? = null,
        topK: Int = 3,
        alpha: Float = 0.55f,
        minScoreThreshold: Double = 0.008
    ): RetrievalResult {
        val startNs = System.nanoTime()
        val scopedDocs = if (!categoryFilter.isNullOrBlank()) {
            documents.filter { it.category == categoryFilter }
        } else {
            documents
        }
        if (scopedDocs.isEmpty() || query.isBlank()) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            return RetrievalResult(emptyList(), elapsedMs, categoryFilter)
        }

        val queryEmbedding = embedder.embed(query)
        val docTexts = scopedDocs.map { "${it.title}\n${it.content}" }
        val bm25Scores = Bm25Scorer.scoreCorpus(query, docTexts)
        val denseScores = FloatArray(scopedDocs.size) { idx ->
            EmbeddingCodec.cosineSimilarity(queryEmbedding, scopedDocs[idx].embedding)
        }

        val denseRanks = rankIndicesDescending(denseScores.map { it.toDouble() })
        val bm25Ranks = rankIndicesDescending(bm25Scores.toList())
        val preferredCategories = detectSuggestedCategories(query)

        val candidates = ArrayList<RetrievedChunk>(scopedDocs.size)
        for (i in scopedDocs.indices) {
            val denseScore = denseScores[i]
            val bm25Score = bm25Scores[i]
            // Reject completely irrelevant chunks that share neither lexical terms nor vector proximity
            if (bm25Score <= 0.0 && denseScore < 0.12f) continue

            val denseContrib = if (denseScore > 0f) alpha / (60.0 + denseRanks[i]) else 0.0
            val bm25Contrib = if (bm25Score > 0.0) (1.0 - alpha) / (60.0 + bm25Ranks[i]) else 0.0
            val categoryBoost = if (scopedDocs[i].category in preferredCategories) 0.0015 else 0.0
            val rrfScore = denseContrib + bm25Contrib + categoryBoost

            if (rrfScore >= minScoreThreshold) {
                candidates += RetrievedChunk(
                    document = scopedDocs[i],
                    rrfScore = rrfScore,
                    denseScore = denseScore,
                    bm25Score = bm25Score
                )
            }
        }

        val topChunks = candidates
            .sortedByDescending { it.rrfScore }
            .take(topK)

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        return RetrievalResult(topChunks, elapsedMs, categoryFilter)
    }

    fun detectSuggestedCategories(query: String): Set<String> {
        val lower = query.lowercase()
        val categories = mutableSetOf<String>()
        if (lower.containsAny("med", "pill", "gamot", "dosage", "tablet", "schedule", "reminder", "dose")) {
            categories += "medication"
            categories += "care_guide"
        }
        if (lower.containsAny("mood", "feeling", "well-being", "wellbeing", "sad", "malungkot", "happy", "pagod")) {
            categories += "wellbeing"
        }
        if (lower.containsAny("allergy", "alergi", "doctor", "doktor", "note", "family", "contact", "emergency contact")) {
            categories += "care_note"
            categories += "profile"
        }
        if (lower.containsAny("chest", "dibdib", "breath", "hinga", "faint", "nahimatay", "bleed", "sos")) {
            categories += "emergency"
        }
        if (lower.containsAny("blood pressure", "bp", "presyon", "heart rate", "pulse", "bpm", "oxygen", "spo2", "vitals", "pitik")) {
            categories += "vitals"
        }
        return categories
    }

    private fun String.containsAny(vararg needles: String): Boolean =
        needles.any { this.contains(it) }

    private fun rankIndicesDescending(scores: List<Double>): IntArray {
        val sorted = scores.indices.sortedByDescending { scores[it] }
        val ranks = IntArray(scores.size)
        for ((rankZeroBased, idx) in sorted.withIndex()) {
            ranks[idx] = rankZeroBased + 1
        }
        return ranks
    }
}
