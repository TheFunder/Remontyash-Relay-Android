package com.remontyash.relay

import com.remontyash.relay.core.CitrusConfigBuilder
import com.remontyash.relay.core.SubscriptionParser
import com.remontyash.relay.data.RoutingMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CitrusConfigBuilderTest {
    @Test
    fun buildsSmartRuBypassRulesAndGeckoProxy() {
        val node = SubscriptionParser.parseUri(
            "hysteria2://pass@1.2.3.4:443/?obfs=gecko&obfs-password=gpass&sni=test.org#FI-Gecko",
            "Main",
        )!!
        val built = CitrusConfigBuilder.buildConfig(
            selected = node,
            allNodes = listOf(node),
            routing = RoutingMode.ALL_EXCEPT_RU,
            ipv6 = false,
            bypassLan = true,
        )
        assertTrue(built.yaml.contains("GEOSITE,category-ru,DIRECT"))
        assertTrue(built.yaml.contains("GEOIP,RU,DIRECT"))
        assertTrue(built.yaml.contains("MATCH,PROXY"))
        assertTrue(built.yaml.contains("IP-CIDR6,::/0,REJECT,no-resolve"))
        assertTrue(built.yaml.contains("respect-rules: true"))
        assertTrue(built.yaml.contains("\"obfs\":\"gecko\""))
        assertTrue(built.yaml.contains("\"obfs-password\":\"gpass\""))
        assertFalse(built.yaml.contains("\ntun:\n"))
        assertFalse(built.yaml.contains("- 77.88.8.8"))
    }

    @Test
    fun buildsGlobalAndOnlyRuConfigs() {
        val node = SubscriptionParser.parseUri(
            "vless://11111111-2222-3333-4444-555555555555@5.6.7.8:443?security=reality&pbk=PK&sid=SID&sni=ex.com&type=xhttp&path=/api#RU-Tunnel",
            "G",
        )!!
        val global = CitrusConfigBuilder.buildConfig(node, listOf(node), RoutingMode.GLOBAL)
        assertFalse(global.yaml.contains("GEOSITE,category-ru"))
        assertFalse(global.yaml.contains("geosite:category-ru"))
        assertFalse(global.yaml.contains("fallback:"))
        assertTrue(global.yaml.contains("MATCH,PROXY"))

        val onlyRu = CitrusConfigBuilder.buildConfig(node, listOf(node), RoutingMode.ONLY_RU)
        assertTrue(onlyRu.yaml.contains("GEOSITE,category-ru,PROXY"))
        assertFalse(onlyRu.yaml.contains("\"geosite:category-ru\":"))
        assertTrue(onlyRu.yaml.contains("GEOIP,RU,PROXY"))
        assertTrue(onlyRu.yaml.contains("MATCH,DIRECT"))
        assertTrue(onlyRu.yaml.contains("\"network\":\"xhttp\""))
        assertTrue(onlyRu.yaml.contains("\"path\":\"/api\""))
    }

    @Test
    fun filtersRawProxyAllowlistAndRenamesReservedNames() {
        val rawNode = SubscriptionParser.parseUri("ss://aes-256-gcm:pw@1.1.1.1:8388#PROXY", "G")!!
            .copy(
                name = "PROXY",
                rawProxyConfigJson = """{"name":"PROXY","type":"ss","server":"1.1.1.1","port":8388,"cipher":"aes-256-gcm","password":"pw","dialer-proxy":"DIRECT","interface-name":"wlan0","routing-mark":99,"plugin":"evil","ca-str":"CERT"}""",
            )
        val built = CitrusConfigBuilder.buildConfig(rawNode, listOf(rawNode), RoutingMode.ALL_EXCEPT_RU)
        assertTrue(built.selectedProxyName == "PROXY #2")
        assertFalse(built.yaml.contains("dialer-proxy"))
        assertFalse(built.yaml.contains("interface-name"))
        assertFalse(built.yaml.contains("routing-mark"))
        assertFalse(built.yaml.contains("plugin"))
        assertFalse(built.yaml.contains("ca-str"))
        assertTrue(built.yaml.contains("\"geosite:category-ru\":"))
    }
}
