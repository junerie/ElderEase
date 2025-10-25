package com.veiren.elderease.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

// DataStore extension for the context
private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

data class MedicationReminder(
    val id: Int,
    val name: String,
    val time: String,
    val hour: Int,
    val minute: Int,
    val isActive: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {
    
    companion object {
        private val EMERGENCY_CONTACT_NAME_KEY = stringPreferencesKey("emergency_contact_name")
        private val EMERGENCY_CONTACT_PHONE_KEY = stringPreferencesKey("emergency_contact_phone")
        private val MEDICATION_REMINDERS_KEY = stringPreferencesKey("medication_reminders")
        private val USER_ALIAS_KEY = stringPreferencesKey("user_alias")
        private val FIRST_TIME_SETUP_COMPLETED_KEY = booleanPreferencesKey("first_time_setup_completed")
        private val MORNING_CONVERSATION_STARTED_KEY = booleanPreferencesKey("morning_conversation_started")
    }
    
    // Save user alias
    suspend fun saveUserAlias(alias: String) {
        context.userPreferencesDataStore.edit { preferences ->
            preferences[USER_ALIAS_KEY] = alias
        }
    }
    
    // Get user alias
    fun getUserAlias(): Flow<String?> {
        return context.userPreferencesDataStore.data.map { preferences ->
            preferences[USER_ALIAS_KEY]
        }
    }
    
    // Set first time setup completed
    suspend fun setFirstTimeSetupCompleted() {
        context.userPreferencesDataStore.edit { preferences ->
            preferences[FIRST_TIME_SETUP_COMPLETED_KEY] = true
        }
    }
    
    // Check if first time setup is completed
    fun isFirstTimeSetupCompleted(): Flow<Boolean?> {
        return context.userPreferencesDataStore.data.map { preferences ->
            preferences[FIRST_TIME_SETUP_COMPLETED_KEY]
        }
    }
    
    // Set morning conversation started
    suspend fun setMorningConversationStarted() {
        context.userPreferencesDataStore.edit { preferences ->
            preferences[MORNING_CONVERSATION_STARTED_KEY] = true
        }
    }
    
    // Check if morning conversation has started
    fun isMorningConversationStarted(): Flow<Boolean?> {
        return context.userPreferencesDataStore.data.map { preferences ->
            preferences[MORNING_CONVERSATION_STARTED_KEY]
        }
    }
    
    // Reset morning conversation status (for next day)
    suspend fun resetMorningConversation() {
        context.userPreferencesDataStore.edit { preferences ->
            preferences[MORNING_CONVERSATION_STARTED_KEY] = false
        }
    }
    
    // Save emergency contact
    suspend fun saveEmergencyContact(contact: EmergencyContact) {
        context.userPreferencesDataStore.edit { preferences ->
            preferences[EMERGENCY_CONTACT_NAME_KEY] = contact.name
            preferences[EMERGENCY_CONTACT_PHONE_KEY] = contact.phoneNumber
        }
    }
    
    // Get emergency contact
    fun getEmergencyContact(): Flow<EmergencyContact?> {
        return context.userPreferencesDataStore.data.map { preferences ->
            val name = preferences[EMERGENCY_CONTACT_NAME_KEY] ?: return@map null
            val phoneNumber = preferences[EMERGENCY_CONTACT_PHONE_KEY] ?: return@map null
            EmergencyContact(name, phoneNumber)
        }
    }
    
    // Save medication reminders
    suspend fun saveMedicationReminders(reminders: List<MedicationReminder>) {
        context.userPreferencesDataStore.edit { preferences ->
            val jsonArray = JSONArray()
            reminders.forEach { reminder ->
                val jsonObject = JSONObject().apply {
                    put("id", reminder.id)
                    put("name", reminder.name)
                    put("time", reminder.time)
                    put("hour", reminder.hour)
                    put("minute", reminder.minute)
                    put("isActive", reminder.isActive)
                }
                jsonArray.put(jsonObject)
            }
            preferences[MEDICATION_REMINDERS_KEY] = jsonArray.toString()
        }
    }
    
    // Get medication reminders
    fun getMedicationReminders(): Flow<List<MedicationReminder>> {
        return context.userPreferencesDataStore.data.map { preferences ->
            try {
                val jsonString = preferences[MEDICATION_REMINDERS_KEY] ?: return@map emptyList()
                val jsonArray = JSONArray(jsonString)
                val reminders = mutableListOf<MedicationReminder>()
                
                for (i in 0 until jsonArray.length()) {
                    val jsonObject = jsonArray.getJSONObject(i)
                    val reminder = MedicationReminder(
                        id = jsonObject.getInt("id"),
                        name = jsonObject.getString("name"),
                        time = jsonObject.getString("time"),
                        hour = jsonObject.getInt("hour"),
                        minute = jsonObject.getInt("minute"),
                        isActive = jsonObject.getBoolean("isActive")
                    )
                    reminders.add(reminder)
                }
                
                reminders
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
    
    // Clear emergency contact
    suspend fun clearEmergencyContact() {
        context.userPreferencesDataStore.edit { preferences ->
            preferences.remove(EMERGENCY_CONTACT_NAME_KEY)
            preferences.remove(EMERGENCY_CONTACT_PHONE_KEY)
        }
    }
    
    // Clear medication reminders
    suspend fun clearMedicationReminders() {
        context.userPreferencesDataStore.edit { preferences ->
            preferences.remove(MEDICATION_REMINDERS_KEY)
        }
    }
}