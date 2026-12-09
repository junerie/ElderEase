package com.veiren.elderease.health

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.veiren.elderease.ElderEaseApplication
import com.veiren.elderease.ElderEaseMainActivity
import com.veiren.elderease.R
import java.util.concurrent.TimeUnit

class VitalsSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "VitalsSyncWorker"
        private const val WORK_NAME = "elderease_vitals_sync"
        private const val ALERT_CHANNEL_ID = "vital_urgent_channel"
        private const val ALERT_NOTIFICATION_ID = 7701

        const val EXTRA_VITAL_ALERT_HEADLINE = "extra_vital_alert_headline"
        const val EXTRA_VITAL_ALERT_READING = "extra_vital_alert_reading"
        const val EXTRA_VITAL_ALERT_SPOKEN = "extra_vital_alert_spoken"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<VitalsSyncWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
            Log.i(TAG, "Scheduled 15-minute smartwatch vitals sync")
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.i(TAG, "Cancelled smartwatch vitals sync")
        }
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? ElderEaseApplication ?: return Result.success()
        val settings = app.container.userPreferencesRepository.getSettingsSnapshot()
        if (!settings.watchMonitoringEnabled) {
            return Result.success()
        }

        val summary = app.container.healthConnectManager.syncRecentVitals(lookbackHours = 2L)
        val urgent = summary.urgentReading
        val eval = summary.urgentEvaluation
        val oneHourAgoMs = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)

        if (urgent != null && eval != null && urgent.timestamp >= oneHourAgoMs) {
            postUrgentVitalNotification(eval)
        }
        return Result.success()
    }

    private fun postUrgentVitalNotification(eval: VitalEvaluation) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Urgent Vital Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when smartwatch or manual blood pressure / heart rate is abnormal"
                enableVibration(true)
            }
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }

        val launchIntent = Intent(applicationContext, ElderEaseMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_VITAL_ALERT_HEADLINE, eval.headline)
            putExtra(EXTRA_VITAL_ALERT_READING, eval.readingDisplay)
            putExtra(EXTRA_VITAL_ALERT_SPOKEN, eval.spokenCheckInTaglish)
        }

        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            ALERT_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(applicationContext, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ElderEase Urgent Alert: ${eval.headline}")
            .setContentText(eval.advice)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        try {
            NotificationManagerCompat.from(applicationContext).notify(ALERT_NOTIFICATION_ID, builder.build())
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification permission not granted for urgent vital alert", se)
        }
    }
}
