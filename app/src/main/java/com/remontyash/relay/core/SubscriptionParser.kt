package com.remontyash.relay.core

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.ObfsParams
import com.remontyash.relay.data.Protocol
import com.remontyash.relay.data.RealityParams
import com.remontyash.relay.data.ServerNode
import com.remontyash.relay.data.TransportParams
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class SubscriptionFetchResult(
    val nodes: List<ServerNode>,
    val title: String? = null,
    val isMikanPanel: Boolean = false,
    val mikanConn: String? = null,
    val updateIntervalHours: Int? = null,
    val usedBytes: Long? = null,
    val totalBytes: Long? = null,
    val expireTs: Long? = null,
    val webPageUrl: String? = null,
)

object SubscriptionParser {
    private const val MAX_SUBSCRIPTION_BYTES = 4 * 1024 * 1024
    private const val MAX_PARSED_NODES = 1500
    private const val MAX_JSON_DEPTH = 16
    private const val MAX_REDIRECTS = 5

    private val WEAK_SS_CIPHERS = setOf(
        "none", "plain", "rc4", "rc4-md5", "rc4-md5-6",
        "aes-128-cfb", "aes-192-cfb", "aes-256-cfb",
        "aes-128-ctr", "aes-192-ctr", "aes-256-ctr",
        "bf-cfb", "camellia-128-cfb", "camellia-192-cfb", "camellia-256-cfb",
        "salsa20", "chacha20",
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun isBlockedIpv4(a: Int, b: Int): Boolean =
        a == 0 || a == 127 || (a == 169 && b == 254)

    private fun parseIpv6Hextets(input: String): IntArray? {
        val raw = input.removePrefix("[").removeSuffix("]")
        if (!raw.contains(':')) return null
        val halves = raw.split("::", limit = 3)
        if (halves.size > 2) return null

        fun parsePart(part: String): List<Int>? {
            if (part.isEmpty()) return emptyList()
            val tokens = part.split(':')
            val out = ArrayList<Int>(tokens.size + 1)
            for (i in tokens.indices) {
                val tok = tokens[i]
                if (tok.contains('.')) {
                    if (i != tokens.lastIndex) return null
                    val octs = tok.split('.')
                    if (octs.size != 4) return null
                    val nums = octs.map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return null }
                    out.add((nums[0] shl 8) or nums[1])
                    out.add((nums[2] shl 8) or nums[3])
                } else {
                    if (tok.isEmpty() || tok.length > 4) return null
                    val v = tok.toIntOrNull(16) ?: return null
                    if (v !in 0..0xFFFF) return null
                    out.add(v)
                }
            }
            return out
        }

        val left = parsePart(halves[0]) ?: return null
        return if (halves.size == 1) {
            if (left.size != 8) null else left.toIntArray()
        } else {
            val right = parsePart(halves[1]) ?: return null
            val missing = 8 - left.size - right.size
            if (missing < 0) return null
            IntArray(8).also { arr ->
                left.forEachIndexed { idx, v -> arr[idx] = v }
                right.forEachIndexed { idx, v -> arr[left.size + missing + idx] = v }
            }
        }
    }

