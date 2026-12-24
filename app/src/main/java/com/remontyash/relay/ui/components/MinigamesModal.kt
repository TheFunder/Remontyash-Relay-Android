package com.remontyash.relay.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.remontyash.relay.data.MinigameRecords
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.random.Random

enum class MinigameTab(val label: String) {
    BLAST("Блок Бласт"),
    SNAKE("Змейка"),
    CALC("Калькулятор"),
}

@Composable
fun MinigamesModal(
    initialTab: MinigameTab = MinigameTab.BLAST,
    records: MinigameRecords,
    onRecords: (MinigameRecords) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalRelayColors.current
    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    var blockScrollForDrag by remember { mutableStateOf(false) }

    LaunchedEffect(tab) {
        if (tab != MinigameTab.BLAST) blockScrollForDrag = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 14.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            FrostedCard(
                modifier = Modifier.fillMaxWidth(),
                radius = 24.dp,
                isModal = true,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(
                    modifier = Modifier.verticalScroll(
                        state = rememberScrollState(),
                        enabled = !blockScrollForDrag,
                    ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Мини-игры и инструменты",
                                fontFamily = UnboundedFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = colors.text1,
                            )
                            Text(
                                text = "FUN EDITION",
                                fontFamily = MonoFamily,
                                fontSize = 10.sp,
                                letterSpacing = 1.2.sp,
                                color = colors.textMuted,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = colors.text2)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    FrostedPillSwitch(
                        options = MinigameTab.entries.map { it to it.label },
                        selected = tab,
                        onSelect = { tab = it },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(14.dp))

                    when (tab) {
                        MinigameTab.BLAST -> BlockBlastGame(
                            records = records,
                            onRecords = onRecords,
                            onDragStateChange = { blockScrollForDrag = it },
                        )
                        MinigameTab.SNAKE -> SnakeGame(records, onRecords)
                        MinigameTab.CALC -> CalculatorTool()
                    }
                }
            }
        }
    }
}

private val BB_SHAPES = listOf(
    listOf(0 to 0),
    listOf(0 to 0, 0 to 1),
    listOf(0 to 0, 1 to 0),
    listOf(0 to 0, 0 to 1, 0 to 2),
    listOf(0 to 0, 1 to 0, 2 to 0),
    listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3),
    listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0),
    listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1),
    listOf(0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2, 2 to 0, 2 to 1, 2 to 2),
    listOf(0 to 0, 1 to 0, 1 to 1),
    listOf(0 to 0, 0 to 1, 1 to 0),
    listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1),
    listOf(0 to 1, 1 to 1, 2 to 1, 2 to 0),
    listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1),
    listOf(0 to 0, 0 to 1, 1 to 1, 1 to 2),
    listOf(0 to 1, 0 to 2, 1 to 0, 1 to 1),
)

private val BB_COLORS = listOf(
    Color(0xFF10B981),
    Color(0xFF38BDF8),
    Color(0xFFA78BFA),
    Color(0xFFFBBF24),
    Color(0xFFF472B6),
    Color(0xFF34D399),
)

private data class BlastPiece(val cells: List<Pair<Int, Int>>, val colorIdx: Int)

private class BlastParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val size: Float,
    val color: Color,
    var alpha: Float = 1f,
    var rotation: Float = 0f,
    val vRot: Float = 0f,
)

private class BlastPopup(
    val id: Long,
    val title: String,
    val pointsText: String,
    val color: Color,
    val x: Float,
    val y: Float,
    var elapsedSec: Float = 0f,
    val durationSec: Float = 0.86f,
)

private fun randomPiece(): BlastPiece = BlastPiece(
    cells = BB_SHAPES[Random.nextInt(BB_SHAPES.size)],
    colorIdx = Random.nextInt(BB_COLORS.size),
)

private fun canPlacePiece(grid: Array<IntArray>, piece: BlastPiece, r0: Int, c0: Int): Boolean {
    for ((dr, dc) in piece.cells) {
        val r = r0 + dr
        val c = c0 + dc
        if (r !in 0..7 || c !in 0..7) return false
        if (grid[r][c] >= 0) return false
    }
    return true
}

private fun hasAnyMove(grid: Array<IntArray>, tray: List<BlastPiece?>): Boolean {
    for (p in tray) {
        if (p == null) continue
        for (r in 0..7) {
            for (c in 0..7) {
                if (canPlacePiece(grid, p, r, c)) return true
            }
        }
    }
    return false
}

