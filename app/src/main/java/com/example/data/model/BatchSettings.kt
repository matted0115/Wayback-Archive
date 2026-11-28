package com.example.data.model

data class BatchSettings(
    val cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val captureOutlinks: Boolean = false,
    val skipFirstArchive: Boolean = false,
    val stripTrackingParams: Boolean = false,
    val isPaused: Boolean = false
) {
    companion object {
        const val MIN_COOLDOWN_SECONDS = 10
        const val MAX_COOLDOWN_SECONDS = 60
        const val DEFAULT_COOLDOWN_SECONDS = 15
    }
}
