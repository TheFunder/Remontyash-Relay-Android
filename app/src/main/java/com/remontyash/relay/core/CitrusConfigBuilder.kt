package com.remontyash.relay.core

import com.remontyash.relay.data.Protocol
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.ServerNode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Locale

data class BuiltCitrusConfig(
    val yaml: String,
    val selectedProxyName: String,
    val nodeIdToProxyName: Map<String, String>,
)

object CitrusConfigBuilder {
    private val json = Json { ignoreUnknownKeys = true }

    private val RESERVED_PROXY_NAMES = setOf(
        "proxy",
        "auto",
        "direct",
        "reject",
        "reject-drop",
        "pass",
        "compatible",
        "global",
    )

    private val VALID_CLIENT_FINGERPRINTS = setOf("chrome", "firefox", "safari", "random")
    private val VALID_RULE_TYPES = setOf(
        "DOMAIN-SUFFIX",
        "DOMAIN",
        "DOMAIN-KEYWORD",
        "IP-CIDR",
        "IP-CIDR6",
        "GEOSITE",
        "GEOIP",
        "PROCESS-NAME",
    )
    private val VALID_RULE_ACTIONS = setOf("DIRECT", "PROXY", "REJECT")
    private val PORTS_VALUE_REGEX = Regex("""^[0-9,\-\s]+$""")

    private val ALLOWED_RAW_PROXY_KEYS = setOf(
        "type",
        "server",
        "port",
        "udp",
        "uuid",
        "password",
        "cipher",
        "flow",
        "network",
        "tls",
        "servername",
        "sni",
        "alpn",
        "client-fingerprint",
        "skip-cert-verify",
        "fingerprint",
        "packet-encoding",
        "reality-opts",
        "ws-opts",
        "grpc-opts",
        "h2-opts",
        "http-opts",
        "xhttp-opts",
        "ports",
        "mport",
        "up",
        "down",
        "obfs",
        "obfs-password",
        "obfs-min-packet-size",
        "obfs-max-packet-size",
        "auth-str",
        "hop-interval",
        "congestion-controller",
        "udp-relay-mode",
        "reduce-rtt",
        "disable-sni",
        "heartbeat-interval",
        "request-timeout",
        "max-udp-relay-packet-size",
        "fast-open",
        "ip",
        "ipv6",
        "private-key",
        "public-key",
        "pre-shared-key",
        "reserved",
        "mtu",
        "peers",
        "remote-dns-resolve",
        "dns",
        "username",
        "idle-session-check-interval",
        "idle-session-timeout",
        "min-idle-session",
        "udp-over-tcp",
        "udp-over-tcp-version",
        "encryption",
        "header",
        "headers",
        "path",
        "host",
        "mode",
    )

    internal fun resolveDnsServers(dnsPreset: String, customDnsUrl: String): List<String> {
        val defaultYandex = listOf(
            "https://common.dot.dns.yandex.net/dns-query",
            "https://dns.quad9.net/dns-query",
        )
        return when (dnsPreset.trim().lowercase(Locale.ROOT)) {
            "cloudflare" -> listOf("https://1.1.1.1/dns-query", "https://1.0.0.1/dns-query")
            "quad9" -> listOf("https://dns.quad9.net/dns-query", "https://9.9.9.9/dns-query")
            "adguard" -> listOf("https://dns.adguard-dns.com/dns-query", "https://unfiltered.adguard-dns.com/dns-query")
            "custom" -> {
                val cleaned = sanitizeCustomDnsUrl(customDnsUrl)
                if (cleaned != null) listOf(cleaned) else defaultYandex
            }
            else -> defaultYandex
        }
    }

