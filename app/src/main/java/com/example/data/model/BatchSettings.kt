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
        const val MIN_COOLDOWN_SECONDS = 1
        const val MAX_COOLDOWN_SECONDS = 60
        // Smooth 4s submission spacing with decoupled background status tracking keeps
        // new URLs submitting continuously without waiting on slow SPN2 status updates.
        const val DEFAULT_COOLDOWN_SECONDS = 4

        const val MIN_CONCURRENCY = 1
        const val MAX_CONCURRENCY = 15
        const val DEFAULT_CONCURRENCY = 8
    }
}
