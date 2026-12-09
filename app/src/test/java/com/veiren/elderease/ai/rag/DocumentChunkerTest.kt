package com.veiren.elderease.ai.rag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentChunkerTest {

    @Test
    fun splitsMarkdownSectionsAndRespectsMaxChars() {
        val doc = """
            ## Section One
            First paragraph with clear instructions about taking morning medication with a full glass of water.
            
            ## Section Two
            Second section explaining what to do if you miss a dose and reminding users never to double a dose.
            Additional details that make this paragraph moderately long so we verify chunk sizing works reliably across boundaries.
        """.trimIndent()

        val chunks = DocumentChunker.chunkDocument(
            sourceKey = "test_doc",
            title = "Test Guide",
            text = doc,
            category = "care_guide",
            maxChars = 160,
            overlapChars = 30
        )

        assertTrue("Expected at least 2 chunks", chunks.size >= 2)
        assertTrue("All chunks should stay within maxChars", chunks.all { it.content.length <= 160 })
        assertTrue("All chunks should keep sourceKey prefix", chunks.all { it.sourceKey.startsWith("test_doc") })
        assertEquals("care_guide", chunks.first().category)
    }
}
