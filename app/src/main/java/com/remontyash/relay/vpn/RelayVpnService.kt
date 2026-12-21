package com.remontyash.relay.vpn

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.github.kr328.clash.core.CitrusEngine
import com.remontyash.relay.MainActivity
import com.remontyash.relay.R
import com.remontyash.relay.core.CitrusConfigBuilder
import com.remontyash.relay.core.LogSanitizer
import com.remontyash.relay.data.AppTrafficRow
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.LogEntry
import com.remontyash.relay.data.PerfProfile
import com.remontyash.relay.data.RelayRepository
import com.remontyash.relay.data.SplitTunnelMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class RelayRuntimeState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val connectedSinceEpochSec: Long? = null,
    val activeProxyName: String = "",
    val activeNodeId: String? = null,
    val downloadBps: Long = 0L,
    val uploadBps: Long = 0L,
    val sessionDownBytes: Long = 0L,
    val sessionUpBytes: Long = 0L,
    val activeDelayMs: Int? = null,
    val appTrafficRows: List<AppTrafficRow> = emptyList(),
    val tunModeActive: Boolean = true,
)

class RelayVpnService : VpnService() {
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val runtimeMutex = Mutex()
    private val coreLock = Any()

    private val pendingTunFd = AtomicInteger(-1)
    private val tunActive = AtomicBoolean(false)
    private val sessionGeneration = AtomicLong(0L)

    private var activeJob: Job? = null
    private var telemetryJob: Job? = null
    private var failoverJob: Job? = null
    private var uidPublishJob: Job? = null
    private var logJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var currentUnderlyingNetwork: Network? = null

    private val seenConnTraffic = ConcurrentHashMap<String, Pair<Long, Long>>()
    private val appTotals = ConcurrentHashMap<String, AppAccum>()
    private val packageLabels = ConcurrentHashMap<String, String>()

    @Volatile
    private var activeConfig: LaunchConfig? = null

    private data class AppAccum(
        var down: Long = 0L,
        var up: Long = 0L,
        var displayName: String = "",
    )

    private data class LaunchConfig(
        val profileDir: File,
        val selectedProxyName: String,
        val tunStack: String,
        val tunMode: Boolean,
        val ipv6: Boolean,
        val bypassLan: Boolean,
        val autoFailover: Boolean,
        val splitConfig: SplitTunnelingConfig,
        val perfProfile: PerfProfile = PerfProfile.BALANCED,
    )

