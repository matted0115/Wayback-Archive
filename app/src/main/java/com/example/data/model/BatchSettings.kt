package com.example.data.model

enum class ArchivingEngineMode(
    val id: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String
) {
    TURBO_BURST(
        id = "turbo_burst",
        label = "Turbo Burst",
        shortLabel = "Turbo",
        subtitle = "Parallel domain-interleaved SPN2 slot-filler for maximum speed."
    ),
    HYBRID_CDX_SPN2(
        id = "hybrid_cdx",
        label = "Hybrid CDX+SPN2",
        shortLabel = "Hybrid CDX",
        subtitle = "Instant CDX pre-check skips already-archived URLs without burning SPN2 slots."
    ),
    STEALTH_SAFE(
        id = "stealth_safe",
        label = "Stealth Safe",
        shortLabel = "Stealth",
        subtitle = "Gentle anti-WAF pacing for rate-sensitive or heavily protected websites."
    );

    companion object {
        fun fromId(raw: String?): ArchivingEngineMode =
            entries.firstOrNull { it.id == raw } ?: TURBO_BURST
    }
}

enum class BatteryPowerMode(
    val id: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String
) {
    ADAPTIVE_ECO(
        id = "adaptive_eco",
        label = "Adaptive Eco",
        shortLabel = "Eco Auto",
        subtitle = "Full speed when active or charging; coalesced low-power polling when screen is off."
    ),
    MAX_PERFORMANCE(
        id = "max_performance",
        label = "Max Speed",
        shortLabel = "Max",
        subtitle = "Continuous low-latency polling and instant slot refills even in background."
    ),
    ULTRA_SAVER(
        id = "ultra_saver",
        label = "Battery Saver",
        shortLabel = "Saver",
        subtitle = "Coalesced background cycles and minimal radio wakeups for overnight batches."
    );

    companion object {
        fun fromId(raw: String?): BatteryPowerMode =
            entries.firstOrNull { it.id == raw } ?: ADAPTIVE_ECO
    }
}

data class BatchSettings(
    val cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
    val smartAutoPace: Boolean = true,
    val isPaused: Boolean = false,
    val engineMode: ArchivingEngineMode = ArchivingEngineMode.TURBO_BURST,
    val powerMode: BatteryPowerMode = BatteryPowerMode.ADAPTIVE_ECO,
    val domainInterleaving: Boolean = true,
    val autoRetryFailedOnce: Boolean = true,
    val captureScreenshot: Boolean = false,
    val delayWbAvailability: Boolean = true,
    val captureErrorPages: Boolean = false,
    val stripTrackingParams: Boolean = false,
    val captureOutlinks: Boolean = false,
    val skipFirstArchive: Boolean = true,
    val skipRecentlyArchived: Boolean = false
) {
    companion object {
        const val MIN_COOLDOWN_SECONDS = 0
        const val MAX_COOLDOWN_SECONDS = 60
        const val DEFAULT_COOLDOWN_SECONDS = 0

        const val MIN_CONCURRENCY = 1
        const val MAX_CONCURRENCY = 25
        const val DEFAULT_MAX_CONCURRENCY = 16
    }
}
