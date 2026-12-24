package com.remontyash.relay.ui.screens

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remontyash.relay.BuildConfig
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.core.CitrusConfigBuilder
import com.remontyash.relay.core.ErrorKind
import com.remontyash.relay.core.LogSanitizer
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.GeoDatabaseStatus
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.data.LogEntry
import com.remontyash.relay.data.PerfProfile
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
import com.remontyash.relay.ui.components.PredictiveBackDialogContainer
import com.remontyash.relay.ui.components.SectionLabel
import com.remontyash.relay.ui.components.StatusStateCard
import com.remontyash.relay.ui.components.WavyProgressIndicator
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val DNS_PRESET_OPTIONS = listOf(
    "yandex_doh" to "Yandex",
    "cloudflare" to "Cloudflare",
    "quad9" to "Quad9",
    "adguard" to "AdGuard",
    "custom" to "Свой",
)

private val FINGERPRINT_OPTIONS = listOf(
    "" to "Авто",
    "chrome" to "Chrome",
    "firefox" to "Firefox",
    "safari" to "Safari",
    "random" to "Random",
)

private val RULE_TYPE_OPTIONS = listOf(
    "DOMAIN-SUFFIX" to "Суффикс",
    "DOMAIN" to "Домен",
    "IP-CIDR" to "IP-CIDR",
    "PROCESS-NAME" to "Процесс",
)

private val RULE_ACTION_OPTIONS = listOf(
    "DIRECT" to "DIRECT",
    "PROXY" to "PROXY",
    "REJECT" to "REJECT",
)

