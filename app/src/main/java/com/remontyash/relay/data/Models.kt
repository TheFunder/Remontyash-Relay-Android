package com.remontyash.relay.data

import kotlinx.serialization.Serializable
import java.util.Locale

enum class Protocol(val badge: String) {
    VLESS("VLESS"),
    HYSTERIA2("HY2"),
    TROJAN("TROJAN"),
    SHADOWSOCKS("SS"),
    TUIC("TUIC"),
    WIREGUARD("WG"),
    ANYTLS("ANYTLS"),
    SOCKS5("SOCKS5"),
    HTTP("HTTP");
}

enum class RoutingMode(val label: String, val subtitle: String, val shortLabel: String) {
    ALL_EXCEPT_RU("Умный (без РФ)", "Сайты и банки РФ идут напрямую, остальное — через ASTAT", "Без РФ"),
    RU_BLOCKED("Только заблокированное", "Через ASTAT идут только заблокированные ресурсы, минимум нагрузки", "Список"),
    GLOBAL("Весь трафик", "Все подключения устройства направляются через туннель", "Global"),
    ONLY_RU("Только РФ", "Через ASTAT идут только российские сайты и адреса", "РФ"),
}

enum class TunStackMode(val id: String, val label: String) {
    GVISOR("gvisor", "gVisor"),
    SYSTEM("system", "System"),
    MIPS("mips", "MIPS"),
}

enum class SplitTunnelMode(val label: String) {
    DISABLED("Все приложения"),
    ALLOW_LIST("Только выбранные"),
    DISALLOW_LIST("Исключить выбранные"),
}

enum class BackdropPreset(val id: String, val label: String) {
    SPOTIFY_WRAPPED("wrapped", "Солнечный янтарь"),
    SILICON_FROST("silicon", "Ледяной астат"),
    BIOS_MIDNIGHT("bios", "Полночный сапфир"),
    KERNEL_MATRIX("matrix", "Изумрудный нефрит"),
    THERMAL_THROTTLING("thermal", "Гранат и медь"),
    CYBERDECK_CRT("cyberdeck", "Аметист и роза"),
    GRAPHITE_CORE("graphite", "Титан и жемчуг"),
    AURORA_TEAL("aurora", "Северное сияние"),
    VELVET_SUNSET("sunset", "Бархатный закат"),
    OCEAN_ABYSS("ocean", "Глубокий океан"),
    MATCHA_MIST("matcha", "Нефритовый туман"),
    CHAMPAGNE_GOLD("champagne", "Тёплый шёлк"),
    ASTAT_OBSIDIAN("astat_obsidian", "Астат Obsidian"),
}

enum class GraphicsQuality(val id: String, val label: String) {
    AUTO("auto", "Авто"),
    HIGH("high", "Высокое"),
    BALANCED("balanced", "Баланс"),
    LITE("lite", "Лёгкий"),
}

enum class PerfProfile(val id: String, val label: String, val subtitle: String) {
    BALANCED("balanced", "Баланс", "Оптимальный баланс задержки, скорости и батареи"),
    LOW_LATENCY("low_latency", "Низкая задержка", "Приоритет отклика для игр и звонков"),
    THROUGHPUT("throughput", "Макс. скорость", "Увеличенный MTU и потоковая буферизация"),
}

@Serializable
data class ProxyChain(
    val id: String,
    val name: String,
    val entryNodeId: String,
    val exitNodeId: String,
)

data class ConnectionItem(
    val id: String,
    val host: String,
    val destinationIp: String,
    val network: String,
    val rule: String,
    val chains: List<String>,
    val uploadBytes: Long,
    val downloadBytes: Long,
    val process: String = "",
)

data class LeakAuditResult(
    val ipv4: String? = null,
    val ipv6: String? = null,
    val stunIps: List<String> = emptyList(),
    val hasLeak: Boolean = false,
    val dnsLeakWarning: Boolean = false,
    val services: List<com.remontyash.relay.core.ServiceCheck> = emptyList(),
    val checkedAt: Long = 0L,
)

@Serializable
data class RealityParams(
    val publicKey: String,
    val shortId: String = "",
    val spiderX: String? = null,
)

@Serializable
data class ObfsParams(
    val kind: String,
    val password: String = "",
    val minPacketSize: Int? = null,
    val maxPacketSize: Int? = null,
)

@Serializable
data class TransportParams(
    val network: String = "tcp",
    val path: String? = null,
    val host: String? = null,
    val mode: String? = null,
    val serviceName: String? = null,
)

