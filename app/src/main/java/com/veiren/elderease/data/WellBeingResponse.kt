package com.veiren.elderease.data

import java.util.Date

data class WellBeingResponse(
    val id: Long = 0,
    val date: Date = Date(),
    val mood: Mood,
    val notes: String = ""
)

/** [score] runs from 1 (worst) to 5 (best) and drives the mood history chart. */
enum class Mood(val displayName: String, val filipinoName: String, val color: Long, val score: Int) {
    GREAT("Great!", "Napakabuti!", 0xFF2E7D32, 5),
    GOOD("Good", "Mabuti", 0xFF558B2F, 4),
    OKAY("Okay", "Ayos lang", 0xFFF9A825, 3),
    NOT_GOOD("Not Good", "Hindi mabuti", 0xFFEF6C00, 2),
    BAD("Bad", "Masama", 0xFFC62828, 1);

    fun label(language: AppLanguage): String =
        if (language == AppLanguage.FILIPINO) filipinoName else displayName
}
