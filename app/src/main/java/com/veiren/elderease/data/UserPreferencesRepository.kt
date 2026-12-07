package com.veiren.elderease.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

data class MedicationReminder(
    val id: Int,
    val name: String,
    val time: String,
    val hour: Int,
    val minute: Int,
    val isActive: Boolean = true
)

/** App-wide settings shown on the Settings screen. */
data class AppSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val largeText: Boolean = false,
    val highContrast: Boolean = false,
    val voiceFeedback: Boolean = true,
    val dailyCheckIns: Boolean = true,
    val notifyFamilyOnMissedDose: Boolean = true,
    val shareLocationInSos: Boolean = true,
)

class UserPreferencesRepository(private val context: Context) {

    companion object {
        private val EMERGENCY_CONTACT_NAME_KEY = stringPreferencesKey("emergency_contact_name")
        private val EMERGENCY_CONTACT_PHONE_KEY = stringPreferencesKey("emergency_contact_phone")
        private val MEDICATION_REMINDERS_KEY = stringPreferencesKey("medication_reminders")
        private val USER_ALIAS_KEY = stringPreferencesKey("user_alias")
        private val FIRST_TIME_SETUP_COMPLETED_KEY = booleanPreferencesKey("first_time_setup_completed")

        private val LANGUAGE_KEY = stringPreferencesKey("language")
        private val LARGE_TEXT_KEY = booleanPreferencesKey("large_text")
        private val HIGH_CONTRAST_KEY = booleanPreferencesKey("high_contrast")
        private val VOICE_FEEDBACK_KEY = booleanPreferencesKey("voice_feedback")
        private val DAILY_CHECK_INS_KEY = booleanPreferencesKey("daily_check_ins")
        private val NOTIFY_FAMILY_KEY = booleanPreferencesKey("notify_family_on_missed_dose")
        private val SHARE_LOCATION_KEY = booleanPreferencesKey("share_location_in_sos")

        /** Entries look like "2026-12-07#12345" (date + reminder id). */
        private val DOSES_TAKEN_KEY = stringSetPreferencesKey("doses_taken")
        private const val DOSE_LOG_DAYS_KEPT = 31

        fun todayKey(date: Date = Date()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
    }

    private val data get() = context.userPreferencesDataStore.data

    // ---- Alias & first-time setup ----

    suspend fun saveUserAlias(alias: String) {
        context.userPreferencesDataStore.edit { it[USER_ALIAS_KEY] = alias.trim() }
    }

    fun getUserAlias(): Flow<String?> = data.map { it[USER_ALIAS_KEY] }

    suspend fun setFirstTimeSetupCompleted() {
        context.userPreferencesDataStore.edit { it[FIRST_TIME_SETUP_COMPLETED_KEY] = true }
    }

    fun isFirstTimeSetupCompleted(): Flow<Boolean> = data.map { it[FIRST_TIME_SETUP_COMPLETED_KEY] == true }

    // ---- Settings ----

    fun getSettings(): Flow<AppSettings> = data.map { p ->
        AppSettings(
            language = AppLanguage.fromCode(p[LANGUAGE_KEY]),
            largeText = p[LARGE_TEXT_KEY] ?: false,
            highContrast = p[HIGH_CONTRAST_KEY] ?: false,
            voiceFeedback = p[VOICE_FEEDBACK_KEY] ?: true,
            dailyCheckIns = p[DAILY_CHECK_INS_KEY] ?: true,
            notifyFamilyOnMissedDose = p[NOTIFY_FAMILY_KEY] ?: true,
            shareLocationInSos = p[SHARE_LOCATION_KEY] ?: true,
        )
    }

    suspend fun currentSettings(): AppSettings = getSettings().first()

    suspend fun setLanguage(language: AppLanguage) =
        context.userPreferencesDataStore.edit { it[LANGUAGE_KEY] = language.code }

    suspend fun setLargeText(enabled: Boolean) =
        context.userPreferencesDataStore.edit { it[LARGE_TEXT_KEY] = enabled }

    suspend fun setHighContrast(enabled: Boolean) =
        context.userPreferencesDataStore.edit { it[HIGH_CONTRAST_KEY] = enabled }

    suspend fun setVoiceFeedback(enabled: Boolean) =
        context.userPreferencesDataStore.edit { it[VOICE_FEEDBACK_KEY] = enabled }

    suspend fun setDailyCheckIns(enabled: Boolean) =
        context.userPreferencesDataStore.edit { it[DAILY_CHECK_INS_KEY] = enabled }

    suspend fun setNotifyFamilyOnMissedDose(enabled: Boolean) =
        context.userPreferencesDataStore.edit { it[NOTIFY_FAMILY_KEY] = enabled }

    suspend fun setShareLocationInSos(enabled: Boolean) =
        context.userPreferencesDataStore.edit { it[SHARE_LOCATION_KEY] = enabled }

    // ---- Emergency contact ----

    suspend fun saveEmergencyContact(contact: EmergencyContact) {
        context.userPreferencesDataStore.edit {
            it[EMERGENCY_CONTACT_NAME_KEY] = contact.name.trim()
            it[EMERGENCY_CONTACT_PHONE_KEY] = contact.phoneNumber.trim()
        }
    }

    fun getEmergencyContact(): Flow<EmergencyContact?> = data.map { p ->
        val name = p[EMERGENCY_CONTACT_NAME_KEY] ?: return@map null
        val phone = p[EMERGENCY_CONTACT_PHONE_KEY] ?: return@map null
        EmergencyContact(name, phone)
    }

    suspend fun clearEmergencyContact() {
        context.userPreferencesDataStore.edit {
            it.remove(EMERGENCY_CONTACT_NAME_KEY)
            it.remove(EMERGENCY_CONTACT_PHONE_KEY)
        }
    }

    // ---- Medication reminders ----

    suspend fun saveMedicationReminders(reminders: List<MedicationReminder>) {
        context.userPreferencesDataStore.edit { p ->
            val array = JSONArray()
            reminders.forEach { r ->
                array.put(
                    JSONObject()
                        .put("id", r.id)
                        .put("name", r.name)
                        .put("time", r.time)
                        .put("hour", r.hour)
                        .put("minute", r.minute)
                        .put("isActive", r.isActive)
                )
            }
            p[MEDICATION_REMINDERS_KEY] = array.toString()
        }
    }

    fun getMedicationReminders(): Flow<List<MedicationReminder>> = data.map { p ->
        parseReminders(p[MEDICATION_REMINDERS_KEY])
    }

    private fun parseReminders(json: String?): List<MedicationReminder> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                MedicationReminder(
                    id = o.getInt("id"),
                    name = o.getString("name"),
                    time = o.getString("time"),
                    hour = o.getInt("hour"),
                    minute = o.getInt("minute"),
                    isActive = o.optBoolean("isActive", true)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---- Dose log ("Nainom ko na") ----

    suspend fun markDoseTaken(reminderId: Int, date: Date = Date()) {
        val today = todayKey(date)
        context.userPreferencesDataStore.edit { p ->
            val cutoff = todayKey(Date(date.time - DOSE_LOG_DAYS_KEPT * 24L * 60 * 60 * 1000))
            val kept = (p[DOSES_TAKEN_KEY] ?: emptySet()).filter { it.substringBefore('#') >= cutoff }
            p[DOSES_TAKEN_KEY] = (kept + "$today#$reminderId").toSet()
        }
    }

    suspend fun wasDoseTaken(reminderId: Int, date: Date = Date()): Boolean =
        "${todayKey(date)}#$reminderId" in (data.first()[DOSES_TAKEN_KEY] ?: emptySet())

    fun getDosesTakenToday(): Flow<Set<Int>> = data.map { p ->
        val today = todayKey()
        (p[DOSES_TAKEN_KEY] ?: emptySet())
            .filter { it.startsWith("$today#") }
            .mapNotNull { it.substringAfter('#').toIntOrNull() }
            .toSet()
    }
}
