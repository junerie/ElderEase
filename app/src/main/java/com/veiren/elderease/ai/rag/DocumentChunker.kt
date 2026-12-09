package com.veiren.elderease.ai.rag

data class ChunkDraft(
    val sourceKey: String,
    val title: String,
    val content: String,
    val category: String,
    val metadataJson: String = "{}"
)

/**
 * Structural + overlapping text splitter designed for short-context on-device RAG.
 * Splits along markdown headings and paragraph/sentence boundaries before falling back to overlap slicing.
 */
object DocumentChunker {

    fun chunkDocument(
        sourceKey: String,
        title: String,
        text: String,
        category: String,
        maxChars: Int = 480,
        overlapChars: Int = 80,
        metadataJson: String = "{}"
    ): List<ChunkDraft> {
        val cleaned = text.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()

        val sections = splitByMarkdownSections(cleaned)
        val drafts = mutableListOf<ChunkDraft>()

        for ((sectionIndex, section) in sections.withIndex()) {
            val subChunks = splitSectionWithOverlap(section, maxChars, overlapChars)
            for ((subIndex, chunkText) in subChunks.withIndex()) {
                val indexedKey = if (sections.size == 1 && subChunks.size == 1) {
                    sourceKey
                } else {
                    "${sourceKey}#${sectionIndex}_${subIndex}"
                }
                drafts += ChunkDraft(
                    sourceKey = indexedKey,
                    title = title,
                    content = chunkText,
                    category = category,
                    metadataJson = metadataJson
                )
            }
        }

        return drafts
    }

    private fun splitByMarkdownSections(text: String): List<String> {
        val lines = text.lines()
        val sections = mutableListOf<String>()
        val current = StringBuilder()

        for (line in lines) {
            val isHeading = line.trimStart().startsWith("#")
            if (isHeading && current.isNotBlank()) {
                sections += current.toString().trim()
                current.clear()
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        if (current.isNotBlank()) {
            sections += current.toString().trim()
        }
        return sections
    }

    private fun splitSectionWithOverlap(
        section: String,
        maxChars: Int,
        overlapChars: Int
    ): List<String> {
        if (section.length <= maxChars) return listOf(section)

        val paragraphs = section.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val results = mutableListOf<String>()
        var buffer = StringBuilder()

        for (paragraph in paragraphs) {
            if (paragraph.length > maxChars) {
                if (buffer.isNotBlank()) {
                    results += buffer.toString().trim()
                    buffer = StringBuilder()
                }
                results += sliceLongText(paragraph, maxChars, overlapChars)
                continue
            }

            val candidateLength = if (buffer.isEmpty()) paragraph.length else buffer.length + 2 + paragraph.length
            if (candidateLength <= maxChars) {
                if (buffer.isNotEmpty()) buffer.append("\n\n")
                buffer.append(paragraph)
            } else {
                results += buffer.toString().trim()
                val tail = extractOverlapTail(buffer.toString(), overlapChars)
                buffer = StringBuilder()
                if (tail.isNotEmpty()) {
                    buffer.append(tail).append("\n\n")
                }
                buffer.append(paragraph)
            }
        }

        if (buffer.isNotBlank()) {
            results += buffer.toString().trim()
        }
        return results
    }

    private fun sliceLongText(text: String, maxChars: Int, overlapChars: Int): List<String> {
        val slices = mutableListOf<String>()
        var start = 0
        val stepOverlap = overlapChars.coerceAtMost(maxChars / 3)

        while (start < text.length) {
            var end = (start + maxChars).coerceAtMost(text.length)
            if (end < text.length) {
                val sentenceBreak = text.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'), end - 1)
                if (sentenceBreak > start + maxChars / 2) {
                    end = sentenceBreak + 1
                } else {
                    val spaceBreak = text.lastIndexOf(' ', end - 1)
                    if (spaceBreak > start + maxChars / 2) {
                        end = spaceBreak
                    }
                }
            }
            val piece = text.substring(start, end).trim()
            if (piece.isNotEmpty()) {
                slices += piece
            }
            if (end >= text.length) break
            start = (end - stepOverlap).coerceAtLeast(start + 1)
        }
        return slices
    }

    private fun extractOverlapTail(text: String, overlapChars: Int): String {
        if (overlapChars <= 0 || text.length <= overlapChars) return text.trim()
        val rawTail = text.takeLast(overlapChars)
        val firstSpace = rawTail.indexOf(' ')
        return if (firstSpace in 1 until rawTail.length - 1) {
            rawTail.substring(firstSpace + 1).trim()
        } else {
            rawTail.trim()
        }
    }
}
