package com.remontyash.relay.core

import com.remontyash.relay.data.RoutingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PulseStage {
    IDLE,
    RUNNING_BASELINE,
    SWITCHING_TO_ACTIVE,
    RUNNING_ACTIVE,
    COMPLETED,
    ERROR,
}

data class ServiceCheck(
    val id: String,
    val label: String,
    val category: String,
    val reachable: Boolean,
    val latencyMs: Int?,
    val detail: String,
)

data class PulseSample(
    val timestampEpoch: Long,
    val modeLabel: String,
    val countryCode: String?,
    val isp: String?,
    val isRu: Boolean,
    val pingMs: Int?,
    val jitterMs: Int?,
    val packetLossPct: Int,
    val downloadMbps: Double?,
    val uploadMbps: Double?,
    val services: List<ServiceCheck>,
)

data class PulseActionHint(
    val id: String,
    val label: String,
    val actionKind: String,
)

data class PulseVerdict(
    val score: Double,
    val grade: String,
    val headline: String,
    val summary: String,
    val speedDeltaPct: Int?,
    val pingDeltaMs: Int?,
    val unlockedServices: List<String>,
    val ruDirectOk: Boolean,
    val findings: List<String>,
    val hints: List<PulseActionHint>,
    val anonymizedReport: String,
)

data class PulseState(
    val stage: PulseStage = PulseStage.IDLE,
    val progressPct: Int = 0,
    val currentStep: String = "",
    val errorMessage: String? = null,
    val baseline: PulseSample? = null,
    val active: PulseSample? = null,
    val verdict: PulseVerdict? = null,
)