@Serializable
data class ServerNode(
    val id: String,
    val name: String,
    val group: String = "Импорт",
    val subId: String? = null,
    val countryCode: String? = null,
    val protocol: Protocol,
    val server: String,
    val port: Int,
    val mport: String? = null,
    val credential: String = "",
    val flow: String? = null,
    val tls: Boolean = false,
    val sni: String? = null,
    val alpn: List<String> = emptyList(),
    val fingerprint: String? = null,
    val skipCertVerify: Boolean = false,
    val pinSha256: String? = null,
    val reality: RealityParams? = null,
    val obfs: ObfsParams? = null,
    val upMbps: Int? = null,
    val downMbps: Int? = null,
    val transport: TransportParams = TransportParams(),
    val cipher: String? = null,
    val rawProxyConfigJson: String? = null,
    val extraParamsJson: String? = null,
    val delayMs: Int? = null,
    val rawUri: String? = null,
    val insecure: Boolean = false,
)

@Serializable
data class Subscription(
    val id: String,
    val name: String,
    val url: String,
    val updatedAt: String? = null,
    val nodeCount: Int = 0,
    val lastError: String? = null,
    val isMikanPanel: Boolean = false,
    val mikanConn: String? = null,
    val updateIntervalHours: Int? = null,
    val usedBytes: Long? = null,
    val totalBytes: Long? = null,
    val expireTs: Long? = null,
    val webPageUrl: String? = null,
)

@Serializable
data class AppSettings(
    val darkMode: Boolean = true,
    val backdropPreset: BackdropPreset = BackdropPreset.SPOTIFY_WRAPPED,
    val backdropIntensity: Int = 90,
    val backdropHueShift: Int = 0,
    val backdropSaturation: Int = 105,
    val backdropSpeed: Int = 100,
    val backdropAnimated: Boolean = true,
    val opticalUiEnabled: Boolean = true,
    val opticalBackdropPreset: BackdropPreset = BackdropPreset.ASTAT_OBSIDIAN,
    val fluteStrength: Int = 88,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.AUTO,
    val hapticsEnabled: Boolean = true,
    val lastSeenVersion: String? = null,
    val tunEnabled: Boolean = true,
    val routingMode: RoutingMode = RoutingMode.ALL_EXCEPT_RU,
    val tunStack: TunStackMode = TunStackMode.GVISOR,
    val ipv6Enabled: Boolean = false,
    val bypassLan: Boolean = true,
    val autoConnectOnLaunch: Boolean = false,
    val autoPingFailover: Boolean = true,
    val selectedServerId: String? = null,
    val favoriteServerIds: List<String> = emptyList(),
    val splitTunnelMode: SplitTunnelMode = SplitTunnelMode.DISABLED,
    val splitTunnelPackages: List<String> = emptyList(),
    val sendDeviceIdentity: Boolean = true,
    val rejectInsecureTls: Boolean = false,
    val dnsPreset: String = "yandex_doh",
    val customDnsUrl: String = "",
    val fakeIpEnabled: Boolean = true,
    val clientFingerprint: String = "",
    val autoFastestEnabled: Boolean = false,
    val adblockEnabled: Boolean = false,
    val customRules: List<String> = emptyList(),
    val compactServerList: Boolean = false,
    val perfProfile: PerfProfile = PerfProfile.BALANCED,
    val useMrsRules: Boolean = true,
    val proxyChains: List<ProxyChain> = emptyList(),
)

@Serializable
data class MinigameRecords(
    val blockBlastBest: Int = 0,
    val snakeBest: Int = 0,
)

@Serializable
data class StoredRelayState(
    val schemaVersion: Int = 1,
    val settings: AppSettings = AppSettings(),
    val subscriptions: List<Subscription> = emptyList(),
    val nodes: List<ServerNode> = emptyList(),
    val records: MinigameRecords = MinigameRecords(),
)

sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data object Connecting : ConnectionState()
    data object Connected : ConnectionState()
    data object Disconnecting : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}

data class AppTrafficRow(
    val key: String,
    val displayName: String,
    val packageName: String?,
    val activeConnections: Int,
    val downBytes: Long,
    val upBytes: Long,
)

data class LogEntry(
    val timestamp: String,
    val level: String,
    val message: String,
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystem: Boolean,
)

data class GeoDatabaseStatus(
    val geoIpExists: Boolean = false,
    val geoIpSizeBytes: Long = 0L,
    val geoSiteExists: Boolean = false,
    val geoSiteSizeBytes: Long = 0L,
    val mrsReady: Boolean = false,
    val mrsCount: Int = 0,
    val mrsSizeBytes: Long = 0L,
    val lastUpdatedLabel: String = "Компактные правила .mrs",
)

