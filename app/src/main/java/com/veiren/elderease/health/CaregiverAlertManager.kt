package com.veiren.elderease.health

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.veiren.elderease.data.EmergencyContact
import com.veiren.elderease.data.Reminder
import com.veiren.elderease.data.WellBeingResponse
import com.veiren.elderease.data.local.VitalReadingEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CaregiverAlertOutcome(
    val smsSentCount: Int,
    val callInitiated: Boolean,
    val statusSummary: String
)

class CaregiverAlertManager(private val context: Context) {

    companion object {
        private const val TAG = "CaregiverAlertManager"
    }

    fun sendCaregiverEmergencyAlert(
        alias: String?,
        primaryContact: EmergencyContact?,
        secondaryContact: EmergencyContact?,
        alertDetails: String,
        autoSmsEnabled: Boolean,
        initiateCall: Boolean
    ): CaregiverAlertOutcome {
        val recipients = listOfNotNull(primaryContact, secondaryContact)
            .filter { it.phoneNumber.isNotBlank() }
            .distinctBy { it.phoneNumber.trim() }

        if (recipients.isEmpty()) {
            return CaregiverAlertOutcome(
                smsSentCount = 0,
                callInitiated = false,
                statusSummary = "No caregiver emergency contact is saved yet."
            )
        }

        val seniorName = alias?.takeIf { it.isNotBlank() } ?: "ElderEase User"
        val mapLink = buildBestLocationUrl()
        val smsBody = buildString {
            append("ELDEREASE ALERT for $seniorName: $alertDetails.")
            if (mapLink != null) {
                append(" Location: $mapLink")
            }
            append(" Please check on them right away.")
        }

        var smsSent = 0
        if (autoSmsEnabled && hasPermission(Manifest.permission.SEND_SMS)) {
            val smsManager = getSmsManager()
            for (contact in recipients) {
                try {
                    val parts = smsManager.divideMessage(smsBody)
                    if (parts.size > 1) {
                        smsManager.sendMultipartTextMessage(contact.phoneNumber, null, parts, null, null)
                    } else {
                        smsManager.sendTextMessage(contact.phoneNumber, null, smsBody, null, null)
                    }
                    smsSent++
                } catch (e: Exception) {
                    Log.e(TAG, "Failed sending SMS to ${contact.name}", e)
                }
            }
        }

        var called = false
        if (initiateCall && primaryContact != null && primaryContact.phoneNumber.isNotBlank()) {
            val telUri = Uri.parse("tel:${primaryContact.phoneNumber.trim()}")
            val callIntent = if (hasPermission(Manifest.permission.CALL_PHONE)) {
                Intent(Intent.ACTION_CALL, telUri)
            } else {
                Intent(Intent.ACTION_DIAL, telUri)
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(callIntent)
                called = true
            } catch (e: Exception) {
                Log.e(TAG, "Failed initiating phone call", e)
            }
        }

        val summary = buildString {
            if (smsSent > 0) append("Sent SOS SMS to $smsSent caregiver(s). ")
            if (called) append("Calling ${primaryContact?.name ?: "caregiver"}.")
            if (smsSent == 0 && !called) append("Unable to send SMS or call (check permissions).")
        }.trim()

        return CaregiverAlertOutcome(
            smsSentCount = smsSent,
            callInitiated = called,
            statusSummary = summary
        )
    }

    fun sendCaregiverDigestSms(
        primaryContact: EmergencyContact?,
        secondaryContact: EmergencyContact?,
        digestText: String
    ): Int {
        if (!hasPermission(Manifest.permission.SEND_SMS)) return 0
        val recipients = listOfNotNull(primaryContact, secondaryContact)
            .filter { it.phoneNumber.isNotBlank() }
            .distinctBy { it.phoneNumber.trim() }
        if (recipients.isEmpty()) return 0

        val smsManager = getSmsManager()
        var sentCount = 0
        for (contact in recipients) {
            try {
                val parts = smsManager.divideMessage(digestText)
                if (parts.size > 1) {
                    smsManager.sendMultipartTextMessage(contact.phoneNumber, null, parts, null, null)
                } else {
                    smsManager.sendTextMessage(contact.phoneNumber, null, digestText, null, null)
                }
                sentCount++
            } catch (e: Exception) {
                Log.e(TAG, "Failed sending nightly digest SMS to ${contact.name}", e)
            }
        }
        return sentCount
    }

    fun buildDailyDigestText(
        alias: String?,
        latestVitals: List<VitalReadingEntity>,
        latestMood: WellBeingResponse?,
        activeReminders: List<Reminder>
    ): String {
        val name = alias?.takeIf { it.isNotBlank() } ?: "Senior"
        val dateStr = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault()).format(Date())

        val bp = latestVitals.firstOrNull { it.type == "BLOOD_PRESSURE" }
        val hr = latestVitals.firstOrNull { it.type == "HEART_RATE" }
        val spo2 = latestVitals.firstOrNull { it.type == "SPO2" }

        return buildString {
            appendLine("ElderEase Health Update for $name ($dateStr)")
            appendLine("• Blood Pressure: ${bp?.let { "${it.systolicMmHg}/${it.diastolicMmHg} mmHg (${it.severity})" } ?: "No reading yet"}")
            appendLine("• Heart Rate: ${hr?.let { "${it.heartRateBpm} bpm (${it.severity})" } ?: "No reading yet"}")
            appendLine("• Blood Oxygen (SpO2): ${spo2?.let { "${it.spo2Percent}% (${it.severity})" } ?: "No reading yet"}")
            appendLine("• Latest Mood: ${latestMood?.mood?.displayName ?: "Not logged yet"}")
            appendLine("• Scheduled Meds (${activeReminders.size}): ${activeReminders.take(4).joinToString(", ") { "${it.medicationName} @ ${it.timeFormatted}" }.ifBlank { "None" }}")
        }.trim()
    }

    @SuppressLint("MissingPermission")
    private fun buildBestLocationUrl(): String? {
        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) &&
            !hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        ) {
            return null
        }
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = lm.getProviders(true)
            var best: Location? = null
            for (provider in providers) {
                val loc = lm.getLastKnownLocation(provider) ?: continue
                if (best == null || loc.accuracy < best.accuracy) {
                    best = loc
                }
            }
            best?.let {
                String.format(Locale.US, "https://maps.google.com/?q=%.5f,%.5f", it.latitude, it.longitude)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read last known location", e)
            null
        }
    }

    private fun getSmsManager(): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
