package com.remontyash.relay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remontyash.relay.R
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily

fun Modifier.bounceClickable(
    enabled: Boolean = true,
    scaleTarget: Float = 0.96f,
    haptic: Boolean = false,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleTarget else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 550f),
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
    radius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalRelayColors.current
    val shape = RoundedCornerShape(radius)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(colors.glassHighlight, colors.glassBorder, colors.glassBorder.copy(alpha = 0.25f))
    )
    val frostFill = Brush.verticalGradient(
        colors = listOf(
            colors.card1.copy(alpha = (colors.card1.alpha + 0.08f).coerceAtMost(0.95f)),
            colors.card1,
        )
    )
    Box(
        modifier = modifier
            .shadow(
                elevation = if (colors.dark) 18.dp else 10.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.35f),
            )
            .clip(shape)
            .background(frostFill)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .padding(contentPadding),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun FrostedNested(
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalRelayColors.current
    val shape = RoundedCornerShape(radius)
    val bgColor = if (selected) colors.rowSelected else colors.card2
    val borderBrush = if (selected) {
        Brush.verticalGradient(listOf(colors.accent.copy(alpha = 0.65f), colors.accent.copy(alpha = 0.25f)))
    } else {
        Brush.verticalGradient(listOf(colors.glassHighlight.copy(alpha = 0.55f), colors.glassBorder.copy(alpha = 0.35f)))
    }

    val clickableMod = if (onClick != null) {
        Modifier.bounceClickable(haptic = true, onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderBrush, shape)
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
        shape = RoundedCornerShape(999.dp),
        color = if (accented) colors.accentSoft else colors.chip,
        contentColor = if (accented) colors.accent else colors.chipFg,
    ) {
        Text(
            text = text,
            fontFamily = MonoFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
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
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.toggleOff,
        animationSpec = tween(180),
        label = "toggle_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "toggle_thumb",
    )

    Box(
        modifier = modifier
            .size(width = 44.dp, height = 26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .shadow(3.dp, CircleShape)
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
        fontSize = 10.5.sp,
        letterSpacing = 1.2.sp,
        color = colors.textMuted,
        modifier = modifier,
    )
}

@Composable
fun ShimmeringRemTitle(
    showMascot: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val transition = rememberInfiniteTransition(label = "rem_shimmer")
    val shift by transition.animateFloat(
        initialValue = -220f,
        targetValue = 420f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "rem_shift",
    )

    val gradientColors = listOf(
        Color(0xFF60A5FA),
        Color(0xFF38BDF8),
        Color(0xFF2DD4BF),
        Color(0xFF34D399),
        Color(0xFFA78BFA),
        Color(0xFFFB7185),
        Color(0xFF60A5FA),
    )
    val remBrush = Brush.linearGradient(
        colors = gradientColors,
        start = Offset(shift, 0f),
        end = Offset(shift + 240f, 36f),
    )

    Box(
        modifier = modifier.padding(top = if (showMascot) 54.dp else 4.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (showMascot) {
            Image(
                painter = painterResource(id = R.drawable.rem),
                contentDescription = "Рем",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(68.dp)
                    .offset(x = (-2).dp, y = (-23).dp),
            )
        }
        val titleText = buildAnnotatedString {
            withStyle(SpanStyle(brush = remBrush)) {
                append("Rem")
            }
            withStyle(SpanStyle(color = colors.text1)) {
                append("ontyash Relay")
            }
        }
        Text(
            text = titleText,
            style = TextStyle(
                fontFamily = UnboundedFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 21.sp,
                letterSpacing = (-0.7).sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 18-segment glowing latency meter combining Remontyash desktop DelayScale & Lumen's segmented latency bar.
 */
@Composable
fun LumenPingMeter(
    delayMs: Int?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val segments = 18
    val targetActive = if (delayMs == null || delayMs <= 0) 0f
    else (segments - delayMs / 22f).coerceIn(1f, segments.toFloat())
    val active by animateFloatAsState(
        targetValue = targetActive,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "ping_meter",
    )
    val endColor = when {
        delayMs == null -> Color(0xFF22D3EE)
        delayMs < 130 -> Color(0xFF22D3EE)
        delayMs < 260 -> colors.warn
        else -> colors.danger
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until segments) {
            val lit = (active - i).coerceIn(0f, 1f)
            val t = i.toFloat() / (segments - 1)
            val segColor = lerp(colors.accent, endColor, t)
            val fillColor = if (lit > 0.01f) {
                lerp(colors.item, segColor, lit)
            } else {
                colors.item
            }
            val isEdge = lit > 0.5f && i == (active.toInt() - 1).coerceAtLeast(0)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(fillColor)
                    .then(
                        if (isEdge) {
                            Modifier.border(
                                1.dp,
                                Color.White.copy(alpha = 0.55f),
                                RoundedCornerShape(3.dp),
                            )
                        } else {
                            Modifier
                        }
                    )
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
    val shape = RoundedCornerShape(26.dp)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(colors.glassHighlight, colors.glassBorder)
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(20.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f))
            .clip(shape)
            .background(colors.modal.copy(alpha = if (colors.dark) 0.82f else 0.88f))
            .border(BorderStroke(1.dp, borderBrush), shape)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val selected = item.id == selectedId
            val tileShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(tileShape)
                    .then(
                        if (selected) {
                            Modifier.background(
                                Brush.linearGradient(listOf(colors.accentDot, colors.accent))
                            )
                        } else {
                            Modifier
                        }
                    )
                    .bounceClickable(scaleTarget = 0.94f, haptic = true) { onSelect(item.id) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = if (selected) colors.onAccent else colors.text2,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        fontFamily = GolosFamily,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) colors.onAccent else colors.text2,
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
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.pillTrack)
            .border(1.dp, colors.glassBorder, RoundedCornerShape(999.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .then(
                        if (active) {
                            Modifier.background(
                                Brush.verticalGradient(listOf(colors.accentDot, colors.accent))
                            )
                        } else {
                            Modifier
                        }
                    )
                    .bounceClickable(scaleTarget = 0.95f) { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontFamily = GolosFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) colors.onAccent else colors.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
