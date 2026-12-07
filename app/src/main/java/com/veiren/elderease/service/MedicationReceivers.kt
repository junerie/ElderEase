package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.veiren.elderease.data.AppLanguage
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.emergency.EmergencyHelper
import kotlinx.coroutines.flow.first

/** "Nainom ko na" / "I took it" button on the medication notification. */
class MedicationTakenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra(AlarmScheduler.EXTRA_REMINDER_ID, -1)
        if (reminderId == -1) return
        goAsyncSafely(context) { appContext ->
            UserPreferencesRepository(appContext).markDoseTaken(reminderId)
            ReminderNotificationService(appContext).cancel(ReminderNotificationService.medicationNotificationId(reminderId))
        }
    }
}

/**
 * Runs [AlarmScheduler.MISSED_DOSE_DELAY_MS] after a dose was due. If the dose was not marked
 * as taken, reminds the user again and (if enabled) texts the emergency contact.
 */
class MissedDoseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra(AlarmScheduler.EXTRA_REMINDER_ID, -1)
        val name = intent.getStringExtra(AlarmScheduler.EXTRA_MEDICATION_NAME) ?: return
        if (reminderId == -1) return
        goAsyncSafely(context) { appContext ->
            val prefs = UserPreferencesRepository(appContext)
            if (prefs.wasDoseTaken(reminderId)) return@goAsyncSafely
            if (prefs.getMedicationReminders().first().none { it.id == reminderId }) return@goAsyncSafely

            val settings = prefs.currentSettings()
            val fil = settings.language == AppLanguage.FILIPINO
            val notifications = ReminderNotificationService(appContext)
            notifications.showMedicationNotification(reminderId, name, settings.language)

            val contact = prefs.getEmergencyContact().first()
            if (settings.notifyFamilyOnMissedDose && contact != null) {
                val alias = prefs.getUserAlias().first()?.takeIf { it.isNotBlank() } ?: "Your family member"
                val sent = EmergencyHelper.sendSms(
                    appContext, contact.phoneNumber,
                    "ElderEase: $alias has not yet confirmed taking \"$name\" (due 30 minutes ago). Please check on them."
                )
                if (sent) {
                    notifications.showReminderNotification(
                        if (fil) "Naabisuhan ang pamilya" else "Family notified",
                        if (fil) "Pinadalhan ng text si ${contact.name} dahil hindi pa nakumpirma ang $name."
                        else "${contact.name} was texted because $name hasn't been confirmed yet."
                    )
                }
            }
        }
    }
}

/** Puts every alarm back after the phone restarts (Android clears alarms on reboot). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        ) return
        goAsyncSafely(context) { appContext -> rescheduleAll(appContext) }
    }

    companion object {
        suspend fun rescheduleAll(context: Context) {
            val prefs = UserPreferencesRepository(context)
            prefs.getMedicationReminders().first().forEach { AlarmScheduler.scheduleMedication(context, it) }
            if (prefs.currentSettings().dailyCheckIns) AlarmScheduler.scheduleAllCheckIns(context)
            else AlarmScheduler.cancelAllCheckIns(context)
        }
    }
}
