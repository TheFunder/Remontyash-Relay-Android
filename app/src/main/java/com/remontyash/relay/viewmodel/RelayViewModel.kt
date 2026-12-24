package com.remontyash.relay.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.kr328.clash.core.CitrusEngine
import com.remontyash.relay.BuildConfig
import com.remontyash.relay.RemontyashApp
import com.remontyash.relay.core.CitrusConfigBuilder
import com.remontyash.relay.core.DevicePerfDetector
import com.remontyash.relay.core.PulseEngine
import com.remontyash.relay.core.PulseStage
import com.remontyash.relay.core.PulseState
import com.remontyash.relay.core.SubscriptionParser
import com.remontyash.relay.data.AppSettings
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.BackupCrypto
import com.remontyash.relay.data.ConnectionItem
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.GeoDatabaseStatus
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.data.InstalledAppInfo
import com.remontyash.relay.data.LeakAuditResult
import com.remontyash.relay.data.MinigameRecords
import com.remontyash.relay.data.PerfProfile
import com.remontyash.relay.data.ProxyChain
import com.remontyash.relay.data.RelayRepository
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.ServerNode
import com.remontyash.relay.data.SplitTunnelMode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.data.Subscription
import com.remontyash.relay.data.TunStackMode
import com.remontyash.relay.vpn.GeoDatabaseManager
import com.remontyash.relay.vpn.RelayRuntimeState
import com.remontyash.relay.vpn.RelayVpnService
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import java.util.concurrent.atomic.AtomicReference

class RelayViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = RelayRepository(application)
    private val persistMutex = Mutex()
    private var debouncedSaveJob: Job? = null

    private val _storedState = MutableStateFlow(StoredRelayState())
    val storedState: StateFlow<StoredRelayState> = _storedState.asStateFlow()

    private val _stateLoaded = MutableStateFlow(false)
    val stateLoaded: StateFlow<Boolean> = _stateLoaded.asStateFlow()

    val runtimeState: StateFlow<RelayRuntimeState> = RelayVpnService.runtimeState
    val connectionState: StateFlow<ConnectionState> = RelayVpnService.runtimeState
        .map { it.connectionState }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, RelayVpnService.runtimeState.value.connectionState)
    val activeNodeId: StateFlow<String?> = RelayVpnService.runtimeState
        .map { it.activeNodeId }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, RelayVpnService.runtimeState.value.activeNodeId)
    val logs = RelayVpnService.logs

    private val _nodeIdToProxyName = MutableStateFlow<Map<String, String>>(emptyMap())
    val nodeIdToProxyName: StateFlow<Map<String, String>> = _nodeIdToProxyName.asStateFlow()

    private val _settingsChangedWhileConnected = MutableStateFlow(false)
    val settingsChangedWhileConnected: StateFlow<Boolean> = _settingsChangedWhileConnected.asStateFlow()

    private val _updatingSubs = MutableStateFlow(false)
    val updatingSubs: StateFlow<Boolean> = _updatingSubs.asStateFlow()

    private val _testingDelays = MutableStateFlow(false)
    val testingDelays: StateFlow<Boolean> = _testingDelays.asStateFlow()

    private val _updatingGeo = MutableStateFlow(false)
    val updatingGeo: StateFlow<Boolean> = _updatingGeo.asStateFlow()

    private val _geoStatus = MutableStateFlow(GeoDatabaseStatus())
    val geoStatus: StateFlow<GeoDatabaseStatus> = _geoStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _pendingVpnPermission = MutableStateFlow<Intent?>(null)
    val pendingVpnPermission: StateFlow<Intent?> = _pendingVpnPermission.asStateFlow()

    private val _pulseState = MutableStateFlow(PulseState())
    val pulseState: StateFlow<PulseState> = _pulseState.asStateFlow()

    private val _detectedPerfTier = MutableStateFlow(GraphicsQuality.BALANCED)
    val effectiveGraphicsQuality: StateFlow<GraphicsQuality> = combine(
        _storedState.map { it.settings.graphicsQuality }.distinctUntilChanged(),
        _detectedPerfTier,
    ) { requested, detected ->
        if (requested == GraphicsQuality.AUTO) detected else requested
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GraphicsQuality.BALANCED)

    private val _connections = MutableStateFlow<List<ConnectionItem>>(emptyList())
    val connections: StateFlow<List<ConnectionItem>> = _connections.asStateFlow()

    private val _leakAudit = MutableStateFlow<LeakAuditResult?>(null)
    val leakAudit: StateFlow<LeakAuditResult?> = _leakAudit.asStateFlow()

    private val _leakAuditRunning = MutableStateFlow(false)
    val leakAuditRunning: StateFlow<Boolean> = _leakAuditRunning.asStateFlow()

    private val backupJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var pingJob: Job? = null
    private var subsJob: Job? = null
    private var geoJob: Job? = null
    private var pulseJob: Job? = null
    private var leakAuditJob: Job? = null
    private val activeSubCall = AtomicReference<Call?>(null)
    private var powerSaveReceiver: BroadcastReceiver? = null
    private var animScaleObserver: ContentObserver? = null

    @Volatile
    private var cachedCoreVersion: String = "Citrus"
    val coreVersion: String
        get() = cachedCoreVersion

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _detectedPerfTier.value = DevicePerfDetector.detect(getApplication())
            val loaded = repo.loadState()
            _storedState.value = loaded
            val persistedProxyMap = repo.readActiveProxyNodeMap()
            if (persistedProxyMap.isNotEmpty()) {
                RelayVpnService.updateProxyNodeMap(persistedProxyMap)
                _nodeIdToProxyName.value = persistedProxyMap.entries.associate { (name, id) -> id to name }
            }
            _stateLoaded.value = true
            GeoDatabaseManager.ensureBundledGeoDatabases(getApplication())
            _geoStatus.value = GeoDatabaseManager.getStatus(getApplication())
            RemontyashApp.coreReady.await()
            cachedCoreVersion = runCatching { CitrusEngine.coreVersion() }
                .getOrNull()?.takeIf { it.isNotBlank() } ?: "Citrus"
            loadInstalledApps()
        }

        viewModelScope.launch {
            connectionState.collect { cs ->
                if (cs == ConnectionState.Disconnected) {
                    _settingsChangedWhileConnected.value = false
                    _connections.value = emptyList()
                } else if (cs == ConnectionState.Connected) {
                    refreshConnections()
                }
            }
        }

        viewModelScope.launch {
            activeNodeId.collect { liveId ->
                if (liveId != null && runtimeState.value.connectionState == ConnectionState.Connected) {
                    val cur = _storedState.value
                    if (cur.settings.selectedServerId != liveId && cur.nodes.any { it.id == liveId }) {
                        updateState(debounced = true) { st ->
                            st.copy(settings = st.settings.copy(selectedServerId = liveId))
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        activeSubCall.getAndSet(null)?.cancel()
        val app = getApplication<Application>()
        powerSaveReceiver?.let { runCatching { app.unregisterReceiver(it) } }
        powerSaveReceiver = null
        animScaleObserver?.let { runCatching { app.contentResolver.unregisterContentObserver(it) } }
        animScaleObserver = null
        super.onCleared()
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val pm = ctx.packageManager
            val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
            val apps = packages.mapNotNull { pkg ->
                val ai = pkg.applicationInfo ?: return@mapNotNull null
                if (pkg.packageName == ctx.packageName) return@mapNotNull null
                val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pkg.packageName)
                val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                InstalledAppInfo(
                    packageName = pkg.packageName,
                    label = label,
                    uid = ai.uid,
                    isSystem = isSys,
                )
            }.sortedWith(compareBy<InstalledAppInfo> { it.isSystem }.thenBy { it.label.lowercase() })
            _installedApps.value = apps
        }
    }

    private fun schedulePersist(debounced: Boolean) {
        if (debounced) {
            debouncedSaveJob?.cancel()
            debouncedSaveJob = viewModelScope.launch(Dispatchers.IO) {
                delay(180L)
                persistMutex.withLock {
                    repo.saveState(_storedState.value)
                }
            }
        } else {
            debouncedSaveJob?.cancel()
            viewModelScope.launch(Dispatchers.IO) {
                persistMutex.withLock {
                    repo.saveState(_storedState.value)
                }
            }
        }
    }

    private fun updateState(
        debounced: Boolean = false,
        transform: (StoredRelayState) -> StoredRelayState,
    ) {
        _storedState.update(transform)
        schedulePersist(debounced)
    }

    fun updateSettings(
        debounced: Boolean = false,
        transform: (AppSettings) -> AppSettings,
    ) {
        updateState(debounced) { it.copy(settings = transform(it.settings)) }
    }

    private fun updateTunnelSetting(
        debounced: Boolean = false,
        transform: (AppSettings) -> AppSettings,
    ) {
        val before = _storedState.value.settings
        val after = transform(before)
        if (before == after) return
        updateState(debounced) { it.copy(settings = after) }
        if (isTunnelActive()) {
            _settingsChangedWhileConnected.value = true
        }
    }

    fun setDarkMode(dark: Boolean) = updateSettings { it.copy(darkMode = dark) }
    fun setOpticalUiEnabled(enabled: Boolean) {
        updateSettings { st ->
            st.copy(opticalUiEnabled = enabled)
        }
    }
    fun setOpticalBackdropPreset(preset: BackdropPreset) = updateSettings {
        it.copy(opticalBackdropPreset = preset)
    }
    fun setFluteStrength(strength: Int) = updateSettings(debounced = true) {
        it.copy(fluteStrength = strength.coerceIn(0, 100))
    }
    fun setBackdropPreset(preset: BackdropPreset) = updateSettings { st ->
        if (st.opticalUiEnabled) st.copy(opticalBackdropPreset = preset) else st.copy(backdropPreset = preset)
    }
    fun setBackdropIntensity(intensity: Int) = updateSettings(debounced = true) {
        it.copy(backdropIntensity = intensity.coerceIn(35, 100))
    }
    fun setBackdropHueShift(hueShift: Int) = updateSettings(debounced = true) {
        it.copy(backdropHueShift = hueShift.coerceIn(-180, 180))
    }
    fun setBackdropSaturation(saturation: Int) = updateSettings(debounced = true) {
        it.copy(backdropSaturation = saturation.coerceIn(40, 150))
    }
    fun setBackdropSpeed(speed: Int) = updateSettings(debounced = true) {
        it.copy(backdropSpeed = speed.coerceIn(0, 250))
    }
    fun resetBackdropTuning() = updateSettings {
        it.copy(backdropIntensity = 90, backdropHueShift = 0, backdropSaturation = 105, backdropSpeed = 100, fluteStrength = 88)
    }
    fun setHapticsEnabled(enabled: Boolean) = updateSettings { it.copy(hapticsEnabled = enabled) }
    fun setGraphicsQuality(quality: GraphicsQuality) {
        if (quality == GraphicsQuality.AUTO) {
            viewModelScope.launch(Dispatchers.IO) {
                _detectedPerfTier.value = DevicePerfDetector.detect(getApplication())
            }
        }
        updateSettings { it.copy(graphicsQuality = quality) }
    }
    fun setPerfProfile(profile: PerfProfile) = updateTunnelSetting { it.copy(perfProfile = profile) }
    fun setUseMrsRules(enabled: Boolean) = updateTunnelSetting { it.copy(useMrsRules = enabled) }

    fun addProxyChain(name: String, entryNodeId: String, exitNodeId: String): Boolean {
        val st = _storedState.value
        val nodeIds = st.nodes.mapTo(HashSet()) { it.id }
        val err = CitrusConfigBuilder.validateProxyChain(
            name = name,
            entryNodeId = entryNodeId,
            exitNodeId = exitNodeId,
            existingNodeIds = nodeIds,
            existingChains = st.settings.proxyChains,
        )
        if (err != null) {
            _bannerMessage.value = err
            return false
        }
        val chain = ProxyChain(
            id = "chain-${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            entryNodeId = entryNodeId,
            exitNodeId = exitNodeId,
        )
        updateTunnelSetting { it.copy(proxyChains = it.proxyChains + chain) }
        return true
    }

    fun deleteProxyChain(chainId: String) {
        updateTunnelSetting { s ->
            val nextSelected = if (s.selectedServerId == chainId) null else s.selectedServerId
            s.copy(
                proxyChains = s.proxyChains.filterNot { it.id == chainId },
                selectedServerId = nextSelected,
            )
        }
    }

    fun refreshConnections() {
        if (runtimeState.value.connectionState != ConnectionState.Connected) {
            _connections.value = emptyList()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val snap = CitrusEngine.queryConnectionsSnapshot()
            val mapped = snap.connections.map { conn ->
                val meta = conn.metadata
                val host = meta?.sniffHost?.takeIf { it.isNotBlank() }
                    ?: meta?.host?.takeIf { it.isNotBlank() }
                    ?: meta?.destinationIP.orEmpty()
                ConnectionItem(
                    id = conn.id,
                    host = host,
                    destinationIp = meta?.destinationIP.orEmpty(),
                    network = meta?.network.orEmpty(),
                    rule = listOfNotNull(
                        conn.rule.takeIf { it.isNotBlank() },
                        conn.rulePayload.takeIf { it.isNotBlank() },
                    ).joinToString(": "),
                    chains = conn.chains,
                    uploadBytes = conn.upload,
                    downloadBytes = conn.download,
                    process = meta?.process?.takeIf { it.isNotBlank() }
                        ?: meta?.processPath?.substringAfterLast('/').orEmpty(),
                )
            }
            _connections.value = mapped
        }
    }

    fun closeConnection(id: String) {
        if (id.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            CitrusEngine.closeConnection(id)
            refreshConnections()
        }
    }

    fun closeAllConnections() {
        viewModelScope.launch(Dispatchers.IO) {
            CitrusEngine.closeAllConnections()
            _connections.value = emptyList()
        }
    }

    fun runLeakAudit() {
        leakAuditJob?.cancel()
        leakAuditJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            _leakAuditRunning.value = true
            try {
                val res = PulseEngine.runLeakAudit(isConnected = isTunnelActive())
                _leakAudit.value = res
            } catch (c: CancellationException) {
                throw c
            } catch (err: Throwable) {
                _bannerMessage.value = "Ошибка проверки утечек: ${err.message ?: err.javaClass.simpleName}"
            } finally {
                if (leakAuditJob === currentJob) {
                    _leakAuditRunning.value = false
                }
            }
        }
    }

    fun exportBackup(uri: Uri, passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val snapshot = _storedState.value
                val plain = backupJson.encodeToString(StoredRelayState.serializer(), snapshot)
                    .toByteArray(StandardCharsets.UTF_8)
                val encrypted = BackupCrypto.encrypt(plain, passphrase)
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: error("Не удалось открыть файл для записи")
                out.use { it.write(encrypted); it.flush() }
            }
            _bannerMessage.value = res.fold(
                onSuccess = { "Зашифрованная резервная копия сохранена" },
                onFailure = { "Ошибка экспорта: ${it.message ?: it.javaClass.simpleName}" },
            )
        }
    }

    fun importBackup(uri: Uri, passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val input = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: error("Не удалось открыть файл резервной копии")
                val bytes = input.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val n = stream.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= BackupCrypto.MAX_BACKUP_BYTES) {
                            "Файл резервной копии превышает допустимый размер"
                        }
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
                val plain = BackupCrypto.decrypt(bytes, passphrase)
                val restored = backupJson.decodeFromString(
                    StoredRelayState.serializer(),
                    plain.toString(StandardCharsets.UTF_8),
                )
                persistMutex.withLock {
                    repo.saveState(restored)
                }
                _storedState.value = restored
                _detectedPerfTier.value = DevicePerfDetector.detect(getApplication())
            }
            _bannerMessage.value = res.fold(
                onSuccess = { "Резервная копия успешно восстановлена" },
                onFailure = { "Ошибка импорта: ${it.message ?: it.javaClass.simpleName}" },
            )
        }
    }
    fun markVersionSeen(version: String) = updateSettings { it.copy(lastSeenVersion = version) }
    fun setAutoConnect(enabled: Boolean) = updateSettings { it.copy(autoConnectOnLaunch = enabled) }
    fun setAutoPingFailover(enabled: Boolean) = updateSettings { it.copy(autoPingFailover = enabled) }
    fun setCompactServerList(compact: Boolean) = updateSettings { it.copy(compactServerList = compact) }
    fun setSendDeviceIdentity(enabled: Boolean) = updateSettings { it.copy(sendDeviceIdentity = enabled) }

    fun setIpv6Enabled(enabled: Boolean) = updateTunnelSetting { it.copy(ipv6Enabled = enabled) }
    fun setBypassLan(enabled: Boolean) = updateTunnelSetting { it.copy(bypassLan = enabled) }
    fun setTunStack(stack: TunStackMode) = updateTunnelSetting { it.copy(tunStack = stack) }
    fun setRejectInsecureTls(enabled: Boolean) = updateTunnelSetting { it.copy(rejectInsecureTls = enabled) }
    fun setDnsPreset(preset: String) = updateTunnelSetting {
        val allowed = setOf("yandex_doh", "cloudflare", "quad9", "adguard", "custom")
        it.copy(dnsPreset = preset.lowercase().takeIf { p -> p in allowed } ?: "yandex_doh")
    }
    fun setCustomDnsUrl(url: String) = updateTunnelSetting(debounced = true) {
        it.copy(customDnsUrl = url.trim())
    }
    fun setFakeIpEnabled(enabled: Boolean) = updateTunnelSetting { it.copy(fakeIpEnabled = enabled) }
    fun setClientFingerprint(fingerprint: String) = updateTunnelSetting {
        val allowed = setOf("", "chrome", "firefox", "safari", "random")
        it.copy(clientFingerprint = fingerprint.lowercase().takeIf { f -> f in allowed } ?: "")
    }
    fun setAutoFastestEnabled(enabled: Boolean) = updateTunnelSetting { it.copy(autoFastestEnabled = enabled) }
    fun setAdblockEnabled(enabled: Boolean) = updateTunnelSetting { it.copy(adblockEnabled = enabled) }

    fun setCustomRules(rules: List<String>) = updateTunnelSetting {
        val valid = rules.mapNotNull(CitrusConfigBuilder::validateCustomRule).distinct()
        it.copy(customRules = valid)
    }

    fun addCustomRule(rawRule: String): Boolean {
        val normalized = CitrusConfigBuilder.validateCustomRule(rawRule)
        if (normalized == null) {
            _bannerMessage.value = "Неверный формат правила. Пример: DOMAIN-SUFFIX,example.com,DIRECT"
            return false
        }
        val existing = _storedState.value.settings.customRules
        if (normalized in existing) {
            _bannerMessage.value = "Такое правило уже добавлено"
            return false
        }
        updateTunnelSetting { it.copy(customRules = it.customRules + normalized) }
        return true
    }

    fun removeCustomRule(rule: String) {
        updateTunnelSetting { it.copy(customRules = it.customRules - rule) }
    }

    fun setRoutingMode(mode: RoutingMode) {
        updateSettings { it.copy(routingMode = mode) }
        if (isTunnelActive()) restartConnection()
    }

    fun setSplitTunnelMode(mode: SplitTunnelMode) {
        updateSettings { it.copy(splitTunnelMode = mode) }
        if (isTunnelActive()) restartConnection()
    }

    fun toggleSplitTunnelPackage(packageName: String) {
        updateTunnelSetting { s ->
            val current = s.splitTunnelPackages.toMutableSet()
            if (!current.add(packageName)) current.remove(packageName)
            s.copy(splitTunnelPackages = current.toList().sorted())
        }
    }

    fun selectServer(serverId: String) {
        val node = _storedState.value.nodes.firstOrNull { it.id == serverId } ?: return
        updateSettings { it.copy(selectedServerId = serverId) }
        if (runtimeState.value.connectionState == ConnectionState.Connected) {
            val snapshot = _storedState.value
            viewModelScope.launch(Dispatchers.IO) {
                val built = try {
                    buildConfigForState(node, snapshot)
                } catch (e: Exception) {
                    _bannerMessage.value = e.message ?: "Не удалось переключить сервер"
                    return@launch
                }
                val proxyToNode = built.nodeIdToProxyName.entries.associate { (id, name) -> name to id }
                RelayVpnService.updateProxyNodeMap(proxyToNode)
                _nodeIdToProxyName.value = built.nodeIdToProxyName
                val proxyName = built.nodeIdToProxyName[node.id] ?: built.selectedProxyName
                repo.writeActiveProfileConfig(built.yaml, proxyName, proxyToNode)
                val ctx = getApplication<Application>()
                val intent = RelayVpnService.buildSwitchProxyIntent(ctx, proxyName)
                runCatching { ctx.startService(intent) }.onFailure { err ->
                    RelayVpnService.appendLog("ERROR", "Не удалось переключить сервер: ${err.message}")
                    _bannerMessage.value = "Не удалось переключить сервер — переподключитесь"
                }
            }
        }
    }

    fun connectToFastest() {
        val nodes = _storedState.value.nodes
        if (nodes.isEmpty()) {
            _bannerMessage.value = "Сначала добавьте сервер или подписку"
            return
        }
        val best = nodes.filter { (it.delayMs ?: 0) > 0 }.minByOrNull { it.delayMs ?: Int.MAX_VALUE }
            ?: nodes.firstOrNull { it.id == _storedState.value.settings.selectedServerId }
            ?: nodes.first()
        if (runtimeState.value.connectionState == ConnectionState.Connected) {
            selectServer(best.id)
        } else {
            updateSettings { it.copy(selectedServerId = best.id) }
            val prepareIntent = VpnService.prepare(getApplication())
            if (prepareIntent != null) {
                _pendingVpnPermission.value = prepareIntent
                return
            }
            startVpnWithNode(best)
        }
    }

    fun toggleFavorite(serverId: String) {
        updateSettings { s ->
            val next = s.favoriteServerIds.toMutableList()
            if (next.contains(serverId)) next.remove(serverId) else next.add(serverId)
            s.copy(favoriteServerIds = next)
        }
    }

    fun deleteServer(serverId: String) {
        updateState { st ->
            val remaining = st.nodes.filterNot { it.id == serverId }
            val nextSelected = if (st.settings.selectedServerId == serverId) {
                remaining.firstOrNull()?.id
            } else {
                st.settings.selectedServerId
            }
            st.copy(
                nodes = remaining,
                settings = st.settings.copy(
                    selectedServerId = nextSelected,
                    favoriteServerIds = st.settings.favoriteServerIds - serverId,
                ),
            )
        }
    }

    fun updateRecords(records: MinigameRecords) {
        updateState { it.copy(records = records) }
    }

    fun addSubscription(nameInput: String, urlInput: String) {
        val url = urlInput.trim()
        if (url.isEmpty()) return
        if (url.startsWith("http://", ignoreCase = true)) {
            _bannerMessage.value = "Небезопасные ссылки http:// не поддерживаются — используйте https://"
            return
        }
        if (!url.startsWith("https://", ignoreCase = true)) {
            _bannerMessage.value = "Ссылка подписки должна начинаться с https://"
            return
        }
        val subId = SubscriptionParser.stableId("sub", url)
        val initialName = nameInput.trim().ifEmpty { "Подписка" }
        val existing = _storedState.value.subscriptions.any { it.id == subId }
        if (!existing) {
            val sub = Subscription(id = subId, name = initialName, url = url)
            updateState { it.copy(subscriptions = it.subscriptions + sub) }
        }
        refreshSubscription(subId)
    }

    fun refreshSubscription(subId: String) {
        val sub = _storedState.value.subscriptions.firstOrNull { it.id == subId } ?: return
        activeSubCall.getAndSet(null)?.cancel()
        subsJob?.cancel()
        subsJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            _updatingSubs.value = true
            try {
                val sendIdentity = _storedState.value.settings.sendDeviceIdentity
                val result = withContext(Dispatchers.IO) {
                    SubscriptionParser.fetchSubscription(
                        url = sub.url,
                        fallbackGroup = sub.name,
                        context = getApplication(),
                        sendDeviceIdentity = sendIdentity,
                        callRef = activeSubCall,
                    )
                }
                result.onSuccess { res ->
                    val updatedSub = sub.copy(
                        name = res.title ?: sub.name,
                        updatedAt = SubscriptionParser.nowLabel(),
                        nodeCount = res.nodes.size,
                        lastError = null,
                        isMikanPanel = res.isMikanPanel,
                        mikanConn = res.mikanConn,
                        updateIntervalHours = res.updateIntervalHours,
                        usedBytes = res.usedBytes,
                        totalBytes = res.totalBytes,
                        expireTs = res.expireTs,
                        webPageUrl = res.webPageUrl,
                    )
                    val newNodes = SubscriptionParser.scopeNodesToSubscription(
                        nodes = res.nodes,
                        subId = subId,
                        groupName = updatedSub.name,
                    )
                    updateState { st ->
                        val preservedDelayById = st.nodes.associate { it.id to it.delayMs }
                        val mergedSubNodes = newNodes.map { it.copy(delayMs = preservedDelayById[it.id]) }
                        val otherNodes = st.nodes.filterNot { it.subId == subId }
                        val combined = (otherNodes + mergedSubNodes).distinctBy { it.id }
                        val combinedIds = combined.mapTo(HashSet()) { it.id }
                        val nextSelected = st.settings.selectedServerId
                            ?.takeIf { sel -> sel in combinedIds }
                            ?: combined.firstOrNull()?.id
                        st.copy(
                            subscriptions = st.subscriptions.map { if (it.id == subId) updatedSub else it },
                            nodes = combined,
                            settings = st.settings.copy(
                                selectedServerId = nextSelected,
                                favoriteServerIds = st.settings.favoriteServerIds.filter { it in combinedIds },
                            ),
                        )
                    }
                    _bannerMessage.value = "Подписка «${updatedSub.name}»: загружено серверов — ${res.nodes.size}"
                }.onFailure { err ->
                    val failedSub = sub.copy(lastError = err.message ?: "Ошибка обновления")
                    updateState { st ->
                        st.copy(subscriptions = st.subscriptions.map { if (it.id == subId) failedSub else it })
                    }
                    _bannerMessage.value = err.message ?: "Не удалось обновить подписку"
                }
            } finally {
                if (subsJob === currentJob) {
                    _updatingSubs.value = false
                }
            }
        }
    }

    fun refreshAllSubscriptions() {
        val subs = _storedState.value.subscriptions
        if (subs.isEmpty()) return
        activeSubCall.getAndSet(null)?.cancel()
        subsJob?.cancel()
        subsJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            _updatingSubs.value = true
            try {
                for (sub in subs) {
                    val sendIdentity = _storedState.value.settings.sendDeviceIdentity
                    val res = withContext(Dispatchers.IO) {
                        SubscriptionParser.fetchSubscription(
                            url = sub.url,
                            fallbackGroup = sub.name,
                            context = getApplication(),
                            sendDeviceIdentity = sendIdentity,
                            callRef = activeSubCall,
                        )
                    }
                    res.onSuccess { fetched ->
                        val updatedSub = sub.copy(
                            name = fetched.title ?: sub.name,
                            updatedAt = SubscriptionParser.nowLabel(),
                            nodeCount = fetched.nodes.size,
                            lastError = null,
                            isMikanPanel = fetched.isMikanPanel,
                            mikanConn = fetched.mikanConn,
                            updateIntervalHours = fetched.updateIntervalHours,
                            usedBytes = fetched.usedBytes,
                            totalBytes = fetched.totalBytes,
                            expireTs = fetched.expireTs,
                            webPageUrl = fetched.webPageUrl,
                        )
                        val newNodes = SubscriptionParser.scopeNodesToSubscription(
                            nodes = fetched.nodes,
                            subId = sub.id,
                            groupName = updatedSub.name,
                        )
                        updateState { st ->
                            val delays = st.nodes.associate { it.id to it.delayMs }
                            val merged = newNodes.map { it.copy(delayMs = delays[it.id]) }
                            val others = st.nodes.filterNot { it.subId == sub.id }
                            val combined = (others + merged).distinctBy { it.id }
                            val combinedIds = combined.mapTo(HashSet()) { it.id }
                            val nextSelected = st.settings.selectedServerId
                                ?.takeIf { sel -> sel in combinedIds }
                                ?: combined.firstOrNull()?.id
                            st.copy(
                                subscriptions = st.subscriptions.map { if (it.id == sub.id) updatedSub else it },
                                nodes = combined,
                                settings = st.settings.copy(
                                    selectedServerId = nextSelected,
                                    favoriteServerIds = st.settings.favoriteServerIds.filter { it in combinedIds },
                                ),
                            )
                        }
                    }.onFailure { err ->
                        val failedSub = sub.copy(lastError = err.message ?: "Ошибка обновления")
                        updateState { st ->
                            st.copy(subscriptions = st.subscriptions.map { if (it.id == sub.id) failedSub else it })
                        }
                    }
                }
            } finally {
                if (subsJob === currentJob) {
                    _updatingSubs.value = false
                }
            }
        }
    }

    fun deleteSubscription(subId: String) {
        updateState { st ->
            val remainingNodes = st.nodes.filterNot { it.subId == subId }
            val remainingIds = remainingNodes.mapTo(HashSet()) { it.id }
            val nextSelected = st.settings.selectedServerId
                ?.takeIf { sel -> sel in remainingIds }
                ?: remainingNodes.firstOrNull()?.id
            st.copy(
                subscriptions = st.subscriptions.filterNot { it.id == subId },
                nodes = remainingNodes,
                settings = st.settings.copy(
                    selectedServerId = nextSelected,
                    favoriteServerIds = st.settings.favoriteServerIds.filter { it in remainingIds },
                ),
            )
        }
    }

    fun importTextOrUrl(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        if ((trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) &&
            !trimmed.contains('\n') && !trimmed.contains('@')
        ) {
            addSubscription("", trimmed)
            return
        }
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                SubscriptionParser.parsePayload(trimmed, "Импорт")
            }
            if (parsed.isEmpty()) {
                _bannerMessage.value = "Не удалось распознать серверы в тексте (проверьте формат URI/YAML/JSON/Base64)"
                return@launch
            }
            var addedCount = 0
            updateState { st ->
                val existingIds = st.nodes.map { it.id }.toSet()
                val added = parsed.filterNot { it.id in existingIds }
                addedCount = added.size
                val combined = st.nodes + added
                val nextSelected = st.settings.selectedServerId ?: combined.firstOrNull()?.id
                st.copy(
                    nodes = combined,
                    settings = st.settings.copy(selectedServerId = nextSelected),
                )
            }
            _bannerMessage.value = if (addedCount > 0) {
                "Импортировано новых серверов: $addedCount"
            } else {
                "Все серверы (${parsed.size}) уже добавлены"
            }
        }
    }

    fun testAllDelays() {
        val snapshot = _storedState.value
        val nodes = snapshot.nodes
        if (nodes.isEmpty()) return
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            _testingDelays.value = true
            try {
                if (runtimeState.value.connectionState == ConnectionState.Connected) {
                    withContext(Dispatchers.IO) {
                        val nameToId = RelayVpnService.getProxyNodeMap()
                            .ifEmpty { repo.readActiveProxyNodeMap() }
                        if (nameToId.isEmpty()) return@withContext
                        runCatching {
                            CitrusEngine.healthCheckGroup("PROXY") { proxyName, delayMs ->
                                val id = nameToId[proxyName] ?: return@healthCheckGroup
                                updateNodeDelay(id, delayMs)
                            }
                        }
                    }
                } else {
                    val sem = Semaphore(4)
                    val rejectInsecure = snapshot.settings.rejectInsecureTls
                    withContext(Dispatchers.IO) {
                        coroutineScope {
                            nodes.map { node ->
                                async {
                                    sem.withPermit {
                                        val yaml = CitrusConfigBuilder.buildSingleProxyYaml(
                                            node,
                                            rejectInsecureTls = rejectInsecure,
                                        )
                                        val res = CitrusEngine.urlTestProxyYaml(yaml)
                                        val delay = res.delay.takeIf { it > 0 }
                                        updateNodeDelay(node.id, delay)
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                }
            } finally {
                if (pingJob === currentJob) {
                    _testingDelays.value = false
                }
                withContext(Dispatchers.IO) {
                    persistMutex.withLock {
                        repo.saveState(_storedState.value)
                    }
                }
            }
        }
    }

    private fun updateNodeDelay(nodeId: String, delayMs: Int?) {
        _storedState.update { st ->
            val updated = st.nodes.map { if (it.id == nodeId) it.copy(delayMs = delayMs) else it }
            st.copy(nodes = updated)
        }
    }

    fun updateGeoDatabases() {
        geoJob?.cancel()
        geoJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            _updatingGeo.value = true
            try {
                val res = withContext(Dispatchers.IO) {
                    GeoDatabaseManager.downloadLatestGeoDatabases(getApplication())
                }
                res.onSuccess { status ->
                    _geoStatus.value = status
                    _bannerMessage.value = "GeoIP и GeoSite базы успешно обновлены"
                }.onFailure { err ->
                    _bannerMessage.value = "Ошибка обновления Geo-баз: ${err.message}"
                }
            } finally {
                if (geoJob === currentJob) {
                    _updatingGeo.value = false
                }
            }
        }
    }

    fun connectOrDisconnect() {
        val cs = runtimeState.value.connectionState
        if (cs == ConnectionState.Disconnecting) return
        if (isTunnelActive()) {
            disconnect()
        } else {
            connectSelected()
        }
    }

    fun connectSelected() {
        val cs = runtimeState.value.connectionState
        if (cs == ConnectionState.Connecting || cs == ConnectionState.Disconnecting) return
        val st = _storedState.value
        val selected = st.nodes.firstOrNull { it.id == st.settings.selectedServerId }
            ?: st.nodes.firstOrNull()
        if (selected == null) {
            _bannerMessage.value = "Сначала добавьте сервер или подписку"
            return
        }

        val prepareIntent = VpnService.prepare(getApplication())
        if (prepareIntent != null) {
            _pendingVpnPermission.value = prepareIntent
            return
        }

        startVpnWithNode(selected)
    }

    fun onVpnPermissionResult(granted: Boolean) {
        _pendingVpnPermission.value = null
        if (granted) {
            connectSelected()
        } else {
            _bannerMessage.value = "Разрешение на запуск туннеля не предоставлено"
        }
    }

    fun reconnectCurrent() {
        restartConnection()
    }

    fun restartConnection() {
        if (runtimeState.value.connectionState == ConnectionState.Disconnecting) return
        val st = _storedState.value
        val selected = st.nodes.firstOrNull { it.id == st.settings.selectedServerId }
            ?: st.nodes.firstOrNull() ?: return
        _settingsChangedWhileConnected.value = false
        startVpnWithNode(selected)
    }

    fun disconnect() {
        if (!isTunnelActive()) return
        _settingsChangedWhileConnected.value = false
        val ctx = getApplication<Application>()
        runCatching {
            ctx.startService(RelayVpnService.buildStopIntent(ctx))
        }.onFailure { err ->
            RelayVpnService.appendLog("ERROR", "Ошибка остановки службы: ${err.message}")
        }
    }

    private fun buildConfigForState(selected: ServerNode, st: StoredRelayState) =
        CitrusConfigBuilder.buildConfig(
            selected = selected,
            allNodes = st.nodes,
            routing = st.settings.routingMode,
            ipv6 = st.settings.ipv6Enabled,
            bypassLan = st.settings.bypassLan,
            debugLogging = BuildConfig.DEBUG,
            rejectInsecureTls = st.settings.rejectInsecureTls,
            dnsPreset = st.settings.dnsPreset,
            customDnsUrl = st.settings.customDnsUrl,
            fakeIpEnabled = st.settings.fakeIpEnabled,
            clientFingerprint = st.settings.clientFingerprint,
            autoFastestEnabled = st.settings.autoFastestEnabled,
            adblockEnabled = st.settings.adblockEnabled,
            customRules = st.settings.customRules,
            perfProfile = st.settings.perfProfile,
            useMrsRules = st.settings.useMrsRules,
            hasLocalRuMrs = RelayVpnService.hasLocalRuMrsFiles(getApplication()),
            proxyChains = st.settings.proxyChains,
        )

    private fun startVpnWithNode(selected: ServerNode) {
        val ctx = getApplication<Application>()
        val st = _storedState.value
        _settingsChangedWhileConnected.value = false
        viewModelScope.launch(Dispatchers.IO) {
            val built = try {
                buildConfigForState(selected, st)
            } catch (e: Exception) {
                _bannerMessage.value = e.message ?: "Не удалось собрать профиль подключения"
                return@launch
            }
            val proxyToNode = built.nodeIdToProxyName.entries.associate { (id, name) -> name to id }
            RelayVpnService.updateProxyNodeMap(proxyToNode)
            _nodeIdToProxyName.value = built.nodeIdToProxyName
            val profileDir = repo.writeActiveProfileConfig(built.yaml, built.selectedProxyName, proxyToNode)
            val intent = RelayVpnService.buildStartIntent(
                context = ctx,
                profileDir = profileDir,
                selectedProxyName = built.selectedProxyName,
                tunStack = st.settings.tunStack.id,
                tunMode = true,
                ipv6 = st.settings.ipv6Enabled,
                bypassLan = st.settings.bypassLan,
                autoFailover = st.settings.autoPingFailover,
                splitMode = st.settings.splitTunnelMode,
                splitPackages = st.settings.splitTunnelPackages,
                perfProfile = st.settings.perfProfile,
            )
            runCatching {
                ContextCompat.startForegroundService(ctx, intent)
            }.onFailure { err ->
                RelayVpnService.appendLog("ERROR", "Не удалось запустить службу туннеля: ${err.message}")
                _bannerMessage.value = "Система запретила запуск фоновой службы. Попробуйте снова."
            }
        }
    }

    private fun isTunnelActive(): Boolean {
        val cs = runtimeState.value.connectionState
        return cs == ConnectionState.Connected || cs == ConnectionState.Connecting
    }

    fun cancelPulse() {
        pulseJob?.cancel()
        pulseJob = null
        _pulseState.update { it.copy(stage = PulseStage.IDLE, progressPct = 0, currentStep = "", errorMessage = null) }
    }

    fun resetPulse() {
        pulseJob?.cancel()
        pulseJob = null
        _pulseState.value = PulseState()
    }

    fun runPulseBaseline(forceRefresh: Boolean = true) {
        if (isTunnelActive()) {
            _pulseState.update {
                it.copy(
                    stage = PulseStage.ERROR,
                    progressPct = 0,
                    currentStep = "",
                    errorMessage = "Отключите маршрут на главной, чтобы замерить чистый канал провайдера",
                )
            }
            return
        }
        pulseJob?.cancel()
        pulseJob = viewModelScope.launch {
            val existing = _pulseState.value.baseline
            val now = System.currentTimeMillis() / 1000L
            if (!forceRefresh && existing != null && (now - existing.timestampEpoch) < 1800L) {
                _pulseState.update {
                    it.copy(
                        stage = PulseStage.COMPLETED,
                        progressPct = 100,
                        currentStep = "Использован свежий эталонный замер (< 30 мин)",
                        errorMessage = null,
                    )
                }
                return@launch
            }

            _pulseState.update {
                it.copy(
                    stage = PulseStage.RUNNING_BASELINE,
                    progressPct = 8,
                    currentStep = "Эталонный замер прямого канала...",
                    errorMessage = null,
                )
            }
            try {
                val sample = PulseEngine.runSample("Прямой канал", isBaseline = true) { pct, step ->
                    _pulseState.update { it.copy(progressPct = pct, currentStep = step) }
                }
                _pulseState.update { cur ->
                    val updatedVerdict = cur.active?.let { act ->
                        PulseEngine.computeVerdict(sample, act, _storedState.value.settings.routingMode)
                    }
                    cur.copy(
                        baseline = sample,
                        verdict = updatedVerdict,
                        stage = PulseStage.COMPLETED,
                        progressPct = 100,
                        currentStep = "Эталонный профиль обновлён",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                _pulseState.update {
                    it.copy(
                        stage = PulseStage.ERROR,
                        progressPct = 0,
                        errorMessage = err.message ?: "Ошибка замера эталона",
                    )
                }
            }
        }
    }

    fun runPulseActive() {
        if (runtimeState.value.connectionState != ConnectionState.Connected) {
            _pulseState.update {
                it.copy(
                    stage = PulseStage.ERROR,
                    progressPct = 0,
                    errorMessage = "Подключите сервер для замера активного маршрута",
                )
            }
            return
        }
        pulseJob?.cancel()
        pulseJob = viewModelScope.launch {
            val modeLabel = "Туннель ASTAT"
            _pulseState.update {
                it.copy(
                    stage = PulseStage.RUNNING_ACTIVE,
                    progressPct = 8,
                    currentStep = "Замер через $modeLabel...",
                    errorMessage = null,
                )
            }
            try {
                val sample = PulseEngine.runSample(modeLabel, isBaseline = false) { pct, step ->
                    _pulseState.update { it.copy(progressPct = pct, currentStep = step) }
                }
                _pulseState.update { cur ->
                    val verdict = PulseEngine.computeVerdict(
                        cur.baseline,
                        sample,
                        _storedState.value.settings.routingMode,
                    )
                    cur.copy(
                        active = sample,
                        verdict = verdict,
                        stage = PulseStage.COMPLETED,
                        progressPct = 100,
                        currentStep = "Диагностика завершена",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                _pulseState.update {
                    it.copy(
                        stage = PulseStage.ERROR,
                        progressPct = 0,
                        errorMessage = err.message ?: "Ошибка замера через туннель",
                    )
                }
            }
        }
    }

    private fun refreshDetectedPerfTier() {
        viewModelScope.launch(Dispatchers.IO) {
            _detectedPerfTier.value = DevicePerfDetector.detect(getApplication())
        }
    }

    fun registerPowerSaveObservers() {
        if (powerSaveReceiver != null) return
        val app = getApplication<Application>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                refreshDetectedPerfTier()
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching {
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            powerSaveReceiver = receiver
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refreshDetectedPerfTier()
            }
        }
        runCatching {
            app.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer,
            )
            animScaleObserver = observer
        }
    }
}
