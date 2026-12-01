package com.example.data.local

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.data.model.BatchSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

class SettingsStore(context: Context) {

    private val appContext = context.applicationContext
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { _: CorruptionException ->
            emptyPreferences()
        },
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        produceFile = { appContext.preferencesDataStoreFile(SETTINGS_STORE_NAME) }
    )

    val settings: Flow<BatchSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toBatchSettings() }

    suspend fun current(): BatchSettings = settings.first()

    suspend fun setCooldownSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            BatchSettings.MIN_COOLDOWN_SECONDS,
            BatchSettings.MAX_COOLDOWN_SECONDS
        )
        dataStore.edit { it[KEY_COOLDOWN_SECONDS] = clamped }
    }

    suspend fun setMaxConcurrency(lanes: Int) {
        val clamped = lanes.coerceIn(
            BatchSettings.MIN_CONCURRENCY,
            BatchSettings.MAX_CONCURRENCY
        )
        dataStore.edit { it[KEY_MAX_CONCURRENCY] = clamped }
    }

    suspend fun setSmartAutoPace(enabled: Boolean) {
        dataStore.edit { it[KEY_SMART_AUTO_PACE] = enabled }
    }

    suspend fun setSpeedPreset(cooldownSeconds: Int, maxConcurrency: Int, smartAutoPace: Boolean = true) {
        dataStore.edit {
            it[KEY_COOLDOWN_SECONDS] = cooldownSeconds.coerceIn(
                BatchSettings.MIN_COOLDOWN_SECONDS,
                BatchSettings.MAX_COOLDOWN_SECONDS
            )
            it[KEY_MAX_CONCURRENCY] = maxConcurrency.coerceIn(
                BatchSettings.MIN_CONCURRENCY,
                BatchSettings.MAX_CONCURRENCY
            )
            it[KEY_SMART_AUTO_PACE] = smartAutoPace
        }
    }

    suspend fun setCaptureScreenshot(enabled: Boolean) {
        dataStore.edit { it[KEY_CAPTURE_SCREENSHOT] = enabled }
    }

    suspend fun setDelayWbAvailability(enabled: Boolean) {
        dataStore.edit { it[KEY_DELAY_WB_AVAILABILITY] = enabled }
    }

    suspend fun setCaptureErrorPages(enabled: Boolean) {
        dataStore.edit { it[KEY_CAPTURE_ERROR_PAGES] = enabled }
    }

    suspend fun setCaptureOutlinks(enabled: Boolean) {
        dataStore.edit { it[KEY_CAPTURE_OUTLINKS] = enabled }
    }

    suspend fun setSkipFirstArchive(enabled: Boolean) {
        dataStore.edit { it[KEY_SKIP_FIRST_ARCHIVE] = enabled }
    }

    suspend fun setSkipRecentlyArchived(enabled: Boolean) {
        dataStore.edit { it[KEY_SKIP_RECENTLY_ARCHIVED] = enabled }
    }

    suspend fun setStripTrackingParams(enabled: Boolean) {
        dataStore.edit { it[KEY_STRIP_TRACKING_PARAMS] = enabled }
    }

    suspend fun setPaused(paused: Boolean) {
        dataStore.edit { it[KEY_IS_PAUSED] = paused }
    }

    private fun Preferences.toBatchSettings(): BatchSettings {
        return BatchSettings(
            cooldownSeconds = (this[KEY_COOLDOWN_SECONDS] ?: BatchSettings.DEFAULT_COOLDOWN_SECONDS)
                .coerceIn(BatchSettings.MIN_COOLDOWN_SECONDS, BatchSettings.MAX_COOLDOWN_SECONDS),
            maxConcurrency = (this[KEY_MAX_CONCURRENCY] ?: BatchSettings.DEFAULT_CONCURRENCY)
                .coerceIn(BatchSettings.MIN_CONCURRENCY, BatchSettings.MAX_CONCURRENCY),
            smartAutoPace = this[KEY_SMART_AUTO_PACE] ?: true,
            captureScreenshot = this[KEY_CAPTURE_SCREENSHOT] ?: false,
            delayWbAvailability = this[KEY_DELAY_WB_AVAILABILITY] ?: true,
            captureErrorPages = this[KEY_CAPTURE_ERROR_PAGES] ?: true,
            captureOutlinks = this[KEY_CAPTURE_OUTLINKS] ?: false,
            skipFirstArchive = this[KEY_SKIP_FIRST_ARCHIVE] ?: true,
            skipRecentlyArchived = this[KEY_SKIP_RECENTLY_ARCHIVED] ?: false,
            stripTrackingParams = this[KEY_STRIP_TRACKING_PARAMS] ?: false,
            isPaused = this[KEY_IS_PAUSED] ?: false
        )
    }

    companion object {
        private const val SETTINGS_STORE_NAME = "wayback_batch_settings"
        private val KEY_COOLDOWN_SECONDS = intPreferencesKey("cooldown_seconds")
        private val KEY_MAX_CONCURRENCY = intPreferencesKey("max_concurrency")
        private val KEY_SMART_AUTO_PACE = booleanPreferencesKey("smart_auto_pace")
        private val KEY_CAPTURE_SCREENSHOT = booleanPreferencesKey("capture_screenshot")
        private val KEY_DELAY_WB_AVAILABILITY = booleanPreferencesKey("delay_wb_availability")
        private val KEY_CAPTURE_ERROR_PAGES = booleanPreferencesKey("capture_error_pages")
        private val KEY_CAPTURE_OUTLINKS = booleanPreferencesKey("capture_outlinks")
        private val KEY_SKIP_FIRST_ARCHIVE = booleanPreferencesKey("skip_first_archive")
        private val KEY_SKIP_RECENTLY_ARCHIVED = booleanPreferencesKey("skip_recently_archived")
        private val KEY_STRIP_TRACKING_PARAMS = booleanPreferencesKey("strip_tracking_params")
        private val KEY_IS_PAUSED = booleanPreferencesKey("is_paused")
    }
}
