package com.veiren.elderease.ai

import com.veiren.elderease.data.Mood
import java.util.Calendar

/**
 * On-device AI response generator for ElderEase app
 * Provides empathetic, context-aware responses without internet connectivity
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
                "That's absolutely wonderful to hear! Your positive energy is contagious. Keep up the great work taking care of yourself.",
                "I'm so happy you're feeling fantastic today! Your good mood brightens my day too. What's contributing to your great feeling?",
                "Wonderful news! When you're feeling great, it's a perfect time to enjoy your favorite activities. Keep that smile going!",
                "That's the spirit! Your positive outlook is inspiring. Remember to celebrate these good moments."
            ),
            Mood.GOOD to listOf(
                "I'm glad you're feeling good today! Remember to stay hydrated and take your medication as prescribed.",
                "It's great to hear you're doing well! Consider taking a walk or doing some light exercise to maintain this good feeling.",
                "Good days are worth cherishing! Maybe spend some time with a hobby you enjoy or connect with a loved one.",
                "That's excellent! Your positive attitude makes a difference. Keep up the good work with your health routine."
            ),
            Mood.OKAY to listOf(
                "It's perfectly normal to have days like this. Try to get some fresh air and do something that brings you joy.",
                "Every day is different, and that's okay. Consider taking a gentle walk or listening to your favorite music.",
                "Some days are just okay, and that's part of life. Remember to be kind to yourself and take things one step at a time.",
                "It's alright to feel this way sometimes. Perhaps try a relaxing activity like reading or gentle stretching."
            ),
            Mood.NOT_GOOD to listOf(
                "I'm sorry you're not feeling well today. Please remember to take your medication and get plenty of rest.",
                "I understand you're having a difficult day. Don't hesitate to reach out to a family member or caregiver if you need support.",
                "It's tough when you're not feeling your best. Try to rest, stay hydrated, and remember that tomorrow is a new day.",
                "I'm here for you during this challenging time. Please prioritize rest and consider speaking with your healthcare provider if you're concerned."
            ),
            Mood.BAD to listOf(
                "I'm really sorry you're feeling this way. Your feelings are valid, and it's important to take care of yourself right now.",
                "I can hear that you're going through a tough time. Please remember that difficult days don't last forever.",
                "I'm concerned about you and want you to know that you're not alone. Consider reaching out to someone you trust.",
                "It takes strength to share when you're feeling bad. Please be gentle with yourself and seek support if needed."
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
            "Staying hydrated is important for your health.",
            "A short walk can do wonders for your mood.",
            "Don't forget to eat nutritious meals.",
            "Getting enough sleep is crucial for your well-being.",
            "Connecting with loved ones can lift your spirits.",
            "Taking deep breaths can help you relax.",
            "Listening to music you enjoy can improve your mood."
        )
        
        private val HEALTH_REMINDERS = listOf(
            "Have you taken your medication today?",
            "Remember to drink plenty of water.",
            "A balanced diet supports your health.",
            "Regular check-ups are important.",
            "Stay active within your comfort level.",
            "Fresh air and sunlight are beneficial.",
            "Mental health is just as important as physical health."
        )
    }
    
    /**
     * Generate a personalized greeting based on time of day and user's alias
     */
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
    
    /**
     * Generate a morning greeting for the daily 5 AM reminder
     */
    fun generateMorningGreeting(alias: String? = null): String {
        return if (alias.isNullOrBlank()) {
            "Good morning! I'm glad you're alive. How are you feeling today? Don't forget to take your medication."
        } else {
            "Good morning $alias! I'm glad you're alive. How are you feeling today? Don't forget to take your medication."
        } 
    }
    
    /**
     * Generate empathetic response based on user's well-being mood
     */
    fun generateWellBeingResponse(mood: Mood): String {
        val responses = WELL_BEING_RESPONSES[mood] ?: WELL_BEING_RESPONSES[Mood.OKAY]!!
        val response = responses.random()
        
        // Add a health reminder for certain moods
        val additionalReminder = when (mood) {
            Mood.GREAT, Mood.GOOD -> "\n\n${ENCOURAGEMENTS.random()}"
            Mood.OKAY, Mood.NOT_GOOD, Mood.BAD -> "\n\n${HEALTH_REMINDERS.random()}"
        }
        
        return response + additionalReminder
    }
    
    /**
     * Generate response for medication reminders
     */
    fun generateMedicationReminder(): String {
        val reminders = listOf(
            "It's time for your medication. Taking your medicine regularly helps maintain your health.",
            "Don't forget to take your prescribed medication. Your health is important!",
            "Medication time! Remember, taking your medicine as directed supports your well-being.",
            "Time for your medication. Staying on schedule helps you feel your best.",
            "It's medication time. Your health routine is making a positive difference."
        )
        
        return reminders.random()
    }
    
    /**
     * Generate emergency response
     */
    fun generateEmergencyResponse(): String {
        return "I'm calling for help right away. Emergency services will be with you shortly. Please stay calm and safe."
    }
    
    /**
     * Generate general conversation response
     */
    fun generateConversationResponse(userInput: String): String {
        return when {
            userInput.contains("hello", ignoreCase = true) || 
            userInput.contains("hi", ignoreCase = true) -> {
                "${generateGreeting()} How can I assist you today?"
            }
            userInput.contains("thank", ignoreCase = true) -> {
                listOf(
                    "You're very welcome! I'm here to help.",
                    "It's my pleasure to assist you.",
                    "You're most welcome! Is there anything else I can do for you?",
                    "Happy to help! Take care."
                ).random()
            }
            userInput.contains("help", ignoreCase = true) -> {
                "I'm here to help! You can ask about your medication schedule, check your well-being, or I can connect you with emergency services if needed."
            }
            else -> {
                listOf(
                    "I'm here to assist you. Would you like to check your well-being or set a medication reminder?",
                    "I understand you might need help. You can share how you're feeling or ask about your medication schedule.",
                    "I'm listening. You can tell me about your day or ask for assistance with your health routine.",
                    "I'm here for you. Would you like to check in with your well-being today?"
                ).random()
            }
        }
    }
}