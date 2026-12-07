package com.veiren.elderease.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.veiren.elderease.AliasSetupActivity
import com.veiren.elderease.R
import com.veiren.elderease.data.AppLanguage

/** Builds and shows the app's notifications. */
class ReminderNotificationService(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "reminder_channel"
        private const val GENERAL_NOTIFICATION_ID = 1

        fun medicationNotificationId(reminderId: Int) = reminderId
    }

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Medication reminders and daily check-ins"
                enableVibration(true)
                enableLights(true)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(context, AliasSetupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun baseBuilder(title: String, message: String) =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0, 1000, 500, 1000))

    fun showReminderNotification(title: String, message: String, id: Int = GENERAL_NOTIFICATION_ID) {
        if (!canNotify()) return
        notifySafely(id, baseBuilder(title, message).build())
    }

    /** Medication notification with a big "I took it" / "Nainom ko na" button. */
    fun showMedicationNotification(reminderId: Int, medicationName: String, language: AppLanguage) {
        if (!canNotify()) return
        val fil = language == AppLanguage.FILIPINO
        val takenIntent = Intent(context, MedicationTakenReceiver::class.java)
            .putExtra(AlarmScheduler.EXTRA_REMINDER_ID, reminderId)
        val takenPending = PendingIntent.getBroadcast(
            context, reminderId, takenIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = baseBuilder(
            if (fil) "Paalala sa Gamot" else "Medication Reminder",
            if (fil) "Oras na para inumin ang iyong $medicationName." else "It's time to take your $medicationName."
        )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(false)
            .addAction(0, if (fil) "Nainom ko na" else "I took it", takenPending)
            .build()
        notifySafely(medicationNotificationId(reminderId), notification)
    }

    private fun notifySafely(id: Int, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Notification permission was revoked between the check and the call.
            android.util.Log.w("ReminderNotification", "Notification permission missing", e)
        }
    }

    fun cancel(id: Int) = NotificationManagerCompat.from(context).cancel(id)
}
