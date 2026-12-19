package com.remontyash.relay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remontyash.relay.BuildConfig
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.core.ErrorKind
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.GeoDatabaseStatus
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.data.LogEntry
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.data.TunStackMode
import com.remontyash.relay.ui.components.AstatWidthClass
import com.remontyash.relay.ui.components.FrostedCard
import com.remontyash.relay.ui.components.FrostedChip
import com.remontyash.relay.ui.components.FrostedNested
import com.remontyash.relay.ui.components.FrostedPillSwitch
import com.remontyash.relay.ui.components.FrostedToggle
import com.remontyash.relay.ui.components.LocalAstatWidthClass
import com.remontyash.relay.ui.components.SectionLabel
import com.remontyash.relay.ui.components.StatusStateCard
import com.remontyash.relay.ui.components.bounceClickable
import com.remontyash.relay.ui.haptics.HapticKind
import com.remontyash.relay.ui.haptics.LocalAstatHaptics
import com.remontyash.relay.ui.theme.AstatMotion
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily
import com.remontyash.relay.ui.theme.glassPaletteFor
import com.remontyash.relay.ui.theme.tuneBackdropPalette
import com.remontyash.relay.update.AppUpdater
import com.remontyash.relay.update.UpdateState
import com.remontyash.relay.vpn.RelayVpnService
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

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
    onSetBackdropIntensity: (Int) -> Unit,
    onSetBackdropHueShift: (Int) -> Unit,
    onSetBackdropSaturation: (Int) -> Unit,
    onSetBackdropSpeed: (Int) -> Unit,
    onResetBackdropTuning: () -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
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
    val widthClass = LocalAstatWidthClass.current
    val haptics = LocalAstatHaptics.current
    val context = LocalContext.current
    val view = LocalView.current
    val s = stored.settings
    var section by remember { mutableIntStateOf(0) } // 0=UI, 1=Network, 2=Core/Geo
    var showLogsModal by remember { mutableStateOf(false) }
    val logs by logsFlow.collectAsStateWithLifecycle()
    val updateState by AppUpdater.state.collectAsStateWithLifecycle()
    val updateStatusLabel by AppUpdater.lastStatus.collectAsStateWithLifecycle()
    val bottomInset = if (widthClass == AstatWidthClass.COMPACT) 96.dp else 24.dp

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = bottomInset),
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

            AnimatedContent(
                targetState = section,
                transitionSpec = { fadeIn(AstatMotion.effectsFast()) togetherWith fadeOut(androidx.compose.animation.core.tween(110)) },
                label = "settings_section",
            ) { activeSection ->
                when (activeSection) {
                    0 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                Spacer(Modifier.height(14.dp))

                                SectionLabel("Палитра и фигура фона")
                                Spacer(Modifier.height(8.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BackdropPreset.entries.forEach { preset ->
                                        val active = s.backdropPreset == preset
                                        val pal = remember(preset, s.darkMode, s.backdropHueShift, s.backdropSaturation) {
                                            tuneBackdropPalette(
                                                glassPaletteFor(preset, s.darkMode),
                                                s.darkMode,
                                                s.backdropHueShift,
                                                s.backdropSaturation,
                                            )
                                        }
                                        val chipShape = RoundedCornerShape(14.dp)
                                        val chipBg by animateColorAsState(
                                            targetValue = if (active) colors.rowSelected else colors.card2,
                                            animationSpec = AstatMotion.effectsFast(),
                                            label = "pal_bg",
                                        )
                                        val chipBorder by animateColorAsState(
                                            targetValue = if (active) colors.accent.copy(alpha = 0.55f) else colors.glassBorder,
                                            animationSpec = AstatMotion.effectsFast(),
                                            label = "pal_border",
                                        )
                                        Row(
                                            modifier = Modifier
                                                .clip(chipShape)
                                                .background(chipBg)
                                                .border(BorderStroke(0.75.dp, chipBorder), chipShape)
                                                .bounceClickable(scaleTarget = 0.96f, hapticKind = HapticKind.TICK) {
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
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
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

                                Spacer(Modifier.height(14.dp))

                                val isCustomTuning = s.backdropIntensity != 90 ||
                                    s.backdropSaturation != 105 ||
                                    s.backdropHueShift != 0 ||
                                    s.backdropSpeed != 100

                                FrostedNested(radius = 16.dp, contentPadding = PaddingValues(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        SectionLabel("Атмосфера и оттенки")
                                        if (isCustomTuning) {
                                            Text(
                                                text = "Сбросить",
                                                fontFamily = GolosFamily,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.accent,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .bounceClickable(hapticKind = HapticKind.TICK, onClick = onResetBackdropTuning)
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))

                                    TuningSliderRow(
                                        label = "Выразительность фона",
                                        valueText = "${s.backdropIntensity}%",
                                        value = s.backdropIntensity.toFloat(),
                                        valueRange = 35f..100f,
                                        onValueChange = { next ->
                                            val rounded = next.roundToInt()
                                            if (rounded != s.backdropIntensity) {
                                                if (rounded % 5 == 0) haptics.sliderStep(view)
                                                onSetBackdropIntensity(rounded)
                                            }
                                        },
                                    )
                                    TuningSliderRow(
                                        label = "Насыщенность",
                                        valueText = "${s.backdropSaturation}%",
                                        value = s.backdropSaturation.toFloat(),
                                        valueRange = 40f..150f,
                                        onValueChange = { next ->
                                            val rounded = next.roundToInt()
                                            if (rounded != s.backdropSaturation) {
                                                if (rounded % 5 == 0) haptics.sliderStep(view)
                                                onSetBackdropSaturation(rounded)
                                            }
                                        },
                                    )
                                    TuningSliderRow(
                                        label = "Сдвиг оттенка",
                                        valueText = if (s.backdropHueShift > 0) "+${s.backdropHueShift}°" else "${s.backdropHueShift}°",
                                        value = s.backdropHueShift.toFloat(),
                                        valueRange = -180f..180f,
                                        onValueChange = { next ->
                                            val rounded = next.roundToInt()
                                            if (rounded != s.backdropHueShift) {
                                                if (rounded % 15 == 0) haptics.sliderStep(view)
                                                onSetBackdropHueShift(rounded)
                                            }
                                        },
                                    )
                                    TuningSliderRow(
                                        label = "Скорость анимации фона",
                                        valueText = if (s.backdropSpeed == 0) "Пауза" else "${s.backdropSpeed}%",
                                        value = s.backdropSpeed.toFloat(),
                                        valueRange = 0f..250f,
                                        onValueChange = { next ->
                                            val rounded = ((next / 5f).roundToInt() * 5).coerceIn(0, 250)
                                            if (rounded != s.backdropSpeed) {
                                                if (rounded % 25 == 0) haptics.sliderStep(view)
                                                onSetBackdropSpeed(rounded)
                                            }
                                        },
                                    )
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
                                Spacer(Modifier.height(12.dp))

                                SettingToggleRow(
                                    title = "Тактильный отклик",
                                    subtitle = "Мягкая вибрация при нажатиях, переключениях и подключении",
                                    checked = s.hapticsEnabled,
                                    onCheckedChange = onSetHapticsEnabled,
                                )
                            }
                        }
                    }

                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                                SectionLabel("Режим маршрутизации")
                                Spacer(Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RoutingMode.entries.forEach { mode ->
                                        val selected = s.routingMode == mode
                                        val modeIcon = when (mode) {
                                            RoutingMode.ALL_EXCEPT_RU -> Icons.Default.AltRoute
                                            RoutingMode.GLOBAL -> Icons.Default.Public
                                            RoutingMode.ONLY_RU -> Icons.Default.Shield
                                        }
                                        val borderColor by animateColorAsState(
                                            targetValue = if (selected) colors.accent.copy(alpha = 0.72f) else colors.glassBorder,
                                            animationSpec = AstatMotion.effectsFast(),
                                            label = "route_border_${mode.name}",
                                        )
                                        val bgColor by animateColorAsState(
                                            targetValue = if (selected) colors.accent.copy(alpha = 0.12f) else colors.control.copy(alpha = 0.65f),
                                            animationSpec = AstatMotion.effectsFast(),
                                            label = "route_bg_${mode.name}",
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(bgColor)
                                                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                                                .bounceClickable {
                                                    if (!selected) {
                                                        haptics.tap(view)
                                                        onSetRoutingMode(mode)
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (selected) colors.accent.copy(alpha = 0.2f) else colors.item,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = modeIcon,
                                                    contentDescription = null,
                                                    tint = if (selected) colors.accent else colors.text2,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = mode.label,
                                                    fontFamily = GolosFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.5.sp,
                                                    color = colors.text1,
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = mode.subtitle,
                                                    fontFamily = GolosFamily,
                                                    fontSize = 11.5.sp,
                                                    lineHeight = 15.sp,
                                                    color = colors.text2,
                                                )
                                            }
                                            Icon(
                                                imageVector = if (selected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (selected) colors.accent else colors.textMuted,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                                SectionLabel("Туннель и стек")
                                Spacer(Modifier.height(10.dp))

                                SettingRow("Стек TUN") {
                                    FrostedPillSwitch(
                                        options = TunStackMode.entries.map { it to it.label },
                                        selected = s.tunStack,
                                        onSelect = onSetTunStack,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                SettingToggleRow(
                                    title = "Обход локальных сетей (LAN)",
                                    subtitle = "Роутер, принтеры и устройства в домашней сети напрямую",
                                    checked = s.bypassLan,
                                    onCheckedChange = onSetBypassLan,
                                )
                                Spacer(Modifier.height(8.dp))
                                SettingToggleRow(
                                    title = "Поддержка IPv6 в TUN",
                                    subtitle = "Перенаправление IPv6-трафика через туннель",
                                    checked = s.ipv6Enabled,
                                    onCheckedChange = onSetIpv6,
                                )
                            }

                            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                                SectionLabel("Автоматизация и приложения")
                                Spacer(Modifier.height(10.dp))

                                SettingToggleRow(
                                    title = "Автоподключение при запуске",
                                    subtitle = "Подключаться к последнему серверу при открытии приложения",
                                    checked = s.autoConnectOnLaunch,
                                    onCheckedChange = onSetAutoConnect,
                                )
                                Spacer(Modifier.height(8.dp))
                                SettingToggleRow(
                                    title = "Автопинг и Failover",
                                    subtitle = "Переключение сервера при 3 сбоях подряд",
                                    checked = s.autoPingFailover,
                                    onCheckedChange = onSetAutoFailover,
                                )
                                Spacer(Modifier.height(8.dp))
                                FrostedNested(
                                    radius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                                    onClick = {
                                        haptics.tap(view)
                                        onOpenSplitTunneling()
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.item),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Apps,
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Split-Tunneling",
                                                fontFamily = GolosFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 13.sp,
                                                color = colors.text1,
                                            )
                                            Text(
                                                text = s.splitTunnelMode.label,
                                                fontFamily = GolosFamily,
                                                fontSize = 11.5.sp,
                                                color = colors.text2,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = colors.text2,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val isCheckingUpdate = updateState is UpdateState.Checking ||
                            updateState is UpdateState.Downloading ||
                            updateState is UpdateState.Installing
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                                SectionLabel("Ядро Citrus и Geo-базы")
                                Spacer(Modifier.height(10.dp))

                                FrostedNested(radius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                                    InfoLine("Сборка ядра", coreVersion.ifBlank { "Citrus" })
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine(
                                        "GeoIP.dat",
                                        if (geoStatus.geoIpExists) Formatters.formatBytes(geoStatus.geoIpSizeBytes) else "Отсутствует",
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine(
                                        "GeoSite.dat",
                                        if (geoStatus.geoSiteExists) Formatters.formatBytes(geoStatus.geoSiteSizeBytes) else "Отсутствует",
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine("Статус Geo-баз", geoStatus.lastUpdatedLabel)
                                }

                                Spacer(Modifier.height(12.dp))

                                Button(
                                    onClick = {
                                        haptics.tap(view)
                                        onUpdateGeo()
                                    },
                                    enabled = !updatingGeo,
                                    shape = RoundedCornerShape(14.dp),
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
                                    onClick = {
                                        haptics.tap(view)
                                        showLogsModal = true
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.control, contentColor = colors.text1),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Открыть логи ядра (${logs.size})",
                                        fontFamily = GolosFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }

                            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                                SectionLabel("О приложении и обновления")
                                Spacer(Modifier.height(10.dp))

                                FrostedNested(radius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                                    InfoLine("Версия ${AppBrand.NAME}", "v${BuildConfig.VERSION_NAME}")
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine("Источник", "GitHub Releases")
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine("Репозиторий", AppBrand.GITHUB_REPO)
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine("Статус", updateStatusLabel)
                                }

                                Spacer(Modifier.height(12.dp))

                                Button(
                                    onClick = {
                                        haptics.tap(view)
                                        AppUpdater.checkManually(context)
                                    },
                                    enabled = !isCheckingUpdate,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.control, contentColor = colors.text1),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (isCheckingUpdate) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.text1)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Проверка обновлений...", fontFamily = GolosFamily, fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Проверить обновления", fontFamily = GolosFamily, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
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
private fun TuningSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val colors = LocalRelayColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontFamily = GolosFamily,
                fontSize = 12.5.sp,
                color = colors.text1,
            )
            Text(
                text = valueText,
                fontFamily = MonoFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.accent,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.item,
            ),
            modifier = Modifier.fillMaxWidth(),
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
        radius = 14.dp,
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
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            fontFamily = GolosFamily,
            fontSize = 12.5.sp,
            color = colors.text2,
            modifier = Modifier.weight(0.44f),
        )
        Text(
            text = value,
            fontFamily = MonoFamily,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = colors.text1,
            textAlign = TextAlign.End,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(0.56f),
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
    val haptics = LocalAstatHaptics.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            FrostedCard(
                modifier = Modifier
                    .widthIn(max = 620.dp)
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
                    IconButton(onClick = {
                        haptics.tap()
                        onClear()
                    }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Очистить", tint = colors.text2)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = colors.text2)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (logs.isEmpty()) {
                    StatusStateCard(
                        title = "Журнал событий пуст",
                        message = "События ядра появятся здесь после подключения или обновления подписки.",
                        kind = ErrorKind.EMPTY,
                        icon = Icons.Default.Terminal,
                    )
                } else {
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
                                    .clip(RoundedCornerShape(12.dp))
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
}
