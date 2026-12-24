package com.remontyash.relay.core

import com.remontyash.relay.data.PerfProfile
import com.remontyash.relay.data.Protocol
import com.remontyash.relay.data.ProxyChain
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.ServerNode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Locale

data class TunProfileParams(
    val mtu: Int,
    val gso: Boolean,
    val gsoMaxSize: Int,
    val keepAliveInterval: Int,
    val tcpConcurrent: Boolean,
)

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

    /**
     * Validates a custom DNS endpoint URL against scheme, control characters,
     * embedded credentials, and SSRF/loopback/link-local hosts.
     * Returns a localized error message on failure, or `null` when valid.
     */
    fun validateCustomDnsUrl(raw: String, requireHttps: Boolean = false): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "Укажите адрес сервера DoH"
        if (trimmed.any { it.isISOControl() || it.isWhitespace() }) {
            return "Адрес содержит недопустимые символы"
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        val validScheme = if (requireHttps) {
            lower.startsWith("https://")
        } else {
            lower.startsWith("https://") || lower.startsWith("tls://") || lower.startsWith("quic://")
        }
        if (!validScheme) {
            return if (requireHttps) "Укажите адрес с https://" else "Неподдерживаемая схема DNS"
        }
        val afterScheme = trimmed.substringAfter("://")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty()) return "Укажите домен или IP сервера DoH"
        if (authority.contains('@')) return "Учётные данные в URL запрещены"
        val host = if (authority.startsWith("[")) {
            val end = authority.indexOf(']')
            if (end <= 1) return "Некорректный IPv6-адрес DoH"
            authority.substring(1, end)
        } else {
            authority.substringBefore(':')
        }
        val normHost = host.lowercase(Locale.ROOT).trimEnd('.')
        if (normHost.isEmpty()) return "Укажите домен или IP сервера DoH"
        if (normHost.endsWith(".local") || !SubscriptionParser.isValidServerHost(normHost)) {
            return "Локальные и служебные адреса DoH запрещены"
        }
        return null
    }

    internal fun sanitizeCustomDnsUrl(raw: String): String? {
        val trimmed = raw.trim()
        return if (validateCustomDnsUrl(trimmed) == null) trimmed else null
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
        if (type == "PROCESS-NAME" && (value.contains("..") || value.contains('/') || value.contains('\\'))) {
            return null
        }
        if (action !in VALID_RULE_ACTIONS) return null
        if (parts.size == 4) {
            val opt = parts[3].lowercase(Locale.ROOT)
            if (opt != "no-resolve" || type !in setOf("IP-CIDR", "IP-CIDR6", "GEOIP")) return null
            return "$type,$value,$action,no-resolve"
        }
        return "$type,$value,$action"
    }

    fun tunParamsFor(profile: PerfProfile): TunProfileParams = when (profile) {
        PerfProfile.BALANCED -> TunProfileParams(
            mtu = 1500,
            gso = true,
            gsoMaxSize = 65536,
            keepAliveInterval = 30,
            tcpConcurrent = true,
        )
        PerfProfile.LOW_LATENCY -> TunProfileParams(
            mtu = 1420,
            gso = true,
            gsoMaxSize = 65536,
            keepAliveInterval = 15,
            tcpConcurrent = true,
        )
        PerfProfile.THROUGHPUT -> TunProfileParams(
            mtu = 9000,
            gso = true,
            gsoMaxSize = 65536,
            keepAliveInterval = 60,
            tcpConcurrent = true,
        )
    }

    /**
     * Validates a multi-hop proxy chain, rejecting self-loops, missing nodes,
     * duplicate edges, and cycles in the existing chain graph.
     * Returns an error message string on failure, or `null` when valid.
     */
    fun validateProxyChain(
        name: String,
        entryNodeId: String,
        exitNodeId: String,
        existingNodeIds: Set<String>,
        existingChains: List<ProxyChain>,
    ): String? {
        if (name.trim().isEmpty()) return "Укажите название цепочки"
        if (entryNodeId.isBlank() || exitNodeId.isBlank()) return "Выберите оба сервера цепочки"
        if (entryNodeId == exitNodeId) return "Вход и выход цепочки должны различаться"
        if (entryNodeId !in existingNodeIds || exitNodeId !in existingNodeIds) {
            return "Один из выбранных серверов не найден"
        }
        if (existingChains.any { it.entryNodeId == entryNodeId && it.exitNodeId == exitNodeId }) {
            return "Такая цепочка уже существует"
        }
        // Detect directed cycle: adding entry -> exit creates a cycle if exit can already reach entry.
        val adj = HashMap<String, MutableList<String>>()
        for (c in existingChains) {
            adj.getOrPut(c.entryNodeId) { mutableListOf() }.add(c.exitNodeId)
        }
        val stack = ArrayDeque<String>()
        val visited = HashSet<String>()
        stack.addLast(exitNodeId)
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            if (cur == entryNodeId) return "Цепочка образует цикл маршрутизации"
            if (!visited.add(cur)) continue
            adj[cur]?.forEach { stack.addLast(it) }
        }
        return null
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
        perfProfile: PerfProfile = PerfProfile.BALANCED,
        useMrsRules: Boolean = true,
        hasLocalRuMrs: Boolean = false,
        proxyChains: List<ProxyChain> = emptyList(),
    ): BuiltCitrusConfig {
        val ordered = buildList {
            add(selected)
            allNodes.forEach { if (it.id != selected.id) add(it) }
        }

        val usedNamesLower = linkedSetOf<String>().apply { addAll(RESERVED_PROXY_NAMES) }
        val idToName = linkedMapOf<String, String>()
        val nodeById = linkedMapOf<String, ServerNode>()
        val proxiesList = mutableListOf<JsonObject>()
        val proxyNames = mutableListOf<JsonElement>()
        val autoNodeNames = mutableListOf<JsonElement>()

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
            val nameEl = JsonPrimitive(candidate)
            proxyNames.add(nameEl)
            autoNodeNames.add(nameEl)
            idToName[node.id] = candidate
            nodeById[node.id] = node
        }

        require(proxiesList.isNotEmpty()) {
            "В профиле нет поддерживаемых серверов (vmess не поддерживается)"
        }

        // Emit validated multi-hop ProxyChain entries using dialer-proxy (cycle-guarded).
        val acceptedChains = mutableListOf<ProxyChain>()
        for (chain in proxyChains) {
            if (validateProxyChain(chain.name, chain.entryNodeId, chain.exitNodeId, nodeById.keys, acceptedChains) != null) {
                continue
            }
            val entryName = idToName[chain.entryNodeId] ?: continue
            val exitNode = nodeById[chain.exitNodeId] ?: continue
            val baseChainName = chain.name.trim()
            var candidate = baseChainName
            var suffix = 2
            while (!usedNamesLower.add(candidate.lowercase(Locale.ROOT))) {
                candidate = "$baseChainName #$suffix"
                suffix++
            }
            val baseObj = nodeToProxyObject(exitNode, candidate, rejectInsecureTls = rejectInsecureTls)
            val chainMap = linkedMapOf<String, JsonElement>()
            chainMap.putAll(baseObj)
            chainMap["name"] = JsonPrimitive(candidate)
            chainMap["dialer-proxy"] = JsonPrimitive(entryName)
            proxiesList.add(JsonObject(chainMap))
            proxyNames.add(JsonPrimitive(candidate))
            idToName[chain.id] = candidate
            acceptedChains.add(chain)
        }

        val useMrsActive = useMrsRules && hasLocalRuMrs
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
            customRules.mapNotNull(::validateCustomRule).distinct().forEach { rule ->
                add(JsonPrimitive(rule))
            }
            if (adblockEnabled) {
                if (useMrsActive) {
                    add(JsonPrimitive("RULE-SET,ads-reject,REJECT"))
                } else {
                    add(JsonPrimitive("GEOSITE,category-ads-all,REJECT"))
                }
            }
            when (routing) {
                RoutingMode.ALL_EXCEPT_RU -> {
                    if (useMrsActive) {
                        add(JsonPrimitive("RULE-SET,ru-direct,DIRECT"))
                        add(JsonPrimitive("RULE-SET,ru-ip,DIRECT,no-resolve"))
                    } else {
                        add(JsonPrimitive("GEOSITE,category-ru,DIRECT"))
                        add(JsonPrimitive("GEOIP,RU,DIRECT"))
                    }
                    add(JsonPrimitive("MATCH,PROXY"))
                }
                RoutingMode.RU_BLOCKED -> {
                    if (useMrsActive) {
                        add(JsonPrimitive("RULE-SET,ru-blocked-domain,PROXY"))
                        add(JsonPrimitive("RULE-SET,ru-blocked-ip,PROXY,no-resolve"))
                        add(JsonPrimitive("MATCH,DIRECT"))
                    } else {
                        add(JsonPrimitive("GEOSITE,category-ru,DIRECT"))
                        add(JsonPrimitive("GEOIP,RU,DIRECT"))
                        add(JsonPrimitive("MATCH,PROXY"))
                    }
                }
                RoutingMode.GLOBAL -> {
                    add(JsonPrimitive("MATCH,PROXY"))
                }
                RoutingMode.ONLY_RU -> {
                    if (useMrsActive) {
                        add(JsonPrimitive("RULE-SET,ru-direct,PROXY"))
                        add(JsonPrimitive("RULE-SET,ru-ip,PROXY,no-resolve"))
                    } else {
                        add(JsonPrimitive("GEOSITE,category-ru,PROXY"))
                        add(JsonPrimitive("GEOIP,RU,PROXY"))
                    }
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
                if (routing == RoutingMode.ALL_EXCEPT_RU || routing == RoutingMode.RU_BLOCKED) {
                    put(
                        if (useMrsActive) "rule-set:ru-direct" else "geosite:category-ru",
                        JsonArray(listOf("https://common.dot.dns.yandex.net/dns-query").map(::JsonPrimitive)),
                    )
                }
            }
        )

        val proxyGroups = buildList {
            val useAuto = autoFastestEnabled && autoNodeNames.size > 1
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
                            "proxies" to JsonArray(autoNodeNames),
                        )
                    )
                )
            }
        }

        val tunParams = tunParamsFor(perfProfile)
        val root = linkedMapOf<String, JsonElement>(
            "allow-lan" to JsonPrimitive(false),
            "mode" to JsonPrimitive("rule"),
            "log-level" to JsonPrimitive(if (debugLogging) "info" else "warning"),
            "ipv6" to JsonPrimitive(ipv6),
            "tcp-concurrent" to JsonPrimitive(tunParams.tcpConcurrent),
            "keep-alive-interval" to JsonPrimitive(tunParams.keepAliveInterval),
            "unified-delay" to JsonPrimitive(true),
            "geodata-loader" to JsonPrimitive("memconservative"),
            "geo-auto-update" to JsonPrimitive(false),
            "geox-url" to JsonObject(
                mapOf(
                    "geoip" to JsonPrimitive("https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geoip.dat"),
                    "geosite" to JsonPrimitive("https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geosite.dat"),
                )
            ),
            "find-process-mode" to JsonPrimitive("off"),
            "geodata-mode" to JsonPrimitive(!useMrsActive),
            "profile" to JsonObject(
                mapOf(
                    "store-selected" to JsonPrimitive(false),
                    "store-fake-ip" to JsonPrimitive(fakeIpEnabled),
                )
            ),
        )
        if (useMrsActive) {
            root["rule-providers"] = JsonObject(
                mapOf(
                    "ru-direct" to JsonObject(
                        mapOf(
                            "type" to JsonPrimitive("file"),
                            "behavior" to JsonPrimitive("domain"),
                            "format" to JsonPrimitive("mrs"),
                            "path" to JsonPrimitive("./rules/category-ru.mrs"),
                        )
                    ),
                    "ru-ip" to JsonObject(
                        mapOf(
                            "type" to JsonPrimitive("file"),
                            "behavior" to JsonPrimitive("ipcidr"),
                            "format" to JsonPrimitive("mrs"),
                            "path" to JsonPrimitive("./rules/ru-ip.mrs"),
                        )
                    ),
                    "ru-blocked-domain" to JsonObject(
                        mapOf(
                            "type" to JsonPrimitive("file"),
                            "behavior" to JsonPrimitive("domain"),
                            "format" to JsonPrimitive("mrs"),
                            "path" to JsonPrimitive("./rules/ru-blocked-domain.mrs"),
                        )
                    ),
                    "ru-blocked-ip" to JsonObject(
                        mapOf(
                            "type" to JsonPrimitive("file"),
                            "behavior" to JsonPrimitive("ipcidr"),
                            "format" to JsonPrimitive("mrs"),
                            "path" to JsonPrimitive("./rules/ru-blocked-ip.mrs"),
                        )
                    ),
                    "ads-reject" to JsonObject(
                        mapOf(
                            "type" to JsonPrimitive("file"),
                            "behavior" to JsonPrimitive("domain"),
                            "format" to JsonPrimitive("mrs"),
                            "path" to JsonPrimitive("./rules/category-ads-all.mrs"),
                        )
                    ),
                )
            )
        }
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
