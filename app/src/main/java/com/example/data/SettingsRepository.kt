package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.CoachSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.coachDataStore by preferencesDataStore(name = "framelab_coach_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SHOW_VECTORS = booleanPreferencesKey("show_vectors")
        val SHOW_HISTOGRAM = booleanPreferencesKey("show_histogram")
        val SHOW_HORIZON = booleanPreferencesKey("show_horizon")
        val ENABLE_HAPTICS = booleanPreferencesKey("enable_haptics")
        val AUTO_CAPTURE = booleanPreferencesKey("auto_capture_enabled")
        val AUTO_CAPTURE_THRESHOLD = intPreferencesKey("auto_capture_threshold")
        val ML_OVERLAY = booleanPreferencesKey("ml_overlay_enabled")
    }

    val settingsFlow: Flow<CoachSettings> = context.coachDataStore.data.map { prefs ->
        CoachSettings(
            showVectors = prefs[Keys.SHOW_VECTORS] ?: true,
            showHistogram = prefs[Keys.SHOW_HISTOGRAM] ?: true,
            showHorizon = prefs[Keys.SHOW_HORIZON] ?: true,
            enableHaptics = prefs[Keys.ENABLE_HAPTICS] ?: true,
            autoCaptureEnabled = prefs[Keys.AUTO_CAPTURE] ?: false,
            autoCaptureThreshold = prefs[Keys.AUTO_CAPTURE_THRESHOLD] ?: 85,
            mlOverlayEnabled = prefs[Keys.ML_OVERLAY] ?: true
        )
    }

    suspend fun updateSettings(transform: (CoachSettings) -> CoachSettings) {
        context.coachDataStore.edit { prefs ->
            val current = CoachSettings(
                showVectors = prefs[Keys.SHOW_VECTORS] ?: true,
                showHistogram = prefs[Keys.SHOW_HISTOGRAM] ?: true,
                showHorizon = prefs[Keys.SHOW_HORIZON] ?: true,
                enableHaptics = prefs[Keys.ENABLE_HAPTICS] ?: true,
                autoCaptureEnabled = prefs[Keys.AUTO_CAPTURE] ?: false,
                autoCaptureThreshold = prefs[Keys.AUTO_CAPTURE_THRESHOLD] ?: 85,
                mlOverlayEnabled = prefs[Keys.ML_OVERLAY] ?: true
            )
            val updated = transform(current)
            prefs[Keys.SHOW_VECTORS] = updated.showVectors
            prefs[Keys.SHOW_HISTOGRAM] = updated.showHistogram
            prefs[Keys.SHOW_HORIZON] = updated.showHorizon
            prefs[Keys.ENABLE_HAPTICS] = updated.enableHaptics
            prefs[Keys.AUTO_CAPTURE] = updated.autoCaptureEnabled
            prefs[Keys.AUTO_CAPTURE_THRESHOLD] = updated.autoCaptureThreshold.coerceIn(75, 95)
            prefs[Keys.ML_OVERLAY] = updated.mlOverlayEnabled
        }
    }
}
