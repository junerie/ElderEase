package com.veiren.elderease.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.veiren.elderease.data.MedicationReminder
import java.util.Calendar

/**
 * Schedules every alarm in the app. Alarms are one-shot and exact (`setExactAndAllowWhileIdle`)
 * so they still ring on time when the phone is dozing; each receiver schedules the next day's
 * alarm itself. `setRepeating` was used before, which Android may delay by minutes or hours.
 */
object AlarmScheduler {
    private const val TAG = "AlarmScheduler"

    const val EXTRA_REMINDER_ID = "reminder_id"
    const val EXTRA_MEDICATION_NAME = "medication_name"
    const val EXTRA_CHECK_IN_SLOT = "check_in_slot"

    /** How long after a dose is due before family is told it was missed. */
    const val MISSED_DOSE_DELAY_MS = 30 * 60 * 1000L

    private const val MISSED_DOSE_REQUEST_OFFSET = 500_000_000

    /** Daily check-in slots: request code, hour, minute. */
    enum class CheckInSlot(val requestCode: Int, val hour: Int, val minute: Int) {
        MORNING(1001, 7, 0),
        NOON(1002, 12, 0),
        EVENING(1003, 17, 0),
    }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        return alarmManager.canScheduleExactAlarms()
    }

    /** Next time today/tomorrow that the clock reads [hour]:[minute]. */
    fun nextTriggerAt(hour: Int, minute: Int, now: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= now) calendar.add(Calendar.DAY_OF_MONTH, 1)
        return calendar.timeInMillis
    }

    private fun setAlarm(context: Context, triggerAt: Long, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        try {
            if (canScheduleExact(context)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                // Without the "Alarms & reminders" permission the alarm can be a few minutes late.
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm refused, falling back to inexact", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun broadcast(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    // ---- Medication ----

    private fun medicationIntent(context: Context, reminder: MedicationReminder) =
        Intent(context, ReminderReceiver::class.java)
            .putExtra(EXTRA_REMINDER_ID, reminder.id)
            .putExtra(EXTRA_MEDICATION_NAME, reminder.name)

    fun scheduleMedication(context: Context, reminder: MedicationReminder) {
        if (!reminder.isActive) return
        setAlarm(
            context,
            nextTriggerAt(reminder.hour, reminder.minute),
            broadcast(context, reminder.id, medicationIntent(context, reminder))
        )
    }

    fun cancelMedication(context: Context, reminder: MedicationReminder) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        alarmManager.cancel(broadcast(context, reminder.id, medicationIntent(context, reminder)))
        alarmManager.cancel(broadcast(context, missedDoseRequestCode(reminder.id), missedDoseIntent(context, reminder.id, reminder.name)))
    }

    private fun missedDoseRequestCode(reminderId: Int) = reminderId xor MISSED_DOSE_REQUEST_OFFSET

    private fun missedDoseIntent(context: Context, reminderId: Int, name: String) =
        Intent(context, MissedDoseReceiver::class.java)
            .putExtra(EXTRA_REMINDER_ID, reminderId)
            .putExtra(EXTRA_MEDICATION_NAME, name)

    fun scheduleMissedDoseCheck(context: Context, reminderId: Int, name: String) {
        setAlarm(
            context,
            System.currentTimeMillis() + MISSED_DOSE_DELAY_MS,
            broadcast(context, missedDoseRequestCode(reminderId), missedDoseIntent(context, reminderId, name))
        )
    }

    // ---- Daily check-ins ----

    private fun checkInIntent(context: Context, slot: CheckInSlot) =
        Intent(context, AutomatedVoiceAssistantReceiver::class.java).putExtra(EXTRA_CHECK_IN_SLOT, slot.name)

    fun scheduleCheckIn(context: Context, slot: CheckInSlot) {
        setAlarm(context, nextTriggerAt(slot.hour, slot.minute), broadcast(context, slot.requestCode, checkInIntent(context, slot)))
    }

    fun scheduleAllCheckIns(context: Context) = CheckInSlot.entries.forEach { scheduleCheckIn(context, it) }

    fun cancelAllCheckIns(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        CheckInSlot.entries.forEach { slot ->
            alarmManager.cancel(broadcast(context, slot.requestCode, checkInIntent(context, slot)))
        }
    }
}