object PulseEngine {
    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(4500, TimeUnit.MILLISECONDS)
            .writeTimeout(3500, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun runSample(
        modeLabel: String,
        isBaseline: Boolean,
        onProgress: (Int, String) -> Unit,
    ): PulseSample = withContext(Dispatchers.IO) {
        onProgress(12, "Определение маршрута и провайдера...")
        val (countryCode, isp) = detectGeoIsp()
        val isRu = countryCode == "RU"

        onProgress(32, "Замер пинга, джиттера и потерь пакетов...")
        val (pingMs, jitterMs, lossPct) = measurePingJitterLoss(isBaseline, isRu)

        onProgress(56, "Замер скорости загрузки и отдачи...")
        val downloadMbps = measureDownloadMbps(isBaseline, isRu)
        val uploadMbps = measureUploadMbps()

        onProgress(82, "Проверка доступности сервисов РФ и Global...")
        val services = checkAllServices()
        onProgress(96, "Формирование отчёта...")

        PulseSample(
            timestampEpoch = System.currentTimeMillis() / 1000L,
            modeLabel = modeLabel,
            countryCode = countryCode,
            isp = isp,
            isRu = isRu,
            pingMs = pingMs,
            jitterMs = jitterMs,
            packetLossPct = lossPct,
            downloadMbps = downloadMbps,
            uploadMbps = uploadMbps,
            services = services,
        )
    }

    private fun detectGeoIsp(): Pair<String?, String?> {
        runCatching {
            val req = Request.Builder()
                .url("https://ipwho.is/")
                .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val cc = obj.optString("country_code").trim().uppercase(Locale.ROOT).ifBlank { null }
                    val conn = obj.optJSONObject("connection")
                    val ispRaw = (conn?.optString("isp")?.ifBlank { null }
                        ?: conn?.optString("org")?.ifBlank { null })
                        ?.trim()
                    val isp = ispRaw?.let { LogSanitizer.redact(it, maskPublicIps = true) }
                    if (cc != null || isp != null) return cc to isp
                }
            }
        }
        runCatching {
            val req = Request.Builder()
                .url("https://api.ip.sb/geoip")
                .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val cc = obj.optString("country_code").trim().uppercase(Locale.ROOT).ifBlank { null }
                    val ispRaw = (obj.optString("isp").ifBlank { null }
                        ?: obj.optString("organization").ifBlank { null })
                        ?.trim()
                    val isp = ispRaw?.let { LogSanitizer.redact(it, maskPublicIps = true) }
                    return cc to isp
                }
            }
        }
        return null to null
    }

    private suspend fun measurePingJitterLoss(
        isBaseline: Boolean,
        isRu: Boolean,
    ): Triple<Int?, Int?, Int> {
        val probes = 5
        val samples = mutableListOf<Int>()
        var losses = 0
        val url = if (isBaseline && isRu) "https://ya.ru/generate_204" else "https://cp.cloudflare.com/generate_204"

        for (i in 0 until probes) {
            val start = System.nanoTime()
            val ok = if (isBaseline && isRu) {
                runCatching {
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress("ya.ru", 443), 2000)
                    }
                    true
                }.getOrDefault(false)
            } else {
                runCatching {
                    val req = Request.Builder().url(url).head().build()
                    probeClient.newCall(req).execute().use { it.code < 500 }
                }.getOrDefault(false)
            }
            if (ok) {
                val ms = ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
                samples += ms
            } else {
                losses += 1
            }
            if (i + 1 < probes) delay(80L)
        }

        val lossPct = (losses * 100) / probes
        if (samples.isEmpty()) return Triple(null, null, lossPct)
        val avg = (samples.sum().toDouble() / samples.size).roundToInt()
        val jitter = if (samples.size >= 2) {
            var diffs = 0
            for (i in 0 until samples.size - 1) {
                diffs += abs(samples[i] - samples[i + 1])
            }
            diffs / (samples.size - 1)
        } else 0
        return Triple(avg, jitter, lossPct)
    }

    private fun downloadOnce(url: String): Double? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
            .build()
        val start = System.nanoTime()
        probeClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val stream = resp.body?.byteStream() ?: return@runCatching null
            val buf = ByteArray(16 * 1024)
            var total = 0L
            val maxDurNs = 3_400_000_000L
            val maxBytes = 3L * 1024L * 1024L
            while (System.nanoTime() - start < maxDurNs && total < maxBytes) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
            }
            if (total < 16_384L) return@runCatching null
            val secs = ((System.nanoTime() - start) / 1_000_000_000.0).coerceAtLeast(0.08)
            val mbps = (total * 8.0) / (secs * 1_000_000.0)
            (mbps * 10.0).roundToInt() / 10.0
        }
    }.getOrNull()

    private fun measureDownloadMbps(isBaseline: Boolean, isRu: Boolean): Double? {
        return if (isBaseline && isRu) {
            downloadOnce("https://mirror.yandex.ru/debian/ls-lR.gz")
                ?: downloadOnce("https://speed.cloudflare.com/__down?bytes=3000000")
        } else {
            downloadOnce("https://speed.cloudflare.com/__down?bytes=3000000")
                ?: downloadOnce("https://mirror.yandex.ru/debian/ls-lR.gz")
        }
    }

    private fun uploadOnce(url: String): Double? = runCatching {
        val payload = ByteArray(512 * 1024) { 'A'.code.toByte() }
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/octet-stream".toMediaType()))
            .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
            .build()
        val start = System.nanoTime()
        probeClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val secs = ((System.nanoTime() - start) / 1_000_000_000.0).coerceAtLeast(0.05)
            val mbps = (payload.size * 8.0) / (secs * 1_000_000.0)
            (mbps * 10.0).roundToInt() / 10.0
        }
    }.getOrNull()

    private fun measureUploadMbps(): Double? =
        uploadOnce("https://speed.cloudflare.com/__up") ?: uploadOnce("https://httpbin.org/post")

    private fun checkHttpService(id: String, label: String, cat: String, url: String): ServiceCheck {
        val start = System.nanoTime()
        return try {
            val req = Request.Builder().url(url).get().build()
            probeClient.newCall(req).execute().use { resp ->
                val ok = resp.code < 500
                val ms = ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
                ServiceCheck(
                    id = id,
                    label = label,
                    category = cat,
                    reachable = ok,
                    latencyMs = if (ok) ms else null,
                    detail = "HTTP ${resp.code}",
                )
            }
        } catch (_: Exception) {
            ServiceCheck(
                id = id,
                label = label,
                category = cat,
                reachable = false,
                latencyMs = null,
                detail = "Недоступно",
            )
        }
    }

    private suspend fun checkAllServices(): List<ServiceCheck> = coroutineScope {
        listOf(
            async { checkHttpService("gosuslugi", "Госуслуги", "ru", "https://www.gosuslugi.ru/") },
            async { checkHttpService("sber", "Сбербанк", "ru", "https://www.sberbank.ru/") },
            async { checkHttpService("yandex", "Яндекс", "ru", "https://ya.ru/generate_204") },
            async { checkHttpService("youtube", "YouTube", "global", "https://www.youtube.com/generate_204") },
            async { checkHttpService("discord", "Discord", "global", "https://discord.com/api/v10/gateway") },
            async { checkHttpService("github", "GitHub", "global", "https://api.github.com/") },
            async { checkTelegram() },
        ).map { it.await() }
    }

    private fun checkTelegram(): ServiceCheck {
        val web = checkHttpService("telegram", "Telegram", "global", "https://core.telegram.org/")
        if (web.reachable) return web
        val start = System.nanoTime()
        val dcOk = runCatching {
            Socket().use { s -> s.connect(InetSocketAddress("149.154.167.50", 443), 2500) }
            true
        }.getOrDefault(false)
        return if (dcOk) {
            val ms = ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            ServiceCheck("telegram", "Telegram", "global", true, ms, "DC2 TCP ok")
        } else {
            web
        }
    }

    fun computeVerdict(
        baseline: PulseSample?,
        active: PulseSample,
        routingMode: RoutingMode,
    ): PulseVerdict {
        val globalTotal = active.services.count { it.category == "global" }
        val globalOk = active.services.count { it.category == "global" && it.reachable }
        val ruTotal = active.services.count { it.category == "ru" }
        val ruOk = active.services.count { it.category == "ru" && it.reachable }

        val unlocked = active.services
            .filter { it.category == "global" && it.reachable }
            .filter { s ->
                val baseSvc = baseline?.services?.firstOrNull { it.id == s.id }
                baseSvc == null || !baseSvc.reachable
            }
            .map { it.label }

        val unlockScore = if (globalTotal > 0) 4.0 * (globalOk.toDouble() / globalTotal) else 4.0

        val baseDown = baseline?.downloadMbps
        val actDown = active.downloadMbps
        val speedDeltaPct = if (baseDown != null && baseDown > 0.5 && actDown != null) {
            (((actDown - baseDown) / baseDown) * 100.0).roundToInt()
        } else null

        val speedScore = when {
            baseDown != null && baseDown > 0.5 && actDown != null -> {
                val ratio = (actDown / baseDown).coerceIn(0.0, 1.2)
                when {
                    ratio >= 0.80 -> 2.5
                    ratio >= 0.50 -> 1.5 + ((ratio - 0.50) / 0.30) * 1.0
                    else -> (ratio / 0.50) * 1.5
                }
            }
            actDown != null -> (actDown / 25.0).coerceIn(0.25, 1.0) * 2.5
            else -> 1.0
        }

        val pingDeltaMs = if (baseline?.pingMs != null && active.pingMs != null) {
            active.pingMs - baseline.pingMs
        } else null

        var latencyScore = 2.0
        if (pingDeltaMs != null) {
            if (pingDeltaMs > 40) {
                latencyScore -= ((pingDeltaMs - 40) / 140.0).coerceAtMost(1.0)
            }
        } else if (active.pingMs != null) {
            if (active.pingMs > 140) {
                latencyScore -= ((active.pingMs - 140) / 180.0).coerceAtMost(0.8)
            }
        } else {
            latencyScore -= 1.0
        }
        if ((active.jitterMs ?: 0) > 35) latencyScore -= 0.4
        if (active.packetLossPct > 0) {
            latencyScore -= (active.packetLossPct / 40.0).coerceAtMost(0.8)
        }
        latencyScore = latencyScore.coerceIn(0.0, 2.0)

        fun avgCatLatency(sample: PulseSample?, cat: String): Int? {
            val list = sample?.services?.filter { it.category == cat && it.reachable }?.mapNotNull { it.latencyMs }
            return if (list.isNullOrEmpty()) null else (list.sum() / list.size)
        }

        val ruInRu = baseline?.isRu == true || active.isRu
        val ruJump = ((avgCatLatency(active, "ru") ?: 0) - (avgCatLatency(baseline, "ru") ?: 0)).coerceAtLeast(0)
        val ruDirectOk = if (!ruInRu) true else (ruTotal > 0 && ruOk == ruTotal && ruJump <= 120)
        val ruScore = if (!ruInRu) {
            1.5
        } else if (ruTotal > 0) {
            val baseRu = 1.5 * (ruOk.toDouble() / ruTotal)
            if (ruJump > 120) (baseRu - 0.5).coerceAtLeast(0.0) else baseRu
        } else 1.5

        val score = (((unlockScore + speedScore + latencyScore + ruScore).coerceIn(0.0, 10.0)) * 10.0).roundToInt() / 10.0
        val grade = when {
            score >= 8.5 -> "Отлично"
            score >= 6.8 -> "Хорошо"
            score >= 4.5 -> "Средне"
            else -> "Требует настройки"
        }

        val findings = mutableListOf<String>()
        if (globalOk == globalTotal && globalTotal > 0) {
            findings += "Все $globalTotal глобальных сервиса доступны."
        } else {
            val blocked = active.services.filter { it.category == "global" && !it.reachable }.map { it.label }
            if (blocked.isNotEmpty()) findings += "Недоступны сервисы: ${blocked.joinToString(", ")}."
        }
        if (unlocked.isNotEmpty()) {
            findings += "Разблокировано маршрутом: ${unlocked.joinToString(", ")}."
        }
        if (speedDeltaPct != null) {
            if (speedDeltaPct < -35) {
                findings += "Скорость загрузки снизилась на ${-speedDeltaPct}% относительно эталона."
            } else if (speedDeltaPct >= -15) {
                findings += "Скорость канала сохранена близкой к прямому подключению."
            }
        }
        if (pingDeltaMs != null && pingDeltaMs > 80) {
            findings += "Задержка выросла на +$pingDeltaMs ms относительно прямого канала."
        }
        if (active.packetLossPct > 0) {
            findings += "Зафиксированы потери пакетов: ${active.packetLossPct}%."
        }
        if (ruInRu) {
            findings += if (ruDirectOk) {
                "Сервисы РФ (банки и госсервисы) отвечают напрямую без задержек."
            } else {
                "Замечена деградация доступа к сервисам РФ — проверьте «Умный обход (Без РФ)»."
            }
        }

        val hints = mutableListOf<PulseActionHint>()
        if (globalOk < globalTotal || (speedDeltaPct != null && speedDeltaPct <= -45) || (pingDeltaMs != null && pingDeltaMs >= 130)) {
            hints += PulseActionHint("switch_node", "Сменить узел или протокол", "switch_node")
        }
        if (ruInRu && !ruDirectOk && routingMode != RoutingMode.ALL_EXCEPT_RU) {
            hints += PulseActionHint("enable_smart_ru", "Включить «Умный обход (Без РФ)»", "enable_smart_ru")
        }
        hints += PulseActionHint("copy_report", "Скопировать отчёт", "copy_report")

        val headline = when {
            score >= 8.5 -> "Канал работает на оптимальной скорости"
            score >= 6.8 -> "Маршрут стабилен, есть резерв для ускорения"
            globalOk < globalTotal -> "Часть глобальных сервисов недоступна"
            else -> "Высокая деградация скорости или отклика"
        }

        val speedTxt = speedDeltaPct?.let { ", скорость ${if (it >= 0) "+$it" else "$it"}%" }.orEmpty()
        val pingTxt = pingDeltaMs?.let { ", пинг ${if (it >= 0) "+$it" else "$it"} ms" }.orEmpty()
        val summary = String.format(Locale.US, "%s (%.1f/10): Global %d/%d, RU %d/%d%s%s.", grade, score, globalOk, globalTotal, ruOk, ruTotal, speedTxt, pingTxt)

        val rawReport = buildString {
            appendLine("ASTAT Pulse v${AppBrand.RELEASE_VERSION} — Обезличенный диагностический отчёт")
            appendLine(String.format(Locale.US, "Оценка канала: %.1f/10 (%s)", score, grade))
            appendLine("Активный режим: ${active.modeLabel}")
            if (baseline != null) {
                appendLine(
                    "До (Прямой | ${baseline.countryCode ?: "??"}): Download ${baseline.downloadMbps ?: "—"} Mbps | " +
                        "Upload ${baseline.uploadMbps ?: "—"} Mbps | Ping ${baseline.pingMs ?: "—"} ms | " +
                        "Jitter ${baseline.jitterMs ?: "—"} ms | Loss ${baseline.packetLossPct}%"
                )
            }
            appendLine(
                "После (${active.modeLabel}): Download ${active.downloadMbps ?: "—"} Mbps | " +
                    "Upload ${active.uploadMbps ?: "—"} Mbps | Ping ${active.pingMs ?: "—"} ms | " +
                    "Jitter ${active.jitterMs ?: "—"} ms | Loss ${active.packetLossPct}%"
            )
            appendLine(
                "Сервисы: " + active.services.joinToString(" | ") { s ->
                    if (s.reachable) "${s.label}: OK${s.latencyMs?.let { " (${it} ms)" }.orEmpty()}"
                    else "${s.label}: ${s.detail}"
                }
            )
            findings.forEach { appendLine("- $it") }
        }.trim()

        return PulseVerdict(
            score = score,
            grade = grade,
            headline = headline,
            summary = summary,
            speedDeltaPct = speedDeltaPct,
            pingDeltaMs = pingDeltaMs,
            unlockedServices = unlocked,
            ruDirectOk = ruDirectOk,
            findings = findings,
            hints = hints,
            anonymizedReport = LogSanitizer.redact(rawReport, maskPublicIps = true),
        )
    }
}
