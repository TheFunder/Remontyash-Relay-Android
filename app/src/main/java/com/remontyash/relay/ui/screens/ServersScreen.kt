package com.remontyash.relay.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remontyash.relay.core.ErrorHumanizer
import com.remontyash.relay.core.ErrorKind
import com.remontyash.relay.data.ConnectionState
import com.remontyash.relay.data.Formatters
import com.remontyash.relay.data.ProxyChain
import com.remontyash.relay.data.ServerNode
import com.remontyash.relay.data.StoredRelayState
import com.remontyash.relay.data.Subscription
import com.remontyash.relay.ui.components.AstatWidthClass
import com.remontyash.relay.ui.components.FrostedCard
import com.remontyash.relay.ui.components.FrostedChip
import com.remontyash.relay.ui.components.FrostedNested
import com.remontyash.relay.ui.components.FrostedPillSwitch
import com.remontyash.relay.ui.components.LocalAstatWidthClass
import com.remontyash.relay.ui.components.PredictiveBackDialogContainer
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
import com.remontyash.relay.vpn.RelayRuntimeState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ServerSortMode(val label: String) {
    PING("Пинг"),
    NAME("Имя"),
    PROTOCOL("Протокол"),
}

private data class ServerConnSlice(
    val connectionState: ConnectionState,
    val activeNodeId: String?,
    val activeProxyName: String,
)

