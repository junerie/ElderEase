package com.veiren.elderease.health

sealed class ParsedVital {
    data class BloodPressure(val systolic: Int, val diastolic: Int) : ParsedVital()
    data class HeartRate(val bpm: Int) : ParsedVital()
    data class Spo2(val percent: Int) : ParsedVital()
}

/**
 * Extracts spoken or typed Blood Pressure, Heart Rate, and SpO2 readings in English, Taglish, or Cebuano
 * so seniors without a smartwatch (or using voice input) can log vitals effortlessly.
 */
object VoiceVitalParser {

    private val BP_REGEX = Regex(
        "(?:bp|blood\\s+pressure|presyon).*?(\\d{2,3})\\s*(?:/|over|sa)\\s*(\\d{2,3})",
        RegexOption.IGNORE_CASE
    )
    private val HR_PREFIX_REGEX = Regex(
        "(?:heart\\s+rate|pulse|pitik(?:\\s+sa\\s+kasingkasing)?)\\s*(?:is|ay|kay|at|of|:)?\\s*(\\d{2,3})",
        RegexOption.IGNORE_CASE
    )
    private val HR_SUFFIX_REGEX = Regex("(\\d{2,3})\\s*bpm\\b", RegexOption.IGNORE_CASE)
    private val SPO2_REGEX = Regex(
        "(?:oxygen|spo2|o2)(?:\\s+level)?\\s*(?:is|ay|kay|at|of|:)?\\s*(\\d{2,3})\\s*%?",
        RegexOption.IGNORE_CASE
    )

    fun parse(text: String): ParsedVital? {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return null

        BP_REGEX.find(cleaned)?.let { match ->
            val sys = match.groupValues[1].toIntOrNull()
            val dia = match.groupValues[2].toIntOrNull()
            if (sys != null && dia != null && sys in 50..260 && dia in 30..160) {
                return ParsedVital.BloodPressure(sys, dia)
            }
        }

        SPO2_REGEX.find(cleaned)?.let { match ->
            val pct = match.groupValues[1].toIntOrNull()
            if (pct != null && pct in 50..100) {
                return ParsedVital.Spo2(pct)
            }
        }

        val hrMatch = HR_PREFIX_REGEX.find(cleaned) ?: HR_SUFFIX_REGEX.find(cleaned)
        hrMatch?.let { match ->
            val bpm = match.groupValues[1].toIntOrNull()
            if (bpm != null && bpm in 25..240) {
                return ParsedVital.HeartRate(bpm)
            }
        }

        return null
    }
}
