package com.veiren.elderease.ai.llm

/**
 * Keeps the grounded prompt inside the model's token window.
 *
 * MediaPipe's `maxTokens` covers the prompt AND the answer together. When the retrieved
 * context is too long, the prompt gets cut or the answer has no room left, and that is
 * where small models start guessing. We do not have the tokenizer on the Kotlin side, so
 * this uses a conservative characters-per-token estimate (Tagalog and Cebuano words split
 * into more tokens than English).
 */
object PromptBudget {

    /** Total tokens (prompt + answer) given to MediaPipe. The downloaded models use ekv1280. */
    const val MODEL_MAX_TOKENS = 1024

    /** Tokens kept free for the answer (2 to 4 short sentences fit easily). */
    const val RESERVED_ANSWER_TOKENS = 256

    /** Tokens for the system rules, chat template, user question and headers. */
    const val RESERVED_INSTRUCTION_TOKENS = 300

    const val CHARS_PER_TOKEN_ESTIMATE = 3.0

    /** Longest user question passed to the model, in characters. */
    const val MAX_QUERY_CHARS = 400

    /** A chunk that would be cut below this many characters is dropped instead. */
    private const val MIN_USEFUL_CHUNK_CHARS = 120

    val maxContextChars: Int =
        ((MODEL_MAX_TOKENS - RESERVED_ANSWER_TOKENS - RESERVED_INSTRUCTION_TOKENS) *
            CHARS_PER_TOKEN_ESTIMATE).toInt()

    /**
     * Returns the chunks (best first) that fit in [maxChars]. The last one that does not
     * fully fit is cut at a sentence end; one that would be too short to be useful is dropped.
     */
    fun fitChunks(
        chunks: List<String>,
        maxChars: Int = maxContextChars,
        separator: String = "\n\n"
    ): List<String> {
        val result = mutableListOf<String>()
        var used = 0
        for (chunk in chunks) {
            val text = chunk.trim()
            if (text.isEmpty()) continue
            val sepCost = if (result.isEmpty()) 0 else separator.length
            val remaining = maxChars - used - sepCost
            if (remaining <= 0) break
            if (text.length <= remaining) {
                result += text
                used += sepCost + text.length
            } else {
                if (remaining >= MIN_USEFUL_CHUNK_CHARS) {
                    result += truncateAtSentence(text, remaining)
                }
                break
            }
        }
        return result
    }

    fun truncateQuery(query: String): String {
        val q = query.trim()
        return if (q.length <= MAX_QUERY_CHARS) q else truncateAtSentence(q, MAX_QUERY_CHARS)
    }

    /** Cuts [text] to at most [maxChars] characters (ellipsis included), preferring a sentence end. */
    fun truncateAtSentence(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        if (maxChars <= 1) return text.take(maxChars)
        val limit = maxChars - 1 // room for the ellipsis
        val window = text.substring(0, limit)
        val sentenceEnd = window.indexOfLast { it == '.' || it == '!' || it == '?' || it == '\n' }
        if (sentenceEnd >= limit / 2) {
            return window.substring(0, sentenceEnd + 1).trim()
        }
        val space = window.lastIndexOf(' ')
        val cut = if (space >= limit / 2) window.substring(0, space) else window
        return cut.trimEnd() + "…"
    }
}
