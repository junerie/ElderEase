package com.veiren.elderease.health

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.veiren.elderease.ElderEaseApplication
import kotlinx.coroutines.flow.firstOrNull
import java.util.Calendar
import java.util.concurrent.TimeUnit

class NightlyCaregiverDigestWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "NightlyDigestWorker"
        private const val WORK_NAME = "elderease_nightly_caregiver_digest"

        fun schedule(context: Context) {
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
            }
            val initialDelayMinutes = ((target.timeInMillis - now.timeInMillis) / 60_000L).coerceAtLeast(1L)

            val request = PeriodicWorkRequestBuilder<NightlyCaregiverDigestWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
            Log.i(TAG, "Scheduled nightly 8 PM caregiver SMS digest (initial delay ${initialDelayMinutes}m)")
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.i(TAG, "Cancelled nightly caregiver SMS digest")
        }
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? ElderEaseApplication ?: return Result.success()
        val container = app.container
        val settings = container.userPreferencesRepository.getSettingsSnapshot()
        if (!settings.nightlyCaregiverDigestEnabled) {
            return Result.success()
        }

        val latestVitals = container.vitalsRepository.getRecent(limit = 10)
        val latestMood = container.wellBeingRepository.getLatestResponse().firstOrNull()
        val activeReminders = container.reminderRepository.getAllActiveReminders()

        val digest = container.caregiverAlertManager.buildDailyDigestText(
            alias = settings.userAlias,
            latestVitals = latestVitals,
            latestMood = latestMood,
            activeReminders = activeReminders
        )

        val sent = container.caregiverAlertManager.sendCaregiverDigestSms(
            primaryContact = settings.emergencyContact,
            secondaryContact = settings.secondaryContact,
            digestText = digest
        )
        Log.i(TAG, "Nightly caregiver digest sent to $sent recipient(s)")
        return Result.success()
    }
}
