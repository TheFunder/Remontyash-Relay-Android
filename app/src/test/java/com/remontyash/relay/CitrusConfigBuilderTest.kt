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
        assertTrue(built.yaml.contains("https://common.dot.dns.yandex.net/dns-query"))
    }

    @Test
    fun supportsV340SecurityDnsAutoFastestRulesAndEscaping() {
        val node1 = SubscriptionParser.parseUri(
            "vless://11111111-2222-3333-4444-555555555555@5.6.7.8:443?security=tls&sni=ex.com&allowInsecure=1#Node\u0007One",
            "G",
        )!!
        val node2 = SubscriptionParser.parseUri(
            "trojan://pw@9.9.9.9:443?sni=t.com#AUTO",
            "G",
        )!!
        val built = CitrusConfigBuilder.buildConfig(
            selected = node1,
            allNodes = listOf(node1, node2),
            routing = RoutingMode.ALL_EXCEPT_RU,
            ipv6 = true,
            bypassLan = true,
            rejectInsecureTls = true,
            dnsPreset = "cloudflare",
            fakeIpEnabled = false,
            clientFingerprint = "firefox",
            autoFastestEnabled = true,
            adblockEnabled = true,
            customRules = listOf(
                "DOMAIN-SUFFIX,example.com,DIRECT",
                "IP-CIDR,198.51.100.0/24,PROXY,no-resolve",
                "BAD_TYPE,evil.com,DROP",
                "DOMAIN,bad\"quote.com,DIRECT",
            ),
        )
        assertTrue(built.yaml.contains("unified-delay: true"))
        assertTrue(built.yaml.contains("geodata-loader: \"memconservative\""))
        assertTrue(built.yaml.contains("global-client-fingerprint: \"firefox\""))
        assertTrue(built.yaml.contains("enhanced-mode: \"redir-host\""))
        assertTrue(built.yaml.contains("https://1.1.1.1/dns-query"))
        assertTrue(built.yaml.contains("GEOSITE,category-ads-all,REJECT"))
        assertTrue(built.yaml.contains("DOMAIN-SUFFIX,example.com,DIRECT"))
        assertTrue(built.yaml.contains("IP-CIDR,198.51.100.0/24,PROXY,no-resolve"))
        assertFalse(built.yaml.contains("BAD_TYPE"))
        assertFalse(built.yaml.contains("bad\"quote"))
        assertTrue(built.yaml.contains("IP-CIDR6,fc00::/7,DIRECT,no-resolve"))
        assertTrue(built.yaml.contains("IP-CIDR6,fe80::/10,DIRECT,no-resolve"))
        assertTrue(built.yaml.contains("IP-CIDR6,::1/128,DIRECT,no-resolve"))
        assertTrue(built.yaml.contains("\"name\":\"AUTO\""))
        assertTrue(built.yaml.contains("\"type\":\"url-test\""))
        assertTrue(built.nodeIdToProxyName[node2.id] == "AUTO #2")
        assertTrue(built.yaml.contains("\\u0007"))
        assertTrue(CitrusConfigBuilder.yamlScalar("A\u0007\u0085\u2028\u2029\nB") == "\"A\\u0007\\u0085\\u2028\\u2029\\nB\"")
        assertFalse(built.yaml.contains("\"skip-cert-verify\":true"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptySupportedProxyGroupWhenOnlyVmessPresent() {
        val vmessNode = SubscriptionParser.parseUri("ss://aes-256-gcm:pw@1.1.1.1:8388#V", "G")!!
            .copy(rawProxyConfigJson = """{"name":"V","type":"vmess","server":"1.1.1.1","port":443}""")
        CitrusConfigBuilder.buildConfig(vmessNode, listOf(vmessNode), RoutingMode.GLOBAL)
    }
}
