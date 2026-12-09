package com.veiren.elderease.ai

import com.veiren.elderease.data.Mood
import java.util.Calendar

/**
 * On-device deterministic helper for scheduled greetings, mood check-ins, and medication alerts.
 */
class AIResponseGenerator {

    companion object {
        private val GREETINGS = listOf(
            "Hello there!",
            "Good to see you!",
            "Hi friend!",
            "Nice to talk with you!"
        )

        private val WELL_BEING_RESPONSES = mapOf(
            Mood.GREAT to listOf(
                "That's wonderful to hear! Your positive energy is inspiring. Keep up the great work taking care of yourself.",
                "I'm so happy you're feeling fantastic today! Enjoy your favorite activities and keep smiling.",
                "Wonderful news! Remember to stay hydrated and celebrate these good moments."
            ),
            Mood.GOOD to listOf(
                "I'm glad you're feeling good today! Remember to drink water and take your medication on schedule.",
                "It's great to hear you're doing well! A gentle walk or chatting with family can keep your spirits bright.",
                "Good days are worth cherishing! Keep up your healthy routine."
            ),
            Mood.OKAY to listOf(
                "It's perfectly normal to have quiet, okay days. Try getting a bit of fresh air or listening to calming music.",
                "Every day is different, and that's okay. Take things one gentle step at a time.",
                "Be kind to yourself today. A glass of water and a short rest can help you feel refreshed."
            ),
            Mood.NOT_GOOD to listOf(
                "I'm sorry you're not feeling well today. Please rest, drink water, and check your medication schedule.",
                "I hear you're having a difficult day. Don't hesitate to reach out to your caregiver, family member, or doctor for support.",
                "Please take it easy today. If you feel dizzy or unwell, sit or lie down safely and reach out to someone you trust."
            ),
            Mood.BAD to listOf(
                "I'm really sorry you're feeling this way. You are not alone—please reach out to a loved one, caregiver, or healthcare provider.",
                "It sounds like a tough day. Please prioritize rest, and tap Emergency SOS anytime if you need urgent help.",
                "Thank you for sharing how you feel. Please be gentle with yourself and contact your doctor or emergency contact if symptoms worsen."
            )
        )

        private val TIME_BASED_GREETINGS = mapOf(
            5 to "Good early morning!",
            12 to "Good morning!",
            17 to "Good afternoon!",
            21 to "Good evening!",
            24 to "Good night!"
        )

        private val ENCOURAGEMENTS = listOf(
            "Remember to take your medication regularly.",
            "Staying hydrated with 6 to 8 glasses of water supports your health.",
            "A short, gentle walk can boost your energy and mood.",
            "Connecting with loved ones can brighten your day."
        )

        private val HEALTH_REMINDERS = listOf(
            "Have you taken your scheduled medication today?",
            "Remember to drink a glass of water and rest comfortably.",
            "If you feel chest pain, shortness of breath, or severe dizziness, use Emergency SOS right away."
        )
    }

    fun generateGreeting(alias: String? = null): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val timeGreeting = TIME_BASED_GREETINGS.entries
            .filter { it.key > hour }
            .minByOrNull { it.key }?.value ?: "Hello there!"

        val personalGreeting = if (alias.isNullOrBlank()) {
            GREETINGS.random()
        } else {
            listOf(
                "Hello, $alias!",
                "Good to see you, $alias!",
                "Hi there, $alias!",
                "Nice to talk with you, $alias!"
            ).random()
        }

        return "$timeGreeting $personalGreeting"
    }

    fun generateMorningGreeting(alias: String? = null): String {
        val namePart = if (alias.isNullOrBlank()) "" else ", $alias"
        return "Good morning$namePart! Wishing you a peaceful and healthy day ahead. How are you feeling today? Please remember to check your medication schedule."
    }

    fun generateWellBeingResponse(mood: Mood): String {
        val responses = WELL_BEING_RESPONSES[mood] ?: WELL_BEING_RESPONSES[Mood.OKAY]!!
        val response = responses.random()
        val additionalReminder = when (mood) {
            Mood.GREAT, Mood.GOOD -> "\n\n${ENCOURAGEMENTS.random()}"
            Mood.OKAY, Mood.NOT_GOOD, Mood.BAD -> "\n\n${HEALTH_REMINDERS.random()}"
        }
        return response + additionalReminder
    }

    fun generateMedicationReminder(medicationName: String? = null): String {
        return if (!medicationName.isNullOrBlank()) {
            "It's time to take your $medicationName. Please take it with water as directed by your doctor."
        } else {
            listOf(
                "It's time for your medication. Taking your medicine regularly helps maintain your health.",
                "Don't forget to take your prescribed medication. Your health is important!",
                "Medication time! Staying on schedule helps you feel your best."
            ).random()
        }
    }

    fun generateEmergencyResponse(): String {
        return "I'm ready to help you contact your emergency contact right away. Please stay calm and safe."
    }
}
