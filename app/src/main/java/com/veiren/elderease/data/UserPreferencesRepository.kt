package com.veiren.elderease.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

data class UserSettingsSnapshot(
    val userAlias: String? = null,
    val emergencyContact: EmergencyContact? = null,
    val isVoiceFeedbackEnabled: Boolean = true,
    val isNotificationsEnabled: Boolean = true,
    val isLargeTextEnabled: Boolean = false,
    val isAutomatedVoiceAssistantEnabled: Boolean = true,
    val voiceSpeed: Float = 0.9f,
    val voicePitch: Float = 1.0f,
    val voiceLanguageTag: String = "auto", // auto, en-US, fil-PH, ceb-PH
    val localModelPath: String? = null,
    val useGpuBackend: Boolean = false,
    val bundledKnowledgeVersion: Int = 0
)

class UserPreferencesRepository(private val context: Context) {

    companion object {
        private val EMERGENCY_CONTACT_NAME_KEY = stringPreferencesKey("emergency_contact_name")
        private val EMERGENCY_CONTACT_PHONE_KEY = stringPreferencesKey("emergency_contact_phone")
        private val USER_ALIAS_KEY = stringPreferencesKey("user_alias")
        private val FIRST_TIME_SETUP_COMPLETED_KEY = booleanPreferencesKey("first_time_setup_completed")
        private val MORNING_CONVERSATION_STARTED_KEY = booleanPreferencesKey("morning_conversation_started")

        private val VOICE_FEEDBACK_ENABLED_KEY = booleanPreferencesKey("voice_feedback_enabled")
        private val NOTIFICATIONS_ENABLED_KEY = booleanPreferencesKey("notifications_enabled")
        private val LARGE_TEXT_ENABLED_KEY = booleanPreferencesKey("large_text_enabled")
        private val AUTOMATED_VOICE_ASSISTANT_KEY = booleanPreferencesKey("automated_voice_assistant_enabled")
        private val VOICE_SPEED_KEY = floatPreferencesKey("voice_speed")
        private val VOICE_PITCH_KEY = floatPreferencesKey("voice_pitch")
        private val VOICE_LANGUAGE_TAG_KEY = stringPreferencesKey("voice_language_tag")

        private val LOCAL_MODEL_PATH_KEY = stringPreferencesKey("local_model_path")
        private val USE_GPU_BACKEND_KEY = booleanPreferencesKey("use_gpu_backend")
        private val BUNDLED_KNOWLEDGE_VERSION_KEY = intPreferencesKey("bundled_knowledge_version")
    }

    fun observeSettings(): Flow<UserSettingsSnapshot> {
        return context.userPreferencesDataStore.data.map { prefs ->
            val contactName = prefs[EMERGENCY_CONTACT_NAME_KEY]
            val contactPhone = prefs[EMERGENCY_CONTACT_PHONE_KEY]
            val contact = if (!contactName.isNullOrBlank() && !contactPhone.isNullOrBlank()) {
                EmergencyContact(contactName, contactPhone)
            } else null

            UserSettingsSnapshot(
                userAlias = prefs[USER_ALIAS_KEY],
                emergencyContact = contact,
                isVoiceFeedbackEnabled = prefs[VOICE_FEEDBACK_ENABLED_KEY] ?: true,
                isNotificationsEnabled = prefs[NOTIFICATIONS_ENABLED_KEY] ?: true,
                isLargeTextEnabled = prefs[LARGE_TEXT_ENABLED_KEY] ?: false,
                isAutomatedVoiceAssistantEnabled = prefs[AUTOMATED_VOICE_ASSISTANT_KEY] ?: true,
                voiceSpeed = prefs[VOICE_SPEED_KEY] ?: 0.9f,
                voicePitch = prefs[VOICE_PITCH_KEY] ?: 1.0f,
                voiceLanguageTag = prefs[VOICE_LANGUAGE_TAG_KEY] ?: "auto",
                localModelPath = prefs[LOCAL_MODEL_PATH_KEY],
                useGpuBackend = prefs[USE_GPU_BACKEND_KEY] ?: false,
                bundledKnowledgeVersion = prefs[BUNDLED_KNOWLEDGE_VERSION_KEY] ?: 0
            )
        }
    }

    suspend fun getSettingsSnapshot(): UserSettingsSnapshot {
        return observeSettings().firstOrNull() ?: UserSettingsSnapshot()
    }

