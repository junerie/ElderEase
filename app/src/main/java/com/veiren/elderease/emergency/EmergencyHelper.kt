package com.veiren.elderease.emergency

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.net.toUri
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.Locale

/** Calls and texts the emergency contact. */
object EmergencyHelper {
    private const val TAG = "EmergencyHelper"

    private fun has(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Keep only digits and a leading "+", so "0917 123 4567" dials correctly. */
    fun cleanNumber(raw: String): String {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        return if (trimmed.startsWith("+")) "+$digits" else digits
    }

    /**
     * Places the call directly when CALL_PHONE is granted; otherwise opens the dialer with the
     * number filled in, so the user only has to press the green button.
     * Returns true if the call (or dialer) was started.
     */
    fun call(context: Context, phoneNumber: String): Boolean {
        val number = cleanNumber(phoneNumber)
        if (number.isEmpty()) return false
        val uri = "tel:$number".toUri()
        val intent = if (has(context, Manifest.permission.CALL_PHONE)) Intent(Intent.ACTION_CALL, uri) else Intent(Intent.ACTION_DIAL, uri)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not start call", e)
            false
        }
    }

    /** Sends a text in the background. Returns false if SEND_SMS is not granted or sending failed. */
    fun sendSms(context: Context, phoneNumber: String, message: String): Boolean {
        val number = cleanNumber(phoneNumber)
        if (number.isEmpty() || !has(context, Manifest.permission.SEND_SMS)) return false
        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager.sendMultipartTextMessage(number, null, smsManager.divideMessage(message), null, null)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not send SMS", e)
            false
        }
    }

    /** Most recent known location from GPS or network, without waiting for a new fix. */
    @SuppressLint("MissingPermission")
    fun lastKnownLocation(context: Context): Location? {
        if (!has(context, Manifest.permission.ACCESS_FINE_LOCATION) && !has(context, Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return try {
            manager.getProviders(true)
                .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
        } catch (e: Exception) {
            Log.e(TAG, "Could not read location", e)
            null
        }
    }

    fun sosMessage(alias: String?, location: Location?): String {
        val who = alias?.takeIf { it.isNotBlank() } ?: "Your family member"
        val where = location?.let {
            String.format(Locale.US, " Location: https://maps.google.com/?q=%.6f,%.6f", it.latitude, it.longitude)
        } ?: ""
        return "EMERGENCY from ElderEase: $who pressed SOS and needs help.$where"
    }

    data class SosResult(val smsSent: Boolean, val callStarted: Boolean, val includedLocation: Boolean)

    /** Texts the contact (with location if allowed), then calls them. */
    fun triggerSos(context: Context, phoneNumber: String, alias: String?, shareLocation: Boolean): SosResult {
        val location = if (shareLocation) lastKnownLocation(context) else null
        val smsSent = sendSms(context, phoneNumber, sosMessage(alias, location))
        val callStarted = call(context, phoneNumber)
        return SosResult(smsSent, callStarted, location != null && smsSent)
    }
}