private fun resolveBoardSnap(
    grid: Array<IntArray>,
    piece: BlastPiece,
    floatTopLeftRoot: Offset,
    boardPos: Offset,
    cellPx: Float,
    stepPx: Float,
): Pair<Pair<Int, Int>?, Pair<Int, Int>?> {
    if (cellPx <= 0f || stepPx <= 0f) return null to null
    val rows = piece.cells.maxOf { it.first } + 1
    val cols = piece.cells.maxOf { it.second } + 1
    val fracR = (floatTopLeftRoot.y - boardPos.y) / stepPx
    val fracC = (floatTopLeftRoot.x - boardPos.x) / stepPx
    val rawR = fracR.roundToInt()
    val rawC = fracC.roundToInt()

    val nearBoard = fracR in -0.85f..(8f - rows + 0.85f) &&
        fracC in -0.85f..(8f - cols + 0.85f)

    if (!nearBoard) {
        val overlapsAny = piece.cells.any { (dr, dc) -> (rawR + dr) in 0..7 && (rawC + dc) in 0..7 }
        return null to (if (overlapsAny) (rawR to rawC) else null)
    }

    if (canPlacePiece(grid, piece, rawR, rawC)) {
        return (rawR to rawC) to null
    }

    var bestR = Int.MIN_VALUE
    var bestC = Int.MIN_VALUE
    var bestDist2 = Float.MAX_VALUE
    val maxDist2 = 0.72f * 0.72f
    for (dr in -1..1) {
        for (dc in -1..1) {
            val candR = rawR + dr
            val candC = rawC + dc
            if (!canPlacePiece(grid, piece, candR, candC)) continue
            val dR = candR - fracR
            val dC = candC - fracC
            val d2 = dR * dR + dC * dC
            if (d2 <= maxDist2 && d2 < bestDist2) {
                bestDist2 = d2
                bestR = candR
                bestC = candC
            }
        }
    }
    if (bestR != Int.MIN_VALUE) {
        return (bestR to bestC) to null
    }

    val overlapsAny = piece.cells.any { (dr, dc) -> (rawR + dr) in 0..7 && (rawC + dc) in 0..7 }
    return null to (if (overlapsAny) (rawR to rawC) else null)
}