@Composable
fun ServersScreen(
    stored: StoredRelayState,
    runtimeFlow: StateFlow<RelayRuntimeState>,
    updatingSubs: Boolean,
    testingDelays: Boolean,
    compactList: Boolean = stored.settings.compactServerList,
    nodeIdToProxyName: Map<String, String> = emptyMap(),
    onSelectServer: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteServer: (String) -> Unit,
    onAddSubscription: (String, String) -> Unit,
    onImportRaw: (String) -> Unit,
    onRefreshSub: (String) -> Unit,
    onRefreshAllSubs: () -> Unit,
    onDeleteSub: (String) -> Unit,
    onTestAllDelays: () -> Unit,
    onToggleCompactList: (Boolean) -> Unit = {},
    onConnectFastest: () -> Unit = {},
    onAddProxyChain: (name: String, entryNodeId: String, exitNodeId: String) -> Boolean = { _, _, _ -> false },
    onDeleteProxyChain: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val widthClass = LocalAstatWidthClass.current
    val haptics = LocalAstatHaptics.current
    val columns = if (widthClass == AstatWidthClass.COMPACT) 1 else 2
    val bottomInset = if (widthClass == AstatWidthClass.COMPACT) 108.dp else 24.dp

    val initialConn = remember(runtimeFlow) {
        val v = runtimeFlow.value
        ServerConnSlice(v.connectionState, v.activeNodeId, v.activeProxyName)
    }
    val runtimeConn by remember(runtimeFlow) {
        runtimeFlow.map { ServerConnSlice(it.connectionState, it.activeNodeId, it.activeProxyName) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialConn)

    val liveNodeId = remember(runtimeConn, nodeIdToProxyName) {
        if (runtimeConn.connectionState != ConnectionState.Connected) null
        else runtimeConn.activeNodeId ?: nodeIdToProxyName.entries.firstOrNull { it.value == runtimeConn.activeProxyName }?.key
    }

    var search by rememberSaveable { mutableStateOf("") }
    var activeGroup by rememberSaveable { mutableStateOf("Все") }
    var sortModeName by rememberSaveable { mutableStateOf(ServerSortMode.PING.name) }
    val sortMode = remember(sortModeName) {
        runCatching { ServerSortMode.valueOf(sortModeName) }.getOrDefault(ServerSortMode.PING)
    }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var showChainDialog by rememberSaveable { mutableStateOf(false) }
    var chainsExpanded by rememberSaveable { mutableStateOf(true) }
    var pendingDeleteSub by remember { mutableStateOf<Subscription?>(null) }
    var pendingDeleteNode by remember { mutableStateOf<ServerNode?>(null) }
    var pendingDeleteChain by remember { mutableStateOf<ProxyChain?>(null) }
    val nodesById = remember(stored.nodes) { stored.nodes.associateBy { it.id } }

    val favIds = remember(stored.settings.favoriteServerIds) {
        stored.settings.favoriteServerIds.toSet()
    }

    val fastestNode = remember(stored.nodes) {
        stored.nodes.filter { (it.delayMs ?: 0) > 0 }.minByOrNull { it.delayMs ?: Int.MAX_VALUE }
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

    val filtered = remember(stored.nodes, safeGroup, query, favIds, sortMode) {
        val base = stored.nodes.filter { node ->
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
        when (sortMode) {
            ServerSortMode.PING -> base.sortedWith(
                compareBy<ServerNode> { node ->
                    val d = node.delayMs
                    if (d != null && d > 0) d else Int.MAX_VALUE
                }.thenBy { Formatters.cleanNodeName(it.name, it.countryCode).lowercase() },
            )
            ServerSortMode.NAME -> base.sortedBy {
                Formatters.cleanNodeName(it.name, it.countryCode).lowercase()
            }
            ServerSortMode.PROTOCOL -> base.sortedWith(
                compareBy<ServerNode> { Formatters.protocolChip(it) }
                    .thenBy { Formatters.cleanNodeName(it.name, it.countryCode).lowercase() },
            )
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(columns) }) {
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
                            text = "Серверов: ${stored.nodes.size} · Подписок: ${stored.subscriptions.size}",
                            fontFamily = MonoFamily,
                            fontSize = 11.sp,
                            color = colors.textMuted,
                            maxLines = 1,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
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
                        SmallGlassAction(
                            icon = if (compactList) Icons.Default.ViewAgenda else Icons.Default.ViewStream,
                            label = if (compactList) "Компактно" else "Удобно",
                            busy = false,
                            enabled = true,
                            onClick = { onToggleCompactList(!compactList) },
                        )
                        SmallAccentAction(
                            icon = Icons.Default.Add,
                            label = "Добавить",
                            onClick = { showAddDialog = true },
                        )
                    }
                }
            }

            if (stored.nodes.size >= 2 || stored.settings.proxyChains.isNotEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    FrostedCard(
                        radius = 24.dp,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.animateContentSize(AstatMotion.spatialDefault()),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hub,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            SectionLabel(
                                text = "Цепочки (${stored.settings.proxyChains.size})",
                                modifier = Modifier.weight(1f),
                            )
                            if (stored.nodes.size >= 2) {
                                SmallGlassAction(
                                    icon = Icons.Default.Add,
                                    label = "Цепочка",
                                    busy = false,
                                    enabled = true,
                                    onClick = { showChainDialog = true },
                                )
                            }
                            if (stored.settings.proxyChains.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        chainsExpanded = !chainsExpanded
                                    },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        imageVector = if (chainsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (chainsExpanded) "Свернуть" else "Развернуть",
                                        tint = colors.text2,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        if (stored.settings.proxyChains.isEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Многошаговый маршрут «Вход → Выход» через два разных сервера.",
                                fontFamily = GolosFamily,
                                fontSize = 12.sp,
                                color = colors.textMuted,
                            )
                        } else if (chainsExpanded) {
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                stored.settings.proxyChains.forEach { chain ->
                                    val entry = nodesById[chain.entryNodeId]
                                    val exit = nodesById[chain.exitNodeId]
                                    FrostedNested(
                                        radius = 14.dp,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = chain.name.ifBlank { "Цепочка" },
                                                    fontFamily = GolosFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp,
                                                    color = colors.text1,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Text(
                                                        text = entry?.let { Formatters.cleanNodeName(it.name, it.countryCode) } ?: "Удалён",
                                                        fontFamily = MonoFamily,
                                                        fontSize = 10.5.sp,
                                                        color = if (entry != null) colors.text2 else colors.danger,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                        contentDescription = null,
                                                        tint = colors.accent,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = exit?.let { Formatters.cleanNodeName(it.name, it.countryCode) } ?: "Удалён",
                                                        fontFamily = MonoFamily,
                                                        fontSize = 10.5.sp,
                                                        color = if (exit != null) colors.text2 else colors.danger,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    haptics.tap()
                                                    pendingDeleteChain = chain
                                                },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Удалить цепочку",
                                                    tint = colors.danger,
                                                    modifier = Modifier.size(17.dp),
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

            if (stored.subscriptions.isNotEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                        SectionLabel("Подписки")
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            stored.subscriptions.forEach { sub ->
                                SubscriptionItemRow(
                                    sub = sub,
                                    updating = updatingSubs,
                                    onRefresh = { onRefreshSub(sub.id) },
                                    onDelete = { pendingDeleteSub = sub },
                                )
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(columns) }) {
                FrostedCard(radius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                "Поиск сервера, хоста, протокола...",
                                fontFamily = GolosFamily,
                                fontSize = 13.sp,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = {
                                    haptics.tick()
                                    search = ""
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

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FrostedPillSwitch(
                            options = ServerSortMode.entries.map { it to it.label },
                            selected = sortMode,
                            onSelect = { sortModeName = it.name },
                        )
                        if (fastestNode != null) {
                            val shape = RoundedCornerShape(12.dp)
                            Row(
                                modifier = Modifier
                                    .clip(shape)
                                    .background(colors.accentSoft)
                                    .border(0.75.dp, colors.accent.copy(alpha = 0.35f), shape)
                                    .bounceClickable(scaleTarget = 0.96f, hapticKind = HapticKind.TAP) {
                                        onConnectFastest()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Самый быстрый · ${fastestNode.delayMs} ms",
                                    fontFamily = GolosFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = colors.accent,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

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
                item(span = { GridItemSpan(columns) }) {
                    val hasSubError = stored.subscriptions.firstOrNull { !it.lastError.isNullOrBlank() }?.lastError
                    when {
                        stored.nodes.isEmpty() && hasSubError != null -> {
                            val err = ErrorHumanizer.humanize(hasSubError)
                            StatusStateCard(
                                title = err.title,
                                message = err.message,
                                kind = err.kind,
                                detail = err.detail,
                                primaryActionLabel = "Обновить подписку",
                                onPrimaryAction = onRefreshAllSubs,
                                secondaryActionLabel = "Добавить вручную",
                                onSecondaryAction = { showAddDialog = true },
                            )
                        }
                        stored.nodes.isEmpty() -> {
                            StatusStateCard(
                                title = "Серверов пока нет",
                                message = "Нажмите «Добавить», чтобы вставить подписку или ссылку сервера (VLESS, Hysteria2, Trojan, SS, TUIC, WG).",
                                kind = ErrorKind.EMPTY,
                                icon = Icons.Default.Dns,
                                primaryActionLabel = "Добавить сервер",
                                onPrimaryAction = { showAddDialog = true },
                            )
                        }
                        else -> {
                            StatusStateCard(
                                title = "Ничего не найдено",
                                message = "По текущему запросу или группе подходящих серверов нет.",
                                kind = ErrorKind.EMPTY,
                                icon = Icons.Default.SearchOff,
                                primaryActionLabel = "Сбросить фильтры",
                                onPrimaryAction = {
                                    search = ""
                                    activeGroup = "Все"
                                },
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { node ->
                    val isSelected = stored.settings.selectedServerId == node.id
                    val isConnectedHere = liveNodeId != null && liveNodeId == node.id
                    val isFav = node.id in favIds
                    ServerNodeRow(
                        node = node,
                        selected = isSelected,
                        connectedHere = isConnectedHere,
                        favorite = isFav,
                        testing = testingDelays,
                        compact = compactList,
                        modifier = Modifier.animateItem(
                            fadeInSpec = AstatMotion.effectsDefault(),
                            placementSpec = AstatMotion.spatialDefault(),
                            fadeOutSpec = AstatMotion.effectsFast(),
                        ),
                        onClick = { onSelectServer(node.id) },
                        onToggleFav = { onToggleFavorite(node.id) },
                        onDelete = { pendingDeleteNode = node },
                    )
                }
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

    pendingDeleteSub?.let { sub ->
        ConfirmDeleteDialog(
            title = "Удалить подписку?",
            message = "Подписка «${sub.name.ifBlank { "Подписка" }}» и все связанные с ней серверы (${sub.nodeCount}) будут удалены.",
            onConfirm = {
                onDeleteSub(sub.id)
                pendingDeleteSub = null
            },
            onDismiss = { pendingDeleteSub = null },
        )
    }

    pendingDeleteNode?.let { node ->
        ConfirmDeleteDialog(
            title = "Удалить сервер?",
            message = "Сервер «${Formatters.cleanNodeName(node.name, node.countryCode)}» будет удалён из списка.",
            onConfirm = {
                onDeleteServer(node.id)
                pendingDeleteNode = null
            },
            onDismiss = { pendingDeleteNode = null },
        )
    }

    pendingDeleteChain?.let { chain ->
        ConfirmDeleteDialog(
            title = "Удалить цепочку?",
            message = "Цепочка «${chain.name.ifBlank { "Цепочка" }}» будет удалена.",
            onConfirm = {
                onDeleteProxyChain(chain.id)
                pendingDeleteChain = null
            },
            onDismiss = { pendingDeleteChain = null },
        )
    }

    if (showChainDialog) {
        AddChainDialog(
            nodes = stored.nodes,
            onCreate = { name, entryId, exitId ->
                val ok = onAddProxyChain(name, entryId, exitId)
                if (ok) showChainDialog = false
                ok
            },
            onDismiss = { showChainDialog = false },
        )
    }
}

private fun formatExpiryBadge(expireTs: Long?): Pair<String, Int>? {
    if (expireTs == null || expireTs <= 0L) return null
    val epochMs = if (expireTs > 1_000_000_000_000L) expireTs else expireTs * 1000L
    val nowMs = System.currentTimeMillis()
    val diffDays = ((epochMs - nowMs) / 86_400_000L).toInt()
    return when {
        epochMs <= nowMs -> "Истекла" to 2
        diffDays <= 7 -> {
            val label = if (diffDays == 0) "Истекает сегодня" else "Осталось ${diffDays}д"
            label to 1
        }
        else -> {
            val formatted = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(epochMs))
            "До $formatted" to 0
        }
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
    val haptics = LocalAstatHaptics.current
    val view = LocalView.current
    val errInfo = sub.lastError?.let { ErrorHumanizer.humanize(it) }

    FrostedNested(radius = 14.dp, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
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
                    val expiry = remember(sub.expireTs) { formatExpiryBadge(sub.expireTs) }
                    if (expiry != null) {
                        val (label, severity) = expiry
                        val expColor = when (severity) {
                            2 -> colors.danger
                            1 -> colors.warn
                            else -> colors.text2
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(expColor.copy(alpha = 0.14f))
                                .border(0.75.dp, expColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = label,
                                fontFamily = MonoFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = expColor,
                                maxLines = 1,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
                if (errInfo != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = errInfo.message,
                        fontFamily = GolosFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        color = colors.danger,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    val meta = buildString {
                        append("Серверов: ${sub.nodeCount}")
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
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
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
            IconButton(
                onClick = {
                    haptics.tap(view)
                    onRefresh()
                },
                enabled = !updating,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Обновить подписку", tint = colors.text1, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = {
                    haptics.tap(view)
                    onDelete()
                },
                modifier = Modifier.size(34.dp),
            ) {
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
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val haptics = LocalAstatHaptics.current
    val view = LocalView.current
    val favScale by animateFloatAsState(
        targetValue = if (favorite) 1.14f else 1f,
        animationSpec = AstatMotion.spatialExpressive(),
        label = "fav_scale",
    )

    FrostedNested(
        modifier = modifier,
        radius = if (compact) 15.dp else 20.dp,
        contentPadding = if (compact) {
            PaddingValues(horizontal = 11.dp, vertical = 7.dp)
        } else {
            PaddingValues(horizontal = 14.dp, vertical = 12.dp)
        },
        selected = selected,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
        ) {
            Text(
                text = Formatters.countryFlagEmoji(node.countryCode),
                fontSize = if (compact) 19.sp else 24.sp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = Formatters.cleanNodeName(node.name, node.countryCode),
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (compact) 12.5.sp else 13.5.sp,
                        color = colors.text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (connectedHere) {
                        FrostedChip(text = "LIVE", accented = true)
                    }
                    if (node.insecure) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.warn.copy(alpha = 0.16f))
                                .border(0.75.dp, colors.warn.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Небезопасный TLS",
                                tint = colors.warn,
                                modifier = Modifier.size(10.dp),
                            )
                            Text(
                                text = "TLS",
                                fontFamily = MonoFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.warn,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (!compact) {
                    Spacer(Modifier.height(4.dp))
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
                } else {
                    Text(
                        text = Formatters.protocolChip(node),
                        fontFamily = MonoFamily,
                        fontSize = 9.5.sp,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val delayMs = node.delayMs
            val delayColor = when {
                com.remontyash.relay.ui.theme.LocalOpticalUiEnabled.current -> colors.text2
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

            IconButton(
                onClick = {
                    haptics.favorite(!favorite, view)
                    onToggleFav()
                },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = if (favorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Избранное",
                    tint = if (favorite) colors.accent else colors.textMuted,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            scaleX = favScale
                            scaleY = favScale
                        },
                )
            }
            IconButton(
                onClick = {
                    haptics.tap(view)
                    onDelete()
                },
                modifier = Modifier.size(30.dp),
            ) {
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
    icon: ImageVector,
    label: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(colors.control)
            .border(0.75.dp, colors.glassBorder, shape)
            .bounceClickable(enabled = enabled, scaleTarget = 0.96f, hapticKind = HapticKind.TAP, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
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
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(colors.accent)
            .bounceClickable(scaleTarget = 0.96f, hapticKind = HapticKind.TAP, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(14.dp))
        Text(label, fontFamily = GolosFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.onAccent, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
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
                .padding(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            PredictiveBackDialogContainer(onDismiss = onDismiss) {
                FrostedCard(
                    modifier = Modifier.widthIn(max = 420.dp),
                    radius = 24.dp,
                    isModal = true,
                    contentPadding = PaddingValues(18.dp),
                ) {
                Text(
                    text = title,
                    fontFamily = UnboundedFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = colors.text1,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    fontFamily = GolosFamily,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.text2,
                )
                Spacer(Modifier.height(16.dp))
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
                            haptics.tap()
                            onConfirm()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Удалить", fontFamily = GolosFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun AddImportDialog(
    onAddSubscription: (String, String) -> Unit,
    onImportRaw: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val haptics = LocalAstatHaptics.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(0) }
    var subName by rememberSaveable { mutableStateOf("") }
    var subUrl by rememberSaveable { mutableStateOf("") }
    var rawText by rememberSaveable { mutableStateOf("") }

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
                modifier = Modifier
                    .widthIn(max = 540.dp)
                    .heightIn(max = 620.dp),
                radius = 24.dp,
                isModal = true,
                contentPadding = PaddingValues(18.dp),
            ) {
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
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
                            shape = RoundedCornerShape(14.dp),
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
                            shape = RoundedCornerShape(14.dp),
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
                            shape = RoundedCornerShape(14.dp),
                            colors = tfColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                haptics.tap()
                                scope.launch {
                                    val clip = clipboard.getClipEntry()
                                        ?.clipData
                                        ?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)
                                        ?.text
                                        ?.toString()
                                        .orEmpty()
                                    if (clip.isNotBlank()) {
                                        if (mode == 0) subUrl = clip.trim() else rawText = clip
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.control, contentColor = colors.text1),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Буфер", fontFamily = GolosFamily, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                haptics.tap()
                                if (mode == 0) onAddSubscription(subName, subUrl)
                                else onImportRaw(rawText)
                            },
                            enabled = if (mode == 0) subUrl.isNotBlank() else rawText.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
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
    }
}

@Composable
private fun AddChainDialog(
    nodes: List<ServerNode>,
    onCreate: (name: String, entryNodeId: String, exitNodeId: String) -> Boolean,
    onDismiss: () -> Unit,
) {
    val colors = LocalRelayColors.current
    val haptics = LocalAstatHaptics.current
    var chainName by rememberSaveable { mutableStateOf("") }
    var entryId by rememberSaveable { mutableStateOf(nodes.firstOrNull()?.id.orEmpty()) }
    var exitId by rememberSaveable { mutableStateOf(nodes.firstOrNull { it.id != entryId }?.id.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val safeEntryId = if (nodes.any { it.id == entryId }) entryId else nodes.firstOrNull()?.id.orEmpty()
    val exitOptions = remember(nodes, safeEntryId) { nodes.filter { it.id != safeEntryId } }
    val safeExitId = if (exitOptions.any { it.id == exitId }) exitId else exitOptions.firstOrNull()?.id.orEmpty()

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
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .heightIn(max = 620.dp),
                    radius = 24.dp,
                    isModal = true,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Новая цепочка",
                            fontFamily = UnboundedFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = colors.text1,
                        )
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
                        OutlinedTextField(
                            value = chainName,
                            onValueChange = {
                                chainName = it
                                errorText = null
                            },
                            singleLine = true,
                            label = { Text("Название цепочки", fontFamily = GolosFamily, fontSize = 12.sp) },
                            placeholder = { Text("Например: Мост EU → US", fontSize = 12.sp, color = colors.textMuted) },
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
                        SectionLabel("Вход (первый шаг)")
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            nodes.take(12).forEach { node ->
                                val selected = node.id == safeEntryId
                                FrostedNested(
                                    radius = 12.dp,
                                    selected = selected,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    onClick = {
                                        entryId = node.id
                                        if (exitId == node.id) {
                                            exitId = nodes.firstOrNull { it.id != node.id }?.id.orEmpty()
                                        }
                                        errorText = null
                                    },
                                ) {
                                    Text(
                                        text = "${Formatters.countryFlagEmoji(node.countryCode)} ${Formatters.cleanNodeName(node.name, node.countryCode)}",
                                        fontFamily = GolosFamily,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = colors.text1,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        SectionLabel("Выход (конечный сервер)")
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            exitOptions.take(12).forEach { node ->
                                val selected = node.id == safeExitId
                                FrostedNested(
                                    radius = 12.dp,
                                    selected = selected,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    onClick = {
                                        exitId = node.id
                                        errorText = null
                                    },
                                ) {
                                    Text(
                                        text = "${Formatters.countryFlagEmoji(node.countryCode)} ${Formatters.cleanNodeName(node.name, node.countryCode)}",
                                        fontFamily = GolosFamily,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = colors.text1,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        errorText?.let {
                            Text(it, fontFamily = GolosFamily, fontSize = 11.5.sp, color = colors.danger)
                        }
                        Spacer(Modifier.height(4.dp))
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
                                enabled = safeEntryId.isNotBlank() && safeExitId.isNotBlank() && safeEntryId != safeExitId,
                                onClick = {
                                    haptics.tap()
                                    val entryName = nodes.firstOrNull { it.id == safeEntryId }
                                        ?.let { Formatters.cleanNodeName(it.name, it.countryCode) } ?: "Вход"
                                    val exitName = nodes.firstOrNull { it.id == safeExitId }
                                        ?.let { Formatters.cleanNodeName(it.name, it.countryCode) } ?: "Выход"
                                    val finalName = chainName.trim().ifBlank { "$entryName → $exitName" }
                                    if (!onCreate(finalName, safeEntryId, safeExitId)) {
                                        errorText = "Не удалось создать цепочку (проверьте выбранные серверы)"
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                modifier = Modifier.weight(1.2f),
                            ) {
                                Text("Создать", fontFamily = GolosFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
