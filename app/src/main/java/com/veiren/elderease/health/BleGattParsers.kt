package com.veiren.elderease.health

import kotlin.math.pow
import kotlin.math.roundToInt

data class BleBloodPressureReading(
    val systolicMmHg: Int,
    val diastolicMmHg: Int,
    val pulseBpm: Int? = null
)

data class BleSpo2Reading(
    val spo2Percent: Int,
    val pulseBpm: Int? = null
)

/**
 * Pure-Kotlin Bluetooth SIG GATT characteristic parsers for standard medical devices:
 * - Blood Pressure Measurement (0x2A35)
 * - Heart Rate Measurement (0x2A37)
 * - Pulse Oximeter Spot-Check / Continuous (0x2A5E / 0x2A5F)
 */
object BleGattParsers {

    private const val KPA_TO_MMHG = 7.50062f

    fun decodeSfloat(lowByte: Byte, highByte: Byte): Float {
        val raw = ((highByte.toInt() and 0xFF) shl 8) or (lowByte.toInt() and 0xFF)
        var mantissa = raw and 0x0FFF
        if ((mantissa and 0x0800) != 0) {
            mantissa -= 0x1000
        }
        var exponent = (raw ushr 12) and 0x0F
        if ((exponent and 0x08) != 0) {
            exponent -= 0x10
        }
        // Reserved IEEE-11073 special values (NaN, NRes, +/-INF)
        if (mantissa in 0x07FE..0x0802) return Float.NaN
        return mantissa * 10.0f.pow(exponent)
    }

    fun parseBloodPressureMeasurement(bytes: ByteArray): BleBloodPressureReading? {
        // Minimum: 1 byte flags + 3 SFLOAT values (systolic, diastolic, MAP) = 7 bytes
        if (bytes.size < 7) return null
        val flags = bytes[0].toInt() and 0xFF
        val isKpa = (flags and 0x01) != 0
        val hasTimestamp = (flags and 0x02) != 0
        val hasPulseRate = (flags and 0x04) != 0

        val rawSys = decodeSfloat(bytes[1], bytes[2])
        val rawDia = decodeSfloat(bytes[3], bytes[4])
        if (rawSys.isNaN() || rawDia.isNaN()) return null

        val factor = if (isKpa) KPA_TO_MMHG else 1.0f
        val sysMmHg = (rawSys * factor).roundToInt()
        val diaMmHg = (rawDia * factor).roundToInt()
        if (sysMmHg !in 40..280 || diaMmHg !in 25..180) return null

        var offset = 7
        if (hasTimestamp) offset += 7

        var pulseBpm: Int? = null
        if (hasPulseRate && bytes.size >= offset + 2) {
            val rawPulse = decodeSfloat(bytes[offset], bytes[offset + 1])
            if (!rawPulse.isNaN()) {
                val p = rawPulse.roundToInt()
                if (p in 25..240) pulseBpm = p
            }
        }

        return BleBloodPressureReading(
            systolicMmHg = sysMmHg,
            diastolicMmHg = diaMmHg,
            pulseBpm = pulseBpm
        )
    }

    fun parseHeartRateMeasurement(bytes: ByteArray): Int? {
        if (bytes.size < 2) return null
        val flags = bytes[0].toInt() and 0xFF
        val isUint16 = (flags and 0x01) != 0
        val bpm = if (isUint16) {
            if (bytes.size < 3) return null
            ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
        } else {
            bytes[1].toInt() and 0xFF
        }
        return bpm.takeIf { it in 25..240 }
    }

    fun parsePulseOximeterMeasurement(bytes: ByteArray): BleSpo2Reading? {
        // 1 byte flags + 2 bytes SpO2 SFLOAT + 2 bytes Pulse SFLOAT = 5 bytes minimum
        if (bytes.size < 5) return null
        val spo2Raw = decodeSfloat(bytes[1], bytes[2])
        val pulseRaw = decodeSfloat(bytes[3], bytes[4])
        if (spo2Raw.isNaN()) return null

        val spo2 = spo2Raw.roundToInt()
        if (spo2 !in 50..100) return null

        val pulse = if (!pulseRaw.isNaN()) pulseRaw.roundToInt().takeIf { it in 25..240 } else null
        return BleSpo2Reading(spo2Percent = spo2, pulseBpm = pulse)
    }
}
