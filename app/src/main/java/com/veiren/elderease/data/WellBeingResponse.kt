package com.veiren.elderease.data

import java.util.Date

data class WellBeingResponse(
    val id: Long = 0,
    val date: Date = Date(),
    val mood: Mood,
    val notes: String = ""
)

enum class Mood(val displayName: String, val color: String) {
    GREAT("Great!", "#4CAF50"),
    GOOD("Good", "#8BC34A"),
    OKAY("Okay", "#FFEB3B"),
    NOT_GOOD("Not Good", "#FF9800"),
    BAD("Bad", "#F44336")
}