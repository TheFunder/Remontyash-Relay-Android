package com.remontyash.relay.vpn

import android.content.pm.PackageManager
import android.net.VpnService
import android.util.Log
import com.remontyash.relay.data.SplitTunnelMode

data class SplitTunnelingConfig(
    val mode: SplitTunnelMode = SplitTunnelMode.DISABLED,
    val packages: Set<String> = emptySet(),
)

object SplitTunnelingManager {
    private const val TAG = "SplitTunnelingManager"

    fun withoutOwnPackage(config: SplitTunnelingConfig, ownPackage: String): SplitTunnelingConfig =
        config.copy(packages = config.packages - ownPackage)

    fun applySplitTunneling(
        builder: VpnService.Builder,
        config: SplitTunnelingConfig,
        ownPackage: String,
    ): List<String> {
        val clean = withoutOwnPackage(config, ownPackage)
        val applied = mutableListOf<String>()

        when (clean.mode) {
            SplitTunnelMode.DISABLED -> {
                // Full-device routing (excluding self below).
            }
            SplitTunnelMode.ALLOW_LIST -> {
                if (clean.packages.isEmpty()) {
                    throw IllegalStateException("В режиме «Только выбранные» нужно выбрать хотя бы одно приложение")
                }
                for (pkg in clean.packages) {
                    try {
                        builder.addAllowedApplication(pkg)
                        applied.add(pkg)
                    } catch (e: PackageManager.NameNotFoundException) {
                        Log.w(TAG, "Allow-list package not found: $pkg")
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to allow $pkg", e)
                    }
                }
                if (applied.isEmpty()) {
                    throw IllegalStateException("Ни одно из выбранных для маршрутизации приложений не установлено")
                }
            }
            SplitTunnelMode.DISALLOW_LIST -> {
                for (pkg in clean.packages) {
                    try {
                        builder.addDisallowedApplication(pkg)
                        applied.add(pkg)
                    } catch (e: PackageManager.NameNotFoundException) {
                        Log.w(TAG, "Disallow-list package not found: $pkg")
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to disallow $pkg", e)
                    }
                }
            }
        }

        // Prevent routing loop back into our own Citrus outbound sockets.
        if (clean.mode != SplitTunnelMode.ALLOW_LIST) {
            runCatching { builder.addDisallowedApplication(ownPackage) }
        }

        return applied
    }
}
