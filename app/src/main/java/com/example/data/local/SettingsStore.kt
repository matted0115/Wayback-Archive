package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ArchivingEngineMode
import com.example.data.model.BatchSettings
import com.example.data.model.BatteryPowerMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "wayback_batch_settings")

class SettingsStore(private val context: Context) {

    val settings: Flow<BatchSettings> = context.settingsDataStore.data.map { prefs ->
        BatchSettings(
            cooldownSeconds = (prefs[KEY_COOLDOWN_SECONDS] ?: BatchSettings.DEFAULT_COOLDOWN_SECONDS)
                .coerceIn(BatchSettings.MIN_COOLDOWN_SECONDS, BatchSettings.MAX_COOLDOWN_SECONDS),
            maxConcurrency = (prefs[KEY_MAX_CONCURRENCY] ?: BatchSettings.DEFAULT_MAX_CONCURRENCY)
                .coerceIn(BatchSettings.MIN_CONCURRENCY, BatchSettings.MAX_CONCURRENCY),
            smartAutoPace = prefs[KEY_SMART_AUTO_PACE] ?: true,
            isPaused = prefs[KEY_IS_PAUSED] ?: false,
            engineMode = ArchivingEngineMode.fromId(prefs[KEY_ENGINE_MODE]),
            powerMode = BatteryPowerMode.fromId(prefs[KEY_POWER_MODE]),
            domainInterleaving = prefs[KEY_DOMAIN_INTERLEAVING] ?: true,
            autoRetryFailedOnce = prefs[KEY_AUTO_RETRY_FAILED_ONCE] ?: true,
            captureScreenshot = prefs[KEY_CAPTURE_SCREENSHOT] ?: false,
            delayWbAvailability = prefs[KEY_DELAY_WB_AVAILABILITY] ?: true,
            captureErrorPages = prefs[KEY_CAPTURE_ERROR_PAGES] ?: false,
            stripTrackingParams = prefs[KEY_STRIP_TRACKING_PARAMS] ?: false,
            captureOutlinks = prefs[KEY_CAPTURE_OUTLINKS] ?: false,
            skipFirstArchive = prefs[KEY_SKIP_FIRST_ARCHIVE] ?: true,
            skipRecentlyArchived = prefs[KEY_SKIP_RECENTLY_ARCHIVED] ?: false
        )
    }

    suspend fun current(): BatchSettings = settings.first()

