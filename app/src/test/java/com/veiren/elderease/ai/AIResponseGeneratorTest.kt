package com.veiren.elderease.ai

import com.veiren.elderease.data.Mood
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AIResponseGeneratorTest {

    private val generator = AIResponseGenerator()

    @Test
    fun morningGreetingIsRespectfulAndIncludesAlias() {
        val greeting = generator.generateMorningGreeting("Lola Maria")
        assertTrue(greeting.contains("Lola Maria"))
        assertFalse("Should not contain morbid phrasing", greeting.contains("alive", ignoreCase = true))
    }

    @Test
    fun wellBeingResponsesCoverAllMoods() {
        for (mood in Mood.entries) {
            val response = generator.generateWellBeingResponse(mood)
            assertTrue("Expected non-empty response for $mood", response.isNotBlank())
        }
    }

    @Test
    fun medicationReminderIncludesMedicationNameWhenProvided() {
        val reminder = generator.generateMedicationReminder("Amlodipine")
        assertTrue(reminder.contains("Amlodipine"))
    }
}
