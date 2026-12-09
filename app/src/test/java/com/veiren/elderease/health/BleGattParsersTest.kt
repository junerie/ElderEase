package com.veiren.elderease.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BleGattParsersTest {

    @Test
    fun parsesBloodPressureInMmHgWithPulse() {
        // flags = 0x04 (mmHg + pulse rate present), sys=120 (0x0078), dia=80 (0x0050), map=93 (0x005D), pulse=72 (0x0048)
        val payload = byteArrayOf(
            0x04,
            0x78, 0x00,
            0x50, 0x00,
            0x5D, 0x00,
            0x48, 0x00
        )
        val reading = BleGattParsers.parseBloodPressureMeasurement(payload)
        assertNotNull(reading)
        assertEquals(120, reading!!.systolicMmHg)
        assertEquals(80, reading.diastolicMmHg)
        assertEquals(72, reading.pulseBpm)
    }

    @Test
    fun parsesBloodPressureInKpaAndConvertsToMmHg() {
        // flags = 0x01 (kPa), sys=16.0 kPa (~120 mmHg, SFLOAT: 160 * 10^-1 -> exp=-1 (0xF), mantissa=160 (0x0A0) -> 0xF0A0)
        // dia=10.0 kPa (~75 mmHg, SFLOAT: 100 * 10^-1 -> 0xF064), map=12.0 kPa (0xF078)
        val payload = byteArrayOf(
            0x01,
            0xA0.toByte(), 0xF0.toByte(),
            0x64, 0xF0.toByte(),
            0x78, 0xF0.toByte()
        )
        val reading = BleGattParsers.parseBloodPressureMeasurement(payload)
        assertNotNull(reading)
        assertEquals(120, reading!!.systolicMmHg)
        assertEquals(75, reading.diastolicMmHg)
        assertNull(reading.pulseBpm)
    }

    @Test
    fun parsesHeartRateUint8AndUint16() {
        assertEquals(74, BleGattParsers.parseHeartRateMeasurement(byteArrayOf(0x00, 74)))
        assertEquals(165, BleGattParsers.parseHeartRateMeasurement(byteArrayOf(0x01, 165.toByte(), 0x00)))
    }

    @Test
    fun parsesPulseOximeterSpo2AndPulse() {
        // flags = 0x00, SpO2=98 (0x0062), Pulse=68 (0x0044)
        val payload = byteArrayOf(0x00, 0x62, 0x00, 0x44, 0x00)
        val reading = BleGattParsers.parsePulseOximeterMeasurement(payload)
        assertNotNull(reading)
        assertEquals(98, reading!!.spo2Percent)
        assertEquals(68, reading.pulseBpm)
    }
}
