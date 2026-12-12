package com.remontyash.relay.core

import com.remontyash.relay.BuildConfig

object LogSanitizer {
    private val uriRegex = Regex(
        """\b(vless|hysteria2|hy2|trojan|ss|tuic|wireguard|wg|anytls)://[^\s"'<>)]+""",
        RegexOption.IGNORE_CASE,
    )
    private val uuidRegex = Regex(
        """\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\b""",
    )
    private val kvRegex = Regex(
        """\b(obfs-password|private-key|private_key|password|secret|token|pbk)=([^&\s,;}"']+)""",
        RegexOption.IGNORE_CASE,
    )
    private val bearerRegex = Regex(
        """\bBearer\s+[^\s,;}"']+""",
        RegexOption.IGNORE_CASE,
    )
    private val ipv4Regex = Regex("""\b(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})\b""")

    fun redact(input: String, maskPublicIps: Boolean = !BuildConfig.DEBUG): String {
        var out = uriRegex.replace(input) { m -> "${m.groupValues[1]}://[REDACTED]" }
        out = uuidRegex.replace(out, "[UUID]")
        out = kvRegex.replace(out) { m -> "${m.groupValues[1]}=[REDACTED]" }
        out = bearerRegex.replace(out, "Bearer [REDACTED]")
        if (maskPublicIps) {
            out = ipv4Regex.replace(out) { m ->
                val a = m.groupValues[1].toIntOrNull() ?: 999
                val b = m.groupValues[2].toIntOrNull() ?: 999
                val c = m.groupValues[3].toIntOrNull() ?: 999
                val d = m.groupValues[4].toIntOrNull() ?: 999
                if (a > 255 || b > 255 || c > 255 || d > 255) {
                    m.value
                } else if (isPrivateOrReserved(a, b)) {
                    m.value
                } else {
                    "$a.$b.*.*"
                }
            }
        }
        return out
    }

    private fun isPrivateOrReserved(a: Int, b: Int): Boolean {
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 198 && (b == 18 || b == 19)) ||
            (a == 169 && b == 254)
    }
}
