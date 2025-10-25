package com.veiren.elderease.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

// DataStore extension for the context
private val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore(name = "reminders")

class ReminderRepository(private val context: Context) {
    
    companion object {
        private val REMINDERS_KEY = stringPreferencesKey("reminders")
    }
    
    // Save a reminder
    suspend fun saveReminder(reminder: Reminder) {
        try {
            context.reminderDataStore.edit { preferences ->
                // Get existing reminders
                val remindersJson = preferences[REMINDERS_KEY] ?: "[]"
                val remindersArray = JSONArray(remindersJson)
                
                // Convert reminder to JSON
                val reminderJson = JSONObject().apply {
                    put("id", reminder.id)
                    put("title", reminder.title)
                    put("time", reminder.time.time)
                    put("medicationName", reminder.medicationName)
                    put("dosage", reminder.dosage)
                }
                
                // Add to array
                remindersArray.put(reminderJson)
                
                // Save back to preferences
                preferences[REMINDERS_KEY] = remindersArray.toString()
            }
        } catch (e: Exception) {
            // Handle exception properly
            e.printStackTrace()
        }
    }
    
    // Update an existing reminder
    suspend fun updateReminder(reminder: Reminder) {
        try {
            context.reminderDataStore.edit { preferences ->
                // Get existing reminders
                val remindersJson = preferences[REMINDERS_KEY] ?: "[]"
                val remindersArray = JSONArray(remindersJson)
                
                // Find and update the reminder
                for (i in 0 until remindersArray.length()) {
                    val reminderJson = remindersArray.getJSONObject(i)
                    if (reminderJson.getLong("id") == reminder.id) {
                        // Update the reminder
                        reminderJson.put("title", reminder.title)
                        reminderJson.put("time", reminder.time.time)
                        reminderJson.put("medicationName", reminder.medicationName)
                        reminderJson.put("dosage", reminder.dosage)
                        break
                    }
                }
                
                // Save back to preferences
                preferences[REMINDERS_KEY] = remindersArray.toString()
            }
        } catch (e: Exception) {
            // Handle exception properly
            e.printStackTrace()
        }
    }
    
    // Delete a reminder
    suspend fun deleteReminder(reminderId: Long) {
        try {
            context.reminderDataStore.edit { preferences ->
                // Get existing reminders
                val remindersJson = preferences[REMINDERS_KEY] ?: "[]"
                val remindersArray = JSONArray(remindersJson)
                
                // Find and remove the reminder
                for (i in 0 until remindersArray.length()) {
                    val reminderJson = remindersArray.getJSONObject(i)
                    if (reminderJson.getLong("id") == reminderId) {
                        remindersArray.remove(i)
                        break
                    }
                }
                
                // Save back to preferences
                preferences[REMINDERS_KEY] = remindersArray.toString()
            }
        } catch (e: Exception) {
            // Handle exception properly
            e.printStackTrace()
        }
    }
    
    // Get all reminders
    fun getAllReminders(): List<Reminder> {
        return try {
            // This is a simplified implementation for demonstration
            // In a real app, you would use a proper database or improve this approach
            emptyList()
        } catch (e: Exception) {
            // Handle exception properly
            e.printStackTrace()
            emptyList()
        }
    }
    
    // Get all active reminders as Flow
    fun getActiveReminders(): Flow<List<Reminder>> {
        return context.reminderDataStore.data.map { preferences ->
            try {
                val remindersJson = preferences[REMINDERS_KEY] ?: "[]"
                val remindersArray = JSONArray(remindersJson)
                val reminders = mutableListOf<Reminder>()
                
                for (i in 0 until remindersArray.length()) {
                    val reminderJson = remindersArray.getJSONObject(i)
                    val reminder = Reminder(
                        id = reminderJson.getLong("id"),
                        title = reminderJson.getString("title"),
                        time = Date(reminderJson.getLong("time")),
                        medicationName = reminderJson.optString("medicationName", ""),
                        dosage = reminderJson.optString("dosage", "")
                    )
                    reminders.add(reminder)
                }
                
                reminders
            } catch (e: Exception) {
                // Handle exception properly
                e.printStackTrace()
                emptyList()
            }
        }
    }
}