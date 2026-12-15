package com.devekene.bit.data.preferences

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

private val Context.bitDataStore: DataStore<Preferences> by preferencesDataStore(name = "bit_user_prefs")

data class BitUserPreferences(
    val batteryFriendlyMode: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val selectedSubfolder: String = "",
    val savedFolders: List<String> = listOf("Music", "Clips", "Podcasts")
)

class BitPreferences(private val context: Context) {

    private val dataStore = context.applicationContext.bitDataStore

    val preferencesFlow: Flow<BitUserPreferences> = dataStore.data.map { prefs ->
        val saved = prefs[KEY_SAVED_FOLDERS]?.toList()?.sorted()
            ?: listOf("Music", "Clips", "Podcasts")
        BitUserPreferences(
            batteryFriendlyMode = prefs[KEY_BATTERY_FRIENDLY] ?: false,
            hapticFeedbackEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            selectedSubfolder = prefs[KEY_SELECTED_SUBFOLDER] ?: "",
            savedFolders = saved
        )
    }

    suspend fun getSnapshot(): BitUserPreferences = preferencesFlow.first()

    suspend fun setBatteryFriendlyMode(enabled: Boolean) {
        dataStore.edit { it[KEY_BATTERY_FRIENDLY] = enabled }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HAPTICS_ENABLED] = enabled }
    }

    suspend fun setSelectedSubfolder(folder: String) {
        val clean = sanitizeFolderName(folder)
        dataStore.edit { prefs ->
            prefs[KEY_SELECTED_SUBFOLDER] = clean
            if (clean.isNotEmpty()) {
                val existing = prefs[KEY_SAVED_FOLDERS] ?: setOf("Music", "Clips", "Podcasts")
                prefs[KEY_SAVED_FOLDERS] = existing + clean
            }
        }
    }

    suspend fun addCustomFolder(folder: String) {
        val clean = sanitizeFolderName(folder)
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val existing = prefs[KEY_SAVED_FOLDERS] ?: setOf("Music", "Clips", "Podcasts")
            prefs[KEY_SAVED_FOLDERS] = existing + clean
            prefs[KEY_SELECTED_SUBFOLDER] = clean
        }
    }

    companion object {
        private val KEY_BATTERY_FRIENDLY = booleanPreferencesKey("battery_friendly_mode")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_SELECTED_SUBFOLDER = stringPreferencesKey("selected_subfolder")
        private val KEY_SAVED_FOLDERS = stringSetPreferencesKey("saved_folders")

        fun sanitizeFolderName(raw: String): String {
            return raw.trim()
                .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
                .replace(Regex("\\s+"), "_")
                .trim('_')
                .take(28)
        }

        @Volatile
        private var INSTANCE: BitPreferences? = null

        fun getInstance(context: Context): BitPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BitPreferences(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
