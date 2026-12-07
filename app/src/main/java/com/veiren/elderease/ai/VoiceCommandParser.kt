package com.veiren.elderease.ai

import java.text.Normalizer

/** What the user asked for, decided from a spoken or typed sentence. */
sealed class VoiceCommand {
    /** "Help!", "Tulong!", "Saklolo!" */
    data object Emergency : VoiceCommand()

    /** "Call my daughter", "Tawagan si anak" — calls the saved emergency/family contact. */
    data object CallFamily : VoiceCommand()

    /** "I took my medicine", "Nainom ko na" */
    data object MedicineTaken : VoiceCommand()

    /** "Open my reminders", "Paalala sa gamot" */
    data object OpenReminders : VoiceCommand()

    /** "How are you feeling" style check-in: open the mood picker. */
    data object CheckIn : VoiceCommand()

    /** Anything else goes to the AI assistant as a normal chat message. */
    data class Chat(val text: String) : VoiceCommand()
}

/**
 * Turns a sentence into a [VoiceCommand] with simple whole-word/phrase matching
 * in English and Filipino. Kept free of Android classes so it can be unit-tested.
 */
object VoiceCommandParser {

    /** Always an emergency, wherever they appear in the sentence. */
    private val EMERGENCY_STRONG = listOf(
        "emergency", "sos", "ambulance", "call 911", "call 117", "i fell", "i have fallen", "ive fallen",
        "chest pain", "cant breathe", "can not breathe", "cannot breathe",
        "saklolo", "emerhensiya", "nahulog ako", "natumba ako", "hindi ako makahinga", "masakit ang dibdib ko",
    )

    /** Only an emergency when said on their own ("Help!", "Tulong po!"), not "help me set a reminder". */
    private val EMERGENCY_SHORT = listOf("help", "help me", "help please", "tulong", "tulong po", "tulungan mo ako", "tulungan niyo ako")
    private const val SHORT_UTTERANCE_WORDS = 3
    private val DONT_CALL = listOf("dont call", "do not call", "huwag tumawag", "wag tumawag", "huwag tawagan", "wag tawagan")
    private val CALL = listOf("call", "phone", "tawagan", "tawag", "i-call", "icall")
    private val FAMILY = listOf(
        "family", "daughter", "son", "wife", "husband", "my contact", "emergency contact", "caregiver",
        "pamilya", "anak", "asawa", "apo", "kapatid", "bantay",
    )
    private val MEDICINE_TAKEN = listOf(
        "i took my medicine", "i took my medication", "i took my pills", "took my medicine", "i took it",
        "medicine taken", "nainom ko na", "ininom ko na", "uminom na ako", "nakainom na ako", "tapos na ako uminom",
    )
    private val REMINDERS = listOf(
        "reminder", "reminders", "medicine schedule", "medication schedule", "paalala", "iskedyul ng gamot", "schedule ng gamot",
    )
    private val CHECK_IN = listOf(
        "check in", "check-in", "mood", "how am i", "record my mood", "pakiramdam ko", "itala ang pakiramdam",
    )

    /** Lower-case, strip accents and punctuation, collapse spaces. */
    fun normalize(text: String): String {
        val noAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return noAccents.lowercase()
            .replace(Regex("['’`]"), "") // "don't" -> "dont", "can't" -> "cant"
            .replace(Regex("[^a-z0-9\\s-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun containsPhrase(normalized: String, phrase: String): Boolean =
        Regex("(^|\\s)${Regex.escape(phrase)}($|\\s)").containsMatchIn(normalized)

    private fun containsAny(normalized: String, phrases: List<String>) = phrases.any { containsPhrase(normalized, it) }

    fun parse(text: String): VoiceCommand {
        val n = normalize(text)
        if (n.isEmpty()) return VoiceCommand.Chat(text)
        return when {
            containsAny(n, MEDICINE_TAKEN) -> VoiceCommand.MedicineTaken
            // An emergency always wins; the SOS screen gives a few seconds to cancel.
            containsAny(n, EMERGENCY_STRONG) -> VoiceCommand.Emergency
            n.split(' ').size <= SHORT_UTTERANCE_WORDS && containsAny(n, EMERGENCY_SHORT) -> VoiceCommand.Emergency
            containsAny(n, DONT_CALL) -> VoiceCommand.Chat(text)
            containsAny(n, CALL) && containsAny(n, FAMILY) -> VoiceCommand.CallFamily
            containsAny(n, REMINDERS) -> VoiceCommand.OpenReminders
            containsAny(n, CHECK_IN) -> VoiceCommand.CheckIn
            else -> VoiceCommand.Chat(text)
        }
    }
}
