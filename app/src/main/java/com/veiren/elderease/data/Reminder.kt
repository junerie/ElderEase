package com.veiren.elderease.data

import java.util.Date

data class Reminder(
    val id: Long = 0,
    val title: String,
    val description: String = "",
    val time: Date,
    val isRepeating: Boolean = false,
    val repeatInterval: Long = 0, // in milliseconds
    val isActive: Boolean = true
)