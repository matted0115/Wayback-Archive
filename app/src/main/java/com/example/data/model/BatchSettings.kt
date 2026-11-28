package com.example.data.model

data class BatchSettings(
    val cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val maxConcurrency: Int = DEFAULT_CONCURRENCY,
    val captureOutlinks: Boolean = false,
    val skipFirstArchive: Boolean = false,
    val skipRecentlyArchived: Boolean = false,
    val stripTrackingParams: Boolean = false,
    val isPaused: Boolean = false
) {
    companion object {
        const val MIN_COOLDOWN_SECONDS = 1
        const val MAX_COOLDOWN_SECONDS = 60
        const val DEFAULT_COOLDOWN_SECONDS = 2

        const val MIN_CONCURRENCY = 1
        const val MAX_CONCURRENCY = 10
        const val DEFAULT_CONCURRENCY = 5
    }
}
