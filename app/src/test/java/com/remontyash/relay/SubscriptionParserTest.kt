package com.remontyash.relay

import com.remontyash.relay.core.SubscriptionParser
import com.remontyash.relay.data.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class SubscriptionParserTest {
    @Test
    fun parsesVlessRealityAndXhttp() {
        val uri = "vless://11111111-2222-3333-4444-555555555555@fi.example.com:443?encryption=none&security=reality&sni=cdn.example.net&fp=chrome&pbk=AbCdEf123456&sid=a1b2&type=xhttp&path=%2Fxhttp&host=cdn.example.net&mode=auto#%F0%9F%87%AB%F0%9F%87%AE%20FI-Helsinki%20XHTTP"
        val node = SubscriptionParser.parseUri(uri, "Main")
        assertNotNull(node)
        requireNotNull(node)
        assertEquals(Protocol.VLESS, node.protocol)
        assertEquals("fi.example.com", node.server)
        assertEquals(443, node.port)
        assertEquals("FI", node.countryCode)
        assertEquals("Helsinki XHTTP", node.name)
        assertEquals("xhttp", node.transport.network)
        assertEquals("/xhttp", node.transport.path)
        assertEquals("auto", node.transport.mode)
        assertEquals("AbCdEf123456", node.reality?.publicKey)
        assertEquals("a1b2", node.reality?.shortId)
    }

    @Test
    fun parsesHysteria2Gecko() {
        val uri = "hy2://topsecret@95.217.10.20:8443/?obfs=gecko&obfs-password=geckopw&obfs-min-packet-size=120&obfs-max-packet-size=900&sni=edge.example.com&up=80&down=250&pinSHA256=DEADBEEF#DE-Frankfurt%20Gecko"
        val node = SubscriptionParser.parseUri(uri, "Gecko")
        assertNotNull(node)
        requireNotNull(node)
        assertEquals(Protocol.HYSTERIA2, node.protocol)
        assertEquals(8443, node.port)
        assertEquals("DE", node.countryCode)
        assertEquals(80, node.upMbps)
        assertEquals(250, node.downMbps)
        assertEquals("DEADBEEF", node.pinSha256)
        assertEquals("gecko", node.obfs?.kind)
        assertEquals("geckopw", node.obfs?.password)
        assertEquals(120, node.obfs?.minPacketSize)
        assertEquals(900, node.obfs?.maxPacketSize)
    }

    @Test
    fun parsesBase64AndShadowsocksVariants() {
        val b64User = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("chacha20-ietf-poly1305:my-pw".toByteArray(StandardCharsets.UTF_8))
        val sip002 = "ss://$b64User@ss1.example.com:8388#FI-SS"
        val trojan = "trojan://pw123@nl.example.org:443?sni=nl.example.org#NL-Amsterdam"
        val payload = Base64.getEncoder().encodeToString("$sip002\n$trojan\n".toByteArray(StandardCharsets.UTF_8))
        val nodes = SubscriptionParser.parsePayload(payload, "Sub")
        assertEquals(2, nodes.size)
        assertEquals(Protocol.SHADOWSOCKS, nodes[0].protocol)
        assertEquals("chacha20-ietf-poly1305", nodes[0].cipher)
        assertEquals(Protocol.TROJAN, nodes[1].protocol)
        assertEquals("NL", nodes[1].countryCode)
    }

    @Test
    fun parsesClashYamlMultilineAndInlineJson() {
        val yaml = """
            proxies:
              - name: "FI-YAML-Reality"
                type: vless
                server: fi-yaml.example.com
                port: 443
                uuid: 11111111-2222-3333-4444-555555555555
                tls: true
                servername: cdn.example.com
                network: xhttp
                reality-opts:
                  public-key: PubKey123
                  short-id: abcd
                xhttp-opts:
                  path: /xh
                  mode: auto
              - {"name":"🇩🇪 DE-Inline-Gecko","type":"hysteria2","server":"9.9.9.9","port":443,"password":"pw","obfs":"gecko","obfs-password":"gp"}
        """.trimIndent()
        val nodes = SubscriptionParser.parsePayload(yaml, "Mikan")
        assertEquals(2, nodes.size)
        assertEquals(Protocol.VLESS, nodes[0].protocol)
        assertEquals("PubKey123", nodes[0].reality?.publicKey)
        assertEquals("/xh", nodes[0].transport.path)
        assertEquals(Protocol.HYSTERIA2, nodes[1].protocol)
        assertEquals("gecko", nodes[1].obfs?.kind)
        assertNotNull(nodes[1].rawProxyConfigJson)
    }

    @Test
    fun parsesTuicWireguardAnytlsSingboxAndSkipsVmess() {
        val raw = """
            vmess://eyJhZGQiOiIxLjEuMS4xIiwicG9ydCI6NDQzfQ==
            tuic://11111111-2222-3333-4444-555555555555:pw@tuic.ex.com:8443?sni=tuic.ex.com#DE-TUIC
            wg://PRIVKEY@wg.ex.com:51820?publickey=PUBKEY&address=10.0.0.2/32&mtu=1420#FI-WG
            anytls://secret@any.ex.com:443?sni=any.ex.com#SE-AnyTLS
        """.trimIndent()
        val nodes = SubscriptionParser.parsePayload(raw, "Mixed")
        assertEquals(3, nodes.size)
        assertEquals(Protocol.TUIC, nodes[0].protocol)
        assertEquals(Protocol.WIREGUARD, nodes[1].protocol)
        assertEquals(Protocol.ANYTLS, nodes[2].protocol)

        val sbJson = """{"outbounds":[
            {"type":"vmess","tag":"skip","server":"9.9.9.9","server_port":443,"uuid":"11111111-2222-3333-4444-555555555555"},
            {"type":"vless","tag":"US-SB","server":"sb.ex.com","server_port":443,"uuid":"11111111-2222-3333-4444-555555555555","tls":{"enabled":true,"server_name":"sb.ex.com"}}
        ]}"""
        val sbNodes = SubscriptionParser.parsePayload(sbJson, "SB")
        assertEquals(1, sbNodes.size)
        assertEquals(Protocol.VLESS, sbNodes[0].protocol)
        assertNull(sbNodes[0].rawProxyConfigJson)
        assertTrue(sbNodes[0].tls)
    }

    @Test
    fun rejectsDeeplyNestedYamlBracketsWithoutStackOverflow() {
        val nested = "[".repeat(2000) + "h2" + "]".repeat(2000)
        val yaml = """
            proxies:
              - name: "Deep"
                type: vless
                server: ex.com
                port: 443
                uuid: 11111111-2222-3333-4444-555555555555
                alpn: $nested
        """.trimIndent()
        val nodes = SubscriptionParser.parsePayload(yaml, "Deep")
        assertEquals(1, nodes.size)
    }

    @Test
    fun scopesAndDeduplicatesNodeIdsAcrossSubscriptions() {
        val raw = "vless://11111111-2222-3333-4444-555555555555@bkk.ex.com:443#Таиланд%20Бангкок"
        val parsed = SubscriptionParser.parsePayload(raw, "Tmp")
        assertEquals(1, parsed.size)
        assertEquals("TH", parsed[0].countryCode)

        val scopedA = SubscriptionParser.scopeNodesToSubscription(parsed, "sub-a", "Group A")
        val scopedB = SubscriptionParser.scopeNodesToSubscription(parsed, "sub-b", "Group B")
        assertEquals(1, scopedA.size)
        assertEquals(1, scopedB.size)
        assertTrue(scopedA[0].id != scopedB[0].id)
        assertEquals("Group A", scopedA[0].group)
        assertEquals("Group B", scopedB[0].group)
    }

    @Test
    fun rejectsHttpSubscriptionAndHardensValidation() {
        val httpRes = SubscriptionParser.fetchSubscription("http://example.com/sub", "G")
        assertTrue(httpRes.isFailure)
        assertTrue(httpRes.exceptionOrNull()?.message?.contains("https://") == true)

        assertTrue(SubscriptionParser.exceedsJsonDepth("[".repeat(20) + "]".repeat(20), 16))
        assertFalse(SubscriptionParser.exceedsJsonDepth("""["[[[[[[[[[[[[[[[[[[[["]""", 16))

        assertNull(SubscriptionParser.sanitizeWebPageUrl("javascript:alert(1)"))
        assertNull(SubscriptionParser.sanitizeWebPageUrl("http://example.com"))
        assertEquals("https://example.com/panel", SubscriptionParser.sanitizeWebPageUrl("https://example.com/panel"))

        assertFalse(SubscriptionParser.isValidServerHost("127.0.0.1"))
        assertFalse(SubscriptionParser.isValidServerHost("localhost"))
        assertFalse(SubscriptionParser.isValidServerHost("169.254.169.254"))
        assertFalse(SubscriptionParser.isValidServerHost("0.0.0.0"))
        assertFalse(SubscriptionParser.isValidServerHost("::1"))
        assertFalse(SubscriptionParser.isValidServerHost("::ffff:127.0.0.1"))
        assertFalse(SubscriptionParser.isValidServerHost("::ffff:7f00:1"))
        assertFalse(SubscriptionParser.isValidServerHost("::ffff:169.254.169.254"))
        assertFalse(SubscriptionParser.isValidServerHost("::ffff:0.0.0.0"))
        assertFalse(SubscriptionParser.isValidServerHost("0:0:0:0:0:ffff:7f00:1"))
        assertTrue(SubscriptionParser.isValidServerHost("edge.example.com"))
        assertTrue(SubscriptionParser.isValidServerHost("::ffff:1.1.1.1"))

        assertTrue(SubscriptionParser.fetchSubscription("https://127.0.0.1/sub", "G").isFailure)
        assertTrue(SubscriptionParser.fetchSubscription("https://metadata.google.internal/sub", "G").isFailure)
        assertTrue(SubscriptionParser.fetchSubscription("https://[::ffff:127.0.0.1]/sub", "G").isFailure)
    }

    @Test
    fun detectsInsecureNodesAndDistinguishesCredentialsInStableId() {
        val ss1 = SubscriptionParser.parseUri("ss://rc4-md5:pw1@1.2.3.4:8388#Same", "G")!!
        val ss2 = SubscriptionParser.parseUri("ss://rc4-md5:pw2@1.2.3.4:8388#Same", "G")!!
        assertTrue(ss1.insecure)
        assertTrue(ss1.id != ss2.id)

        val socks1 = SubscriptionParser.parseUri("socks5://u1:p1@1.2.3.4:1080#Same", "G")!!
        val socks2 = SubscriptionParser.parseUri("socks5://u2:p2@1.2.3.4:1080#Same", "G")!!
        assertTrue(socks1.insecure)
        assertTrue(socks1.id != socks2.id)

        val http1 = SubscriptionParser.parseUri("http://u1:p1@1.2.3.4:8080#Same", "G")!!
        val http2 = SubscriptionParser.parseUri("http://u2:p2@1.2.3.4:8080#Same", "G")!!
        assertTrue(http1.insecure)
        assertTrue(http1.id != http2.id)

        val vlessInsecure = SubscriptionParser.parseUri(
            "vless://11111111-2222-3333-4444-555555555555@ex.com:443?security=tls&allowInsecure=1#T",
            "G",
        )!!
        assertTrue(vlessInsecure.insecure)

        val vlessSafe = SubscriptionParser.parseUri(
            "vless://11111111-2222-3333-4444-555555555555@ex.com:443?security=reality&pbk=PK&sni=ex.com#Safe",
            "G",
        )!!
        assertTrue(!vlessSafe.insecure)
    }
}
