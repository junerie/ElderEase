package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.veiren.elderease.ElderEaseApplication
import com.veiren.elderease.ai.AIResponseGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MorningGreetingReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "MorningGreetingReceiver"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        val pendingResult = goAsync()
        val app = ctx.applicationContext as? ElderEaseApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val notificationService = ReminderNotificationService(ctx)
                notificationService.showReminderNotification(
                    "Good Morning!",
                    "Good morning! Time to start your day."
                )

                val prefs = app?.container?.userPreferencesRepository
                val alias = prefs?.getUserAliasOnce()
                prefs?.setMorningConversationStarted()

                val greetingMessage = AIResponseGenerator().generateMorningGreeting(alias)
                val mainHandler = Handler(Looper.getMainLooper())
                mainHandler.post {
                    val tts = TextToSpeechService(ctx.applicationContext)
                    tts.speak(greetingMessage) {
                        mainHandler.post { tts.shutdown() }
                    }
                    mainHandler.postDelayed({ tts.shutdown() }, 15000L)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in MorningGreetingReceiver", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
