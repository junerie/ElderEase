package com.veiren.elderease.ai.rag

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageDetectionTest {

    @Test
    fun detectsEnglishCebuanoAndTagalogCorrectly() {
        assertEquals(
            DetectedLanguage.ENGLISH,
            BilingualTextNormalizer.detectLanguage("What time do I take my blood pressure medicine?")
        )
        assertEquals(
            DetectedLanguage.CEBUANO,
            BilingualTextNormalizer.detectLanguage("Nakalimot ko moinom og tambal ug nalipong ko")
        )
        assertEquals(
            DetectedLanguage.TAGALOG_TAGLISH,
            BilingualTextNormalizer.detectLanguage("Nakalimutan ko uminom ng gamot at nahihilo ako")
        )
    }
}
