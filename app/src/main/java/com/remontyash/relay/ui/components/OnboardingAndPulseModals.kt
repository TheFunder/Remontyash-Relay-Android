package com.remontyash.relay.ui.components

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.remontyash.relay.BuildConfig
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.core.PulseSample
import com.remontyash.relay.core.PulseStage
import com.remontyash.relay.core.PulseState
import com.remontyash.relay.data.AppSettings
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.LeakAuditResult
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily
import com.remontyash.relay.ui.theme.glassPaletteFor
import kotlinx.coroutines.launch
import java.util.Locale

fun isVersionBefore(version: String?, targetVersion: String = BuildConfig.VERSION_NAME): Boolean {
    if (version.isNullOrBlank()) return false
    fun parseParts(raw: String): Triple<Int, Int, Int> {
        val parts = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
        return Triple(
            parts.getOrElse(0) { 0 },
            parts.getOrElse(1) { 0 },
            parts.getOrElse(2) { 0 },
        )
    }
    val (aMaj, aMin, aPatch) = parseParts(version)
    val (bMaj, bMin, bPatch) = parseParts(targetVersion)
    return when {
        aMaj != bMaj -> aMaj < bMaj
        aMin != bMin -> aMin < bMin
        else -> aPatch < bPatch
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingModal(
    settings: AppSettings,
    onSetDarkMode: (Boolean) -> Unit,
    onSetBackdropPreset: (BackdropPreset) -> Unit,
    onImportUriOrSub: (String) -> Unit,
    onFinish: () -> Unit,
    onLaunchPulse: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(1) }
    var rawInput by remember { mutableStateOf("") }
    var clipboardHint by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onFinish,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            PredictiveBackDialogContainer(onDismiss = onFinish) {
            FrostedCard(
                radius = 24.dp,
                isModal = true,
                contentPadding = PaddingValues(18.dp),
                modifier = Modifier.heightIn(max = 640.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FrostedChip(text = AppBrand.NAME, accented = true)
                        Text(
                            text = "ШАГ $step ИЗ 3",
                            fontFamily = MonoFamily,
                            fontSize = 10.5.sp,
                            color = colors.textMuted,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 1..3) {
                            Box(
                                modifier = Modifier
                                    .size(width = if (step == i) 22.dp else 8.dp, height = 5.dp)
                                    .clip(CircleShape)
                                    .background(if (step >= i) colors.accent else colors.item)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                when (step) {
                    1 -> {
                        Text(
                            text = "Добро пожаловать в ASTAT ${AppBrand.RELEASE_VERSION}",
                            fontFamily = UnboundedFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = colors.text1,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Интерфейс матового стекла с рассеянным светом на ядре Citrus и движок диагностики ASTAT Pulse. Выберите тему и палитру:",
                            fontFamily = GolosFamily,
                            fontSize = 13.sp,
                            color = colors.text2,
                        )
                        Spacer(Modifier.height(14.dp))
                        SectionLabel("Тема оформления")
                        Spacer(Modifier.height(6.dp))
                        FrostedPillSwitch(
                            options = listOf(true to "Тёмная", false to "Светлая"),
                            selected = settings.darkMode,
                            onSelect = onSetDarkMode,
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BackdropPreset.entries.forEach { preset ->
                                val active = settings.backdropPreset == preset
                                val pal = remember(preset, settings.darkMode) { glassPaletteFor(preset, settings.darkMode) }
                                val chipShape = RoundedCornerShape(12.dp)
                                Row(
                                    modifier = Modifier
                                        .clip(chipShape)
                                        .background(if (active) colors.rowSelected else colors.card2)
                                        .border(
                                            BorderStroke(
                                                0.75.dp,
                                                if (active) colors.accent.copy(alpha = 0.55f) else colors.glassBorder,
                                            ),
                                            chipShape,
                                        )
                                        .bounceClickable(scaleTarget = 0.96f, haptic = true) {
                                            onSetBackdropPreset(preset)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(pal.swatchStart, pal.swatchEnd)))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                    )
                                    Text(
                                        text = preset.label,
                                        fontFamily = GolosFamily,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) colors.text1 else colors.text2,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            OutlinedButton(onClick = onFinish, shape = RoundedCornerShape(14.dp)) {
                                Text("Пропустить", fontFamily = GolosFamily, color = colors.text2)
                            }
                            Button(
                                onClick = { step = 2 },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            ) {
                                Text("Далее", fontFamily = GolosFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    2 -> {
                        Text(
                            text = "Импорт подписки или ключа",
                            fontFamily = UnboundedFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = colors.text1,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Вставьте ссылку подписки (Mikan, Remnawave, Marzban) или URI сервера (vless://, hy2://, trojan://).",
                            fontFamily = GolosFamily,
                            fontSize = 12.5.sp,
                            color = colors.text2,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = rawInput,
                            onValueChange = {
                                rawInput = it
                                clipboardHint = null
                            },
                            placeholder = { Text("https://... или vless://...", fontSize = 12.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.glassBorder,
                                focusedTextColor = colors.text1,
                                unfocusedTextColor = colors.text1,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val clip = clipboard.getClipEntry()
                                            ?.clipData
                                            ?.takeIf { it.itemCount > 0 }
                                            ?.getItemAt(0)
                                            ?.text
                                            ?.toString()
                                            ?.trim()
                                            .orEmpty()
                                        if (clip.isBlank()) {
                                            clipboardHint = "Буфер обмена пуст"
                                        } else {
                                            rawInput = clip
                                            clipboardHint = "Подхвачено из буфера"
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Из буфера", fontFamily = GolosFamily, color = colors.accent, maxLines = 1)
                            }
                            Button(
                                enabled = rawInput.isNotBlank(),
                                onClick = {
                                    onImportUriOrSub(rawInput)
                                    step = 3
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Добавить", fontFamily = GolosFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        clipboardHint?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, fontFamily = MonoFamily, fontSize = 11.sp, color = colors.accent)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            OutlinedButton(onClick = { step = 1 }) {
                                Text("Назад", fontFamily = GolosFamily, color = colors.text2)
                            }
                            OutlinedButton(onClick = { step = 3 }) {
                                Text("Настрою позже", fontFamily = GolosFamily, color = colors.text2)
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = "Калибровка канала ASTAT Pulse",
                            fontFamily = UnboundedFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = colors.text1,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Диагностика замерит прямой канал устройства (скорость, пинг, матрицу сервисов РФ/Global), чтобы сравнивать маршруты «До» и «После» по 10-балльной шкале.",
                            fontFamily = GolosFamily,
                            fontSize = 13.sp,
                            color = colors.text2,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onFinish,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Открыть ASTAT", fontFamily = GolosFamily, color = colors.text1, maxLines = 1)
                            }
                            Button(
                                onClick = onLaunchPulse,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Запустить Pulse", fontFamily = GolosFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
                }
            }
            }
        }
    }
}

@Composable
fun WhatsNewModal(
    onClose: () -> Unit,
    onLaunchPulse: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val versionLabel = remember { BuildConfig.VERSION_NAME.substringBefore('-') }
    val items = remember {
        listOf(
            "Liquid Glass 2.0: деликатная оптическая кромка с микро-дисперсией и мягким бликом от наклона устройства (активно в режиме «Высокое»).",
            "Автоподбор графики: новый режим «Авто» автоматически выбирает оптимальный уровень эффектов и плавности без потери отзывчивости.",
            "Живые соединения и цепочки: вкладка «Соединения» с поиском, закрытием сокетов и правилами в один клик, а также конструктор маршрутов «Вход → Выход».",
            "Аудит утечек STUN / IPv4 / IPv6 / DNS внутри Pulse, бинарные правила .mrs, профили производительности и зашифрованные копии (.astatbak).",
            "Обновления с криптографической подписью Ed25519, защита от отката версий и автоматический выбор подходящей сборки.",
        )
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            PredictiveBackDialogContainer(onDismiss = onClose) {
            FrostedCard(
                radius = 24.dp,
                isModal = true,
                contentPadding = PaddingValues(18.dp),
                modifier = Modifier.heightIn(max = 640.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    FrostedChip(text = "ЧТО НОВОГО · V$versionLabel", accented = true)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "ASTAT $versionLabel «Apex»",
                        fontFamily = UnboundedFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = colors.text1,
                    )
                    Spacer(Modifier.height(10.dp))
                    items.forEach { line ->
                        FrostedNested(
                            radius = 14.dp,
                            contentPadding = PaddingValues(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(line, fontFamily = GolosFamily, fontSize = 12.5.sp, color = colors.text1)
                        }
                        Spacer(Modifier.height(7.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                onClose()
                                onLaunchPulse()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Открыть Pulse", fontFamily = GolosFamily, color = colors.accent, maxLines = 1)
                        }
                        Button(
                            onClick = onClose,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Готово", fontFamily = GolosFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PulseDiagnosticModal(
    pulse: PulseState,
    isConnected: Boolean,
    routingMode: RoutingMode,
    leakAudit: LeakAuditResult? = null,
    leakAuditRunning: Boolean = false,
    onRunLeakAudit: () -> Unit = {},
    onRunBaseline: () -> Unit,
    onRunActive: () -> Unit,
    onCancel: () -> Unit,
    onReset: () -> Unit,
    onSwitchNode: () -> Unit,
    onEnableSmartRu: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copiedReport by remember { mutableStateOf(false) }

    val busy = pulse.stage == PulseStage.RUNNING_BASELINE ||
        pulse.stage == PulseStage.RUNNING_ACTIVE

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            PredictiveBackDialogContainer(onDismiss = onDismiss) {
            FrostedCard(
                radius = 24.dp,
                isModal = true,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.heightIn(max = 640.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ASTAT Pulse",
                            fontFamily = UnboundedFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = colors.text1,
                        )
                        Text(
                            text = "Диагностика канала «До / После»",
                            fontFamily = MonoFamily,
                            fontSize = 10.5.sp,
                            color = colors.textMuted,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = colors.text2)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        enabled = !busy && !isConnected,
                        onClick = onRunBaseline,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Замерить прямой канал (До)",
                            fontFamily = GolosFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }

                    Button(
                        enabled = !busy && isConnected,
                        onClick = onRunActive,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isConnected) colors.accent else colors.control,
                            contentColor = if (isConnected) colors.onAccent else colors.text2,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Замерить активный маршрут (После)",
                            fontFamily = GolosFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }

                    if (isConnected && !busy) {
                        FrostedNested(radius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                            Text(
                                text = "Отключите маршрут на главной, чтобы замерить чистый канал провайдера",
                                fontFamily = GolosFamily,
                                fontSize = 11.5.sp,
                                color = colors.accent,
                            )
                        }
                    }

                    if (busy || pulse.baseline != null || pulse.active != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (busy) {
                                OutlinedButton(onClick = onCancel) {
                                    Text("Отменить", fontFamily = GolosFamily, fontSize = 12.sp, color = colors.danger)
                                }
                            } else {
                                OutlinedButton(onClick = onReset) {
                                    Text("Сбросить", fontFamily = GolosFamily, fontSize = 12.sp, color = colors.text2)
                                }
                            }
                        }
                    }

                    if (busy || pulse.currentStep.isNotBlank() || pulse.errorMessage != null) {
                        FrostedNested(radius = 14.dp, contentPadding = PaddingValues(11.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = pulse.errorMessage ?: pulse.currentStep,
                                    fontFamily = GolosFamily,
                                    fontSize = 12.sp,
                                    color = if (pulse.errorMessage != null) colors.danger else colors.text2,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${pulse.progressPct}%",
                                    fontFamily = MonoFamily,
                                    fontSize = 11.sp,
                                    color = colors.textMuted,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (pulse.progressPct / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = if (pulse.errorMessage != null) colors.danger else colors.accent,
                                trackColor = colors.item,
                            )
                        }
                    }

                    pulse.verdict?.let { v ->
                        val vColor = when {
                            v.score >= 8.5 -> colors.pingOk
                            v.score >= 6.8 -> colors.accent
                            v.score >= 4.5 -> colors.warn
                            else -> colors.danger
                        }
                        FrostedNested(radius = 8.dp, contentPadding = PaddingValues(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 68.dp, height = 58.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.item)
                                        .border(1.dp, vColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = String.format(Locale.US, "%.1f", v.score),
                                            fontFamily = MonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 20.sp,
                                            color = vColor,
                                            style = TextStyle(fontFeatureSettings = "tnum"),
                                        )
                                        Text("/ 10", fontFamily = MonoFamily, fontSize = 9.5.sp, color = colors.textMuted)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(v.headline, fontFamily = GolosFamily, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = colors.text1)
                                    Spacer(Modifier.height(2.dp))
                                    Text(v.summary, fontFamily = GolosFamily, fontSize = 11.5.sp, color = colors.text2)
                                }
                            }
                            if (v.findings.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                v.findings.forEach { finding ->
                                    Text("• $finding", fontFamily = GolosFamily, fontSize = 11.5.sp, color = colors.textMuted)
                                }
                            }
                            val hasCopyHint = v.hints.any { it.actionKind == "copy_report" }
                            if (v.hints.isNotEmpty() || !hasCopyHint) {
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    v.hints.forEach { hint ->
                                        val isCopy = hint.actionKind == "copy_report"
                                        OutlinedButton(
                                            onClick = {
                                                when (hint.actionKind) {
                                                    "switch_node" -> {
                                                        onDismiss()
                                                        onSwitchNode()
                                                    }
                                                    "enable_smart_ru" -> {
                                                        if (routingMode != RoutingMode.ALL_EXCEPT_RU) {
                                                            onEnableSmartRu()
                                                        }
                                                    }
                                                    "copy_report" -> {
                                                        scope.launch {
                                                            clipboard.setClipEntry(
                                                                ClipEntry(ClipData.newPlainText("ASTAT Pulse Report", v.anonymizedReport)),
                                                            )
                                                            copiedReport = true
                                                        }
                                                    }
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Text(
                                                text = if (isCopy && copiedReport) "Скопировано" else hint.label,
                                                fontFamily = GolosFamily,
                                                fontSize = 11.5.sp,
                                                color = if (isCopy) colors.text1 else colors.accent,
                                            )
                                        }
                                    }
                                    if (!hasCopyHint && v.anonymizedReport.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    clipboard.setClipEntry(
                                                        ClipEntry(ClipData.newPlainText("ASTAT Pulse Report", v.anonymizedReport)),
                                                    )
                                                    copiedReport = true
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Text(
                                                text = if (copiedReport) "Скопировано" else "Копировать отчёт",
                                                fontFamily = GolosFamily,
                                                fontSize = 11.5.sp,
                                                color = colors.text1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    PulseSampleCard(title = "До (Прямой канал)", sample = pulse.baseline, emptyText = "Запустите замер эталона")
                    PulseSampleCard(title = "После (Активный маршрут)", sample = pulse.active, emptyText = "Подключите сервер и запустите замер")
                    LeakAuditSection(
                        audit = leakAudit,
                        running = leakAuditRunning,
                        onRun = onRunLeakAudit,
                    )
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeakAuditSection(
    audit: LeakAuditResult?,
    running: Boolean,
    onRun: () -> Unit,
) {
    val colors = LocalRelayColors.current
    FrostedNested(radius = 12.dp, contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionLabel("Аудит утечек (STUN / DNS)")
            if (audit != null && !running) {
                FrostedChip(
                    text = if (audit.hasLeak || audit.dnsLeakWarning) "Есть риск" else "Чисто",
                    accented = !audit.hasLeak && !audit.dnsLeakWarning,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Проверка внешнего IPv4 / IPv6, STUN-адресов, DNS и доступности ключевых сервисов.",
            fontFamily = GolosFamily,
            fontSize = 11.5.sp,
            color = colors.text2,
        )
        Spacer(Modifier.height(8.dp))
        if (running) {
            WavyProgressIndicator(color = colors.accent, trackColor = colors.item)
            Spacer(Modifier.height(8.dp))
        }
        OutlinedButton(
            enabled = !running,
            onClick = onRun,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (running) "Проверка STUN / IPv4 / IPv6 / DNS..." else "Проверить утечки",
                fontFamily = GolosFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = colors.accent,
                maxLines = 1,
            )
        }
        if (audit != null) {
            Spacer(Modifier.height(8.dp))
            val statusColor = if (audit.hasLeak || audit.dnsLeakWarning) colors.danger else colors.pingOk
            val statusLabel = when {
                audit.hasLeak && audit.dnsLeakWarning -> "Обнаружена утечка IP и риск DNS-утечки"
                audit.hasLeak -> "Обнаружена утечка STUN / IP"
                audit.dnsLeakWarning -> "Возможна утечка DNS"
                else -> "Утечек не обнаружено"
            }
            Text(
                text = statusLabel,
                fontFamily = GolosFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = statusColor,
            )
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricMini("IPv4", audit.ipv4 ?: "—", Modifier.weight(1f))
                MetricMini("IPv6", audit.ipv6 ?: "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            MetricMini(
                label = "STUN (${audit.stunIps.size})",
                value = if (audit.stunIps.isEmpty()) "—" else audit.stunIps.joinToString(", "),
                modifier = Modifier.fillMaxWidth(),
            )
            if (audit.services.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    audit.services.forEach { svc ->
                        val okCol = if (svc.reachable) colors.pingOk else colors.danger
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(okCol.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "${svc.label}${svc.latencyMs?.let { " ${it}ms" }.orEmpty()}",
                                fontFamily = MonoFamily,
                                fontSize = 10.sp,
                                color = okCol,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PulseSampleCard(title: String, sample: PulseSample?, emptyText: String) {
    val colors = LocalRelayColors.current
    FrostedNested(radius = 8.dp, contentPadding = PaddingValues(12.dp)) {
        if (sample == null) {
            SectionLabel(title)
            Spacer(Modifier.height(4.dp))
            Text(emptyText, fontFamily = GolosFamily, fontSize = 12.sp, color = colors.textMuted)
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SectionLabel(title)
                FrostedChip(text = sample.countryCode ?: "—")
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = listOfNotNull(sample.modeLabel, sample.isp).joinToString(" • "),
                fontFamily = GolosFamily,
                fontSize = 11.5.sp,
                color = colors.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricMini("DL", sample.downloadMbps?.let { String.format(Locale.US, "%.1f Mbps", it) } ?: "—", Modifier.weight(1f))
                MetricMini("UL", sample.uploadMbps?.let { String.format(Locale.US, "%.1f Mbps", it) } ?: "—", Modifier.weight(1f))
                MetricMini("PING", sample.pingMs?.let { "$it ms" } ?: "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                sample.services.forEach { svc ->
                    val okCol = if (svc.reachable) colors.pingOk else colors.danger
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(okCol.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${svc.label}${svc.latencyMs?.let { " ${it}ms" }.orEmpty()}",
                            fontFamily = MonoFamily,
                            fontSize = 10.sp,
                            color = okCol,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricMini(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalRelayColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.item)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(label, fontFamily = MonoFamily, fontSize = 9.5.sp, color = colors.textMuted)
        Text(
            text = value,
            fontFamily = MonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = colors.text1,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}
