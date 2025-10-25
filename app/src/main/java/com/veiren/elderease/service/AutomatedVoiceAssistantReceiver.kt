package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.veiren.elderease.data.ReminderRepository
import com.veiren.elderease.data.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class AutomatedVoiceAssistantReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "AutoVoiceAssistant"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        context?.let { ctx ->
            Log.d(TAG, "Automated voice assistant triggered")
            
            // Get the current time to determine which message to play
            val calendar = Calendar.getInstance()
            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            
            // Initialize repositories
            val reminderRepository = ReminderRepository(ctx)
            val userPreferencesRepository = UserPreferencesRepository(ctx)
            
            // Get user alias
            var userAlias: String? = null
            CoroutineScope(Dispatchers.Main).launch {
                try {
                    userPreferencesRepository.getUserAlias().collect { alias ->
                        userAlias = alias
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error getting user alias", e)
                }
            }
            
            // Handle different times of day
            when (hour) {
                5 -> {
                    // Morning greeting at 5 AM
                    handleMorningGreeting(ctx, userAlias, reminderRepository)
                }
                12 -> {
                    // Afternoon check at 12 PM
                    handleAfternoonCheck(ctx, userAlias)
                }
                17 -> {
                    // Evening check at 5 PM
                    handleEveningCheck(ctx, userAlias)
                }
            }
        }
    }

    private fun handleMorningGreeting(context: Context, userAlias: String?, reminderRepository: ReminderRepository) {
        val textToSpeechService = TextToSpeechService(context)
        
        // Get current date and time
        val sdf = SimpleDateFormat("EEEE, MMMM dd, yyyy", Locale.getDefault())
        val currentDate = sdf.format(Date())
        
        // Create morning greeting message
        val greeting = buildString {
            append("Good morning")
            userAlias?.let { append(", $it") }
            append(". Today is $currentDate. ")
            
            // Check for medication reminders
            try {
                // For now, we'll use a simplified approach since the repository method needs to be improved
                append("Please check your medication schedule for today. ")
            } catch (e: Exception) {
                Log.e(TAG, "Error getting medication reminders", e)
                append("I couldn't retrieve your medication reminders at the moment. ")
            }
            
            append("Have a wonderful day!")
        }
        
        // Speak the greeting
        textToSpeechService.speak(greeting)
    }

    private fun handleAfternoonCheck(context: Context, userAlias: String?) {
        val textToSpeechService = TextToSpeechService(context)
        
        val message = buildString {
            append("Good afternoon")
            userAlias?.let { append(", $it") }
            append(". How are you feeling today? ")
            append("Please let me know if you're doing well or if you need any assistance. ")
        }
        
        textToSpeechService.speak(message)
    }

    private fun handleEveningCheck(context: Context, userAlias: String?) {
        val textToSpeechService = TextToSpeechService(context)
        
        val message = buildString {
            append("Good evening")
            userAlias?.let { append(", $it") }
            append(". How has your day been? ")
            append("Please let me know if everything is okay or if you need any help. ")
        }
        
        textToSpeechService.speak(message)
    }
}