package com.veiren.elderease.voice

data class WakeWordMatch(
    val matchedPhrase: String,
    val commandAfterWakeWord: String
)

enum class MediaApp {
    YOUTUBE_MUSIC,
    YOUTUBE,
    SPOTIFY,
    DEFAULT_MUSIC
}

enum class MediaControlAction {
    PAUSE,
    RESUME,
    NEXT,
    PREVIOUS,
    STOP
}

enum class SupportedApp(
    val displayName: String,
    val packageNames: List<String>
) {
    YOUTUBE_MUSIC("YouTube Music", listOf("com.google.android.apps.youtube.music")),
    YOUTUBE("YouTube", listOf("com.google.android.youtube")),
    SPOTIFY("Spotify", listOf("com.spotify.music")),
    FACEBOOK("Facebook", listOf("com.facebook.katana", "com.facebook.lite")),
    MESSENGER("Messenger", listOf("com.facebook.orca", "com.facebook.mlite")),
    WHATSAPP("WhatsApp", listOf("com.whatsapp")),
    VIBER("Viber", listOf("com.viber.voip")),
    CAMERA("Camera", emptyList()),
    CLOCK("Clock", emptyList()),
    PHONE("Phone", emptyList()),
    MESSAGES("Messages", emptyList())
}

enum class ElderEaseScreen {
    VITALS,
    MEDICATIONS,
    CARE_NOTES,
    SETTINGS
}

sealed class VoiceCommand {
    data class OpenAndPlayMedia(
        val targetApp: MediaApp,
        val query: String?,
        val shouldAutoPlay: Boolean
    ) : VoiceCommand()

    data class MediaControl(val action: MediaControlAction) : VoiceCommand()
    data class OpenApp(val app: SupportedApp) : VoiceCommand()
    data class ToggleFlashlight(val turnOn: Boolean) : VoiceCommand()
    data class OpenElderEaseScreen(val screen: ElderEaseScreen) : VoiceCommand()
    data object TriggerEmergencySos : VoiceCommand()
    data object TellTime : VoiceCommand()
    data class AskAssistant(val query: String) : VoiceCommand()
}

/**
 * Pure-Kotlin wake word detector supporting English, Tagalog/Taglish, and Cebuano pronunciation
 * variations of "Hey Ease" / "Hello Ease" / "Hey Eas" / "ElderEase".
 */
object WakeWordDetector {

    private val GREETING_VARIANTS = listOf(
        "hey elder ease",
        "hello elder ease",
        "hi elder ease",
        "okay elder ease",
        "ok elder ease",
        "elder ease",
        "elderease",
        "elderes",
        "elderis",
        "hello ease",
        "hello eas",
        "hello ees",
        "hello is",
        "hello east",
        "hello elise",
        "hey ease",
        "hey eas",
        "hey ees",
        "hey is",
        "hey iss",
        "hey es",
        "hey east",
        "hey elise",
        "he is",
        "hi ease",
        "hi eas",
        "hi is",
        "hi east",
        "okay ease",
        "ok ease",
        "ok eas",
        "hoy ease",
        "hoy eas",
        "hoy is",
        "oy ease"
    ).sortedByDescending { it.length }

    private val STANDALONE_ACTION_VERBS = setOf(
        "open", "buksan", "buksi", "ablihi",
        "play", "mag", "magplay", "magpatugtog", "patugtog", "patugtugin",
        "stop", "pause", "next", "previous", "resume",
        "call", "tawagan", "tawagi", "tulong",
        "flashlight", "torch", "ilaw",
        "what", "ano", "anong", "unsa", "check", "show"
    )

    fun detect(rawText: String): WakeWordMatch? {
        val cleaned = normalizeKeepingWordIndices(rawText)
        if (cleaned.isBlank()) return null

        val tokens = cleaned.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null

        // Check multi-word and ElderEase phrases anywhere in the utterance (longest first)
        for (phrase in GREETING_VARIANTS) {
            val phraseTokens = phrase.split(' ')
            val startIndex = findTokenSublistIndex(tokens, phraseTokens)
            if (startIndex >= 0) {
                val remainder = tokens.drop(startIndex + phraseTokens.size).joinToString(" ").trim()
                return WakeWordMatch(
                    matchedPhrase = phrase,
                    commandAfterWakeWord = stripLeadingFiller(remainder)
                )
            }
        }

        // Check leading standalone "ease <verb>..." or "eas <verb>..." only when followed by an action verb
        if (tokens.size >= 2 && (tokens[0] == "ease" || tokens[0] == "eas")) {
            val second = tokens[1]
            if (second in STANDALONE_ACTION_VERBS) {
                val remainder = tokens.drop(1).joinToString(" ").trim()
                return WakeWordMatch(
                    matchedPhrase = tokens[0],
                    commandAfterWakeWord = stripLeadingFiller(remainder)
                )
            }
        }

        return null
    }