object Formatters {
    private val REGEX_REMONTYASH_VPN = Regex("remontyash\\s*vpn", RegexOption.IGNORE_CASE)
    private val REGEX_REMONTYASH_RELAY = Regex("remontyash\\s*relay", RegexOption.IGNORE_CASE)
    private val REGEX_REMONTYASH = Regex("remontyash", RegexOption.IGNORE_CASE)

    fun brandLabel(raw: String): String {
        return raw
            .replace(REGEX_REMONTYASH_VPN, "ASTAT Cloud")
            .replace(REGEX_REMONTYASH_RELAY, "ASTAT")
            .replace(REGEX_REMONTYASH, "ASTAT")
    }

    fun cleanNodeName(name: String, countryCode: String?): String {
        val branded = brandLabel(name)
        val stripped = buildString {
            var i = 0
            while (i < branded.length) {
                val cp = branded.codePointAt(i)
                val count = Character.charCount(cp)
                if (cp !in 0x1F1E6..0x1F1FF) {
                    appendCodePoint(cp)
                }
                i += count
            }
        }.trim()
        val cleaned = if (!countryCode.isNullOrBlank()) {
            val upper = stripped.uppercase(Locale.ROOT)
            val cc = countryCode.uppercase(Locale.ROOT)
            when {
                upper.startsWith("$cc-") -> stripped.substring(cc.length + 1).trim()
                upper.startsWith("$cc ") -> stripped.substring(cc.length + 1).trim()
                else -> stripped
            }
        } else {
            stripped
        }
        return normalizeLegacyPrefix(cleaned).ifBlank { branded.trim() }
    }

    fun normalizeLegacyPrefix(raw: String): String {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("lumen-node-") -> "relay-node-${trimmed.substring("lumen-node-".length)}"
            lower.startsWith("lumen ") -> "Relay ${trimmed.substring("lumen ".length)}"
            else -> trimmed
        }
    }

    fun protocolChip(node: ServerNode): String {
        return when (node.protocol) {
            Protocol.VLESS -> when {
                node.reality != null && (node.transport.network == "xhttp" || node.transport.network == "splithttp") ->
                    "VLESS REALITY XHTTP"
                node.reality != null -> "VLESS REALITY"
                node.transport.network == "xhttp" || node.transport.network == "splithttp" -> "VLESS XHTTP"
                node.transport.network != "tcp" -> "VLESS ${node.transport.network.uppercase(Locale.ROOT)}"
                else -> "VLESS"
            }
            Protocol.HYSTERIA2 -> when {
                node.obfs?.kind.equals("gecko", ignoreCase = true) -> "HY2 GECKO"
                node.obfs != null -> "HY2 ${node.obfs.kind.uppercase(Locale.ROOT)}"
                else -> "HY2"
            }
            Protocol.TROJAN -> if (node.transport.network != "tcp") {
                "TROJAN ${node.transport.network.uppercase(Locale.ROOT)}"
            } else {
                "TROJAN"
            }
            Protocol.SHADOWSOCKS -> "SS"
            Protocol.TUIC -> "TUIC"
            Protocol.WIREGUARD -> "WG"
            Protocol.ANYTLS -> "ANYTLS"
            Protocol.SOCKS5 -> "SOCKS5"
            Protocol.HTTP -> "HTTP"
        }
    }

    fun countryFlagEmoji(countryCode: String?): String {
        if (countryCode.isNullOrBlank() || countryCode.length != 2) return "🌐"
        val upper = countryCode.uppercase(Locale.ROOT)
        if (upper[0] !in 'A'..'Z' || upper[1] !in 'A'..'Z') return "🌐"
        val first = Character.toChars(0x1F1E6 + (upper[0].code - 'A'.code))
        val second = Character.toChars(0x1F1E6 + (upper[1].code - 'A'.code))
        return String(first) + String(second)
    }

    fun formatRate(bytesPerSec: Double): String {
        val bps = bytesPerSec.coerceAtLeast(0.0)
        return when {
            bps >= 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f GB/s", bps / (1024.0 * 1024.0 * 1024.0))
            bps >= 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f MB/s", bps / (1024.0 * 1024.0))
            bps >= 1024.0 -> String.format(Locale.US, "%.1f KB/s", bps / 1024.0)
            else -> String.format(Locale.US, "%.0f B/s", bps)
        }
    }

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        return when {
            b >= 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024.0 * 1024.0))
            b >= 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
            b >= 1024.0 -> String.format(Locale.US, "%.1f KB", b / 1024.0)
            else -> "$bytes B"
        }
    }

    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, sec)
        } else {
            String.format(Locale.US, "%02d:%02d", m, sec)
        }
    }
}
