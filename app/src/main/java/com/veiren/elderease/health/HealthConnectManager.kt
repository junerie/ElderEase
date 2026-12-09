package com.veiren.elderease.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.data.VitalsRepository
import com.veiren.elderease.data.local.VitalReadingEntity
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class HealthConnectAvailability {
    AVAILABLE,
    NEEDS_UPDATE,
    UNAVAILABLE
}

data class VitalSyncSummary(
    val newCount: Int = 0,
    val urgentReading: VitalReadingEntity? = null,
    val urgentEvaluation: VitalEvaluation? = null,
    val errorMessage: String? = null
)

class HealthConnectManager(
    private val context: Context,
    private val vitalsRepository: VitalsRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    companion object {
        private const val TAG = "HealthConnectManager"
        private const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"

        val REQUIRED_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(BloodPressureRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(OxygenSaturationRecord::class)
        )
    }

    fun getAvailability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.NEEDS_UPDATE
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    suspend fun hasAllPermissions(): Boolean {
        if (getAvailability() != HealthConnectAvailability.AVAILABLE) return false
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(REQUIRED_PERMISSIONS)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Health Connect permissions", e)
            false
        }
    }

    suspend fun syncRecentVitals(lookbackHours: Long = 24L): VitalSyncSummary {
        if (getAvailability() != HealthConnectAvailability.AVAILABLE) {
            return VitalSyncSummary(errorMessage = "Health Connect is not available on this device.")
        }
        if (!hasAllPermissions()) {
            return VitalSyncSummary(errorMessage = "Smartwatch Health Connect permissions are not granted yet.")
        }

        return try {
            val client = HealthConnectClient.getOrCreate(context)
            val settings = userPreferencesRepository.getSettingsSnapshot()
            val config = VitalsThresholdConfig.fromSettings(settings)
            val alias = settings.userAlias

            val end = Instant.now()
            val start = end.minus(lookbackHours, ChronoUnit.HOURS)
            val range = TimeRangeFilter.between(start, end)

            var newCount = 0
            var latestUrgentEntity: VitalReadingEntity? = null
            var latestUrgentEval: VitalEvaluation? = null

            // 1. Blood Pressure
            val bpResp = client.readRecords(ReadRecordsRequest(BloodPressureRecord::class, timeRangeFilter = range))
            for (rec in bpResp.records) {
                val sys = rec.systolic.inMillimetersOfMercury.roundToInt()
                val dia = rec.diastolic.inMillimetersOfMercury.roundToInt()
                val eval = VitalsSafetyEvaluator.evaluateBloodPressure(sys, dia, alias, config)
                val entity = VitalReadingEntity(
                    externalId = "hc_bp_${rec.metadata.id}",
                    type = "BLOOD_PRESSURE",
                    systolicMmHg = sys,
                    diastolicMmHg = dia,
                    source = "HEALTH_CONNECT",
                    severity = eval.severity.name,
                    notes = eval.headline,
                    timestamp = rec.time.toEpochMilli()
                )
                if (vitalsRepository.insertIfNew(entity)) {
                    newCount++
                    if (eval.shouldTriggerCountdown &&
                        (latestUrgentEntity == null || entity.timestamp > latestUrgentEntity.timestamp)
                    ) {
                        latestUrgentEntity = entity
                        latestUrgentEval = eval
                    }
                }
            }

            // 2. Heart Rate
            val hrResp = client.readRecords(ReadRecordsRequest(HeartRateRecord::class, timeRangeFilter = range))
            for (rec in hrResp.records) {
                val lastSample = rec.samples.maxByOrNull { it.time } ?: continue
                val bpm = lastSample.beatsPerMinute.toInt()
                val eval = VitalsSafetyEvaluator.evaluateHeartRate(bpm, alias, config)
                val entity = VitalReadingEntity(
                    externalId = "hc_hr_${rec.metadata.id}",
                    type = "HEART_RATE",
                    heartRateBpm = bpm,
                    source = "HEALTH_CONNECT",
                    severity = eval.severity.name,
                    notes = eval.headline,
                    timestamp = lastSample.time.toEpochMilli()
                )
                if (vitalsRepository.insertIfNew(entity)) {
                    newCount++
                    if (eval.shouldTriggerCountdown &&
                        (latestUrgentEntity == null || entity.timestamp > latestUrgentEntity.timestamp)
                    ) {
                        latestUrgentEntity = entity
                        latestUrgentEval = eval
                    }
                }
            }

            // 3. Oxygen Saturation (SpO2)
            val spo2Resp = client.readRecords(ReadRecordsRequest(OxygenSaturationRecord::class, timeRangeFilter = range))
            for (rec in spo2Resp.records) {
                val pct = rec.percentage.value.roundToInt()
                val eval = VitalsSafetyEvaluator.evaluateSpo2(pct, alias, config)
                val entity = VitalReadingEntity(
                    externalId = "hc_spo2_${rec.metadata.id}",
                    type = "SPO2",
                    spo2Percent = pct,
                    source = "HEALTH_CONNECT",
                    severity = eval.severity.name,
                    notes = eval.headline,
                    timestamp = rec.time.toEpochMilli()
                )
                if (vitalsRepository.insertIfNew(entity)) {
                    newCount++
                    if (eval.shouldTriggerCountdown &&
                        (latestUrgentEntity == null || entity.timestamp > latestUrgentEntity.timestamp)
                    ) {
                        latestUrgentEntity = entity
                        latestUrgentEval = eval
                    }
                }
            }

            VitalSyncSummary(
                newCount = newCount,
                urgentReading = latestUrgentEntity,
                urgentEvaluation = latestUrgentEval
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed syncing Health Connect vitals", e)
            VitalSyncSummary(errorMessage = e.message ?: "Sync failed")
        }
    }
}
