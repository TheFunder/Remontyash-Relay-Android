package com.remontyash.relay.viewmodel

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.kr328.clash.core.CitrusEngine
import com.remontyash.relay.core.CitrusConfigBuilder
import com.remontyash.relay.core.PulseEngine
import com.remontyash.relay.core.PulseStage
import com.remontyash.relay.core.PulseState
import com.remontyash.relay.core.SubscriptionParser
import com.remontyash.relay.data.AppSettings
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.GeoDatabaseStatus
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.data.InstalledAppInfo
import com.remontyash.relay.data.MinigameRecords
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.ServerNode
import com.remontyash.relay.data.SplitTunnelMode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.data.Subscription
import com.remontyash.relay.data.TunStackMode
import com.remontyash.relay.data.RelayRepository
import com.remontyash.relay.vpn.GeoDatabaseManager
import com.remontyash.relay.vpn.RelayRuntimeState
import com.remontyash.relay.vpn.RelayVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class RelayViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = RelayRepository(application)

    private val _storedState = MutableStateFlow(repo.loadState())
    val storedState: StateFlow<StoredRelayState> = _storedState.asStateFlow()

    val runtimeState: StateFlow<RelayRuntimeState> = RelayVpnService.runtimeState
    val connectionState: StateFlow<ConnectionState> = RelayVpnService.runtimeState
        .map { it.connectionState }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, RelayVpnService.runtimeState.value.connectionState)
    val logs = RelayVpnService.logs

    private val _updatingSubs = MutableStateFlow(false)
    val updatingSubs: StateFlow<Boolean> = _updatingSubs.asStateFlow()

    private val _testingDelays = MutableStateFlow(false)
    val testingDelays: StateFlow<Boolean> = _testingDelays.asStateFlow()

    private val _updatingGeo = MutableStateFlow(false)
    val updatingGeo: StateFlow<Boolean> = _updatingGeo.asStateFlow()

    private val _geoStatus = MutableStateFlow(GeoDatabaseManager.getStatus(application))
    val geoStatus: StateFlow<GeoDatabaseStatus> = _geoStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _snowResetToken = MutableStateFlow(0)
    val snowResetToken: StateFlow<Int> = _snowResetToken.asStateFlow()

    private val _pendingVpnPermission = MutableStateFlow<Intent?>(null)
    val pendingVpnPermission: StateFlow<Intent?> = _pendingVpnPermission.asStateFlow()

    private val _pulseState = MutableStateFlow(PulseState())
    val pulseState: StateFlow<PulseState> = _pulseState.asStateFlow()

    private var pingJob: Job? = null
    private var subsJob: Job? = null
    private var geoJob: Job? = null
    private var pulseJob: Job? = null

    val coreVersion: String by lazy { CitrusEngine.coreVersion() }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            GeoDatabaseManager.ensureBundledGeoDatabases(getApplication())
            _geoStatus.value = GeoDatabaseManager.getStatus(getApplication())
            loadInstalledApps()
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun clearSnowDrifts() {
        _snowResetToken.value += 1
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

    private fun updateState(transform: (StoredRelayState) -> StoredRelayState) {
        var latest: StoredRelayState? = null
        _storedState.update { cur ->
            transform(cur).also { latest = it }
        }
        latest?.let { repo.saveState(it) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        updateState { it.copy(settings = transform(it.settings)) }
    }

    fun setDarkMode(dark: Boolean) = updateSettings { it.copy(darkMode = dark) }
    fun setBackdropPreset(preset: BackdropPreset) = updateSettings { it.copy(backdropPreset = preset) }
    fun setBackdropIntensity(intensity: Int) = updateSettings { it.copy(backdropIntensity = intensity.coerceIn(0, 100)) }
    fun setBackdropAnimated(animated: Boolean) = updateSettings { it.copy(backdropAnimated = animated) }
    fun setGraphicsQuality(quality: GraphicsQuality) = updateSettings { it.copy(graphicsQuality = quality) }
    fun setRgbAccentEnabled(enabled: Boolean) = updateSettings { it.copy(rgbAccentEnabled = enabled) }
    fun markVersionSeen(version: String) = updateSettings { it.copy(lastSeenVersion = version) }
    fun setShowMascot(show: Boolean) = updateSettings { it.copy(showMascot = show) }
    fun setSnowEnabled(enabled: Boolean) = updateSettings { it.copy(snowEnabled = enabled) }
    fun setAutoConnect(enabled: Boolean) = updateSettings { it.copy(autoConnectOnLaunch = enabled) }
    fun setAutoPingFailover(enabled: Boolean) = updateSettings { it.copy(autoPingFailover = enabled) }
    fun setIpv6Enabled(enabled: Boolean) = updateSettings { it.copy(ipv6Enabled = enabled) }
    fun setBypassLan(enabled: Boolean) = updateSettings { it.copy(bypassLan = enabled) }
    fun setTunStack(stack: TunStackMode) = updateSettings { it.copy(tunStack = stack) }

    fun setTunMode(enabled: Boolean) {
        updateSettings { it.copy(tunEnabled = enabled) }
        if (isTunnelActive()) restartConnection()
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
        updateSettings { s ->
            val current = s.splitTunnelPackages.toMutableSet()
            if (!current.add(packageName)) current.remove(packageName)
            s.copy(splitTunnelPackages = current.toList().sorted())
        }
    }

    fun selectServer(serverId: String) {
        val node = _storedState.value.nodes.firstOrNull { it.id == serverId } ?: return
        updateSettings { it.copy(selectedServerId = serverId) }
        if (runtimeState.value.connectionState == ConnectionState.Connected) {
            val built = CitrusConfigBuilder.buildConfig(
                selected = node,
                allNodes = _storedState.value.nodes,
                routing = _storedState.value.settings.routingMode,
                ipv6 = _storedState.value.settings.ipv6Enabled,
                bypassLan = _storedState.value.settings.bypassLan,
            )
            val proxyName = built.nodeIdToProxyName[node.id] ?: node.name
            repo.writeActiveProfileConfig(built.yaml, proxyName)
            val intent = RelayVpnService.buildSwitchProxyIntent(getApplication(), proxyName)
            getApplication<Application>().startService(intent)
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
        subsJob?.cancel()
        subsJob = viewModelScope.launch {
            _updatingSubs.value = true
            val result = withContext(Dispatchers.IO) {
                SubscriptionParser.fetchSubscription(sub.url, sub.name)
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
                val newNodes = res.nodes.map { it.copy(subId = subId, group = updatedSub.name) }
                updateState { st ->
                    val preservedDelayById = st.nodes.associate { it.id to it.delayMs }
                    val mergedSubNodes = newNodes.map { it.copy(delayMs = preservedDelayById[it.id]) }
                    val otherNodes = st.nodes.filterNot { it.subId == subId }
                    val combined = otherNodes + mergedSubNodes
                    val nextSelected = st.settings.selectedServerId
                        ?.takeIf { sel -> combined.any { it.id == sel } }
                        ?: combined.firstOrNull()?.id
                    st.copy(
                        subscriptions = st.subscriptions.map { if (it.id == subId) updatedSub else it },
                        nodes = combined,
                        settings = st.settings.copy(selectedServerId = nextSelected),
                    )
                }
                _bannerMessage.value = "Подписка «${updatedSub.name}»: загружено ${res.nodes.size} узлов"
            }.onFailure { err ->
                val failedSub = sub.copy(lastError = err.message ?: "Ошибка обновления")
                updateState { st ->
                    st.copy(subscriptions = st.subscriptions.map { if (it.id == subId) failedSub else it })
                }
                _bannerMessage.value = err.message ?: "Не удалось обновить подписку"
            }
            _updatingSubs.value = false
        }
    }

    fun refreshAllSubscriptions() {
        val subs = _storedState.value.subscriptions
        if (subs.isEmpty()) return
        subsJob?.cancel()
        subsJob = viewModelScope.launch {
            _updatingSubs.value = true
            for (sub in subs) {
                val res = withContext(Dispatchers.IO) {
                    SubscriptionParser.fetchSubscription(sub.url, sub.name)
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
                    val newNodes = fetched.nodes.map { it.copy(subId = sub.id, group = updatedSub.name) }
                    updateState { st ->
                        val delays = st.nodes.associate { it.id to it.delayMs }
                        val merged = newNodes.map { it.copy(delayMs = delays[it.id]) }
                        val others = st.nodes.filterNot { it.subId == sub.id }
                        val combined = others + merged
                        val nextSelected = st.settings.selectedServerId
                            ?.takeIf { sel -> combined.any { it.id == sel } }
                            ?: combined.firstOrNull()?.id
                        st.copy(
                            subscriptions = st.subscriptions.map { if (it.id == sub.id) updatedSub else it },
                            nodes = combined,
                            settings = st.settings.copy(selectedServerId = nextSelected),
                        )
                    }
                }.onFailure { err ->
                    val failedSub = sub.copy(lastError = err.message ?: "Ошибка обновления")
                    updateState { st ->
                        st.copy(subscriptions = st.subscriptions.map { if (it.id == sub.id) failedSub else it })
                    }
                }
            }
            _updatingSubs.value = false
        }
    }

    fun deleteSubscription(subId: String) {
        updateState { st ->
            val remainingNodes = st.nodes.filterNot { it.subId == subId }
            val nextSelected = st.settings.selectedServerId
                ?.takeIf { sel -> remainingNodes.any { it.id == sel } }
                ?: remainingNodes.firstOrNull()?.id
            st.copy(
                subscriptions = st.subscriptions.filterNot { it.id == subId },
                nodes = remainingNodes,
                settings = st.settings.copy(selectedServerId = nextSelected),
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
        val parsed = SubscriptionParser.parsePayload(trimmed, "Импорт")
        if (parsed.isEmpty()) {
            _bannerMessage.value = "Не удалось распознать серверы в тексте (проверьте формат URI/YAML/JSON/Base64)"
            return
        }
        updateState { st ->
            val existingIds = st.nodes.map { it.id }.toSet()
            val added = parsed.filterNot { it.id in existingIds }
            val combined = st.nodes + added
            val nextSelected = st.settings.selectedServerId ?: combined.firstOrNull()?.id
            st.copy(
                nodes = combined,
                settings = st.settings.copy(selectedServerId = nextSelected),
            )
        }
        _bannerMessage.value = "Импортировано серверов: ${parsed.size}"
    }

    fun testAllDelays() {
        val nodes = _storedState.value.nodes
        if (nodes.isEmpty()) return
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            _testingDelays.value = true
            try {
                if (runtimeState.value.connectionState == ConnectionState.Connected) {
                    val selected = _storedState.value.nodes.firstOrNull {
                        it.id == _storedState.value.settings.selectedServerId
                    } ?: nodes.first()
                    val built = CitrusConfigBuilder.buildConfig(
                        selected = selected,
                        allNodes = nodes,
                        routing = _storedState.value.settings.routingMode,
                        ipv6 = _storedState.value.settings.ipv6Enabled,
                        bypassLan = _storedState.value.settings.bypassLan,
                    )
                    val nameToId = built.nodeIdToProxyName.entries.associate { (id, name) -> name to id }
                    withContext(Dispatchers.IO) {
                        runCatching {
                            CitrusEngine.healthCheckGroup("PROXY") { proxyName, delayMs ->
                                val id = nameToId[proxyName] ?: return@healthCheckGroup
                                updateNodeDelay(id, delayMs)
                            }
                        }
                    }
                } else {
                    val sem = Semaphore(4)
                    withContext(Dispatchers.IO) {
                        coroutineScope {
                            nodes.map { node ->
                                async {
                                    sem.withPermit {
                                        val yaml = CitrusConfigBuilder.buildSingleProxyYaml(node)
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
                _testingDelays.value = false
                repo.saveState(_storedState.value)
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
            _updatingGeo.value = true
            val res = withContext(Dispatchers.IO) {
                GeoDatabaseManager.downloadLatestGeoDatabases(getApplication())
            }
            res.onSuccess { status ->
                _geoStatus.value = status
                _bannerMessage.value = "GeoIP и GeoSite базы успешно обновлены"
            }.onFailure { err ->
                _bannerMessage.value = "Ошибка обновления Geo-баз: ${err.message}"
            }
            _updatingGeo.value = false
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

    fun restartConnection() {
        if (runtimeState.value.connectionState == ConnectionState.Disconnecting) return
        val st = _storedState.value
        val selected = st.nodes.firstOrNull { it.id == st.settings.selectedServerId }
            ?: st.nodes.firstOrNull() ?: return
        startVpnWithNode(selected)
    }

    fun disconnect() {
        if (!isTunnelActive()) return
        val ctx = getApplication<Application>()
        ctx.startService(RelayVpnService.buildStopIntent(ctx))
    }

    private fun startVpnWithNode(selected: ServerNode) {
        val ctx = getApplication<Application>()
        val st = _storedState.value
        viewModelScope.launch(Dispatchers.IO) {
            val built = CitrusConfigBuilder.buildConfig(
                selected = selected,
                allNodes = st.nodes,
                routing = st.settings.routingMode,
                ipv6 = st.settings.ipv6Enabled,
                bypassLan = st.settings.bypassLan,
                debugLogging = com.remontyash.relay.BuildConfig.DEBUG,
            )
            val profileDir = repo.writeActiveProfileConfig(built.yaml, built.selectedProxyName)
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
            )
            androidx.core.content.ContextCompat.startForegroundService(ctx, intent)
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

            val wasConnected = isTunnelActive()
            if (wasConnected) {
                disconnect()
                withTimeoutOrNull(6000L) {
                    runtimeState.first { it.connectionState == ConnectionState.Disconnected }
                }
            }

            _pulseState.update {
                it.copy(
                    stage = PulseStage.RUNNING_BASELINE,
                    progressPct = 8,
                    currentStep = "Эталонный замер прямого канала...",
                    errorMessage = null,
                )
            }
            val res = runCatching {
                PulseEngine.runSample("Прямой канал", isBaseline = true) { pct, step ->
                    _pulseState.update { it.copy(progressPct = pct, currentStep = step) }
                }
            }
            res.onSuccess { sample ->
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
                if (wasConnected) connectSelected()
            }.onFailure { err ->
                _pulseState.update {
                    it.copy(
                        stage = PulseStage.ERROR,
                        progressPct = 0,
                        errorMessage = err.message ?: "Ошибка замера эталона",
                    )
                }
                if (wasConnected) connectSelected()
            }
        }
    }

    fun runPulseActive() {
        if (runtimeState.value.connectionState != ConnectionState.Connected) {
            _pulseState.update {
                it.copy(
                    stage = PulseStage.ERROR,
                    progressPct = 0,
                    errorMessage = "Подключите узел для замера активного маршрута",
                )
            }
            return
        }
        pulseJob?.cancel()
        pulseJob = viewModelScope.launch {
            val nodeLabel = runtimeState.value.activeProxyName.ifBlank { "Relay" }
            val modeLabel = "TUN Mode ($nodeLabel)"
            _pulseState.update {
                it.copy(
                    stage = PulseStage.RUNNING_ACTIVE,
                    progressPct = 55,
                    currentStep = "Замер через $modeLabel...",
                    errorMessage = null,
                )
            }
            val res = runCatching {
                PulseEngine.runSample(modeLabel, isBaseline = false) { pct, step ->
                    _pulseState.update { it.copy(progressPct = 50 + pct / 2, currentStep = step) }
                }
            }
            res.onSuccess { sample ->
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
            }.onFailure { err ->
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

    fun runPulseFull(forceRefresh: Boolean = false) {
        pulseJob?.cancel()
        pulseJob = viewModelScope.launch {
            val now = System.currentTimeMillis() / 1000L
            val cachedBase = _pulseState.value.baseline?.takeIf { !forceRefresh && (now - it.timestampEpoch) < 1800L }
            val baselineSample = if (cachedBase != null) {
                cachedBase
            } else {
                val wasConnected = isTunnelActive()
                if (wasConnected) {
                    disconnect()
                    withTimeoutOrNull(6000L) {
                        runtimeState.first { it.connectionState == ConnectionState.Disconnected }
                    }
                }
                _pulseState.update {
                    it.copy(
                        stage = PulseStage.RUNNING_BASELINE,
                        progressPct = 8,
                        currentStep = "Шаг 1/2: замер прямого канала...",
                        errorMessage = null,
                    )
                }
                val baseRes = runCatching {
                    PulseEngine.runSample("Прямой канал", isBaseline = true) { pct, step ->
                        _pulseState.update { it.copy(progressPct = pct / 2, currentStep = step) }
                    }
                }.getOrElse { err ->
                    _pulseState.update {
                        it.copy(
                            stage = PulseStage.ERROR,
                            progressPct = 0,
                            errorMessage = err.message ?: "Ошибка замера эталона",
                        )
                    }
                    if (wasConnected) connectSelected()
                    return@launch
                }
                _pulseState.update { it.copy(baseline = baseRes) }

                if (wasConnected) {
                    _pulseState.update {
                        it.copy(
                            stage = PulseStage.SWITCHING_TO_ACTIVE,
                            progressPct = 50,
                            currentStep = "Восстановление туннеля для шага 2...",
                        )
                    }
                    connectSelected()
                    val reconnected = withTimeoutOrNull(10_000L) {
                        runtimeState.first { it.connectionState == ConnectionState.Connected }
                    } != null
                    if (!reconnected) {
                        _pulseState.update {
                            it.copy(
                                stage = PulseStage.ERROR,
                                progressPct = 0,
                                errorMessage = "Не удалось восстановить туннель для контрольного замера",
                            )
                        }
                        return@launch
                    }
                }
                baseRes
            }

            if (runtimeState.value.connectionState != ConnectionState.Connected) {
                val verdict = PulseEngine.computeVerdict(
                    baselineSample,
                    baselineSample,
                    _storedState.value.settings.routingMode,
                )
                _pulseState.update {
                    it.copy(
                        baseline = baselineSample,
                        active = baselineSample,
                        verdict = verdict,
                        stage = PulseStage.COMPLETED,
                        progressPct = 100,
                        currentStep = "Эталон измерен (подключите узел для сравнения «До / После»)",
                    )
                }
                return@launch
            }

            val nodeLabel = runtimeState.value.activeProxyName.ifBlank { "Relay" }
            val modeLabel = "TUN Mode ($nodeLabel)"
            _pulseState.update {
                it.copy(
                    stage = PulseStage.RUNNING_ACTIVE,
                    progressPct = 55,
                    currentStep = "Шаг 2/2: замер через $modeLabel...",
                    errorMessage = null,
                )
            }
            val actRes = runCatching {
                PulseEngine.runSample(modeLabel, isBaseline = false) { pct, step ->
                    _pulseState.update { it.copy(progressPct = 50 + pct / 2, currentStep = step) }
                }
            }.getOrElse { err ->
                _pulseState.update {
                    it.copy(
                        stage = PulseStage.ERROR,
                        progressPct = 0,
                        errorMessage = err.message ?: "Ошибка контрольного замера",
                    )
                }
                return@launch
            }
            val verdict = PulseEngine.computeVerdict(
                baselineSample,
                actRes,
                _storedState.value.settings.routingMode,
            )
            _pulseState.update {
                it.copy(
                    baseline = baselineSample,
                    active = actRes,
                    verdict = verdict,
                    stage = PulseStage.COMPLETED,
                    progressPct = 100,
                    currentStep = "Диагностика завершена",
                )
            }
        }
    }
}
