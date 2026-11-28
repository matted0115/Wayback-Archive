package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.BatchSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.batchSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wayback_batch_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class SettingsStore(private val context: Context) {

    val settings: Flow<BatchSettings> = context.batchSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            BatchSettings(
                cooldownSeconds = (prefs[KEY_COOLDOWN_SECONDS] ?: BatchSettings.DEFAULT_COOLDOWN_SECONDS)
                    .coerceIn(BatchSettings.MIN_COOLDOWN_SECONDS, BatchSettings.MAX_COOLDOWN_SECONDS),
                maxConcurrency = (prefs[KEY_MAX_CONCURRENCY] ?: BatchSettings.DEFAULT_CONCURRENCY)
                    .coerceIn(BatchSettings.MIN_CONCURRENCY, BatchSettings.MAX_CONCURRENCY),
                captureOutlinks = prefs[KEY_CAPTURE_OUTLINKS] ?: false,
                skipFirstArchive = prefs[KEY_SKIP_FIRST_ARCHIVE] ?: false,
                skipRecentlyArchived = prefs[KEY_SKIP_RECENTLY_ARCHIVED] ?: false,
                stripTrackingParams = prefs[KEY_STRIP_TRACKING_PARAMS] ?: false,
                isPaused = prefs[KEY_IS_PAUSED] ?: false
            )
        }

    suspend fun current(): BatchSettings = settings.first()

    suspend fun setCooldownSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            BatchSettings.MIN_COOLDOWN_SECONDS,
            BatchSettings.MAX_COOLDOWN_SECONDS
        )
        context.batchSettingsDataStore.edit { it[KEY_COOLDOWN_SECONDS] = clamped }
    }

    suspend fun setMaxConcurrency(lanes: Int) {
        val clamped = lanes.coerceIn(
            BatchSettings.MIN_CONCURRENCY,
            BatchSettings.MAX_CONCURRENCY
        )
        context.batchSettingsDataStore.edit { it[KEY_MAX_CONCURRENCY] = clamped }
    }

    suspend fun setSpeedPreset(cooldownSeconds: Int, maxConcurrency: Int) {
        val clampedCooldown = cooldownSeconds.coerceIn(
            BatchSettings.MIN_COOLDOWN_SECONDS,
            BatchSettings.MAX_COOLDOWN_SECONDS
        )
        val clampedLanes = maxConcurrency.coerceIn(
            BatchSettings.MIN_CONCURRENCY,
            BatchSettings.MAX_CONCURRENCY
        )
        context.batchSettingsDataStore.edit {
            it[KEY_COOLDOWN_SECONDS] = clampedCooldown
            it[KEY_MAX_CONCURRENCY] = clampedLanes
        }
    }

    suspend fun setCaptureOutlinks(enabled: Boolean) {
        context.batchSettingsDataStore.edit { it[KEY_CAPTURE_OUTLINKS] = enabled }
    }

    suspend fun setSkipFirstArchive(enabled: Boolean) {
        context.batchSettingsDataStore.edit { it[KEY_SKIP_FIRST_ARCHIVE] = enabled }
    }

    suspend fun setSkipRecentlyArchived(enabled: Boolean) {
        context.batchSettingsDataStore.edit { it[KEY_SKIP_RECENTLY_ARCHIVED] = enabled }
    }

    suspend fun setStripTrackingParams(enabled: Boolean) {
        context.batchSettingsDataStore.edit { it[KEY_STRIP_TRACKING_PARAMS] = enabled }
    }

    suspend fun setPaused(paused: Boolean) {
        context.batchSettingsDataStore.edit { it[KEY_IS_PAUSED] = paused }
    }

    companion object {
        private val KEY_COOLDOWN_SECONDS = intPreferencesKey("cooldown_seconds")
        private val KEY_MAX_CONCURRENCY = intPreferencesKey("max_concurrency")
        private val KEY_CAPTURE_OUTLINKS = booleanPreferencesKey("capture_outlinks")
        private val KEY_SKIP_FIRST_ARCHIVE = booleanPreferencesKey("skip_first_archive")
        private val KEY_SKIP_RECENTLY_ARCHIVED = booleanPreferencesKey("skip_recently_archived")
        private val KEY_STRIP_TRACKING_PARAMS = booleanPreferencesKey("strip_tracking_params")
        private val KEY_IS_PAUSED = booleanPreferencesKey("is_paused")
    }
}
