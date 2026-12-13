package com.remontyash.relay

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.vpn.RelayVpnService
import com.remontyash.relay.ui.components.FrostedBottomBar
import com.remontyash.relay.ui.components.GlassSculptureBackdrop
import com.remontyash.relay.ui.components.LocalGlassBackdropState
import com.remontyash.relay.ui.components.MinigameTab
import com.remontyash.relay.ui.components.MinigamesModal
import com.remontyash.relay.ui.components.NavBarItem
import com.remontyash.relay.ui.components.OnboardingModal
import com.remontyash.relay.ui.components.PulseDiagnosticModal
import com.remontyash.relay.ui.components.WhatsNewModal
import com.remontyash.relay.ui.components.isVersionBefore321
import com.remontyash.relay.ui.components.rememberGlassBackdropState
import com.remontyash.relay.ui.screens.HomeScreen
import com.remontyash.relay.ui.screens.ServersScreen
import com.remontyash.relay.ui.screens.SettingsScreen
import com.remontyash.relay.ui.screens.TrafficScreen
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.RemontyashTheme
import com.remontyash.relay.update.AppUpdater
import com.remontyash.relay.update.UpdateDialog
import com.remontyash.relay.viewmodel.RelayViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: RelayViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val stored by viewModel.storedState.collectAsStateWithLifecycle()
            val rootConnection by viewModel.connectionState.collectAsStateWithLifecycle()
            val updatingSubs by viewModel.updatingSubs.collectAsStateWithLifecycle()
            val testingDelays by viewModel.testingDelays.collectAsStateWithLifecycle()
            val updatingGeo by viewModel.updatingGeo.collectAsStateWithLifecycle()
            val geoStatus by viewModel.geoStatus.collectAsStateWithLifecycle()
            val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
            val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
            val pendingVpnPerm by viewModel.pendingVpnPermission.collectAsStateWithLifecycle()
            val stateLoaded by viewModel.stateLoaded.collectAsStateWithLifecycle()
            val pulseState by viewModel.pulseState.collectAsStateWithLifecycle()

            val vpnPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                viewModel.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
            }

            val notifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { _ -> }

            val context = LocalContext.current
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            LaunchedEffect(stateLoaded) {
                if (stateLoaded && stored.settings.autoConnectOnLaunch && stored.nodes.isNotEmpty()) {
                    viewModel.connectSelected()
                }
            }

            LaunchedEffect(pendingVpnPerm) {
                pendingVpnPerm?.let { vpnPermLauncher.launch(it) }
            }

            LaunchedEffect(bannerMessage) {
                if (bannerMessage != null) {
                    delay(3400L)
                    viewModel.clearBanner()
                }
            }

            LaunchedEffect(stored.settings.darkMode) {
                val barStyle = if (stored.settings.darkMode) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
            }

            RemontyashTheme(
                darkTheme = stored.settings.darkMode,
                backdropPreset = stored.settings.backdropPreset,
            ) {
                var currentTab by rememberSaveable { mutableStateOf("home") }
                var trafficInitialSubTab by remember { mutableIntStateOf(0) }
                var showMinigames by remember { mutableStateOf(false) }
                var showPulse by remember { mutableStateOf(false) }
                var onboardingDismissed by rememberSaveable { mutableStateOf(false) }
                var whatsNewDismissed by rememberSaveable { mutableStateOf(false) }
                var powerButtonCenter by remember { mutableStateOf(Offset.Zero) }
                val fullRipple = remember { Animatable(1f) }
                val prevConnRef = remember { arrayOf<ConnectionState?>(null) }

                LaunchedEffect(rootConnection) {
                    val prev = prevConnRef[0]
                    prevConnRef[0] = rootConnection
                    if (rootConnection == ConnectionState.Connected && prev != null && prev != ConnectionState.Connected) {
                        fullRipple.snapTo(0f)
                        fullRipple.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 2000,
                                easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
                            ),
                        )
                    }
                }

                val navItems = remember {
                    listOf(
                        NavBarItem("home", "Главная", Icons.Default.Home),
                        NavBarItem("servers", "Серверы", Icons.Default.Dns),
                        NavBarItem("traffic", "Трафик", Icons.Default.DataUsage),
                        NavBarItem("settings", "Настройки", Icons.Default.Settings),
                    )
                }

                val glassBackdropState = rememberGlassBackdropState()

                CompositionLocalProvider(LocalGlassBackdropState provides glassBackdropState) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        GlassSculptureBackdrop(
                            dark = stored.settings.darkMode,
                            preset = stored.settings.backdropPreset,
                            connected = rootConnection == ConnectionState.Connected,
                            graphicsQuality = stored.settings.graphicsQuality,
                            rippleProgress = fullRipple.value,
                            rippleOrigin = powerButtonCenter,
                            backdropState = glassBackdropState,
                        )

                        // Foreground Layer 1: Frosted Glass Pages with 120Hz Spring Transitions
                        val tabOrder = remember { listOf("home", "servers", "traffic", "settings") }
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                val fromIdx = tabOrder.indexOf(initialState)
                                val toIdx = tabOrder.indexOf(targetState)
                                val dir = if (toIdx >= fromIdx) 1 else -1
                                (slideInHorizontally(
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                                    initialOffsetX = { fullWidth -> (fullWidth * 0.14f * dir).toInt() },
                                ) + fadeIn(tween(180))) togetherWith (slideOutHorizontally(
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 440f),
                                    targetOffsetX = { fullWidth -> (-fullWidth * 0.10f * dir).toInt() },
                                ) + fadeOut(tween(140)))
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding(),
                            label = "main_tab_transition",
                        ) { activeTab ->
                            when (activeTab) {
                                "home" -> HomeScreen(
                                    stored = stored,
                                    runtimeFlow = viewModel.runtimeState,
                                    testingDelays = testingDelays,
                                    onConnectToggle = { viewModel.connectOrDisconnect() },
                                    onRestartCore = { viewModel.restartConnection() },
                                    onToggleSmartRu = { on ->
                                        viewModel.setRoutingMode(if (on) RoutingMode.ALL_EXCEPT_RU else RoutingMode.GLOBAL)
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onTestDelays = { viewModel.testAllDelays() },
                                    onOpenServers = { currentTab = "servers" },
                                    onOpenTraffic = {
                                        trafficInitialSubTab = 0
                                        currentTab = "traffic"
                                    },
                                    onOpenSplitTunneling = {
                                        trafficInitialSubTab = 1
                                        currentTab = "traffic"
                                    },
                                    onOpenSettings = { currentTab = "settings" },
                                    onOpenMinigames = { showMinigames = true },
                                    onOpenPulse = { showPulse = true },
                                    onPowerButtonPositioned = { powerButtonCenter = it },
                                    lastPulseScore = pulseState.verdict?.score,
                                )
                                "servers" -> ServersScreen(
                                    stored = stored,
                                    runtimeFlow = viewModel.runtimeState,
                                    updatingSubs = updatingSubs,
                                    testingDelays = testingDelays,
                                    onSelectServer = { viewModel.selectServer(it) },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onDeleteServer = { viewModel.deleteServer(it) },
                                    onAddSubscription = { n, u -> viewModel.addSubscription(n, u) },
                                    onImportRaw = { viewModel.importTextOrUrl(it) },
                                    onRefreshSub = { viewModel.refreshSubscription(it) },
                                    onRefreshAllSubs = { viewModel.refreshAllSubscriptions() },
                                    onDeleteSub = { viewModel.deleteSubscription(it) },
                                    onTestAllDelays = { viewModel.testAllDelays() },
                                )
                                "traffic" -> TrafficScreen(
                                    stored = stored,
                                    runtimeFlow = viewModel.runtimeState,
                                    installedApps = installedApps,
                                    initialSubTab = trafficInitialSubTab,
                                    onSetSplitMode = { viewModel.setSplitTunnelMode(it) },
                                    onToggleAppSplit = { viewModel.toggleSplitTunnelPackage(it) },
                                )
                                "settings" -> SettingsScreen(
                                    stored = stored,
                                    geoStatus = geoStatus,
                                    updatingGeo = updatingGeo,
                                    coreVersion = viewModel.coreVersion,
                                    logsFlow = viewModel.logs,
                                    onSetDarkMode = { viewModel.setDarkMode(it) },
                                    onSetBackdropPreset = { viewModel.setBackdropPreset(it) },
                                    onSetGraphicsQuality = { viewModel.setGraphicsQuality(it) },
                                    onSetAutoConnect = { viewModel.setAutoConnect(it) },
                                    onSetAutoFailover = { viewModel.setAutoPingFailover(it) },
                                    onSetRoutingMode = { viewModel.setRoutingMode(it) },
                                    onSetTunStack = { viewModel.setTunStack(it) },
                                    onSetIpv6 = { viewModel.setIpv6Enabled(it) },
                                    onSetBypassLan = { viewModel.setBypassLan(it) },
                                    onUpdateGeo = { viewModel.updateGeoDatabases() },
                                    onOpenSplitTunneling = {
                                        trafficInitialSubTab = 1
                                        currentTab = "traffic"
                                    },
                                    onOpenPulse = { showPulse = true },
                                )
                            }
                        }

                        // Toast Banner
                        bannerMessage?.let { msg ->
                            BannerToast(
                                message = msg,
                                onDismiss = { viewModel.clearBanner() },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }

                        // Floating Frosted Bottom Navigation Bar
                        FrostedBottomBar(
                            items = navItems,
                            selectedId = currentTab,
                            onSelect = {
                                if (it == "traffic") trafficInitialSubTab = 0
                                currentTab = it
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                if (showMinigames) {
                    MinigamesModal(
                        initialTab = MinigameTab.BLAST,
                        records = stored.records,
                        onRecords = { viewModel.updateRecords(it) },
                        onDismiss = { showMinigames = false },
                    )
                }

                val showOnboarding = stateLoaded && stored.settings.lastSeenVersion == null && !onboardingDismissed
                val showWhatsNew = stateLoaded && !showOnboarding &&
                    isVersionBefore321(stored.settings.lastSeenVersion) &&
                    !whatsNewDismissed

                if (showOnboarding) {
                    OnboardingModal(
                        settings = stored.settings,
                        onSetDarkMode = { viewModel.setDarkMode(it) },
                        onSetBackdropPreset = { viewModel.setBackdropPreset(it) },
                        onImportUriOrSub = { viewModel.importTextOrUrl(it) },
                        onFinish = {
                            onboardingDismissed = true
                            viewModel.markVersionSeen(AppBrand.RELEASE_VERSION)
                        },
                        onLaunchPulse = {
                            onboardingDismissed = true
                            viewModel.markVersionSeen(AppBrand.RELEASE_VERSION)
                            showPulse = true
                        },
                    )
                } else if (showWhatsNew) {
                    WhatsNewModal(
                        onClose = {
                            whatsNewDismissed = true
                            viewModel.markVersionSeen(AppBrand.RELEASE_VERSION)
                        },
                        onLaunchPulse = {
                            whatsNewDismissed = true
                            viewModel.markVersionSeen(AppBrand.RELEASE_VERSION)
                            showPulse = true
                        },
                    )
                }

                if (showPulse) {
                    PulseDiagnosticModal(
                        pulse = pulseState,
                        isConnected = rootConnection == com.remontyash.relay.data.ConnectionState.Connected,
                        routingMode = stored.settings.routingMode,
                        onRunBaseline = { viewModel.runPulseBaseline(true) },
                        onRunActive = { viewModel.runPulseActive() },
                        onCancel = { viewModel.cancelPulse() },
                        onReset = { viewModel.resetPulse() },
                        onSwitchNode = { currentTab = "servers" },
                        onEnableSmartRu = { viewModel.setRoutingMode(RoutingMode.ALL_EXCEPT_RU) },
                        onDismiss = { showPulse = false },
                    )
                }

                val updateState by AppUpdater.state.collectAsStateWithLifecycle()
                UpdateDialog(updateState)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        RelayVpnService.setUiForeground(true)
        AppUpdater.checkOnLaunch(applicationContext)
    }

    override fun onStop() {
        RelayVpnService.setUiForeground(false)
        super.onStop()
    }
}

@Composable
private fun BannerToast(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.modal)
            .border(1.dp, colors.accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            fontFamily = GolosFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            color = colors.text1,
        )
    }
}
