package com.clawstack.hermitcloud.data.local

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.clawstack.hermitcloud.crypto.RetractTimeout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

private val Context.dataStore by preferencesDataStore(name = "hermitcloud_settings")

enum class ThemeMode { SYSTEM, DARK, LIGHT }

enum class ThemeAccent(val label: String, val hex: Long) {
    OCEAN_CYAN("Ocean Cyan", 0xFF06B6D4),
    AMBER_GOLD("Warm Amber", 0xFFF59E0B),
    REEF_PINK("Reef Pink", 0xFFE4048A),
    EMERALD("Tidal Emerald", 0xFF10B981),
    DEEP_VIOLET("Abyssal Violet", 0xFF8B5CF6),
    CORAL("Reef Coral", 0xFFF43F5E)
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val themeAccent: ThemeAccent = ThemeAccent.OCEAN_CYAN,
    val dynamicColors: Boolean = false,
    val compactGrid: Boolean = false,
    val allowSelfSignedCerts: Boolean = false,
    val allowScreenCapture: Boolean = false,
    val biometricsEnabled: Boolean = true,
    val retractTimeoutMs: Long = RetractTimeout.FIVE_MINUTES.millis,
    val autoBackupEnabled: Boolean = false,
    val autoBackupWifiOnly: Boolean = true,
    val autoBackupChargingOnly: Boolean = false,
    val autoBackupIncludeVideos: Boolean = true,
    val autoBackupAllFolders: Boolean = false,
    val autoBackupBucketIds: Set<String> = emptySet(),
    val trashRetentionDays: Int = 30
)

class SettingsRepository(private val context: Context) {

    @Volatile
    var latestSnapshot: AppSettings = AppSettings()
        private set

    val settingsFlow: Flow<AppSettings> = context.dataStore.data
        .map { prefs ->
            AppSettings(
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                themeAccent = runCatching {
                    ThemeAccent.valueOf(prefs[KEY_THEME_ACCENT] ?: ThemeAccent.OCEAN_CYAN.name)
                }.getOrDefault(ThemeAccent.OCEAN_CYAN),
                dynamicColors = prefs[KEY_DYNAMIC_COLORS] ?: false,
                compactGrid = prefs[KEY_COMPACT_GRID] ?: false,
                allowSelfSignedCerts = prefs[KEY_ALLOW_SELF_SIGNED] ?: false,
                allowScreenCapture = prefs[KEY_ALLOW_SCREEN_CAPTURE] ?: false,
                biometricsEnabled = prefs[KEY_BIOMETRICS_ENABLED] ?: true,
                retractTimeoutMs = prefs[KEY_RETRACT_TIMEOUT_MS] ?: RetractTimeout.FIVE_MINUTES.millis,
                autoBackupEnabled = prefs[KEY_AUTO_BACKUP_ENABLED] ?: false,
                autoBackupWifiOnly = prefs[KEY_AUTO_BACKUP_WIFI_ONLY] ?: true,
                autoBackupChargingOnly = prefs[KEY_AUTO_BACKUP_CHARGING] ?: false,
                autoBackupIncludeVideos = prefs[KEY_AUTO_BACKUP_INCLUDE_VIDEOS] ?: true,
                autoBackupAllFolders = prefs[KEY_AUTO_BACKUP_ALL_FOLDERS] ?: false,
                autoBackupBucketIds = prefs[KEY_AUTO_BACKUP_BUCKET_IDS] ?: emptySet(),
                trashRetentionDays = normalizeRetentionDays(prefs[KEY_TRASH_RETENTION_DAYS] ?: 30)
            ).also { latestSnapshot = it }
        }
        .onStart { emit(latestSnapshot) }

    /**
     * Reads persisted DataStore preferences directly (safe on cold WorkManager start).
     */
    suspend fun readCurrent(): AppSettings = context.dataStore.data
        .map { prefs ->
            AppSettings(
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                themeAccent = runCatching {
                    ThemeAccent.valueOf(prefs[KEY_THEME_ACCENT] ?: ThemeAccent.OCEAN_CYAN.name)
                }.getOrDefault(ThemeAccent.OCEAN_CYAN),
                dynamicColors = prefs[KEY_DYNAMIC_COLORS] ?: false,
                compactGrid = prefs[KEY_COMPACT_GRID] ?: false,
                allowSelfSignedCerts = prefs[KEY_ALLOW_SELF_SIGNED] ?: false,
                allowScreenCapture = prefs[KEY_ALLOW_SCREEN_CAPTURE] ?: false,
                biometricsEnabled = prefs[KEY_BIOMETRICS_ENABLED] ?: true,
                retractTimeoutMs = prefs[KEY_RETRACT_TIMEOUT_MS] ?: RetractTimeout.FIVE_MINUTES.millis,
                autoBackupEnabled = prefs[KEY_AUTO_BACKUP_ENABLED] ?: false,
                autoBackupWifiOnly = prefs[KEY_AUTO_BACKUP_WIFI_ONLY] ?: true,
                autoBackupChargingOnly = prefs[KEY_AUTO_BACKUP_CHARGING] ?: false,
                autoBackupIncludeVideos = prefs[KEY_AUTO_BACKUP_INCLUDE_VIDEOS] ?: true,
                autoBackupAllFolders = prefs[KEY_AUTO_BACKUP_ALL_FOLDERS] ?: false,
                autoBackupBucketIds = prefs[KEY_AUTO_BACKUP_BUCKET_IDS] ?: emptySet(),
                trashRetentionDays = normalizeRetentionDays(prefs[KEY_TRASH_RETENTION_DAYS] ?: 30)
            ).also { latestSnapshot = it }
        }.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setThemeAccent(accent: ThemeAccent) {
        context.dataStore.edit { it[KEY_THEME_ACCENT] = accent.name }
    }

