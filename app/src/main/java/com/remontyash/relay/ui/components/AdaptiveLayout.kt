package com.remontyash.relay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.ui.haptics.HapticKind
import com.remontyash.relay.ui.theme.AstatMotion
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily

enum class AstatWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

val LocalAstatWidthClass = staticCompositionLocalOf { AstatWidthClass.COMPACT }

fun widthClassFor(widthDp: Dp): AstatWidthClass = when {
    widthDp < 600.dp -> AstatWidthClass.COMPACT
    widthDp < 840.dp -> AstatWidthClass.MEDIUM
    else -> AstatWidthClass.EXPANDED
}

@Composable
fun FrostedNavRail(
    items: List<NavBarItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val backdrop = LocalGlassBackdropState.current
    val radius = 24.dp
    val shape = remember { RoundedCornerShape(radius) }
    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    val shadowPath = remember { Path() }

    val veilBrush = remember(colors.glassTopVeil, colors.glassBottomVeil) {
        Brush.verticalGradient(listOf(colors.glassTopVeil, colors.glassBottomVeil))
    }
    val isDarkSurface = colors.bgBase.luminance() < 0.5f
    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)

    Column(
        modifier = modifier
            .width(78.dp)
            .fillMaxHeight()
            .onGloballyPositioned { posInRoot = it.positionInRoot() }
            .drawBehind {
                drawOutsideSoftShadow(
                    radiusPx = radius.toPx(),
                    shadowColor = colors.shadowOuter,
                    shadowPath = shadowPath,
                )
            }
            .clip(shape)
            .drawBehind {
                val canBlur = backdrop != null &&
                    backdrop.blurEnabled &&
                    backdrop.blurredLayer.size.width > 0 &&
                    backdrop.blurredLayer.size.height > 0
                if (canBlur) {
                    @Suppress("UNUSED_VARIABLE")
                    val clock = backdrop.animClock
                    @Suppress("UNUSED_VARIABLE")
                    val ripple = backdrop.rippleClock
                    @Suppress("UNUSED_VARIABLE")
                    val epoch = backdrop.themeEpoch
                    translate(
                        left = -posInRoot.x,
                        top = -posInRoot.y,
                    ) {
                        drawLayer(backdrop.blurredLayer)
                    }
                    drawRect(brush = veilBrush)
                } else {
                    drawRect(color = colors.card1)
                }
            }
            .liquidGlassBezel(
                radius = radius,
                specularTop = colors.specularTop,
                specularBottom = colors.specularBottom,
                borderColor = colors.glassBorder,
                dark = isDarkSurface,
            )
            .padding(horizontal = 7.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.accentSoft)
                .border(0.75.dp, colors.accent.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = AppBrand.NAME,
                fontFamily = MonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.8.sp,
                color = colors.accent,
            )
        }

        Spacer(Modifier.height(4.dp))

        val itemHeight = 56.dp
        val itemGap = 8.dp
        val tileShape = RoundedCornerShape(16.dp)
        LookaheadScope {
            Box(modifier = Modifier.fillMaxWidth()) {
                val capsuleY by animateDpAsState(
                    targetValue = (itemHeight + itemGap) * selectedIndex,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                    label = "rail_capsule_y",
                )
                Box(
                    modifier = Modifier
                        .offset(y = capsuleY)
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clip(tileShape)
                        .background(colors.accentSoft)
                        .border(0.75.dp, colors.accent.copy(alpha = 0.30f), tileShape),
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(itemGap),
                ) {
                    items.forEach { item ->
                        val selected = item.id == selectedId
                        val tileTint by animateColorAsState(
                            targetValue = if (selected) colors.accent else colors.text2,
                            animationSpec = AstatMotion.effectsFast(),
                            label = "rail_tile_tint",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.08f else 1f,
                            animationSpec = AstatMotion.spatialFast(),
                            label = "rail_icon_scale",
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(itemHeight)
                                .clip(tileShape)
                                .bounceClickable(scaleTarget = 0.95f, hapticKind = HapticKind.TICK) {
                                    onSelect(item.id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = tileTint,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = item.label,
                                    fontFamily = GolosFamily,
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = tileTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
