package com.remontyash.relay.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.remontyash.relay.data.GraphicsQuality

/**
 * Resolves [GraphicsQuality.AUTO] to a concrete tier ([GraphicsQuality.HIGH],
 * [GraphicsQuality.BALANCED], or [GraphicsQuality.LITE]) without exposing
 * device model or OS strings to the UI.
 */
object DevicePerfDetector {
    fun resolveTier(
        isLowRamDevice: Boolean,
        totalMemMb: Long,
        cpuCores: Int,
        sdkInt: Int,
        isPowerSaveMode: Boolean,
        reducedMotion: Boolean,
    ): GraphicsQuality {
        if (isLowRamDevice || reducedMotion || isPowerSaveMode) {
            return GraphicsQuality.LITE
        }
        if (totalMemMb in 1L..3500L || cpuCores in 1..4 || sdkInt < 28) {
            return GraphicsQuality.LITE
        }
        var score = 0
        when {
            totalMemMb >= 7500L -> score += 3
            totalMemMb >= 5200L -> score += 2
            else -> score += 1
        }
        when {
            cpuCores >= 8 -> score += 2
            cpuCores >= 6 -> score += 1
        }
        if (sdkInt >= 33) {
            score += 2
        } else if (sdkInt >= 31) {
            score += 1
        }
        return when {
            score >= 6 -> GraphicsQuality.HIGH
            score >= 3 -> GraphicsQuality.BALANCED
            else -> GraphicsQuality.LITE
        }
    }

    fun detect(context: Context): GraphicsQuality {
        val app = context.applicationContext
        val am = app.getSystemService(ActivityManager::class.java)
        val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val totalMemMb = runCatching {
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info.totalMem / (1024L * 1024L)
        }.getOrDefault(0L)
        val cpuCores = runCatching { Runtime.getRuntime().availableProcessors() }.getOrDefault(4)
        val pm = app.getSystemService(PowerManager::class.java)
        val powerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
        val reducedMotion = runCatching {
            val scale = Settings.Global.getFloat(
                app.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale == 0f
        }.getOrDefault(false)

        return resolveTier(
            isLowRamDevice = isLowRam,
            totalMemMb = totalMemMb,
            cpuCores = cpuCores,
            sdkInt = Build.VERSION.SDK_INT,
            isPowerSaveMode = powerSave,
            reducedMotion = reducedMotion,
        )
    }

    fun effectiveQuality(requested: GraphicsQuality, context: Context): GraphicsQuality =
        if (requested == GraphicsQuality.AUTO) detect(context) else requested
}
