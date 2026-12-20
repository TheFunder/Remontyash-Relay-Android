package com.remontyash.relay.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.core.ErrorKind
import com.remontyash.relay.data.AppTrafficRow
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.InstalledAppInfo
import com.remontyash.relay.data.SplitTunnelMode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.ui.components.AstatWidthClass
import com.remontyash.relay.ui.components.FrostedCard
import com.remontyash.relay.ui.components.FrostedChip
import com.remontyash.relay.ui.components.FrostedNested
import com.remontyash.relay.ui.components.FrostedPillSwitch
import com.remontyash.relay.ui.components.FrostedToggle
import com.remontyash.relay.ui.components.LocalAstatWidthClass
import com.remontyash.relay.ui.components.SectionLabel
import com.remontyash.relay.ui.components.StatusStateCard
import com.remontyash.relay.ui.haptics.LocalAstatHaptics
import com.remontyash.relay.ui.theme.AstatMotion
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily
import com.remontyash.relay.vpn.RelayRuntimeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

private const val MAX_RATE_BYTES = 20.0 * 1024.0 * 1024.0

private object AppIconCache {
    private val cache = LruCache<String, ImageBitmap>(128)

    fun get(pkg: String): ImageBitmap? = synchronized(cache) { cache.get(pkg) }

    suspend fun load(context: android.content.Context, pkg: String): ImageBitmap? {
        get(pkg)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(pkg)
                val bmp = drawableToBitmap(drawable).asImageBitmap()
                synchronized(cache) { cache.put(pkg, bmp) }
                bmp
            }.getOrNull()
        }
    }
}

