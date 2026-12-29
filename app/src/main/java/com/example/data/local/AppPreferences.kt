package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.UserRole
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "all_in_one_prefs")

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.DARK_GOLD,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val highContrast: Boolean = false,
    val offlineMode: Boolean = false,
    val lowBandwidthMode: Boolean = false,
    val aiEnabled: Boolean = true,
    val ttsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val requireTwoStepSensitive: Boolean = true,
    val activeRole: UserRole = UserRole.OWNER,
    val activeHomeId: String = "home_main",
    val retentionDays: Int = 30,
    val autoUpdateEnabled: Boolean = true,
    val updateFrequencyHours: Int = 24,
    val dismissedUpdateVersion: String = "",
    val webDashboardUrl: String = "",
    val aiFabXFraction: Float = 0.94f,
    val aiFabYFraction: Float = 0.78f
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val LOW_BANDWIDTH = booleanPreferencesKey("low_bandwidth")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val TWO_STEP_SENSITIVE = booleanPreferencesKey("two_step_sensitive")
        val ACTIVE_ROLE = stringPreferencesKey("active_role")
        val ACTIVE_HOME_ID = stringPreferencesKey("active_home_id")
        val RETENTION_DAYS = intPreferencesKey("retention_days")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val UPDATE_FREQUENCY_HOURS = intPreferencesKey("update_frequency_hours")
        val DISMISSED_UPDATE_VERSION = stringPreferencesKey("dismissed_update_version")
        val WEB_DASHBOARD_URL = stringPreferencesKey("web_dashboard_url")
        val AI_FAB_X = androidx.datastore.preferences.core.floatPreferencesKey("ai_fab_x_fraction")
        val AI_FAB_Y = androidx.datastore.preferences.core.floatPreferencesKey("ai_fab_y_fraction")
    }

    val settingsFlow: Flow<AppSettings> = context.appDataStore.data.map { prefs ->
        AppSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
            offlineMode = prefs[Keys.OFFLINE_MODE] ?: false,
            lowBandwidthMode = prefs[Keys.LOW_BANDWIDTH] ?: false,
            aiEnabled = prefs[Keys.AI_ENABLED] ?: true,
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            requireTwoStepSensitive = prefs[Keys.TWO_STEP_SENSITIVE] ?: true,
            activeRole = UserRole.entries.firstOrNull { it.key == prefs[Keys.ACTIVE_ROLE] } ?: UserRole.OWNER,
            activeHomeId = prefs[Keys.ACTIVE_HOME_ID] ?: "home_main",
            retentionDays = prefs[Keys.RETENTION_DAYS] ?: 30,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
            updateFrequencyHours = prefs[Keys.UPDATE_FREQUENCY_HOURS] ?: 24,
            dismissedUpdateVersion = prefs[Keys.DISMISSED_UPDATE_VERSION] ?: "",
            webDashboardUrl = prefs[Keys.WEB_DASHBOARD_URL] ?: "",
            aiFabXFraction = (prefs[Keys.AI_FAB_X] ?: 0.94f).coerceIn(0f, 1f),
            aiFabYFraction = (prefs[Keys.AI_FAB_Y] ?: 0.78f).coerceIn(0.05f, 0.95f)
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) = context.appDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    suspend fun setThemeMode(mode: AppThemeMode) = context.appDataStore.edit { it[Keys.THEME_MODE] = mode.storageKey }
    suspend fun setLanguage(lang: AppLanguage) = context.appDataStore.edit { it[Keys.LANGUAGE] = lang.code }
    suspend fun setHighContrast(enabled: Boolean) = context.appDataStore.edit { it[Keys.HIGH_CONTRAST] = enabled }
    suspend fun setOfflineMode(enabled: Boolean) = context.appDataStore.edit { it[Keys.OFFLINE_MODE] = enabled }
    suspend fun setLowBandwidthMode(enabled: Boolean) = context.appDataStore.edit { it[Keys.LOW_BANDWIDTH] = enabled }
    suspend fun setAiEnabled(enabled: Boolean) = context.appDataStore.edit { it[Keys.AI_ENABLED] = enabled }
    suspend fun setTtsEnabled(enabled: Boolean) = context.appDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    suspend fun setHapticsEnabled(enabled: Boolean) = context.appDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    suspend fun setTwoStepSensitive(enabled: Boolean) = context.appDataStore.edit { it[Keys.TWO_STEP_SENSITIVE] = enabled }
    suspend fun setActiveRole(role: UserRole) = context.appDataStore.edit { it[Keys.ACTIVE_ROLE] = role.key }
    suspend fun setActiveHomeId(homeId: String) = context.appDataStore.edit { it[Keys.ACTIVE_HOME_ID] = homeId }
    suspend fun setRetentionDays(days: Int) = context.appDataStore.edit { it[Keys.RETENTION_DAYS] = days }
    suspend fun setAutoUpdateEnabled(enabled: Boolean) = context.appDataStore.edit { it[Keys.AUTO_UPDATE_ENABLED] = enabled }
    suspend fun setUpdateFrequencyHours(hours: Int) = context.appDataStore.edit { it[Keys.UPDATE_FREQUENCY_HOURS] = hours }
    suspend fun setDismissedUpdateVersion(version: String) = context.appDataStore.edit { it[Keys.DISMISSED_UPDATE_VERSION] = version }
    suspend fun setWebDashboardUrl(url: String) = context.appDataStore.edit { it[Keys.WEB_DASHBOARD_URL] = url.trim() }
    suspend fun setAiFabPosition(xFraction: Float, yFraction: Float) = context.appDataStore.edit {
        it[Keys.AI_FAB_X] = xFraction.coerceIn(0f, 1f)
        it[Keys.AI_FAB_Y] = yFraction.coerceIn(0.05f, 0.95f)
    }
}
