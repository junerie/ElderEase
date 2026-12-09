package com.veiren.elderease.health

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FallDetectorTest {

    @Test
    fun triggersOnlyOnDropImpactAndStillnessAndRespectsCooldown() {
        val detector = FallDetector()

        // Normal walking / resting samples should not trigger
        assertFalse(detector.onSample(0f, 9.8f, 0f, 1000L))
        assertFalse(detector.onSample(1.2f, 11.5f, 0.5f, 1200L))

        // Stage 1: Free-fall dip (< 4.4 m/s^2)
        assertFalse(detector.onSample(0.5f, 1.5f, 0.5f, 2000L))

        // Stage 2: Hard impact (>= 25.5 m/s^2) within 1.2s
        assertFalse(detector.onSample(5.0f, 28.0f, 3.0f, 2400L))

        // Stage 3: Resting motionless (~1g) for >= 2.5s
        assertFalse(detector.onSample(0.1f, 9.8f, 0.2f, 3000L))
        assertFalse(detector.onSample(0.1f, 9.7f, 0.2f, 4500L))
        assertTrue("Should confirm fall after 2.5s stillness", detector.onSample(0.2f, 9.8f, 0.1f, 5600L))

        // Cooldown prevents immediate re-trigger
        assertFalse(detector.onSample(0.5f, 1.0f, 0.5f, 7000L))
        assertFalse(detector.onSample(5.0f, 30.0f, 3.0f, 7200L))
        assertFalse(detector.onSample(0.1f, 9.8f, 0.2f, 10000L))
    }

    @Test
    fun cancelsFalseAlarmWhenUserMovesAfterImpact() {
        val detector = FallDetector()
        assertFalse(detector.onSample(0.5f, 1.5f, 0.5f, 1000L))
        assertFalse(detector.onSample(2.0f, 29.0f, 2.0f, 1300L))
        // User immediately stands up / moves phone vigorously (> 15 m/s^2)
        assertFalse(detector.onSample(4.0f, 16.5f, 3.0f, 2000L))
        assertFalse(detector.onSample(0.0f, 9.8f, 0.0f, 5000L))
    }
}
