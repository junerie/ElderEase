package com.veiren.elderease.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceVitalParserTest {

    @Test
    fun parsesBloodPressureAcrossEnglishTaglishAndCebuano() {
        assertEquals(
            ParsedVital.BloodPressure(85, 55),
            VoiceVitalParser.parse("My blood pressure is 85 over 55")
        )
        assertEquals(
            ParsedVital.BloodPressure(130, 85),
            VoiceVitalParser.parse("Ang presyon ko ay 130/85")
        )
        assertEquals(
            ParsedVital.BloodPressure(118, 76),
            VoiceVitalParser.parse("Akong BP karon 118 sa 76")
        )
    }

    @Test
    fun parsesHeartRateAndSpo2Readings() {
        assertEquals(
            ParsedVital.HeartRate(112),
            VoiceVitalParser.parse("My heart rate is 112 bpm")
        )
        assertEquals(
            ParsedVital.Spo2(97),
            VoiceVitalParser.parse("Oxygen level is 97%")
        )
        assertNull(VoiceVitalParser.parse("What time is my Amlodipine reminder?"))
    }
}
