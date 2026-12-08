package com.github.kr328.clash.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

@Serializable
data class LogMessage(
    val level: Level = Level.Info,
    val message: String = "",
    val time: Long = System.currentTimeMillis(),
) {
    @Serializable
    enum class Level {
        @SerialName("debug") Debug,
        @SerialName("info") Info,
        @SerialName("warning") Warning,
        @SerialName("error") Error,
        @SerialName("silent") Silent,
        @SerialName("unknown") Unknown,
    }
}

@Serializable
data class TunnelState(
    val mode: Mode = Mode.Rule,
) {
    @Serializable
    enum class Mode {
        @SerialName("direct") Direct,
        @SerialName("global") Global,
        @SerialName("rule") Rule,
        @SerialName("script") Script,
    }
}

@Serializable
data class ConnectionsSnapshot(
    @SerialName("downloadTotal") val downloadTotal: Long = 0,
    @SerialName("uploadTotal") val uploadTotal: Long = 0,
    val memory: Long = 0,
    val connections: List<ConnectionTracker> = emptyList(),
)

@Serializable
data class ConnectionTracker(
    val id: String = "",
    val upload: Long = 0,
    val download: Long = 0,
    val start: String = "",
    val rule: String = "",
    val rulePayload: String = "",
    val chains: List<String> = emptyList(),
    @SerialName("providerChains") val providerChains: List<String> = emptyList(),
    val metadata: ConnectionMetadata? = null,
)

@Serializable
data class ConnectionMetadata(
    val host: String = "",
    val network: String = "",
    val process: String = "",
    val uid: Int = 0,
    @SerialName("sourceIP") val sourceIP: String = "",
    @SerialName("destinationIP") val destinationIP: String = "",
    @SerialName("sourcePort") val sourcePort: String = "",
    @SerialName("destinationPort") val destinationPort: String = "",
    @SerialName("inboundName") val inboundName: String = "",
    @SerialName("sniffHost") val sniffHost: String = "",
    @SerialName("remoteDestination") val remoteDestination: String = "",
    @SerialName("processPath") val processPath: String = "",
    @Serializable(with = FlexibleStringListSerializer::class)
    @SerialName("sourceGeoIP") val sourceGeoIP: List<String> = emptyList(),
    @Serializable(with = FlexibleStringListSerializer::class)
    @SerialName("destinationGeoIP") val destinationGeoIP: List<String> = emptyList(),
    @SerialName("sourceIPASN") val sourceIPASN: String = "",
    @SerialName("destinationIPASN") val destinationIPASN: String = "",
)

object FlexibleStringListSerializer :
    JsonTransformingSerializer<List<String>>(ListSerializer(String.serializer())) {
    override fun transformDeserialize(element: JsonElement): JsonElement = when (element) {
        JsonNull -> JsonArray(emptyList())
        is JsonArray -> element
        is JsonPrimitive -> if (element.isString) JsonArray(listOf(element)) else JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }
}

@Serializable
data class UrlTestResult(
    val delay: Int = -1,
    val error: String = "",
)

@Serializable
data class Proxy(
    val name: String = "",
    val title: String = "",
    val subtitle: String = "",
    @Serializable(with = TypeFallbackSerializer::class)
    val type: Type = Type.Unknown,
    val delay: Int = 0,
) {
    enum class Type(val group: Boolean) {
        Direct(false), Reject(false), RejectDrop(false), Compatible(false),
        Pass(false), PassRule(false), Rematch(false),
        Shadowsocks(false), ShadowsocksR(false), Snell(false), Socks5(false),
        Http(false), Vmess(false), Vless(false), Trojan(false), Hysteria(false),
        Hysteria2(false), Tuic(false), WireGuard(false), Dns(false), Ssh(false),
        Mieru(false), AnyTLS(false), Sudoku(false), Masque(false), TrustTunnel(false),
        ShadowQuic(false), OpenVPN(false), Tailscale(false), ZeroTier(false),
        EasyTier(false), GostRelay(false),
        Relay(true), Chain(true), Selector(true), Fallback(true),
        URLTest(true), LoadBalance(true),
        Unknown(false);
    }

    object TypeFallbackSerializer : KSerializer<Type> {
        override val descriptor: SerialDescriptor =
            PrimitiveSerialDescriptor("ProxyType", PrimitiveKind.STRING)

        override fun serialize(encoder: Encoder, value: Type) = encoder.encodeString(value.name)

        override fun deserialize(decoder: Decoder): Type {
            val raw = decoder.decodeString()
            return Type.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: Type.Unknown
        }
    }
}

@Serializable
data class ProxyGroup(
    @Serializable(with = Proxy.TypeFallbackSerializer::class)
    val type: Proxy.Type = Proxy.Type.Unknown,
    val proxies: List<Proxy> = emptyList(),
    val now: String = "",
)

enum class ProxySort { Default, Title, Delay }

data class TrafficSample(
    val uploadBytes: Long,
    val downloadBytes: Long,
)

/**
 * Decodes the packed 64-bit traffic metric from bridge_helper.c:
 * upper 32 bits = upload, lower 32 bits = download.
 * Each 32-bit half stores scale unit in bits 30..31 and mantissa (x100 for KiB/MiB/GiB) in bits 0..29.
 */
object TrafficDecoder {
    fun decodePackedPair(packed: Long): TrafficSample {
        val upload = decodeHalf((packed ushr 32) and 0xFFFFFFFFL)
        val download = decodeHalf(packed and 0xFFFFFFFFL)
        return TrafficSample(uploadBytes = upload, downloadBytes = download)
    }

    private fun decodeHalf(value: Long): Long {
        val unit = (value ushr 30) and 0x3L
        val data = value and 0x3FFFFFFFL
        return when (unit) {
            0L -> data
            1L -> (data * 1024L) / 100L
            2L -> (data * 1024L * 1024L) / 100L
            3L -> (data * 1024L * 1024L * 1024L) / 100L
            else -> data
        }
    }
}
