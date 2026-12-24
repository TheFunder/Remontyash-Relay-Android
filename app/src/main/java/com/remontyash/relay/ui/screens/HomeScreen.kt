package com.remontyash.relay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.remontyash.relay.core.ErrorHumanizer
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.ServerNode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.ui.components.AstatHeaderTitle
import com.remontyash.relay.ui.components.AstatWidthClass
import com.remontyash.relay.ui.components.AstatWordmark
import com.remontyash.relay.ui.components.FrostedCard
import com.remontyash.relay.ui.components.FrostedChip
import com.remontyash.relay.ui.components.FrostedNested
import com.remontyash.relay.ui.components.FrostedToggle
import com.remontyash.relay.ui.components.LiquidCrystalSwitch
import com.remontyash.relay.ui.components.LocalAstatWidthClass
import com.remontyash.relay.ui.components.LocalEffectiveGraphicsQuality
import com.remontyash.relay.ui.components.LumenPingMeter
import com.remontyash.relay.ui.components.OpticalConnectOrb
import com.remontyash.relay.ui.components.RollingMetricText
import com.remontyash.relay.ui.components.SectionLabel
import com.remontyash.relay.ui.components.SmoothSparkline
import com.remontyash.relay.ui.components.StatusStateCard
import com.remontyash.relay.ui.components.WavyProgressIndicator
import com.remontyash.relay.ui.components.bounceClickable
import com.remontyash.relay.ui.components.clearGlassTextShadow
import com.remontyash.relay.ui.haptics.HapticKind
import com.remontyash.relay.ui.haptics.LocalAstatHaptics
import com.remontyash.relay.ui.theme.AstatMotion
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalOpticalUiEnabled
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.vpn.RelayRuntimeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

