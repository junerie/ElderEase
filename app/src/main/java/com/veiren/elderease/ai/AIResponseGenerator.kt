package com.veiren.elderease.ai

import com.veiren.elderease.data.AppLanguage
import com.veiren.elderease.data.Mood
import java.util.Calendar

/**
 * Offline response generator. Used when the AI backend is not configured or cannot be reached,
 * so the assistant always has something kind and useful to say.
 */
class AIResponseGenerator(
    private val language: AppLanguage = AppLanguage.ENGLISH,
    private val random: kotlin.random.Random = kotlin.random.Random.Default,
) {

    private val fil get() = language == AppLanguage.FILIPINO

    private fun <T> List<T>.pick(): T = this[random.nextInt(size)]

    fun timeOfDayGreeting(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String = when (hour) {
        in 0..11 -> if (fil) "Magandang umaga" else "Good morning"
        12 -> if (fil) "Magandang tanghali" else "Good afternoon"
        in 13..17 -> if (fil) "Magandang hapon" else "Good afternoon"
        else -> if (fil) "Magandang gabi" else "Good evening"
    }

    fun generateGreeting(alias: String? = null, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
        val name = alias?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""
        return "${timeOfDayGreeting(hour)}$name!"
    }

    fun generateWellBeingResponse(mood: Mood): String {
        val responses = if (fil) WELL_BEING_FIL.getValue(mood) else WELL_BEING_EN.getValue(mood)
        val tips = when (mood) {
            Mood.GREAT, Mood.GOOD -> if (fil) ENCOURAGEMENTS_FIL else ENCOURAGEMENTS_EN
            else -> if (fil) HEALTH_REMINDERS_FIL else HEALTH_REMINDERS_EN
        }
        return "${responses.pick()} ${tips.pick()}"
    }

    fun generateMedicationReminder(medicationName: String): String =
        if (fil) "Oras na para inumin ang iyong $medicationName. Pindutin ang \"Nainom ko na\" kapag tapos na."
        else "It's time to take your $medicationName. Tap \"I took it\" when you're done."

    fun generateConversationResponse(userInput: String, alias: String? = null): String {
        val words = VoiceCommandParser.normalize(userInput)
        fun has(vararg keys: String) = keys.any { key ->
            if (' ' in key) words.contains(key) else words.split(' ').contains(key)
        }
        return when {
            has("hello", "hi", "hey", "kumusta", "kamusta", "musta") ->
                "${generateGreeting(alias)} " + if (fil) "Ano ang maitutulong ko sa iyo ngayon?" else "How can I help you today?"
            has("thank", "thanks", "salamat") ->
                (if (fil) listOf("Walang anuman! Nandito lang ako.", "Walang problema. Ingat ka palagi!")
                else listOf("You're very welcome! I'm here to help.", "Happy to help. Take care!")).pick()
            has("lonely", "sad", "malungkot", "nalulungkot", "nag-iisa") ->
                if (fil) "Pasensya na at ganyan ang nararamdaman mo. Gusto mo bang tawagan ko ang iyong pamilya? Puwede rin tayong mag-usap dito."
                else "I'm sorry you're feeling that way. Would you like me to call your family? We can also keep talking here."
            has("medicine", "medication", "pills", "gamot") ->
                if (fil) "Makikita mo ang iskedyul ng iyong gamot sa \"Paalala sa Gamot\" sa main screen."
                else "You can see your medicine schedule under \"Medication Reminders\" on the main screen."
            has("time", "oras") -> currentTimeSentence()
            else ->
                (if (fil) listOf(
                    "Nandito ako para sa iyo. Puwede mong sabihin kung ano ang nararamdaman mo, o itanong ang tungkol sa iyong gamot.",
                    "Nakikinig ako. Kung kailangan mo ng tulong, pindutin ang pulang SOS button.",
                ) else listOf(
                    "I'm here for you. You can tell me how you're feeling, or ask about your medicine.",
                    "I'm listening. If you ever need help quickly, press the red SOS button.",
                )).pick() + offlineNote()
        }
    }

    fun offlineNote(): String =
        if (fil) " (Offline ako ngayon, kaya simple lang muna ang mga sagot ko.)"
        else " (I'm offline right now, so my answers are simple for the moment.)"

    private fun currentTimeSentence(): String {
        val c = Calendar.getInstance()
        val time = String.format(java.util.Locale.US, "%d:%02d", (c.get(Calendar.HOUR) + 11) % 12 + 1, c.get(Calendar.MINUTE))
        val amPm = if (c.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        return if (fil) "Ang oras ngayon ay $time $amPm." else "It's $time $amPm right now."
    }

    companion object {
        private val WELL_BEING_EN = mapOf(
            Mood.GREAT to listOf("That's wonderful to hear!", "I'm so happy you're feeling great today!"),
            Mood.GOOD to listOf("I'm glad you're feeling good today!", "Good days are worth cherishing!"),
            Mood.OKAY to listOf("It's okay to have days like this.", "Every day is different, and that's alright."),
            Mood.NOT_GOOD to listOf("I'm sorry you're not feeling well today.", "I understand you're having a difficult day."),
            Mood.BAD to listOf("I'm really sorry you're feeling this way. You're not alone.", "That sounds hard. Please be gentle with yourself."),
        )
        private val WELL_BEING_FIL = mapOf(
            Mood.GREAT to listOf("Napakagandang balita niyan!", "Masaya ako at napakabuti ng pakiramdam mo ngayon!"),
            Mood.GOOD to listOf("Mabuti at maganda ang pakiramdam mo ngayon!", "Ang sarap ng ganitong araw!"),
            Mood.OKAY to listOf("Normal lang ang ganitong araw.", "Iba-iba ang bawat araw, at ayos lang iyon."),
            Mood.NOT_GOOD to listOf("Pasensya na at hindi maganda ang pakiramdam mo ngayon.", "Naiintindihan ko na mahirap ang araw mo."),
            Mood.BAD to listOf("Nalulungkot akong marinig iyan. Hindi ka nag-iisa.", "Mahirap iyan. Alagaan mo ang sarili mo."),
        )
        private val ENCOURAGEMENTS_EN = listOf(
            "Remember to drink water.", "A short walk can lift your mood.", "Maybe call someone you love today.",
        )
        private val ENCOURAGEMENTS_FIL = listOf(
            "Huwag kalimutang uminom ng tubig.", "Makakatulong ang maikling lakad.", "Baka gusto mong tawagan ang mahal mo sa buhay ngayon.",
        )
        private val HEALTH_REMINDERS_EN = listOf(
            "Have you taken your medicine today?", "Please rest and drink plenty of water.",
            "If you feel worse, talk to your doctor or press SOS to call your family.",
        )
        private val HEALTH_REMINDERS_FIL = listOf(
            "Nainom mo na ba ang gamot mo ngayon?", "Magpahinga ka at uminom ng maraming tubig.",
            "Kung lumala ang pakiramdam mo, kausapin ang doktor o pindutin ang SOS para tawagan ang pamilya.",
        )
    }
}
