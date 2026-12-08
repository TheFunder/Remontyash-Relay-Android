package com.remontyash.relay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.ServerNode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.ui.components.FrostedCard
import com.remontyash.relay.ui.components.FrostedChip
import com.remontyash.relay.ui.components.FrostedNested
import com.remontyash.relay.ui.components.FrostedToggle
import com.remontyash.relay.ui.components.LumenPingMeter
import com.remontyash.relay.ui.components.SectionLabel
import com.remontyash.relay.ui.components.ShimmeringRemTitle
import com.remontyash.relay.ui.components.bounceClickable
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.vpn.RelayRuntimeState
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    stored: StoredRelayState,
    runtime: RelayRuntimeState,
    testingDelays: Boolean,
    onConnectToggle: () -> Unit,
    onRestartCore: () -> Unit,
    onToggleSmartRu: (Boolean) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onTestDelays: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenTraffic: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMinigames: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val settings = stored.settings
    val activeNode: ServerNode? = stored.nodes.firstOrNull {
        runtime.connectionState == ConnectionState.Connected && it.name == runtime.activeProxyName
    } ?: stored.nodes.firstOrNull { it.id == settings.selectedServerId }
        ?: stored.nodes.firstOrNull()

    var nowEpoch by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    LaunchedEffect(runtime.connectionState) {
        while (runtime.connectionState == ConnectionState.Connected) {
            nowEpoch = System.currentTimeMillis() / 1000L
            delay(1000L)
        }
    }

    val elapsed = if (runtime.connectionState == ConnectionState.Connected && runtime.connectedSinceEpochSec != null) {
        (nowEpoch - runtime.connectedSinceEpochSec).coerceAtLeast(0L)
    } else 0L

    val targetDotColor = when (runtime.connectionState) {
        ConnectionState.Connected -> colors.accentDot
        ConnectionState.Connecting, ConnectionState.Disconnecting -> colors.warn
        is ConnectionState.Error -> colors.danger
        ConnectionState.Disconnected -> colors.textMuted
    }
    val dotColor by animateColorAsState(targetDotColor, tween(280), label = "dot_color")

    val statusText = when (val cs = runtime.connectionState) {
        ConnectionState.Disconnected -> "Отключено"
        ConnectionState.Connecting -> "Подключение к узлу..."
        ConnectionState.Connected -> "Подключено (VPN TUN)"
        ConnectionState.Disconnecting -> "Отключение..."
        is ConnectionState.Error -> cs.message
    }

    val activeDelay = runtime.activeDelayMs ?: activeNode?.delayMs
    val smoothDown by animateFloatAsState(
        targetValue = runtime.downloadBps.toFloat(),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 300f),
        label = "home_down",
    )
    val smoothUp by animateFloatAsState(
        targetValue = runtime.uploadBps.toFloat(),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 300f),
        label = "home_up",
    )

    val isActive = runtime.connectionState == ConnectionState.Connected ||
        runtime.connectionState == ConnectionState.Connecting
    val isTransitioning = runtime.connectionState == ConnectionState.Connecting ||
        runtime.connectionState == ConnectionState.Disconnecting
    val smartOn = settings.routingMode == RoutingMode.ALL_EXCEPT_RU

    val pulseTransition = rememberInfiniteTransition(label = "conn_pulse")
    val pulsePhase by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 104.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            ShimmeringRemTitle(
                showMascot = settings.showMascot,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.card2)
                    .border(1.dp, colors.glassBorder, CircleShape)
                    .bounceClickable(scaleTarget = 0.90f, haptic = true, onClick = onOpenMinigames),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "✦",
                    fontSize = 15.sp,
                    color = colors.text2,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Main Hero Connection Card
        FrostedCard(radius = 24.dp, contentPadding = PaddingValues(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .graphicsLayer {
                            if (runtime.connectionState == ConnectionState.Connected || isTransitioning) {
                                scaleX = 0.85f + 0.28f * pulsePhase
                                scaleY = 0.85f + 0.28f * pulsePhase
                            }
                        }
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = statusText,
                    fontFamily = GolosFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    color = if (runtime.connectionState is ConnectionState.Error) colors.danger else colors.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = Formatters.formatDuration(elapsed),
                    fontFamily = MonoFamily,
                    fontSize = 13.sp,
                    color = colors.textMuted,
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = Formatters.countryFlagEmoji(activeNode?.countryCode),
                    fontSize = 32.sp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeNode?.let { Formatters.cleanNodeName(it.name, it.countryCode) }
                            ?: "Сервер не выбран",
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = colors.text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (activeNode != null) {
                        Spacer(Modifier.height(4.dp))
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
                            )
                        }
                    }
                }
                if (activeNode != null) {
                    val fav = activeNode.id in settings.favoriteServerIds
                    IconButton(onClick = { onToggleFavorite(activeNode.id) }) {
                        Icon(
                            imageVector = if (fav) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Избранное",
                            tint = if (fav) colors.accent else colors.textMuted,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            FrostedNested(
                radius = 14.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                onClick = onOpenServers,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = colors.text2,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Выбрать сервер или подписку...",
                        fontFamily = GolosFamily,
                        fontSize = 13.5.sp,
                        color = colors.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Animated Primary Connect / Disconnect Button + Restart
            val btnBgTarget = when (runtime.connectionState) {
                ConnectionState.Connected -> colors.mutedBtnBg
                ConnectionState.Connecting -> Color(0xFF1F6E57)
                ConnectionState.Disconnecting -> colors.control
                else -> colors.accent
            }
            val btnFgTarget = when (runtime.connectionState) {
                ConnectionState.Connected, ConnectionState.Connecting -> colors.mutedBtnFg
                ConnectionState.Disconnecting -> colors.text2
                else -> colors.onAccent
            }
            val btnBg by animateColorAsState(btnBgTarget, spring(stiffness = 380f), label = "conn_bg")
            val btnFg by animateColorAsState(btnFgTarget, spring(stiffness = 380f), label = "conn_fg")
            val glowBorderColor = when (runtime.connectionState) {
                ConnectionState.Connected -> colors.accentDot.copy(alpha = 0.45f * pulsePhase)
                ConnectionState.Connecting -> colors.warn.copy(alpha = 0.60f * pulsePhase)
                else -> colors.glassHighlight.copy(alpha = 0.55f)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val btnAction = {
                    if (!isActive && stored.nodes.isEmpty()) onOpenServers()
                    else onConnectToggle()
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .shadow(
                            elevation = if (runtime.connectionState == ConnectionState.Connected) 14.dp else 10.dp,
                            shape = RoundedCornerShape(999.dp),
                            ambientColor = btnBg,
                            spotColor = btnBg,
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(btnBg.copy(alpha = 0.94f), btnBg)
                            )
                        )
                        .border(1.2.dp, glowBorderColor, RoundedCornerShape(999.dp))
                        .bounceClickable(
                            enabled = runtime.connectionState != ConnectionState.Disconnecting,
                            scaleTarget = 0.96f,
                            haptic = true,
                            onClick = btnAction,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = Triple(runtime.connectionState, stored.nodes.isEmpty(), isActive),
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = spring(stiffness = 450f))) togetherWith
                                fadeOut(tween(120))
                        },
                        label = "connect_btn_content",
                    ) { (state, emptyNodes, active) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            if (state == ConnectionState.Connecting || state == ConnectionState.Disconnecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = btnFg,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = btnFg,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    state == ConnectionState.Disconnecting -> "Отключение..."
                                    state == ConnectionState.Connecting -> "Отмена"
                                    active -> "Отключить"
                                    emptyNodes -> "Добавить сервер"
                                    else -> "Подключить"
                                },
                                fontFamily = GolosFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = btnFg,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.control)
                        .border(1.dp, colors.glassBorder, CircleShape)
                        .bounceClickable(
                            enabled = stored.nodes.isNotEmpty() && !isTransitioning,
                            scaleTarget = 0.92f,
                            haptic = true,
                            onClick = onRestartCore,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Перезапустить ядро",
                        tint = colors.text1,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            SwitchTileRow(
                title = "Умный обход (Без РФ)",
                subtitle = "Прямой маршрут для банков и сервисов РФ",
                checked = smartOn,
                onCheckedChange = onToggleSmartRu,
                onGear = onOpenSettings,
            )
        }

        Spacer(Modifier.height(14.dp))

        // Telemetry Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FrostedCard(
                modifier = Modifier.weight(1f),
                radius = 20.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                SectionLabel("Скорость канала")
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.ArrowDownward,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = Formatters.formatRate(smoothDown.toDouble()),
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = colors.text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.ArrowUpward,
                        contentDescription = null,
                        tint = colors.text2,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = Formatters.formatRate(smoothUp.toDouble()),
                        fontFamily = MonoFamily,
                        fontSize = 12.5.sp,
                        color = colors.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.control)
                        .border(1.dp, colors.glassBorder, RoundedCornerShape(999.dp))
                        .bounceClickable(scaleTarget = 0.96f, onClick = onOpenTraffic)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Трафик (${runtime.appTrafficRows.size})",
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = colors.text1,
                    )
                }
            }

            FrostedCard(
                modifier = Modifier.weight(1f),
                radius = 20.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                SectionLabel("Задержка узла")
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    val delayColor = when {
                        activeDelay == null -> colors.text2
                        activeDelay < 130 -> colors.accent
                        activeDelay < 260 -> colors.warn
                        else -> colors.danger
                    }
                    Text(
                        text = activeDelay?.toString() ?: "—",
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        color = delayColor,
                        lineHeight = 24.sp,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "ms",
                        fontFamily = MonoFamily,
                        fontSize = 12.sp,
                        color = colors.textMuted,
                    )
                }
                Spacer(Modifier.height(10.dp))
                LumenPingMeter(delayMs = activeDelay)
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.control)
                        .border(1.dp, colors.glassBorder, RoundedCornerShape(999.dp))
                        .bounceClickable(
                            enabled = !testingDelays && stored.nodes.isNotEmpty(),
                            scaleTarget = 0.96f,
                            haptic = true,
                            onClick = onTestDelays,
                        )
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (testingDelays) "Замер..." else "Замерить пинг",
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = colors.text1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchTileRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onGear: () -> Unit,
) {
    val colors = LocalRelayColors.current
    FrostedNested(
        radius = 16.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = GolosFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    color = colors.text1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontFamily = GolosFamily,
                    fontSize = 11.sp,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FrostedToggle(checked = checked, onCheckedChange = onCheckedChange)
            IconButton(
                onClick = onGear,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Настроить",
                    tint = colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
