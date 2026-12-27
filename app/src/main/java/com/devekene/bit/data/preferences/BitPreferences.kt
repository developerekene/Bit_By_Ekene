package com.devekene.bit.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.devekene.bit.model.AppAccentPalette
import com.devekene.bit.model.AppThemeMode
import com.devekene.bit.model.ConversionPreset
import com.devekene.bit.util.FilenameTemplateFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.bitDataStore: DataStore<Preferences> by preferencesDataStore(name = "bit_user_prefs")

data class BitUserPreferences(
    val batteryFriendlyMode: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val wifiOnlyMode: Boolean = false,
    val autoRetryEnabled: Boolean = true,
    val chargingOnlyMode: Boolean = false,
    val scheduledQuietWindow: Boolean = false,
    val quietStartHour: Int = 23,
    val smartClipboardBanner: Boolean = true,
    val filenameTemplate: String = FilenameTemplateFormatter.DEFAULT_TEMPLATE,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val accentPalette: AppAccentPalette = AppAccentPalette.PURPLE,
    val onboardingCompleted: Boolean = false,
    val vaultPin: String = "",
    val selectedSubfolder: String = "",
    val savedFolders: List<String> = listOf("Music", "Clips", "Podcasts"),
    val customPresets: List<ConversionPreset> = emptyList()
) {
    val allPresets: List<ConversionPreset>
        get() = ConversionPreset.BUILT_IN + customPresets
}

class BitPreferences(private val context: Context) {

    private val dataStore = context.applicationContext.bitDataStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val preferencesFlow: Flow<BitUserPreferences> = dataStore.data.map { prefs ->
        val saved = prefs[KEY_SAVED_FOLDERS]?.toList()?.sorted()
            ?: listOf("Music", "Clips", "Podcasts")
        val customPresets = prefs[KEY_CUSTOM_PRESETS]?.let { raw ->
            runCatching { json.decodeFromString<List<ConversionPreset>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()

        BitUserPreferences(
            batteryFriendlyMode = prefs[KEY_BATTERY_FRIENDLY] ?: false,
            hapticFeedbackEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            wifiOnlyMode = prefs[KEY_WIFI_ONLY] ?: false,
            autoRetryEnabled = prefs[KEY_AUTO_RETRY] ?: true,
            chargingOnlyMode = prefs[KEY_CHARGING_ONLY] ?: false,
            scheduledQuietWindow = prefs[KEY_QUIET_WINDOW] ?: false,
            quietStartHour = (prefs[KEY_QUIET_START_HOUR] ?: 23).coerceIn(0, 23),
            smartClipboardBanner = prefs[KEY_SMART_CLIPBOARD] ?: true,
            filenameTemplate = prefs[KEY_FILENAME_TEMPLATE]?.takeIf { it.isNotBlank() }
                ?: FilenameTemplateFormatter.DEFAULT_TEMPLATE,
            themeMode = AppThemeMode.fromString(prefs[KEY_THEME_MODE]),
            accentPalette = AppAccentPalette.fromString(prefs[KEY_ACCENT_PALETTE]),
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            vaultPin = prefs[KEY_VAULT_PIN] ?: "",
            selectedSubfolder = prefs[KEY_SELECTED_SUBFOLDER] ?: "",
            savedFolders = saved,
            customPresets = customPresets
        )
    }

    suspend fun getSnapshot(): BitUserPreferences = preferencesFlow.first()

    suspend fun setBatteryFriendlyMode(enabled: Boolean) {
        dataStore.edit { it[KEY_BATTERY_FRIENDLY] = enabled }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HAPTICS_ENABLED] = enabled }
    }

    suspend fun setWifiOnlyMode(enabled: Boolean) {
        dataStore.edit { it[KEY_WIFI_ONLY] = enabled }
    }

