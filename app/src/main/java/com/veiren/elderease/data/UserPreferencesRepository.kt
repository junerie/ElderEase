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
    val secondaryContact: EmergencyContact? = null,
    val isVoiceFeedbackEnabled: Boolean = true,
    val isNotificationsEnabled: Boolean = true,
    val isLargeTextEnabled: Boolean = false,
    val isAutomatedVoiceAssistantEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val voiceSpeed: Float = 0.9f,
    val voicePitch: Float = 1.0f,
    val voiceLanguageTag: String = "auto",
    val localModelPath: String? = null,
    val useGpuBackend: Boolean = false,
    val autoLoadModelOnStartup: Boolean = false,
    val bundledKnowledgeVersion: Int = 0,
    val autoSmsCaregiverEnabled: Boolean = true,
    val watchMonitoringEnabled: Boolean = false,
    val fallDetectionEnabled: Boolean = false,
    val nightlyCaregiverDigestEnabled: Boolean = false,
    val lowSystolicThreshold: Int = 90,
    val lowDiastolicThreshold: Int = 60,
    val highSystolicThreshold: Int = 180,
    val highDiastolicThreshold: Int = 120,
    val lowHeartRateThreshold: Int = 45,
    val highHeartRateThreshold: Int = 120,
    val lowSpo2Threshold: Int = 92,
    val sosCountdownSeconds: Int = 30
)

class UserPreferencesRepository(private val context: Context) {

    companion object {
        private val EMERGENCY_CONTACT_NAME_KEY = stringPreferencesKey("emergency_contact_name")
        private val EMERGENCY_CONTACT_PHONE_KEY = stringPreferencesKey("emergency_contact_phone")
        private val SECONDARY_CONTACT_NAME_KEY = stringPreferencesKey("secondary_contact_name")
        private val SECONDARY_CONTACT_PHONE_KEY = stringPreferencesKey("secondary_contact_phone")
        private val USER_ALIAS_KEY = stringPreferencesKey("user_alias")
        private val FIRST_TIME_SETUP_COMPLETED_KEY = booleanPreferencesKey("first_time_setup_completed")
        private val MORNING_CONVERSATION_STARTED_KEY = booleanPreferencesKey("morning_conversation_started")

        private val VOICE_FEEDBACK_ENABLED_KEY = booleanPreferencesKey("voice_feedback_enabled")
        private val NOTIFICATIONS_ENABLED_KEY = booleanPreferencesKey("notifications_enabled")
        private val LARGE_TEXT_ENABLED_KEY = booleanPreferencesKey("large_text_enabled")
        private val AUTOMATED_VOICE_ASSISTANT_KEY = booleanPreferencesKey("automated_voice_assistant_enabled")
        private val WAKE_WORD_ENABLED_KEY = booleanPreferencesKey("wake_word_enabled")
        private val VOICE_SPEED_KEY = floatPreferencesKey("voice_speed")
        private val VOICE_PITCH_KEY = floatPreferencesKey("voice_pitch")
        private val VOICE_LANGUAGE_TAG_KEY = stringPreferencesKey("voice_language_tag")

        private val LOCAL_MODEL_PATH_KEY = stringPreferencesKey("local_model_path")
        private val USE_GPU_BACKEND_KEY = booleanPreferencesKey("use_gpu_backend")
        private val AUTO_LOAD_MODEL_ON_STARTUP_KEY = booleanPreferencesKey("auto_load_model_on_startup")
        private val BUNDLED_KNOWLEDGE_VERSION_KEY = intPreferencesKey("bundled_knowledge_version")

        private val AUTO_SMS_CAREGIVER_KEY = booleanPreferencesKey("auto_sms_caregiver_enabled")
        private val WATCH_MONITORING_ENABLED_KEY = booleanPreferencesKey("watch_monitoring_enabled")
        private val FALL_DETECTION_ENABLED_KEY = booleanPreferencesKey("fall_detection_enabled")
        private val NIGHTLY_DIGEST_ENABLED_KEY = booleanPreferencesKey("nightly_caregiver_digest_enabled")
        private val LOW_SYSTOLIC_KEY = intPreferencesKey("low_systolic_threshold")
        private val LOW_DIASTOLIC_KEY = intPreferencesKey("low_diastolic_threshold")
        private val HIGH_SYSTOLIC_KEY = intPreferencesKey("high_systolic_threshold")
        private val HIGH_DIASTOLIC_KEY = intPreferencesKey("high_diastolic_threshold")
        private val LOW_HR_KEY = intPreferencesKey("low_hr_threshold")
        private val HIGH_HR_KEY = intPreferencesKey("high_hr_threshold")
        private val LOW_SPO2_KEY = intPreferencesKey("low_spo2_threshold")
        private val SOS_COUNTDOWN_SECONDS_KEY = intPreferencesKey("sos_countdown_seconds")
    }

