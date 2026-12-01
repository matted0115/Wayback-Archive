package com.example.data.model

data class BatchSettings(
    val cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val maxConcurrency: Int = DEFAULT_CONCURRENCY,
    val smartAutoPace: Boolean = true,
    val captureScreenshot: Boolean = false,
    val delayWbAvailability: Boolean = true,
    val captureErrorPages: Boolean = true,
    val captureOutlinks: Boolean = false,
    val skipFirstArchive: Boolean = true,
    val skipRecentlyArchived: Boolean = false,
    val stripTrackingParams: Boolean = false,
    val isPaused: Boolean = false
) {
    companion object {
        const val MIN_COOLDOWN_SECONDS = 0
        const val MAX_COOLDOWN_SECONDS = 60
        // Fast slot-driven burst dispatch fills open SPN2 server slots immediately
        // without artificial delays, backing off only on real HTTP 429.
        const val DEFAULT_COOLDOWN_SECONDS = 0

        const val MIN_CONCURRENCY = 1
        const val MAX_CONCURRENCY = 25
        const val DEFAULT_CONCURRENCY = 16
    }
}
