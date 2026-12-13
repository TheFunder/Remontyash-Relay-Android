package com.remontyash.relay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.ServerNode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.ui.components.AstatHeaderTitle
import com.remontyash.relay.ui.components.FrostedCard
import com.remontyash.relay.ui.components.FrostedChip
import com.remontyash.relay.ui.components.FrostedNested
import com.remontyash.relay.ui.components.FrostedToggle
import com.remontyash.relay.ui.components.LumenPingMeter
import com.remontyash.relay.ui.components.SectionLabel
import com.remontyash.relay.ui.components.bounceClickable
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.vpn.RelayRuntimeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.sin

private val RippleEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
fun HomeScreen(
    stored: StoredRelayState,
    runtimeFlow: StateFlow<RelayRuntimeState>,
    testingDelays: Boolean,
    onConnectToggle: () -> Unit,
    onRestartCore: () -> Unit,
    onToggleSmartRu: (Boolean) -> Unit,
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings = stored.settings
    val headerSlice by remember(runtimeFlow) {
        runtimeFlow.map { Triple(it.connectionState, it.activeProxyName, it.connectedSinceEpochSec) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = Triple(ConnectionState.Disconnected, "", 0L))

    val connState = headerSlice.first
    val activeProxyName = headerSlice.second
    val connectedSinceEpochSec = headerSlice.third

    val activeNode: ServerNode? = stored.nodes.firstOrNull {
        connState == ConnectionState.Connected && it.name == activeProxyName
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
    val dotColor by animateColorAsState(targetDotColor, tween(220), label = "dot_color")

    val statusText = when (connState) {
        ConnectionState.Disconnected -> "Отключено"
        ConnectionState.Connecting -> "Подключение..."
        ConnectionState.Connected -> "Подключено · TUN Mode"
        ConnectionState.Disconnecting -> "Отключение..."
        is ConnectionState.Error -> connState.message
    }

    val smartOn = settings.routingMode == RoutingMode.ALL_EXCEPT_RU

    // Concentric 3-ring ripple on Connected transition + subtle 3.5s breathing ring while active.
    val rippleProgress = remember { Animatable(1f) }
    val prevConnRef = remember { arrayOf<ConnectionState>(connState) }
    LaunchedEffect(connState) {
        val prev = prevConnRef[0]
        prevConnRef[0] = connState
        if (connState == ConnectionState.Connected && prev != ConnectionState.Connected) {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1400, easing = RippleEasing),
            )
        }
    }

    var breathPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lifecycleOwner, isConnected) {
        if (!isConnected) {
            breathPhase = 0f
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = withFrameNanos { it }
            while (true) {
                val frameNs = withFrameNanos { it }
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNs = frameNs
                breathPhase = (breathPhase + dt / 3.5f) % 1f
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Compact Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AstatHeaderTitle(modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.card1)
                    .border(1.dp, colors.glassBorder, RoundedCornerShape(8.dp))
                    .bounceClickable(scaleTarget = 0.92f, haptic = true, onClick = onOpenMinigames),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "✦",
                    fontSize = 14.sp,
                    color = colors.text2,
                )
            }
        }

        // Main Hero Connection Panel (14dp + Ref 2 Fluted Glass + Ref 3 Specular Bottom Cobalt Light)
        FrostedCard(
            modifier = Modifier.graphicsLayer(),
            radius = 14.dp,
            flutedRightAccent = true,
            bottomCobaltLight = true,
            connectedGlow = isConnected,
            contentPadding = PaddingValues(16.dp),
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
                Text(
                    text = statusText,
                    fontFamily = GolosFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (connState is ConnectionState.Error) colors.danger else colors.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                SessionTimerText(
                    connected = isConnected,
                    connectedSinceEpochSec = connectedSinceEpochSec,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Node row + Power button with Ripple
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
                            IconButton(
                                onClick = { onToggleFavorite(activeNode.id) },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = if (fav) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Избранное",
                                    tint = if (fav) colors.accent else colors.textMuted,
                                    modifier = Modifier.size(16.dp),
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

            // Centered Power Action Row with Concentric Ripple Canvas
            val btnBgTarget = when (connState) {
                ConnectionState.Connected -> colors.accentSoft
                ConnectionState.Connecting -> colors.warn.copy(alpha = 0.14f)
                ConnectionState.Disconnecting -> colors.control
                else -> if (stored.nodes.isEmpty()) colors.card2 else colors.accent
            }
            val btnBorderTarget = when (connState) {
                ConnectionState.Connected -> colors.accent
                ConnectionState.Connecting -> colors.warn
                ConnectionState.Disconnecting -> colors.glassBorder
                else -> if (stored.nodes.isEmpty()) colors.glassBorder else colors.accent
            }
            val btnFgTarget = when (connState) {
                ConnectionState.Connected -> colors.accent
                ConnectionState.Connecting -> colors.warn
                ConnectionState.Disconnecting -> colors.text2
                else -> if (stored.nodes.isEmpty()) colors.text1 else colors.onAccent
            }
            val btnBg by animateColorAsState(btnBgTarget, tween(180), label = "conn_bg")
            val btnBorder by animateColorAsState(btnBorderTarget, tween(180), label = "conn_border")
            val btnFg by animateColorAsState(btnFgTarget, tween(180), label = "conn_fg")

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Power button with concentric ripple rings
                val btnAction = {
                    if (!isActive && stored.nodes.isEmpty()) onOpenServers()
                    else onConnectToggle()
                }
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .onGloballyPositioned { coords ->
                            onPowerButtonPositioned(coords.boundsInRoot().center)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseRadius = 29.dp.toPx()
                        val strokePx = 1.5.dp.toPx()
                        val rp = rippleProgress.value
                        if (rp in 0.001f..0.999f) {
                            val delays = floatArrayOf(0f, 0.13f, 0.26f)
                            for (delayPhase in delays) {
                                val localT = ((rp - delayPhase) / (1f - delayPhase)).coerceIn(0f, 1f)
                                if (localT > 0f && localT < 1f) {
                                    val radius = baseRadius + baseRadius * 2.5f * localT
                                    val alpha = 0.58f * (1f - localT)
                                    drawCircle(
                                        color = colors.accent.copy(alpha = alpha),
                                        radius = radius,
                                        style = Stroke(width = strokePx),
                                    )
                                }
                            }
                        }
                        if (isConnected) {
                            val wave = (0.5f - 0.5f * sin(breathPhase * 2f * PI + PI / 2)).toFloat()
                            val bRadius = baseRadius * (1.06f + 0.16f * wave)
                            val bAlpha = 0.06f + 0.08f * wave
                            drawCircle(
                                color = colors.accent.copy(alpha = bAlpha),
                                radius = bRadius,
                                style = Stroke(width = strokePx),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(btnBg)
                            .border(1.5.dp, btnBorder, CircleShape)
                            .bounceClickable(
                                enabled = connState != ConnectionState.Disconnecting,
                                scaleTarget = 0.94f,
                                haptic = true,
                                onClick = btnAction,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = Triple(connState, stored.nodes.isEmpty(), isActive),
                            transitionSpec = {
                                (fadeIn(tween(150)) + scaleIn(initialScale = 0.92f, animationSpec = spring(stiffness = 460f))) togetherWith
                                    fadeOut(tween(110))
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

                // Selector Strip
                FrostedNested(
                    radius = 8.dp,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 10.dp),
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
                            text = if (stored.nodes.isEmpty()) "Добавить узел..." else "Узлы (${stored.nodes.size})",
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

                // Restart core button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.control)
                        .border(1.dp, colors.glassBorder, RoundedCornerShape(8.dp))
                        .bounceClickable(
                            enabled = stored.nodes.isNotEmpty() && !isTransitioning,
                            scaleTarget = 0.94f,
                            haptic = true,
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

        // Compact Switch List with 1px Dividers
        FrostedCard(
            radius = 14.dp,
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
                    FrostedChip(text = if (smartOn) "Без РФ" else settings.routingMode.label)
                }
                FrostedToggle(checked = smartOn, onCheckedChange = onToggleSmartRu)
                IconButton(
                    onClick = onOpenSettings,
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

            HorizontalDivider(thickness = 1.dp, color = colors.glassBorder)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClickable(onClick = onOpenSplitTunneling)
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
        }

        // Dense Bottom Telemetry Strip (Speed + Sparkline + Ping + Pulse)
        FrostedCard(
            radius = 14.dp,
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
                VerticalDivider(thickness = 1.dp, color = colors.glassBorder)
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

            HorizontalDivider(thickness = 1.dp, color = colors.glassBorder)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClickable(onClick = onOpenPulse)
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
}

@Composable
private fun ConnectionStatusDot(dotColor: androidx.compose.ui.graphics.Color, pulsing: Boolean) {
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
    Text(
        text = Formatters.formatDuration(elapsed),
        fontFamily = MonoFamily,
        fontSize = 12.sp,
        color = colors.textMuted,
        style = TextStyle(fontFeatureSettings = "tnum"),
        modifier = Modifier.graphicsLayer(),
    )
}

@Composable
private fun SpeedStripCell(
    runtimeFlow: StateFlow<RelayRuntimeState>,
    onOpenTraffic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val statsSlice by remember(runtimeFlow) {
        runtimeFlow.map { Triple(it.downloadBps, it.uploadBps, it.appTrafficRows.size) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = Triple(0L, 0L, 0))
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
    val history = remember { ArrayDeque<Float>(24).apply { repeat(24) { add(0f) } } }
    LaunchedEffect(statsSlice.first) {
        if (history.size >= 24) history.removeFirst()
        history.addLast(statsSlice.first.toFloat())
    }
    val sparkPath = remember { Path() }
    val fillPath = remember { Path() }

    Column(
        modifier = modifier.bounceClickable(scaleTarget = 0.98f, onClick = onOpenTraffic),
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
                color = colors.accent,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.ArrowDownward,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.ArrowUpward,
                    contentDescription = null,
                    tint = colors.text2,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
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
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.input),
        ) {
            val pts = history.toList()
            val maxV = (pts.maxOrNull() ?: 0f).coerceAtLeast(64f * 1024f)
            val stepX = size.width / (pts.size - 1).coerceAtLeast(1)
            sparkPath.reset()
            fillPath.reset()
            pts.forEachIndexed { idx, v ->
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
    val runtimeDelay by remember(runtimeFlow) {
        runtimeFlow.map { it.activeDelayMs }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val activeDelay = runtimeDelay ?: fallbackDelayMs

    Column(
        modifier = modifier.bounceClickable(
            enabled = !testingDelays && hasNodes,
            scaleTarget = 0.98f,
            haptic = true,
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
                color = colors.accent,
            )
        }
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                val delayColor = when {
                    activeDelay == null -> colors.text2
                    activeDelay < 130 -> colors.pingOk
                    activeDelay < 260 -> colors.warn
                    else -> colors.danger
                }
                Text(
                    text = activeDelay?.toString() ?: "—",
                    fontFamily = MonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = delayColor,
                    lineHeight = 19.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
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