    fun observeSettings(): Flow<UserSettingsSnapshot> {
        return context.userPreferencesDataStore.data.map { prefs ->
            val contactName = prefs[EMERGENCY_CONTACT_NAME_KEY]
            val contactPhone = prefs[EMERGENCY_CONTACT_PHONE_KEY]
            val contact = if (!contactName.isNullOrBlank() && !contactPhone.isNullOrBlank()) {
                EmergencyContact(contactName, contactPhone)
            } else null

            val secName = prefs[SECONDARY_CONTACT_NAME_KEY]
            val secPhone = prefs[SECONDARY_CONTACT_PHONE_KEY]
            val secondary = if (!secName.isNullOrBlank() && !secPhone.isNullOrBlank()) {
                EmergencyContact(secName, secPhone)
            } else null

            UserSettingsSnapshot(
                userAlias = prefs[USER_ALIAS_KEY],
                emergencyContact = contact,
                secondaryContact = secondary,
                isVoiceFeedbackEnabled = prefs[VOICE_FEEDBACK_ENABLED_KEY] ?: true,
                isNotificationsEnabled = prefs[NOTIFICATIONS_ENABLED_KEY] ?: true,
                isLargeTextEnabled = prefs[LARGE_TEXT_ENABLED_KEY] ?: false,
                isAutomatedVoiceAssistantEnabled = prefs[AUTOMATED_VOICE_ASSISTANT_KEY] ?: true,
                wakeWordEnabled = prefs[WAKE_WORD_ENABLED_KEY] ?: false,
                voiceSpeed = prefs[VOICE_SPEED_KEY] ?: 0.9f,
                voicePitch = prefs[VOICE_PITCH_KEY] ?: 1.0f,
                voiceLanguageTag = prefs[VOICE_LANGUAGE_TAG_KEY] ?: "auto",
                localModelPath = prefs[LOCAL_MODEL_PATH_KEY],
                useGpuBackend = prefs[USE_GPU_BACKEND_KEY] ?: false,
                autoLoadModelOnStartup = prefs[AUTO_LOAD_MODEL_ON_STARTUP_KEY] ?: false,
                bundledKnowledgeVersion = prefs[BUNDLED_KNOWLEDGE_VERSION_KEY] ?: 0,
                autoSmsCaregiverEnabled = prefs[AUTO_SMS_CAREGIVER_KEY] ?: true,
                watchMonitoringEnabled = prefs[WATCH_MONITORING_ENABLED_KEY] ?: false,
                fallDetectionEnabled = prefs[FALL_DETECTION_ENABLED_KEY] ?: false,
                nightlyCaregiverDigestEnabled = prefs[NIGHTLY_DIGEST_ENABLED_KEY] ?: false,
                lowSystolicThreshold = prefs[LOW_SYSTOLIC_KEY] ?: 90,
                lowDiastolicThreshold = prefs[LOW_DIASTOLIC_KEY] ?: 60,
                highSystolicThreshold = prefs[HIGH_SYSTOLIC_KEY] ?: 180,
                highDiastolicThreshold = prefs[HIGH_DIASTOLIC_KEY] ?: 120,
                lowHeartRateThreshold = prefs[LOW_HR_KEY] ?: 45,
                highHeartRateThreshold = prefs[HIGH_HR_KEY] ?: 120,
                lowSpo2Threshold = prefs[LOW_SPO2_KEY] ?: 92,
                sosCountdownSeconds = prefs[SOS_COUNTDOWN_SECONDS_KEY] ?: 30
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

    suspend fun saveSecondaryContact(contact: EmergencyContact) {
        context.userPreferencesDataStore.edit { preferences ->
            preferences[SECONDARY_CONTACT_NAME_KEY] = contact.name.trim()
            preferences[SECONDARY_CONTACT_PHONE_KEY] = contact.phoneNumber.trim()
        }
    }

    suspend fun clearSecondaryContact() {
        context.userPreferencesDataStore.edit { preferences ->
            preferences.remove(SECONDARY_CONTACT_NAME_KEY)
            preferences.remove(SECONDARY_CONTACT_PHONE_KEY)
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

    suspend fun setAutoLoadModelOnStartup(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[AUTO_LOAD_MODEL_ON_STARTUP_KEY] = enabled }
    }

    suspend fun setBundledKnowledgeVersion(version: Int) {
        context.userPreferencesDataStore.edit { it[BUNDLED_KNOWLEDGE_VERSION_KEY] = version }
    }

    suspend fun setAutoSmsCaregiverEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[AUTO_SMS_CAREGIVER_KEY] = enabled }
    }

    suspend fun setWatchMonitoringEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[WATCH_MONITORING_ENABLED_KEY] = enabled }
    }

    suspend fun setFallDetectionEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[FALL_DETECTION_ENABLED_KEY] = enabled }
    }

    suspend fun setNightlyCaregiverDigestEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[NIGHTLY_DIGEST_ENABLED_KEY] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[WAKE_WORD_ENABLED_KEY] = enabled }
    }

    suspend fun saveSafetyThresholds(
        lowSystolic: Int,
        lowDiastolic: Int,
        highSystolic: Int,
        highDiastolic: Int,
        lowHeartRate: Int,
        highHeartRate: Int,
        lowSpo2: Int,
        countdownSeconds: Int
    ) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[LOW_SYSTOLIC_KEY] = lowSystolic.coerceIn(60, 120)
            prefs[LOW_DIASTOLIC_KEY] = lowDiastolic.coerceIn(40, 85)
            prefs[HIGH_SYSTOLIC_KEY] = highSystolic.coerceIn(140, 240)
            prefs[HIGH_DIASTOLIC_KEY] = highDiastolic.coerceIn(90, 150)
            prefs[LOW_HR_KEY] = lowHeartRate.coerceIn(30, 65)
            prefs[HIGH_HR_KEY] = highHeartRate.coerceIn(90, 180)
            prefs[LOW_SPO2_KEY] = lowSpo2.coerceIn(80, 96)
            prefs[SOS_COUNTDOWN_SECONDS_KEY] = countdownSeconds.coerceIn(15, 60)
        }
    }

    suspend fun clearEmergencyContact() {
        context.userPreferencesDataStore.edit { preferences ->
            preferences.remove(EMERGENCY_CONTACT_NAME_KEY)
            preferences.remove(EMERGENCY_CONTACT_PHONE_KEY)
        }
    }
}
