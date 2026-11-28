package com.example.data.model

data class BatchSettings(
    val cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val maxConcurrency: Int = DEFAULT_CONCURRENCY,
    val smartAutoPace: Boolean = true,
    val captureOutlinks: Boolean = false,
    val skipFirstArchive: Boolean = true,
    val skipRecentlyArchived: Boolean = false,
    val stripTrackingParams: Boolean = false,
    val isPaused: Boolean = false
) {
    companion object {
        const val MIN_COOLDOWN_SECONDS = 0
        const val MAX_COOLDOWN_SECONDS = 60
        // Fast 1s slot-driven dispatch fills open SPN2 server slots immediately without
        // waiting for slow /save/status completions, backing off only on real HTTP 429.
        const val DEFAULT_COOLDOWN_SECONDS = 1

        const val MIN_CONCURRENCY = 1
        const val MAX_CONCURRENCY = 25
        const val DEFAULT_CONCURRENCY = 12
    }
}
