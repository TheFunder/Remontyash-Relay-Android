package com.remontyash.relay

import com.remontyash.relay.update.AppUpdater
import com.remontyash.relay.update.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AbiAssetSelectorTest {
    private fun info(name: String) = name to UpdateInfo(
        version = "4.0.0",
        url = "https://github.com/TheFunder/ASTAT-Android/releases/download/v4.0.0/$name",
        size = 1000L,
        sha256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
    )

    @Test
    fun picksExactAbiSplitThenUniversalThenGeneric() {
        val assets = listOf(
            info("ASTAT-4.0.0-armeabi-v7a-release.apk"),
            info("ASTAT-4.0.0-x86_64-release.apk"),
            info("ASTAT-4.0.0-arm64-v8a-release.apk"),
            info("ASTAT-4.0.0-universal-release.apk"),
        )
        assertEquals("ASTAT-4.0.0-arm64-v8a-release.apk", AppUpdater.selectBestApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))?.first)
        assertEquals("ASTAT-4.0.0-x86_64-release.apk", AppUpdater.selectBestApkAsset(assets, listOf("x86_64"))?.first)
        assertEquals("ASTAT-4.0.0-armeabi-v7a-release.apk", AppUpdater.selectBestApkAsset(assets, listOf("armeabi-v7a"))?.first)
        assertEquals("ASTAT-4.0.0-universal-release.apk", AppUpdater.selectBestApkAsset(assets, listOf("mips"))?.first)
    }

    @Test
    fun fallsBackToGenericOrNullWhenOnlyForeignAbiExists() {
        assertEquals(
            "ASTAT-4.0.0-release.apk",
            AppUpdater.selectBestApkAsset(listOf(info("ASTAT-4.0.0-release.apk")), listOf("arm64-v8a"))?.first,
        )
        assertNull(
            AppUpdater.selectBestApkAsset(listOf(info("ASTAT-4.0.0-x86_64-release.apk")), listOf("arm64-v8a")),
        )
    }
}
