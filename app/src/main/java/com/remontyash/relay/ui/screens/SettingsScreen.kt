package com.remontyash.relay.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remontyash.relay.BuildConfig
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.GeoDatabaseStatus
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.data.LogEntry
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.data.TunStackMode
import com.remontyash.relay.ui.components.FrostedCard
import com.remontyash.relay.ui.components.FrostedChip
import com.remontyash.relay.ui.components.FrostedNested
import com.remontyash.relay.ui.components.FrostedPillSwitch
import com.remontyash.relay.ui.components.FrostedToggle
import com.remontyash.relay.ui.components.SectionLabel
import com.remontyash.relay.ui.components.bounceClickable
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily
import com.remontyash.relay.ui.theme.glassPaletteFor
import com.remontyash.relay.vpn.RelayVpnService
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    stored: StoredRelayState,
    geoStatus: GeoDatabaseStatus,
    updatingGeo: Boolean,
    coreVersion: String,
    logsFlow: StateFlow<List<LogEntry>>,
    onSetDarkMode: (Boolean) -> Unit,
    onSetBackdropPreset: (BackdropPreset) -> Unit,
    onSetGraphicsQuality: (GraphicsQuality) -> Unit,
    onSetAutoConnect: (Boolean) -> Unit,
    onSetAutoFailover: (Boolean) -> Unit,
    onSetRoutingMode: (RoutingMode) -> Unit,
    onSetTunStack: (TunStackMode) -> Unit,
    onSetIpv6: (Boolean) -> Unit,
    onSetBypassLan: (Boolean) -> Unit,
    onUpdateGeo: () -> Unit,
    onOpenSplitTunneling: () -> Unit,
    onOpenPulse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val s = stored.settings
    var section by remember { mutableIntStateOf(0) } // 0=UI, 1=Network, 2=Core/Geo
    var showLogsModal by remember { mutableStateOf(false) }
    val logs by logsFlow.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Настройки",
            fontFamily = UnboundedFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            color = colors.text1,
        )

        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            FrostedPillSwitch(
                options = listOf(0 to "Интерфейс", 1 to "Сеть", 2 to "Ядро и Geo"),
                selected = section,
                onSelect = { section = it },
            )
        }

        when (section) {
            0 -> {
                FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                    SectionLabel("Оформление")
                    Spacer(Modifier.height(10.dp))

                    SettingRow(title = "Тема интерфейса") {
                        FrostedPillSwitch(
                            options = listOf(true to "Тёмная", false to "Светлая"),
                            selected = s.darkMode,
                            onSelect = onSetDarkMode,
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    SectionLabel("Палитра и фигура фона")
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BackdropPreset.entries.forEach { preset ->
                            val active = s.backdropPreset == preset
                            val pal = remember(preset, s.darkMode) { glassPaletteFor(preset, s.darkMode) }
                            val chipShape = RoundedCornerShape(10.dp)
                            Row(
                                modifier = Modifier
                                    .clip(chipShape)
                                    .background(if (active) colors.rowSelected else colors.card2)
                                    .border(
                                        BorderStroke(
                                            1.dp,
                                            if (active) colors.accent.copy(alpha = 0.65f) else colors.glassBorder,
                                        ),
                                        chipShape,
                                    )
                                    .bounceClickable(scaleTarget = 0.96f, haptic = true) {
                                        onSetBackdropPreset(preset)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(listOf(pal.swatchStart, pal.swatchEnd)),
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                                )
                                Text(
                                    text = preset.label,
                                    fontFamily = GolosFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) colors.text1 else colors.text2,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))

                    SectionLabel("Графика фона")
                    Spacer(Modifier.height(6.dp))
                    Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        FrostedPillSwitch(
                            options = GraphicsQuality.entries.map { it to it.label },
                            selected = s.graphicsQuality,
                            onSelect = onSetGraphicsQuality,
                        )
                    }
                }
            }

            1 -> {
                FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                    SectionLabel("Маршрутизация и туннель")
                    Spacer(Modifier.height(10.dp))

                    SectionLabel("Режим маршрутизации")
                    Spacer(Modifier.height(6.dp))
                    Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        FrostedPillSwitch(
                            options = RoutingMode.entries.map { it to it.label },
                            selected = s.routingMode,
                            onSelect = onSetRoutingMode,
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    SettingRow("Стек Android TUN") {
                        FrostedPillSwitch(
                            options = TunStackMode.entries.map { it to it.label },
                            selected = s.tunStack,
                            onSelect = onSetTunStack,
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    SettingToggleRow(
                        title = "Автоподключение при запуске",
                        checked = s.autoConnectOnLaunch,
                        onCheckedChange = onSetAutoConnect,
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingToggleRow(
                        title = "Автопинг и Failover",
                        subtitle = "Переключение узла при 3 сбоях подряд",
                        checked = s.autoPingFailover,
                        onCheckedChange = onSetAutoFailover,
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingToggleRow(
                        title = "Обход локальных сетей (LAN)",
                        checked = s.bypassLan,
                        onCheckedChange = onSetBypassLan,
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingToggleRow(
                        title = "Поддержка IPv6 в TUN",
                        checked = s.ipv6Enabled,
                        onCheckedChange = onSetIpv6,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onOpenSplitTunneling,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.control, contentColor = colors.text1),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Split-Tunneling (${s.splitTunnelMode.label})",
                            fontFamily = GolosFamily,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            2 -> {
                FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                    SectionLabel("Ядро Citrus и Geo-базы")
                    Spacer(Modifier.height(10.dp))

                    FrostedNested(radius = 10.dp, contentPadding = PaddingValues(12.dp)) {
                        InfoLine("Версия ${AppBrand.NAME}", "v${BuildConfig.VERSION_NAME}")
                        Spacer(Modifier.height(6.dp))
                        InfoLine("Сборка ядра", coreVersion.ifBlank { "Citrus" })
                        Spacer(Modifier.height(6.dp))
                        InfoLine(
                            "GeoIP.dat",
                            if (geoStatus.geoIpExists) Formatters.formatBytes(geoStatus.geoIpSizeBytes) else "Отсутствует",
                        )
                        Spacer(Modifier.height(6.dp))
                        InfoLine(
                            "GeoSite.dat",
                            if (geoStatus.geoSiteExists) Formatters.formatBytes(geoStatus.geoSiteSizeBytes) else "Отсутствует",
                        )
                        Spacer(Modifier.height(6.dp))
                        InfoLine("Статус Geo-баз", geoStatus.lastUpdatedLabel)
                    }

                    Spacer(Modifier.height(12.dp))

                    Button(
                        onClick = onUpdateGeo,
                        enabled = !updatingGeo,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (updatingGeo) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onAccent)
                            Spacer(Modifier.width(8.dp))
                            Text("Загрузка GeoIP & GeoSite...", fontFamily = GolosFamily, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Обновить Geo-базы (РФ/RU)", fontFamily = GolosFamily, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    Button(
                        onClick = onOpenPulse,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Диагностика канала ASTAT Pulse", fontFamily = GolosFamily, fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.height(8.dp))

                    Button(
                        onClick = { showLogsModal = true },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.control, contentColor = colors.text1),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Открыть логи ядра (${logs.size})",
                            fontFamily = GolosFamily,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }
    }

    if (showLogsModal) {
        LogsModal(
            logs = logs,
            onClear = { RelayVpnService.clearLogs() },
            onDismiss = { showLogsModal = false },
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    trailing: @Composable () -> Unit,
) {
    val colors = LocalRelayColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            fontFamily = GolosFamily,
            fontSize = 13.sp,
            color = colors.text1,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalRelayColors.current
    FrostedNested(
        radius = 8.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = GolosFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = colors.text1,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontFamily = GolosFamily,
                        fontSize = 11.sp,
                        color = colors.textMuted,
                    )
                }
            }
            FrostedToggle(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val colors = LocalRelayColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontFamily = GolosFamily, fontSize = 12.5.sp, color = colors.text2)
        Text(
            text = value,
            fontFamily = MonoFamily,
            fontSize = 11.5.sp,
            color = colors.text1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun LogsModal(
    logs: List<LogEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalRelayColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            FrostedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp),
                radius = 24.dp,
                isModal = true,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Логи ядра Citrus",
                        fontFamily = UnboundedFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = colors.text1,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClear) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Очистить", tint = colors.text2)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = colors.text2)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(logs.asReversed()) { entry ->
                        val lvlColor = when (entry.level) {
                            "ERROR" -> colors.danger
                            "WARN", "WARNING" -> colors.warn
                            else -> colors.accent
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.item)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = entry.timestamp,
                                fontFamily = MonoFamily,
                                fontSize = 10.sp,
                                color = colors.textMuted,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                            FrostedChip(text = entry.level, accented = entry.level == "INFO")
                            Text(
                                text = entry.message,
                                fontFamily = MonoFamily,
                                fontSize = 10.5.sp,
                                color = if (entry.level == "ERROR") lvlColor else colors.text1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
