package com.titan.core.common

/**
 * Hardware-aware operating modes tuned for Android 10+ devices (including 4 GB RAM / 32 GB storage).
 * Each mode directly governs screen capture resolution, capture throttling, JPEG quality,
 * animation density, in-memory chat history, and background network activity.
 */
enum class OperatingMode(
    val displayName: String,
    val description: String,
    val maxVisionDimensionPx: Int,
    val jpegQuality: Int,
    val captureThrottleMs: Long,
    val maxChatMemory: Int,
    val orbParticleCount: Int,
    val animationsEnabled: Boolean,
    val autoMorningBrief: Boolean,
) {
    LITE(
        displayName = "Lite",
        description = "Minimal RAM, lower capture frequency, lightweight visuals, lower network usage.",
        maxVisionDimensionPx = 640,
        jpegQuality = 62,
        captureThrottleMs = 2500L,
        maxChatMemory = 50,
        orbParticleCount = 10,
        animationsEnabled = false,
        autoMorningBrief = false,
    ),
    BALANCED(
        displayName = "Balanced",
        description = "Recommended default balancing responsiveness, battery, and memory.",
        maxVisionDimensionPx = 896,
        jpegQuality = 74,
        captureThrottleMs = 1200L,
        maxChatMemory = 100,
        orbParticleCount = 20,
        animationsEnabled = true,
        autoMorningBrief = true,
    ),
    PERFORMANCE(
        displayName = "Performance",
        description = "Sharper screen understanding and faster automation when RAM & battery allow.",
        maxVisionDimensionPx = 1280,
        jpegQuality = 82,
        captureThrottleMs = 500L,
        maxChatMemory = 200,
        orbParticleCount = 36,
        animationsEnabled = true,
        autoMorningBrief = true,
    ),
    ;

    fun effectiveVisionDimension(dataSaver: Boolean): Int =
        if (dataSaver) minOf(maxVisionDimensionPx, 640) else maxVisionDimensionPx

    fun effectiveJpegQuality(dataSaver: Boolean): Int =
        if (dataSaver) minOf(jpegQuality, 55) else jpegQuality

    fun effectiveThrottleMs(dataSaver: Boolean): Long =
        if (dataSaver) maxOf(captureThrottleMs, 2500L) else captureThrottleMs

    companion object {
        fun fromStored(value: String?): OperatingMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: BALANCED

        fun recommendedForDevice(totalRamMb: Long, freeStorageMb: Long): OperatingMode = when {
            totalRamMb in 1..3600 || freeStorageMb in 1..2500 -> LITE
            totalRamMb in 3601..5500 -> BALANCED
            else -> PERFORMANCE
        }
    }
}

/**
 * Pure-Kotlin codec for storing custom per-provider API endpoint URLs in DataStore
 * without needing extra serialization dependencies.
 */
object EndpointCodec {
    fun decode(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        for (line in raw.lineSequence()) {
            val idx = line.indexOf('=')
            if (idx <= 0) continue
            val k = line.substring(0, idx).trim()
            val v = line.substring(idx + 1).trim()
            if (k.isNotBlank() && isValidEndpoint(v)) {
                result[k] = v
            }
        }
        return result
    }

    fun encode(map: Map<String, String>): String =
        map.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() && isValidEndpoint(it.value.trim()) }
            .joinToString("\n") { "${it.key.trim()}=${it.value.trim().trimEnd('/')}" }

    fun withEndpoint(raw: String, providerId: String, url: String): String {
        val current = decode(raw).toMutableMap()
        val clean = url.trim().trimEnd('/')
        if (clean.isEmpty()) current.remove(providerId)
        else if (isValidEndpoint(clean)) current[providerId] = clean
        return encode(current)
    }

    fun isValidEndpoint(url: String): Boolean {
        val lower = url.trim().lowercase()
        if (lower.isEmpty()) return false
        return lower.startsWith("https://") ||
            lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://localhost") ||
            lower.startsWith("http://100.") ||
            lower.startsWith("http://192.168.") ||
            lower.startsWith("http://10.")
    }
}
