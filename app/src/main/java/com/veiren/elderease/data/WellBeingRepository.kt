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

private val Context.wellBeingDataStore: DataStore<Preferences> by preferencesDataStore(name = "well_being_responses")

/** Keeps a history of daily mood check-ins (newest last). */
class WellBeingRepository(private val context: Context) {

    companion object {
        private val HISTORY_KEY = stringPreferencesKey("mood_history")
        private const val MAX_ENTRIES = 90

        internal fun encode(entries: List<WellBeingResponse>): String {
            val array = JSONArray()
            entries.forEach { e ->
                array.put(
                    JSONObject()
                        .put("date", e.date.time)
                        .put("mood", e.mood.name)
                        .put("notes", e.notes)
                )
            }
            return array.toString()
        }

        internal fun decode(json: String?): List<WellBeingResponse> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                (0 until array.length()).mapNotNull { i ->
                    val o = array.getJSONObject(i)
                    val mood = runCatching { Mood.valueOf(o.getString("mood")) }.getOrNull() ?: return@mapNotNull null
                    WellBeingResponse(
                        id = o.getLong("date"),
                        date = Date(o.getLong("date")),
                        mood = mood,
                        notes = o.optString("notes", "")
                    )
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    suspend fun saveResponse(response: WellBeingResponse) {
        context.wellBeingDataStore.edit { p ->
            val updated = (decode(p[HISTORY_KEY]) + response).takeLast(MAX_ENTRIES)
            p[HISTORY_KEY] = encode(updated)
        }
    }

    fun getHistory(): Flow<List<WellBeingResponse>> =
        context.wellBeingDataStore.data.map { decode(it[HISTORY_KEY]) }

    fun getLatestResponse(): Flow<WellBeingResponse?> = getHistory().map { it.lastOrNull() }
}
