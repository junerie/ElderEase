package com.veiren.elderease.health

import kotlin.math.sqrt

/**
 * Pure-Kotlin 3-stage accelerometer fall detector:
 * 1. Free-fall / sudden drop (< 4.4 m/s^2)
 * 2. Hard impact (>= 25.5 m/s^2 within 1200ms of drop, or extreme spike >= 32.0 m/s^2)
 * 3. Post-impact stillness (~1g resting for 2500ms without vigorous movement)
 */
class FallDetector {

    companion object {
        private const val DROP_THRESHOLD = 4.4f
        private const val IMPACT_AFTER_DROP_THRESHOLD = 25.5f
        private const val EXTREME_IMPACT_THRESHOLD = 32.0f
        private const val DROP_TO_IMPACT_WINDOW_MS = 1200L
        private const val STILLNESS_MIN = 7.5f
        private const val STILLNESS_MAX = 12.2f
        private const val MOVEMENT_CANCEL_THRESHOLD = 15.0f
        private const val STILLNESS_REQUIRED_MS = 2500L
        private const val COOLDOWN_MS = 30_000L
    }

    private var dropTimestampMs: Long = 0L
    private var impactTimestampMs: Long = 0L
    private var stillnessStartMs: Long = 0L
    private var lastTriggerMs: Long = -COOLDOWN_MS

    fun reset() {
        dropTimestampMs = 0L
        impactTimestampMs = 0L
        stillnessStartMs = 0L
    }

    fun onSample(ax: Float, ay: Float, az: Float, timestampMs: Long): Boolean {
        if (timestampMs - lastTriggerMs < COOLDOWN_MS) {
            return false
        }

        val magnitude = sqrt((ax * ax + ay * ay + az * az).toDouble()).toFloat()

        // Stage 1: Free-fall dip
        if (magnitude < DROP_THRESHOLD) {
            dropTimestampMs = timestampMs
        }

        // Stage 2: Impact
        val hadRecentDrop = dropTimestampMs > 0L && (timestampMs - dropTimestampMs) <= DROP_TO_IMPACT_WINDOW_MS
        if ((hadRecentDrop && magnitude >= IMPACT_AFTER_DROP_THRESHOLD) || magnitude >= EXTREME_IMPACT_THRESHOLD) {
            impactTimestampMs = timestampMs
            stillnessStartMs = 0L
            return false
        }

        // Stage 3: Post-impact stillness check
        if (impactTimestampMs > 0L) {
            if (magnitude > MOVEMENT_CANCEL_THRESHOLD) {
                // User recovered / moved vigorously -> cancel false alarm
                reset()
                return false
            }

            if (magnitude in STILLNESS_MIN..STILLNESS_MAX) {
                if (stillnessStartMs == 0L) {
                    stillnessStartMs = timestampMs
                } else if (timestampMs - stillnessStartMs >= STILLNESS_REQUIRED_MS) {
                    lastTriggerMs = timestampMs
                    reset()
                    return true
                }
            } else {
                stillnessStartMs = 0L
            }
        }

        return false
    }
}
