package com.veiren.elderease.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Date

// DataStore extension for the context
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "well_being_responses")

class WellBeingRepository(private val context: Context) {
    
    companion object {
        private val RESPONSES_KEY = stringPreferencesKey("well_being_responses")
    }
    
    // Save a well-being response
    suspend fun saveResponse(response: WellBeingResponse) {
        try {
            context.dataStore.edit { preferences ->
                // In a real app, you would serialize the response to JSON and save it
                // For simplicity, we'll just save the most recent response
                preferences[longPreferencesKey("last_response_date")] = response.date.time
                preferences[stringPreferencesKey("last_response_mood")] = response.mood.name
                preferences[stringPreferencesKey("last_response_notes")] = response.notes
            }
        } catch (e: Exception) {
            // Handle exception properly
            e.printStackTrace()
        }
    }
    
    // Get the most recent well-being response
    fun getLatestResponse(): Flow<WellBeingResponse?> {
        return context.dataStore.data.map { preferences ->
            try {
                val date = preferences[longPreferencesKey("last_response_date")] ?: return@map null
                val moodName = preferences[stringPreferencesKey("last_response_mood")] ?: return@map null
                val notes = preferences[stringPreferencesKey("last_response_notes")] ?: ""
                
                val mood = try {
                    Mood.valueOf(moodName)
                } catch (e: IllegalArgumentException) {
                    Mood.OKAY
                }
                
                WellBeingResponse(
                    date = Date(date),
                    mood = mood,
                    notes = notes
                )
            } catch (e: Exception) {
                // Handle exception properly
                e.printStackTrace()
                null
            }
        }
    }
}