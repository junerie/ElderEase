package com.veiren.elderease.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.veiren.elderease.ElderEaseApplication
import com.veiren.elderease.ElderEaseMainActivity
import com.veiren.elderease.R
import java.util.concurrent.TimeUnit

/**
 * Periodic cron watchdog that ensures "Hey Ease" wake-word listening remains active
 * or notifies the user to tap-to-resume if the OS restricted background microphone start.
 */
class WakeWordWatchdogWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "WakeWordWatchdog"
        private const val WORK_NAME = "elderease_wakeword_watchdog"
        private const val RESUME_CHANNEL_ID = "wake_word_resume_channel"
        private const val RESUME_NOTIFICATION_ID = 7905

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<WakeWordWatchdogWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
            Log.i(TAG, "Scheduled 15-minute Hey Ease watchdog cron")
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.i(TAG, "Cancelled Hey Ease watchdog cron")
        }

        fun postResumeNotification(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(
                        RESUME_CHANNEL_ID,
                        "Hands-Free Resume Reminder",
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
            val openIntent = PendingIntent.getActivity(
                context,
                RESUME_NOTIFICATION_ID,
                Intent(context, ElderEaseMainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, RESUME_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Resume \"Hey Ease\" Listening")
                .setContentText("Tap here to re-activate hands-free voice commands.")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .build()

            try {
                NotificationManagerCompat.from(context).notify(RESUME_NOTIFICATION_ID, notification)
            } catch (e: SecurityException) {
                Log.w(TAG, "Notification permission missing for wake-word resume reminder", e)
            }
        }
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? ElderEaseApplication ?: return Result.success()
        val settings = app.container.userPreferencesRepository.getSettingsSnapshot()
        if (!settings.wakeWordEnabled) {
            return Result.success()
        }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPermission) {
            return Result.success()
        }

        if (!VoiceActivationService.isServiceRunning) {
            val started = VoiceActivationService.start(applicationContext)
            if (!started) {
                postResumeNotification(applicationContext)
            }
        }
        return Result.success()
    }
}
