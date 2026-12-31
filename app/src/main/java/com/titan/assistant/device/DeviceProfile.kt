package com.titan.assistant.device

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs

/**
 * Runtime hardware profile so Project Titan automatically tunes animations,
 * memory caches, vision bitmap scaling, and Android API guards for the user's phone
 * (e.g. vivo 1929, Android 10 / API 29, 2.7 GiB RAM).
 */
data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val totalRamMb: Long,
    val availRamMb: Long,
    val freeStorageMb: Long,
    val cpuCores: Int,
) {
    val isLowRamDevice: Boolean get() = totalRamMb in 1..4200
    val isTightStorage: Boolean get() = freeStorageMb in 1..4500
    val supportsLocalGemma2B: Boolean get() = totalRamMb >= 5800 && freeStorageMb >= 5000
    val supportsAccessibilityScreenshot: Boolean get() = sdkInt >= Build.VERSION_CODES.R
    val supportsImeEnterAction: Boolean get() = sdkInt >= Build.VERSION_CODES.R
    val isVivoFuntouch: Boolean get() = manufacturer.contains("vivo", ignoreCase = true) || manufacturer.contains("iqoo", ignoreCase = true)
    val maxVisionDimensionPx: Int get() = if (isLowRamDevice) 768 else 1280
    val maxInMemoryChatMessages: Int get() = if (isLowRamDevice) 80 else 200
    val orbParticleCount: Int get() = if (isLowRamDevice) 18 else 36

    val summaryLabel: String
        get() = "$manufacturer $model · Android $androidRelease (API $sdkInt) · ${"%.1f".format(totalRamMb / 1000.0)} GB RAM"

    val optimizationNote: String
        get() = buildString {
            if (isLowRamDevice) append("Low-RAM Saver active (lightweight Canvas orb, scaled Vision photos, capped buffers). ")
            if (!supportsAccessibilityScreenshot) append("Android 10 mode: Pilot uses fast Accessibility Node Tree (safe on API 29). ")
            if (!supportsLocalGemma2B) append("Free cloud AI keys or Demo Mode recommended on this device RAM/storage. ")
            if (isVivoFuntouch) append("Tip: On vivo FuntouchOS, enable Autostart & allow background activity if Pilot turns off.")
        }.trim().ifBlank { "Full performance profile active." }

    companion object {
        fun detect(context: Context): DeviceProfile {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
            val availMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
            val freeDiskMb = runCatching {
                val stat = StatFs(Environment.getDataDirectory().path)
                (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
            }.getOrDefault(0L)
            return DeviceProfile(
                manufacturer = Build.MANUFACTURER.orEmpty(),
                model = Build.MODEL.orEmpty(),
                androidRelease = Build.VERSION.RELEASE.orEmpty(),
                sdkInt = Build.VERSION.SDK_INT,
                totalRamMb = totalMb,
                availRamMb = availMb,
                freeStorageMb = freeDiskMb,
                cpuCores = Runtime.getRuntime().availableProcessors(),
            )
        }
    }
}
