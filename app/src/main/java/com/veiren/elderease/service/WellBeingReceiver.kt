package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class WellBeingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        context?.let { ctx ->
            val notificationService = ReminderNotificationService(ctx)
            val message = "How are you feeling today? Don't forget to check in!"

            notificationService.showReminderNotification(
                "Well-being Check",
                message
            )

            // Add Text-to-Speech for the reminder
            speakReminder(ctx, message)
        }
    }

    private fun speakReminder(context: Context, message: String) {
        // Declare textToSpeech here so it's accessible throughout the function
        var textToSpeech: TextToSpeech? = null

        try {
            textToSpeech = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = textToSpeech?.setLanguage(Locale.getDefault())
                    if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                        textToSpeech?.setSpeechRate(0.9f)
                        textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "wellbeing_reminder")
                    }
                }
            }

            // Shutdown TTS after a delay to ensure speech completes
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try {
                    // Now textToSpeech can be accessed here
                    textToSpeech?.shutdown()
                } catch (e: Exception) {
                    Log.e("WellBeingReceiver", "Error shutting down TTS", e)
                }
            }, 10000) // 10 seconds should be enough for most messages
        } catch (e: Exception) {
            Log.e("WellBeingReceiver", "Error with TextToSpeech", e)
        }
    }
}
