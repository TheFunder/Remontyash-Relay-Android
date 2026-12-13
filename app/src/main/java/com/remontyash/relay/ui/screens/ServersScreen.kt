package com.remontyash.relay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.ServerNode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.data.Subscription
import com.remontyash.relay.ui.components.FrostedCard
import com.remontyash.relay.ui.components.FrostedChip
import com.remontyash.relay.ui.components.FrostedNested
import com.remontyash.relay.ui.components.FrostedPillSwitch
import com.remontyash.relay.ui.components.SectionLabel
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily
import com.remontyash.relay.vpn.RelayRuntimeState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun ServersScreen(
    stored: StoredRelayState,
    runtimeFlow: StateFlow<RelayRuntimeState>,
    updatingSubs: Boolean,
    testingDelays: Boolean,
    onSelectServer: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteServer: (String) -> Unit,
    onAddSubscription: (String, String) -> Unit,
    onImportRaw: (String) -> Unit,
    onRefreshSub: (String) -> Unit,
    onRefreshAllSubs: () -> Unit,
    onDeleteSub: (String) -> Unit,
    onTestAllDelays: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val runtimeConn by remember(runtimeFlow) {
        runtimeFlow.map { it.connectionState to it.activeProxyName }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = ConnectionState.Disconnected to "")
    var search by remember { mutableStateOf("") }
    var activeGroup by remember { mutableStateOf("Все") }
    var showAddDialog by remember { mutableStateOf(false) }

    val favIds = remember(stored.settings.favoriteServerIds) {
        stored.settings.favoriteServerIds.toSet()
    }

    val groups = remember(stored.nodes, favIds) {
        buildList {
            add("Все")
            if (favIds.isNotEmpty()) add("Избранное")
            stored.nodes.mapNotNull { it.group.takeIf { g -> g.isNotBlank() } }.distinct().forEach { add(it) }
        }
    }

    val safeGroup = if (activeGroup in groups) activeGroup else "Все"
    val query = search.trim().lowercase()

    val filtered = remember(stored.nodes, safeGroup, query, favIds) {
        stored.nodes.filter { node ->
            val groupOk = when (safeGroup) {
                "Все" -> true
                "Избранное" -> node.id in favIds
                else -> node.group == safeGroup
            }
            if (!groupOk) return@filter false
            if (query.isEmpty()) return@filter true
            val clean = Formatters.cleanNodeName(node.name, node.countryCode).lowercase()
            clean.contains(query) ||
                node.name.lowercase().contains(query) ||
                node.server.lowercase().contains(query) ||
                Formatters.protocolChip(node).lowercase().contains(query) ||
                node.group.lowercase().contains(query)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Серверы",
                        fontFamily = UnboundedFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        color = colors.text1,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "Узлов: ${stored.nodes.size} · Подписок: ${stored.subscriptions.size}",
                        fontFamily = MonoFamily,
                        fontSize = 11.sp,
                        color = colors.textMuted,
                        maxLines = 1,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmallGlassAction(
                        icon = Icons.Default.Speed,
                        label = if (testingDelays) "..." else "Пинг",
                        busy = testingDelays,
                        enabled = stored.nodes.isNotEmpty() && !testingDelays,
                        onClick = onTestAllDelays,
                    )
                    if (stored.subscriptions.isNotEmpty()) {
                        SmallGlassAction(
                            icon = Icons.Default.Refresh,
                            label = if (updatingSubs) "..." else "Обновить",
                            busy = updatingSubs,
                            enabled = !updatingSubs,
                            onClick = onRefreshAllSubs,
                        )
                    }
                    SmallAccentAction(
                        icon = Icons.Default.Add,
                        label = "Добавить",
                        onClick = { showAddDialog = true },
                    )
                }
            }
        }

        if (stored.subscriptions.isNotEmpty()) {
            item {
                FrostedCard(radius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                    SectionLabel("Подписки")
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stored.subscriptions.forEach { sub ->
                            SubscriptionItemRow(
                                sub = sub,
                                updating = updatingSubs,
                                onRefresh = { onRefreshSub(sub.id) },
                                onDelete = { onDeleteSub(sub.id) },
                            )
                        }
                    }
                }
            }
        }

        item {
            FrostedCard(radius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            "Поиск по имени, хосту, протоколу...",
                            fontFamily = GolosFamily,
                            fontSize = 13.sp,
                            color = colors.textMuted,
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить", tint = colors.textMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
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

                if (groups.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        FrostedPillSwitch(
                            options = groups.map { it to it },
                            selected = safeGroup,
                            onSelect = { activeGroup = it },
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                FrostedCard(radius = 18.dp, contentPadding = PaddingValues(20.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (stored.nodes.isEmpty()) "Серверов пока нет" else "Ничего не найдено",
                            fontFamily = GolosFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = colors.text1,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (stored.nodes.isEmpty()) {
                                "Нажмите «Добавить», чтобы вставить подписку Mikan/Marzban/Remnawave, Clash YAML, Sing-Box JSON, Base64 или ссылку узла."
                            } else {
                                "Попробуйте изменить поиск или группу."
                            },
                            fontFamily = GolosFamily,
                            fontSize = 12.5.sp,
                            color = colors.textMuted,
                        )
                        if (stored.nodes.isEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { showAddDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Добавить сервер или подписку", fontFamily = GolosFamily, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { node ->
                val isSelected = stored.settings.selectedServerId == node.id
                val isConnectedHere = runtimeConn.first == ConnectionState.Connected &&
                    runtimeConn.second == node.name
                val isFav = node.id in favIds
                ServerNodeRow(
                    node = node,
                    selected = isSelected,
                    connectedHere = isConnectedHere,
                    favorite = isFav,
                    testing = testingDelays,
                    onClick = { onSelectServer(node.id) },
                    onToggleFav = { onToggleFavorite(node.id) },
                    onDelete = { onDeleteServer(node.id) },
                )
            }
        }
    }

    if (showAddDialog) {
        AddImportDialog(
            onAddSubscription = { name, url ->
                onAddSubscription(name, url)
                showAddDialog = false
            },
            onImportRaw = { text ->
                onImportRaw(text)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false },
        )
    }
}

@Composable
private fun SubscriptionItemRow(
    sub: Subscription,
    updating: Boolean,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalRelayColors.current
    FrostedNested(radius = 8.dp, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = sub.name.ifBlank { "Подписка" },
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = colors.text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (sub.isMikanPanel) {
                        FrostedChip(text = "Mikan", accented = true)
                    }
                }
                val meta = sub.lastError ?: buildString {
                    append("Узлов: ${sub.nodeCount}")
                    if (sub.usedBytes != null && sub.totalBytes != null) {
                        append(" • ${Formatters.formatBytes(sub.usedBytes)} / ${Formatters.formatBytes(sub.totalBytes)}")
                    }
                    if (!sub.updatedAt.isNullOrBlank()) {
                        append(" • ${sub.updatedAt}")
                    }
                }
                Text(
                    text = meta,
                    fontFamily = MonoFamily,
                    fontSize = 10.5.sp,
                    color = if (sub.lastError != null) colors.danger else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                if (sub.usedBytes != null && sub.totalBytes != null && sub.totalBytes > 0L) {
                    Spacer(Modifier.height(5.dp))
                    val ratio = (sub.usedBytes.toFloat() / sub.totalBytes.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (ratio >= 0.9f) colors.warn else colors.accent,
                        trackColor = colors.item,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                }
            }
            IconButton(onClick = onRefresh, enabled = !updating, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = colors.text1, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить", tint = colors.danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ServerNodeRow(
    node: ServerNode,
    selected: Boolean,
    connectedHere: Boolean,
    favorite: Boolean,
    testing: Boolean,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalRelayColors.current
    FrostedNested(
        radius = 8.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        selected = selected,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = Formatters.countryFlagEmoji(node.countryCode),
                fontSize = 24.sp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = Formatters.cleanNodeName(node.name, node.countryCode),
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = colors.text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (connectedHere) {
                        FrostedChip(text = "LIVE", accented = true)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FrostedChip(text = Formatters.protocolChip(node))
                    Text(
                        text = "${node.server}:${node.port}",
                        fontFamily = MonoFamily,
                        fontSize = 10.5.sp,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }

            val delayMs = node.delayMs
            val delayColor = when {
                delayMs == null -> colors.textMuted
                delayMs < 130 -> colors.pingOk
                delayMs < 260 -> colors.warn
                else -> colors.danger
            }
            Text(
                text = when {
                    delayMs != null -> "$delayMs ms"
                    testing -> "..."
                    else -> "—"
                },
                fontFamily = MonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = delayColor,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )

            IconButton(onClick = onToggleFav, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = if (favorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Избранное",
                    tint = if (favorite) colors.accent else colors.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Удалить",
                    tint = colors.textMuted,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun SmallGlassAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalRelayColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.control)
            .border(1.dp, colors.glassBorder, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = colors.accent)
        } else {
            Icon(icon, contentDescription = null, tint = colors.text1, modifier = Modifier.size(14.dp))
        }
        Text(label, fontFamily = GolosFamily, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.text1, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun SmallAccentAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalRelayColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(14.dp))
        Text(label, fontFamily = GolosFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.onAccent, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun AddImportDialog(
    onAddSubscription: (String, String) -> Unit,
    onImportRaw: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val clipboard = LocalClipboardManager.current
    var mode by remember { mutableStateOf(0) } // 0 = Subscription, 1 = Raw/URI/YAML/JSON
    var subName by remember { mutableStateOf("") }
    var subUrl by remember { mutableStateOf("") }
    var rawText by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            FrostedCard(radius = 18.dp, isModal = true, contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Добавить серверы",
                        fontFamily = UnboundedFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = colors.text1,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = colors.text2)
                    }
                }

                Spacer(Modifier.height(10.dp))
                FrostedPillSwitch(
                    options = listOf(0 to "Подписка URL", 1 to "URI / YAML / JSON / Base64"),
                    selected = mode,
                    onSelect = { mode = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))

                val tfColors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.input,
                    unfocusedContainerColor = colors.input,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.text1,
                    unfocusedTextColor = colors.text1,
                )

                if (mode == 0) {
                    OutlinedTextField(
                        value = subName,
                        onValueChange = { subName = it },
                        singleLine = true,
                        label = { Text("Название (необязательно)", fontFamily = GolosFamily, fontSize = 12.sp) },
                        shape = RoundedCornerShape(8.dp),
                        colors = tfColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = subUrl,
                        onValueChange = { subUrl = it },
                        singleLine = true,
                        label = { Text("Ссылка подписки (https://...)", fontFamily = GolosFamily, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = colors.textMuted) },
                        shape = RoundedCornerShape(8.dp),
                        colors = tfColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = { rawText = it },
                        minLines = 4,
                        maxLines = 8,
                        label = { Text("vless://, hy2://, trojan://, ss://, tuic://, wg://, YAML, JSON", fontFamily = GolosFamily, fontSize = 11.5.sp) },
                        shape = RoundedCornerShape(8.dp),
                        colors = tfColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) {
                                if (mode == 0) subUrl = clip.trim() else rawText = clip
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.control, contentColor = colors.text1),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Буфер", fontFamily = GolosFamily, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            if (mode == 0) onAddSubscription(subName, subUrl)
                            else onImportRaw(rawText)
                        },
                        enabled = if (mode == 0) subUrl.isNotBlank() else rawText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.weight(1.3f),
                    ) {
                        Text(if (mode == 0) "Подключить" else "Импортировать", fontFamily = GolosFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
