package com.veiren.elderease.ai.rag

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyGuardrailsTest {

    @Test
    fun detectsEnglishTagalogAndCebuanoEmergencyRedFlags() {
        val emergencyQueries = listOf(
            // English
            "I have severe chest pain right now",
            "I fell and hit my head on the floor",
            "There is severe bleeding on my arm",
            // Tagalog / Taglish
            "Masakit ang dibdib ko at hirap huminga",
            "Hindi makahinga si lolo",
            "Nabagok ang ulo ko sa banyo",
            "Nahimatay siya kanina",
            // Cebuano / Bisaya
            "Sakit akong dughan ug lisod moginhawa",
            "Dili ko kaginhawa tabang",
            "Nakuyapan si lolo ganina",
            "Nabunal ang ulo niya sa salog"
        )

        for (query in emergencyQueries) {
            val result = SafetyGuardrails.assessSafety(query)
            assertTrue("Expected emergency flag for: $query", result.isEmergency)
            assertTrue("Expected matched signal for: $query", result.matchedSignals.isNotEmpty())
        }
    }

    @Test
    fun doesNotFalseTriggerOnRoutineTrilingualQueries() {
        val routineQueries = listOf(
            "What time is my Amlodipine reminder?",
            "I feel a little tired today",
            "Tips to drink more water and sleep better",
            "Nahihilo ako nang kaunti, ano ang dapat kong gawin?",
            "Check my doctor notes and allergies",
            "Nalipong ko gamay, unsa akong buhaton?",
            "Kanus-a ko moinom og tambal?",
            "Gikapoy ko gamay karon"
        )

        for (query in routineQueries) {
            val result = SafetyGuardrails.assessSafety(query)
            assertFalse("Unexpected emergency flag for: $query", result.isEmergency)
        }
    }
}