private val BloomEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun HomeScreen(
    stored: StoredRelayState,
    runtimeFlow: StateFlow<RelayRuntimeState>,
    testingDelays: Boolean,
    settingsChangedWhileConnected: Boolean = false,
    nodeIdToProxyName: Map<String, String> = emptyMap(),
    onConnectToggle: () -> Unit,
    onRestartCore: () -> Unit,
    onReconnect: () -> Unit = onRestartCore,
    onToggleSmartRu: (Boolean) -> Unit,
    onSetRoutingMode: (RoutingMode) -> Unit = { onToggleSmartRu(it == RoutingMode.ALL_EXCEPT_RU) },
    onToggleFavorite: (String) -> Unit,
    onTestDelays: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenTraffic: () -> Unit,
    onOpenSplitTunneling: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMinigames: () -> Unit,
    onOpenPulse: () -> Unit,
    onPowerButtonPositioned: (Offset) -> Unit = {},
    lastPulseScore: Double? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val widthClass = LocalAstatWidthClass.current
    val opticalUi = LocalOpticalUiEnabled.current
    val haptics = LocalAstatHaptics.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings = stored.settings
    val bottomInset = if (widthClass == AstatWidthClass.COMPACT) 96.dp else 24.dp
    val textShadow = if (opticalUi) clearGlassTextShadow(colors.dark) else null

    val initialHeader = remember(runtimeFlow) {
        val v = runtimeFlow.value
        HomeHeaderSlice(v.connectionState, v.activeNodeId, v.activeProxyName, v.connectedSinceEpochSec)
    }
    val headerSlice by remember(runtimeFlow) {
        runtimeFlow.map {
            HomeHeaderSlice(it.connectionState, it.activeNodeId, it.activeProxyName, it.connectedSinceEpochSec)
        }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialHeader)

    val connState = headerSlice.connectionState
    val activeNodeId = headerSlice.activeNodeId
    val activeProxyName = headerSlice.activeProxyName
    val connectedSinceEpochSec = headerSlice.connectedSinceEpochSec

    val resolvedLiveNodeId = remember(connState, activeNodeId, activeProxyName, nodeIdToProxyName) {
        if (connState != ConnectionState.Connected) null
        else activeNodeId ?: nodeIdToProxyName.entries.firstOrNull { it.value == activeProxyName }?.key
    }

    val activeNode: ServerNode? = stored.nodes.firstOrNull {
        resolvedLiveNodeId != null && it.id == resolvedLiveNodeId
    } ?: stored.nodes.firstOrNull { it.id == settings.selectedServerId }
        ?: stored.nodes.firstOrNull()

    val isConnected = connState == ConnectionState.Connected
    val isActive = isConnected || connState == ConnectionState.Connecting
    val isTransitioning = connState == ConnectionState.Connecting || connState == ConnectionState.Disconnecting

    val targetDotColor = when (connState) {
        ConnectionState.Connected -> colors.pingOk
        ConnectionState.Connecting, ConnectionState.Disconnecting -> colors.warn
        is ConnectionState.Error -> colors.danger
        ConnectionState.Disconnected -> colors.textMuted
    }
    val dotColor by animateColorAsState(targetDotColor, AstatMotion.effectsDefault(), label = "dot_color")

    val statusText = if (opticalUi) {
        when (connState) {
            ConnectionState.Disconnected -> "Не подключён"
            ConnectionState.Connecting -> "Подключение…"
            ConnectionState.Connected -> "Подключён"
            ConnectionState.Disconnecting -> "Отключение…"
            is ConnectionState.Error -> "Ошибка подключения"
        }
    } else {
        when (connState) {
            ConnectionState.Disconnected -> "Отключено"
            ConnectionState.Connecting -> "Подключение..."
            ConnectionState.Connected -> "Подключено · Туннель"
            ConnectionState.Disconnecting -> "Отключение..."
            is ConnectionState.Error -> "Ошибка подключения"
        }
    }

    val smartOn = settings.routingMode == RoutingMode.ALL_EXCEPT_RU

    // Velvet luminous halo bloom on Connected transition + whisper-soft aura breath while active.
    val bloomProgress = remember { Animatable(1f) }
    val prevConnRef = remember { arrayOf<ConnectionState>(connState) }
    LaunchedEffect(connState) {
        val prev = prevConnRef[0]
        prevConnRef[0] = connState
        if (connState == ConnectionState.Connected && prev != ConnectionState.Connected) {
            bloomProgress.snapTo(0f)
            bloomProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1250, easing = BloomEasing),
            )
        }
    }

    val effectiveQuality = LocalEffectiveGraphicsQuality.current
    var breathPhase by remember { mutableFloatStateOf(0f) }
    val animateBreath = isConnected && effectiveQuality != GraphicsQuality.LITE
    LaunchedEffect(lifecycleOwner, animateBreath) {
        if (!animateBreath) {
            breathPhase = 0f
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = withFrameNanos { it }
            while (true) {
                val frameNs = withFrameNanos { it }
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNs = frameNs
                breathPhase = (breathPhase + dt / 4.2f) % 1f
            }
        }
    }

    val heroCard: @Composable (Modifier) -> Unit = { cardModifier ->
        FrostedCard(
            modifier = cardModifier,
            radius = 24.dp,
            connectedGlow = isConnected,
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = AstatMotion.spatialDefault()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                ConnectionStatusDot(
                    dotColor = dotColor,
                    pulsing = isConnected || isTransitioning,
                )
                AnimatedContent(
                    targetState = statusText,
                    transitionSpec = { fadeIn(AstatMotion.effectsFast()) togetherWith fadeOut(tween(110)) },
                    modifier = Modifier.weight(1f),
                    label = "status_text_anim",
                ) { label ->
                    Text(
                        text = if (opticalUi && widthClass != AstatWidthClass.COMPACT) {
                            when (connState) {
                                ConnectionState.Connected -> "ТУННЕЛЬ АКТИВЕН"
                                ConnectionState.Connecting -> "ТУННЕЛЬ"
                                is ConnectionState.Error -> "ОШИБКА"
                                else -> "ГОТОВ К РАБОТЕ"
                            }
                        } else label,
                        fontFamily = if (opticalUi) MonoFamily else GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (opticalUi) 10.sp else 13.sp,
                        letterSpacing = if (opticalUi) 1.3.sp else 0.sp,
                        color = if (connState is ConnectionState.Error) colors.danger else colors.text2,
                        style = TextStyle(shadow = textShadow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SessionTimerText(
                    connected = isConnected,
                    connectedSinceEpochSec = connectedSinceEpochSec,
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = Formatters.countryFlagEmoji(activeNode?.countryCode),
                    fontSize = 28.sp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = activeNode?.let { Formatters.cleanNodeName(it.name, it.countryCode) }
                                ?: "Сервер не выбран",
                            fontFamily = GolosFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = colors.text1,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (activeNode != null) {
                            val fav = activeNode.id in settings.favoriteServerIds
                            val favScale by animateFloatAsState(
                                targetValue = if (fav) 1.14f else 1f,
                                animationSpec = AstatMotion.spatialExpressive(),
                                label = "home_fav_scale",
                            )
                            IconButton(
                                onClick = {
                                    haptics.favorite(!fav, view)
                                    onToggleFavorite(activeNode.id)
                                },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = if (fav) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Избранное",
                                    tint = if (fav) colors.accent else colors.textMuted,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer {
                                            scaleX = favScale
                                            scaleY = favScale
                                        },
                                )
                            }
                        }
                    }
                    if (activeNode != null) {
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FrostedChip(text = Formatters.protocolChip(activeNode))
                            Text(
                                text = "${activeNode.server}:${activeNode.port}",
                                fontFamily = MonoFamily,
                                fontSize = 11.sp,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            val btnBgTarget = when (connState) {
                ConnectionState.Connected -> colors.accentSoft
                ConnectionState.Connecting -> colors.warn.copy(alpha = 0.14f)
                ConnectionState.Disconnecting -> colors.control
                else -> if (stored.nodes.isEmpty()) colors.card2 else colors.accent
            }
            val btnBorderTarget = when (connState) {
                ConnectionState.Connected -> colors.accent.copy(alpha = 0.72f)
                ConnectionState.Connecting -> colors.warn.copy(alpha = 0.72f)
                ConnectionState.Disconnecting -> colors.glassBorder
                else -> if (stored.nodes.isEmpty()) colors.glassBorder else colors.accent.copy(alpha = 0.85f)
            }
            val btnFgTarget = when (connState) {
                ConnectionState.Connected -> colors.accent
                ConnectionState.Connecting -> colors.warn
                ConnectionState.Disconnecting -> colors.text2
                else -> if (stored.nodes.isEmpty()) colors.text1 else colors.onAccent
            }
            val btnBg by animateColorAsState(btnBgTarget, AstatMotion.effectsDefault(), label = "conn_bg")
            val btnBorder by animateColorAsState(btnBorderTarget, AstatMotion.effectsDefault(), label = "conn_border")
            val btnFg by animateColorAsState(btnFgTarget, AstatMotion.effectsDefault(), label = "conn_fg")

            if (opticalUi && widthClass != AstatWidthClass.COMPACT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusText,
                            fontFamily = com.remontyash.relay.ui.theme.UnboundedFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 24.sp,
                            letterSpacing = (-0.6).sp,
                            color = colors.text1,
                            style = TextStyle(shadow = textShadow),
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = activeNode?.let { Formatters.cleanNodeName(it.name, it.countryCode) } ?: "Сервер не выбран",
                            fontFamily = GolosFamily,
                            fontSize = 13.sp,
                            color = colors.text2,
                            style = TextStyle(shadow = textShadow),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    OpticalConnectOrb(
                        sizeDp = 96.dp,
                        showLabel = true,
                        isConnected = isConnected,
                        isConnecting = connState == ConnectionState.Connecting,
                        isDisconnecting = connState == ConnectionState.Disconnecting,
                        emptyNodes = stored.nodes.isEmpty(),
                        onClick = {
                            if (!isActive && stored.nodes.isEmpty()) onOpenServers()
                            else onConnectToggle()
                        },
                        modifier = Modifier.onGloballyPositioned { coords ->
                            onPowerButtonPositioned(coords.boundsInRoot().center)
                        },
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FrostedNested(
                        radius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        onClick = onOpenServers,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = colors.text2, modifier = Modifier.size(15.dp))
                            Text(
                                text = if (stored.nodes.isEmpty()) "Добавить сервер..." else "Серверы (${stored.nodes.size})",
                                fontFamily = GolosFamily,
                                fontSize = 12.5.sp,
                                color = colors.text1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.control)
                            .border(0.75.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                            .bounceClickable(
                                enabled = stored.nodes.isNotEmpty() && !isTransitioning,
                                scaleTarget = 0.94f,
                                hapticKind = HapticKind.TAP,
                                onClick = onRestartCore,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Перезапустить ядро",
                            tint = if (stored.nodes.isNotEmpty()) colors.text1 else colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val btnAction = {
                    if (!isActive && stored.nodes.isEmpty()) onOpenServers()
                    else onConnectToggle()
                }
                if (opticalUi) {
                    // Compact 60dp optical glass orb on phones (preserves density & quick server access!)
                    OpticalConnectOrb(
                        sizeDp = 60.dp,
                        showLabel = false,
                        isConnected = isConnected,
                        isConnecting = connState == ConnectionState.Connecting,
                        isDisconnecting = connState == ConnectionState.Disconnecting,
                        emptyNodes = stored.nodes.isEmpty(),
                        onClick = btnAction,
                        modifier = Modifier.onGloballyPositioned { coords ->
                            onPowerButtonPositioned(coords.boundsInRoot().center)
                        },
                    )
                } else {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .onGloballyPositioned { coords ->
                            onPowerButtonPositioned(coords.boundsInRoot().center)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // Soft velvet radial bloom + gentle breath aura (no sharp concentric stroke rings)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseRad = 29.dp.toPx()
                        val bp = bloomProgress.value
                        if (bp in 0.002f..0.998f) {
                            val haloRad = baseRad * (1.05f + 1.55f * bp.pow(0.70f))
                            val env = ((bp / 0.14f).coerceIn(0f, 1f) * (1f - bp).pow(1.45f)).coerceIn(0f, 1f)
                            val alpha = 0.34f * env
                            if (alpha > 0.004f) {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            colors.accent.copy(alpha = alpha),
                                            colors.accent.copy(alpha = alpha * 0.35f),
                                            Color.Transparent,
                                        ),
                                        center = center,
                                        radius = haloRad,
                                    ),
                                    radius = haloRad,
                                    center = center,
                                )
                            }
                        }
                        if (isConnected) {
                            val wave = (0.5f - 0.5f * sin(breathPhase * 2f * PI + PI / 2)).toFloat()
                            val auraRad = baseRad * (1.18f + 0.16f * wave)
                            val auraAlpha = 0.10f + 0.07f * wave
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        colors.accent.copy(alpha = auraAlpha),
                                        Color.Transparent,
                                    ),
                                    center = center,
                                    radius = auraRad,
                                ),
                                radius = auraRad,
                                center = center,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(btnBg)
                            .border(1.25.dp, btnBorder, CircleShape)
                            .bounceClickable(
                                enabled = connState != ConnectionState.Disconnecting,
                                scaleTarget = 0.93f,
                                hapticKind = HapticKind.TAP,
                                onClick = btnAction,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = Triple(connState, stored.nodes.isEmpty(), isActive),
                            transitionSpec = {
                                (fadeIn(AstatMotion.effectsFast()) + scaleIn(
                                    initialScale = 0.90f,
                                    animationSpec = AstatMotion.spatialFast(),
                                )) togetherWith fadeOut(tween(110))
                            },
                            label = "power_icon",
                        ) { (state, emptyNodes, _) ->
                            if (state == ConnectionState.Connecting || state == ConnectionState.Disconnecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = btnFg,
                                )
                            } else {
                                Icon(
                                    imageVector = if (emptyNodes && state == ConnectionState.Disconnected) {
                                        Icons.Default.Add
                                    } else {
                                        Icons.Default.PowerSettingsNew
                                    },
                                    contentDescription = if (isActive) "Отключить" else "Подключить",
                                    tint = btnFg,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
                }

                FrostedNested(
                    radius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    onClick = onOpenServers,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = colors.text2,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (stored.nodes.isEmpty()) "Добавить сервер..." else "Серверы (${stored.nodes.size})",
                            fontFamily = GolosFamily,
                            fontSize = 12.5.sp,
                            color = colors.text2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.control)
                        .border(0.75.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                        .bounceClickable(
                            enabled = stored.nodes.isNotEmpty() && !isTransitioning,
                            scaleTarget = 0.94f,
                            hapticKind = HapticKind.TAP,
                            onClick = onRestartCore,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Перезапустить ядро",
                        tint = if (stored.nodes.isNotEmpty()) colors.text1 else colors.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            }

            AnimatedVisibility(
                visible = isTransitioning,
                enter = expandVertically(AstatMotion.spatialFast()) + fadeIn(AstatMotion.effectsFast()),
                exit = shrinkVertically(AstatMotion.spatialFast()) + fadeOut(tween(110)),
            ) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    WavyProgressIndicator(
                        color = if (connState == ConnectionState.Connecting) colors.warn else colors.accent,
                        trackColor = colors.item,
                    )
                }
            }

            if (connState is ConnectionState.Error) {
                Spacer(Modifier.height(12.dp))
                val humanized = ErrorHumanizer.humanize(connState.message)
                StatusStateCard(
                    title = humanized.title,
                    message = humanized.message,
                    kind = humanized.kind,
                    detail = humanized.detail,
                    compact = true,
                    primaryActionLabel = if (stored.nodes.isNotEmpty()) "Повторить" else "Добавить сервер",
                    onPrimaryAction = {
                        if (stored.nodes.isNotEmpty()) onRestartCore() else onOpenServers()
                    },
                    secondaryActionLabel = "Проверить сеть",
                    onSecondaryAction = onOpenPulse,
                )
            }
            }
        }
    }

    val switchesCard: @Composable (Modifier) -> Unit = { cardModifier ->
        FrostedCard(
            modifier = cardModifier,
            radius = 24.dp,
            contentPadding = PaddingValues(0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Smart Routing",
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.text1,
                    )
                    FrostedChip(text = if (smartOn) "Без РФ" else if (opticalUi) settings.routingMode.shortLabel else settings.routingMode.label)
                }
                FrostedToggle(checked = smartOn, onCheckedChange = onToggleSmartRu)
                IconButton(
                    onClick = {
                        haptics.tap(view)
                        onOpenSettings()
                    },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Настроить",
                        tint = colors.textMuted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = colors.divider)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClickable(hapticKind = HapticKind.TAP, onClick = onOpenSplitTunneling)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Split-Tunneling",
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.text1,
                    )
                    FrostedChip(text = settings.splitTunnelMode.label)
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (opticalUi) {
                HorizontalDivider(thickness = 0.75.dp, color = colors.divider)
                val homeModes = listOf(
                    RoutingMode.ALL_EXCEPT_RU to RoutingMode.ALL_EXCEPT_RU.shortLabel,
                    RoutingMode.GLOBAL to RoutingMode.GLOBAL.shortLabel,
                    RoutingMode.RU_BLOCKED to RoutingMode.RU_BLOCKED.shortLabel,
                )
                val activeHomeMode = if (settings.routingMode == RoutingMode.ONLY_RU) RoutingMode.RU_BLOCKED else settings.routingMode
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    LiquidCrystalSwitch(
                        options = homeModes,
                        selected = activeHomeMode,
                        onSelect = onSetRoutingMode,
                        modifier = Modifier.fillMaxWidth(),
                        height = 38.dp,
                        fontSizeSp = 11.4f,
                        equalWidth = true,
                    )
                }
            }
        }
    }

    val telemetryCard: @Composable (Modifier) -> Unit = { cardModifier ->
        FrostedCard(
            modifier = cardModifier,
            radius = 24.dp,
            contentPadding = PaddingValues(0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp),
            ) {
                SpeedStripCell(
                    runtimeFlow = runtimeFlow,
                    onOpenTraffic = onOpenTraffic,
                    modifier = Modifier
                        .weight(1.1f)
                        .padding(12.dp),
                )
                VerticalDivider(thickness = 0.75.dp, color = colors.divider)
                DelayStripCell(
                    runtimeFlow = runtimeFlow,
                    fallbackDelayMs = activeNode?.delayMs,
                    testingDelays = testingDelays,
                    hasNodes = stored.nodes.isNotEmpty(),
                    onTestDelays = onTestDelays,
                    modifier = Modifier
                        .weight(0.9f)
                        .padding(12.dp),
                )
            }

            HorizontalDivider(thickness = 0.75.dp, color = colors.divider)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClickable(hapticKind = HapticKind.TAP, onClick = onOpenPulse)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "ASTAT Pulse · До / После",
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = colors.text1,
                    )
                }
                FrostedChip(
                    text = lastPulseScore?.let { String.format(java.util.Locale.US, "%.1f/10", it) } ?: "Запуск",
                    accented = lastPulseScore != null,
                )
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (opticalUi) {
                    AstatWordmark(mainSize = 20.sp, coreSize = 8.5.sp, coreOffsetY = (-6).dp, modifier = Modifier.weight(1f))
                } else {
                    AstatHeaderTitle(modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.card1)
                        .border(0.75.dp, colors.glassBorder, RoundedCornerShape(12.dp))
                        .bounceClickable(scaleTarget = 0.92f, hapticKind = HapticKind.TAP, onClick = onOpenMinigames),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "✦",
                        fontSize = 14.sp,
                        color = colors.text2,
                    )
                }
            }

            AnimatedVisibility(
                visible = settingsChangedWhileConnected && isConnected,
                enter = expandVertically(AstatMotion.spatialDefault()) + fadeIn(AstatMotion.effectsFast()),
                exit = shrinkVertically(AstatMotion.spatialFast()) + fadeOut(tween(110)),
            ) {
                FrostedCard(
                    modifier = Modifier.fillMaxWidth(),
                    radius = 20.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Настройки изменены",
                                fontFamily = GolosFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = colors.warn,
                            )
                            Text(
                                text = "Переподключите туннель, чтобы применить изменения",
                                fontFamily = GolosFamily,
                                fontSize = 11.5.sp,
                                color = colors.text2,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accent)
                                .bounceClickable(scaleTarget = 0.95f, hapticKind = HapticKind.TAP, onClick = onReconnect)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "Переподключить",
                                fontFamily = GolosFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = colors.onAccent,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            if (widthClass == AstatWidthClass.COMPACT) {
                heroCard(Modifier.fillMaxWidth())
                switchesCard(Modifier.fillMaxWidth())
                telemetryCard(Modifier.fillMaxWidth())
            } else if (opticalUi) {
                // Upper row locked to identical height so bottom edges meet on one clean datum line!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    heroCard(Modifier.weight(1.12f).fillMaxHeight())
                    switchesCard(Modifier.weight(0.88f).fillMaxHeight())
                }
                // Lower row: telemetry left, symmetrically centered astat^core in open lower-right bay!
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    telemetryCard(Modifier.weight(1.12f))
                    Box(
                        modifier = Modifier
                            .weight(0.88f)
                            .height(126.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AstatWordmark(mainSize = 46.sp, coreSize = 11.sp, coreOffsetY = (-17).dp)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    heroCard(Modifier.weight(1.08f))
                    Column(
                        modifier = Modifier.weight(0.92f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        switchesCard(Modifier.fillMaxWidth())
                        telemetryCard(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionStatusDot(dotColor: Color, pulsing: Boolean) {
    val scale = if (pulsing) {
        val pulseTransition = rememberInfiniteTransition(label = "conn_pulse")
        pulseTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_scale",
        ).value
    } else {
        1f
    }
    Box(
        modifier = Modifier
            .size(8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(dotColor)
    )
}

@Composable
private fun SessionTimerText(connected: Boolean, connectedSinceEpochSec: Long?) {
    val colors = LocalRelayColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowEpoch by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    LaunchedEffect(lifecycleOwner, connected) {
        if (!connected) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (connected) {
                nowEpoch = System.currentTimeMillis() / 1000L
                delay(1000L)
            }
        }
    }
    val elapsed = if (connected && connectedSinceEpochSec != null) {
        (nowEpoch - connectedSinceEpochSec).coerceAtLeast(0L)
    } else 0L
    if (LocalOpticalUiEnabled.current) {
        RollingMetricText(
            numericValue = elapsed.toFloat(),
            displayText = Formatters.formatDuration(elapsed),
            style = TextStyle(
                fontFamily = MonoFamily,
                fontSize = 12.sp,
                color = if (connected) colors.text1 else colors.textMuted,
                shadow = clearGlassTextShadow(colors.dark),
            ),
        )
    } else {
        Text(
            text = Formatters.formatDuration(elapsed),
            fontFamily = MonoFamily,
            fontSize = 12.sp,
            color = colors.textMuted,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.graphicsLayer(),
        )
    }
}

@Composable
private fun SpeedStripCell(
    runtimeFlow: StateFlow<RelayRuntimeState>,
    onOpenTraffic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val initialStats = remember(runtimeFlow) {
        val v = runtimeFlow.value
        Triple(v.downloadBps, v.uploadBps, v.appTrafficRows.size)
    }
    val statsSlice by remember(runtimeFlow) {
        runtimeFlow.map { Triple(it.downloadBps, it.uploadBps, it.appTrafficRows.size) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialStats)
    val isConnected by remember(runtimeFlow) {
        runtimeFlow.map { it.connectionState == ConnectionState.Connected }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = runtimeFlow.value.connectionState == ConnectionState.Connected)
    val smoothDown by animateFloatAsState(
        targetValue = statsSlice.first.toFloat(),
        animationSpec = tween(250),
        label = "home_down",
    )
    val smoothUp by animateFloatAsState(
        targetValue = statsSlice.second.toFloat(),
        animationSpec = tween(250),
        label = "home_up",
    )
    val history = remember { FloatArray(24) }
    var historyVersion by remember { mutableIntStateOf(0) }
    fun pushSample(sample: Float) {
        System.arraycopy(history, 1, history, 0, history.size - 1)
        history[history.size - 1] = sample
        historyVersion++
    }
    LaunchedEffect(statsSlice.first) {
        pushSample(statsSlice.first.toFloat())
    }
    LaunchedEffect(isConnected) {
        if (!isConnected) return@LaunchedEffect
        while (true) {
            delay(1500L)
            pushSample(runtimeFlow.value.downloadBps.toFloat())
        }
    }
    val sparkPath = remember { Path() }
    val fillPath = remember { Path() }

    val opticalUi = LocalOpticalUiEnabled.current
    Column(
        modifier = modifier.bounceClickable(scaleTarget = 0.98f, hapticKind = HapticKind.TAP, onClick = onOpenTraffic),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Скорость")
            Text(
                text = "Трафик (${statsSlice.third})",
                fontFamily = MonoFamily,
                fontSize = 10.sp,
                color = if (opticalUi) colors.text2 else colors.accent,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.ArrowDownward,
                    contentDescription = null,
                    tint = if (opticalUi) colors.text2 else colors.accent,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                if (opticalUi) {
                    RollingMetricText(
                        numericValue = statsSlice.first.toFloat(),
                        displayText = Formatters.formatRate(statsSlice.first.toDouble()),
                        style = TextStyle(
                            fontFamily = MonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = colors.text1,
                            shadow = clearGlassTextShadow(colors.dark),
                        ),
                    )
                } else {
                    Text(
                        text = Formatters.formatRate(smoothDown.toDouble()),
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = colors.text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.ArrowUpward,
                    contentDescription = null,
                    tint = colors.text2,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                if (opticalUi) {
                    RollingMetricText(
                        numericValue = statsSlice.second.toFloat(),
                        displayText = Formatters.formatRate(statsSlice.second.toDouble()),
                        style = TextStyle(
                            fontFamily = MonoFamily,
                            fontSize = 11.5.sp,
                            color = colors.text2,
                            shadow = clearGlassTextShadow(colors.dark),
                        ),
                    )
                } else {
                    Text(
                        text = Formatters.formatRate(smoothUp.toDouble()),
                        fontFamily = MonoFamily,
                        fontSize = 11.5.sp,
                        color = colors.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
        if (opticalUi) {
            SmoothSparkline(
                samples = history,
                versionTick = historyVersion,
                connected = isConnected,
                downColor = if (colors.dark) Color(0xFF42CFA8) else Color(0xFF0E9F7E),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.input),
            )
        } else {
            Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.input),
        ) {
            @Suppress("UNUSED_VARIABLE")
            val versionTick = historyVersion
            var maxV = 64f * 1024f
            for (i in history.indices) {
                if (history[i] > maxV) maxV = history[i]
            }
            val stepX = size.width / (history.size - 1).coerceAtLeast(1)
            sparkPath.reset()
            fillPath.reset()
            for (idx in history.indices) {
                val v = history[idx]
                val x = idx * stepX
                val norm = kotlin.math.sqrt((v / maxV).coerceIn(0f, 1f))
                val y = size.height - 3f - norm * (size.height - 7f)
                if (idx == 0) {
                    sparkPath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    sparkPath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(size.width, size.height)
            fillPath.close()
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(colors.accent.copy(alpha = 0.28f), Color.Transparent),
                ),
            )
            drawPath(
                path = sparkPath,
                color = colors.accent,
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }
        }
    }
}

@Composable
private fun DelayStripCell(
    runtimeFlow: StateFlow<RelayRuntimeState>,
    fallbackDelayMs: Int?,
    testingDelays: Boolean,
    hasNodes: Boolean,
    onTestDelays: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val initialDelay = remember(runtimeFlow) { runtimeFlow.value.activeDelayMs }
    val runtimeDelay by remember(runtimeFlow) {
        runtimeFlow.map { it.activeDelayMs }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialDelay)
    val activeDelay = runtimeDelay ?: fallbackDelayMs

    Column(
        modifier = modifier.bounceClickable(
            enabled = !testingDelays && hasNodes,
            scaleTarget = 0.98f,
            hapticKind = HapticKind.TAP,
            onClick = onTestDelays,
        ),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Пинг")
            Text(
                text = if (testingDelays) "Замер..." else "Замер",
                fontFamily = MonoFamily,
                fontSize = 10.sp,
                color = if (LocalOpticalUiEnabled.current) colors.text2 else colors.accent,
            )
        }
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                val opticalUi = LocalOpticalUiEnabled.current
                val delayColor = when {
                    opticalUi -> colors.text1
                    activeDelay == null -> colors.text2
                    activeDelay < 130 -> colors.pingOk
                    activeDelay < 260 -> colors.warn
                    else -> colors.danger
                }
                if (opticalUi) {
                    RollingMetricText(
                        numericValue = (activeDelay ?: 0).toFloat(),
                        displayText = activeDelay?.toString() ?: "—",
                        style = TextStyle(
                            fontFamily = MonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = delayColor,
                            lineHeight = 19.sp,
                            shadow = clearGlassTextShadow(colors.dark),
                        ),
                    )
                } else {
                    Text(
                        text = activeDelay?.toString() ?: "—",
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = delayColor,
                        lineHeight = 19.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "ms",
                    fontFamily = MonoFamily,
                    fontSize = 11.sp,
                    color = colors.textMuted,
                )
            }
            Spacer(Modifier.height(6.dp))
            LumenPingMeter(delayMs = activeDelay)
        }
    }
}

private data class HomeHeaderSlice(
    val connectionState: ConnectionState,
    val activeNodeId: String?,
    val activeProxyName: String,
    val connectedSinceEpochSec: Long?,
)
