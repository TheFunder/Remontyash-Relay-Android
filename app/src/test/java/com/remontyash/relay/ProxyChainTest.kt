package com.remontyash.relay

import com.remontyash.relay.core.CitrusConfigBuilder
import com.remontyash.relay.core.SubscriptionParser
import com.remontyash.relay.data.PerfProfile
import com.remontyash.relay.data.ProxyChain
import com.remontyash.relay.data.RoutingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyChainTest {
    @Test
    fun emitsDialerProxyChainAndGuardsCycles() {
        val entry = SubscriptionParser.parseUri("vless://11111111-2222-3333-4444-555555555555@entry.ex.com:443?security=reality&pbk=PK&sni=e.com#Entry", "G")!!
        val exit = SubscriptionParser.parseUri("trojan://pw@exit.ex.com:443?sni=x.com#Exit", "G")!!
        val third = SubscriptionParser.parseUri("ss://aes-256-gcm:pw@third.ex.com:8388#Third", "G")!!
        val nodeIds = setOf(entry.id, exit.id, third.id)

        assertNotNull(CitrusConfigBuilder.validateProxyChain("Self", entry.id, entry.id, nodeIds, emptyList()))
        assertNotNull(CitrusConfigBuilder.validateProxyChain("Missing", entry.id, "nope", nodeIds, emptyList()))
        assertNull(CitrusConfigBuilder.validateProxyChain("Double", entry.id, exit.id, nodeIds, emptyList()))

        val chain1 = ProxyChain("c1", "Entry→Exit", entry.id, exit.id)
        val chain2 = ProxyChain("c2", "Exit→Third", exit.id, third.id)
        assertNotNull(CitrusConfigBuilder.validateProxyChain("Cycle2", exit.id, entry.id, nodeIds, listOf(chain1)))
        assertNotNull(CitrusConfigBuilder.validateProxyChain("Cycle3", third.id, entry.id, nodeIds, listOf(chain1, chain2)))

        val built = CitrusConfigBuilder.buildConfig(
            selected = entry,
            allNodes = listOf(entry, exit, third),
            routing = RoutingMode.ALL_EXCEPT_RU,
            perfProfile = PerfProfile.LOW_LATENCY,
            useMrsRules = true,
            hasLocalRuMrs = true,
            proxyChains = listOf(chain1),
        )
        assertTrue(built.yaml.contains("\"dialer-proxy\":\"Entry\""))
        assertTrue(built.yaml.contains("\"name\":\"Entry→Exit\""))
        assertTrue(built.yaml.contains("keep-alive-interval: 15"))
        assertTrue(built.yaml.contains("tcp-concurrent: true"))
        assertTrue(built.yaml.contains("format: \"mrs\""))
        assertTrue(built.yaml.contains("RULE-SET,ru-direct,DIRECT"))
        assertTrue(built.yaml.contains("RULE-SET,ru-ip,DIRECT,no-resolve"))
        assertEquals(1420, CitrusConfigBuilder.tunParamsFor(PerfProfile.LOW_LATENCY).mtu)
        assertEquals(1500, CitrusConfigBuilder.tunParamsFor(PerfProfile.BALANCED).mtu)
        assertEquals(9000, CitrusConfigBuilder.tunParamsFor(PerfProfile.THROUGHPUT).mtu)

        // Fallback to GeoDB when local .mrs files are absent
        val fallback = CitrusConfigBuilder.buildConfig(
            selected = entry,
            allNodes = listOf(entry, exit),
            routing = RoutingMode.ALL_EXCEPT_RU,
            useMrsRules = true,
            hasLocalRuMrs = false,
        )
        assertFalse(fallback.yaml.contains("rule-providers:"))
        assertTrue(fallback.yaml.contains("GEOSITE,category-ru,DIRECT"))
        assertTrue(fallback.yaml.contains("GEOIP,RU,DIRECT"))
    }
}