    suspend fun saveUserAlias(alias: String) {
        context.userPreferencesDataStore.edit { it[USER_ALIAS_KEY] = alias.trim() }
    }

    fun getUserAlias(): Flow<String?> =
        context.userPreferencesDataStore.data.map { it[USER_ALIAS_KEY] }

    suspend fun getUserAliasOnce(): String? = getUserAlias().firstOrNull()

    suspend fun setFirstTimeSetupCompleted() {
        context.userPreferencesDataStore.edit { it[FIRST_TIME_SETUP_COMPLETED_KEY] = true }
    }

    fun isFirstTimeSetupCompleted(): Flow<Boolean?> =
        context.userPreferencesDataStore.data.map { it[FIRST_TIME_SETUP_COMPLETED_KEY] }

    suspend fun isFirstTimeSetupCompletedOnce(): Boolean =
        isFirstTimeSetupCompleted().firstOrNull() ?: false

    suspend fun setMorningConversationStarted() {
        context.userPreferencesDataStore.edit { it[MORNING_CONVERSATION_STARTED_KEY] = true }
    }

    fun isMorningConversationStarted(): Flow<Boolean?> =
        context.userPreferencesDataStore.data.map { it[MORNING_CONVERSATION_STARTED_KEY] }

    suspend fun resetMorningConversation() {
        context.userPreferencesDataStore.edit { it[MORNING_CONVERSATION_STARTED_KEY] = false }
    }

    suspend fun saveEmergencyContact(contact: EmergencyContact) {
        context.userPreferencesDataStore.edit { preferences ->
            preferences[EMERGENCY_CONTACT_NAME_KEY] = contact.name.trim()
            preferences[EMERGENCY_CONTACT_PHONE_KEY] = contact.phoneNumber.trim()
        }
    }

    fun getEmergencyContact(): Flow<EmergencyContact?> {
        return context.userPreferencesDataStore.data.map { preferences ->
            val name = preferences[EMERGENCY_CONTACT_NAME_KEY] ?: return@map null
            val phoneNumber = preferences[EMERGENCY_CONTACT_PHONE_KEY] ?: return@map null
            EmergencyContact(name, phoneNumber)
        }
    }

    suspend fun getEmergencyContactOnce(): EmergencyContact? = getEmergencyContact().firstOrNull()

    suspend fun setVoiceFeedbackEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[VOICE_FEEDBACK_ENABLED_KEY] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[NOTIFICATIONS_ENABLED_KEY] = enabled }
    }

    suspend fun setLargeTextEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[LARGE_TEXT_ENABLED_KEY] = enabled }
    }

    suspend fun setAutomatedVoiceAssistantEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[AUTOMATED_VOICE_ASSISTANT_KEY] = enabled }
    }

    suspend fun setVoiceSpeed(speed: Float) {
        context.userPreferencesDataStore.edit { it[VOICE_SPEED_KEY] = speed.coerceIn(0.5f, 1.8f) }
    }

    suspend fun setVoicePitch(pitch: Float) {
        context.userPreferencesDataStore.edit { it[VOICE_PITCH_KEY] = pitch.coerceIn(0.5f, 1.5f) }
    }

    suspend fun setVoiceLanguageTag(tag: String) {
        context.userPreferencesDataStore.edit { it[VOICE_LANGUAGE_TAG_KEY] = tag }
    }

    suspend fun setLocalModelPath(path: String?) {
        context.userPreferencesDataStore.edit { prefs ->
            if (path.isNullOrBlank()) {
                prefs.remove(LOCAL_MODEL_PATH_KEY)
            } else {
                prefs[LOCAL_MODEL_PATH_KEY] = path
            }
        }
    }

    suspend fun setUseGpuBackend(useGpu: Boolean) {
        context.userPreferencesDataStore.edit { it[USE_GPU_BACKEND_KEY] = useGpu }
    }

    suspend fun setBundledKnowledgeVersion(version: Int) {
        context.userPreferencesDataStore.edit { it[BUNDLED_KNOWLEDGE_VERSION_KEY] = version }
    }

    suspend fun clearEmergencyContact() {
        context.userPreferencesDataStore.edit { preferences ->
            preferences.remove(EMERGENCY_CONTACT_NAME_KEY)
            preferences.remove(EMERGENCY_CONTACT_PHONE_KEY)
        }
    }
}