    override fun onCreate() {
        super.onCreate()
        CitrusEngine.init(this)
        ensureNotificationChannel()
        startLogCollector()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == SERVICE_INTERFACE) {
            if (!startForegroundSafe(
                    buildNotification(
                        title = "Подключение к серверу...",
                        text = "Запуск Always-On ASTAT",
                    )
                )
            ) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
            serviceScope.launch(Dispatchers.IO) {
                val repo = RelayRepository(this@RelayVpnService)
                val stored = repo.loadState()
                val selected = stored.nodes.firstOrNull { it.id == stored.settings.selectedServerId }
                    ?: stored.nodes.firstOrNull()
                if (selected == null) {
                    appendLog("WARN", "Always-On ASTAT: нет доступных серверов в профиле")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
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
                        hasLocalRuMrs = hasLocalRuMrsFiles(this@RelayVpnService),
                        proxyChains = stored.settings.proxyChains,
                    )
                } catch (e: Exception) {
                    appendLog("ERROR", "Always-On ASTAT: ошибка профиля — ${e.message}")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                    return@launch
                }
                val proxyToNode = built.nodeIdToProxyName.entries.associate { (id, name) -> name to id }
                updateProxyNodeMap(proxyToNode)
                val profileDir = repo.writeActiveProfileConfig(built.yaml, built.selectedProxyName, proxyToNode)
                val defaults = repo.readTileParams()
                val cfg = LaunchConfig(
                    profileDir = profileDir,
                    selectedProxyName = built.selectedProxyName,
                    tunStack = defaults.tunStack,
                    tunMode = true,
                    ipv6 = defaults.ipv6Enabled,
                    bypassLan = defaults.bypassLan,
                    autoFailover = defaults.autoFailover,
                    splitConfig = SplitTunnelingConfig(defaults.splitMode, defaults.splitPackages),
                    perfProfile = stored.settings.perfProfile,
                )
                launchTunnel(cfg)
            }
            return START_STICKY
        }

        when (intent.action) {
            ACTION_START -> {
                val cfg = parseLaunchConfig(intent)
                if (!startForegroundSafe(
                        buildNotification(
                            title = "Подключение к серверу...",
                            text = cfg.selectedProxyName.ifBlank { "Запуск ядра Citrus" },
                        )
                    )
                ) {
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                launchTunnel(cfg)
                return START_STICKY
            }
            ACTION_STOP -> {
                stopTunnelAndSelf()
                return START_NOT_STICKY
            }
            ACTION_SWITCH_PROXY -> {
                val proxyName = intent.getStringExtra(EXTRA_PROXY_NAME).orEmpty()
                if (proxyName.isNotBlank()) {
                    val switchGen = sessionGeneration.get()
                    serviceScope.launch {
                        val switched = synchronized(coreLock) {
                            if (sessionGeneration.get() == switchGen &&
                                tunActive.get() &&
                                CitrusEngine.patchSelector("PROXY", proxyName)
                            ) {
                                CitrusEngine.closeAllConnections()
                                true
                            } else {
                                false
                            }
                        }
                        if (switched) {
                            val nodeId = resolveNodeId(proxyName)
                            activeConfig = activeConfig?.copy(selectedProxyName = proxyName)
                            _runtimeState.update {
                                it.copy(
                                    activeProxyName = proxyName,
                                    activeNodeId = nodeId,
                                    activeDelayMs = null,
                                )
                            }
                            appendLog("INFO", "Сервер переключён на $proxyName")
                            val snap = _runtimeState.value
                            updateNotification(
                                title = "Подключено • $proxyName",
                                text = formatNotificationStats(snap),
                            )
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        appendLog("WARN", "Система отозвала разрешение туннеля")
        stopTunnelAndSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        logJob?.cancel()
        telemetryJob?.cancel()
        failoverJob?.cancel()
        uidPublishJob?.cancel()
        activeJob?.cancel()
        synchronized(coreLock) {
            if (tunActive.get() || pendingTunFd.get() >= 0) {
                runCatching { teardownCoreLocked() }
            } else {
                unregisterNetworkMonitor()
            }
        }
        _runtimeState.value = RelayRuntimeState(
            connectionState = ConnectionState.Disconnected,
            tunModeActive = true,
        )
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isAllowedProfileDir(dir: File): Boolean {
        val target = runCatching { dir.canonicalPath }.getOrNull() ?: return false
        val allowedRoots = listOfNotNull(
            runCatching { noBackupFilesDir.canonicalPath }.getOrNull(),
            runCatching { filesDir.canonicalPath }.getOrNull(),
        )
        return allowedRoots.any { root ->
            target == root || target.startsWith(root + File.separator)
        }
    }

    private fun parseLaunchConfig(intent: Intent): LaunchConfig {
        val repo = RelayRepository(this)
        val defaults = repo.readTileParams()
        val rawDirPath = intent.getStringExtra(EXTRA_PROFILE_DIR)?.takeIf { it.isNotBlank() }
        val candidateDir = rawDirPath?.let(::File)
        val profileDir = if (candidateDir != null && isAllowedProfileDir(candidateDir)) {
            candidateDir
        } else {
            if (rawDirPath != null) {
                appendLog("WARN", "Отклонён недопустимый путь профиля вне хранилища приложения")
            }
            File(defaults.profileDirPath)
        }
        val splitMode = runCatching {
            SplitTunnelMode.valueOf(
                intent.getStringExtra(EXTRA_SPLIT_MODE) ?: defaults.splitMode.name
            )
        }.getOrDefault(defaults.splitMode)
        val splitPkgs = intent.getStringArrayListExtra(EXTRA_SPLIT_PACKAGES)?.toSet()
            ?: defaults.splitPackages
        val perfProfile = runCatching {
            val raw = intent.getStringExtra(EXTRA_PERF_PROFILE)
            PerfProfile.entries.firstOrNull { it.id == raw || it.name == raw }
        }.getOrNull() ?: PerfProfile.BALANCED
        return LaunchConfig(
            profileDir = profileDir,
            selectedProxyName = intent.getStringExtra(EXTRA_PROXY_NAME)?.takeIf { it.isNotBlank() }
                ?: defaults.selectedProxyName,
            tunStack = intent.getStringExtra(EXTRA_TUN_STACK) ?: defaults.tunStack,
            tunMode = intent.getBooleanExtra(EXTRA_TUN_MODE, true),
            ipv6 = intent.getBooleanExtra(EXTRA_IPV6, defaults.ipv6Enabled),
            bypassLan = intent.getBooleanExtra(EXTRA_BYPASS_LAN, defaults.bypassLan),
            autoFailover = intent.getBooleanExtra(EXTRA_AUTO_FAILOVER, defaults.autoFailover),
            splitConfig = SplitTunnelingConfig(splitMode, splitPkgs),
            perfProfile = perfProfile,
        )
    }

    private fun launchTunnel(cfg: LaunchConfig) {
        val startGen = sessionGeneration.incrementAndGet()
        telemetryJob?.cancel()
        failoverJob?.cancel()
        uidPublishJob?.cancel()
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            runtimeMutex.withLock {
                if (sessionGeneration.get() != startGen) return@withLock
                try {
                    if (proxyNodeMap.isEmpty()) {
                        updateProxyNodeMap(RelayRepository(this@RelayVpnService).readActiveProxyNodeMap())
                    }
                    val initialNodeId = resolveNodeId(cfg.selectedProxyName)
                    _runtimeState.update {
                        it.copy(
                            connectionState = ConnectionState.Connecting,
                            activeProxyName = cfg.selectedProxyName,
                            activeNodeId = initialNodeId,
                            tunModeActive = true,
                        )
                    }
                    requestTileRefresh()
                    synchronized(coreLock) {
                        if (tunActive.get() || pendingTunFd.get() >= 0) {
                            teardownCoreLocked()
                        }
                    }

                    GeoDatabaseManager.ensureBundledGeoDatabases(this@RelayVpnService)
                    val tz = TimeZone.getDefault()
                    CitrusEngine.notifyTimeZoneChanged(tz.id, tz.rawOffset / 1000)

                    CitrusEngine.loadProfileDir(cfg.profileDir)
                    if (cfg.selectedProxyName.isNotBlank()) {
                        CitrusEngine.patchSelector("PROXY", cfg.selectedProxyName)
                    }

                    val fd = establishTunInterface(cfg)
                    // Always bind IPv6 portal/gateway into sing-tun so when ipv6=false
                    // IPv6 traffic is captured into TUN and rejected by IP-CIDR6,::/0,REJECT.
                    val gateway = "172.19.0.1/30,fdfe:dcba:9876::1/126"
                    val portal = "172.19.0.2,fdfe:dcba:9876::2"
                    val dns = "0.0.0.0,::"
                    synchronized(coreLock) {
                        // Ownership of detached fd passes into Go sing_tun on entry
                        pendingTunFd.set(-1)
                        CitrusEngine.startTun(
                            fd = fd,
                            stack = cfg.tunStack,
                            gateway = gateway,
                            portal = portal,
                            dns = dns,
                            markSocket = ::protect,
                            querySocketUid = ::queryUid,
                        )
                        tunActive.set(true)
                    }

                    activeConfig = cfg
                    seenConnTraffic.clear()
                    appTotals.clear()
                    registerNetworkMonitor()

                    val since = System.currentTimeMillis() / 1000L
                    _runtimeState.value = RelayRuntimeState(
                        connectionState = ConnectionState.Connected,
                        connectedSinceEpochSec = since,
                        activeProxyName = cfg.selectedProxyName,
                        activeNodeId = initialNodeId,
                        tunModeActive = true,
                    )
                    requestTileRefresh()
                    appendLog("INFO", "Туннель запущен (${cfg.tunStack}): ${cfg.selectedProxyName}")
                    updateNotification(
                        title = "Подключено • ${cfg.selectedProxyName}",
                        text = "Мониторинг трафика активен",
                    )

                    uidPublishJob = serviceScope.launch(Dispatchers.IO) {
                        publishInstalledUids()
                    }
                    startTelemetryLoop(startGen)
                    if (cfg.autoFailover) {
                        startFailoverLoop(startGen)
                    }
                } catch (c: CancellationException) {
                    withContext(NonCancellable) {
                        synchronized(coreLock) {
                            closePendingTunFdIfUnowned()
                        }
                    }
                    throw c
                } catch (t: Throwable) {
                    val msg = t.message ?: "Не удалось запустить ядро Citrus"
                    appendLog("ERROR", "Ошибка запуска ядра: $msg")
                    withContext(NonCancellable) {
                        synchronized(coreLock) {
                            teardownCoreLocked()
                        }
                    }
                    if (sessionGeneration.get() == startGen) {
                        _runtimeState.value = RelayRuntimeState(
                            connectionState = ConnectionState.Error(msg),
                            activeProxyName = cfg.selectedProxyName,
                            tunModeActive = true,
                        )
                        requestTileRefresh()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    private fun establishTunInterface(cfg: LaunchConfig): Int {
        val tunParams = CitrusConfigBuilder.tunParamsFor(cfg.perfProfile)
        val builder = Builder()
            .setSession(getString(R.string.vpn_session_name))
            .setMtu(tunParams.mtu)
            .setBlocking(false)
            .addAddress("172.19.0.1", 30)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("172.19.0.2")
            // Capture IPv6 routes even when ipv6 is disabled to block dual-stack IPv6/DNS leaks.
            .addAddress("fdfe:dcba:9876::1", 126)
            .addRoute("::", 0)
            .addDnsServer("fdfe:dcba:9876::2")

        builder.setConfigureIntent(
            PendingIntent.getActivity(
                this,
                1001,
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        )

        SplitTunnelingManager.applySplitTunneling(builder, cfg.splitConfig, packageName)

        val pfd = builder.establish()
            ?: throw IllegalStateException("Система отклонила создание TUN-интерфейса")
        val detachedFd = pfd.detachFd()
        pendingTunFd.set(detachedFd)
        return detachedFd
    }

    private fun queryUid(
        protocol: Int,
        source: InetSocketAddress,
        target: InetSocketAddress,
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return -1
        val cm = getSystemService(ConnectivityManager::class.java) ?: return -1
        return runCatching { cm.getConnectionOwnerUid(protocol, source, target) }.getOrDefault(-1)
    }

    private fun publishInstalledUids() {
        runCatching {
            val pm = packageManager
            val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
            val pairs = mutableListOf<Pair<Int, String>>()
            val seenUids = hashSetOf<Int>()
            packageLabels.clear()
            for (pkg in packages) {
                val appInfo = pkg.applicationInfo ?: continue
                val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                    .getOrDefault(pkg.packageName)
                packageLabels[pkg.packageName] = label
                if (seenUids.add(appInfo.uid)) {
                    pairs.add(appInfo.uid to pkg.packageName)
                }
            }
            CitrusEngine.notifyInstalledAppsChanged(pairs)
        }
    }

    private fun formatDnsServers(addresses: List<InetAddress>): List<String> =
        addresses.mapNotNull { addr ->
            val raw = addr.hostAddress?.substringBefore('%')?.trim().orEmpty()
            if (raw.isEmpty()) return@mapNotNull null
            if (addr is Inet6Address || raw.contains(':')) "[$raw]:53" else "$raw:53"
        }

    private fun isUsableUnderlyingNetwork(cm: ConnectivityManager, network: Network): Boolean {
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
    }

    private fun registerNetworkMonitor() {
        unregisterNetworkMonitor()
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                if (!isUsableUnderlyingNetwork(cm, network)) return
                if (currentUnderlyingNetwork == null) {
                    currentUnderlyingNetwork = network
                }
                if (currentUnderlyingNetwork != network) return
                runCatching { setUnderlyingNetworks(arrayOf(network)) }
                val dns = formatDnsServers(linkProperties.dnsServers)
                if (dns.isNotEmpty()) {
                    CitrusEngine.notifyDnsChanged(dns)
                }
            }

            override fun onAvailable(network: Network) {
                if (!isUsableUnderlyingNetwork(cm, network)) return
                val prev = currentUnderlyingNetwork
                currentUnderlyingNetwork = network
                runCatching { setUnderlyingNetworks(arrayOf(network)) }
                if (prev != null && prev != network) {
                    synchronized(coreLock) {
                        if (tunActive.get()) {
                            runCatching { CitrusEngine.closeAllConnections() }
                        }
                    }
                }
                val dns = runCatching {
                    formatDnsServers(cm.getLinkProperties(network)?.dnsServers.orEmpty())
                }.getOrDefault(emptyList())
                if (dns.isNotEmpty()) {
                    CitrusEngine.notifyDnsChanged(dns)
                }
            }

            override fun onLost(network: Network) {
                if (currentUnderlyingNetwork == network) {
                    currentUnderlyingNetwork = null
                    runCatching { setUnderlyingNetworks(null) }
                    synchronized(coreLock) {
                        if (tunActive.get()) {
                            runCatching { CitrusEngine.closeAllConnections() }
                        }
                    }
                }
            }
        }
        runCatching {
            cm.registerNetworkCallback(request, cb)
            networkCallback = cb
        }
    }

    private fun unregisterNetworkMonitor() {
        currentUnderlyingNetwork = null
        val cb = networkCallback ?: return
        networkCallback = null
        runCatching {
            getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
        }
    }

    private fun startTelemetryLoop(loopGen: Long) {
        telemetryJob?.cancel()
        telemetryJob = serviceScope.launch {
            var tick = 0
            while (isActive &&
                sessionGeneration.get() == loopGen &&
                _runtimeState.value.connectionState == ConnectionState.Connected
            ) {
                val fg = uiForeground.get()
                runCatching {
                    val sample = synchronized(coreLock) {
                        if (sessionGeneration.get() != loopGen || !tunActive.get()) {
                            null
                        } else {
                            val now = CitrusEngine.queryTrafficNow()
                            val total = CitrusEngine.queryTrafficTotal()
                            val snap = if (fg) CitrusEngine.queryConnectionsSnapshot() else null
                            Triple(now, total, snap)
                        }
                    } ?: return@runCatching

                    val (now, total, snapshot) = sample
                    val rows = if (snapshot != null) {
                        val activeCounts = HashMap<String, Int>()
                        val liveIds = HashSet<String>(snapshot.connections.size)
                        for (conn in snapshot.connections) {
                            liveIds.add(conn.id)
                            val meta = conn.metadata
                            val rawProc = meta?.process?.takeIf { it.isNotBlank() }
                                ?: meta?.processPath?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                                ?: "Фоновые службы"
                            val pkg = if (rawProc.contains('.')) rawProc else null
                            val display = pkg?.let { packageLabels[it] } ?: rawProc
                            val key = rawProc

                            activeCounts[key] = (activeCounts[key] ?: 0) + 1
                            val prev = seenConnTraffic[conn.id] ?: (0L to 0L)
                            val dDown = (conn.download - prev.first).coerceAtLeast(0L)
                            val dUp = (conn.upload - prev.second).coerceAtLeast(0L)
                            seenConnTraffic[conn.id] = conn.download to conn.upload

                            val acc = appTotals.getOrPut(key) { AppAccum(displayName = display) }
                            acc.down += dDown
                            acc.up += dUp
                            if (acc.displayName.isBlank()) acc.displayName = display
                        }
                        seenConnTraffic.keys.retainAll(liveIds)
                        if (appTotals.size > 128) {
                            val toDrop = appTotals.entries
                                .filter { (activeCounts[it.key] ?: 0) == 0 }
                                .sortedBy { it.value.down + it.value.up }
                                .take(appTotals.size - 128)
                                .map { it.key }
                            toDrop.forEach { appTotals.remove(it) }
                        }

                        appTotals.entries.map { (key, acc) ->
                            AppTrafficRow(
                                key = key,
                                displayName = acc.displayName.ifBlank { key },
                                packageName = key.takeIf { it.contains('.') },
                                activeConnections = activeCounts[key] ?: 0,
                                downBytes = acc.down,
                                upBytes = acc.up,
                            )
                        }.sortedByDescending { it.downBytes + it.upBytes }
                    } else {
                        _runtimeState.value.appTrafficRows
                    }

                    var updatedSnap: RelayRuntimeState? = null
                    _runtimeState.update { current ->
                        if (sessionGeneration.get() != loopGen ||
                            current.connectionState != ConnectionState.Connected
                        ) {
                            current
                        } else {
                            current.copy(
                                downloadBps = now.downloadBytes,
                                uploadBps = now.uploadBytes,
                                sessionDownBytes = total.downloadBytes,
                                sessionUpBytes = total.uploadBytes,
                                appTrafficRows = rows,
                            ).also { updatedSnap = it }
                        }
                    }

                    val next = updatedSnap
                    if (next != null && (if (fg) tick % 2 == 0 else true)) {
                        updateNotification(
                            title = "Подключено • ${next.activeProxyName}",
                            text = formatNotificationStats(next),
                        )
                    }
                }
                tick++
                delay(if (fg) 1000L else 8000L)
            }
        }
    }

    private fun startFailoverLoop(loopGen: Long) {
        failoverJob?.cancel()
        failoverJob = serviceScope.launch {
            var consecutiveFails = 0
            delay(4_000L)
            while (isActive &&
                sessionGeneration.get() == loopGen &&
                _runtimeState.value.connectionState == ConnectionState.Connected
            ) {
                val proxy = _runtimeState.value.activeProxyName
                if (proxy.isNotBlank() && tunActive.get()) {
                    val delayMs = runCatching {
                        CitrusEngine.healthCheckProxy("PROXY", proxy)
                    }.getOrNull()

                    if (sessionGeneration.get() != loopGen) break
                    if (delayMs != null && delayMs > 0) {
                        consecutiveFails = 0
                        _runtimeState.update { it.copy(activeDelayMs = delayMs) }
                    } else {
                        consecutiveFails++
                        appendLog("WARN", "Автопинг $proxy: нет ответа ($consecutiveFails/3)")
                        if (consecutiveFails >= 3) {
                            consecutiveFails = 0
                            attemptFailover(proxy, loopGen)
                        }
                    }
                }
                delay(25_000L)
            }
        }
    }

    private suspend fun attemptFailover(failedProxy: String, loopGen: Long) {
        if (sessionGeneration.get() != loopGen || !tunActive.get()) return
        val candidates = mutableListOf<Pair<String, Int>>()
        runCatching {
            CitrusEngine.healthCheckGroup("PROXY") { name, delayMs ->
                if (name != failedProxy && !name.equals("AUTO", ignoreCase = true) && delayMs != null && delayMs > 0) {
                    synchronized(candidates) {
                        candidates.add(name to delayMs)
                    }
                }
            }
        }
        val best = synchronized(candidates) { candidates.minByOrNull { it.second } } ?: return
        val switched = synchronized(coreLock) {
            if (sessionGeneration.get() == loopGen &&
                tunActive.get() &&
                CitrusEngine.patchSelector("PROXY", best.first)
            ) {
                CitrusEngine.closeAllConnections()
                true
            } else {
                false
            }
        }
        if (switched) {
            val nodeId = resolveNodeId(best.first)
            activeConfig = activeConfig?.copy(selectedProxyName = best.first)
            if (nodeId != null) {
                runCatching { RelayRepository(this@RelayVpnService).updateSelectedServerId(nodeId) }
            }
            _runtimeState.update {
                it.copy(
                    activeProxyName = best.first,
                    activeNodeId = nodeId,
                    activeDelayMs = best.second,
                )
            }
            appendLog("INFO", "Автопереключение failover -> ${best.first} (${best.second} мс)")
            updateNotification(
                title = "Подключено • ${best.first}",
                text = formatNotificationStats(_runtimeState.value),
            )
        }
    }

    private fun startLogCollector() {
        logJob?.cancel()
        logJob = serviceScope.launch {
            runCatching {
                val ch = CitrusEngine.subscribeLogcat()
                try {
                    for (msg in ch) {
                        appendLog(msg.level.name.uppercase(Locale.ROOT), msg.message)
                    }
                } finally {
                    ch.cancel()
                }
            }
        }
    }

    private fun stopTunnelAndSelf() {
        val stopGen = sessionGeneration.incrementAndGet()
        _runtimeState.update {
            it.copy(
                connectionState = ConnectionState.Disconnecting,
                downloadBps = 0L,
                uploadBps = 0L,
            )
        }
        requestTileRefresh()

        telemetryJob?.cancel()
        failoverJob?.cancel()
        uidPublishJob?.cancel()
        activeJob?.cancel()

        serviceScope.launch(Dispatchers.IO) {
            runtimeMutex.withLock {
                withContext(NonCancellable) {
                    synchronized(coreLock) {
                        teardownCoreLocked()
                    }
                    if (sessionGeneration.get() == stopGen) {
                        _runtimeState.value = RelayRuntimeState(
                            connectionState = ConnectionState.Disconnected,
                            tunModeActive = true,
                        )
                        requestTileRefresh()
                        appendLog("INFO", "Туннель остановлен")
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    private fun teardownCoreLocked() {
        unregisterNetworkMonitor()
        if (tunActive.getAndSet(false)) {
            runCatching { CitrusEngine.stopTun() }
        }
        runCatching { CitrusEngine.stopHttp() }
        runCatching { CitrusEngine.reset() }
        closePendingTunFdIfUnowned()
    }

    private fun closePendingTunFdIfUnowned() {
        val fd = pendingTunFd.getAndSet(-1)
        if (fd >= 0) {
            runCatching {
                ParcelFileDescriptor.adoptFd(fd).close()
            }
        }
    }

    private fun startForegroundSafe(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                try {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
                    )
                } catch (_: SecurityException) {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                    )
                }
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            val isNotAllowed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            val msg = if (isNotAllowed) {
                "Система не разрешила запуск фоновой службы"
            } else {
                "Не удалось запустить службу туннеля: ${e.message ?: e.javaClass.simpleName}"
            }
            appendLog("ERROR", msg)
            _runtimeState.value = RelayRuntimeState(
                connectionState = ConnectionState.Error(msg),
                tunModeActive = true,
            )
            requestTileRefresh()
            false
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification(title, text)) }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            102,
            buildStopIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_relay)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Отключить", stopIntent)
            .build()
    }

    private fun formatNotificationStats(state: RelayRuntimeState): String {
        val down = Formatters.formatRate(state.downloadBps.toDouble())
        val up = Formatters.formatRate(state.uploadBps.toDouble())
        return "↓ $down  •  ↑ $up"
    }

    private fun requestTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, RelayTileService::class.java),
            )
        }
    }

    companion object {
        const val ACTION_START = "com.remontyash.relay.action.START_VPN"
        const val ACTION_STOP = "com.remontyash.relay.action.STOP_VPN"
        const val ACTION_SWITCH_PROXY = "com.remontyash.relay.action.SWITCH_PROXY"

        const val EXTRA_PROFILE_DIR = "profile_dir"
        const val EXTRA_PROXY_NAME = "proxy_name"
        const val EXTRA_TUN_STACK = "tun_stack"
        const val EXTRA_TUN_MODE = "tun_mode"
        const val EXTRA_IPV6 = "ipv6"
        const val EXTRA_BYPASS_LAN = "bypass_lan"
        const val EXTRA_AUTO_FAILOVER = "auto_failover"
        const val EXTRA_SPLIT_MODE = "split_mode"
        const val EXTRA_SPLIT_PACKAGES = "split_packages"
        const val EXTRA_PERF_PROFILE = "perf_profile"

        private const val CHANNEL_ID = "remontyash_relay_vpn"

        fun hasLocalRuMrsFiles(context: Context): Boolean {
            val rulesDir = File(GeoDatabaseManager.clashDir(context), "rules")
            return File(rulesDir, "category-ru.mrs").isFile &&
                File(rulesDir, "ru-ip.mrs").isFile &&
                File(rulesDir, "ru-blocked-domain.mrs").isFile &&
                File(rulesDir, "ru-blocked-ip.mrs").isFile &&
                File(rulesDir, "category-ads-all.mrs").isFile
        }
        private const val NOTIFICATION_ID = 2100
        private const val MAX_LOG_ENTRIES = 240

        private val logTimeFormatter = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat =
                SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        }

        @Volatile
        private var proxyNodeMap: Map<String, String> = emptyMap()

        fun updateProxyNodeMap(proxyNameToNodeId: Map<String, String>) {
            proxyNodeMap = proxyNameToNodeId.toMap()
        }

        fun getProxyNodeMap(): Map<String, String> = proxyNodeMap

        private fun resolveNodeId(proxyName: String): String? = proxyNodeMap[proxyName]

        private val _runtimeState = MutableStateFlow(RelayRuntimeState())
        val runtimeState: StateFlow<RelayRuntimeState> = _runtimeState.asStateFlow()

        private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
        val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

        private val uiForeground = AtomicBoolean(false)

        fun setUiForeground(visible: Boolean) {
            uiForeground.set(visible)
        }

        fun appendLog(level: String, message: String) {
            val stamp = logTimeFormatter.get()?.format(Date()).orEmpty()
            val clean = LogSanitizer.redact(message)
            val entry = LogEntry(stamp, level, clean)
            _logs.update { current ->
                val nextSize = minOf(current.size + 1, MAX_LOG_ENTRIES)
                val out = ArrayList<LogEntry>(nextSize)
                val startIdx = if (current.size >= MAX_LOG_ENTRIES) current.size - (MAX_LOG_ENTRIES - 1) else 0
                for (i in startIdx until current.size) {
                    out.add(current[i])
                }
                out.add(entry)
                out
            }
        }

        fun clearLogs() {
            _logs.value = emptyList()
        }

        fun buildStartIntent(
            context: Context,
            profileDir: File,
            selectedProxyName: String,
            tunStack: String,
            tunMode: Boolean,
            ipv6: Boolean,
            bypassLan: Boolean,
            autoFailover: Boolean,
            splitMode: SplitTunnelMode,
            splitPackages: Collection<String>,
            perfProfile: PerfProfile = PerfProfile.BALANCED,
        ): Intent = Intent(context, RelayVpnService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_PROFILE_DIR, profileDir.absolutePath)
            putExtra(EXTRA_PROXY_NAME, selectedProxyName)
            putExtra(EXTRA_TUN_STACK, tunStack)
            putExtra(EXTRA_TUN_MODE, tunMode)
            putExtra(EXTRA_IPV6, ipv6)
            putExtra(EXTRA_BYPASS_LAN, bypassLan)
            putExtra(EXTRA_AUTO_FAILOVER, autoFailover)
            putExtra(EXTRA_SPLIT_MODE, splitMode.name)
            putStringArrayListExtra(EXTRA_SPLIT_PACKAGES, ArrayList(splitPackages))
            putExtra(EXTRA_PERF_PROFILE, perfProfile.id)
        }

        fun buildStopIntent(context: Context): Intent =
            Intent(context, RelayVpnService::class.java).apply {
                action = ACTION_STOP
            }

        fun buildSwitchProxyIntent(context: Context, proxyName: String): Intent =
            Intent(context, RelayVpnService::class.java).apply {
                action = ACTION_SWITCH_PROXY
                putExtra(EXTRA_PROXY_NAME, proxyName)
            }
    }
}
