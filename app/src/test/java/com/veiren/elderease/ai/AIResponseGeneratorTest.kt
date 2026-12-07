package com.veiren.elderease.ai

import com.veiren.elderease.data.AppLanguage
import com.veiren.elderease.data.Mood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AIResponseGeneratorTest {

    private val english = AIResponseGenerator(AppLanguage.ENGLISH)
    private val filipino = AIResponseGenerator(AppLanguage.FILIPINO)

    @Test fun `greeting follows time of day and includes name`() {
        assertEquals("Good morning, Lola!", english.generateGreeting("Lola", hour = 8))
        assertEquals("Good evening!", english.generateGreeting(null, hour = 20))
        assertEquals("Magandang hapon, Lolo!", filipino.generateGreeting("Lolo", hour = 15))
        assertEquals("Magandang tanghali!", filipino.generateGreeting("", hour = 12))
    }

    @Test fun `every mood has a reply in both languages`() {
        Mood.entries.forEach { mood ->
            assertTrue(english.generateWellBeingResponse(mood).isNotBlank())
            assertTrue(filipino.generateWellBeingResponse(mood).isNotBlank())
        }
    }

    @Test fun `hi inside another word is not a greeting`() {
        val reply = english.generateConversationResponse("this weather is nice")
        assertFalse(reply.startsWith("Good"))
    }

    @Test fun `filipino greeting is recognised`() {
        assertTrue(filipino.generateConversationResponse("Kumusta?").contains("Ano ang maitutulong ko"))
    }

    @Test fun `medication reminder names the medicine`() {
        assertTrue(filipino.generateMedicationReminder("Losartan").contains("Losartan"))
        assertTrue(english.generateMedicationReminder("Metformin").contains("Metformin"))
    }
}
