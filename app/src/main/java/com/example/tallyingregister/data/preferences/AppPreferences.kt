package com.example.tallyingregister.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

internal val Context.registerPreferencesDataStore by preferencesDataStore(name = "tally_register_preferences")

enum class ThemePreference { SYSTEM, LIGHT, DARK }

data class AppPreferences(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val vibrationEnabled: Boolean = true,
    val confirmDecrement: Boolean = false,
    val confirmReset: Boolean = true,
    val fontScale: Float = 1f,
    val automaticBackupEnabled: Boolean = false,
    val automaticBackupIntervalDays: Int = 1,
    val automaticBackupLocation: String? = null,
    val pinLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false
)

class AppPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.registerPreferencesDataStore

    val preferences = dataStore.data.map { values ->
        AppPreferences(
            theme = runCatching {
                ThemePreference.valueOf(values[Keys.THEME] ?: ThemePreference.SYSTEM.name)
            }.getOrDefault(ThemePreference.SYSTEM),
            vibrationEnabled = values[Keys.VIBRATION] ?: true,
            confirmDecrement = values[Keys.CONFIRM_DECREMENT] ?: false,
            confirmReset = values[Keys.CONFIRM_RESET] ?: true,
            fontScale = (values[Keys.FONT_SCALE] ?: 1f).coerceIn(0.85f, 1.3f),
            automaticBackupEnabled = values[Keys.AUTO_BACKUP] ?: false,
            automaticBackupIntervalDays = values[Keys.AUTO_BACKUP_INTERVAL] ?: 1,
            automaticBackupLocation = values[Keys.AUTO_BACKUP_LOCATION],
            pinLockEnabled = values[Keys.PIN_LOCK] ?: false,
            biometricEnabled = values[Keys.BIOMETRIC] ?: false
        )
    }

    suspend fun setTheme(value: ThemePreference) {
        dataStore.edit { it[Keys.THEME] = value.name }
    }

    suspend fun setVibration(value: Boolean) {
        dataStore.edit { it[Keys.VIBRATION] = value }
    }

    suspend fun setConfirmDecrement(value: Boolean) {
        dataStore.edit { it[Keys.CONFIRM_DECREMENT] = value }
    }

    suspend fun setConfirmReset(value: Boolean) {
        dataStore.edit { it[Keys.CONFIRM_RESET] = value }
    }

    suspend fun setFontScale(value: Float) {
        dataStore.edit { it[Keys.FONT_SCALE] = value.coerceIn(0.85f, 1.3f) }
    }

    suspend fun setAutomaticBackup(
        enabled: Boolean,
        intervalDays: Int,
        location: String? = null,
        updateLocation: Boolean = false
    ) {
        require(intervalDays == 1 || intervalDays == 7) { "Automatic backups can run daily or weekly." }
        dataStore.edit {
            it[Keys.AUTO_BACKUP] = enabled
            it[Keys.AUTO_BACKUP_INTERVAL] = intervalDays
            if (updateLocation) {
                if (location == null) it.remove(Keys.AUTO_BACKUP_LOCATION)
                else it[Keys.AUTO_BACKUP_LOCATION] = location
            }
        }
    }

    suspend fun setPinLockEnabled(value: Boolean) {
        dataStore.edit { it[Keys.PIN_LOCK] = value }
    }

    suspend fun setBiometricEnabled(value: Boolean) {
        dataStore.edit { it[Keys.BIOMETRIC] = value }
    }

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val VIBRATION = booleanPreferencesKey("vibration_enabled")
        val CONFIRM_DECREMENT = booleanPreferencesKey("confirm_decrement")
        val CONFIRM_RESET = booleanPreferencesKey("confirm_reset")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val AUTO_BACKUP = booleanPreferencesKey("automatic_backup_enabled")
        val AUTO_BACKUP_INTERVAL = intPreferencesKey("automatic_backup_interval_days")
        val AUTO_BACKUP_LOCATION = stringPreferencesKey("automatic_backup_location")
        val PIN_LOCK = booleanPreferencesKey("pin_lock_enabled")
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
    }
}