    suspend fun setPaused(paused: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_IS_PAUSED] = paused
        }
    }

    suspend fun setCooldownSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            BatchSettings.MIN_COOLDOWN_SECONDS,
            BatchSettings.MAX_COOLDOWN_SECONDS
        )
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_COOLDOWN_SECONDS] = clamped
        }
    }

    suspend fun setMaxConcurrency(lanes: Int) {
        val clamped = lanes.coerceIn(
            BatchSettings.MIN_CONCURRENCY,
            BatchSettings.MAX_CONCURRENCY
        )
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_MAX_CONCURRENCY] = clamped
        }
    }

    suspend fun setSmartAutoPace(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_SMART_AUTO_PACE] = enabled
        }
    }

    suspend fun setEngineMode(mode: ArchivingEngineMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_ENGINE_MODE] = mode.id
            when (mode) {
                ArchivingEngineMode.TURBO_BURST -> {
                    prefs[KEY_MAX_CONCURRENCY] = 25
                    prefs[KEY_COOLDOWN_SECONDS] = 0
                    prefs[KEY_SMART_AUTO_PACE] = true
                    prefs[KEY_DOMAIN_INTERLEAVING] = true
                }
                ArchivingEngineMode.HYBRID_CDX_SPN2 -> {
                    prefs[KEY_MAX_CONCURRENCY] = 16
                    prefs[KEY_COOLDOWN_SECONDS] = 0
                    prefs[KEY_SMART_AUTO_PACE] = true
                    prefs[KEY_DOMAIN_INTERLEAVING] = true
                }
                ArchivingEngineMode.STEALTH_SAFE -> {
                    prefs[KEY_MAX_CONCURRENCY] = 3
                    prefs[KEY_COOLDOWN_SECONDS] = 4
                    prefs[KEY_SMART_AUTO_PACE] = true
                    prefs[KEY_DOMAIN_INTERLEAVING] = true
                }
            }
        }
    }

    suspend fun setPowerMode(mode: BatteryPowerMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_POWER_MODE] = mode.id
        }
    }

    suspend fun setDomainInterleaving(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_DOMAIN_INTERLEAVING] = enabled
        }
    }

    suspend fun setAutoRetryFailedOnce(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_AUTO_RETRY_FAILED_ONCE] = enabled
        }
    }

    suspend fun setSpeedPreset(
        cooldownSeconds: Int,
        maxConcurrency: Int,
        smartAutoPace: Boolean = true
    ) {
        val clampedCooldown = cooldownSeconds.coerceIn(
            BatchSettings.MIN_COOLDOWN_SECONDS,
            BatchSettings.MAX_COOLDOWN_SECONDS
        )
        val clampedConcurrency = maxConcurrency.coerceIn(
            BatchSettings.MIN_CONCURRENCY,
            BatchSettings.MAX_CONCURRENCY
        )
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_COOLDOWN_SECONDS] = clampedCooldown
            prefs[KEY_MAX_CONCURRENCY] = clampedConcurrency
            prefs[KEY_SMART_AUTO_PACE] = smartAutoPace
        }
    }

    suspend fun setCaptureScreenshot(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_CAPTURE_SCREENSHOT] = enabled
        }
    }

    suspend fun setDelayWbAvailability(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_DELAY_WB_AVAILABILITY] = enabled
        }
    }

    suspend fun setCaptureErrorPages(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_CAPTURE_ERROR_PAGES] = enabled
        }
    }

    suspend fun setStripTrackingParams(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_STRIP_TRACKING_PARAMS] = enabled
        }
    }

    suspend fun setCaptureOutlinks(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_CAPTURE_OUTLINKS] = enabled
        }
    }

    suspend fun setSkipFirstArchive(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_SKIP_FIRST_ARCHIVE] = enabled
        }
    }

    suspend fun setSkipRecentlyArchived(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_SKIP_RECENTLY_ARCHIVED] = enabled
        }
    }

    companion object {
        private val KEY_COOLDOWN_SECONDS = intPreferencesKey("cooldown_seconds")
        private val KEY_MAX_CONCURRENCY = intPreferencesKey("max_concurrency")
        private val KEY_SMART_AUTO_PACE = booleanPreferencesKey("smart_auto_pace")
        private val KEY_IS_PAUSED = booleanPreferencesKey("is_paused")
        private val KEY_ENGINE_MODE = stringPreferencesKey("engine_mode")
        private val KEY_POWER_MODE = stringPreferencesKey("power_mode")
        private val KEY_DOMAIN_INTERLEAVING = booleanPreferencesKey("domain_interleaving")
        private val KEY_AUTO_RETRY_FAILED_ONCE = booleanPreferencesKey("auto_retry_failed_once")
        private val KEY_CAPTURE_SCREENSHOT = booleanPreferencesKey("capture_screenshot")
        private val KEY_DELAY_WB_AVAILABILITY = booleanPreferencesKey("delay_wb_availability")
        private val KEY_CAPTURE_ERROR_PAGES = booleanPreferencesKey("capture_error_pages")
        private val KEY_STRIP_TRACKING_PARAMS = booleanPreferencesKey("strip_tracking_params")
        private val KEY_CAPTURE_OUTLINKS = booleanPreferencesKey("capture_outlinks")
        private val KEY_SKIP_FIRST_ARCHIVE = booleanPreferencesKey("skip_first_archive")
        private val KEY_SKIP_RECENTLY_ARCHIVED = booleanPreferencesKey("skip_recently_archived")
    }
}