private fun validateCustomDohUrlUi(raw: String): String? =
    CitrusConfigBuilder.validateCustomDnsUrl(raw, requireHttps = true)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    stored: StoredRelayState,
    geoStatus: GeoDatabaseStatus,
    updatingGeo: Boolean,
    coreVersion: String,
    logsFlow: StateFlow<List<LogEntry>>,
    effectiveGraphicsQuality: GraphicsQuality = GraphicsQuality.BALANCED,
    onSetDarkMode: (Boolean) -> Unit,
    onSetOpticalUiEnabled: (Boolean) -> Unit = {},
    onSetFluteStrength: (Int) -> Unit = {},
    onSetBackdropPreset: (BackdropPreset) -> Unit,
    onSetBackdropIntensity: (Int) -> Unit,
    onSetBackdropHueShift: (Int) -> Unit,
    onSetBackdropSaturation: (Int) -> Unit,
    onSetBackdropSpeed: (Int) -> Unit,
    onResetBackdropTuning: () -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetGraphicsQuality: (GraphicsQuality) -> Unit,
    onSetCompactServerList: (Boolean) -> Unit = {},
    onSetAutoConnect: (Boolean) -> Unit,
    onSetAutoFailover: (Boolean) -> Unit,
    onSetRoutingMode: (RoutingMode) -> Unit,
    onSetTunStack: (TunStackMode) -> Unit,
    onSetPerfProfile: (PerfProfile) -> Unit = {},
    onSetIpv6: (Boolean) -> Unit,
    onSetBypassLan: (Boolean) -> Unit,
    onSetSendDeviceIdentity: (Boolean) -> Unit = {},
    onSetRejectInsecureTls: (Boolean) -> Unit = {},
    onSetAdblockEnabled: (Boolean) -> Unit = {},
    onSetDnsPreset: (String) -> Unit = {},
    onSetCustomDnsUrl: (String) -> Unit = {},
    onSetFakeIpEnabled: (Boolean) -> Unit = {},
    onSetUseMrsRules: (Boolean) -> Unit = {},
    onSetClientFingerprint: (String) -> Unit = {},
    onSetAutoFastestEnabled: (Boolean) -> Unit = {},
    onAddCustomRule: (String) -> Boolean = { false },
    onRemoveCustomRule: (String) -> Unit = {},
    onExportBackup: (Uri, String) -> Unit = { _, _ -> },
    onImportBackup: (Uri, String) -> Unit = { _, _ -> },
    onUpdateGeo: () -> Unit,
    onOpenSplitTunneling: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val widthClass = LocalAstatWidthClass.current
    val haptics = LocalAstatHaptics.current
    val context = LocalContext.current
    val view = LocalView.current
    val s = stored.settings
    var section by rememberSaveable { mutableIntStateOf(0) } // 0=UI, 1=Network, 2=Core/Geo
    var showLogsModal by rememberSaveable { mutableStateOf(false) }
    var pendingBackupExportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBackupImportUri by remember { mutableStateOf<Uri?>(null) }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) pendingBackupExportUri = uri }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) pendingBackupImportUri = uri }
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

                                SettingToggleRow(
                                    title = "Liquid Glass 2.0",
                                    subtitle = "Экспериментальное рифлёное стекло AGSL, кристаллическая оптика и Астат Obsidian (откл. на слабых GPU / Battery Saver)",
                                    checked = s.opticalUiEnabled,
                                    onCheckedChange = onSetOpticalUiEnabled,
                                )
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
                                val shownPresets = remember(s.opticalUiEnabled) {
                                    if (s.opticalUiEnabled) {
                                        listOf(BackdropPreset.ASTAT_OBSIDIAN) +
                                            BackdropPreset.entries.filter { it != BackdropPreset.ASTAT_OBSIDIAN }
                                    } else {
                                        BackdropPreset.entries.filter { it != BackdropPreset.ASTAT_OBSIDIAN }
                                    }
                                }
                                val selectedPreset = if (s.opticalUiEnabled) s.opticalBackdropPreset else s.backdropPreset
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    shownPresets.forEach { preset ->
                                        val active = selectedPreset == preset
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
                                    s.backdropSpeed != 100 ||
                                    s.fluteStrength != 88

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
                                    if (s.opticalUiEnabled) {
                                        TuningSliderRow(
                                            label = "Рифление стекла",
                                            valueText = "${s.fluteStrength}%",
                                            value = s.fluteStrength.toFloat(),
                                            valueRange = 0f..100f,
                                            onValueChange = { next ->
                                                val rounded = next.roundToInt()
                                                if (rounded != s.fluteStrength) {
                                                    if (rounded % 5 == 0) haptics.sliderStep(view)
                                                    onSetFluteStrength(rounded)
                                                }
                                            },
                                        )
                                    }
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    SectionLabel("Графика фона")
                                    if (s.graphicsQuality == GraphicsQuality.AUTO) {
                                        FrostedChip(
                                            text = "Авто · ${effectiveGraphicsQuality.label}",
                                            accented = true,
                                        )
                                    }
                                }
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

                            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                                SectionLabel("Внешний вид списка")
                                Spacer(Modifier.height(10.dp))
                                SettingToggleRow(
                                    title = "Компактный список серверов",
                                    subtitle = "Больше серверов на экране с лаконичными карточками",
                                    checked = s.compactServerList,
                                    onCheckedChange = onSetCompactServerList,
                                )
                            }
                        }
                    }

                    1 -> {
                        var customDnsInput by remember(s.customDnsUrl) { mutableStateOf(s.customDnsUrl) }
                        var dnsInputError by remember { mutableStateOf<String?>(null) }
                        var newRuleType by rememberSaveable { mutableStateOf("DOMAIN-SUFFIX") }
                        var newRuleAction by rememberSaveable { mutableStateOf("DIRECT") }
                        var newRuleValue by rememberSaveable { mutableStateOf("") }
                        var batteryUnrestricted by remember(context) {
                            mutableStateOf(
                                runCatching {
                                    val pm = context.getSystemService(PowerManager::class.java)
                                    pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                                }.getOrDefault(false),
                            )
                        }
                        val lifecycleOwner = LocalLifecycleOwner.current
                        DisposableEffect(lifecycleOwner, context) {
                            val observer = LifecycleEventObserver { _, event ->
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    batteryUnrestricted = runCatching {
                                        val pm = context.getSystemService(PowerManager::class.java)
                                        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                                    }.getOrDefault(false)
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                        }
                        val tfColors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.input,
                            unfocusedContainerColor = colors.input,
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.glassBorder,
                            focusedTextColor = colors.text1,
                            unfocusedTextColor = colors.text1,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                                SectionLabel("Режим маршрутизации")
                                Spacer(Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RoutingMode.entries.forEach { mode ->
                                        val selected = s.routingMode == mode
                                        val modeIcon = when (mode) {
                                            RoutingMode.ALL_EXCEPT_RU -> Icons.AutoMirrored.Filled.AltRoute
                                            RoutingMode.RU_BLOCKED -> Icons.Default.Shield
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
                                SectionLabel("Приватность и безопасность")
                                Spacer(Modifier.height(10.dp))
                                SettingToggleRow(
                                    title = "Передавать ID устройства",
                                    subtitle = "Только по защищённому HTTPS — никогда по открытому HTTP",
                                    checked = s.sendDeviceIdentity,
                                    onCheckedChange = onSetSendDeviceIdentity,
                                )
                                Spacer(Modifier.height(8.dp))
                                SettingToggleRow(
                                    title = "Блокировать небезопасный TLS",
                                    subtitle = "Отклонять серверы с отключённой проверкой сертификата",
                                    checked = s.rejectInsecureTls,
                                    onCheckedChange = onSetRejectInsecureTls,
                                )
                                Spacer(Modifier.height(8.dp))
                                SettingToggleRow(
                                    title = "Блокировка рекламы",
                                    subtitle = "Отсекать рекламные и трекинговые домены на уровне ядра",
                                    checked = s.adblockEnabled,
                                    onCheckedChange = onSetAdblockEnabled,
                                )
                            }

                            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                                SectionLabel("DNS и маршрутизация")
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "DNS-резолвер (DoH)",
                                    fontFamily = GolosFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.text1,
                                )
                                Spacer(Modifier.height(6.dp))
                                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    FrostedPillSwitch(
                                        options = DNS_PRESET_OPTIONS,
                                        selected = s.dnsPreset,
                                        onSelect = {
                                            dnsInputError = null
                                            onSetDnsPreset(it)
                                        },
                                    )
                                }
                                if (s.dnsPreset == "custom") {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = customDnsInput,
                                            onValueChange = {
                                                customDnsInput = it
                                                dnsInputError = null
                                            },
                                            singleLine = true,
                                            isError = dnsInputError != null,
                                            placeholder = {
                                                Text("https://dns.example.com/dns-query", fontSize = 12.sp, color = colors.textMuted)
                                            },
                                            supportingText = dnsInputError?.let { msg ->
                                                { Text(msg, fontFamily = GolosFamily, fontSize = 11.sp, color = colors.danger) }
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = tfColors,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(
                                            onClick = {
                                                val trimmed = customDnsInput.trim()
                                                val err = validateCustomDohUrlUi(trimmed)
                                                if (err != null) {
                                                    dnsInputError = err
                                                } else {
                                                    dnsInputError = null
                                                    haptics.tap(view)
                                                    onSetCustomDnsUrl(trimmed)
                                                }
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                            modifier = Modifier.height(54.dp),
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = "Сохранить DNS", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                SettingRow("Режим DNS") {
                                    FrostedPillSwitch(
                                        options = listOf(true to "Fake-IP", false to "Redir-Host"),
                                        selected = s.fakeIpEnabled,
                                        onSelect = onSetFakeIpEnabled,
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "uTLS Fingerprint",
                                    fontFamily = GolosFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.text1,
                                )
                                Spacer(Modifier.height(6.dp))
                                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    FrostedPillSwitch(
                                        options = FINGERPRINT_OPTIONS,
                                        selected = s.clientFingerprint,
                                        onSelect = onSetClientFingerprint,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                SettingToggleRow(
                                    title = "Авто-выбор быстрого сервера",
                                    subtitle = "Автоматическая группа url-test по минимальной задержке",
                                    checked = s.autoFastestEnabled,
                                    onCheckedChange = onSetAutoFastestEnabled,
                                )
                                Spacer(Modifier.height(8.dp))
                                SettingToggleRow(
                                    title = "Бинарные правила .mrs",
                                    subtitle = "Меньше памяти и быстрая загрузка с откатом на .dat",
                                    checked = s.useMrsRules,
                                    onCheckedChange = onSetUseMrsRules,
                                )
                                Spacer(Modifier.height(12.dp))
                                SectionLabel("Свои правила (${s.customRules.size})")
                                Spacer(Modifier.height(6.dp))
                                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    FrostedPillSwitch(
                                        options = RULE_TYPE_OPTIONS,
                                        selected = newRuleType,
                                        onSelect = { newRuleType = it },
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    FrostedPillSwitch(
                                        options = RULE_ACTION_OPTIONS,
                                        selected = newRuleAction,
                                        onSelect = { newRuleAction = it },
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = newRuleValue,
                                        onValueChange = { newRuleValue = it },
                                        singleLine = true,
                                        placeholder = {
                                            val hint = when (newRuleType) {
                                                "IP-CIDR" -> "192.0.2.0/24 или полное правило"
                                                "PROCESS-NAME" -> "имя процесса или полное правило"
                                                else -> "example.com или полное правило"
                                            }
                                            Text(hint, fontSize = 12.sp, color = colors.textMuted)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = tfColors,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            val raw = newRuleValue.trim()
                                            val composed = if (raw.contains(',')) raw else "$newRuleType,$raw,$newRuleAction"
                                            if (onAddCustomRule(composed)) {
                                                haptics.tap(view)
                                                newRuleValue = ""
                                            }
                                        },
                                        enabled = newRuleValue.isNotBlank(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                        modifier = Modifier.height(54.dp),
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Добавить правило", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (s.customRules.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        s.customRules.forEach { rule ->
                                            FrostedNested(
                                                radius = 12.dp,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Text(
                                                        text = rule,
                                                        fontFamily = MonoFamily,
                                                        fontSize = 11.sp,
                                                        color = colors.text1,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            haptics.tick()
                                                            onRemoveCustomRule(rule)
                                                        },
                                                        modifier = Modifier.size(28.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.DeleteOutline,
                                                            contentDescription = "Удалить правило",
                                                            tint = colors.danger,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                    }
                                                }
                                            }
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
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "Профиль производительности",
                                    fontFamily = GolosFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.text1,
                                )
                                Spacer(Modifier.height(6.dp))
                                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    FrostedPillSwitch(
                                        options = PerfProfile.entries.map { it to it.label },
                                        selected = s.perfProfile,
                                        onSelect = onSetPerfProfile,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = s.perfProfile.subtitle,
                                    fontFamily = GolosFamily,
                                    fontSize = 11.sp,
                                    color = colors.textMuted,
                                )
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
                                SectionLabel("Оптимизация работы")
                                Spacer(Modifier.height(10.dp))
                                SystemActionRow(
                                    icon = Icons.Default.BatterySaver,
                                    title = "Работа в фоне без ограничений",
                                    subtitle = if (batteryUnrestricted) "Оптимизация батареи отключена" else "Открыть настройки энергосбережения",
                                    badge = if (batteryUnrestricted) "ОК" else null,
                                    onClick = {
                                        haptics.tap(view)
                                        val opened = runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }.isSuccess
                                        if (!opened) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.fromParts("package", context.packageName, null)
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    },
                                                )
                                            }
                                        }
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                                SystemActionRow(
                                    icon = Icons.Default.VpnLock,
                                    title = "Постоянный туннель и блокировка",
                                    subtitle = "Системные параметры Always-On и режима Lockdown",
                                    badge = null,
                                    onClick = {
                                        haptics.tap(view)
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_VPN_SETTINGS)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    },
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
                                        "Правила .mrs",
                                        if (geoStatus.mrsReady) {
                                            "${geoStatus.mrsCount} шт. · ${Formatters.formatBytes(geoStatus.mrsSizeBytes)}"
                                        } else {
                                            "Отсутствуют"
                                        },
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine(
                                        "GeoIP.dat",
                                        when {
                                            geoStatus.geoIpExists -> Formatters.formatBytes(geoStatus.geoIpSizeBytes)
                                            geoStatus.mrsReady -> "По требованию"
                                            else -> "Отсутствует"
                                        },
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine(
                                        "GeoSite.dat",
                                        when {
                                            geoStatus.geoSiteExists -> Formatters.formatBytes(geoStatus.geoSiteSizeBytes)
                                            geoStatus.mrsReady -> "По требованию"
                                            else -> "Отсутствует"
                                        },
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    InfoLine("Статус Geo-баз", geoStatus.lastUpdatedLabel)
                                }

                                Spacer(Modifier.height(12.dp))

                                if (updatingGeo) {
                                    WavyProgressIndicator(
                                        color = colors.accent,
                                        trackColor = colors.item,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }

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
                                SectionLabel("Резервная копия (.astatbak)")
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Шифрование PBKDF2-HMAC-SHA256 + AES-256-GCM с парольной фразой. Совместимо между устройствами.",
                                    fontFamily = GolosFamily,
                                    fontSize = 11.5.sp,
                                    color = colors.text2,
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = {
                                            haptics.tap(view)
                                            exportBackupLauncher.launch("astat-backup.astatbak")
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Экспорт", fontFamily = GolosFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    Button(
                                        onClick = {
                                            haptics.tap(view)
                                            importBackupLauncher.launch(arrayOf("*/*"))
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.control, contentColor = colors.text1),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Импорт", fontFamily = GolosFamily, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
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

    pendingBackupExportUri?.let { uri ->
        BackupPassphraseDialog(
            isExport = true,
            onConfirm = { pass ->
                onExportBackup(uri, pass)
                pendingBackupExportUri = null
            },
            onDismiss = { pendingBackupExportUri = null },
        )
    }

    pendingBackupImportUri?.let { uri ->
        BackupPassphraseDialog(
            isExport = false,
            onConfirm = { pass ->
                onImportBackup(uri, pass)
                pendingBackupImportUri = null
            },
            onDismiss = { pendingBackupImportUri = null },
        )
    }
}

@Composable
private fun BackupPassphraseDialog(
    isExport: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val haptics = LocalAstatHaptics.current
    var pass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .imePadding()
                .padding(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            PredictiveBackDialogContainer(onDismiss = onDismiss) {
                FrostedCard(
                    modifier = Modifier.widthIn(max = 440.dp),
                    radius = 24.dp,
                    isModal = true,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(
                        text = if (isExport) "Экспорт копии" else "Импорт копии",
                        fontFamily = UnboundedFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = colors.text1,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (isExport) {
                            "Задайте надёжную парольную фразу (минимум 6 символов). Без неё расшифровать файл невозможно."
                        } else {
                            "Введите парольную фразу от выбранного файла .astatbak."
                        },
                        fontFamily = GolosFamily,
                        fontSize = 12.5.sp,
                        color = colors.text2,
                    )
                    Spacer(Modifier.height(12.dp))
                    val tfColors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.input,
                        unfocusedContainerColor = colors.input,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.text1,
                        unfocusedTextColor = colors.text1,
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = {
                            pass = it
                            error = null
                        },
                        singleLine = true,
                        visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                        label = { Text("Парольная фраза", fontFamily = GolosFamily, fontSize = 12.sp) },
                        trailingIcon = {
                            IconButton(onClick = { reveal = !reveal }) {
                                Icon(
                                    imageVector = if (reveal) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (reveal) "Скрыть" else "Показать",
                                    tint = colors.textMuted,
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = tfColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isExport) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = confirmPass,
                            onValueChange = {
                                confirmPass = it
                                error = null
                            },
                            singleLine = true,
                            visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                            label = { Text("Повторите фразу", fontFamily = GolosFamily, fontSize = 12.sp) },
                            shape = RoundedCornerShape(14.dp),
                            colors = tfColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, fontFamily = GolosFamily, fontSize = 11.5.sp, color = colors.danger)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Отмена", fontFamily = GolosFamily, color = colors.text1)
                        }
                        Button(
                            onClick = {
                                when {
                                    isExport && pass.length < 6 -> error = "Минимум 6 символов"
                                    isExport && pass != confirmPass -> error = "Фразы не совпадают"
                                    pass.isEmpty() -> error = "Введите парольную фразу"
                                    else -> {
                                        haptics.tap()
                                        onConfirm(pass)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            modifier = Modifier.weight(1.2f),
                        ) {
                            Text(if (isExport) "Сохранить" else "Расшифровать", fontFamily = GolosFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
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
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            fontFamily = GolosFamily,
            fontSize = 13.sp,
            color = colors.text1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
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
private fun SystemActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    badge: String?,
    onClick: () -> Unit,
) {
    val colors = LocalRelayColors.current
    FrostedNested(
        radius = 14.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
        onClick = onClick,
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
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = GolosFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = colors.text1,
                )
                Text(
                    text = subtitle,
                    fontFamily = GolosFamily,
                    fontSize = 11.5.sp,
                    color = colors.text2,
                )
            }
            if (badge != null) {
                FrostedChip(text = badge, accented = true)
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

private data class IndexedLogEntry(
    val key: String,
    val entry: LogEntry,
)

@Composable
private fun LogsModal(
    logs: List<LogEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val haptics = LocalAstatHaptics.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var levelFilter by rememberSaveable { mutableStateOf("ALL") }
    var query by rememberSaveable { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000L)
            copied = false
        }
    }

    val reversedIndexed = remember(logs) {
        val out = ArrayList<IndexedLogEntry>(logs.size)
        for (i in logs.indices.reversed()) {
            val e = logs[i]
            out.add(IndexedLogEntry(key = "$i-${e.timestamp}-${e.level}-${e.message.hashCode()}", entry = e))
        }
        out
    }

    val filtered = remember(reversedIndexed, levelFilter, query) {
        val q = query.trim().lowercase()
        reversedIndexed.filter { item ->
            val lvl = item.entry.level.uppercase()
            val levelOk = when (levelFilter) {
                "INFO" -> lvl == "INFO"
                "WARN" -> lvl == "WARN" || lvl == "WARNING"
                "ERROR" -> lvl == "ERROR"
                else -> true
            }
            if (!levelOk) return@filter false
            if (q.isEmpty()) true
            else item.entry.message.lowercase().contains(q) ||
                item.entry.timestamp.lowercase().contains(q) ||
                lvl.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .imePadding()
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            PredictiveBackDialogContainer(onDismiss = onDismiss) {
            FrostedCard(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .heightIn(max = 600.dp),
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
                    IconButton(
                        enabled = filtered.isNotEmpty(),
                        onClick = {
                            haptics.tap()
                            val text = filtered.joinToString("\n") { item ->
                                val e = item.entry
                                "[${e.timestamp}] [${e.level}] ${LogSanitizer.redact(e.message, maskPublicIps = true)}"
                            }
                            scope.launch {
                                clipboard.setClipEntry(
                                    ClipEntry(ClipData.newPlainText("ASTAT Logs", text)),
                                )
                                copied = true
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Копировать логи",
                            tint = if (copied) colors.pingOk else colors.text2,
                        )
                    }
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
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = {
                        Text("Поиск в логах...", fontFamily = GolosFamily, fontSize = 12.5.sp, color = colors.textMuted)
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить поиск", tint = colors.textMuted, modifier = Modifier.size(15.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.input,
                        unfocusedContainerColor = colors.input,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.text1,
                        unfocusedTextColor = colors.text1,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FrostedPillSwitch(
                        options = listOf(
                            "ALL" to "Все (${logs.size})",
                            "INFO" to "INFO",
                            "WARN" to "WARN",
                            "ERROR" to "ERROR",
                        ),
                        selected = levelFilter,
                        onSelect = { levelFilter = it },
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    StatusStateCard(
                        title = if (logs.isEmpty()) "Журнал событий пуст" else "Совпадений нет",
                        message = if (logs.isEmpty()) {
                            "События ядра появятся здесь после подключения или обновления подписки."
                        } else {
                            "Попробуйте изменить фильтр уровня или поисковый запрос."
                        },
                        kind = ErrorKind.EMPTY,
                        icon = Icons.Default.Terminal,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filtered, key = { it.key }) { item ->
                            val entry = item.entry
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
}
