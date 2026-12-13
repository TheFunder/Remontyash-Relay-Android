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

data class BuiltCitrusConfig(
    val yaml: String,
    val selectedProxyName: String,
    val nodeIdToProxyName: Map<String, String>,
)

object CitrusConfigBuilder {
    private val json = Json { ignoreUnknownKeys = true }

    private val RESERVED_PROXY_NAMES = setOf(
        "proxy",
        "direct",
        "reject",
        "reject-drop",
        "pass",
        "compatible",
        "global",
    )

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

    fun buildConfig(
        selected: ServerNode,
        allNodes: List<ServerNode>,
        routing: RoutingMode,
        ipv6: Boolean = false,
        bypassLan: Boolean = true,
        debugLogging: Boolean = false,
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
            while (!usedNamesLower.add(candidate.lowercase())) {
                candidate = "$baseName #$suffix"
                suffix++
            }
            proxiesList.add(nodeToProxyObject(node, candidate))
            proxyNames.add(JsonPrimitive(candidate))
            idToName[node.id] = candidate
        }

        val rules = buildList {
            if (bypassLan) {
                add(JsonPrimitive("IP-CIDR,127.0.0.0/8,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,10.0.0.0/8,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,172.16.0.0/12,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,192.168.0.0/16,DIRECT,no-resolve"))
                add(JsonPrimitive("IP-CIDR,169.254.0.0/16,DIRECT,no-resolve"))
            }
            if (!ipv6) {
                add(JsonPrimitive("IP-CIDR6,::/0,REJECT,no-resolve"))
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

        val root = linkedMapOf<String, JsonElement>(
            "allow-lan" to JsonPrimitive(false),
            "mode" to JsonPrimitive("rule"),
            "log-level" to JsonPrimitive(if (debugLogging) "info" else "warning"),
            "ipv6" to JsonPrimitive(ipv6),
            "geodata-mode" to JsonPrimitive(true),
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
                    "store-fake-ip" to JsonPrimitive(true),
                )
            ),
            "sniffer" to JsonObject(
                mapOf(
                    "enable" to JsonPrimitive(true),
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
            ),
            "dns" to JsonObject(
                mapOf(
                    "enable" to JsonPrimitive(true),
                    "ipv6" to JsonPrimitive(ipv6),
                    "use-hosts" to JsonPrimitive(false),
                    "respect-rules" to JsonPrimitive(true),
                    "cache-algorithm" to JsonPrimitive("arc"),
                    "enhanced-mode" to JsonPrimitive("fake-ip"),
                    "fake-ip-range" to JsonPrimitive("198.18.0.1/16"),
                    "fake-ip-filter-mode" to JsonPrimitive("blacklist"),
                    "fake-ip-filter" to JsonArray(
                        listOf(
                            "*.lan",
                            "*.local",
                            "localhost.ptlogin2.qq.com",
                            "+.msftconnecttest.com",
                            "+.msftncsi.com",
                            "time.*.com",
                            "ntp.*.com",
                        ).map(::JsonPrimitive)
                    ),
                    "proxy-server-nameserver" to JsonArray(
                        listOf("https://1.1.1.1/dns-query", "https://9.9.9.9/dns-query", "tls://1.1.1.1:853")
                            .map(::JsonPrimitive)
                    ),
                    "default-nameserver" to JsonArray(listOf("1.1.1.1", "9.9.9.9").map(::JsonPrimitive)),
                    "nameserver" to JsonArray(
                        listOf("https://1.1.1.1/dns-query", "https://dns.quad9.net/dns-query").map(::JsonPrimitive)
                    ),
                    "nameserver-policy" to JsonObject(
                        buildMap {
                            put("*.lan", JsonPrimitive("system"))
                            put("*.local", JsonPrimitive("system"))
                            if (routing == RoutingMode.ALL_EXCEPT_RU) {
                                put(
                                    "geosite:category-ru",
                                    JsonArray(listOf("77.88.8.8", "77.88.8.1").map(::JsonPrimitive)),
                                )
                            }
                        }
                    ),
                )
            ),
            "proxies" to JsonArray(proxiesList),
            "proxy-groups" to JsonArray(
                listOf(
                    JsonObject(
                        mapOf(
                            "name" to JsonPrimitive("PROXY"),
                            "type" to JsonPrimitive("select"),
                            "proxies" to JsonArray(proxyNames),
                        )
                    )
                )
            ),
            "rules" to JsonArray(rules),
        )

        val selectedName = idToName[selected.id] ?: selected.name
        val yaml = renderYaml(JsonObject(root))
        return BuiltCitrusConfig(
            yaml = yaml,
            selectedProxyName = selectedName,
            nodeIdToProxyName = idToName,
        )
    }

