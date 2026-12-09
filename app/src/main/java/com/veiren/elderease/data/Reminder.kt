package com.veiren.elderease.data

import java.util.Locale

data class Reminder(
    val id: Long = 0,
    val medicationName: String,
    val dosage: String = "",
    val instructions: String = "",
    val hour: Int,
    val minute: Int,
    val days: List<String> = listOf("Daily"),
    val isActive: Boolean = true
) {
    val timeFormatted: String
        get() = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
}