    suspend fun setDynamicColors(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DYNAMIC_COLORS] = enabled }
    }

    suspend fun setCompactGrid(compact: Boolean) {
        context.dataStore.edit { it[KEY_COMPACT_GRID] = compact }
    }

    suspend fun setAllowSelfSignedCerts(allow: Boolean) {
        context.dataStore.edit { it[KEY_ALLOW_SELF_SIGNED] = allow }
    }

    suspend fun setAllowScreenCapture(allow: Boolean) {
        context.dataStore.edit { it[KEY_ALLOW_SCREEN_CAPTURE] = allow }
    }

    suspend fun setBiometricsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_BIOMETRICS_ENABLED] = enabled }
    }

    suspend fun setRetractTimeout(timeout: RetractTimeout) {
        context.dataStore.edit { it[KEY_RETRACT_TIMEOUT_MS] = timeout.millis }
    }

    suspend fun setAutoBackup(enabled: Boolean, wifiOnly: Boolean, chargingOnly: Boolean) {
        context.dataStore.edit {
            it[KEY_AUTO_BACKUP_ENABLED] = enabled
            it[KEY_AUTO_BACKUP_WIFI_ONLY] = wifiOnly
            it[KEY_AUTO_BACKUP_CHARGING] = chargingOnly
        }
    }

    suspend fun setAutoBackupIncludeVideos(includeVideos: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_BACKUP_INCLUDE_VIDEOS] = includeVideos }
    }

    suspend fun setAutoBackupAllFolders(allFolders: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_BACKUP_ALL_FOLDERS] = allFolders }
    }

    suspend fun toggleAutoBackupBucket(bucketId: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[KEY_AUTO_BACKUP_BUCKET_IDS] ?: emptySet()).toMutableSet()
            if (current.contains(bucketId)) current.remove(bucketId) else current.add(bucketId)
            prefs[KEY_AUTO_BACKUP_BUCKET_IDS] = current
            if (current.isNotEmpty()) {
                prefs[KEY_AUTO_BACKUP_ALL_FOLDERS] = false
            }
        }
    }

    suspend fun setAutoBackupBucketIds(bucketIds: Set<String>) {
        context.dataStore.edit { it[KEY_AUTO_BACKUP_BUCKET_IDS] = bucketIds }
    }

    suspend fun setTrashRetentionDays(days: Int) {
        context.dataStore.edit { it[KEY_TRASH_RETENTION_DAYS] = normalizeRetentionDays(days) }
    }

    companion object {
        fun normalizeRetentionDays(days: Int): Int = when (days) {
            60 -> 60
            90 -> 90
            else -> 30
        }

        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_THEME_ACCENT = stringPreferencesKey("theme_accent")
        private val KEY_DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        private val KEY_COMPACT_GRID = booleanPreferencesKey("compact_grid")
        private val KEY_ALLOW_SELF_SIGNED = booleanPreferencesKey("allow_self_signed_certs")
        private val KEY_ALLOW_SCREEN_CAPTURE = booleanPreferencesKey("allow_screen_capture")
        private val KEY_BIOMETRICS_ENABLED = booleanPreferencesKey("biometrics_enabled")
        private val KEY_RETRACT_TIMEOUT_MS = longPreferencesKey("retract_timeout_ms")
        private val KEY_AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        private val KEY_AUTO_BACKUP_WIFI_ONLY = booleanPreferencesKey("auto_backup_wifi_only")
        private val KEY_AUTO_BACKUP_CHARGING = booleanPreferencesKey("auto_backup_charging_only")
        private val KEY_AUTO_BACKUP_INCLUDE_VIDEOS = booleanPreferencesKey("auto_backup_include_videos")
        private val KEY_AUTO_BACKUP_ALL_FOLDERS = booleanPreferencesKey("auto_backup_all_folders")
        private val KEY_AUTO_BACKUP_BUCKET_IDS = stringSetPreferencesKey("auto_backup_bucket_ids")
        private val KEY_TRASH_RETENTION_DAYS = intPreferencesKey("trash_retention_days")
    }
}
