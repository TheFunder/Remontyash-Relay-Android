package com.remontyash.relay.core

import com.remontyash.relay.BuildConfig

object LogSanitizer {
    private val proxyUriRegex = Regex(
        """\b(vless|hysteria2|hy2|trojan|ss|tuic|wireguard|wg|anytls|socks5|socks)://[^\s"'<>)]+""",
        RegexOption.IGNORE_CASE,
    )
    private val httpCredsUriRegex = Regex(
        """\b(https?)://[^\s"'<>/@]+@[^\s"'<>)]+""",
        RegexOption.IGNORE_CASE,
    )
    private val uuidRegex = Regex(
        """\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\b""",
    )
    private val secretKeys =
        "obfs-password|obfs_password|private-key|private_key|public-key|public_key|" +
            "pre-shared-key|pre_shared_key|short-id|short_id|auth-str|auth_str|" +
            "password|passwd|username|authorization|set-cookie|cookie|secret|token|" +
            "x-hwid|hwid|pbk|psk|sid|uuid|auth"

    // Query/assignment form: key=value
    private val kvEqRegex = Regex(
        """(?i)\b($secretKeys)=([^&\s,;}"']+)""",
    )

    // JSON quoted form: "key": "value" or "key":"value"
    private val jsonKvRegex = Regex(
        """(?i)"($secretKeys)"\s*:\s*"([^"]*)"""",
    )

    // YAML / HTTP header form: key: value (avoids double-redacting already-redacted values)
    private val colonKvRegex = Regex(
        """(?im)(^|[\s,{])($secretKeys)\s*:\s*(?!\[REDACTED\])("[^"]*"|'[^']*'|[^\s,}\]\r\n]+)""",
    )

    private val authSchemeRegex = Regex(
        """\b(Bearer|Basic)\s+[^\s,;}"']+""",
        RegexOption.IGNORE_CASE,
    )
    private val ipv4Regex = Regex("""\b(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})\b""")
    // Matches full 8-group IPv6 or compressed IPv6 containing '::' (with optional zone ID / CIDR suffix kept separate)
    private val ipv6Regex = Regex(
        """(?<![0-9a-fA-F:])((?:[0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}|(?:[0-9a-fA-F]{1,4}:){1,7}:(?:[0-9a-fA-F]{1,4}(?::[0-9a-fA-F]{1,4}){0,5})?|::(?:[0-9a-fA-F]{1,4}:){0,6}[0-9a-fA-F]{1,4})(?![0-9a-fA-F:])""",
    )

    private val authHeaderValueRegex = Regex(
        """(?im)(^|[\s,{])(authorization|proxy-authorization|set-cookie|cookie)\s*:\s*(?!\[REDACTED\])[^\r\n,;}]+""",
    )

    fun redact(input: String, maskPublicIps: Boolean = !BuildConfig.DEBUG): String {
        var out = proxyUriRegex.replace(input) { m -> "${m.groupValues[1]}://[REDACTED]" }
        out = httpCredsUriRegex.replace(out) { m -> "${m.groupValues[1]}://[REDACTED]" }
        out = uuidRegex.replace(out, "[UUID]")
        out = jsonKvRegex.replace(out) { m -> "\"${m.groupValues[1]}\":\"[REDACTED]\"" }
        out = authHeaderValueRegex.replace(out) { m -> "${m.groupValues[1]}${m.groupValues[2]}: [REDACTED]" }
        out = authSchemeRegex.replace(out) { m -> "${m.groupValues[1]} [REDACTED]" }
        out = kvEqRegex.replace(out) { m -> "${m.groupValues[1]}=[REDACTED]" }
        out = colonKvRegex.replace(out) { m -> "${m.groupValues[1]}${m.groupValues[2]}: [REDACTED]" }
        if (maskPublicIps) {
            out = ipv4Regex.replace(out) { m ->
                val a = m.groupValues[1].toIntOrNull() ?: 999
                val b = m.groupValues[2].toIntOrNull() ?: 999
                val c = m.groupValues[3].toIntOrNull() ?: 999
                val d = m.groupValues[4].toIntOrNull() ?: 999
                if (a > 255 || b > 255 || c > 255 || d > 255) {
                    m.value
                } else if (isPrivateOrReservedV4(a, b)) {
                    m.value
                } else {
                    "$a.$b.*.*"
                }
            }
            out = ipv6Regex.replace(out) { m ->
                val addr = m.value
                if (shouldPreserveIpv6(addr)) addr else "[IPv6]"
            }
        }
        return out
    }

    private fun isPrivateOrReservedV4(a: Int, b: Int): Boolean {
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 198 && (b == 18 || b == 19)) ||
            (a == 169 && b == 254)
    }

    private fun shouldPreserveIpv6(raw: String): Boolean {
        val lower = raw.lowercase()
        if (lower == "::" || lower == "::1" || lower == "0:0:0:0:0:0:0:1") return true
        // Preserve link-local fe80::/10 and ULA fc00::/7
        if (lower.startsWith("fe80:") || lower.startsWith("fc") || lower.startsWith("fd")) return true
        return false
    }
}
