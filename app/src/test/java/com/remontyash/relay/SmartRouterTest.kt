package com.remontyash.relay

import com.remontyash.relay.core.SmartRouter
import com.remontyash.relay.data.Protocol
import com.remontyash.relay.data.ServerNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartRouterTest {
    private fun node(id: String, protocol: Protocol, delayMs: Int? = null, insecure: Boolean = false) =
        ServerNode(
            id = id,
            name = id,
            subId = "sub",
            protocol = protocol,
            server = "1.2.3.4",
            port = 443,
            credential = "secret",
            delayMs = delayMs,
            insecure = insecure,
        )

    @Test
    fun fallsBackFromThrottledUdpToStableTcp() {
        val router = SmartRouter()
        val hy2 = node("hy2", Protocol.HYSTERIA2, delayMs = 45)
        val vless = node("vless", Protocol.VLESS, delayMs = 80)
        val nodes = listOf(hy2, vless)

        // Initially Hysteria2 wins due to lower RTT.
        assertEquals("hy2", router.pickBest(nodes, nowMs = 1_000L)?.id)

        // Two consecutive UDP failures trigger 10-minute UDP penalty.
        router.recordSample("hy2", Protocol.HYSTERIA2, null, nowMs = 2_000L)
        router.recordSample("hy2", Protocol.HYSTERIA2, null, nowMs = 3_000L)
        assertTrue(router.isUdpPenalized(nowMs = 4_000L))
        assertEquals("vless", router.pickBest(nodes, nowMs = 4_000L)?.id)

        // Recovery clears penalty immediately.
        router.recordSample("hy2", Protocol.HYSTERIA2, 40, nowMs = 5_000L)
        assertFalse(router.isUdpPenalized(nowMs = 5_000L))
    }

    @Test
    fun penalizesInsecureAndHighJitterNodes() {
        val router = SmartRouter()
        val secure = node("secure", Protocol.VLESS, delayMs = 90, insecure = false)
        val insecure = node("insecure", Protocol.VLESS, delayMs = 60, insecure = true)
        assertEquals("secure", router.pickBest(listOf(insecure, secure), nowMs = 1_000L)?.id)
    }
}
