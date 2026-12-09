package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.veiren.elderease.ElderEaseApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AutomatedVoiceAssistantReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "AutoVoiceAssistant"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        val pendingResult = goAsync()
        val app = ctx.applicationContext as? ElderEaseApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app?.container
                val settings = container?.userPreferencesRepository?.getSettingsSnapshot()
                if (settings?.isAutomatedVoiceAssistantEnabled == false) {
                    return@launch
                }

                val userAlias = settings?.userAlias
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val message = when (hour) {
                    in 4..10 -> buildMorningMessage(ctx, userAlias, container)
                    in 11..15 -> buildAfternoonMessage(userAlias)
                    else -> buildEveningMessage(userAlias)
                }

                speakAndCleanup(ctx, message)
            } catch (e: Exception) {
                Log.e(TAG, "Error handling automated voice assistant broadcast", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun buildMorningMessage(
        context: Context,
        userAlias: String?,
        container: com.veiren.elderease.AppContainer?
    ): String {
        val sdf = SimpleDateFormat("EEEE, MMMM dd, yyyy", Locale.getDefault())
        val currentDate = sdf.format(Date())
        val activeMeds = container?.reminderRepository?.getAllActiveReminders().orEmpty()

        return buildString {
            append("Good morning")
            if (!userAlias.isNullOrBlank()) append(", $userAlias")
            append(". Today is $currentDate. ")
            if (activeMeds.isNotEmpty()) {
                val summary = activeMeds.take(3).joinToString(", ") {
                    "${it.medicationName} at ${it.timeFormatted}"
                }
                append("Your scheduled medications today include $summary. ")
            } else {
                append("Remember to check your medication schedule and drink a glass of water. ")
            }
            append("Have a peaceful and healthy day!")
        }
    }

    private fun buildAfternoonMessage(userAlias: String?): String {
        val namePart = if (!userAlias.isNullOrBlank()) ", $userAlias" else ""
        return "Good afternoon$namePart. How are you feeling today? Remember to stay hydrated and let me know if you need any help."
    }

    private fun buildEveningMessage(userAlias: String?): String {
        val namePart = if (!userAlias.isNullOrBlank()) ", $userAlias" else ""
        return "Good evening$namePart. How has your day been? Please remember to log your daily well-being check and rest well."
    }

    private fun speakAndCleanup(context: Context, message: String) {
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val tts = TextToSpeechService(context.applicationContext)
            tts.speak(message) {
                mainHandler.post { tts.shutdown() }
            }
            mainHandler.postDelayed({ tts.shutdown() }, 18000L)
        }
    }
}