    private fun normalizeKeepingWordIndices(input: String): String {
        return input
            .lowercase()
            .replace(Regex("[^a-z0-9\\s-]"), " ")
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun findTokenSublistIndex(tokens: List<String>, sub: List<String>): Int {
        if (sub.isEmpty() || sub.size > tokens.size) return -1
        outer@ for (i in 0..(tokens.size - sub.size)) {
            for (j in sub.indices) {
                if (tokens[i + j] != sub[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun stripLeadingFiller(text: String): String {
        var result = text.trim()
        val fillers = listOf("po ", "please ", "uh ", "um ")
        var changed = true
        while (changed) {
            changed = false
            for (f in fillers) {
                if (result.startsWith(f)) {
                    result = result.removePrefix(f).trimStart()
                    changed = true
                }
            }
        }
        return result
    }
}

/**
 * Routes normalized English / Tagalog / Taglish / Cebuano commands into structured actions.
 */
object VoiceCommandRouter {

    private val OPEN_VERBS = setOf("open", "buksan", "buksi", "ablihi", "launch", "start")
    private val PLAY_PHRASES = listOf(
        "magpatugtog", "patugtugin", "patugtog", "mag play", "mag-play", "magplay",
        "listen to", "paminaw", "tugtog", "play", "kanta"
    )

    fun parse(rawCommand: String): VoiceCommand {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return VoiceCommand.AskAssistant("")

        val norm = trimmed
            .lowercase()
            .replace(Regex("[^a-z0-9\\s-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val padded = " $norm "

        // 1. Emergency SOS
        if (containsAnyPhrase(
                padded,
                listOf(
                    "emergency sos", "call emergency", "call caregiver",
                    "tawagan ang caregiver", "tawagi ang caregiver",
                    "tawagan ang bantay", "tawagi ang bantay",
                    "tulong sos", "trigger sos"
                )
            )
        ) {
            return VoiceCommand.TriggerEmergencySos
        }

        // 2. Flashlight
        if (containsAnyToken(norm, setOf("flashlight", "torch", "ilaw"))) {
            val turnOff = containsAnyPhrase(
                padded,
                listOf("off", "patayin", "patay", "close", "palonga", "turn off", "isara")
            )
            return VoiceCommand.ToggleFlashlight(turnOn = !turnOff)
        }

        // 3. Media Playback Controls
        if (containsAnyPhrase(
                padded,
                listOf(
                    "stop music", "stop the music", "stop playing", "tigil ang kanta",
                    "ihinto ang tugtog", "ihinto ang kanta", "patigil ng music"
                )
            )
        ) {
            return VoiceCommand.MediaControl(MediaControlAction.STOP)
        }
        if (containsAnyPhrase(padded, listOf("pause music", "pause the music", "pause song")) ||
            norm == "pause" || norm == "ihinto"
        ) {
            return VoiceCommand.MediaControl(MediaControlAction.PAUSE)
        }
        if (containsAnyPhrase(padded, listOf("resume music", "continue music", "resume playing", "continue playing"))) {
            return VoiceCommand.MediaControl(MediaControlAction.RESUME)
        }
        if (containsAnyPhrase(padded, listOf("next song", "next track", "next music", "sunod nga kanta", "susunod na kanta"))) {
            return VoiceCommand.MediaControl(MediaControlAction.NEXT)
        }
        if (containsAnyPhrase(padded, listOf("previous song", "previous track", "previous music", "nakaraang kanta"))) {
            return VoiceCommand.MediaControl(MediaControlAction.PREVIOUS)
        }

        // 4. Open & Play Media (e.g. "open mo nga ang youtube music at mag play")
        val mediaApp = detectMediaApp(padded)
        val hasExplicitPlay = containsAnyPhrase(padded, PLAY_PHRASES)
        if (hasExplicitPlay) {
            val resolvedApp = mediaApp ?: MediaApp.DEFAULT_MUSIC
            val cleanedQuery = extractMediaQuery(trimmed)
            return VoiceCommand.OpenAndPlayMedia(
                targetApp = resolvedApp,
                query = cleanedQuery,
                shouldAutoPlay = true
            )
        }

        // 5. ElderEase In-App Screens
        val hasOpenOrCheck = containsAnyToken(norm, OPEN_VERBS) ||
            containsAnyToken(norm, setOf("check", "show", "tingnan", "itan-aw", "go"))
        if (containsAnyPhrase(padded, listOf("vitals", "blood pressure", "heart rate", "watch vitals")) ||
            (hasOpenOrCheck && containsAnyToken(norm, setOf("bp", "spo2", "oxygen")))
        ) {
            return VoiceCommand.OpenElderEaseScreen(ElderEaseScreen.VITALS)
        }
        if (hasOpenOrCheck && containsAnyToken(norm, setOf("medication", "medications", "medicine", "medicines", "gamot", "tambal"))) {
            return VoiceCommand.OpenElderEaseScreen(ElderEaseScreen.MEDICATIONS)
        }
        if (containsAnyPhrase(padded, listOf("care notes", "care note"))) {
            return VoiceCommand.OpenElderEaseScreen(ElderEaseScreen.CARE_NOTES)
        }
        if (hasOpenOrCheck && containsAnyToken(norm, setOf("settings", "setting"))) {
            return VoiceCommand.OpenElderEaseScreen(ElderEaseScreen.SETTINGS)
        }

        // 6. Open External Apps (e.g. "buksan ang youtube music", "open facebook")
        if (containsAnyToken(norm, OPEN_VERBS)) {
            detectSupportedApp(padded)?.let { app ->
                return VoiceCommand.OpenApp(app)
            }
        }

        // 7. Tell Time
        if (containsAnyPhrase(
                padded,
                listOf("what time", "what s the time", "anong oras", "unsa nang orasa", "unsa oras", "oras na")
            )
        ) {
            return VoiceCommand.TellTime
        }

        // 8. Fallback to Assistant RAG/LLM
        return VoiceCommand.AskAssistant(trimmed)
    }

    private fun detectMediaApp(padded: String): MediaApp? {
        return when {
            padded.contains(" youtube music ") || padded.contains(" yt music ") -> MediaApp.YOUTUBE_MUSIC
            padded.contains(" youtube ") -> MediaApp.YOUTUBE
            padded.contains(" spotify ") -> MediaApp.SPOTIFY
            else -> null
        }
    }

    private fun detectSupportedApp(padded: String): SupportedApp? {
        return when {
            padded.contains(" youtube music ") || padded.contains(" yt music ") -> SupportedApp.YOUTUBE_MUSIC
            padded.contains(" youtube ") -> SupportedApp.YOUTUBE
            padded.contains(" spotify ") -> SupportedApp.SPOTIFY
            padded.contains(" messenger ") -> SupportedApp.MESSENGER
            padded.contains(" facebook ") || padded.contains(" fb ") -> SupportedApp.FACEBOOK
            padded.contains(" whatsapp ") -> SupportedApp.WHATSAPP
            padded.contains(" viber ") -> SupportedApp.VIBER
            padded.contains(" camera ") || padded.contains(" kamera ") -> SupportedApp.CAMERA
            padded.contains(" clock ") || padded.contains(" alarm ") -> SupportedApp.CLOCK
            padded.contains(" phone ") || padded.contains(" dialer ") -> SupportedApp.PHONE
            padded.contains(" messages ") || padded.contains(" sms ") -> SupportedApp.MESSAGES
            else -> null
        }
    }

    private fun extractMediaQuery(original: String): String? {
        val cleaned = original
            .lowercase()
            .replace(Regex("\\b(youtube music|yt music|youtube|spotify)\\b"), " ")
            .replace(Regex("\\b(open|buksan|buksi|ablihi|launch|start|mo|nga|ko|please|po|ho)\\b"), " ")
            .replace(Regex("\\b(magpatugtog|patugtugin|patugtog|tugtog|mag-play|magplay|mag|play|listen|paminaw)\\b"), " ")
            .replace(Regex("\\b(ang|sa|ng|ug|nang|yung|ung|at|and|then|tapos|para|to|on|in|the|a|some|music|song|songs|kanta)\\b"), " ")
            .replace(Regex("[^a-z0-9\\s'-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.takeIf { it.isNotBlank() }
    }

    private fun containsAnyPhrase(padded: String, phrases: List<String>): Boolean {
        return phrases.any { phrase -> padded.contains(" $phrase ") }
    }

    private fun containsAnyToken(norm: String, targets: Set<String>): Boolean {
        val tokens = norm.split(' ')
        return tokens.any { it in targets }
    }
}
