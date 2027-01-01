package com.titan.core.vision

/**
 * Pure-Kotlin screen capture optimizer for low-RAM Android 10+ devices.
 * Handles adaptive resolution scaling, capture throttling, and perceptual
 * difference-hash (dHash) duplicate-frame detection so redundant screenshots
 * never waste RAM, battery, or AI network tokens.
 */
object ScreenCaptureOptimizer {
    data class ScaledSize(val width: Int, val height: Int)

    fun computeScaledSize(srcWidth: Int, srcHeight: Int, maxDimensionPx: Int): ScaledSize {
        if (srcWidth <= 0 || srcHeight <= 0 || maxDimensionPx <= 0) return ScaledSize(1, 1)
        val longest = maxOf(srcWidth, srcHeight)
        if (longest <= maxDimensionPx) return ScaledSize(srcWidth, srcHeight)
        val scale = maxDimensionPx.toFloat() / longest.toFloat()
        return ScaledSize(
            width = (srcWidth * scale).toInt().coerceAtLeast(1),
            height = (srcHeight * scale).toInt().coerceAtLeast(1),
        )
    }

    /**
     * Computes a compact 64-bit difference hash (dHash) from a 9x8 luma grid (72 bytes/ints).
     * Each bit indicates whether pixel[x] > pixel[x+1] on that row.
     */
    fun computeDHashFromLumaGrid(luma9x8: IntArray): Long {
        require(luma9x8.size >= 72) { "Expected at least 72 luma samples (9x8 grid)" }
        var hash = 0L
        var bit = 0
        for (row in 0 until 8) {
            val rowOffset = row * 9
            for (col in 0 until 8) {
                if (luma9x8[rowOffset + col] > luma9x8[rowOffset + col + 1]) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun isDuplicateFrame(prevHash: Long?, nextHash: Long, maxBitDiff: Int = 4): Boolean {
        if (prevHash == null) return false
        return hammingDistance(prevHash, nextHash) <= maxBitDiff
    }

    fun shouldThrottle(lastCaptureMs: Long, nowMs: Long, minIntervalMs: Long): Boolean {
        if (lastCaptureMs <= 0L || minIntervalMs <= 0L) return false
        return (nowMs - lastCaptureMs) < minIntervalMs
    }
}