    internal fun isValidServerHost(host: String): Boolean {
        val trimmed = host.trim()
        if (trimmed.isEmpty() || trimmed.contains('%') || trimmed.any { it.isISOControl() || it.isWhitespace() }) {
            return false
        }
        val lower = trimmed.lowercase(Locale.ROOT).trimEnd('.').removePrefix("[").removeSuffix("]")
        if (lower == "localhost" || lower.endsWith(".localhost") || lower == "metadata.google.internal") {
            return false
        }
        val ipv6 = parseIpv6Hextets(lower)
        if (ipv6 != null) {
            val allZero = ipv6.all { it == 0 }
            val isLoopback = ipv6.take(7).all { it == 0 } && ipv6[7] == 1
            val isLinkLocal = (ipv6[0] and 0xFFC0) == 0xFE80
            val isV4Mapped = ipv6.take(5).all { it == 0 } && ipv6[5] == 0xFFFF
            if (allZero || isLoopback || isLinkLocal) return false
            if (isV4Mapped) {
                val a = ipv6[6] ushr 8
                val b = ipv6[6] and 0xFF
                if (isBlockedIpv4(a, b)) return false
            }
            return true
        }
        if (lower.contains(':')) return false
        val parts = lower.split('.')
        if (parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all(Char::isDigit) }) {
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            if (isBlockedIpv4(octets[0], octets[1])) return false
        }
        return true
    }

    internal fun exceedsJsonDepth(input: String, maxDepth: Int = MAX_JSON_DEPTH): Boolean {
        var depth = 0
        var inString = false
        var escaped = false
        for (ch in input) {
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{', '[' -> {
                    depth++
                    if (depth > maxDepth) return true
                }
                '}', ']' -> if (depth > 0) depth--
            }
        }
        return false
    }

    internal fun sanitizeWebPageUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.any { it.isISOControl() || it.isWhitespace() }) return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        return if (parsed.scheme == "https") trimmed else null
    }

    private fun isNodeInsecure(
        protocol: Protocol,
        tls: Boolean,
        skipCertVerify: Boolean,
        cipher: String? = null,
        hasReality: Boolean = false,
    ): Boolean {
        if (skipCertVerify) return true
        if (protocol == Protocol.SHADOWSOCKS && cipher?.lowercase(Locale.ROOT) in WEAK_SS_CIPHERS) return true
        if (protocol == Protocol.VLESS && !tls && !hasReality) return true
        if ((protocol == Protocol.HTTP || protocol.name == "SOCKS5") && !tls) return true
        return false
    }

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private data class DeviceIdentity(
        val hwid: String,
        val os: String,
        val verOs: String,
        val model: String,
        val locale: String,
    )

    private fun resolveDeviceIdentity(context: Context?): DeviceIdentity {
        val rawId = runCatching {
            if (context == null) null
            else Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() && it != "9774d56d682e549c" }
            ?: runCatching {
                val prefs = context?.getSharedPreferences("astat_device", Context.MODE_PRIVATE)
                val existing = prefs?.getString("hwid_seed", null)
                if (!existing.isNullOrBlank()) existing
                else {
                    val created = UUID.randomUUID().toString()
                    prefs?.edit()?.putString("hwid_seed", created)?.apply()
                    created
                }
            }.getOrNull()
            ?: "unknown-android"

        val digest = MessageDigest.getInstance("SHA-256")
            .digest("astat-android:$rawId".toByteArray(StandardCharsets.UTF_8))
        val hwid = digest.take(16).joinToString("") { "%02x".format(it) } // 32 hex chars

        val verOs = Build.VERSION.RELEASE?.trim().orEmpty().ifEmpty { Build.VERSION.SDK_INT.toString() }
        val model = Build.MODEL?.trim().orEmpty().ifEmpty { "Android" }.take(64)
        val locale = Locale.getDefault().language.lowercase(Locale.ROOT).ifEmpty { "ru" }
        return DeviceIdentity(
            hwid = hwid,
            os = "Android",
            verOs = verOs,
            model = model,
            locale = locale,
        )
    }

    private fun executeSubscriptionGet(
        initialUrl: String,
        ua: String,
        device: DeviceIdentity?,
        sendMikanHeaders: Boolean,
        callRef: AtomicReference<Call?>?,
    ): Response {
        val initialParsed = initialUrl.toHttpUrlOrNull()
            ?: error("Некорректная ссылка подписки")
        if (!isValidServerHost(initialParsed.host)) {
            error("Недопустимый адрес сервера подписки")
        }
        val initialHost = initialParsed.host.lowercase(Locale.ROOT)
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            val parsed = currentUrl.toHttpUrlOrNull() ?: error("Некорректный адрес перенаправления")
            if (parsed.scheme != "https") {
                error("Перенаправление на небезопасный протокол ${parsed.scheme}:// заблокировано")
            }
            if (!isValidServerHost(parsed.host)) {
                error("Перенаправление на недопустимый адрес заблокировано")
            }
            val sameHost = parsed.host.lowercase(Locale.ROOT) == initialHost
            val builder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", ua)
                .get()
            // Never leak device identity headers across cross-host redirects or over non-HTTPS.
            if (device != null && sameHost) {
                builder
                    .header("x-hwid", device.hwid)
                    .header("x-device-os", device.os)
                    .header("x-ver-os", device.verOs)
                    .header("x-device-model", device.model)
                    .header("x-device-locale", device.locale)
            }
            if (sendMikanHeaders && sameHost) {
                builder
                    .header("X-Mikan-App", "ASTAT/${AppBrand.RELEASE_VERSION}")
                    .header("X-Mikan-Features", "groups, conn")
                    .header("x-app-version", AppBrand.RELEASE_VERSION)
            }
            val call = httpClient.newCall(builder.build())
            callRef?.set(call)
            val resp = call.execute()
            if (resp.code in listOf(301, 302, 303, 307, 308)) {
                val location = resp.header("Location")
                val resolved = if (!location.isNullOrBlank()) resp.request.url.resolve(location)?.toString() else null
                resp.close()
                if (resolved.isNullOrBlank()) error("Пустой адрес перенаправления")
                currentUrl = resolved
                continue
            }
            return resp
        }
        error("Слишком много перенаправлений подписки")
    }

    fun fetchSubscription(
        url: String,
        fallbackGroup: String,
        context: Context? = null,
        sendDeviceIdentity: Boolean = true,
        callRef: AtomicReference<Call?>? = null,
    ): Result<SubscriptionFetchResult> {
        val cleanUrl = url.trim()
        if (cleanUrl.startsWith("http://", ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("Небезопасные ссылки http:// не поддерживаются — используйте https://")
            )
        }
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Ссылка подписки должна начинаться с https://"))
        }
        val parsedInitial = cleanUrl.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Некорректная ссылка подписки"))
        if (!isValidServerHost(parsedInitial.host)) {
            return Result.failure(IllegalArgumentException("Недопустимый адрес сервера подписки"))
        }

        val device = if (sendDeviceIdentity) resolveDeviceIdentity(context) else null
        val coreVer = runCatching { com.github.kr328.clash.core.CitrusEngine.coreVersion() }
            .getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: "citrus"
        val nativeAstatUa = "ASTAT/${AppBrand.RELEASE_VERSION}/Android (citrus/$coreVer)"
        val attempts = listOf(
            nativeAstatUa to true,
            AppBrand.userAgent(AppBrand.RELEASE_VERSION) to false,
        )

        var lastError = "Не удалось загрузить подписку"
        for ((ua, sendMikanHeaders) in attempts) {
            try {
                executeSubscriptionGet(cleanUrl, ua, device, sendMikanHeaders, callRef).use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = "Сервер подписки вернул HTTP ${resp.code}"
                        return@use
                    }
                    val contentLen = resp.body?.contentLength() ?: -1L
                    if (contentLen > MAX_SUBSCRIPTION_BYTES) {
                        lastError = "Ответ сервера подписки слишком большой"
                        return@use
                    }
                    val stream = resp.body?.byteStream()
                    val body = if (stream != null) {
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var totalRead = 0
                        while (true) {
                            val read = stream.read(buf)
                            if (read < 0) break
                            totalRead += read
                            if (totalRead > MAX_SUBSCRIPTION_BYTES) {
                                lastError = "Ответ сервера подписки слишком большой"
                                return@use
                            }
                            out.write(buf, 0, read)
                        }
                        out.toString(StandardCharsets.UTF_8.name())
                    } else {
                        ""
                    }
                    val title = resp.header("profile-title")?.let(::decodeProfileTitle)
                    val isMikan = resp.headers.names().any { it.lowercase(Locale.ROOT).startsWith("x-mikan-") }
                    val mikanConn = resp.header("x-mikan-conn")?.trim()?.takeIf { it.isNotEmpty() }
                    val interval = resp.header("profile-update-interval")?.trim()?.toIntOrNull()?.takeIf { it > 0 }
                    val webUrl = sanitizeWebPageUrl(resp.header("profile-web-page-url"))
                    val (used, total, expire) = resp.header("subscription-userinfo")
                        ?.let(::parseUserInfo)
                        ?: Triple(null, null, null)

                    val group = title ?: fallbackGroup.ifBlank { "Подписка" }
                    val nodes = parsePayload(body, group)
                    if (nodes.isNotEmpty()) {
                        return Result.success(
                            SubscriptionFetchResult(
                                nodes = nodes,
                                title = title,
                                isMikanPanel = isMikan,
                                mikanConn = mikanConn,
                                updateIntervalHours = interval,
                                usedBytes = used,
                                totalBytes = total,
                                expireTs = expire,
                                webPageUrl = webUrl,
                            )
                        )
                    }
                    lastError = "Подписка загружена, но валидные серверы не найдены"
                }
            } catch (e: Exception) {
                lastError = "Ошибка загрузки (${e.javaClass.simpleName})"
            } finally {
                callRef?.set(null)
            }
        }
        return Result.failure(IllegalStateException(lastError))
    }

    fun parsePayload(payload: String, group: String = "Импорт"): List<ServerNode> {
        if (payload.length > MAX_SUBSCRIPTION_BYTES) return emptyList()
        var trimmed = payload.trim().trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return emptyList()

        repeat(2) {
            if (trimmed.contains("://") ||
                trimmed.startsWith("{") ||
                trimmed.startsWith("[") ||
                trimmed.contains("proxies:") ||
                trimmed.contains("outbounds")
            ) {
                return@repeat
            }
            val decoded = decodeBase64Any(trimmed)?.toString(StandardCharsets.UTF_8)
                ?.trimStart('\uFEFF')?.trim()
            if (decoded.isNullOrEmpty() || decoded == trimmed || decoded.length > MAX_SUBSCRIPTION_BYTES) {
                return@repeat
            }
            trimmed = decoded
        }

        val out = mutableListOf<ServerNode>()
        val seenIds = linkedSetOf<String>()

        if ((trimmed.startsWith("{") || trimmed.startsWith("[")) && !exceedsJsonDepth(trimmed)) {
            runCatching { json.parseToJsonElement(trimmed) }.getOrNull()?.let { root ->
                extractJsonNodes(root, group, out, seenIds, depth = 0)
            }
        }

        if (out.isEmpty() && trimmed.contains("proxies:")) {
            extractYamlProxies(trimmed, group, out, seenIds)
        }

        for (rawLine in trimmed.lines()) {
            if (out.size >= MAX_PARSED_NODES) break
            val clean = rawLine.trim().removePrefix("-").trim()
            if (clean.isEmpty() || clean.startsWith("#") || clean.startsWith("//")) continue
            parseUri(clean, group)?.let { node ->
                if (seenIds.add(node.id)) {
                    out.add(node)
                }
            }
        }

        return out.filterNot(::isAddonPlaceholder).take(MAX_PARSED_NODES)
    }

    /** Заглушки аддона mikan-external-subs: 127.0.0.1:1 или имя с префиксом ⛔. */
    private fun isAddonPlaceholder(node: ServerNode): Boolean {
        val host = node.server.trim()
        return node.name.trimStart().startsWith("\u26D4") ||
            (node.port == 1 && (host == "127.0.0.1" || host == "localhost"))
    }

    private fun extractJsonNodes(
        el: JsonElement,
        group: String,
        out: MutableList<ServerNode>,
        seenIds: MutableSet<String>,
        depth: Int = 0,
    ) {
        if (depth >= MAX_JSON_DEPTH || out.size >= MAX_PARSED_NODES) return
        when (el) {
            is JsonArray -> for (child in el) {
                if (out.size >= MAX_PARSED_NODES) break
                extractJsonNodes(child, group, out, seenIds, depth + 1)
            }
            is JsonPrimitive -> if (el.isString) {
                parseUri(el.content.trim(), group)?.let { node ->
                    if (seenIds.add(node.id)) out.add(node)
                }
            }
            is JsonObject -> {
                val uriStr = (el["uri"] ?: el["link"])?.asStr()
                if (!uriStr.isNullOrBlank()) {
                    parseUri(uriStr.trim(), group)?.let { node ->
                        if (seenIds.add(node.id)) out.add(node)
                    }
                }
                for (key in listOf("proxies", "outbounds", "nodes", "servers", "external_subs", "links", "data", "list")) {
                    if (out.size >= MAX_PARSED_NODES) break
                    el[key]?.let { extractJsonNodes(it, group, out, seenIds, depth + 1) }
                }
                if (out.size < MAX_PARSED_NODES && el.containsKey("type") && (el.containsKey("server") || el.containsKey("peers"))) {
                    parseStructuredOutbound(el, group)?.let { node ->
                        if (seenIds.add(node.id)) out.add(node)
                    }
                }
            }
        }
    }

    private fun extractYamlProxies(
        text: String,
        group: String,
        out: MutableList<ServerNode>,
        seenIds: MutableSet<String>,
    ) {
        var inProxies = false
        val current = linkedMapOf<String, JsonElement>()
        var subKey: Pair<Int, String>? = null
        val subMap = linkedMapOf<String, JsonElement>()
        val subList = mutableListOf<JsonElement>()
        var subNestedKey: Pair<Int, String>? = null
        val subNestedMap = linkedMapOf<String, JsonElement>()

        fun flushNested() {
            val nk = subNestedKey ?: return
            if (subNestedMap.isNotEmpty()) {
                subMap[nk.second] = JsonObject(subNestedMap.toMap())
                subNestedMap.clear()
            }
            subNestedKey = null
        }

        fun flushSub() {
            flushNested()
            val sk = subKey ?: return
            if (subList.isNotEmpty()) {
                current[sk.second] = JsonArray(subList.toList())
                subList.clear()
            } else if (subMap.isNotEmpty()) {
                current[sk.second] = JsonObject(subMap.toMap())
                subMap.clear()
            }
            subKey = null
        }

        fun flushItem() {
            flushSub()
            if (current.isEmpty()) return
            val obj = JsonObject(current.toMap())
            current.clear()
            parseStructuredOutbound(obj, group)?.let { node ->
                if (seenIds.add(node.id)) out.add(node)
            }
        }

        for (rawLine in text.lines()) {
            if (out.size >= MAX_PARSED_NODES) break
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            if (trimmed == "proxies:") {
                inProxies = true
                continue
            }
            if (!inProxies) continue
            val indent = rawLine.takeWhile { it == ' ' }.length
            if (indent == 0 && !trimmed.startsWith("-") && trimmed.endsWith(":")) {
                break
            }

            if (trimmed.startsWith("-")) {
                val body = trimmed.removePrefix("-").trim()
                val sk = subKey
                if (sk != null && indent > sk.first && !body.startsWith("{") && !body.contains(":")) {
                    if (body.isNotEmpty()) subList.add(parseYamlScalar(body))
                    continue
                }
                flushItem()
                if (body.startsWith("{") && body.endsWith("}")) {
                    if (out.size < MAX_PARSED_NODES && !exceedsJsonDepth(body)) {
                        runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()?.let { obj ->
                            parseStructuredOutbound(obj, group)?.let { node ->
                                if (seenIds.add(node.id)) out.add(node)
                            }
                        }
                    }
                } else if (body.contains(":")) {
                    val idx = body.indexOf(':')
                    val k = body.substring(0, idx).trim().trim('"', '\'')
                    val v = body.substring(idx + 1).trim()
                    if (v.isNotEmpty()) current[k] = parseYamlScalar(v)
                }
            } else if (trimmed.contains(":")) {
                val idx = trimmed.indexOf(':')
                val key = trimmed.substring(0, idx).trim().trim('"', '\'')
                val valStr = trimmed.substring(idx + 1).trim()

                val nk = subNestedKey
                if (nk != null) {
                    if (indent > nk.first) {
                        if (valStr.isNotEmpty()) subNestedMap[key] = parseYamlScalar(valStr)
                        continue
                    } else {
                        flushNested()
                    }
                }

                val sk = subKey
                if (sk != null) {
                    if (indent > sk.first) {
                        if (valStr.isEmpty()) {
                            subNestedKey = indent to key
                        } else {
                            subMap[key] = parseYamlScalar(valStr)
                        }
                        continue
                    } else {
                        flushSub()
                    }
                }

                if (valStr.isEmpty()) {
                    subKey = indent to key
                } else {
                    current[key] = parseYamlScalar(valStr)
                }
            }
        }
        flushItem()
    }

    private const val MAX_YAML_SCALAR_DEPTH = 8

    private fun parseYamlScalar(raw: String, depth: Int = 0): JsonElement {
        val clean = raw.trim()
        if (depth < MAX_YAML_SCALAR_DEPTH && clean.startsWith("[") && clean.endsWith("]") && clean.length >= 2) {
            val inner = clean.substring(1, clean.length - 1)
            val items = inner.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                .map { parseYamlScalar(it, depth + 1) }
            return JsonArray(items)
        }
        if (clean.startsWith("{") && clean.endsWith("}") && !exceedsJsonDepth(clean, MAX_YAML_SCALAR_DEPTH)) {
            runCatching { return json.parseToJsonElement(clean) }
        }
        val unquoted = clean.trim('"', '\'').trim()
        return when {
            unquoted.equals("true", ignoreCase = true) -> JsonPrimitive(true)
            unquoted.equals("false", ignoreCase = true) -> JsonPrimitive(false)
            unquoted.toLongOrNull() != null -> JsonPrimitive(unquoted.toLong())
            else -> JsonPrimitive(unquoted)
        }
    }

    fun parseStructuredOutbound(obj: JsonObject, group: String): ServerNode? {
        val ty = obj["type"]?.asStr()?.lowercase(Locale.ROOT) ?: return null
        if (ty == "vmess") return null

        val firstPeer = (obj["peers"] as? JsonArray)?.firstOrNull() as? JsonObject
        val server = (obj["server"]?.asStr()
            ?: firstPeer?.get("address")?.asStr()
            ?: firstPeer?.get("server")?.asStr())
            ?.trim()?.takeIf(::isValidServerHost) ?: return null
        val port = (obj["server_port"] ?: obj["port"] ?: firstPeer?.get("port"))
            ?.asInt()?.takeIf { it in 1..65535 } ?: return null

        val rawName = obj["tag"]?.asStr() ?: obj["name"]?.asStr() ?: "$server:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)

        val isClashNative = obj.containsKey("port") &&
            !obj.containsKey("server_port") &&
            !obj.containsKey("transport") &&
            obj["tls"] !is JsonObject
        val rawProxyJson = if (isClashNative) json.encodeToString(JsonObject.serializer(), obj) else null

        return when (ty) {
            "vless" -> {
                val uuid = obj["uuid"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                val flow = obj["flow"]?.asStr()?.takeIf { it.isNotEmpty() }
                val tlsObj = obj["tls"] as? JsonObject
                val tls = tlsObj?.get("enabled")?.asBool() ?: obj["tls"]?.asBool() ?: true
                val sni = tlsObj?.get("server_name")?.asStr() ?: obj["servername"]?.asStr() ?: obj["sni"]?.asStr()
                val realityObj = (tlsObj?.get("reality") as? JsonObject)
                    ?.takeIf { it["enabled"]?.asBool() ?: true }
                    ?: (obj["reality-opts"] as? JsonObject)
                val reality = realityObj?.let { r ->
                    val pk = (r["public_key"] ?: r["public-key"])?.asStr()?.takeIf { it.isNotEmpty() }
                    val sid = (r["short_id"] ?: r["short-id"])?.asStr().orEmpty()
                    if (pk != null) RealityParams(publicKey = pk, shortId = sid) else null
                }
                val trObj = obj["transport"] as? JsonObject
                val wsOpts = obj["ws-opts"] as? JsonObject
                val xhttpOpts = obj["xhttp-opts"] as? JsonObject
                val grpcOpts = obj["grpc-opts"] as? JsonObject
                val network = (trObj?.get("type")?.asStr() ?: obj["network"]?.asStr() ?: "tcp").lowercase(Locale.ROOT)
                val path = (xhttpOpts ?: wsOpts ?: trObj)?.get("path")?.asStr()
                val host = xhttpOpts?.get("host")?.asStr()
                    ?: (wsOpts?.get("headers") as? JsonObject)?.get("Host")?.asStr()
                    ?: (trObj?.get("headers") as? JsonObject)?.get("Host")?.asStr()
                val mode = (xhttpOpts ?: trObj)?.get("mode")?.asStr()
                val svc = grpcOpts?.get("grpc-service-name")?.asStr() ?: trObj?.get("service_name")?.asStr()
                val fp = obj["client-fingerprint"]?.asStr()
                    ?: (tlsObj?.get("utls") as? JsonObject)?.get("fingerprint")?.asStr()
                    ?: "chrome"
                val skipCert = tlsObj?.get("insecure")?.asBool() ?: obj["skip-cert-verify"]?.asBool() ?: false
                val alpn = parseStringList(obj["alpn"]) + parseStringList(tlsObj?.get("alpn"))
                ServerNode(
                    id = stableId("vless", "$server:$port:$uuid:$network:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.VLESS,
                    server = server,
                    port = port,
                    credential = uuid,
                    flow = flow,
                    tls = tls,
                    sni = sni,
                    alpn = alpn.distinct(),
                    fingerprint = fp,
                    skipCertVerify = skipCert,
                    reality = reality,
                    transport = TransportParams(network, path, host, mode, svc),
                    rawProxyConfigJson = rawProxyJson,
                    insecure = isNodeInsecure(Protocol.VLESS, tls, skipCert, hasReality = reality != null),
                )
            }
            "hysteria2", "hy2" -> {
                val password = obj["password"]?.asStr().orEmpty()
                val obfsEl = obj["obfs"]
                val obfs = when (obfsEl) {
                    is JsonPrimitive -> obfsEl.asStr()?.takeIf { it.isNotEmpty() && !it.equals("none", true) }?.let { kind ->
                        ObfsParams(
                            kind = kind.lowercase(Locale.ROOT),
                            password = obj["obfs-password"]?.asStr().orEmpty(),
                            minPacketSize = obj["obfs-min-packet-size"]?.asInt(),
                            maxPacketSize = obj["obfs-max-packet-size"]?.asInt(),
                        )
                    }
                    is JsonObject -> obfsEl["type"]?.asStr()?.takeIf { it.isNotEmpty() }?.let { kind ->
                        ObfsParams(
                            kind = kind.lowercase(Locale.ROOT),
                            password = obfsEl["password"]?.asStr().orEmpty(),
                        )
                    }
                    else -> null
                }
                val tlsObj = obj["tls"] as? JsonObject
                val sni = tlsObj?.get("server_name")?.asStr() ?: obj["sni"]?.asStr()
                val skipCert = tlsObj?.get("insecure")?.asBool() ?: obj["skip-cert-verify"]?.asBool() ?: false
                ServerNode(
                    id = stableId("hy2", "$server:$port:$password:${obfs?.kind.orEmpty()}:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.HYSTERIA2,
                    server = server,
                    port = port,
                    mport = obj["ports"]?.asStr(),
                    credential = password,
                    tls = true,
                    sni = sni,
                    alpn = listOf("h3"),
                    skipCertVerify = skipCert,
                    pinSha256 = obj["fingerprint"]?.asStr(),
                    obfs = obfs,
                    upMbps = obj["up_mbps"]?.asInt(),
                    downMbps = obj["down_mbps"]?.asInt(),
                    transport = TransportParams(network = "udp"),
                    rawProxyConfigJson = rawProxyJson,
                    insecure = isNodeInsecure(Protocol.HYSTERIA2, true, skipCert),
                )
            }
            "trojan" -> {
                val password = obj["password"]?.asStr() ?: return null
                val tlsObj = obj["tls"] as? JsonObject
                val sni = obj["sni"]?.asStr() ?: tlsObj?.get("server_name")?.asStr()
                val trObj = obj["transport"] as? JsonObject
                val wsOpts = obj["ws-opts"] as? JsonObject
                val grpcOpts = obj["grpc-opts"] as? JsonObject
                val network = (trObj?.get("type")?.asStr() ?: obj["network"]?.asStr() ?: "tcp").lowercase(Locale.ROOT)
                val skipCert = obj["skip-cert-verify"]?.asBool() ?: tlsObj?.get("insecure")?.asBool() ?: false
                ServerNode(
                    id = stableId("trojan", "$server:$port:$password:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.TROJAN,
                    server = server,
                    port = port,
                    credential = password,
                    tls = true,
                    sni = sni,
                    fingerprint = obj["client-fingerprint"]?.asStr(),
                    skipCertVerify = skipCert,
                    transport = TransportParams(
                        network = network,
                        path = (wsOpts ?: trObj)?.get("path")?.asStr(),
                        host = (wsOpts?.get("headers") as? JsonObject)?.get("Host")?.asStr(),
                        serviceName = grpcOpts?.get("grpc-service-name")?.asStr() ?: trObj?.get("service_name")?.asStr(),
                    ),
                    rawProxyConfigJson = rawProxyJson,
                    insecure = isNodeInsecure(Protocol.TROJAN, true, skipCert),
                )
            }
            "ss", "shadowsocks" -> {
                val cipher = (obj["cipher"] ?: obj["method"])?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                val password = obj["password"]?.asStr() ?: return null
                ServerNode(
                    id = stableId("ss", "$server:$port:$cipher:$password:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.SHADOWSOCKS,
                    server = server,
                    port = port,
                    credential = password,
                    cipher = cipher,
                    rawProxyConfigJson = rawProxyJson,
                    insecure = isNodeInsecure(Protocol.SHADOWSOCKS, false, false, cipher = cipher),
                )
            }
            "tuic" -> {
                val uuid = obj["uuid"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                val pw = obj["password"]?.asStr().orEmpty()
                val tlsObj = obj["tls"] as? JsonObject
                val skipCert = obj["skip-cert-verify"]?.asBool() ?: tlsObj?.get("insecure")?.asBool() ?: false
                ServerNode(
                    id = stableId("tuic", "$server:$port:$uuid:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.TUIC,
                    server = server,
                    port = port,
                    credential = uuid,
                    cipher = pw.takeIf { it.isNotEmpty() },
                    tls = true,
                    sni = obj["sni"]?.asStr() ?: tlsObj?.get("server_name")?.asStr(),
                    alpn = listOf("h3"),
                    skipCertVerify = skipCert,
                    transport = TransportParams(network = "udp"),
                    rawProxyConfigJson = rawProxyJson,
                    insecure = isNodeInsecure(Protocol.TUIC, true, skipCert),
                )
            }
            "wireguard", "wg" -> {
                val priv = (obj["private-key"] ?: obj["private_key"])?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                val pub = (obj["public-key"] ?: obj["peer_public_key"] ?: firstPeer?.get("public_key"))?.asStr()?.trim().orEmpty()
                val extraMap = linkedMapOf<String, JsonElement>()
                val ip = obj["ip"]?.asStr()
                    ?: (obj["address"] as? JsonArray)?.firstOrNull()?.asStr()
                    ?: (obj["local_address"] as? JsonArray)?.firstOrNull()?.asStr()
                if (!ip.isNullOrBlank()) extraMap["ip"] = JsonPrimitive(ip)
                obj["mtu"]?.asInt()?.let { extraMap["mtu"] = JsonPrimitive(it) }
                ServerNode(
                    id = stableId("wg", "$server:$port:$pub:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.WIREGUARD,
                    server = server,
                    port = port,
                    credential = priv,
                    reality = if (pub.isNotEmpty()) RealityParams(publicKey = pub) else null,
                    transport = TransportParams(network = "udp"),
                    rawProxyConfigJson = rawProxyJson,
                    extraParamsJson = if (extraMap.isNotEmpty()) json.encodeToString(JsonObject.serializer(), JsonObject(extraMap)) else null,
                )
            }
            "anytls" -> {
                val pw = obj["password"]?.asStr() ?: return null
                val tlsObj = obj["tls"] as? JsonObject
                val skipCert = obj["skip-cert-verify"]?.asBool() ?: false
                ServerNode(
                    id = stableId("anytls", "$server:$port:$pw:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.ANYTLS,
                    server = server,
                    port = port,
                    credential = pw,
                    tls = true,
                    sni = obj["sni"]?.asStr() ?: tlsObj?.get("server_name")?.asStr(),
                    fingerprint = obj["client-fingerprint"]?.asStr(),
                    skipCertVerify = skipCert,
                    rawProxyConfigJson = rawProxyJson,
                    insecure = isNodeInsecure(Protocol.ANYTLS, true, skipCert),
                )
            }
            "socks5", "socks" -> {
                val user = obj["username"]?.asStr()
                val pw = obj["password"]?.asStr().orEmpty()
                val tls = obj["tls"]?.asBool() ?: false
                val skipCert = obj["skip-cert-verify"]?.asBool() ?: false
                ServerNode(
                    id = stableId("socks5", "$server:$port:${user.orEmpty()}:$pw:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.SOCKS5,
                    server = server,
                    port = port,
                    credential = pw,
                    flow = user,
                    tls = tls,
                    skipCertVerify = skipCert,
                    rawProxyConfigJson = rawProxyJson,
                    insecure = isNodeInsecure(Protocol.SOCKS5, tls, skipCert),
                )
            }
            "http" -> {
                val user = obj["username"]?.asStr()
                val pw = obj["password"]?.asStr().orEmpty()
                val tls = obj["tls"]?.asBool() ?: false
                val skipCert = obj["skip-cert-verify"]?.asBool() ?: false
                ServerNode(
                    id = stableId("http", "$server:$port:${user.orEmpty()}:$pw:$name"),
                    name = name,
                    group = group,
                    countryCode = cc,
                    protocol = Protocol.HTTP,
                    server = server,
                    port = port,
                    credential = pw,
                    flow = user,
                    tls = tls,
                    sni = obj["sni"]?.asStr(),
                    skipCertVerify = skipCert,
                    rawProxyConfigJson = rawProxyJson,
                    insecure = isNodeInsecure(Protocol.HTTP, tls, skipCert),
                )
            }
            else -> null
        }
    }

    fun parseUri(raw: String, group: String = "Импорт"): ServerNode? {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("vless://") -> parseVlessUri(trimmed, group)
            lower.startsWith("hysteria2://") || lower.startsWith("hy2://") -> parseHy2Uri(trimmed, group)
            lower.startsWith("trojan://") -> parseTrojanUri(trimmed, group)
            lower.startsWith("ss://") -> parseSsUri(trimmed, group)
            lower.startsWith("tuic://") -> parseTuicUri(trimmed, group)
            lower.startsWith("wireguard://") || lower.startsWith("wg://") -> parseWireguardUri(trimmed, group)
            lower.startsWith("anytls://") -> parseAnytlsUri(trimmed, group)
            lower.startsWith("socks5://") || lower.startsWith("socks://") -> parseSocksUri(trimmed, group)
            (lower.startsWith("http://") || lower.startsWith("https://")) && trimmed.contains("@") ->
                parseHttpUri(trimmed, group)
            else -> null
        }
    }

    private data class ParsedParts(
        val scheme: String,
        val userinfo: String,
        val host: String,
        val port: Int?,
        val query: Map<String, String>,
        val fragment: String?,
    )

    private fun splitUri(raw: String): ParsedParts? {
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = raw.substring(0, schemeEnd).lowercase(Locale.ROOT)
        var rest = raw.substring(schemeEnd + 3)

        val hashIdx = rest.indexOf('#')
        val fragment = if (hashIdx >= 0) {
            val f = percentDecode(rest.substring(hashIdx + 1)).trim().takeIf { it.isNotEmpty() }
            rest = rest.substring(0, hashIdx)
            f
        } else null

        val qIdx = rest.indexOf('?')
        val query = if (qIdx >= 0) {
            val qStr = rest.substring(qIdx + 1)
            rest = rest.substring(0, qIdx)
            parseQueryMap(qStr)
        } else emptyMap()

        rest = rest.trimEnd('/')
        val atIdx = rest.lastIndexOf('@')
        val userinfo: String
        val authority: String
        if (atIdx >= 0) {
            userinfo = rest.substring(0, atIdx)
            authority = rest.substring(atIdx + 1)
        } else {
            userinfo = ""
            authority = rest
        }

        val (host, port) = parseHostOptionalPort(authority) ?: return null
        return ParsedParts(scheme, userinfo, host, port, query, fragment)
    }

    private fun parseHostOptionalPort(raw: String): Pair<String, Int?>? {
        val clean = raw.trim().substringBefore('/')
        if (clean.isEmpty()) return null
        return if (clean.startsWith("[")) {
            val close = clean.indexOf(']')
            if (close <= 1) return null
            val host = clean.substring(1, close)
            if (!isValidServerHost(host)) return null
            val after = clean.substring(close + 1)
            val port = if (after.startsWith(":")) after.substring(1).toIntOrNull()?.takeIf { it in 1..65535 } else null
            if (after.startsWith(":") && port == null) return null
            host to port
        } else {
            val colon = clean.lastIndexOf(':')
            if (colon > 0 && clean.indexOf(':') == colon) {
                val host = clean.substring(0, colon)
                if (!isValidServerHost(host)) return null
                val port = clean.substring(colon + 1).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                host to port
            } else {
                if (!isValidServerHost(clean)) return null
                clean to null
            }
        }
    }

    private fun parseHostRequiredPort(raw: String): Pair<String, Int>? {
        val (h, p) = parseHostOptionalPort(raw) ?: return null
        return if (p != null && p in 1..65535) h to p else null
    }

    private fun parseVlessUri(raw: String, group: String): ServerNode? {
        val p = splitUri(raw) ?: return null
        val uuid = percentDecode(p.userinfo).trim().takeIf { it.isNotEmpty() } ?: return null
        val port = p.port ?: 443
        val rawName = p.fragment ?: "${p.host}:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        val q = p.query
        val security = q["security"]?.lowercase(Locale.ROOT) ?: "none"
        val tls = security == "tls" || security == "reality"
        val sni = q["sni"]?.takeIf { it.isNotEmpty() }
        val fp = q["fp"]?.takeIf { it.isNotEmpty() } ?: "chrome"
        val flow = q["flow"]?.takeIf { it.isNotEmpty() }
        val alpn = q["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val skipCert = (q["allowinsecure"] ?: q["insecure"])?.let { it == "1" || it.equals("true", true) } ?: false
        val reality = if (security == "reality") {
            q["pbk"]?.takeIf { it.isNotEmpty() }?.let { pbk ->
                RealityParams(
                    publicKey = pbk,
                    shortId = q["sid"].orEmpty(),
                    spiderX = q["spx"]?.takeIf { it.isNotEmpty() },
                )
            }
        } else null
        val network = q["type"]?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: "tcp"
        val transport = TransportParams(
            network = network,
            path = q["path"]?.takeIf { it.isNotEmpty() },
            host = q["host"]?.takeIf { it.isNotEmpty() },
            mode = q["mode"]?.takeIf { it.isNotEmpty() },
            serviceName = q["servicename"]?.takeIf { it.isNotEmpty() },
        )
        return ServerNode(
            id = stableId("vless", "${p.host}:$port:$uuid:$network:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.VLESS,
            server = p.host,
            port = port,
            credential = uuid,
            flow = flow,
            tls = tls,
            sni = sni,
            alpn = alpn,
            fingerprint = fp,
            skipCertVerify = skipCert,
            reality = reality,
            transport = transport,
            rawUri = raw,
            insecure = isNodeInsecure(Protocol.VLESS, tls, skipCert, hasReality = reality != null),
        )
    }

    private fun parseHy2Uri(raw: String, group: String): ServerNode? {
        val p = splitUri(raw) ?: return null
        val port = p.port ?: 443
        val credential = if (p.userinfo.contains(":")) {
            val idx = p.userinfo.indexOf(':')
            "${percentDecode(p.userinfo.substring(0, idx))}:${percentDecode(p.userinfo.substring(idx + 1))}"
        } else {
            percentDecode(p.userinfo)
        }
        val rawName = p.fragment ?: "${p.host}:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        val q = p.query
        val obfs = q["obfs"]?.takeIf { it.isNotEmpty() && !it.equals("none", true) }?.let { kind ->
            ObfsParams(
                kind = kind.lowercase(Locale.ROOT),
                password = q["obfs-password"].orEmpty(),
                minPacketSize = q["obfs-min-packet-size"]?.toIntOrNull(),
                maxPacketSize = q["obfs-max-packet-size"]?.toIntOrNull(),
            )
        }
        val alpn = q["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() } ?: listOf("h3")
        val skipCert = (q["insecure"] ?: q["allowinsecure"])?.let { it == "1" || it.equals("true", true) } ?: false
        val obfsTag = obfs?.kind ?: "plain"
        return ServerNode(
            id = stableId("hy2", "${p.host}:$port:$credential:$obfsTag:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.HYSTERIA2,
            server = p.host,
            port = port,
            mport = q["mport"]?.takeIf { it.isNotEmpty() },
            credential = credential,
            tls = true,
            sni = q["sni"]?.takeIf { it.isNotEmpty() },
            alpn = alpn,
            skipCertVerify = skipCert,
            pinSha256 = q["pinsha256"]?.takeIf { it.isNotEmpty() },
            obfs = obfs,
            upMbps = (q["upmbps"] ?: q["up"])?.let(::parseBandwidthMbps),
            downMbps = (q["downmbps"] ?: q["down"])?.let(::parseBandwidthMbps),
            transport = TransportParams(network = "udp"),
            rawUri = raw,
            insecure = isNodeInsecure(Protocol.HYSTERIA2, true, skipCert),
        )
    }

    private fun parseTrojanUri(raw: String, group: String): ServerNode? {
        val p = splitUri(raw) ?: return null
        val password = percentDecode(p.userinfo).takeIf { it.isNotEmpty() } ?: return null
        val port = p.port ?: 443
        val rawName = p.fragment ?: "${p.host}:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        val q = p.query
        val network = q["type"]?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: "tcp"
        val skipCert = (q["allowinsecure"] ?: q["insecure"])?.let { it == "1" || it.equals("true", true) } ?: false
        return ServerNode(
            id = stableId("trojan", "${p.host}:$port:$password:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.TROJAN,
            server = p.host,
            port = port,
            credential = password,
            tls = true,
            sni = q["sni"]?.takeIf { it.isNotEmpty() },
            alpn = q["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
            fingerprint = q["fp"]?.takeIf { it.isNotEmpty() },
            skipCertVerify = skipCert,
            transport = TransportParams(
                network = network,
                path = q["path"]?.takeIf { it.isNotEmpty() },
                host = q["host"]?.takeIf { it.isNotEmpty() },
                serviceName = q["servicename"]?.takeIf { it.isNotEmpty() },
            ),
            rawUri = raw,
            insecure = isNodeInsecure(Protocol.TROJAN, true, skipCert),
        )
    }

    private fun parseSsUri(raw: String, group: String): ServerNode? {
        var rest = raw.substring(5)
        val hashIdx = rest.indexOf('#')
        val frag = if (hashIdx >= 0) {
            val f = percentDecode(rest.substring(hashIdx + 1)).trim().takeIf { it.isNotEmpty() }
            rest = rest.substring(0, hashIdx)
            f
        } else null
        val qIdx = rest.indexOf('?')
        if (qIdx >= 0) rest = rest.substring(0, qIdx)
        val body = rest.trim().trimEnd('/')

        val atIdx = body.lastIndexOf('@')
        val method: String
        val password: String
        val server: String
        val port: Int
        if (atIdx >= 0) {
            val userinfo = body.substring(0, atIdx)
            val hostport = body.substring(atIdx + 1)
            val (h, prt) = parseHostRequiredPort(hostport) ?: return null
            server = h; port = prt
            val decoded = if (userinfo.contains(":")) percentDecode(userinfo)
            else decodeBase64Any(userinfo)?.toString(StandardCharsets.UTF_8) ?: return null
            val colon = decoded.indexOf(':')
            if (colon <= 0) return null
            method = decoded.substring(0, colon).trim()
            password = decoded.substring(colon + 1)
        } else {
            val decoded = decodeBase64Any(body)?.toString(StandardCharsets.UTF_8) ?: return null
            val dAt = decoded.lastIndexOf('@')
            if (dAt <= 0) return null
            val userinfo = decoded.substring(0, dAt)
            val hostport = decoded.substring(dAt + 1)
            val (h, prt) = parseHostRequiredPort(hostport) ?: return null
            server = h; port = prt
            val colon = userinfo.indexOf(':')
            if (colon <= 0) return null
            method = userinfo.substring(0, colon).trim()
            password = userinfo.substring(colon + 1)
        }
        if (method.isEmpty() || server.isEmpty()) return null
        val rawName = frag ?: "$server:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        return ServerNode(
            id = stableId("ss", "$server:$port:$method:$password:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.SHADOWSOCKS,
            server = server,
            port = port,
            credential = password,
            cipher = method,
            rawUri = raw,
            insecure = isNodeInsecure(Protocol.SHADOWSOCKS, false, false, cipher = method),
        )
    }

    private fun parseTuicUri(raw: String, group: String): ServerNode? {
        val p = splitUri(raw) ?: return null
        val port = p.port ?: 443
        val colon = p.userinfo.indexOf(':')
        val uuid = if (colon >= 0) percentDecode(p.userinfo.substring(0, colon)) else percentDecode(p.userinfo)
        if (uuid.isEmpty()) return null
        val pw = if (colon >= 0) percentDecode(p.userinfo.substring(colon + 1)) else ""
        val q = p.query
        val rawName = p.fragment ?: "${p.host}:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        val extra = linkedMapOf<String, JsonElement>()
        q["congestion_control"]?.takeIf { it.isNotEmpty() }?.let { extra["congestion-controller"] = JsonPrimitive(it) }
        q["udp_relay_mode"]?.takeIf { it.isNotEmpty() }?.let { extra["udp-relay-mode"] = JsonPrimitive(it) }
        val skipCert = (q["allowinsecure"] ?: q["allow_insecure"] ?: q["insecure"])
            ?.let { it == "1" || it.equals("true", true) } ?: false
        return ServerNode(
            id = stableId("tuic", "${p.host}:$port:$uuid:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.TUIC,
            server = p.host,
            port = port,
            credential = uuid,
            cipher = pw.takeIf { it.isNotEmpty() },
            tls = true,
            sni = q["sni"]?.takeIf { it.isNotEmpty() },
            alpn = q["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() } ?: listOf("h3"),
            skipCertVerify = skipCert,
            transport = TransportParams(network = "udp"),
            extraParamsJson = if (extra.isNotEmpty()) json.encodeToString(JsonObject.serializer(), JsonObject(extra)) else null,
            rawUri = raw,
            insecure = isNodeInsecure(Protocol.TUIC, true, skipCert),
        )
    }

    private fun parseWireguardUri(raw: String, group: String): ServerNode? {
        val p = splitUri(raw) ?: return null
        val priv = percentDecode(p.userinfo).takeIf { it.isNotEmpty() } ?: return null
        val port = p.port ?: 51820
        val q = p.query
        val pub = q["publickey"] ?: q["public-key"] ?: q["pk"] ?: ""
        val rawName = p.fragment ?: "${p.host}:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        val extra = linkedMapOf<String, JsonElement>()
        (q["address"] ?: q["ip"])?.takeIf { it.isNotEmpty() }?.let {
            extra["ip"] = JsonPrimitive(it.substringBefore(',').trim())
        }
        q["mtu"]?.toIntOrNull()?.let { extra["mtu"] = JsonPrimitive(it) }
        q["reserved"]?.takeIf { it.isNotEmpty() }?.let { res ->
            val nums = res.split(",").mapNotNull { it.trim().toIntOrNull() }.map { JsonPrimitive(it) }
            if (nums.isNotEmpty()) extra["reserved"] = JsonArray(nums)
        }
        return ServerNode(
            id = stableId("wg", "${p.host}:$port:$pub:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.WIREGUARD,
            server = p.host,
            port = port,
            credential = priv,
            reality = if (pub.isNotEmpty()) RealityParams(publicKey = pub) else null,
            transport = TransportParams(network = "udp"),
            extraParamsJson = if (extra.isNotEmpty()) json.encodeToString(JsonObject.serializer(), JsonObject(extra)) else null,
            rawUri = raw,
        )
    }

    private fun parseAnytlsUri(raw: String, group: String): ServerNode? {
        val p = splitUri(raw) ?: return null
        val pw = percentDecode(p.userinfo).takeIf { it.isNotEmpty() } ?: return null
        val port = p.port ?: 443
        val q = p.query
        val rawName = p.fragment ?: "${p.host}:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        val skipCert = (q["insecure"] ?: q["allowinsecure"])?.let { it == "1" || it.equals("true", true) } ?: false
        return ServerNode(
            id = stableId("anytls", "${p.host}:$port:$pw:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.ANYTLS,
            server = p.host,
            port = port,
            credential = pw,
            tls = true,
            sni = q["sni"]?.takeIf { it.isNotEmpty() },
            fingerprint = q["fp"]?.takeIf { it.isNotEmpty() },
            skipCertVerify = skipCert,
            rawUri = raw,
            insecure = isNodeInsecure(Protocol.ANYTLS, true, skipCert),
        )
    }

    private fun parseSocksUri(raw: String, group: String): ServerNode? {
        val p = splitUri(raw) ?: return null
        val port = p.port ?: 1080
        val colon = p.userinfo.indexOf(':')
        val user = if (colon >= 0) percentDecode(p.userinfo.substring(0, colon)) else percentDecode(p.userinfo).takeIf { it.isNotEmpty() }
        val pw = if (colon >= 0) percentDecode(p.userinfo.substring(colon + 1)) else ""
        val rawName = p.fragment ?: "${p.host}:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        return ServerNode(
            id = stableId("socks5", "${p.host}:$port:${user.orEmpty()}:$pw:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.SOCKS5,
            server = p.host,
            port = port,
            credential = pw,
            flow = user,
            rawUri = raw,
            insecure = isNodeInsecure(Protocol.SOCKS5, false, false),
        )
    }

    private fun parseHttpUri(raw: String, group: String): ServerNode? {
        val p = splitUri(raw) ?: return null
        val isHttps = p.scheme == "https"
        val port = p.port ?: if (isHttps) 443 else 8080
        val colon = p.userinfo.indexOf(':')
        val user = if (colon >= 0) percentDecode(p.userinfo.substring(0, colon)) else percentDecode(p.userinfo).takeIf { it.isNotEmpty() }
        val pw = if (colon >= 0) percentDecode(p.userinfo.substring(colon + 1)) else ""
        val rawName = p.fragment ?: "${p.host}:$port"
        val cc = detectCountryCode(rawName)
        val name = Formatters.cleanNodeName(rawName, cc)
        return ServerNode(
            id = stableId("http", "${p.host}:$port:${user.orEmpty()}:$pw:$name"),
            name = name,
            group = group,
            countryCode = cc,
            protocol = Protocol.HTTP,
            server = p.host,
            port = port,
            credential = pw,
            flow = user,
            tls = isHttps,
            rawUri = raw,
            insecure = isNodeInsecure(Protocol.HTTP, isHttps, false),
        )
    }

    private fun parseUserInfo(raw: String): Triple<Long?, Long?, Long?> {
        var upload: Long? = null
        var download: Long? = null
        var total: Long? = null
        var expire: Long? = null
        for (part in raw.split(";")) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val k = part.substring(0, eq).trim().lowercase(Locale.ROOT)
            val v = part.substring(eq + 1).trim()
            when (k) {
                "upload" -> upload = v.toLongOrNull()?.coerceAtLeast(0L)
                "download" -> download = v.toLongOrNull()?.coerceAtLeast(0L)
                "total" -> total = v.toLongOrNull()?.takeIf { it > 0L }
                "expire" -> expire = v.toLongOrNull()?.takeIf { it > 0L }
            }
        }
        val used = when {
            upload != null && download != null ->
                if (Long.MAX_VALUE - upload < download) Long.MAX_VALUE else upload + download
            upload != null -> upload
            download != null -> download
            else -> null
        }
        return Triple(used, total, expire)
    }

    private fun decodeProfileTitle(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("base64:", ignoreCase = true)) {
            val bytes = decodeBase64Any(trimmed.substring(7).trim()) ?: return null
            val decoded = bytes.toString(StandardCharsets.UTF_8).trim()
            return decoded.takeIf { it.isNotEmpty() }
        }
        return percentDecode(trimmed).trim().takeIf { it.isNotEmpty() }
    }

    private fun parseQueryMap(query: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        for (pair in query.split("&")) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = percentDecode(pair.substring(0, eq)).lowercase(Locale.ROOT)
                val v = percentDecode(pair.substring(eq + 1))
                map[k] = v
            }
        }
        return map
    }

    private fun percentDecode(input: String): String = runCatching {
        URLDecoder.decode(input.replace("+", "%2B"), StandardCharsets.UTF_8.name())
    }.getOrDefault(input)

    private fun parseBandwidthMbps(raw: String): Int? =
        raw.takeWhile { it.isDigit() }.toIntOrNull()?.takeIf { it > 0 }

    private fun decodeBase64Any(raw: String): ByteArray? {
        val compact = raw.filterNot { it.isWhitespace() }
        if (compact.isEmpty()) return null
        val padded = when (compact.length % 4) {
            2 -> "$compact=="
            3 -> "$compact="
            else -> compact
        }
        return runCatching { Base64.getDecoder().decode(padded) }.getOrNull()
            ?: runCatching { Base64.getUrlDecoder().decode(padded) }.getOrNull()
    }

    fun stableId(prefix: String, seed: String): String {
        var hash = -0x340d631b7bdddcdbL
        for (b in seed.toByteArray(StandardCharsets.UTF_8)) {
            hash = hash xor (b.toLong() and 0xFFL)
            hash *= 0x100000001b3L
        }
        return "%s-%016x".format(Locale.US, prefix, hash)
    }

    /** Scopes node IDs per subscription so identical servers across subscriptions never collide. */
    fun scopeNodesToSubscription(
        nodes: List<ServerNode>,
        subId: String,
        groupName: String,
    ): List<ServerNode> {
        val seen = HashSet<String>(nodes.size)
        return nodes.mapNotNull { node ->
            val scopedId = stableId("node-$subId", node.id)
            if (seen.add(scopedId)) {
                node.copy(id = scopedId, subId = subId, group = groupName)
            } else {
                null
            }
        }
    }

    fun nowLabel(): String = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())

    fun detectCountryCode(name: String): String? {
        var i = 0
        while (i < name.length) {
            val c1 = name.codePointAt(i)
            val len1 = Character.charCount(c1)
            if (c1 in 0x1F1E6..0x1F1FF && i + len1 < name.length) {
                val c2 = name.codePointAt(i + len1)
                if (c2 in 0x1F1E6..0x1F1FF) {
                    val a = ('A'.code + (c1 - 0x1F1E6)).toChar()
                    val b = ('A'.code + (c2 - 0x1F1E6)).toChar()
                    return "$a$b"
                }
            }
            i += len1
        }
        val upper = name.uppercase(Locale.ROOT)
        val hints = listOf(
            "FI" to listOf("FI-", "FINLAND", "HELSINKI", "ХЕЛЬСИНКИ", "ФИНЛЯНД"),
            "DE" to listOf("DE-", "GERMANY", "FRANKFURT", "BERLIN", "ГЕРМАН", "ФРАНКФУРТ"),
            "NL" to listOf("NL-", "NETHERLANDS", "AMSTERDAM", "НИДЕРЛАНД", "АМСТЕРДАМ"),
            "US" to listOf("US-", "USA", "UNITED STATES", "NEW YORK", "ASHBURN", "LOS ANGELES", "США"),
            "GB" to listOf("GB-", "UK-", "UNITED KINGDOM", "LONDON", "ВЕЛИКОБРИТ", "ЛОНДОН"),
            "FR" to listOf("FR-", "FRANCE", "PARIS", "ФРАНЦ", "ПАРИЖ"),
            "SE" to listOf("SE-", "SWEDEN", "STOCKHOLM", "ШВЕЦ", "СТОКГОЛЬМ"),
            "RU" to listOf("RU-", "RUSSIA", "MOSCOW", "SPB", "РОСС", "МОСКВ"),
            "TR" to listOf("TR-", "TURKEY", "ISTANBUL", "ТУРЦ", "СТАМБУЛ"),
            "PL" to listOf("PL-", "POLAND", "WARSAW", "ПОЛЬШ", "ВАРШАВ"),
            "EE" to listOf("EE-", "ESTONIA", "TALLINN", "ЭСТОН"),
            "LV" to listOf("LV-", "LATVIA", "RIGA", "ЛАТВ"),
            "LT" to listOf("LT-", "LITHUANIA", "VILNIUS", "ЛИТВ"),
            "CH" to listOf("CH-", "SWITZERLAND", "ZURICH", "ШВЕЙЦАР"),
            "AT" to listOf("AT-", "AUSTRIA", "VIENNA", "АВСТР"),
            "CZ" to listOf("CZ-", "CZECH", "PRAGUE", "ЧЕХ"),
            "JP" to listOf("JP-", "JAPAN", "TOKYO", "ЯПОН", "ТОКИО"),
            "SG" to listOf("SG-", "SINGAPORE", "СИНГАПУР"),
            "CA" to listOf("CA-", "CANADA", "TORONTO", "КАНАД"),
            "KZ" to listOf("KZ-", "KAZAKHSTAN", "ALMATY", "КАЗАХСТ"),
            "UA" to listOf("UA-", "UKRAINE", "KYIV", "УКРАИН"),
            "TH" to listOf("TH-", "THAILAND", "BANGKOK", "ТАИЛАНД"),
        )
        return hints.firstOrNull { (_, keys) -> keys.any { upper.contains(it) } }?.first
    }

    private fun parseStringList(el: JsonElement?): List<String> =
        (el as? JsonArray)?.mapNotNull { it.asStr() } ?: emptyList()

    private fun JsonElement.asStr(): String? =
        (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    private fun JsonElement.asBool(): Boolean? =
        (this as? JsonPrimitive)?.booleanOrNull

    private fun JsonElement.asInt(): Int? =
        (this as? JsonPrimitive)?.intOrNull
}
