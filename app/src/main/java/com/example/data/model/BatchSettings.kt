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
        // Optimal 4s smooth spacing + 4 parallel lanes maximizes sustained SPN2 throughput
        // (~14 URLs/min continuously) without triggering SPN2's 80s burst rate-limit penalty.
        const val DEFAULT_COOLDOWN_SECONDS = 4

        const val MIN_CONCURRENCY = 1
        const val MAX_CONCURRENCY = 10
        const val DEFAULT_CONCURRENCY = 4
    }
}
