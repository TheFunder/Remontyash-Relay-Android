package com.remontyash.relay.core

import com.remontyash.relay.data.Protocol
import com.remontyash.relay.data.ServerNode
import kotlin.math.abs

/**
 * Pure Kotlin EWMA Smart Router with automatic QUIC/UDP -> TCP fallback.
 * Zero ML model bloat, deterministic low-overhead ranking matching the desktop core.
 */
class SmartRouter {
    private data class NodeHealth(
        var ewmaRttMs: Double = 150.0,
        var jitterMs: Double = 0.0,
        var successes: Int = 0,
        var failures: Int = 0,
        var failStreak: Int = 0,
        var udpThrottledUntilMs: Long = 0L,
    )

    private val stats = HashMap<String, NodeHealth>()
    private var globalUdpPenaltyUntilMs: Long = 0L
    private var udpFailWindow: Int = 0

    fun recordSample(nodeId: String, protocol: Protocol, delayMs: Int?, nowMs: Long = System.currentTimeMillis()) {
        val entry = stats.getOrPut(nodeId) { NodeHealth() }
        if (delayMs != null && delayMs > 0) {
            val r = delayMs.toDouble()
            if (entry.successes == 0) {
                entry.ewmaRttMs = r
                entry.jitterMs = 0.0
            } else {
                val delta = abs(r - entry.ewmaRttMs)
                entry.jitterMs = entry.jitterMs * 0.7 + delta * 0.3
                entry.ewmaRttMs = entry.ewmaRttMs * 0.65 + r * 0.35
            }
            entry.successes++
            entry.failStreak = 0
            if (isUdpProtocol(protocol)) {
                udpFailWindow = 0
                entry.udpThrottledUntilMs = 0L
                globalUdpPenaltyUntilMs = 0L
            }
        } else {
            entry.failures++
            entry.failStreak++
            if (isUdpProtocol(protocol)) {
                udpFailWindow++
                if (entry.failStreak >= 2) {
                    entry.udpThrottledUntilMs = nowMs + TEN_MINUTES_MS
                }
                if (udpFailWindow >= 2) {
                    globalUdpPenaltyUntilMs = nowMs + TEN_MINUTES_MS
                }
            }
        }
    }

    fun isUdpPenalized(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < globalUdpPenaltyUntilMs

    fun score(node: ServerNode, nowMs: Long = System.currentTimeMillis()): Double {
        val h = stats[node.id]
        val baseRtt = when {
            h != null && h.successes > 0 -> h.ewmaRttMs
            node.delayMs != null && node.delayMs > 0 -> node.delayMs.toDouble()
            else -> 1800.0
        }
        val jitter = h?.jitterMs ?: 0.0
        val total = (h?.successes ?: 0) + (h?.failures ?: 0)
        val lossRate = if (total > 0) (h?.failures ?: 0).toDouble() / total.toDouble() else 0.0
        val streak = (h?.failStreak ?: 0).toDouble()
        val udpPenalty = if (isUdpProtocol(node.protocol) &&
            (isUdpPenalized(nowMs) || (h?.udpThrottledUntilMs ?: 0L) > nowMs)
        ) {
            850.0
        } else {
            0.0
        }
        val insecurePenalty = if (node.insecure) 120.0 else 0.0
        return 0.55 * baseRtt + 0.30 * jitter + lossRate * 900.0 + streak * 450.0 + udpPenalty + insecurePenalty
    }

    fun pickBest(
        nodes: List<ServerNode>,
        excludeId: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): ServerNode? = nodes
        .filter { excludeId == null || it.id != excludeId }
        .minByOrNull { score(it, nowMs) }

    companion object {
        private const val TEN_MINUTES_MS = 10L * 60L * 1000L

        fun isUdpProtocol(protocol: Protocol): Boolean =
            protocol == Protocol.HYSTERIA2 || protocol == Protocol.TUIC || protocol == Protocol.WIREGUARD
    }
}
