package com.enderdev.cubetime.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "cubetime_settings")

data class UserSettings(
    val holdDownTime: Double = 0.50,
    val inspection: Boolean = false,
    val inspectionCountsDown: Boolean = false,
    val inspectionAlert: Boolean = true,
    val stackmatLandscape: Boolean = true,
    val hapticEnabled: Boolean = true,
    val displayDp: Int = 3,
    val runningDp: Int = 2,
    val darkModeOverride: Boolean = false,
    val darkModeEnabled: Boolean = true,
    val currentSessionId: Long = -1L
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val HOLD_DOWN_TIME = doublePreferencesKey("hold_down_time")
        val INSPECTION = booleanPreferencesKey("inspection")
        val INSPECTION_COUNTS_DOWN = booleanPreferencesKey("inspection_counts_down")
        val INSPECTION_ALERT = booleanPreferencesKey("inspection_alert")
        val STACKMAT_LANDSCAPE = booleanPreferencesKey("stackmat_landscape")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val DISPLAY_DP = intPreferencesKey("display_dp")
        val RUNNING_DP = intPreferencesKey("running_dp")
        val DARK_MODE_OVERRIDE = booleanPreferencesKey("dark_mode_override")
        val DARK_MODE_ENABLED = booleanPreferencesKey("dark_mode_enabled")
        val CURRENT_SESSION_ID = longPreferencesKey("current_session_id")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            holdDownTime = prefs[Keys.HOLD_DOWN_TIME] ?: 0.50,
            inspection = prefs[Keys.INSPECTION] ?: false,
            inspectionCountsDown = prefs[Keys.INSPECTION_COUNTS_DOWN] ?: false,
            inspectionAlert = prefs[Keys.INSPECTION_ALERT] ?: true,
            stackmatLandscape = prefs[Keys.STACKMAT_LANDSCAPE] ?: true,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            displayDp = prefs[Keys.DISPLAY_DP] ?: 3,
            runningDp = prefs[Keys.RUNNING_DP] ?: 2,
            darkModeOverride = prefs[Keys.DARK_MODE_OVERRIDE] ?: false,
            darkModeEnabled = prefs[Keys.DARK_MODE_ENABLED] ?: true,
            currentSessionId = prefs[Keys.CURRENT_SESSION_ID] ?: -1L
        )
    }

    suspend fun setHoldDownTime(value: Double) = context.dataStore.edit { it[Keys.HOLD_DOWN_TIME] = value }
    suspend fun setInspection(value: Boolean) = context.dataStore.edit { it[Keys.INSPECTION] = value }
    suspend fun setInspectionCountsDown(value: Boolean) = context.dataStore.edit { it[Keys.INSPECTION_COUNTS_DOWN] = value }
    suspend fun setInspectionAlert(value: Boolean) = context.dataStore.edit { it[Keys.INSPECTION_ALERT] = value }
    suspend fun setStackmatLandscape(value: Boolean) = context.dataStore.edit { it[Keys.STACKMAT_LANDSCAPE] = value }
    suspend fun setHapticEnabled(value: Boolean) = context.dataStore.edit { it[Keys.HAPTIC_ENABLED] = value }
    suspend fun setDisplayDp(value: Int) = context.dataStore.edit { it[Keys.DISPLAY_DP] = value }
    suspend fun setRunningDp(value: Int) = context.dataStore.edit { it[Keys.RUNNING_DP] = value }
    suspend fun setDarkModeOverride(value: Boolean) = context.dataStore.edit { it[Keys.DARK_MODE_OVERRIDE] = value }
    suspend fun setDarkModeEnabled(value: Boolean) = context.dataStore.edit { it[Keys.DARK_MODE_ENABLED] = value }
    suspend fun setCurrentSessionId(value: Long) = context.dataStore.edit { it[Keys.CURRENT_SESSION_ID] = value }
}
