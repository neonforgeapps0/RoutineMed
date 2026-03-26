package com.routinemed.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

@Singleton
class UserPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private val KEY_TEXT_SIZE_SCALE          = floatPreferencesKey("text_size_scale")
        private val KEY_DARK_MODE                = booleanPreferencesKey("dark_mode")
        private val KEY_TTS_ENABLED              = booleanPreferencesKey("tts_enabled")
        private val KEY_SNOOZE_MINUTES           = intPreferencesKey("snooze_minutes")
        private val KEY_REPEAT_INTERVAL_MINUTES  = intPreferencesKey("repeat_interval_minutes")
        private val KEY_ONBOARDING_DONE          = booleanPreferencesKey("onboarding_done")
        // Phase 2 — auth + caregiver mode
        private val KEY_USER_ID                  = stringPreferencesKey("user_id")
        private val KEY_USER_DISPLAY_NAME        = stringPreferencesKey("user_display_name")
        private val KEY_USER_ROLES               = stringSetPreferencesKey("user_roles")
        private val KEY_CURRENT_MODE             = stringPreferencesKey("current_mode") // "PATIENT" | "CAREGIVER"
        private val KEY_RECENTS_GUIDANCE_SHOWN   = booleanPreferencesKey("recents_guidance_shown")
        private val KEY_PENDING_CAREGIVER_ALERT_ID = stringPreferencesKey("pending_caregiver_alert_id")
        private val KEY_PENDING_CAREGIVER_ALERT_NAME = stringPreferencesKey("pending_caregiver_alert_name")
        private val KEY_PENDING_CAREGIVER_ALERT_MESSAGE = stringPreferencesKey("pending_caregiver_alert_message")
        private val KEY_PENDING_CAREGIVER_ALERT_URGENT = booleanPreferencesKey("pending_caregiver_alert_urgent")
    }

    // ── Existing prefs ─────────────────────────────────────────────────────────

    val textSizeScale: Flow<Float> = context.dataStore.data.map { prefs ->
        prefs[KEY_TEXT_SIZE_SCALE] ?: 1.0f
    }

    val darkMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DARK_MODE] ?: false
    }

    val ttsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_TTS_ENABLED] ?: true
    }

    val snoozeMinutes: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_SNOOZE_MINUTES] ?: 10
    }

    val repeatIntervalMinutes: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_REPEAT_INTERVAL_MINUTES] ?: 5
    }

    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_ONBOARDING_DONE] ?: false
    }

    suspend fun setTextSizeScale(scale: Float) {
        context.dataStore.edit { it[KEY_TEXT_SIZE_SCALE] = scale }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DARK_MODE] = enabled }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_TTS_ENABLED] = enabled }
    }

    suspend fun setSnoozeMinutes(minutes: Int) {
        context.dataStore.edit { it[KEY_SNOOZE_MINUTES] = minutes }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.dataStore.edit { it[KEY_ONBOARDING_DONE] = done }
    }

    // ── Phase 2 — user identity + mode ─────────────────────────────────────────

    val userId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_USER_ID] ?: ""
    }

    val userDisplayName: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_USER_DISPLAY_NAME] ?: ""
    }

    /** Set of role strings: "PATIENT", "CAREGIVER", or both. */
    val userRoles: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_USER_ROLES] ?: setOf("PATIENT")
    }

    /** Currently active UI mode: "PATIENT" or "CAREGIVER". */
    val currentMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_CURRENT_MODE] ?: "PATIENT"
    }

    val recentsGuidanceShown: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_RECENTS_GUIDANCE_SHOWN] ?: false
    }

    val pendingCaregiverAlertId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_PENDING_CAREGIVER_ALERT_ID] ?: ""
    }

    val pendingCaregiverAlertName: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_PENDING_CAREGIVER_ALERT_NAME] ?: ""
    }

    val pendingCaregiverAlertMessage: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_PENDING_CAREGIVER_ALERT_MESSAGE] ?: ""
    }

    val pendingCaregiverAlertUrgent: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_PENDING_CAREGIVER_ALERT_URGENT] ?: false
    }

    suspend fun setUserId(id: String) {
        context.dataStore.edit { it[KEY_USER_ID] = id }
    }

    suspend fun setUserDisplayName(name: String) {
        context.dataStore.edit { it[KEY_USER_DISPLAY_NAME] = name }
    }

    suspend fun setUserRoles(roles: Set<String>) {
        context.dataStore.edit { it[KEY_USER_ROLES] = roles }
    }

    suspend fun setCurrentMode(mode: String) {
        context.dataStore.edit { it[KEY_CURRENT_MODE] = mode }
    }

    suspend fun setRecentsGuidanceShown(shown: Boolean) {
        context.dataStore.edit { it[KEY_RECENTS_GUIDANCE_SHOWN] = shown }
    }

    suspend fun savePendingCaregiverAlert(
        caregiverId: String,
        senderName: String,
        message: String,
        isUrgent: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_PENDING_CAREGIVER_ALERT_ID] = caregiverId
            prefs[KEY_PENDING_CAREGIVER_ALERT_NAME] = senderName
            prefs[KEY_PENDING_CAREGIVER_ALERT_MESSAGE] = message
            prefs[KEY_PENDING_CAREGIVER_ALERT_URGENT] = isUrgent
        }
    }

    suspend fun clearPendingCaregiverAlert() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_PENDING_CAREGIVER_ALERT_ID)
            prefs.remove(KEY_PENDING_CAREGIVER_ALERT_NAME)
            prefs.remove(KEY_PENDING_CAREGIVER_ALERT_MESSAGE)
            prefs.remove(KEY_PENDING_CAREGIVER_ALERT_URGENT)
        }
    }

    suspend fun clearUserSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_USER_ID)
            prefs.remove(KEY_USER_DISPLAY_NAME)
            prefs.remove(KEY_USER_ROLES)
            prefs.remove(KEY_CURRENT_MODE)
            prefs.remove(KEY_RECENTS_GUIDANCE_SHOWN)
            prefs.remove(KEY_PENDING_CAREGIVER_ALERT_ID)
            prefs.remove(KEY_PENDING_CAREGIVER_ALERT_NAME)
            prefs.remove(KEY_PENDING_CAREGIVER_ALERT_MESSAGE)
            prefs.remove(KEY_PENDING_CAREGIVER_ALERT_URGENT)
        }
    }
}
