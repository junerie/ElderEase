package com.veiren.elderease.service

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.widget.Toast
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.service.TextToSpeechService

class VoiceActivationService : Service() {
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private lateinit var userPreferencesRepository: UserPreferencesRepository

    companion object {
        private const val TAG = "VoiceActivationService"
    }

    override fun onCreate() {
        super.onCreate()
        userPreferencesRepository = UserPreferencesRepository(this)
        initializeSpeechRecognizer()
        Log.d(TAG, "VoiceActivationService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "VoiceActivationService started")
        startListening()
        return START_STICKY // Restart service if killed
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null // This is a started service, not a bound service
    }

    override fun onDestroy() {
        super.onDestroy()
        stopListening()
        speechRecognizer?.destroy()
        Log.d(TAG, "VoiceActivationService destroyed")
    }

    private fun initializeSpeechRecognizer() {
        try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            val speechRecognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                // Continuous listening
                putExtra("android.speech.extra.DICTATION_MODE", true)
            }

            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    // Restart listening after speech ends
                    if (isListening) {
                        startListening()
                    }
                }

                override fun onError(error: Int) {
                    Log.e(TAG, "Speech recognition error: $error")
                    // Restart listening on error
                    if (isListening) {
                        startListening()
                    }
                }

                override fun onResults(results: android.os.Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    matches?.let {
                        if (it.isNotEmpty()) {
                            val spokenText = it[0]
                            Log.d(TAG, "Heard: $spokenText")
                            
                            // Check if the user mentioned the app name
                            if (isAppMentioned(spokenText)) {
                                respondToAppMention()
                            }
                        }
                    }
                    
                    // Continue listening
                    if (isListening) {
                        startListening()
                    }
                }

                override fun onPartialResults(partialResults: android.os.Bundle?) {}
                override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
            })
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing speech recognizer", e)
        }
    }

    private fun isAppMentioned(text: String): Boolean {
        return text.contains("elderease", ignoreCase = true) ||
               text.contains("elderes", ignoreCase = true) ||
               text.contains("elderis", ignoreCase = true)
    }

    private fun respondToAppMention() {
        // Use TextToSpeech to respond
        val textToSpeechService = TextToSpeechService(this)
        
        // Wait a bit for TTS to initialize
        Handler(Looper.getMainLooper()).postDelayed({
            textToSpeechService.speak("Hmm... What can I help you with?")
            
            // Shutdown TTS after speaking
            Handler(Looper.getMainLooper()).postDelayed({
                textToSpeechService.shutdown()
            }, 3000)
        }, 500)
        
        // Show a toast notification
        Toast.makeText(this, "ElderEase activated", Toast.LENGTH_SHORT).show()
    }

    private fun startListening() {
        if (!isListening) {
            try {
                speechRecognizer?.startListening(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                        // Continuous listening
                        putExtra("android.speech.extra.DICTATION_MODE", true)
                    }
                )
                isListening = true
                Log.d(TAG, "Started listening for voice commands")
            } catch (e: Exception) {
                Log.e(TAG, "Error starting speech recognition", e)
            }
        }
    }

    private fun stopListening() {
        if (isListening) {
            speechRecognizer?.stopListening()
            isListening = false
            Log.d(TAG, "Stopped listening for voice commands")
        }
    }
}