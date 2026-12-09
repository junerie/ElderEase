package com.veiren.elderease.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordAndCommandParserTest {

    @Test
    fun detectsEnglishAndTaglishWakeWordVariants() {
        val heyEase = WakeWordDetector.detect("Hey Ease, open mo nga ang YouTube Music at mag play")
        assertNotNull(heyEase)
        assertEquals("hey ease", heyEase!!.matchedPhrase)
        assertEquals("open mo nga ang youtube music at mag play", heyEase.commandAfterWakeWord)

        val helloEase = WakeWordDetector.detect("Hello Ease")
        assertNotNull(helloEase)
        assertEquals("", helloEase!!.commandAfterWakeWord)

        val heyEas = WakeWordDetector.detect("hey eas buksan ang flashlight")
        assertNotNull(heyEas)
        assertEquals("buksan ang flashlight", heyEas!!.commandAfterWakeWord)

        val hoyEase = WakeWordDetector.detect("Hoy ease, tawagan ang caregiver")
        assertNotNull(hoyEase)
        assertEquals("tawagan ang caregiver", hoyEase!!.commandAfterWakeWord)

        val elderEase = WakeWordDetector.detect("ElderEase what time is it")
        assertNotNull(elderEase)
        assertEquals("what time is it", elderEase!!.commandAfterWakeWord)

        val standalone = WakeWordDetector.detect("Ease open Spotify")
        assertNotNull(standalone)
        assertEquals("open spotify", standalone!!.commandAfterWakeWord)
    }

    @Test
    fun avoidsFalsePositivesInNormalSpeech() {
        assertNull(WakeWordDetector.detect("It is easy to drink water"))
        assertNull(WakeWordDetector.detect("I can walk with ease today"))
        assertNull(WakeWordDetector.detect("Please ease my back pain"))
    }

    @Test
    fun parsesTaglishYouTubeMusicOpenAndPlayCommand() {
        val cmd = VoiceCommandRouter.parse("open mo nga ang youtube music at mag play")
        assertTrue(cmd is VoiceCommand.OpenAndPlayMedia)
        val media = cmd as VoiceCommand.OpenAndPlayMedia
        assertEquals(MediaApp.YOUTUBE_MUSIC, media.targetApp)
        assertNull(media.query)
        assertTrue(media.shouldAutoPlay)
    }

    @Test
    fun parsesSongSearchAndBareAppOpenSeparately() {
        val playQuery = VoiceCommandRouter.parse("play Freddie Aguilar on YouTube Music")
        assertTrue(playQuery is VoiceCommand.OpenAndPlayMedia)
        val pq = playQuery as VoiceCommand.OpenAndPlayMedia
        assertEquals(MediaApp.YOUTUBE_MUSIC, pq.targetApp)
        assertEquals("freddie aguilar", pq.query)

        val bareOpen = VoiceCommandRouter.parse("buksan ang youtube music")
        assertEquals(VoiceCommand.OpenApp(SupportedApp.YOUTUBE_MUSIC), bareOpen)

        val openFb = VoiceCommandRouter.parse("open facebook")
        assertEquals(VoiceCommand.OpenApp(SupportedApp.FACEBOOK), openFb)
    }

    @Test
    fun parsesControlsFlashlightScreensSosTimeAndFallbackRag() {
        assertEquals(VoiceCommand.ToggleFlashlight(true), VoiceCommandRouter.parse("buksan ang flashlight"))
        assertEquals(VoiceCommand.ToggleFlashlight(false), VoiceCommandRouter.parse("patayin ang flashlight off"))
        assertEquals(VoiceCommand.MediaControl(MediaControlAction.PAUSE), VoiceCommandRouter.parse("pause music"))
        assertEquals(VoiceCommand.MediaControl(MediaControlAction.NEXT), VoiceCommandRouter.parse("next song"))
        assertEquals(
            VoiceCommand.OpenElderEaseScreen(ElderEaseScreen.VITALS),
            VoiceCommandRouter.parse("check my blood pressure vitals")
        )
        assertEquals(
            VoiceCommand.OpenElderEaseScreen(ElderEaseScreen.MEDICATIONS),
            VoiceCommandRouter.parse("show my medication reminders")
        )
        assertEquals(VoiceCommand.TriggerEmergencySos, VoiceCommandRouter.parse("tawagan ang caregiver emergency sos"))
        assertEquals(VoiceCommand.TellTime, VoiceCommandRouter.parse("anong oras na"))

        val fallback = VoiceCommandRouter.parse("ano ang gamot sa ubo")
        assertEquals(VoiceCommand.AskAssistant("ano ang gamot sa ubo"), fallback)
    }
}
