package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.veiren.elderease.ai.AIResponseGenerator
import com.veiren.elderease.data.UserPreferencesRepository
import kotlinx.coroutines.flow.first

/** Fires when a medicine is due: notifies, speaks, and schedules tomorrow's alarm. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra(AlarmScheduler.EXTRA_REMINDER_ID, -1)
        val name = intent.getStringExtra(AlarmScheduler.EXTRA_MEDICATION_NAME) ?: return
        if (reminderId == -1) return

        goAsyncSafely(context) { appContext ->
            val prefs = UserPreferencesRepository(appContext)
            val reminder = prefs.getMedicationReminders().first().firstOrNull { it.id == reminderId }
            // The reminder was deleted after this alarm was set.
            if (reminder == null || !reminder.isActive) return@goAsyncSafely

            val settings = prefs.currentSettings()
            ReminderNotificationService(appContext).showMedicationNotification(reminderId, name, settings.language)
            if (settings.voiceFeedback) {
                SpeechHelper.speakOnce(appContext, AIResponseGenerator(settings.language).generateMedicationReminder(name), settings.language)
            }

            AlarmScheduler.scheduleMedication(appContext, reminder) // tomorrow
            AlarmScheduler.scheduleMissedDoseCheck(appContext, reminderId, name)
        }
    }
}
