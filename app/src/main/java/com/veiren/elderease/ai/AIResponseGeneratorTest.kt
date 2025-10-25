package com.veiren.elderease.ai

import com.veiren.elderease.data.Mood

/**
 * Simple test class to verify AIResponseGenerator functionality
 */
class AIResponseGeneratorTest {
    
    fun testAIResponses() {
        val generator = AIResponseGenerator()
        
        // Test greetings
        println("Greeting: ${generator.generateGreeting()}")
        
        // Test well-being responses
        for (mood in Mood.values()) {
            println("${mood.displayName} response: ${generator.generateWellBeingResponse(mood)}")
        }
        
        // Test medication reminder
        println("Medication reminder: ${generator.generateMedicationReminder()}")
        
        // Test emergency response
        println("Emergency response: ${generator.generateEmergencyResponse()}")
        
        // Test conversation responses
        val testInputs = listOf("hello", "thank you", "help me", "what is this")
        for (input in testInputs) {
            println("Input '$input': ${generator.generateConversationResponse(input)}")
        }
    }
}