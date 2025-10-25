package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        // Ensure context and intent are not null
        if (context == null || intent == null) {
            Log.e("ReminderReceiver", "Received a null context or intent.")
            return
        }

        // Safely extract data from the intent
        val medicationName = intent.getStringExtra("medication_name") ?: "your medication"

        // Show a visual notification first
        val notificationService = ReminderNotificationService(context)
        notificationService.showReminderNotification(
            "Medication Reminder",
            "It's time to take your $medicationName."
        )

        // Then, speak the reminder using Text-to-Speech
        speakReminder(context, "It's time to take your $medicationName.")
    }

    private fun speakReminder(context: Context, message: String) {
        // This variable is declared here so it can be accessed in the try-catch blocks.
        var textToSpeech: TextToSpeech? = null

        try {
            // Initialize TextToSpeech. The listener is called when initialization is complete.
            textToSpeech = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = textToSpeech?.setLanguage(Locale.getDefault())

                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        Log.e("ReminderReceiver", "TTS language is not supported.")
                    } else {
                        // Set a slightly slower, clearer speech rate.
                        textToSpeech?.setSpeechRate(0.9f)

                        // Set up a listener to know when speech is finished.
                        // This is the reliable way to shut down the TTS engine.
                        textToSpeech?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                // Called when speech starts.
                            }

                            override fun onDone(utteranceId: String?) {
                                // Called when speech is finished.
                                // Now we can safely shut down the engine.
                                textToSpeech?.shutdown()
                                Log.i("ReminderReceiver", "TTS engine shut down successfully after speaking.")
                            }

                            @Deprecated("deprecated in API level 15")
                            override fun onError(utteranceId: String?) {
                                // Called on speech error (older API).
                                Log.e("ReminderReceiver", "TTS error on utterance: $utteranceId")
                                textToSpeech?.shutdown()
                            }
                        })

                        // Speak the message. The "utteranceId" is a unique ID for this speech request.
                        textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "medication_reminder_utterance")
                    }
                } else {
                    Log.e("ReminderReceiver", "TTS initialization failed with status: $status")
                }
            }
        } catch (e: Exception) {
            Log.e("ReminderReceiver", "An exception occurred during TTS setup.", e)
            // If an error happens during setup, make sure to clean up.
            textToSpeech?.shutdown()
        }
    }
}
