package com.veiren.elderease.service

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.veiren.elderease.ai.rag.DetectedLanguage
import java.util.Locale
import java.util.UUID

class TextToSpeechService(context: Context) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "TextToSpeechService"
    }

    private var textToSpeech: TextToSpeech? = null
    private var isInitialized = false
    private var speechRate = 0.9f
    private var speechPitch = 1.0f

    private var pendingText: String? = null
    private var pendingLanguage: DetectedLanguage? = null
    private var pendingOnStart: (() -> Unit)? = null
    private var pendingOnDone: (() -> Unit)? = null

    init {
        textToSpeech = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = textToSpeech?.setLanguage(Locale.getDefault())
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "Default locale unsupported for TTS; falling back to US English.")
                textToSpeech?.setLanguage(Locale.US)
            }
            isInitialized = true
            textToSpeech?.setSpeechRate(speechRate)
            textToSpeech?.setPitch(speechPitch)
            Log.i(TAG, "TextToSpeech initialized successfully.")

            pendingText?.let { queued ->
                val lang = pendingLanguage
                val onStartCb = pendingOnStart
                val onDoneCb = pendingOnDone
                pendingText = null
                pendingLanguage = null
                pendingOnStart = null
                pendingOnDone = null
                speak(queued, lang, onStartCb, onDoneCb)
            }
        } else {
            Log.e(TAG, "TextToSpeech initialization failed with status: $status")
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 1.8f)
        if (isInitialized) {
            textToSpeech?.setSpeechRate(speechRate)
        }
    }

    fun setPitch(pitch: Float) {
        speechPitch = pitch.coerceIn(0.5f, 1.5f)
        if (isInitialized) {
            textToSpeech?.setPitch(speechPitch)
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        speak(text = text, preferredLanguage = null, onStart = null, onDone = onDone)
    }

    fun speak(
        text: String,
        preferredLanguage: DetectedLanguage? = null,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null
    ) {
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        if (!isInitialized || textToSpeech == null) {
            pendingText = text
            pendingLanguage = preferredLanguage
            pendingOnStart = onStart
            pendingOnDone = onDone
            return
        }

        selectBestLocale(preferredLanguage)

        val utteranceId = UUID.randomUUID().toString()
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }

        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                if (id == utteranceId) {
                    onStart?.invoke()
                }
            }

            override fun onDone(id: String?) {
                if (id == utteranceId) {
                    onDone?.invoke()
                }
            }

            @Deprecated("deprecated in API level 15")
            override fun onError(id: String?) {
                Log.e(TAG, "Speech error for utteranceId: $id")
                if (id == utteranceId) {
                    onDone?.invoke()
                }
            }

            override fun onError(id: String?, errorCode: Int) {
                Log.e(TAG, "Speech error. UtteranceId: $id, ErrorCode: $errorCode")
                if (id == utteranceId) {
                    onDone?.invoke()
                }
            }
        })

        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    private fun selectBestLocale(preferredLanguage: DetectedLanguage?) {
        val tts = textToSpeech ?: return
        val candidates = when (preferredLanguage) {
            DetectedLanguage.CEBUANO -> listOf(
                Locale.forLanguageTag("ceb-PH"),
                Locale.forLanguageTag("fil-PH"),
                Locale.forLanguageTag("tl-PH"),
                Locale.forLanguageTag("en-PH"),
                Locale.US
            )
            DetectedLanguage.TAGALOG_TAGLISH -> listOf(
                Locale.forLanguageTag("fil-PH"),
                Locale.forLanguageTag("tl-PH"),
                Locale.forLanguageTag("en-PH"),
                Locale.US
            )
            DetectedLanguage.ENGLISH -> listOf(
                Locale.forLanguageTag("en-PH"),
                Locale.US,
                Locale.getDefault()
            )
            null -> listOf(Locale.getDefault(), Locale.US)
        }

        for (locale in candidates) {
            val status = tts.isLanguageAvailable(locale)
            if (status >= TextToSpeech.LANG_AVAILABLE) {
                tts.language = locale
                return
            }
        }
    }

    fun stop() {
        pendingText = null
        pendingLanguage = null
        pendingOnStart = null
        pendingOnDone = null
        textToSpeech?.stop()
    }

    fun shutdown() {
        pendingText = null
        pendingLanguage = null
        pendingOnStart = null
        pendingOnDone = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isInitialized = false
    }
}
