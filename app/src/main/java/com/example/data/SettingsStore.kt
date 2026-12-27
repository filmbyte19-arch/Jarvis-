package com.example.data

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
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_privacy_prefs")

data class JarvisSettings(
    val isSilentMode: Boolean = true, // Strict privacy default: starts silent until "Talk"
    val wakeWordEnabled: Boolean = true,
    val backgroundServiceEnabled: Boolean = false,
    val offlineOnlySpeech: Boolean = false,
    val batterySaverMode: Boolean = false,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 0.96f,
    val totalStopOverrides: Int = 0,
    val totalTalkActivations: Int = 0,
    val defaultUserEmail: String = ""
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val SILENT_MODE = booleanPreferencesKey("strict_silent_mode")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val BACKGROUND_SERVICE_ENABLED = booleanPreferencesKey("background_service_enabled")
        val OFFLINE_ONLY_SPEECH = booleanPreferencesKey("offline_only_speech")
        val BATTERY_SAVER_MODE = booleanPreferencesKey("battery_saver_mode")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val TOTAL_STOP_OVERRIDES = intPreferencesKey("total_stop_overrides")
        val TOTAL_TALK_ACTIVATIONS = intPreferencesKey("total_talk_activations")
        val DEFAULT_USER_EMAIL = stringPreferencesKey("default_user_email")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        JarvisSettings(
            isSilentMode = prefs[Keys.SILENT_MODE] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            backgroundServiceEnabled = prefs[Keys.BACKGROUND_SERVICE_ENABLED] ?: false,
            offlineOnlySpeech = prefs[Keys.OFFLINE_ONLY_SPEECH] ?: false,
            batterySaverMode = prefs[Keys.BATTERY_SAVER_MODE] ?: false,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            speechPitch = prefs[Keys.SPEECH_PITCH] ?: 0.96f,
            totalStopOverrides = prefs[Keys.TOTAL_STOP_OVERRIDES] ?: 0,
            totalTalkActivations = prefs[Keys.TOTAL_TALK_ACTIVATIONS] ?: 0,
            defaultUserEmail = prefs[Keys.DEFAULT_USER_EMAIL] ?: ""
        )
    }

    suspend fun setDefaultUserEmail(email: String) {
        context.jarvisDataStore.edit { it[Keys.DEFAULT_USER_EMAIL] = email.trim() }
    }

    suspend fun setSilentMode(silent: Boolean) {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.SILENT_MODE] = silent
        }
    }

    suspend fun recordStopOverride() {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.SILENT_MODE] = true
            prefs[Keys.TOTAL_STOP_OVERRIDES] = (prefs[Keys.TOTAL_STOP_OVERRIDES] ?: 0) + 1
        }
    }

    suspend fun recordTalkActivation() {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.SILENT_MODE] = false
            prefs[Keys.TOTAL_TALK_ACTIVATIONS] = (prefs[Keys.TOTAL_TALK_ACTIVATIONS] ?: 0) + 1
        }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setBackgroundServiceEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.BACKGROUND_SERVICE_ENABLED] = enabled }
    }

    suspend fun setOfflineOnlySpeech(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.OFFLINE_ONLY_SPEECH] = enabled }
    }

    suspend fun setBatterySaverMode(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.BATTERY_SAVER_MODE] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        context.jarvisDataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.7f, 1.3f) }
    }

    suspend fun resetPrivacyCounters() {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.SILENT_MODE] = true
            prefs[Keys.TOTAL_STOP_OVERRIDES] = 0
            prefs[Keys.TOTAL_TALK_ACTIVATIONS] = 0
        }
    }
}
