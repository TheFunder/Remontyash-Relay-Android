package com.remontyash.relay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily

fun Modifier.bounceClickable(
    enabled: Boolean = true,
    scaleTarget: Float = 0.97f,
    haptic: Boolean = false,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleTarget else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 550f),
        label = "bounce_scale",
    )
    val haptics = LocalHapticFeedback.current
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = {
                if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
}

@Composable
fun FrostedCard(
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    flutedRightAccent: Boolean = false,
    bottomCobaltLight: Boolean = false,
    connectedGlow: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalRelayColors.current
    val shape = remember(radius) { RoundedCornerShape(radius) }
    val rimBrush = remember(colors.specularTop, colors.glassBorder, colors.specularBottom, connectedGlow) {
        Brush.linearGradient(
            colors = listOf(
                colors.specularTop,
                colors.glassBorder,
                if (connectedGlow) colors.accent.copy(alpha = 0.52f) else colors.specularBottom,
            ),
        )
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.card1)
            .drawBehind {
                if (flutedRightAccent) {
                    val fluteStart = size.width * 0.46f
                    val fluteSpan = (size.width - fluteStart).coerceAtLeast(1f)
                    val pitch = 12.dp.toPx()
                    var x = fluteStart
                    while (x < size.width) {
                        val weight = ((x - fluteStart) / fluteSpan).coerceIn(0f, 1f)
                        drawLine(
                            color = colors.fluteHighlight.copy(alpha = (if (connectedGlow) 0.14f else 0.08f) * weight),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1.4.dp.toPx(),
                        )
                        x += pitch
                    }
                }
                if (bottomCobaltLight) {
                    val glowH = (size.height * 0.34f).coerceAtLeast(48f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                colors.cobalt.copy(alpha = if (connectedGlow) 0.24f else 0.13f),
                                colors.accent.copy(alpha = if (connectedGlow) 0.32f else 0.16f),
                            ),
                            startY = size.height - glowH,
                            endY = size.height,
                        ),
                    )
                }
            }
            .border(width = 1.dp, brush = rimBrush, shape = shape)
            .padding(contentPadding),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun FrostedNested(
    modifier: Modifier = Modifier,
    radius: Dp = 10.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalRelayColors.current
    val shape = remember(radius) { RoundedCornerShape(radius) }
    val bgColor = if (selected) colors.rowSelected else colors.card2
    val borderColor = if (selected) colors.accent.copy(alpha = 0.48f) else colors.glassBorder

    val clickableMod = if (onClick != null) {
        Modifier.bounceClickable(haptic = true, onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .then(clickableMod)
            .padding(contentPadding),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun FrostedChip(
    text: String,
    modifier: Modifier = Modifier,
    accented: Boolean = false,
) {
    val colors = LocalRelayColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = if (accented) colors.accentSoft else colors.chip,
        contentColor = if (accented) colors.accent else colors.chipFg,
        border = BorderStroke(
            1.dp,
            if (accented) colors.accent.copy(alpha = 0.28f) else colors.glassBorder,
        ),
    ) {
        Text(
            text = text,
            fontFamily = MonoFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
        )
    }
}

@Composable
fun FrostedToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val haptics = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.toggleOff,
        animationSpec = tween(160),
        label = "toggle_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 16.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "toggle_thumb",
    )

    Box(
        modifier = modifier
            .size(width = 40.dp, height = 24.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            )
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(18.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val colors = LocalRelayColors.current
    Text(
        text = text.uppercase(),
        fontFamily = MonoFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = colors.textMuted,
        modifier = modifier,
    )
}

@Composable
fun AstatHeaderTitle(
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    Row(
        modifier = modifier.padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = AppBrand.NAME,
            fontFamily = UnboundedFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            letterSpacing = (-0.5).sp,
            color = colors.text1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LumenPingMeter(
    delayMs: Int?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val segments = 14
    val targetActive = if (delayMs == null || delayMs <= 0) 0
    else (segments - delayMs / 26).coerceIn(1, segments)
    val segColor = when {
        delayMs == null -> colors.item
        delayMs < 130 -> colors.pingOk
        delayMs < 260 -> colors.warn
        else -> colors.danger
    }

    Row(
        modifier = modifier.fillMaxWidth().graphicsLayer(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until segments) {
            val active = i < targetActive
            val alpha = if (active) 0.55f + 0.45f * ((i + 1).toFloat() / segments) else 1f
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (active) segColor.copy(alpha = alpha) else colors.item)
            )
        }
    }
}

data class NavBarItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun FrostedBottomBar(
    items: List<NavBarItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val shape = remember { RoundedCornerShape(14.dp) }
    val rimBrush = remember(colors.specularTop, colors.glassBorder) {
        Brush.verticalGradient(listOf(colors.specularTop.copy(alpha = 0.45f), colors.glassBorder))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card1)
            .border(BorderStroke(1.dp, rimBrush), shape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val selected = item.id == selectedId
            val tileShape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(tileShape)
                    .then(
                        if (selected) {
                            Modifier
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent.copy(alpha = 0.34f), tileShape)
                        } else {
                            Modifier
                        }
                    )
                    .bounceClickable(scaleTarget = 0.96f, haptic = true) { onSelect(item.id) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = if (selected) colors.accent else colors.text2,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        fontFamily = GolosFamily,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.accent else colors.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun <T> FrostedPillSwitch(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val outerShape = remember { RoundedCornerShape(8.dp) }
    val innerShape = remember { RoundedCornerShape(6.dp) }
    Row(
        modifier = modifier
            .clip(outerShape)
            .background(colors.pillTrack)
            .border(1.dp, colors.glassBorder, outerShape)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .clip(innerShape)
                    .then(
                        if (active) {
                            Modifier
                                .background(colors.card2)
                                .border(1.dp, colors.glassBorder, innerShape)
                        } else {
                            Modifier
                        }
                    )
                    .bounceClickable(scaleTarget = 0.96f) { onSelect(value) }
                    .padding(horizontal = 11.dp, vertical = 5.5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontFamily = GolosFamily,
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) colors.text1 else colors.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