    fun buildSingleProxyYaml(node: ServerNode): String {
        val obj = nodeToProxyObject(node, node.name.ifBlank { "${node.server}:${node.port}" })
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    fun nodeToProxyObject(node: ServerNode, uniqueName: String): JsonObject {
        node.rawProxyConfigJson?.let { raw ->
            runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()?.let { parsed ->
                val map = linkedMapOf<String, JsonElement>()
                for ((k, v) in parsed) {
                    if (k in ALLOWED_RAW_PROXY_KEYS) {
                        map[k] = v
                    }
                }
                map["name"] = JsonPrimitive(uniqueName)
                if (!map.containsKey("udp")) map["udp"] = JsonPrimitive(true)
                return JsonObject(map)
            }
        }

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
                node.mport?.let { m["ports"] = JsonPrimitive(it) }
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
                if (node.skipCertVerify) m["skip-cert-verify"] = JsonPrimitive(true)
                node.pinSha256?.let { m["fingerprint"] = JsonPrimitive(it) }
            }
            Protocol.VLESS -> {
                m["type"] = JsonPrimitive("vless")
                m["uuid"] = JsonPrimitive(node.credential)
                m["tls"] = JsonPrimitive(node.tls)
                node.flow?.let { m["flow"] = JsonPrimitive(it) }
                node.sni?.let { m["servername"] = JsonPrimitive(it) }
                node.fingerprint?.let { m["client-fingerprint"] = JsonPrimitive(it) }
                if (node.skipCertVerify) m["skip-cert-verify"] = JsonPrimitive(true)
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
                if (node.skipCertVerify) m["skip-cert-verify"] = JsonPrimitive(true)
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
                if (node.skipCertVerify) m["skip-cert-verify"] = JsonPrimitive(true)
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
                if (node.skipCertVerify) m["skip-cert-verify"] = JsonPrimitive(true)
                if (node.alpn.isNotEmpty()) m["alpn"] = JsonArray(node.alpn.map(::JsonPrimitive))
            }
            Protocol.SOCKS5 -> {
                m["type"] = JsonPrimitive("socks5")
                node.flow?.takeIf { it.isNotEmpty() }?.let { m["username"] = JsonPrimitive(it) }
                if (node.credential.isNotEmpty()) m["password"] = JsonPrimitive(node.credential)
                if (node.tls) m["tls"] = JsonPrimitive(true)
                if (node.skipCertVerify) m["skip-cert-verify"] = JsonPrimitive(true)
            }
            Protocol.HTTP -> {
                m["type"] = JsonPrimitive("http")
                node.flow?.takeIf { it.isNotEmpty() }?.let { m["username"] = JsonPrimitive(it) }
                if (node.credential.isNotEmpty()) m["password"] = JsonPrimitive(node.credential)
                if (node.tls) m["tls"] = JsonPrimitive(true)
                node.sni?.let { m["sni"] = JsonPrimitive(it) }
                if (node.skipCertVerify) m["skip-cert-verify"] = JsonPrimitive(true)
            }
        }

        node.extraParamsJson?.let { raw ->
            runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()?.forEach { (k, v) ->
                if (k in ALLOWED_RAW_PROXY_KEYS && !m.containsKey(k)) {
                    m[k] = v
                }
            }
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
                // Single-line JSON object inside YAML array is 100% valid YAML 1.2 and lossless for nested maps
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

    private fun yamlScalar(s: String): String {
        val escaped = s
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
        return "\"$escaped\""
    }
}
