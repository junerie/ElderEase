package com.veiren.elderease

import android.app.Application
import android.util.Log
import com.veiren.elderease.service.BootReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ElderEaseApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Make sure every saved reminder and check-in has an alarm (alarms are lost on
        // reboot, app update, or when the user force-stops the app).
        appScope.launch {
            try {
                BootReceiver.rescheduleAll(this@ElderEaseApplication)
            } catch (e: Exception) {
                Log.e("ElderEaseApplication", "Could not schedule alarms", e)
            }
        }
    }
}
