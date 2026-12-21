package com.remontyash.relay.vpn

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.remontyash.relay.MainActivity
import com.remontyash.relay.R
import com.remontyash.relay.core.CitrusConfigBuilder
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.RelayRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

class RelayTileService : TileService() {
    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var collectJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        updateTile(RelayVpnService.runtimeState.value)
        collectJob?.cancel()
        collectJob = serviceScope.launch {
            RelayVpnService.runtimeState.collect { state ->
                updateTile(state)
            }
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        collectJob?.cancel()
        collectJob = null
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onClick() {
        super.onClick()
        val currentState = RelayVpnService.runtimeState.value.connectionState
        when (currentState) {
            ConnectionState.Connected, ConnectionState.Connecting -> {
                runCatching {
                    startService(RelayVpnService.buildStopIntent(this))
                }
                return
            }
            ConnectionState.Disconnecting -> return
            ConnectionState.Disconnected, is ConnectionState.Error -> {
                if (VpnService.prepare(this) != null) {
                    openApp()
                    return
                }
                serviceScope.launch(Dispatchers.IO) {
                    val repo = RelayRepository(this@RelayTileService)
                    if (!repo.hasUsableProfile(this@RelayTileService)) {
                        val stored = repo.loadState()
                        val selected = stored.nodes.firstOrNull { it.id == stored.settings.selectedServerId }
                            ?: stored.nodes.firstOrNull()
                        if (selected == null) {
                            launch(Dispatchers.Main.immediate) { openApp() }
                            return@launch
                        }
                        val built = try {
                            CitrusConfigBuilder.buildConfig(
                                selected = selected,
                                allNodes = stored.nodes,
                                routing = stored.settings.routingMode,
                                ipv6 = stored.settings.ipv6Enabled,
                                bypassLan = stored.settings.bypassLan,
                                rejectInsecureTls = stored.settings.rejectInsecureTls,
                                dnsPreset = stored.settings.dnsPreset,
                                customDnsUrl = stored.settings.customDnsUrl,
                                fakeIpEnabled = stored.settings.fakeIpEnabled,
                                clientFingerprint = stored.settings.clientFingerprint,
                                autoFastestEnabled = stored.settings.autoFastestEnabled,
                                adblockEnabled = stored.settings.adblockEnabled,
                                customRules = stored.settings.customRules,
                                perfProfile = stored.settings.perfProfile,
                                useMrsRules = stored.settings.useMrsRules,
                                hasLocalRuMrs = RelayVpnService.hasLocalRuMrsFiles(this@RelayTileService),
                                proxyChains = stored.settings.proxyChains,
                            )
                        } catch (_: Exception) {
                            launch(Dispatchers.Main.immediate) { openApp() }
                            return@launch
                        }
                        val proxyToNode = built.nodeIdToProxyName.entries.associate { (id, name) -> name to id }
                        RelayVpnService.updateProxyNodeMap(proxyToNode)
                        repo.writeActiveProfileConfig(built.yaml, built.selectedProxyName, proxyToNode)
                        repo.syncRuntimePrefs(stored.settings)
                    }

                    val params = repo.readTileParams()
                    val perfProfile = repo.loadState().settings.perfProfile
                    val intent = RelayVpnService.buildStartIntent(
                        context = this@RelayTileService,
                        profileDir = File(params.profileDirPath),
                        selectedProxyName = params.selectedProxyName,
                        tunStack = params.tunStack,
                        tunMode = true,
                        ipv6 = params.ipv6Enabled,
                        bypassLan = params.bypassLan,
                        autoFailover = params.autoFailover,
                        splitMode = params.splitMode,
                        splitPackages = params.splitPackages,
                        perfProfile = perfProfile,
                    )
                    val started = runCatching {
                        ContextCompat.startForegroundService(this@RelayTileService, intent)
                    }.isSuccess
                    if (!started) {
                        launch(Dispatchers.Main.immediate) { openApp() }
                    }
                }
            }
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                2001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching { startActivityAndCollapse(pending) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { startActivityAndCollapse(intent) }
        }
    }

    private fun updateTile(runtime: RelayRuntimeState) {
        val tile = qsTile ?: return
        val active = runtime.connectionState == ConnectionState.Connected ||
            runtime.connectionState == ConnectionState.Connecting

        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_relay)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (runtime.connectionState) {
                ConnectionState.Connected -> runtime.activeProxyName.ifBlank { "Подключено" }
                ConnectionState.Connecting -> "Подключение..."
                ConnectionState.Disconnecting -> "Отключение..."
                is ConnectionState.Error -> "Ошибка"
                ConnectionState.Disconnected -> "Отключено"
            }
        }
        tile.updateTile()
    }
}
