package com.remontyash.relay

import com.remontyash.relay.update.AppUpdater
import com.remontyash.relay.update.isNewerVersion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterVersionTest {
    @Test
    fun detectsNewerVersions() {
        assertTrue(isNewerVersion("v2.1.1", "2.1.0"))
        assertTrue(isNewerVersion("2.2.0", "2.1.9"))
        assertTrue(isNewerVersion("3.0", "2.9.9-debug"))
    }

    @Test
    fun ignoresSameOrOlder() {
        assertFalse(isNewerVersion("2.1.0", "2.1.0"))
        assertFalse(isNewerVersion("v2.0.9", "2.1.0"))
        assertFalse(isNewerVersion("2.1", "2.1.0"))
    }

    @Test
    fun validatesReleaseAssetUrls() {
        assertTrue(
            AppUpdater.isAllowedReleaseAssetUrl(
                "https://github.com/TheFunder/ASTAT-Android/releases/download/v3.3.2/ASTAT-3.3.2-release.apk"
            )
        )
        assertTrue(
            AppUpdater.isAllowedReleaseAssetUrl(
                "https://github.com/TheFunder/Remontyash-Relay-Android/releases/download/v3.0.3/ASTAT-3.0.3-release.apk"
            )
        )
        assertFalse(
            AppUpdater.isAllowedReleaseAssetUrl(
                "http://github.com/TheFunder/ASTAT-Android/releases/download/v3.3.2/app.apk"
            )
        )
        assertFalse(
            AppUpdater.isAllowedReleaseAssetUrl(
                "https://attacker.invalid/ASTAT-3.3.2-release.apk"
            )
        )
    }

    @Test
    fun parsesSha256DigestsCleanly() {
        val valid = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        org.junit.Assert.assertEquals(valid, AppUpdater.parseSha256Digest("sha256:${valid.uppercase()}"))
        org.junit.Assert.assertNull(AppUpdater.parseSha256Digest(""))
        org.junit.Assert.assertNull(AppUpdater.parseSha256Digest("md5:$valid"))
        org.junit.Assert.assertNull(AppUpdater.parseSha256Digest("sha256:short"))
    }

    @Test
    fun validatesRedirectHostsAndGeoChecksums() {
        assertTrue(AppUpdater.isAllowedRedirectUrl("https://github.com/TheFunder/ASTAT-Android/releases/latest"))
        assertTrue(AppUpdater.isAllowedRedirectUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertTrue(AppUpdater.isAllowedRedirectUrl("https://release-assets.githubusercontent.com/abc/def.apk"))
        assertFalse(AppUpdater.isAllowedRedirectUrl("http://objects.githubusercontent.com/a.apk"))
        assertFalse(AppUpdater.isAllowedRedirectUrl("https://evil.example.com/a.apk"))

        assertTrue(com.remontyash.relay.vpn.GeoDatabaseManager.isAllowedGeoUrl("https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geoip.dat"))
        assertFalse(com.remontyash.relay.vpn.GeoDatabaseManager.isAllowedGeoUrl("https://evil.invalid/geoip.dat"))
        val valid = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        org.junit.Assert.assertEquals(valid, com.remontyash.relay.vpn.GeoDatabaseManager.parseSha256SumText("$valid  geoip.dat"))
        org.junit.Assert.assertNull(com.remontyash.relay.vpn.GeoDatabaseManager.parseSha256SumText("not-a-checksum"))
        assertTrue(AppUpdater.MAX_APK_BYTES >= 400L * 1024L * 1024L)
    }
}
