package com.remontyash.relay

import com.remontyash.relay.core.CitrusConfigBuilder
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
    fun sanitizerMasksExtendedCredentialsAndIpv6() {
        val raw = buildString {
            append("socks5://alice:s3cr3t@1.2.3.4:1080 ")
            append("https://bob:hpass@proxy.example.com:8443/sub ")
            append("short-id=ab12cd public-key=PUBKEY99 pre-shared-key=PSK88 auth-str=AUTH77 ")
            append("username=myuser obfs_password=OBFSPW x-hwid=deadbeef0123 ")
            append("""{"password":"jsonpw","uuid":"my-uuid-val","authorization":"Bearer abc.def.ghi"} """)
            append("authorization: Bearer headerTok123\n")
            append("public-key: YamlPubKey456\n")
            append("remote=2001:0db8:85a3:0000:0000:8a2e:0370:7334 peer=2a00:1450:4001:80b::200e ")
            append("loop=::1 link=fe80::1 time=12:34:56")
        }
        val clean = LogSanitizer.redact(raw, maskPublicIps = true)
        listOf(
            "s3cr3t", "hpass", "ab12cd", "PUBKEY99", "PSK88", "AUTH77",
            "myuser", "OBFSPW", "deadbeef0123", "jsonpw", "my-uuid-val",
            "abc.def.ghi", "headerTok123", "YamlPubKey456",
            "2001:0db8:85a3:0000:0000:8a2e:0370:7334", "2a00:1450:4001:80b::200e",
        ).forEach { secret ->
            assertFalse("Secret leaked: $secret in $clean", clean.contains(secret))
        }
        assertTrue(clean.contains("socks5://[REDACTED]"))
        assertTrue(clean.contains("https://[REDACTED]"))
        assertTrue(clean.contains("[IPv6]"))
        assertTrue(clean.contains("::1"))
        assertTrue(clean.contains("fe80::1"))
        assertTrue(clean.contains("12:34:56"))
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

    @Test
    fun customDnsUrlRejectsSsrfAndUnsafeHosts() {
        val blocked = listOf(
            "",
            "http://dns.example.com/dns-query",
            "https://user:pass@dns.example.com/dns-query",
            "https://localhost/dns-query",
            "https://localhost./dns-query",
            "https://sub.localhost/dns-query",
            "https://127.0.0.1/dns-query",
            "https://169.254.169.254/latest/meta-data",
            "https://[::1]/dns-query",
            "https://[::ffff:127.0.0.1]/dns-query",
            "https://metadata.google.internal/dns-query",
            "https://printer.local/dns-query",
            "https://dns.example.com/dns query",
            "https://dns.example.com/\ndns-query",
        )
        blocked.forEach { url ->
            assertTrue(
                "Expected blocked custom DNS URL: $url",
                CitrusConfigBuilder.validateCustomDnsUrl(url, requireHttps = true) != null,
            )
        }
        assertNull(CitrusConfigBuilder.validateCustomDnsUrl("https://dns.quad9.net/dns-query", requireHttps = true))
        assertNull(CitrusConfigBuilder.validateCustomDnsUrl("https://1.1.1.1/dns-query", requireHttps = true))
        assertNull(CitrusConfigBuilder.validateCustomDnsUrl("tls://dns.quad9.net", requireHttps = false))
    }

    @Test
    fun customRuleRejectsProcessNameTraversal() {
        assertNull(CitrusConfigBuilder.validateCustomRule("PROCESS-NAME,../bin/sh,DIRECT"))
        assertNull(CitrusConfigBuilder.validateCustomRule("PROCESS-NAME,/system/bin/sh,DIRECT"))
        assertNull(CitrusConfigBuilder.validateCustomRule("PROCESS-NAME,foo\\bar.exe,DIRECT"))
        assertEquals(
            "PROCESS-NAME,org.telegram.messenger,PROXY",
            CitrusConfigBuilder.validateCustomRule("PROCESS-NAME,org.telegram.messenger,PROXY"),
        )
    }
}
