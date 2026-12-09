package com.veiren.elderease.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.health.NightlyCaregiverDigestWorker
import com.veiren.elderease.health.VitalsSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restores ElderEase scheduled crons and hands-free wake-word monitoring after device reboot.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = UserPreferencesRepository(context).getSettingsSnapshot()
                if (settings.isAutomatedVoiceAssistantEnabled) {
                    AutomatedVoiceAssistantScheduler(context).scheduleDailyChecks()
                }
                if (settings.watchMonitoringEnabled) {
                    VitalsSyncWorker.schedule(context)
                }
                if (settings.nightlyCaregiverDigestEnabled) {
                    NightlyCaregiverDigestWorker.schedule(context)
                }
                if (settings.wakeWordEnabled) {
                    WakeWordWatchdogWorker.schedule(context)
                    val hasMic = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) {
                        val started = VoiceActivationService.start(context)
                        if (!started) {
                            WakeWordWatchdogWorker.postResumeNotification(context)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
