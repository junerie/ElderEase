package com.veiren.elderease.service

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID

class TextToSpeechService(context: Context) : TextToSpeech.OnInitListener {

    private var textToSpeech: TextToSpeech? = null
    private var isInitialized = false

    init {
        textToSpeech = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = textToSpeech?.setLanguage(Locale.getDefault())

            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TextToSpeechService", "The default system language is not supported for TTS.")
            } else {
                isInitialized = true
                textToSpeech?.setSpeechRate(0.9f) // Slower, but more natural speech rate
                Log.i("TextToSpeechService", "TextToSpeech service initialized successfully.")
            }
        } else {
            Log.e("TextToSpeechService", "TextToSpeech initialization failed with status: $status")
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (isInitialized && textToSpeech != null) {
            // A unique ID is needed to track the utterance for the onDone callback
            val utteranceId = UUID.randomUUID().toString()
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            }

            textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}

                override fun onDone(id: String?) {
                    // Ensure the callback is for the correct utterance
                    if (id == utteranceId) {
                        onDone?.invoke()
                    }
                }

                @Deprecated("deprecated in API level 15")
                override fun onError(id: String?) {
                    Log.e("TextToSpeechService", "An error occurred during speech for utteranceId: $id")
                }

                override fun onError(id: String?, errorCode: Int) {
                    Log.e("TextToSpeechService", "An error occurred during speech. UtteranceId: $id, ErrorCode: $errorCode")
                }
            })

            // Use the non-deprecated speak method
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        } else {
            Log.e("TextToSpeechService", "Speak called but TTS is not initialized.")
        }
    }

    /**
     * Stops the speech engine immediately.
     */
    @Suppress("unused") // This function is kept for API completeness, even if not currently used.
    fun stop() {
        textToSpeech?.stop()
    }

    /**
     * Releases the resources used by the TextToSpeech engine.
     * Should be called when the service is no longer needed (e.g., in onDestroy).
     */
    fun shutdown() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isInitialized = false
    }
}
