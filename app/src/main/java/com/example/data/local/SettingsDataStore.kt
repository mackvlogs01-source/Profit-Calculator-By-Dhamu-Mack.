package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.dataStore by preferencesDataStore(name = "dhamu_budget_prefs")

data class UserPreferences(
    val language: AppLanguage = AppLanguage.GUJARATI,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val currencySymbol: String = "₹",
    val defaultStartMonth: String = "2026-12",
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val biometricEnabled: Boolean = false,
    val notificationsMasterEnabled: Boolean = true,
    val hasSeededInitialData: Boolean = false
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val DEFAULT_START_MONTH = stringPreferencesKey("default_start_month")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val NOTIFICATIONS_MASTER = booleanPreferencesKey("notifications_master")
        val HAS_SEEDED = booleanPreferencesKey("has_seeded_initial_data")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val langCode = prefs[Keys.LANGUAGE] ?: AppLanguage.GUJARATI.code
        val themeCode = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.code
        UserPreferences(
            language = AppLanguage.entries.firstOrNull { it.code == langCode } ?: AppLanguage.GUJARATI,
            themeMode = ThemeMode.entries.firstOrNull { it.code == themeCode } ?: ThemeMode.SYSTEM,
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "₹",
            defaultStartMonth = prefs[Keys.DEFAULT_START_MONTH] ?: "2026-12",
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            notificationsMasterEnabled = prefs[Keys.NOTIFICATIONS_MASTER] ?: true,
            hasSeededInitialData = prefs[Keys.HAS_SEEDED] ?: false
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = themeMode.code }
    }

    suspend fun setDefaultStartMonth(monthKey: String) {
        context.dataStore.edit { it[Keys.DEFAULT_START_MONTH] = monthKey }
    }

    suspend fun setPin(pin: String) {
        val hash = hashPin(pin)
        context.dataStore.edit {
            it[Keys.PIN_ENABLED] = true
            it[Keys.PIN_HASH] = hash
        }
    }

    suspend fun disablePin() {
        context.dataStore.edit {
            it[Keys.PIN_ENABLED] = false
            it[Keys.PIN_HASH] = ""
            it[Keys.BIOMETRIC_ENABLED] = false
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setNotificationsMasterEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_MASTER] = enabled }
    }

    suspend fun markSeeded() {
        context.dataStore.edit { it[Keys.HAS_SEEDED] = true }
    }

    fun verifyPin(rawPin: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        return hashPin(rawPin) == storedHash
    }

    companion object {
        fun hashPin(pin: String): String {
            val salted = "dhamu_hisab_salt_v1::$pin"
            val bytes = MessageDigest.getInstance("SHA-256").digest(salted.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
