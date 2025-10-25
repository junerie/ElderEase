package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.util.Log
import com.veiren.elderease.MainActivity
import com.veiren.elderease.ai.AIResponseGenerator
import com.veiren.elderease.data.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

class MorningGreetingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        context?.let { ctx ->
            // Show a visual notification
            val notificationService = ReminderNotificationService(ctx)
            notificationService.showReminderNotification(
                "Good Morning!",
                "Good morning! Time to start your day."
            )

            // Add Text-to-Speech for the greeting
            speakGreeting(ctx)
            
            // Mark that morning conversation has started
            val userPreferencesRepository = UserPreferencesRepository(ctx)
            CoroutineScope(Dispatchers.IO).launch {
                userPreferencesRepository.setMorningConversationStarted()
            }
        }
    }

    private fun speakGreeting(context: Context) {
        // Declare textToSpeech here so it's accessible throughout the function
        var textToSpeech: TextToSpeech? = null
        
        // Get user alias
        val userPreferencesRepository = UserPreferencesRepository(context)
        val aiResponseGenerator = AIResponseGenerator()
        
        try {
            textToSpeech = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = textToSpeech?.setLanguage(Locale.getDefault())
                    if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                        textToSpeech?.setSpeechRate(0.9f)
                        
                        // Set up a listener to know when speech is finished
                        textToSpeech?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            
                            override fun onDone(utteranceId: String?) {
                                // Called when speech is finished
                                textToSpeech?.shutdown()
                                Log.i("MorningGreetingReceiver", "TTS engine shut down successfully after speaking.")
                            }
                            
                            @Deprecated("deprecated in API level 15")
                            override fun onError(utteranceId: String?) {
                                Log.e("MorningGreetingReceiver", "TTS error on utterance: $utteranceId")
                                textToSpeech?.shutdown()
                            }
                            
                            override fun onError(utteranceId: String?, errorCode: Int) {
                                Log.e("MorningGreetingReceiver", "TTS error on utterance: $utteranceId, error code: $errorCode")
                                textToSpeech?.shutdown()
                            }
                        })
                        
                        // Get user alias and create personalized message
                        CoroutineScope(Dispatchers.Main).launch {
                            userPreferencesRepository.getUserAlias().collect { alias ->
                                val greetingMessage = aiResponseGenerator.generateMorningGreeting(alias)
                                
                                // Speak the greeting message
                                textToSpeech?.speak(
                                    greetingMessage,
                                    TextToSpeech.QUEUE_FLUSH,
                                    null,
                                    "morning_greeting"
                                )
                            }
                        }
                    }
                }
            }

            // Shutdown TTS after a delay to ensure speech completes
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try {
                    textToSpeech?.shutdown()
                } catch (e: Exception) {
                    Log.e("MorningGreetingReceiver", "Error shutting down TTS", e)
                }
            }, 15000) // 15 seconds should be enough for the message
        } catch (e: Exception) {
            Log.e("MorningGreetingReceiver", "Error with TextToSpeech", e)
        }
    }
}