@Composable
fun TrafficScreen(
    stored: StoredRelayState,
    runtimeFlow: StateFlow<RelayRuntimeState>,
    installedApps: List<InstalledAppInfo>,
    initialSubTab: Int = 0,
    onSetSplitMode: (SplitTunnelMode) -> Unit,
    onToggleAppSplit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    var subTab by rememberSaveable(initialSubTab) { mutableIntStateOf(initialSubTab) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Трафик и приложения",
                fontFamily = UnboundedFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                color = colors.text1,
            )
            Spacer(Modifier.height(10.dp))
            FrostedPillSwitch(
                options = listOf(0 to "Статистика", 1 to "Split-Tunneling"),
                selected = subTab,
                onSelect = { subTab = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))

            AnimatedContent(
                targetState = subTab,
                transitionSpec = { fadeIn(AstatMotion.effectsFast()) togetherWith fadeOut(tween(110)) },
                modifier = Modifier.fillMaxSize(),
                label = "traffic_subtab",
            ) { activeSub ->
                if (activeSub == 0) {
                    TrafficStatsSection(runtimeFlow = runtimeFlow, modifier = Modifier.fillMaxSize())
                } else {
                    SplitTunnelingSection(
                        stored = stored,
                        installedApps = installedApps,
                        onSetSplitMode = onSetSplitMode,
                        onToggleAppSplit = onToggleAppSplit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrafficStatsSection(
    runtimeFlow: StateFlow<RelayRuntimeState>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val widthClass = LocalAstatWidthClass.current
    val columns = if (widthClass == AstatWidthClass.COMPACT) 1 else 2
    val bottomInset = if (widthClass == AstatWidthClass.COMPACT) 108.dp else 24.dp

    val runtime by runtimeFlow.collectAsStateWithLifecycle()
    val smoothDown by animateFloatAsState(runtime.downloadBps.toFloat(), tween(420), label = "tr_down")
    val smoothUp by animateFloatAsState(runtime.uploadBps.toFloat(), tween(420), label = "tr_up")
    val topBytes = remember(runtime.appTrafficRows) {
        runtime.appTrafficRows.maxOfOrNull { it.downBytes + it.upBytes }?.coerceAtLeast(1L) ?: 1L
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier,
        contentPadding = PaddingValues(bottom = bottomInset),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(columns) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RateCard(
                    icon = Icons.Default.ArrowDownward,
                    label = "Приём",
                    value = Formatters.formatRate(smoothDown.toDouble()),
                    tint = colors.accent,
                    progress = (smoothDown / MAX_RATE_BYTES).toFloat().coerceIn(0f, 1f),
                    modifier = Modifier.weight(1f),
                )
                RateCard(
                    icon = Icons.Default.ArrowUpward,
                    label = "Отдача",
                    value = Formatters.formatRate(smoothUp.toDouble()),
                    tint = colors.text2,
                    progress = (smoothUp / MAX_RATE_BYTES).toFloat().coerceIn(0f, 1f),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(span = { GridItemSpan(columns) }) {
            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                SectionLabel("Итоги сессии")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Скачано", fontFamily = GolosFamily, fontSize = 11.5.sp, color = colors.textMuted)
                        Text(
                            text = Formatters.formatBytes(runtime.sessionDownBytes),
                            fontFamily = MonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = colors.accent,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Отдано", fontFamily = GolosFamily, fontSize = 11.5.sp, color = colors.textMuted)
                        Text(
                            text = Formatters.formatBytes(runtime.sessionUpBytes),
                            fontFamily = MonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = colors.text1,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Всего", fontFamily = GolosFamily, fontSize = 11.5.sp, color = colors.textMuted)
                        Text(
                            text = Formatters.formatBytes(runtime.sessionDownBytes + runtime.sessionUpBytes),
                            fontFamily = MonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = colors.text1,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(columns) }) {
            SectionLabel("Трафик приложений за сессию (${runtime.appTrafficRows.size})")
        }

        if (runtime.appTrafficRows.isEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                StatusStateCard(
                    title = "Статистика пока пуста",
                    message = "Подключите ${AppBrand.NAME} и откройте любое приложение — здесь появится живой учёт трафика по процессам.",
                    kind = ErrorKind.EMPTY,
                    icon = Icons.Default.DataUsage,
                )
            }
        } else {
            items(runtime.appTrafficRows, key = { it.key }) { row ->
                AppTrafficItemRow(
                    row = row,
                    maxBytes = topBytes,
                    modifier = Modifier.animateItem(
                        fadeInSpec = AstatMotion.effectsDefault(),
                        placementSpec = AstatMotion.spatialDefault(),
                        fadeOutSpec = AstatMotion.effectsFast(),
                    ),
                )
            }
        }
    }
}

@Composable
private fun SplitTunnelingSection(
    stored: StoredRelayState,
    installedApps: List<InstalledAppInfo>,
    onSetSplitMode: (SplitTunnelMode) -> Unit,
    onToggleAppSplit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val widthClass = LocalAstatWidthClass.current
    val haptics = LocalAstatHaptics.current
    val columns = if (widthClass == AstatWidthClass.COMPACT) 1 else 2
    val bottomInset = if (widthClass == AstatWidthClass.COMPACT) 108.dp else 24.dp

    var appSearch by rememberSaveable { mutableStateOf("") }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    var showSelectedOnly by rememberSaveable { mutableStateOf(false) }

    val selectedSplitSet = remember(stored.settings.splitTunnelPackages) {
        stored.settings.splitTunnelPackages.toSet()
    }
    val filteredApps = remember(installedApps, appSearch, showSystem, showSelectedOnly, selectedSplitSet) {
        val q = appSearch.trim().lowercase()
        installedApps.filter { app ->
            if (showSelectedOnly && app.packageName !in selectedSplitSet) return@filter false
            if (!showSystem && app.isSystem && app.packageName !in selectedSplitSet) return@filter false
            if (q.isEmpty()) true
            else app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier,
        contentPadding = PaddingValues(bottom = bottomInset),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(columns) }) {
            FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                SectionLabel("Режим Split-Tunneling")
                Spacer(Modifier.height(8.dp))
                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FrostedPillSwitch(
                        options = SplitTunnelMode.entries.map { it to it.label },
                        selected = stored.settings.splitTunnelMode,
                        onSelect = onSetSplitMode,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when (stored.settings.splitTunnelMode) {
                        SplitTunnelMode.DISABLED -> "Весь трафик всех приложений проходит через ${AppBrand.NAME}."
                        SplitTunnelMode.ALLOW_LIST -> "Только выбранные приложения используют ${AppBrand.NAME}. Остальные идут напрямую."
                        SplitTunnelMode.DISALLOW_LIST -> "Выбранные приложения (например, банки или игры) идут в обход ${AppBrand.NAME} напрямую."
                    },
                    fontFamily = GolosFamily,
                    fontSize = 12.sp,
                    color = colors.text2,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Только выбранные (${selectedSplitSet.size})",
                        fontFamily = GolosFamily,
                        fontSize = 13.sp,
                        color = colors.text1,
                    )
                    FrostedToggle(checked = showSelectedOnly, onCheckedChange = { showSelectedOnly = it })
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Показывать системные приложения", fontFamily = GolosFamily, fontSize = 13.sp, color = colors.text1)
                    FrostedToggle(checked = showSystem, onCheckedChange = { showSystem = it })
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    singleLine = true,
                    placeholder = { Text("Поиск приложения или пакета...", fontFamily = GolosFamily, fontSize = 13.sp, color = colors.textMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (appSearch.isNotEmpty()) {
                            IconButton(onClick = {
                                haptics.tick()
                                appSearch = ""
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить", tint = colors.textMuted, modifier = Modifier.size(16.dp))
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
            }
        }

        items(filteredApps, key = { it.packageName }) { app ->
            val checked = app.packageName in selectedSplitSet
            SplitAppRow(
                app = app,
                checked = checked,
                enabled = stored.settings.splitTunnelMode != SplitTunnelMode.DISABLED,
                onToggle = { onToggleAppSplit(app.packageName) },
            )
        }
    }
}

@Composable
private fun RateCard(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    FrostedCard(modifier = modifier, radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            SectionLabel(label)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            fontFamily = MonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = tint,
            trackColor = colors.item,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
        )
    }
}

@Composable
private fun AppTrafficItemRow(
    row: AppTrafficRow,
    maxBytes: Long,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val total = row.downBytes + row.upBytes
    FrostedNested(
        modifier = modifier,
        radius = 18.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppPackageIcon(packageName = row.packageName, modifier = Modifier.size(26.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.displayName,
                    fontFamily = GolosFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    color = colors.text1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (row.activeConnections > 0) "${row.activeConnections} акт. соед." else "за сессию",
                    fontFamily = MonoFamily,
                    fontSize = 10.sp,
                    color = colors.textMuted,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            Text(
                text = Formatters.formatBytes(total),
                fontFamily = MonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = colors.text2,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (total.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f) },
            color = colors.accent,
            trackColor = colors.item,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
        )
    }
}

@Composable
private fun SplitAppRow(
    app: InstalledAppInfo,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val rowAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.56f,
        animationSpec = AstatMotion.effectsFast(),
        label = "split_row_alpha",
    )
    FrostedNested(
        modifier = Modifier.graphicsLayer { alpha = rowAlpha },
        radius = 18.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
        selected = checked && enabled,
        onClick = if (enabled) onToggle else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppPackageIcon(packageName = app.packageName, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = app.label,
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = colors.text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (app.isSystem) FrostedChip(text = "SYS")
                }
                Text(
                    text = app.packageName,
                    fontFamily = MonoFamily,
                    fontSize = 10.5.sp,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FrostedToggle(
                checked = checked,
                enabled = enabled,
                onCheckedChange = { if (enabled) onToggle() },
            )
        }
    }
}

@Composable
private fun AppPackageIcon(packageName: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = LocalRelayColors.current
    var bitmap by remember(packageName) { mutableStateOf(packageName?.let { AppIconCache.get(it) }) }
    LaunchedEffect(packageName) {
        if (!packageName.isNullOrBlank() && bitmap == null) {
            bitmap = AppIconCache.load(context, packageName)
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(8.dp)),
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.control),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Apps, contentDescription = null, tint = colors.text2, modifier = Modifier.size(16.dp))
        }
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        val src = drawable.bitmap
        if (src.width <= 72 && src.height <= 72) return src
        return Bitmap.createScaledBitmap(src, 72, 72, true)
    }
    val w = drawable.intrinsicWidth.coerceIn(1, 72)
    val h = drawable.intrinsicHeight.coerceIn(1, 72)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp
}
