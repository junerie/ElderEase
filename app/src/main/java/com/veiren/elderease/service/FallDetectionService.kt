package com.veiren.elderease.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.veiren.elderease.ElderEaseMainActivity
import com.veiren.elderease.R
import com.veiren.elderease.health.FallDetector
import com.veiren.elderease.health.VitalsSyncWorker

class FallDetectionService : Service(), SensorEventListener {

    companion object {
        private const val TAG = "FallDetectionService"
        private const val FGS_CHANNEL_ID = "fall_monitor_channel"
        private const val FGS_NOTIFICATION_ID = 7801
        private const val ALERT_CHANNEL_ID = "fall_alert_channel"
        private const val ALERT_NOTIFICATION_ID = 7802

        fun start(context: Context) {
            val intent = Intent(context, FallDetectionService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FallDetectionService::class.java))
        }
    }

    private var sensorManager: SensorManager? = null
    private val fallDetector = FallDetector()

    override fun onCreate() {
        super.onCreate()
        createChannels()
        startAsForeground()

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer != null) {
            sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
            Log.i(TAG, "FallDetectionService registered accelerometer listener")
        } else {
            Log.w(TAG, "No accelerometer available on this device")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent?) {
        val e = event ?: return
        if (e.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val fell = fallDetector.onSample(e.values[0], e.values[1], e.values[2], System.currentTimeMillis())
        if (fell) {
            Log.w(TAG, "Possible fall detected! Launching 30s safety check-in.")
            triggerFallCheckIn()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun startAsForeground() {
        val notification: Notification = NotificationCompat.Builder(this, FGS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ElderEase Fall Protection Active")
            .setContentText("Monitoring for sudden falls and alerting caregivers if needed")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(FGS_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(FGS_NOTIFICATION_ID, notification)
        }
    }

    private fun triggerFallCheckIn() {
        val spoken = "Are you okay? It looks like a fall happened. Tap I'm Okay, or I will alert your caregiver."
        val launchIntent = Intent(this, ElderEaseMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(VitalsSyncWorker.EXTRA_VITAL_ALERT_HEADLINE, "Possible Fall Detected")
            putExtra(VitalsSyncWorker.EXTRA_VITAL_ALERT_READING, "FALL ALERT")
            putExtra(VitalsSyncWorker.EXTRA_VITAL_ALERT_SPOKEN, spoken)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            ALERT_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertNotification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ElderEase: Possible Fall Detected")
            .setContentText("Tap to confirm you are okay or call your caregiver.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pendingIntent, true)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(this).notify(ALERT_NOTIFICATION_ID, alertNotification)
            startActivity(launchIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to launch fall check-in activity", e)
        }
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val fgsChannel = NotificationChannel(
                FGS_CHANNEL_ID,
                "Fall Protection Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Fall Emergency Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
            }
            nm.createNotificationChannel(fgsChannel)
            nm.createNotificationChannel(alertChannel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        sensorManager?.unregisterListener(this)
    }
}
