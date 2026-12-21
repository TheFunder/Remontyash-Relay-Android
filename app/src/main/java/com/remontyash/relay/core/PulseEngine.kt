package com.remontyash.relay.core

import com.remontyash.relay.data.LeakAuditResult
import com.remontyash.relay.data.RoutingMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PulseStage {
    IDLE,
    RUNNING_BASELINE,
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
    private const val MAX_JSON_BODY_BYTES = 64 * 1024

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(2000, TimeUnit.MILLISECONDS)
            .writeTimeout(2000, TimeUnit.MILLISECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .build()
    }

    private val speedClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .writeTimeout(2500, TimeUnit.MILLISECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .build()
    }

    private fun readBodyCapped(resp: Response, maxBytes: Int = MAX_JSON_BODY_BYTES): String {
        val body = resp.body ?: return ""
        val cl = body.contentLength()
        if (cl > maxBytes) return ""
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        body.byteStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                val remain = maxBytes - total
                if (remain <= 0) break
                out.write(buf, 0, minOf(n, remain))
                total += minOf(n, remain)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    internal fun isReachableHttpCode(code: Int): Boolean =
        code in 200..399 || code == 401 || code == 405 || code == 429

    internal fun sanitizeModeLabelForReport(label: String): String {
        val trimmed = label.trim()
        val idx = trimmed.indexOf('(')
        val base = if (idx > 0 && trimmed.endsWith(")")) {
            "${trimmed.substring(0, idx).trim()} (ASTAT)"
        } else {
            trimmed
        }
        return LogSanitizer.redact(base, maskPublicIps = true)
    }

    private suspend fun OkHttpClient.executeCancellable(request: Request): Response =
        suspendCancellableCoroutine { cont ->
            val call = newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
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

    private suspend fun detectGeoIsp(): Pair<String?, String?> {
        try {
            val req = Request.Builder()
                .url("https://ipwho.is/")
                .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
                .build()
            probeClient.executeCancellable(req).use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(readBodyCapped(resp).ifEmpty { "{}" })
                    val cc = obj.optString("country_code").trim().uppercase(Locale.ROOT).ifBlank { null }
                    val conn = obj.optJSONObject("connection")
                    val ispRaw = (conn?.optString("isp")?.ifBlank { null }
                        ?: conn?.optString("org")?.ifBlank { null })
                        ?.trim()
                    val isp = ispRaw?.let { LogSanitizer.redact(it, maskPublicIps = true) }
                    if (cc != null || isp != null) return cc to isp
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
        }
        try {
            val req = Request.Builder()
                .url("https://api.ip.sb/geoip")
                .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
                .build()
            probeClient.executeCancellable(req).use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(readBodyCapped(resp).ifEmpty { "{}" })
                    val cc = obj.optString("country_code").trim().uppercase(Locale.ROOT).ifBlank { null }
                    val ispRaw = (obj.optString("isp").ifBlank { null }
                        ?: obj.optString("organization").ifBlank { null })
                        ?.trim()
                    val isp = ispRaw?.let { LogSanitizer.redact(it, maskPublicIps = true) }
                    return cc to isp
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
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

        // Discard first cold DNS + TLS handshake so keep-alive probes measure true RTT
        try {
            val warm = Request.Builder().url(url).head().build()
            probeClient.executeCancellable(warm).use { }
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
        }

        for (i in 0 until probes) {
            coroutineContext.ensureActive()
            val start = System.nanoTime()
            val ok = try {
                val req = Request.Builder().url(url).head().build()
                probeClient.executeCancellable(req).use { it.code in 200..399 || it.code == 405 }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                false
            }
            if (ok) {
                val ms = ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
                samples += ms
            } else {
                losses += 1
            }
            if (i + 1 < probes) delay(60L)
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

    private suspend fun downloadStreamBytes(url: String, deadlineNs: Long): Long = try {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
            .build()
        speedClient.executeCancellable(req).use { resp ->
            if (!resp.isSuccessful) return 0L
            val stream = resp.body?.byteStream() ?: return 0L
            val buf = ByteArray(32 * 1024)
            var total = 0L
            val maxBytes = 50L * 1024L * 1024L
            while (System.nanoTime() < deadlineNs && total < maxBytes) {
                coroutineContext.ensureActive()
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
            }
            total
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: Throwable) {
        0L
    }

    private suspend fun downloadParallelMbps(urls: List<String>): Double? = coroutineScope {
        for (url in urls) {
            val start = System.nanoTime()
            val deadline = start + 2_500_000_000L
            val bytesList = (0 until 3).map {
                async(Dispatchers.IO) { downloadStreamBytes(url, deadline) }
            }.awaitAll()
            val total = bytesList.sum()
            if (total >= 32_768L) {
                val secs = ((System.nanoTime() - start) / 1_000_000_000.0).coerceAtLeast(0.10)
                val mbps = (total * 8.0) / (secs * 1_000_000.0)
                return@coroutineScope (mbps * 10.0).roundToInt() / 10.0
            }
        }
        null
    }

    private suspend fun measureDownloadMbps(isBaseline: Boolean, isRu: Boolean): Double? {
        return if (isBaseline && isRu) {
            downloadParallelMbps(
                listOf(
                    "https://mirror.yandex.ru/debian/ls-lR.gz",
                    "https://speedtest.selectel.ru/10MB",
                    "https://speed.cloudflare.com/__down?bytes=10000000",
                )
            )
        } else {
            downloadParallelMbps(
                listOf(
                    "https://speed.cloudflare.com/__down?bytes=10000000",
                    "https://mirror.yandex.ru/debian/ls-lR.gz",
                )
            )
        }
    }

    private suspend fun uploadStreamBytes(url: String, payloadSize: Int): Long = try {
        val payload = ByteArray(payloadSize) { 'A'.code.toByte() }
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/octet-stream".toMediaType()))
            .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
            .build()
        speedClient.executeCancellable(req).use { resp ->
            if (resp.isSuccessful) payload.size.toLong() else 0L
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: Throwable) {
        0L
    }

    private suspend fun measureUploadMbps(): Double? = coroutineScope {
        val payloadBytes = 1024 * 1024
        for (url in listOf("https://speed.cloudflare.com/__up", "https://httpbin.org/post")) {
            val start = System.nanoTime()
            val sent = (0 until 2).map {
                async(Dispatchers.IO) { uploadStreamBytes(url, payloadBytes) }
            }.awaitAll().sum()
            if (sent > 0L) {
                val secs = ((System.nanoTime() - start) / 1_000_000_000.0).coerceAtLeast(0.08)
                val mbps = (sent * 8.0) / (secs * 1_000_000.0)
                return@coroutineScope (mbps * 10.0).roundToInt() / 10.0
            }
        }
        null
    }

    private suspend fun checkHttpService(id: String, label: String, cat: String, url: String): ServiceCheck {
        val start = System.nanoTime()
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
                .get()
                .build()
            probeClient.executeCancellable(req).use { resp ->
                val ok = isReachableHttpCode(resp.code)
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
        } catch (c: CancellationException) {
            throw c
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

    internal const val STUN_MAGIC_COOKIE = 0x2112A442
    private val stunRandom = SecureRandom()

    /** Builds a raw 20-byte RFC 5389 STUN Binding Request. */
    internal fun buildStunBindingRequest(txId: ByteArray = ByteArray(12).also(stunRandom::nextBytes)): ByteArray {
        require(txId.size == 12) { "STUN transaction ID must be 12 bytes" }
        val packet = ByteArray(20)
        // Message Type: 0x0001 (Binding Request)
        packet[0] = 0x00
        packet[1] = 0x01
        // Message Length: 0x0000 (no attributes)
        packet[2] = 0x00
        packet[3] = 0x00
        // Magic Cookie: 0x2112A442
        packet[4] = 0x21
        packet[5] = 0x12
        packet[6] = 0xA4.toByte()
        packet[7] = 0x42
        System.arraycopy(txId, 0, packet, 8, 12)
        return packet
    }

    /** Parses XOR-MAPPED-ADDRESS (0x0020) or MAPPED-ADDRESS (0x0001) from a STUN Binding Response. */
    internal fun parseStunMappedAddress(packet: ByteArray, length: Int, txId: ByteArray): String? {
        if (length < 20 || txId.size != 12) return null
        val msgType = ((packet[0].toInt() and 0xFF) shl 8) or (packet[1].toInt() and 0xFF)
        if (msgType != 0x0101) return null // Binding Success Response
        val msgLen = ((packet[2].toInt() and 0xFF) shl 8) or (packet[3].toInt() and 0xFF)
        if (20 + msgLen > length) return null
        val cookie = ((packet[4].toInt() and 0xFF) shl 24) or
            ((packet[5].toInt() and 0xFF) shl 16) or
            ((packet[6].toInt() and 0xFF) shl 8) or
            (packet[7].toInt() and 0xFF)
        if (cookie != STUN_MAGIC_COOKIE) return null
        for (i in 0 until 12) {
            if (packet[8 + i] != txId[i]) return null
        }

        val end = 20 + msgLen
        var pos = 20
        var fallbackAddr: String? = null
        while (pos + 4 <= end) {
            val attrType = ((packet[pos].toInt() and 0xFF) shl 8) or (packet[pos + 1].toInt() and 0xFF)
            val attrLen = ((packet[pos + 2].toInt() and 0xFF) shl 8) or (packet[pos + 3].toInt() and 0xFF)
            pos += 4
            if (pos + attrLen > end) break
            if ((attrType == 0x0020 || attrType == 0x0001) && attrLen >= 8) {
                val family = packet[pos + 1].toInt() and 0xFF
                val xor = attrType == 0x0020
                val addr = when (family) {
                    0x01 -> {
                        val raw = ByteArray(4) { idx ->
                            val b = packet[pos + 4 + idx].toInt() and 0xFF
                            if (xor) (b xor (packet[4 + idx].toInt() and 0xFF)).toByte() else b.toByte()
                        }
                        runCatching { InetAddress.getByAddress(raw).hostAddress }.getOrNull()
                    }
                    0x02 -> if (attrLen >= 20) {
                        val mask = ByteArray(16).also { m ->
                            System.arraycopy(packet, 4, m, 0, 4)
                            System.arraycopy(txId, 0, m, 4, 12)
                        }
                        val raw = ByteArray(16) { idx ->
                            val b = packet[pos + 4 + idx].toInt() and 0xFF
                            if (xor) (b xor (mask[idx].toInt() and 0xFF)).toByte() else b.toByte()
                        }
                        runCatching { InetAddress.getByAddress(raw).hostAddress }.getOrNull()
                    } else null
                    else -> null
                }
                if (addr != null) {
                    if (xor) return addr
                    if (fallbackAddr == null) fallbackAddr = addr
                }
            }
            val padded = (attrLen + 3) and 3.inv()
            pos += padded
        }
        return fallbackAddr
    }

    private fun queryStunServer(host: String, port: Int, timeoutMs: Int = 2000): String? = runCatching {
        val txId = ByteArray(12).also(stunRandom::nextBytes)
        val reqBytes = buildStunBindingRequest(txId)
        val address = InetAddress.getByName(host)
        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            socket.send(DatagramPacket(reqBytes, reqBytes.size, address, port))
            val recvBuf = ByteArray(512)
            val resp = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(resp)
            parseStunMappedAddress(resp.data, resp.length, txId)
        }
    }.getOrNull()

    private suspend fun fetchIpFromEndpoint(url: String): String? = try {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", AppBrand.userAgent(AppBrand.RELEASE_VERSION))
            .build()
        probeClient.executeCancellable(req).use { resp ->
            if (!resp.isSuccessful) return null
            val obj = JSONObject(readBodyCapped(resp).ifEmpty { "{}" })
            obj.optString("ip").trim().takeIf { it.isNotEmpty() }
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: Throwable) {
        null
    }

    /** Runs a standalone leak audit (IPv4/IPv6 egress, raw RFC 5389 STUN UDP probe, DNS check, service matrix). */
    suspend fun runLeakAudit(isConnected: Boolean): LeakAuditResult = withContext(Dispatchers.IO) {
        val ipv4Def = async { fetchIpFromEndpoint("https://api.ipify.org?format=json") }
        val ipv6Def = async { fetchIpFromEndpoint("https://api6.ipify.org?format=json") }
        val stunCfDef = async { queryStunServer("stun.cloudflare.com", 3478) }
        val stunGDef = async { queryStunServer("stun.l.google.com", 19302) }
        val servicesDef = async { checkAllServices() }

        val ipv4 = ipv4Def.await()
        val ipv6 = ipv6Def.await()
        val stunIps = listOfNotNull(stunCfDef.await(), stunGDef.await()).distinct()
        val services = servicesDef.await()

        val knownEgress = setOfNotNull(ipv4, ipv6)
        val hasStunMismatch = isConnected && knownEgress.isNotEmpty() && stunIps.any { it !in knownEgress }
        val dnsLeakWarning = isConnected && ipv4 == null && stunIps.isNotEmpty()
        LeakAuditResult(
            ipv4 = ipv4,
            ipv6 = ipv6,
            stunIps = stunIps,
            hasLeak = hasStunMismatch,
            dnsLeakWarning = dnsLeakWarning,
            services = services,
            checkedAt = System.currentTimeMillis() / 1000L,
        )
    }

    private suspend fun checkAllServices(): List<ServiceCheck> = coroutineScope {
        listOf(
            async(Dispatchers.IO) { checkHttpService("gosuslugi", "Госуслуги", "ru", "https://esia.gosuslugi.ru/") },
            async(Dispatchers.IO) { checkHttpService("yandex", "Яндекс", "ru", "https://ya.ru/generate_204") },
            async(Dispatchers.IO) { checkHttpService("vk", "VK", "ru", "https://vk.com/") },
            async(Dispatchers.IO) { checkHttpService("youtube", "YouTube", "global", "https://www.youtube.com/generate_204") },
            async(Dispatchers.IO) { checkHttpService("discord", "Discord", "global", "https://discord.com/api/v10/gateway") },
            async(Dispatchers.IO) { checkHttpService("github", "GitHub", "global", "https://api.github.com/") },
            async(Dispatchers.IO) { checkTelegram() },
        ).awaitAll()
    }

    private suspend fun checkTelegram(): ServiceCheck {
        val web = checkHttpService("telegram", "Telegram", "global", "https://core.telegram.org/")
        if (web.reachable) return web
        coroutineContext.ensureActive()
        val start = System.nanoTime()
        val sock = Socket()
        val dcOk: Boolean = try {
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { runCatching { sock.close() } }
                try {
                    sock.use { s -> s.connect(InetSocketAddress("149.154.167.50", 443), 1500) }
                    if (cont.isActive) cont.resume(true)
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(false)
                }
            }
        } catch (c: CancellationException) {
            runCatching { sock.close() }
            throw c
        }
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
        val baselineRuLatency = avgCatLatency(baseline, "ru")
        val activeRuLatency = avgCatLatency(active, "ru")
        val ruJump = if (baselineRuLatency != null && activeRuLatency != null) {
            (activeRuLatency - baselineRuLatency).coerceAtLeast(0)
        } else {
            0
        }
        val ruLatencyOk = if (baselineRuLatency != null) {
            ruJump <= 120
        } else {
            (activeRuLatency ?: 0) <= 350
        }
        val ruDirectOk = if (!ruInRu) true else (ruTotal > 0 && ruOk == ruTotal && ruLatencyOk)
        val ruScore = if (!ruInRu) {
            1.5
        } else if (ruTotal > 0) {
            val baseRu = 1.5 * (ruOk.toDouble() / ruTotal)
            if (!ruLatencyOk) (baseRu - 0.5).coerceAtLeast(0.0) else baseRu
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
                "Сервисы РФ (Госуслуги, Яндекс, VK) отвечают напрямую без задержек."
            } else {
                "Замечена деградация доступа к сервисам РФ — проверьте «Умный обход (Без РФ)»."
            }
        }

        val hints = mutableListOf<PulseActionHint>()
        if (globalOk < globalTotal || (speedDeltaPct != null && speedDeltaPct <= -45) || (pingDeltaMs != null && pingDeltaMs >= 130)) {
            hints += PulseActionHint("switch_node", "Сменить сервер или протокол", "switch_node")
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

        val safeModeLabel = sanitizeModeLabelForReport(active.modeLabel)
        val rawReport = buildString {
            appendLine("ASTAT Pulse v${AppBrand.RELEASE_VERSION} — Обезличенный диагностический отчёт")
            appendLine(String.format(Locale.US, "Оценка канала: %.1f/10 (%s)", score, grade))
            appendLine("Активный режим: $safeModeLabel")
            if (baseline != null) {
                appendLine(
                    "До (Прямой | ${baseline.countryCode ?: "??"}): Download ${baseline.downloadMbps ?: "—"} Mbps | " +
                        "Upload ${baseline.uploadMbps ?: "—"} Mbps | Ping ${baseline.pingMs ?: "—"} ms | " +
                        "Jitter ${baseline.jitterMs ?: "—"} ms | Loss ${baseline.packetLossPct}%"
                )
            }
            appendLine(
                "После ($safeModeLabel): Download ${active.downloadMbps ?: "—"} Mbps | " +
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