@Composable
private fun BlockBlastGame(
    records: MinigameRecords,
    onRecords: (MinigameRecords) -> Unit,
    onDragStateChange: (Boolean) -> Unit = {},
) {
    val colors = LocalRelayColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    var grid by remember { mutableStateOf(Array(8) { IntArray(8) { -1 } }) }
    var tray by remember { mutableStateOf<List<BlastPiece?>>(listOf(randomPiece(), randomPiece(), randomPiece())) }
    var trayGeneration by remember { mutableIntStateOf(0) }
    var selectedSlot by remember { mutableStateOf<Int?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var comboStreak by remember { mutableIntStateOf(0) }
    var gameOver by remember { mutableStateOf(false) }

    // Geometry in root dialog coordinates for exact drag & drop + particle alignment
    var rootPos by remember { mutableStateOf(Offset.Zero) }
    var boardPos by remember { mutableStateOf(Offset.Zero) }
    var boardSize by remember { mutableStateOf(IntSize.Zero) }
    val slotPositions = remember { mutableStateListOf(Offset.Zero, Offset.Zero, Offset.Zero) }

    // Drag state
    var dragSlot by remember { mutableStateOf<Int?>(null) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    val dragScale = remember { Animatable(0.6f) }

    // Particle & floating combo popup state driven at display refresh rate (120Hz)
    val particles = remember { mutableStateListOf<BlastParticle>() }
    val popups = remember { mutableStateListOf<BlastPopup>() }
    var fxSeq by remember { mutableIntStateOf(0) }
    var fxTick by remember { mutableLongStateOf(0L) }
    var nextPopupId by remember { mutableLongStateOf(1L) }

    val gapPx = with(density) { 4.dp.toPx() }
    val liftPx = with(density) { 78.dp.toPx() }
    val cellPx = if (boardSize.width > 0) ((boardSize.width - 7f * gapPx) / 8f).coerceAtLeast(1f) else 0f
    val stepPx = cellPx + gapPx

    DisposableEffect(Unit) {
        onDispose { onDragStateChange(false) }
    }

    LaunchedEffect(dragSlot) {
        onDragStateChange(dragSlot != null)
        if (dragSlot != null) {
            dragScale.snapTo(0.62f)
            dragScale.animateTo(
                1.0f,
                spring(dampingRatio = 0.72f, stiffness = 560f),
            )
        }
    }

    LaunchedEffect(fxSeq) {
        if (particles.isEmpty() && popups.isEmpty()) return@LaunchedEffect
        var lastNanos = 0L
        while (particles.isNotEmpty() || popups.isNotEmpty()) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0.008f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                lastNanos = now

                for (i in particles.indices.reversed()) {
                    val p = particles[i]
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.vy += 940f * dt
                    p.vx *= (1f - 1.6f * dt).coerceAtLeast(0.85f)
                    p.rotation += p.vRot * dt
                    p.alpha -= 1.48f * dt
                    if (p.alpha <= 0.02f) {
                        particles.removeAt(i)
                    }
                }

                for (i in popups.indices.reversed()) {
                    val pop = popups[i]
                    pop.elapsedSec += dt
                    if (pop.elapsedSec >= pop.durationSec) {
                        popups.removeAt(i)
                    }
                }

                fxTick = now
            }
        }
    }

    fun reset() {
        grid = Array(8) { IntArray(8) { -1 } }
        tray = listOf(randomPiece(), randomPiece(), randomPiece())
        trayGeneration += 1
        selectedSlot = null
        dragSlot = null
        score = 0
        comboStreak = 0
        gameOver = false
        particles.clear()
        popups.clear()
        onDragStateChange(false)
    }

    fun placePiece(slot: Int, r0: Int, c0: Int): Boolean {
        val piece = tray[slot] ?: return false
        if (gameOver || !canPlacePiece(grid, piece, r0, c0)) return false

        val next = Array(8) { r -> grid[r].clone() }
        for ((dr, dc) in piece.cells) {
            next[r0 + dr][c0 + dc] = piece.colorIdx
        }

        val fullRows = BooleanArray(8) { r -> (0..7).all { c -> next[r][c] >= 0 } }
        val fullCols = BooleanArray(8) { c -> (0..7).all { r -> next[r][c] >= 0 } }
        val lines = fullRows.count { it } + fullCols.count { it }

        val nextCombo = if (lines > 0) comboStreak + 1 else 0
        val gained = piece.cells.size + lines * lines * 10 * nextCombo.coerceAtLeast(1)

        if (lines > 0) {
            var sumX = 0f
            var sumY = 0f
            var clearedCount = 0
            val boardRelX = boardPos.x - rootPos.x
            val boardRelY = boardPos.y - rootPos.y

            for (r in 0..7) {
                for (c in 0..7) {
                    if (fullRows[r] || fullCols[c]) {
                        val colorIdx = next[r][c].coerceIn(0, BB_COLORS.lastIndex)
                        val baseColor = BB_COLORS[colorIdx]
                        if (cellPx > 0f) {
                            val cx = boardRelX + c * stepPx + cellPx / 2f
                            val cy = boardRelY + r * stepPx + cellPx / 2f
                            sumX += cx
                            sumY += cy
                            clearedCount += 1
                            repeat(4) {
                                val size = (cellPx * Random.nextFloat().coerceIn(0.18f, 0.34f)).coerceAtLeast(5f)
                                particles.add(
                                    BlastParticle(
                                        x = cx + (Random.nextFloat() - 0.5f) * cellPx * 0.5f,
                                        y = cy + (Random.nextFloat() - 0.5f) * cellPx * 0.5f,
                                        vx = (Random.nextFloat() - 0.5f) * 440f,
                                        vy = -90f - Random.nextFloat() * 280f,
                                        size = size,
                                        color = if (Random.nextBoolean()) baseColor else Color.White.copy(alpha = 0.92f),
                                        alpha = 1f,
                                        rotation = Random.nextFloat() * 360f,
                                        vRot = (Random.nextFloat() - 0.5f) * 520f,
                                    )
                                )
                            }
                        }
                        next[r][c] = -1
                    }
                }
            }

            if (clearedCount > 0) {
                val popupTitle = when {
                    lines >= 3 -> "MEGA x$lines!"
                    nextCombo >= 2 -> "COMBO x$nextCombo!"
                    lines == 2 -> "DOUBLE!"
                    else -> "CLEAR!"
                }
                val popupColor = when {
                    lines >= 3 || nextCombo >= 3 -> Color(0xFFFBBF24)
                    nextCombo >= 2 || lines == 2 -> Color(0xFF38BDF8)
                    else -> BB_COLORS[piece.colorIdx]
                }
                popups.add(
                    BlastPopup(
                        id = nextPopupId++,
                        title = popupTitle,
                        pointsText = "+$gained",
                        color = popupColor,
                        x = sumX / clearedCount,
                        y = (sumY / clearedCount).coerceAtLeast(cellPx * 1.4f),
                    )
                )
                fxSeq += 1
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }

        val nextScore = score + gained
        val nextTray = tray.toMutableList()
        nextTray[slot] = null
        val didRefill = nextTray.all { it == null }
        val refilled = if (didRefill) {
            listOf(randomPiece(), randomPiece(), randomPiece())
        } else {
            nextTray.toList()
        }

        grid = next
        tray = refilled
        if (didRefill) trayGeneration += 1
        score = nextScore
        comboStreak = nextCombo
        selectedSlot = refilled.indexOfFirst { it != null }.takeIf { it >= 0 }
        gameOver = !hasAnyMove(next, refilled)

        if (nextScore > records.blockBlastBest) {
            onRecords(records.copy(blockBlastBest = nextScore))
        }
        return true
    }

    val activeDragPiece = dragSlot?.let { tray.getOrNull(it) }
    val floatingTopLeftRoot = if (activeDragPiece != null && cellPx > 0f) {
        val rows = activeDragPiece.cells.maxOf { it.first } + 1
        val cols = activeDragPiece.cells.maxOf { it.second } + 1
        val pieceW = cols * cellPx + (cols - 1).coerceAtLeast(0) * gapPx
        val pieceH = rows * cellPx + (rows - 1).coerceAtLeast(0) * gapPx
        Offset(
            x = dragPointerRoot.x - pieceW / 2f,
            y = dragPointerRoot.y - liftPx - pieceH / 2f,
        )
    } else {
        Offset.Zero
    }

    val (validSnap, invalidSnap) = if (activeDragPiece != null && cellPx > 0f) {
        resolveBoardSnap(
            grid = grid,
            piece = activeDragPiece,
            floatTopLeftRoot = floatingTopLeftRoot,
            boardPos = boardPos,
            cellPx = cellPx,
            stepPx = stepPx,
        )
    } else {
        null to null
    }

    val ghostCells = remember(validSnap, activeDragPiece) {
        if (validSnap == null || activeDragPiece == null) {
            emptySet()
        } else {
            activeDragPiece.cells.mapTo(HashSet()) { (dr, dc) -> (validSnap.first + dr) to (validSnap.second + dc) }
        }
    }

    val invalidCells = remember(invalidSnap, activeDragPiece) {
        if (invalidSnap == null || activeDragPiece == null) {
            emptySet()
        } else {
            activeDragPiece.cells.mapNotNullTo(HashSet()) { (dr, dc) ->
                val r = invalidSnap.first + dr
                val c = invalidSnap.second + dc
                if (r in 0..7 && c in 0..7) r to c else null
            }
        }
    }

    val willClearRows = remember(grid, ghostCells) {
        if (ghostCells.isEmpty()) BooleanArray(8)
        else BooleanArray(8) { r -> (0..7).all { c -> grid[r][c] >= 0 || (r to c) in ghostCells } }
    }
    val willClearCols = remember(grid, ghostCells) {
        if (ghostCells.isEmpty()) BooleanArray(8)
        else BooleanArray(8) { c -> (0..7).all { r -> grid[r][c] >= 0 || (r to c) in ghostCells } }
    }

    val latestOnTapSlot by rememberUpdatedState<(Int) -> Unit> { idx ->
        if (!gameOver && tray.getOrNull(idx) != null) {
            selectedSlot = if (selectedSlot == idx) null else idx
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val latestOnStartDrag by rememberUpdatedState<(Int, Offset) -> Unit> { idx, rootPointer ->
        if (!gameOver && tray.getOrNull(idx) != null) {
            selectedSlot = idx
            dragSlot = idx
            dragPointerRoot = rootPointer
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val latestOnMoveDrag by rememberUpdatedState<(Offset) -> Unit> { rootPointer ->
        dragPointerRoot = rootPointer
    }
    val latestOnFinishDrag by rememberUpdatedState<() -> Unit> {
        val slot = dragSlot
        val snap = validSnap
        dragSlot = null
        if (slot != null && snap != null) {
            placePiece(slot, snap.first, snap.second)
        }
    }
    val latestOnCancelDrag by rememberUpdatedState<() -> Unit> {
        dragSlot = null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rootPos = it.positionInRoot() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Счёт: $score",
                        fontFamily = MonoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.text1,
                    )
                    if (comboStreak >= 2) {
                        FrostedChip(text = "COMBO x$comboStreak", accented = true)
                    }
                }
                FrostedChip(text = "Рекорд: ${max(records.blockBlastBest, score)}", accented = true)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.item)
                    .border(1.dp, colors.glassBorder, RoundedCornerShape(16.dp))
                    .padding(8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            boardPos = coords.positionInRoot()
                            boardSize = coords.size
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (r in 0..7) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (c in 0..7) {
                                val cell = grid[r][c]
                                val coord = r to c
                                val isGhost = coord in ghostCells
                                val isInvalid = coord in invalidCells
                                val isClearingLine = willClearRows[r] || willClearCols[c]
                                val previewColor = activeDragPiece?.let { BB_COLORS[it.colorIdx] } ?: colors.accent

                                val bgColor = when {
                                    isGhost -> previewColor.copy(alpha = 0.44f)
                                    cell >= 0 -> BB_COLORS[cell]
                                    isInvalid -> colors.danger.copy(alpha = 0.28f)
                                    isClearingLine -> previewColor.copy(alpha = 0.16f)
                                    else -> colors.card2
                                }
                                val borderColor = when {
                                    isGhost -> previewColor.copy(alpha = 0.95f)
                                    cell >= 0 && isClearingLine -> Color.White.copy(alpha = 0.85f)
                                    isInvalid -> colors.danger.copy(alpha = 0.72f)
                                    else -> Color.Transparent
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(bgColor)
                                        .then(
                                            if (borderColor != Color.Transparent) {
                                                Modifier.border(1.5.dp, borderColor, RoundedCornerShape(6.dp))
                                            } else if (cell >= 0) {
                                                Modifier.border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(6.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            enabled = selectedSlot != null && dragSlot == null && !gameOver,
                                        ) {
                                            selectedSlot?.let { placePiece(it, r, c) }
                                        }
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tray.forEachIndexed { idx, piece ->
                    val isSel = selectedSlot == idx && piece != null
                    val isBeingDragged = dragSlot == idx
                    val popScale = remember(idx) { Animatable(1f) }

                    LaunchedEffect(trayGeneration, piece != null) {
                        if (piece != null && trayGeneration > 0) {
                            popScale.snapTo(0.32f)
                            delay(idx * 45L)
                            popScale.animateTo(
                                1f,
                                spring(dampingRatio = 0.58f, stiffness = 480f),
                            )
                        } else {
                            popScale.snapTo(1f)
                        }
                    }

                    val slotScale by animateFloatAsState(
                        targetValue = when {
                            isBeingDragged -> 0.90f
                            isSel -> 1.03f
                            else -> 1f
                        },
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
                        label = "blast_slot_scale",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(76.dp)
                            .onGloballyPositioned { coords ->
                                slotPositions[idx] = coords.positionInRoot()
                            }
                            .graphicsLayer {
                                val s = slotScale * popScale.value
                                scaleX = s
                                scaleY = s
                                alpha = if (isBeingDragged) 0.16f else 1f
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSel) colors.accentSoft else colors.card2)
                            .border(
                                if (isSel) 1.5.dp else 1.dp,
                                if (isSel) colors.accent else colors.glassBorder,
                                RoundedCornerShape(14.dp),
                            )
                            .pointerInput(piece, gameOver) {
                                if (piece == null || gameOver) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startLocal = down.position
                                    var startedDrag = false
                                    var finished = false
                                    val touchSlop = viewConfiguration.touchSlop
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                change.consume()
                                                finished = true
                                                if (startedDrag) {
                                                    latestOnFinishDrag()
                                                } else {
                                                    latestOnTapSlot(idx)
                                                }
                                                break
                                            }
                                            val currentLocal = change.position
                                            if (!startedDrag && (currentLocal - startLocal).getDistance() > touchSlop * 0.4f) {
                                                startedDrag = true
                                                latestOnStartDrag(idx, slotPositions[idx] + currentLocal)
                                            }
                                            if (startedDrag) {
                                                change.consume()
                                                latestOnMoveDrag(slotPositions[idx] + currentLocal)
                                            }
                                        }
                                    } finally {
                                        if (startedDrag && !finished) {
                                            latestOnCancelDrag()
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (piece != null) {
                            PieceMiniPreview(piece)
                        } else {
                            Text("—", fontFamily = MonoFamily, fontSize = 12.sp, color = colors.textMuted)
                        }
                    }
                }
            }

            if (gameOver) {
                Button(
                    onClick = ::reset,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                ) {
                    Text("Нет ходов • Играть снова", fontFamily = GolosFamily, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    text = "Перетащите фигуру пальцем на поле (или нажмите на слот, затем на клетку).",
                    fontFamily = GolosFamily,
                    fontSize = 11.sp,
                    color = colors.textMuted,
                )
            }
        }

        // Particle burst overlay (non-interactive 120Hz Canvas)
        Canvas(modifier = Modifier.matchParentSize()) {
            val tick = fxTick
            if (tick >= 0L && particles.isNotEmpty()) {
                for (i in particles.indices) {
                    val p = particles[i]
                    val a = p.alpha.coerceIn(0f, 1f)
                    if (a <= 0.01f) continue
                    rotate(degrees = p.rotation, pivot = Offset(p.x, p.y)) {
                        drawRoundRect(
                            color = p.color.copy(alpha = a),
                            topLeft = Offset(p.x - p.size / 2f, p.y - p.size / 2f),
                            size = Size(p.size, p.size),
                            cornerRadius = CornerRadius(p.size * 0.28f, p.size * 0.28f),
                        )
                    }
                }
            }
        }

        // Floating combo & score popups
        val currentTick = fxTick
        if (currentTick >= 0L && popups.isNotEmpty()) {
            popups.forEach { pop ->
                val t = (pop.elapsedSec / pop.durationSec).coerceIn(0f, 1f)
                val risePx = with(density) { (48f * FastOutSlowInEasing.transform(t)).dp.toPx() }
                val scale = when {
                    t < 0.18f -> 0.65f + (t / 0.18f) * 0.5f
                    t < 0.35f -> 1.15f - ((t - 0.18f) / 0.17f) * 0.15f
                    else -> 1f
                }
                val alpha = when {
                    t < 0.12f -> t / 0.12f
                    t > 0.65f -> (1f - (t - 0.65f) / 0.35f).coerceIn(0f, 1f)
                    else -> 1f
                }
                Column(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (pop.x - with(density) { 64.dp.toPx() }).roundToInt(),
                                y = (pop.y - risePx - with(density) { 24.dp.toPx() }).roundToInt(),
                            )
                        }
                        .width(128.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = pop.title,
                        fontFamily = UnboundedFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = pop.color,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = pop.pointsText,
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // Floating dragged piece rendered directly above the board
        if (activeDragPiece != null && cellPx > 0f) {
            val cellDp = with(density) { cellPx.toDp() }
            val rows = activeDragPiece.cells.maxOf { it.first } + 1
            val cols = activeDragPiece.cells.maxOf { it.second } + 1
            val cellSet = activeDragPiece.cells.toSet()
            val relX = (floatingTopLeftRoot.x - rootPos.x).roundToInt()
            val relY = (floatingTopLeftRoot.y - rootPos.y).roundToInt()
            val pieceColor = BB_COLORS[activeDragPiece.colorIdx]

            Column(
                modifier = Modifier
                    .offset { IntOffset(relX, relY) }
                    .graphicsLayer {
                        scaleX = dragScale.value
                        scaleY = dragScale.value
                    },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (r in 0 until rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0 until cols) {
                            val on = (r to c) in cellSet
                            Box(
                                modifier = Modifier
                                    .size(cellDp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(
                                        if (on) {
                                            Modifier
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(pieceColor, pieceColor.copy(alpha = 0.84f))
                                                    )
                                                )
                                                .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PieceMiniPreview(piece: BlastPiece) {
    val rows = piece.cells.maxOf { it.first } + 1
    val cols = piece.cells.maxOf { it.second } + 1
    val cellSet = piece.cells.toSet()
    val cellSize = (44 / max(rows, cols)).coerceAtMost(13).dp
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (r in 0 until rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (c in 0 until cols) {
                    val on = (r to c) in cellSet
                    Box(
                        modifier = Modifier
                            .size(cellSize)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (on) BB_COLORS[piece.colorIdx] else Color.Transparent)
                    )
                }
            }
        }
    }
}

private enum class SnakeDir { UP, DOWN, LEFT, RIGHT }

@Composable
private fun SnakeGame(
    records: MinigameRecords,
    onRecords: (MinigameRecords) -> Unit,
) {
    val colors = LocalRelayColors.current
    val gridSize = 16

    fun randomFood(snake: List<Pair<Int, Int>>): Pair<Int, Int> {
        val taken = snake.toSet()
        repeat(200) {
            val pt = Random.nextInt(gridSize) to Random.nextInt(gridSize)
            if (pt !in taken) return pt
        }
        return 0 to 0
    }

    var snake by remember { mutableStateOf(listOf(8 to 8, 8 to 9, 8 to 10)) }
    var food by remember { mutableStateOf(3 to 4) }
    var dir by remember { mutableStateOf(SnakeDir.UP) }
    var queuedDir by remember { mutableStateOf(SnakeDir.UP) }
    var score by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }

    fun turn(next: SnakeDir) {
        val invalid = (dir == SnakeDir.UP && next == SnakeDir.DOWN) ||
            (dir == SnakeDir.DOWN && next == SnakeDir.UP) ||
            (dir == SnakeDir.LEFT && next == SnakeDir.RIGHT) ||
            (dir == SnakeDir.RIGHT && next == SnakeDir.LEFT)
        if (!invalid) {
            queuedDir = next
            if (!running && !gameOver) running = true
        }
    }

    fun reset() {
        val start = listOf(8 to 8, 8 to 9, 8 to 10)
        snake = start
        food = randomFood(start)
        dir = SnakeDir.UP
        queuedDir = SnakeDir.UP
        score = 0
        gameOver = false
        running = true
    }

    LaunchedEffect(running, score) {
        while (running && !gameOver) {
            val stepMs = (165L - (score / 10) * 4L).coerceAtLeast(75L)
            delay(stepMs)
            dir = queuedDir
            val (hx, hy) = snake.first()
            val (dx, dy) = when (dir) {
                SnakeDir.LEFT -> -1 to 0
                SnakeDir.RIGHT -> 1 to 0
                SnakeDir.UP -> 0 to -1
                SnakeDir.DOWN -> 0 to 1
            }
            val nx = hx + dx
            val ny = hy + dy
            if (nx !in 0 until gridSize || ny !in 0 until gridSize || (nx to ny) in snake) {
                running = false
                gameOver = true
                break
            }
            val nextSnake = buildList {
                add(nx to ny)
                addAll(snake)
            }
            if (nx == food.first && ny == food.second) {
                val ns = score + 10
                score = ns
                if (ns > records.snakeBest) {
                    onRecords(records.copy(snakeBest = ns))
                }
                snake = nextSnake
                food = randomFood(nextSnake)
            } else {
                snake = nextSnake.dropLast(1)
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Счёт: $score", fontFamily = MonoFamily, fontSize = 13.sp, color = colors.text1)
            FrostedChip(text = "Рекорд: ${max(records.snakeBest, score)}", accented = true)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.item)
                .pointerInput(Unit) {
                    var dragX = 0f
                    var dragY = 0f
                    detectDragGestures(
                        onDragStart = { dragX = 0f; dragY = 0f },
                        onDrag = { _, dragAmount ->
                            dragX += dragAmount.x
                            dragY += dragAmount.y
                            if (abs(dragX) > 28f || abs(dragY) > 28f) {
                                if (abs(dragX) > abs(dragY)) {
                                    turn(if (dragX > 0) SnakeDir.RIGHT else SnakeDir.LEFT)
                                } else {
                                    turn(if (dragY > 0) SnakeDir.DOWN else SnakeDir.UP)
                                }
                                dragX = 0f; dragY = 0f
                            }
                        },
                    )
                }
                .padding(6.dp),
        ) {
            val head = snake.first()
            val bodySet = remember(snake) { snake.toSet() }
            val cellIdleColor = Color.White.copy(alpha = 0.045f)
            val headColor = colors.accentDot
            val bodyColor = colors.accent
            val foodColor = colors.warn
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val gapPx = 2.dp.toPx()
                val cellW = (size.width - gapPx * (gridSize - 1)) / gridSize
                val cellH = (size.height - gapPx * (gridSize - 1)) / gridSize
                val corner = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
                val cellSize = androidx.compose.ui.geometry.Size(cellW, cellH)
                for (y in 0 until gridSize) {
                    val top = y * (cellH + gapPx)
                    for (x in 0 until gridSize) {
                        val pt = x to y
                        val bg = when {
                            pt == head -> headColor
                            pt in bodySet -> bodyColor
                            pt == food -> foodColor
                            else -> cellIdleColor
                        }
                        drawRoundRect(
                            color = bg,
                            topLeft = androidx.compose.ui.geometry.Offset(x * (cellW + gapPx), top),
                            size = cellSize,
                            cornerRadius = corner,
                        )
                    }
                }
            }

            if (!running) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (gameOver) "Game Over • $score" else "Змейка",
                            fontFamily = UnboundedFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = colors.text1,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { if (gameOver) reset() else running = true },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        ) {
                            Text(if (gameOver) "Играть снова" else "Начать", fontFamily = GolosFamily, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Touch D-Pad controls
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DPadButton(Icons.Default.KeyboardArrowUp, "Вверх") { turn(SnakeDir.UP) }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                DPadButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Влево") { turn(SnakeDir.LEFT) }
                DPadButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Вправо") { turn(SnakeDir.RIGHT) }
            }
            DPadButton(Icons.Default.KeyboardArrowDown, "Вниз") { turn(SnakeDir.DOWN) }
        }
    }
}

@Composable
private fun DPadButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    val colors = LocalRelayColors.current
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(colors.control)
            .border(1.dp, colors.glassBorder, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = colors.text1)
    }
}

private enum class CalcOp(val sym: String) { ADD("+"), SUB("−"), MUL("×"), DIV("÷") }

@Composable
private fun CalculatorTool() {
    val colors = LocalRelayColors.current
    var display by remember { mutableStateOf("0") }
    var history by remember { mutableStateOf("") }
    var acc by remember { mutableStateOf<Double?>(null) }
    var op by remember { mutableStateOf<CalcOp?>(null) }
    var resetNext by remember { mutableStateOf(false) }

    fun fmt(v: Double): String {
        if (!v.isFinite()) return "Ошибка"
        val rounded = (v * 1e9).roundToLong() / 1e9
        val s = rounded.toBigDecimal().stripTrailingZeros().toPlainString()
        return if (s == "-0") "0" else s
    }

    fun eval(a: Double, b: Double, o: CalcOp): Double? = when (o) {
        CalcOp.ADD -> a + b
        CalcOp.SUB -> a - b
        CalcOp.MUL -> a * b
        CalcOp.DIV -> if (b == 0.0) null else a / b
    }

    fun clear() {
        display = "0"; history = ""; acc = null; op = null; resetNext = false
    }

    fun digit(d: String) {
        display = if (resetNext || display == "0" || display == "Ошибка") {
            resetNext = false; d
        } else if (display.length < 16) display + d else display
    }

    fun dot() {
        display = if (resetNext || display == "Ошибка") {
            resetNext = false; "0."
        } else if (display.contains(".")) display else "$display."
    }

    fun backspace() {
        if (resetNext || display == "Ошибка") {
            display = "0"; resetNext = false; return
        }
        display = if (display.length <= 1) "0" else display.dropLast(1)
    }

    fun toggleSign() {
        display.toDoubleOrNull()?.let { display = fmt(-it) }
    }

    fun percent() {
        display.toDoubleOrNull()?.let { display = fmt(it / 100.0) }
    }

    fun applyOp(next: CalcOp) {
        val cur = display.toDoubleOrNull() ?: 0.0
        val prevAcc = acc
        val prevOp = op
        if (prevAcc != null && prevOp != null && !resetNext) {
            val res = eval(prevAcc, cur, prevOp)
            if (res == null) {
                display = "Ошибка"; acc = null; op = null; resetNext = true; return
            }
            acc = res
            display = fmt(res)
            history = "${fmt(res)} ${next.sym}"
        } else {
            val base = prevAcc ?: cur
            acc = base
            history = "${fmt(base)} ${next.sym}"
        }
        op = next
        resetNext = true
    }

    fun equals() {
        val cur = display.toDoubleOrNull() ?: 0.0
        val prevAcc = acc ?: return
        val curOp = op ?: return
        history = "${fmt(prevAcc)} ${curOp.sym} ${fmt(cur)} ="
        val res = eval(prevAcc, cur, curOp)
        display = if (res == null) "Ошибка" else fmt(res)
        acc = null
        op = null
        resetNext = true
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FrostedNested(radius = 16.dp, contentPadding = PaddingValues(14.dp)) {
            Text(
                text = history.ifBlank { " " },
                fontFamily = MonoFamily,
                fontSize = 11.5.sp,
                color = colors.textMuted,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 1,
            )
            Text(
                text = display,
                fontFamily = MonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                color = colors.text1,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val rows: List<List<Triple<String, Boolean, () -> Unit>>> = listOf(
            listOf(Triple("C", false, ::clear), Triple("⌫", false, ::backspace), Triple("%", false, ::percent), Triple("÷", false) { applyOp(CalcOp.DIV) }),
            listOf(Triple("7", false) { digit("7") }, Triple("8", false) { digit("8") }, Triple("9", false) { digit("9") }, Triple("×", false) { applyOp(CalcOp.MUL) }),
            listOf(Triple("4", false) { digit("4") }, Triple("5", false) { digit("5") }, Triple("6", false) { digit("6") }, Triple("−", false) { applyOp(CalcOp.SUB) }),
            listOf(Triple("1", false) { digit("1") }, Triple("2", false) { digit("2") }, Triple("3", false) { digit("3") }, Triple("+", false) { applyOp(CalcOp.ADD) }),
            listOf(Triple("+/-", false, ::toggleSign), Triple("0", false) { digit("0") }, Triple(".", false, ::dot), Triple("=", true, ::equals)),
        )

        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, isAccent, act) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isAccent) colors.accent else colors.control)
                            .border(1.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = act,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontFamily = MonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = if (isAccent) colors.onAccent else colors.text1,
                        )
                    }
                }
            }
        }
    }
}
