package com.veiren.elderease

import android.app.Application
import android.content.Context
import android.util.Log
import com.veiren.elderease.service.AutomatedVoiceAssistantScheduler

class ElderEaseApplication : Application() {

    companion object {
        private const val TAG = "ElderEaseApplication"
    }

    private lateinit var voiceAssistantScheduler: AutomatedVoiceAssistantScheduler

    override fun onCreate() {
        super.onCreate()
        try {
            Log.d(TAG, "ElderEase initialized successfully")
            
            // Initialize and schedule automated voice assistant checks
            voiceAssistantScheduler = AutomatedVoiceAssistantScheduler(this)
            voiceAssistantScheduler.scheduleDailyChecks()
            Log.d(TAG, "Automated voice assistant checks scheduled")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing ElderEase", e)
        }
    }
}