    internal fun sanitizeCustomDnsUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() || it.isWhitespace() }) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        if (!lower.startsWith("https://") && !lower.startsWith("tls://") && !lower.startsWith("quic://")) {
            return null
        }
        val afterScheme = trimmed.substringAfter("://")
        val hostPort = afterScheme.substringBefore('/').substringBefore('?')
        if (hostPort.isEmpty() || hostPort.contains('@')) return null
        return trimmed
    }

    fun validateCustomRule(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() || it == '"' || it == '\'' }) return null
        val parts = trimmed.split(',').map { it.trim() }
        if (parts.size !in 3..4) return null
        val type = parts[0].uppercase(Locale.ROOT)
        val value = parts[1]
        val action = parts[2].uppercase(Locale.ROOT)
        if (type !in VALID_RULE_TYPES) return null
        if (value.isEmpty() || value.any { it.isWhitespace() }) return null
        if (action !in VALID_RULE_ACTIONS) return null
        if (parts.size == 4) {
            val opt = parts[3].lowercase(Locale.ROOT)
            if (opt != "no-resolve" || type !in setOf("IP-CIDR", "IP-CIDR6", "GEOIP")) return null
            return "$type,$value,$action,no-resolve"
        }
        return "$type,$value,$action"
    }

    fun buildConfig(
        selected: ServerNode,
        allNodes: List<ServerNode>,
        routing: RoutingMode,
        ipv6: Boolean = false,
        bypassLan: Boolean = true,
        debugLogging: Boolean = false,
        rejectInsecureTls: Boolean = false,
        dnsPreset: String = "yandex_doh",
        customDnsUrl: String = "",
        fakeIpEnabled: Boolean = true,
        clientFingerprint: String = "",
        autoFastestEnabled: Boolean = false,
        adblockEnabled: Boolean = false,
        customRules: List<String> = emptyList(),
    ): BuiltCitrusConfig {
        val ordered = buildList {
            add(selected)
            allNodes.forEach { if (it.id != selected.id) add(it) }
        }

        val usedNamesLower = linkedSetOf<String>().apply { addAll(RESERVED_PROXY_NAMES) }
        val idToName = linkedMapOf<String, String>()
        val proxiesList = mutableListOf<JsonObject>()
        val proxyNames = mutableListOf<JsonElement>()

        for (node in ordered) {
            if (idToName.containsKey(node.id)) continue
            val rawType = node.rawProxyConfigJson?.let { raw ->
                runCatching { json.parseToJsonElement(raw).jsonObject["type"] }
                    .getOrNull()
                    ?.let { (it as? JsonPrimitive)?.content }
            }
            if (rawType.equals("vmess", ignoreCase = true)) continue

            val baseName = node.name.trim().ifEmpty { "${node.server}:${node.port}" }
            var candidate = baseName
            var suffix = 2
            while (!usedNamesLower.add(candidate.lowercase(Locale.ROOT))) {
                candidate = "$baseName #$suffix"
                suffix++
            }
            proxiesList.add(nodeToProxyObject(node, candidate, rejectInsecureTls = rejectInsecureTls))
            proxyNames.add(JsonPrimitive(candidate))
            idToName[node.id] = candidate
        }

        require(proxiesList.isNotEmpty()) {
            "В профиле нет поддерживаемых серверов (vmess не поддерживается)"
        }

        val rules = buildList {
            if (bypassLan) {
                add(JsonPrimitive("IP-CIDR,127.0.0.0/8,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,10.0.0.0/8,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,100.64.0.0/10,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,172.16.0.0/12,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,192.168.0.0/16,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,169.254.0.0/16,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,224.0.0.0/4,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR6,::1/128,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR6,fc00::/7,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR6,fe80::/10,DIRECT,no-resolve"))
            }
            if (!ipv6) {
                add(JsonPrimitive("IP-CIDR6,::/0,REJECT,no-resolve"))
            }
            if (adblockEnabled) {
                add(JsonPrimitive("GEOSITE,category-ads-all,REJECT"))
            }
            customRules.mapNotNull(::validateCustomRule).distinct().forEach { rule ->
                add(JsonPrimitive(rule))
            }
            when (routing) {
                RoutingMode.ALL_EXCEPT_RU -> {
                    add(JsonPrimitive("GEOSITE,category-ru,DIRECT"))
                    add(JsonPrimitive("GEOIP,RU,DIRECT"))
                    add(JsonPrimitive("MATCH,PROXY"))
                }
                RoutingMode.GLOBAL -> {
                    add(JsonPrimitive("MATCH,PROXY"))
                }
                RoutingMode.ONLY_RU -> {
                    add(JsonPrimitive("GEOSITE,category-ru,PROXY"))
                    add(JsonPrimitive("GEOIP,RU,PROXY"))
                    add(JsonPrimitive("MATCH,DIRECT"))
                }
            }
        }

        val dnsServers = resolveDnsServers(dnsPreset, customDnsUrl)
        val dnsMap = linkedMapOf<String, JsonElement>(
            "enable" to JsonPrimitive(true),
            "ipv6" to JsonPrimitive(ipv6),
            "use-hosts" to JsonPrimitive(false),
            "respect-rules" to JsonPrimitive(true),
            "cache-algorithm" to JsonPrimitive("arc"),
            "enhanced-mode" to JsonPrimitive(if (fakeIpEnabled) "fake-ip" else "redir-host"),
        )
        if (fakeIpEnabled) {
            dnsMap["fake-ip-range"] = JsonPrimitive("198.18.0.1/16")
            dnsMap["fake-ip-filter-mode"] = JsonPrimitive("blacklist")
            dnsMap["fake-ip-filter"] = JsonArray(
                listOf(
                    "*.lan",
                    "*.local",
                    "localhost.ptlogin2.qq.com",
                    "+.msftconnecttest.com",
                    "+.msftncsi.com",
                    "time.*.com",
                    "ntp.*.com",
                ).map(::JsonPrimitive)
            )
        }
        dnsMap["proxy-server-nameserver"] = JsonArray(
            listOf("https://1.1.1.1/dns-query", "https://9.9.9.9/dns-query", "tls://1.1.1.1:853")
                .map(::JsonPrimitive)
        )
        dnsMap["default-nameserver"] = JsonArray(listOf("1.1.1.1", "9.9.9.9").map(::JsonPrimitive))
        dnsMap["nameserver"] = JsonArray(dnsServers.map(::JsonPrimitive))
        dnsMap["nameserver-policy"] = JsonObject(
            buildMap {
                put("*.lan", JsonPrimitive("system"))
                put("*.local", JsonPrimitive("system"))
                if (routing == RoutingMode.ALL_EXCEPT_RU) {
                    put(
                        "geosite:category-ru",
                        JsonArray(listOf("https://common.dot.dns.yandex.net/dns-query").map(::JsonPrimitive)),
                    )
                }
            }
        )

        val proxyGroups = buildList {
            val useAuto = autoFastestEnabled && proxyNames.size > 1
            val selectMembers = if (useAuto) {
                listOf(JsonPrimitive("AUTO")) + proxyNames
            } else {
                proxyNames
            }
            add(
                JsonObject(
                    mapOf(
                        "name" to JsonPrimitive("PROXY"),
                        "type" to JsonPrimitive("select"),
                        "proxies" to JsonArray(selectMembers),
                    )
                )
            )
            if (useAuto) {
                add(
                    JsonObject(
                        mapOf(
                            "name" to JsonPrimitive("AUTO"),
                            "type" to JsonPrimitive("url-test"),
                            "url" to JsonPrimitive("https://cp.cloudflare.com/generate_204"),
                            "interval" to JsonPrimitive(300),
                            "tolerance" to JsonPrimitive(50),
                            "proxies" to JsonArray(proxyNames),
                        )
                    )
                )
            }
        }

        val root = linkedMapOf<String, JsonElement>(
            "allow-lan" to JsonPrimitive(false),
            "mode" to JsonPrimitive("rule"),
            "log-level" to JsonPrimitive(if (debugLogging) "info" else "warning"),
            "ipv6" to JsonPrimitive(ipv6),
            "unified-delay" to JsonPrimitive(true),
            "geodata-mode" to JsonPrimitive(true),
            "geodata-loader" to JsonPrimitive("memconservative"),
            "geo-auto-update" to JsonPrimitive(false),
            "geox-url" to JsonObject(
                mapOf(
                    "geoip" to JsonPrimitive("https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geoip.dat"),
                    "geosite" to JsonPrimitive("https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geosite.dat"),
                )
            ),
            "find-process-mode" to JsonPrimitive("always"),
            "profile" to JsonObject(
                mapOf(
                    "store-selected" to JsonPrimitive(false),
                    "store-fake-ip" to JsonPrimitive(fakeIpEnabled),
                )
            ),
        )
        val normalizedFp = clientFingerprint.trim().lowercase(Locale.ROOT)
        if (normalizedFp in VALID_CLIENT_FINGERPRINTS) {
            root["global-client-fingerprint"] = JsonPrimitive(normalizedFp)
        }
        root["sniffer"] = JsonObject(
            mapOf(
                "enable" to JsonPrimitive(true),
                "force-dns-mapping" to JsonPrimitive(true),
                "parse-pure-ip" to JsonPrimitive(true),
                "override-destination" to JsonPrimitive(true),
                "sniff" to JsonObject(
                    mapOf(
                        "HTTP" to JsonObject(
                            mapOf(
                                "ports" to JsonArray(listOf(JsonPrimitive(80), JsonPrimitive("8080-8880"))),
                                "override-destination" to JsonPrimitive(true),
                            )
                        ),
                        "TLS" to JsonObject(
                            mapOf("ports" to JsonArray(listOf(JsonPrimitive(443), JsonPrimitive(8443))))
                        ),
                        "QUIC" to JsonObject(
                            mapOf("ports" to JsonArray(listOf(JsonPrimitive(443), JsonPrimitive(8443))))
                        ),
                    )
                ),
            )
        )
        root["dns"] = JsonObject(dnsMap)
        root["proxies"] = JsonArray(proxiesList)
        root["proxy-groups"] = JsonArray(proxyGroups)
        root["rules"] = JsonArray(rules)

        val selectedName = idToName[selected.id] ?: idToName.values.first()
        val yaml = renderYaml(JsonObject(root))
        return BuiltCitrusConfig(
            yaml = yaml,
            selectedProxyName = selectedName,
            nodeIdToProxyName = idToName,
        )
    }

    fun buildSingleProxyYaml(node: ServerNode, rejectInsecureTls: Boolean = false): String {
        val obj = nodeToProxyObject(
            node,
            node.name.ifBlank { "${node.server}:${node.port}" },
            rejectInsecureTls = rejectInsecureTls,
        )
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    fun nodeToProxyObject(
        node: ServerNode,
        uniqueName: String,
        rejectInsecureTls: Boolean = false,
    ): JsonObject {
        node.rawProxyConfigJson?.let { raw ->
            runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()?.let { parsed ->
                val rawType = (parsed["type"] as? JsonPrimitive)?.content?.lowercase(Locale.ROOT)
                val map = linkedMapOf<String, JsonElement>()
                for ((k, v) in parsed) {
                    if (k !in ALLOWED_RAW_PROXY_KEYS) continue
                    if (k == "dns" && rawType != "wireguard" && rawType != "wg") continue
                    if (k == "ports" || k == "mport") {
                        val s = (v as? JsonPrimitive)?.content ?: continue
                        if (!PORTS_VALUE_REGEX.matches(s)) continue
                    }
                    if (k == "hop-interval") {
                        val n = (v as? JsonPrimitive)?.content?.toIntOrNull()
                        if (n == null || n <= 0) continue
                    }
                    map[k] = v
                }
                map["name"] = JsonPrimitive(uniqueName)
                if (!map.containsKey("udp")) map["udp"] = JsonPrimitive(true)
                if (rejectInsecureTls) {
                    map["skip-cert-verify"] = JsonPrimitive(false)
                }
                return JsonObject(map)
            }
        }

        val effectiveSkipCert = node.skipCertVerify && !rejectInsecureTls

        val m = linkedMapOf<String, JsonElement>(
            "name" to JsonPrimitive(uniqueName),
            "server" to JsonPrimitive(node.server),
            "port" to JsonPrimitive(node.port),
            "udp" to JsonPrimitive(true),
        )

        when (node.protocol) {
            Protocol.HYSTERIA2 -> {
                m["type"] = JsonPrimitive("hysteria2")
                m["password"] = JsonPrimitive(node.credential)
                node.mport?.takeIf { PORTS_VALUE_REGEX.matches(it) }?.let { m["ports"] = JsonPrimitive(it) }
                node.upMbps?.let { m["up"] = JsonPrimitive("$it mbps") }
                node.downMbps?.let { m["down"] = JsonPrimitive("$it mbps") }
                node.obfs?.let { obfs ->
                    m["obfs"] = JsonPrimitive(obfs.kind)
                    if (obfs.password.isNotEmpty()) m["obfs-password"] = JsonPrimitive(obfs.password)
                    obfs.minPacketSize?.let { m["obfs-min-packet-size"] = JsonPrimitive(it) }
                    obfs.maxPacketSize?.let { m["obfs-max-packet-size"] = JsonPrimitive(it) }
                }
                node.sni?.let { m["sni"] = JsonPrimitive(it) }
                if (node.alpn.isNotEmpty()) m["alpn"] = JsonArray(node.alpn.map(::JsonPrimitive))
                if (effectiveSkipCert) m["skip-cert-verify"] = JsonPrimitive(true)
                node.pinSha256?.let { m["fingerprint"] = JsonPrimitive(it) }
            }
            Protocol.VLESS -> {
                m["type"] = JsonPrimitive("vless")
                m["uuid"] = JsonPrimitive(node.credential)
                m["tls"] = JsonPrimitive(node.tls)
                node.flow?.let { m["flow"] = JsonPrimitive(it) }
                node.sni?.let { m["servername"] = JsonPrimitive(it) }
                node.fingerprint?.let { m["client-fingerprint"] = JsonPrimitive(it) }
                if (effectiveSkipCert) m["skip-cert-verify"] = JsonPrimitive(true)
                if (node.alpn.isNotEmpty()) m["alpn"] = JsonArray(node.alpn.map(::JsonPrimitive))
                node.reality?.let { r ->
                    val rm = linkedMapOf<String, JsonElement>("public-key" to JsonPrimitive(r.publicKey))
                    if (r.shortId.isNotEmpty()) rm["short-id"] = JsonPrimitive(r.shortId)
                    m["reality-opts"] = JsonObject(rm)
                }
                val net = node.transport.network
                m["network"] = JsonPrimitive(net)
                when (net) {
                    "ws" -> {
                        val ws = linkedMapOf<String, JsonElement>(
                            "path" to JsonPrimitive(node.transport.path ?: "/")
                        )
                        node.transport.host?.let { ws["headers"] = JsonObject(mapOf("Host" to JsonPrimitive(it))) }
                        m["ws-opts"] = JsonObject(ws)
                    }
                    "grpc" -> {
                        node.transport.serviceName?.let {
                            m["grpc-opts"] = JsonObject(mapOf("grpc-service-name" to JsonPrimitive(it)))
                        }
                    }
                    "xhttp", "splithttp" -> {
                        val xh = linkedMapOf<String, JsonElement>(
                            "path" to JsonPrimitive(node.transport.path ?: "/")
                        )
                        node.transport.host?.let { xh["host"] = JsonPrimitive(it) }
                        node.transport.mode?.let { xh["mode"] = JsonPrimitive(it) }
                        m["xhttp-opts"] = JsonObject(xh)
                    }
                }
            }
            Protocol.TROJAN -> {
                m["type"] = JsonPrimitive("trojan")
                m["password"] = JsonPrimitive(node.credential)
                node.sni?.let { m["sni"] = JsonPrimitive(it) }
                node.fingerprint?.let { m["client-fingerprint"] = JsonPrimitive(it) }
                if (effectiveSkipCert) m["skip-cert-verify"] = JsonPrimitive(true)
                if (node.alpn.isNotEmpty()) m["alpn"] = JsonArray(node.alpn.map(::JsonPrimitive))
                val net = node.transport.network
                if (net != "tcp") m["network"] = JsonPrimitive(net)
                if (net == "ws") {
                    val ws = linkedMapOf<String, JsonElement>("path" to JsonPrimitive(node.transport.path ?: "/"))
                    node.transport.host?.let { ws["headers"] = JsonObject(mapOf("Host" to JsonPrimitive(it))) }
                    m["ws-opts"] = JsonObject(ws)
                } else if (net == "grpc") {
                    node.transport.serviceName?.let {
                        m["grpc-opts"] = JsonObject(mapOf("grpc-service-name" to JsonPrimitive(it)))
                    }
                }
            }
            Protocol.SHADOWSOCKS -> {
                m["type"] = JsonPrimitive("ss")
                m["cipher"] = JsonPrimitive(node.cipher ?: "aes-256-gcm")
                m["password"] = JsonPrimitive(node.credential)
            }
            Protocol.TUIC -> {
                m["type"] = JsonPrimitive("tuic")
                m["uuid"] = JsonPrimitive(node.credential)
                node.cipher?.takeIf { it.isNotEmpty() }?.let { m["password"] = JsonPrimitive(it) }
                node.sni?.let { m["sni"] = JsonPrimitive(it) }
                if (node.alpn.isNotEmpty()) m["alpn"] = JsonArray(node.alpn.map(::JsonPrimitive))
                if (effectiveSkipCert) m["skip-cert-verify"] = JsonPrimitive(true)
                m["congestion-controller"] = JsonPrimitive("bbr")
                m["udp-relay-mode"] = JsonPrimitive("native")
            }
            Protocol.WIREGUARD -> {
                m["type"] = JsonPrimitive("wireguard")
                m["private-key"] = JsonPrimitive(node.credential)
                node.reality?.publicKey?.takeIf { it.isNotEmpty() }?.let { m["public-key"] = JsonPrimitive(it) }
                m["remote-dns-resolve"] = JsonPrimitive(true)
            }
            Protocol.ANYTLS -> {
                m["type"] = JsonPrimitive("anytls")
                m["password"] = JsonPrimitive(node.credential)
                node.sni?.let { m["sni"] = JsonPrimitive(it) }
                node.fingerprint?.let { m["client-fingerprint"] = JsonPrimitive(it) }
                if (effectiveSkipCert) m["skip-cert-verify"] = JsonPrimitive(true)
                if (node.alpn.isNotEmpty()) m["alpn"] = JsonArray(node.alpn.map(::JsonPrimitive))
            }
            Protocol.SOCKS5 -> {
                m["type"] = JsonPrimitive("socks5")
                node.flow?.takeIf { it.isNotEmpty() }?.let { m["username"] = JsonPrimitive(it) }
                if (node.credential.isNotEmpty()) m["password"] = JsonPrimitive(node.credential)
                if (node.tls) m["tls"] = JsonPrimitive(true)
                if (effectiveSkipCert) m["skip-cert-verify"] = JsonPrimitive(true)
            }
            Protocol.HTTP -> {
                m["type"] = JsonPrimitive("http")
                node.flow?.takeIf { it.isNotEmpty() }?.let { m["username"] = JsonPrimitive(it) }
                if (node.credential.isNotEmpty()) m["password"] = JsonPrimitive(node.credential)
                if (node.tls) m["tls"] = JsonPrimitive(true)
                node.sni?.let { m["sni"] = JsonPrimitive(it) }
                if (effectiveSkipCert) m["skip-cert-verify"] = JsonPrimitive(true)
            }
        }

        node.extraParamsJson?.let { raw ->
            runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()?.forEach { (k, v) ->
                if (k in ALLOWED_RAW_PROXY_KEYS && !m.containsKey(k)) {
                    if (k == "dns" && node.protocol != Protocol.WIREGUARD) return@forEach
                    if (k == "skip-cert-verify" && rejectInsecureTls) return@forEach
                    if (k == "ports" || k == "mport") {
                        val s = (v as? JsonPrimitive)?.content ?: return@forEach
                        if (!PORTS_VALUE_REGEX.matches(s)) return@forEach
                    }
                    if (k == "hop-interval") {
                        val n = (v as? JsonPrimitive)?.content?.toIntOrNull()
                        if (n == null || n <= 0) return@forEach
                    }
                    m[k] = v
                }
            }
        }

        if (rejectInsecureTls && m.containsKey("skip-cert-verify")) {
            m["skip-cert-verify"] = JsonPrimitive(false)
        }

        return JsonObject(m)
    }

    private fun renderYaml(root: JsonObject): String {
        val sb = StringBuilder()
        appendYamlObject(sb, root, indent = 0)
        return sb.toString()
    }

    private fun appendYamlObject(sb: StringBuilder, obj: JsonObject, indent: Int) {
        val pad = "  ".repeat(indent)
        for ((k, v) in obj) {
            val safeKey = yamlKey(k)
            when (v) {
                is JsonObject -> {
                    sb.append(pad).append(safeKey).append(":\n")
                    appendYamlObject(sb, v, indent + 1)
                }
                is JsonArray -> {
                    if (v.isEmpty()) {
                        sb.append(pad).append(safeKey).append(": []\n")
                    } else {
                        sb.append(pad).append(safeKey).append(":\n")
                        appendYamlArray(sb, v, indent + 1)
                    }
                }
                else -> {
                    sb.append(pad).append(safeKey).append(": ").append(yamlValue(v)).append('\n')
                }
            }
        }
    }

    private fun appendYamlArray(sb: StringBuilder, arr: JsonArray, indent: Int) {
        val pad = "  ".repeat(indent)
        for (item in arr) {
            when (item) {
                is JsonObject -> sb.append(pad).append("- ").append(json.encodeToString(JsonObject.serializer(), item)).append('\n')
                is JsonArray -> sb.append(pad).append("- ").append(json.encodeToString(JsonArray.serializer(), item)).append('\n')
                else -> sb.append(pad).append("- ").append(yamlValue(item)).append('\n')
            }
        }
    }

    private fun yamlValue(el: JsonElement): String {
        val prim = el as? JsonPrimitive ?: return el.toString()
        return if (prim.isString) yamlScalar(prim.content) else prim.content
    }

    private fun yamlKey(k: String): String =
        if (k.matches(Regex("[A-Za-z0-9_-]+"))) k else yamlScalar(k)

    internal fun yamlScalar(s: String): String {
        val sb = StringBuilder(s.length + 2)
        sb.append('"')
        for (ch in s) {
            when {
                ch == '\\' -> sb.append("\\\\")
                ch == '"' -> sb.append("\\\"")
                ch == '\n' -> sb.append("\\n")
                ch == '\r' -> sb.append("\\r")
                ch == '\t' -> sb.append("\\t")
                ch.code in 0x00..0x1F || ch.code == 0x7F || ch == '\u0085' || ch == '\u2028' || ch == '\u2029' ->
                    sb.append("\\u%04x".format(ch.code))
                else -> sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }
}
