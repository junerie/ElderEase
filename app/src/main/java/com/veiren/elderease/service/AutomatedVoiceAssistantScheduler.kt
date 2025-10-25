package com.veiren.elderease.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import java.util.*

class AutomatedVoiceAssistantScheduler(private val context: Context) {
    companion object {
        private const val TAG = "AutoVoiceScheduler"
        private const val REQUEST_CODE_MORNING = 1001
        private const val REQUEST_CODE_AFTERNOON = 1002
        private const val REQUEST_CODE_EVENING = 1003
    }

    fun scheduleDailyChecks() {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            
            // Schedule morning check at 5 AM
            scheduleAlarm(alarmManager, 5, 0, REQUEST_CODE_MORNING)
            
            // Schedule afternoon check at 12 PM
            scheduleAlarm(alarmManager, 12, 0, REQUEST_CODE_AFTERNOON)
            
            // Schedule evening check at 5 PM
            scheduleAlarm(alarmManager, 17, 0, REQUEST_CODE_EVENING)
            
            Log.d(TAG, "Daily voice assistant checks scheduled successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error scheduling daily checks", e)
        }
    }

    private fun scheduleAlarm(alarmManager: AlarmManager, hour: Int, minute: Int, requestCode: Int) {
        val intent = Intent(context, AutomatedVoiceAssistantReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }

        // If the time has already passed today, schedule for tomorrow
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }

        // Set repeating alarm for daily checks
        alarmManager.setRepeating(
            AlarmManager.RTC_WAKEUP,
            calendar.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }

    fun cancelScheduledChecks() {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            
            // Cancel morning check
            cancelAlarm(alarmManager, REQUEST_CODE_MORNING)
            
            // Cancel afternoon check
            cancelAlarm(alarmManager, REQUEST_CODE_AFTERNOON)
            
            // Cancel evening check
            cancelAlarm(alarmManager, REQUEST_CODE_EVENING)
            
            Log.d(TAG, "Daily voice assistant checks cancelled")
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling scheduled checks", e)
        }
    }

    private fun cancelAlarm(alarmManager: AlarmManager, requestCode: Int) {
        val intent = Intent(context, AutomatedVoiceAssistantReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }
}