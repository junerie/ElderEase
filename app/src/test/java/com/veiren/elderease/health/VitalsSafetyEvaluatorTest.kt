package com.veiren.elderease.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VitalsSafetyEvaluatorTest {

    @Test
    fun flagsLowAndVeryHighBloodPressureAsUrgentWithCountdown() {
        val lowBp = VitalsSafetyEvaluator.evaluateBloodPressure(85, 55, "Lola Maria")
        assertEquals(VitalSeverity.URGENT, lowBp.severity)
        assertTrue(lowBp.shouldTriggerCountdown)
        assertTrue(lowBp.spokenCheckInTaglish.contains("85 over 55"))
        assertTrue(lowBp.spokenCheckInCebuano.contains("85 over 55"))

        val crisisBp = VitalsSafetyEvaluator.evaluateBloodPressure(185, 120, "Lola Maria")
        assertEquals(VitalSeverity.URGENT, crisisBp.severity)
        assertTrue(crisisBp.shouldTriggerCountdown)
    }

    @Test
    fun evaluatesWatchAndNormalBloodPressureWithoutCountdown() {
        val watchBp = VitalsSafetyEvaluator.evaluateBloodPressure(145, 90)
        assertEquals(VitalSeverity.WATCH, watchBp.severity)
        assertFalse(watchBp.shouldTriggerCountdown)

        val normalBp = VitalsSafetyEvaluator.evaluateBloodPressure(120, 78)
        assertEquals(VitalSeverity.NORMAL, normalBp.severity)
        assertFalse(normalBp.shouldTriggerCountdown)
    }

    @Test
    fun evaluatesHeartRateAndSpo2ThresholdsCorrectly() {
        val lowHr = VitalsSafetyEvaluator.evaluateHeartRate(40)
        assertEquals(VitalSeverity.URGENT, lowHr.severity)
        assertTrue(lowHr.shouldTriggerCountdown)

        val highHr = VitalsSafetyEvaluator.evaluateHeartRate(132)
        assertEquals(VitalSeverity.URGENT, highHr.severity)
        assertTrue(highHr.shouldTriggerCountdown)

        val normalHr = VitalsSafetyEvaluator.evaluateHeartRate(72)
        assertEquals(VitalSeverity.NORMAL, normalHr.severity)
        assertFalse(normalHr.shouldTriggerCountdown)

        val lowSpo2 = VitalsSafetyEvaluator.evaluateSpo2(89)
        assertEquals(VitalSeverity.URGENT, lowSpo2.severity)
        assertTrue(lowSpo2.shouldTriggerCountdown)

        val normalSpo2 = VitalsSafetyEvaluator.evaluateSpo2(98)
        assertEquals(VitalSeverity.NORMAL, normalSpo2.severity)
        assertFalse(normalSpo2.shouldTriggerCountdown)
    }
}