    suspend fun setAutoRetryEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_RETRY] = enabled }
    }

    suspend fun setChargingOnlyMode(enabled: Boolean) {
        dataStore.edit { it[KEY_CHARGING_ONLY] = enabled }
    }

    suspend fun setScheduledQuietWindow(enabled: Boolean) {
        dataStore.edit { it[KEY_QUIET_WINDOW] = enabled }
    }

    suspend fun setQuietStartHour(hour: Int) {
        dataStore.edit { it[KEY_QUIET_START_HOUR] = hour.coerceIn(0, 23) }
    }

    suspend fun setSmartClipboardBanner(enabled: Boolean) {
        dataStore.edit { it[KEY_SMART_CLIPBOARD] = enabled }
    }

    suspend fun setFilenameTemplate(template: String) {
        val clean = template.trim().ifBlank { FilenameTemplateFormatter.DEFAULT_TEMPLATE }.take(64)
        dataStore.edit { it[KEY_FILENAME_TEMPLATE] = clean }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setAccentPalette(palette: AppAccentPalette) {
        dataStore.edit { it[KEY_ACCENT_PALETTE] = palette.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setVaultPin(pin: String) {
        val clean = pin.filter { it.isDigit() }.take(6)
        dataStore.edit { it[KEY_VAULT_PIN] = clean }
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

    suspend fun saveCustomPreset(preset: ConversionPreset) {
        dataStore.edit { prefs ->
            val existing = prefs[KEY_CUSTOM_PRESETS]?.let { raw ->
                runCatching { json.decodeFromString<List<ConversionPreset>>(raw) }.getOrDefault(emptyList())
            } ?: emptyList()
            val updated = existing.filterNot { it.id == preset.id } + preset.copy(isBuiltIn = false)
            prefs[KEY_CUSTOM_PRESETS] = json.encodeToString(updated)
        }
    }

    suspend fun deleteCustomPreset(presetId: String) {
        dataStore.edit { prefs ->
            val existing = prefs[KEY_CUSTOM_PRESETS]?.let { raw ->
                runCatching { json.decodeFromString<List<ConversionPreset>>(raw) }.getOrDefault(emptyList())
            } ?: emptyList()
            val updated = existing.filterNot { it.id == presetId }
            prefs[KEY_CUSTOM_PRESETS] = json.encodeToString(updated)
        }
    }

    suspend fun restoreFromBackup(
        savedFolders: List<String>,
        customPresets: List<ConversionPreset>,
        filenameTemplate: String,
        themeMode: AppThemeMode,
        accentPalette: AppAccentPalette,
        wifiOnlyMode: Boolean,
        autoRetryEnabled: Boolean,
        chargingOnlyMode: Boolean,
        scheduledQuietWindow: Boolean,
        quietStartHour: Int,
        smartClipboardBanner: Boolean,
        batteryFriendlyMode: Boolean,
        hapticFeedbackEnabled: Boolean
    ) {
        dataStore.edit { prefs ->
            val mergedFolders = (prefs[KEY_SAVED_FOLDERS] ?: setOf("Music", "Clips", "Podcasts")) +
                savedFolders.map(::sanitizeFolderName).filter { it.isNotEmpty() }
            prefs[KEY_SAVED_FOLDERS] = mergedFolders

            val existingPresets = prefs[KEY_CUSTOM_PRESETS]?.let { raw ->
                runCatching { json.decodeFromString<List<ConversionPreset>>(raw) }.getOrDefault(emptyList())
            } ?: emptyList()
            val byId = LinkedHashMap<String, ConversionPreset>()
            existingPresets.forEach { byId[it.id] = it }
            customPresets.forEach { byId[it.id] = it.copy(isBuiltIn = false) }
            prefs[KEY_CUSTOM_PRESETS] = json.encodeToString(byId.values.toList())

            prefs[KEY_FILENAME_TEMPLATE] = filenameTemplate.trim().ifBlank { FilenameTemplateFormatter.DEFAULT_TEMPLATE }
            prefs[KEY_THEME_MODE] = themeMode.name
            prefs[KEY_ACCENT_PALETTE] = accentPalette.name
            prefs[KEY_WIFI_ONLY] = wifiOnlyMode
            prefs[KEY_AUTO_RETRY] = autoRetryEnabled
            prefs[KEY_CHARGING_ONLY] = chargingOnlyMode
            prefs[KEY_QUIET_WINDOW] = scheduledQuietWindow
            prefs[KEY_QUIET_START_HOUR] = quietStartHour.coerceIn(0, 23)
            prefs[KEY_SMART_CLIPBOARD] = smartClipboardBanner
            prefs[KEY_BATTERY_FRIENDLY] = batteryFriendlyMode
            prefs[KEY_HAPTICS_ENABLED] = hapticFeedbackEnabled
        }
    }

    companion object {
        private val KEY_BATTERY_FRIENDLY = booleanPreferencesKey("battery_friendly_mode")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_WIFI_ONLY = booleanPreferencesKey("wifi_only_mode")
        private val KEY_AUTO_RETRY = booleanPreferencesKey("auto_retry_enabled")
        private val KEY_CHARGING_ONLY = booleanPreferencesKey("charging_only_mode")
        private val KEY_QUIET_WINDOW = booleanPreferencesKey("scheduled_quiet_window")
        private val KEY_QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        private val KEY_SMART_CLIPBOARD = booleanPreferencesKey("smart_clipboard_banner")
        private val KEY_FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_VAULT_PIN = stringPreferencesKey("vault_pin")
        private val KEY_SELECTED_SUBFOLDER = stringPreferencesKey("selected_subfolder")
        private val KEY_SAVED_FOLDERS = stringSetPreferencesKey("saved_folders")
        private val KEY_CUSTOM_PRESETS = stringPreferencesKey("custom_presets_json")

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
