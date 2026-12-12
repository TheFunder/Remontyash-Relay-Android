package com.remontyash.relay

import com.remontyash.relay.core.LogSanitizer
import com.remontyash.relay.core.SubscriptionParser
import com.remontyash.relay.data.SplitTunnelMode
import com.remontyash.relay.vpn.SplitTunnelingConfig
import com.remontyash.relay.vpn.SplitTunnelingManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAuditTest {
    @Test
    fun sanitizerMasksSecretsAndPublicIpsButPreservesPrivateRanges() {
        val raw = "Dial vless://11111111-2222-3333-4444-555555555555@8.8.8.8:443?pbk=secretkey#SE password=pass123 Bearer tok999 local=192.168.1.10 fake=198.18.0.5"
        val clean = LogSanitizer.redact(raw, maskPublicIps = true)
        assertFalse(clean.contains("11111111-2222-3333-4444-555555555555"))
        assertFalse(clean.contains("8.8.8.8"))
        assertFalse(clean.contains("pass123"))
        assertFalse(clean.contains("tok999"))
        assertTrue(clean.contains("vless://[REDACTED]"))
        assertTrue(clean.contains("192.168.1.10"))
        assertTrue(clean.contains("198.18.0.5"))
    }

    @Test
    fun parserRejectsInvalidPortsAndHandlesDeepNesting() {
        assertNull(
            SubscriptionParser.parseUri(
                "vless://11111111-2222-3333-4444-555555555555@example.com:0#BadPort",
                "G",
            )
        )
        assertNull(
            SubscriptionParser.parseUri(
                "vless://11111111-2222-3333-4444-555555555555@bad%20host:443#BadHost",
                "G",
            )
        )
        val deepJson = "[".repeat(64) + "1" + "]".repeat(64)
        assertTrue(SubscriptionParser.parsePayload(deepJson, "Deep").isEmpty())
    }

    @Test
    fun splitTunnelingExcludesOwnPackage() {
        val cfg = SplitTunnelingConfig(
            mode = SplitTunnelMode.ALLOW_LIST,
            packages = setOf("com.remontyash.relay", "org.telegram.messenger"),
        )
        val clean = SplitTunnelingManager.withoutOwnPackage(cfg, "com.remontyash.relay")
        assertEquals(setOf("org.telegram.messenger"), clean.packages)
    }
}
