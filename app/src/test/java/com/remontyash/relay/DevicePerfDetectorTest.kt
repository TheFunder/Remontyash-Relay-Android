package com.remontyash.relay

import com.remontyash.relay.core.DevicePerfDetector
import com.remontyash.relay.data.GraphicsQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class DevicePerfDetectorTest {
    @Test
    fun resolvesAutoTierCleanlyAcrossHardwareProfiles() {
        assertEquals(
            GraphicsQuality.HIGH,
            DevicePerfDetector.resolveTier(false, 12000L, 8, 35, false, false),
        )
        assertEquals(
            GraphicsQuality.BALANCED,
            DevicePerfDetector.resolveTier(false, 6000L, 8, 31, false, false),
        )
        assertEquals(
            GraphicsQuality.LITE,
            DevicePerfDetector.resolveTier(true, 8000L, 8, 34, false, false),
        )
        assertEquals(
            GraphicsQuality.LITE,
            DevicePerfDetector.resolveTier(false, 12000L, 8, 35, isPowerSaveMode = true, reducedMotion = false),
        )
        assertEquals(
            GraphicsQuality.LITE,
            DevicePerfDetector.resolveTier(false, 12000L, 8, 35, isPowerSaveMode = false, reducedMotion = true),
        )
        assertEquals(
            GraphicsQuality.LITE,
            DevicePerfDetector.resolveTier(false, 3000L, 4, 29, false, false),
        )
    }
}
