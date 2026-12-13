package com.remontyash.relay

import com.remontyash.relay.core.PulseEngine
import com.remontyash.relay.core.PulseSample
import com.remontyash.relay.core.ServiceCheck
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.ui.components.isVersionBefore320
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PulseEngineTest {
    private fun svc(id: String, label: String, cat: String, ok: Boolean, ms: Int?): ServiceCheck =
        ServiceCheck(id, label, cat, ok, ms, if (ok) "HTTP 204" else "Таймаут")

    private fun sample(mode: String, isRu: Boolean, ping: Int, down: Double, globalOk: Boolean, ruOk: Boolean) =
        PulseSample(
            timestampEpoch = 1_700_000_000L,
            modeLabel = mode,
            countryCode = if (isRu) "RU" else "SE",
            isp = "TestISP 8.8.8.8",
            isRu = isRu,
            pingMs = ping,
            jitterMs = 5,
            packetLossPct = 0,
            downloadMbps = down,
            uploadMbps = down * 0.5,
            services = listOf(
                svc("gosuslugi", "Госуслуги", "ru", ruOk, if (ruOk) 25 else null),
                svc("yandex", "Яндекс", "ru", ruOk, if (ruOk) 18 else null),
                svc("vk", "VK", "ru", ruOk, if (ruOk) 22 else null),
                svc("youtube", "YouTube", "global", globalOk, if (globalOk) 45 else null),
                svc("discord", "Discord", "global", globalOk, if (globalOk) 48 else null),
                svc("github", "GitHub", "global", globalOk, if (globalOk) 52 else null),
                svc("telegram", "Telegram", "global", globalOk, if (globalOk) 42 else null),
            ),
        )

    @Test
    fun scoresOptimalTunnelHighAndFindsUnlockedServices() {
        val base = sample("Прямой канал", true, 18, 100.0, globalOk = false, ruOk = true)
        val active = sample("TUN Mode (SE)", false, 44, 86.0, globalOk = true, ruOk = true)
        val verdict = PulseEngine.computeVerdict(base, active, RoutingMode.ALL_EXCEPT_RU)

        assertTrue("Expected score >= 8.5, got ${verdict.score}", verdict.score >= 8.5)
        assertEquals("Отлично", verdict.grade)
        assertTrue(verdict.ruDirectOk)
        assertEquals(4, verdict.unlockedServices.size)
        assertFalse(active.services.any { it.id == "sber" })
        assertFalse(verdict.hints.any { it.actionKind == "switch_node" })
        assertTrue(verdict.hints.any { it.actionKind == "copy_report" })
    }

    @Test
    fun emitsSwitchNodeHintOnSevereDegradation() {
        val base = sample("Прямой канал", true, 16, 120.0, globalOk = false, ruOk = true)
        val active = sample("TUN Mode (Slow)", false, 230, 18.0, globalOk = true, ruOk = true)
        val verdict = PulseEngine.computeVerdict(base, active, RoutingMode.ALL_EXCEPT_RU)

        assertTrue(verdict.score < 7.5)
        assertTrue(verdict.hints.any { it.actionKind == "switch_node" })
    }

    @Test
    fun emitsEnableSmartRuHintAndRedactsReportIps() {
        val base = sample("Прямой канал", true, 18, 90.0, globalOk = false, ruOk = true)
        val active = sample("TUN Mode (vless://secret-uuid@1.2.3.4:443#N)", false, 52, 82.0, globalOk = true, ruOk = false)
        val verdict = PulseEngine.computeVerdict(base, active, RoutingMode.GLOBAL)

        assertFalse(verdict.ruDirectOk)
        assertTrue(verdict.hints.any { it.actionKind == "enable_smart_ru" })
        assertFalse(verdict.anonymizedReport.contains("secret-uuid"))
        assertFalse(verdict.anonymizedReport.contains("1.2.3.4"))
    }

    @Test
    fun baselineNullDoesNotPenalizeNormalRuLatency() {
        val ru180 = sample("TUN Mode (SE)", true, 55, 80.0, globalOk = true, ruOk = true).let { s ->
            s.copy(
                services = s.services.map {
                    if (it.category == "ru") it.copy(latencyMs = 180) else it
                }
            )
        }
        val verdictOk = PulseEngine.computeVerdict(null, ru180, RoutingMode.ALL_EXCEPT_RU)
        assertTrue(verdictOk.ruDirectOk)

        val ru450 = ru180.let { s ->
            s.copy(
                services = s.services.map {
                    if (it.category == "ru") it.copy(latencyMs = 450) else it
                }
            )
        }
        val verdictSlow = PulseEngine.computeVerdict(null, ru450, RoutingMode.ALL_EXCEPT_RU)
        assertFalse(verdictSlow.ruDirectOk)
    }

    @Test
    fun detectsPre320VersionsCleanly() {
        assertFalse(isVersionBefore320(null))
        assertTrue(isVersionBefore320("2.1.2"))
        assertTrue(isVersionBefore320("v2.0.3-alpha"))
        assertTrue(isVersionBefore320("3.0.3"))
        assertTrue(isVersionBefore320("3.1.0"))
        assertFalse(isVersionBefore320("v3.2.0"))
    }
}
