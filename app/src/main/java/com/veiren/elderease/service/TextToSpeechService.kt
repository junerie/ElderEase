package com.veiren.elderease.service

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.veiren.elderease.data.AppLanguage
import java.util.Locale
import java.util.UUID

/**
 * Text-to-speech for screens. Text spoken before the engine is ready is queued instead of
 * being dropped (the welcome greeting used to be lost this way).
 */
class TextToSpeechService(context: Context, language: AppLanguage = AppLanguage.ENGLISH) : TextToSpeech.OnInitListener {

    private var textToSpeech: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isInitialized = false
    private var language: AppLanguage = language
    private var pending: Pair<String, (() -> Unit)?>? = null
    private val callbacks = mutableMapOf<String, () -> Unit>()

    var enabled: Boolean = true

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.e(TAG, "TextToSpeech initialization failed with status: $status")
            return
        }
        isInitialized = true
        textToSpeech?.setSpeechRate(0.9f)
        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                id?.let { callbacks.remove(it)?.invoke() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                id?.let { callbacks.remove(it) }
            }
        })
        applyLanguage()
        pending?.let { (text, onDone) -> speak(text, onDone) }
        pending = null
    }

    fun setLanguage(language: AppLanguage) {
        this.language = language
        if (isInitialized) applyLanguage()
    }

    private fun applyLanguage() {
        val result = textToSpeech?.setLanguage(language.locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Filipino voice data is not installed on every phone; fall back so the user still hears something.
            Log.w(TAG, "No TTS voice for ${language.locale}, using device default")
            textToSpeech?.setLanguage(Locale.getDefault())
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (!enabled || text.isBlank()) {
            onDone?.invoke()
            return
        }
        val tts = textToSpeech
        if (!isInitialized || tts == null) {
            pending = text to onDone
            return
        }
        val utteranceId = UUID.randomUUID().toString()
        onDone?.let { callbacks[utteranceId] = it }
        val params = Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId) }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stop() {
        pending = null
        textToSpeech?.stop()
    }

    fun shutdown() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isInitialized = false
        callbacks.clear()
    }

    companion object {
        private const val TAG = "TextToSpeechService"
    }
}

/** One-shot speech from receivers: starts an engine, speaks, then shuts it down. */
object SpeechHelper {
    private const val MAX_SPEECH_MS = 30_000L

    fun speakOnce(context: Context, text: String, language: AppLanguage) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        handler.post {
            var service: TextToSpeechService? = null
            service = TextToSpeechService(context, language)
            service.speak(text) { handler.post { service?.shutdown() } }
            handler.postDelayed({ service?.shutdown() }, MAX_SPEECH_MS)
        }
    }
}
