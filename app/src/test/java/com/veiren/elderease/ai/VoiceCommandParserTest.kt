package com.veiren.elderease.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandParserTest {

    private fun parse(text: String) = VoiceCommandParser.parse(text)

    @Test fun `short cries for help start SOS`() {
        listOf("Help!", "help me", "Tulong!", "Tulong po", "Saklolo!").forEach {
            assertEquals(it, VoiceCommand.Emergency, parse(it))
        }
    }

    @Test fun `strong emergency phrases start SOS anywhere in the sentence`() {
        listOf("I fell in the bathroom", "Nahulog ako sa hagdan", "I can't breathe", "call an ambulance please").forEach {
            assertEquals(it, VoiceCommand.Emergency, parse(it))
        }
    }

    @Test fun `asking for help with something else does not start SOS`() {
        assertEquals(VoiceCommand.OpenReminders, parse("can you help me set a reminder for my vitamins"))
        assertTrue(parse("tulungan mo ako maghanap ng recipe ng sinigang") is VoiceCommand.Chat)
        assertNotEquals(VoiceCommand.Emergency, parse("help me understand this letter from the bank"))
    }

    @Test fun `call family in English and Filipino`() {
        assertEquals(VoiceCommand.CallFamily, parse("Call my daughter"))
        assertEquals(VoiceCommand.CallFamily, parse("Tawagan mo si anak"))
    }

    @Test fun `don't call is never a call`() {
        assertTrue(parse("Don't call my son, he's busy") is VoiceCommand.Chat)
        assertTrue(parse("huwag tawagan ang anak ko") is VoiceCommand.Chat)
    }

    @Test fun `medicine taken`() {
        assertEquals(VoiceCommand.MedicineTaken, parse("Nainom ko na"))
        assertEquals(VoiceCommand.MedicineTaken, parse("I took my medicine"))
    }

    @Test fun `reminders and check in`() {
        assertEquals(VoiceCommand.OpenReminders, parse("Open my reminders"))
        assertEquals(VoiceCommand.OpenReminders, parse("Ipakita ang paalala"))
        assertEquals(VoiceCommand.CheckIn, parse("I want to record my mood"))
    }

    @Test fun `words inside other words do not match`() {
        // "this" contains "hi", "sos" is inside "sosyal" — neither should trigger anything.
        assertTrue(parse("this is nice") is VoiceCommand.Chat)
        assertTrue(parse("ang sosyal mo") is VoiceCommand.Chat)
    }

    @Test fun `normalize strips accents punctuation and apostrophes`() {
        assertEquals("dont call", VoiceCommandParser.normalize("Don't  CALL!"))
        assertEquals("nanay", VoiceCommandParser.normalize("Nánay"))
    }
}
