package com.remontyash.relay.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.ui.theme.LocalFluteStrength
import com.remontyash.relay.ui.theme.LocalOpticalUiEnabled
import com.remontyash.relay.ui.theme.UnboundedFamily
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.graphics.drawscope.scale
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
    val opticalUi = LocalOpticalUiEnabled.current
    val fluteStrength = LocalFluteStrength.current
    val quality = LocalEffectiveGraphicsQuality.current
    val densityPx = LocalDensity.current.density
    val radius = 24.dp
    val shape = remember { RoundedCornerShape(radius) }
    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    val shadowPath = remember { Path() }

    val useFlutedAgsl = opticalUi &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        quality != GraphicsQuality.LITE &&
        backdrop != null && backdrop.blurEnabled
    val flutedShader = remember(useFlutedAgsl) {
        if (useFlutedAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(OpticalShaders.FLUTED_GLASS_AGSL) }.getOrNull()
        } else null
    }
    val flutedLayer = rememberGraphicsLayer()
    val flutedCache = remember(flutedShader) { FlutedEffectCache() }
    val badgeShape = remember { RoundedCornerShape(14.dp) }
    val tileShape = remember { RoundedCornerShape(16.dp) }

    val veilBrush = remember(colors.glassTopVeil, colors.glassBottomVeil) {
        Brush.verticalGradient(listOf(colors.glassTopVeil, colors.glassBottomVeil))
    }
    val isDarkSurface = colors.bgBase.luminance() < 0.5f
    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .width(if (opticalUi) 82.dp else 78.dp)
            .fillMaxHeight()
            .onGloballyPositioned {
                val next = it.positionInRoot()
                if (posInRoot != next) posInRoot = next
            }
            .drawBehind {
                drawOutsideSoftShadow(
                    radiusPx = radius.toPx(),
                    shadowColor = colors.shadowOuter,
                    shadowPath = shadowPath,
                )
            }
            .clip(shape)
            .drawBehind {
                val flutedActive = if (useFlutedAgsl && flutedShader != null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    backdrop.sourceLayer.size.width > 0 && backdrop.sourceLayer.size.height > 0
                ) {
                    flutedCache.drawFluted(
                        drawScope = this,
                        shader = flutedShader,
                        layer = flutedLayer,
                        backdrop = backdrop,
                        posInRoot = posInRoot,
                        radiusPx = radius.toPx(),
                        scale = densityPx,
                        pitchDp = 24f,
                        fluteStrength = fluteStrength,
                        disp = if (quality == GraphicsQuality.HIGH) 1f else 0f,
                        isDark = isDarkSurface,
                        tintOpacity = if (isDarkSurface) 0.34f else 0.22f,
                        lightX = -0.32f,
                        lightY = -0.56f,
                        accentMix = 0.20f,
                        accent = colors.accent,
                    )
                } else {
                    false
                }
                if (!flutedActive) {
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
                        val inv = 1f / backdrop.blurScale.coerceIn(0.25f, 1f)
                        translate(
                            left = -posInRoot.x,
                            top = -posInRoot.y,
                        ) {
                            scale(scaleX = inv, scaleY = inv, pivot = Offset.Zero) {
                                drawLayer(backdrop.blurredLayer)
                            }
                        }
                        drawRect(brush = veilBrush)
                    } else {
                        drawRect(color = colors.card1)
                    }
                }
            }
            .then(
                if (useFlutedAgsl && flutedShader != null) Modifier
                else Modifier.liquidGlassBezel(
                    radius = radius,
                    specularTop = colors.specularTop,
                    specularBottom = colors.specularBottom,
                    borderColor = colors.glassBorder,
                    dark = isDarkSurface,
                ),
            ),
    ) {
        val compactHeight = maxHeight < 420.dp
        val outerPadV = if (compactHeight) 8.dp else 12.dp
        val badgePadV = if (compactHeight) 5.dp else 8.dp
        val badgeHeightEst = if (compactHeight) 30.dp else 38.dp
        val sectionGap = if (compactHeight) 6.dp else 10.dp
        val itemGap = if (compactHeight) 4.dp else 8.dp
        val count = items.size.coerceAtLeast(1)
        val availForItems = (maxHeight - outerPadV * 2 - badgeHeightEst - sectionGap - itemGap * (count - 1))
        val itemHeight = (availForItems / count).coerceIn(38.dp, 56.dp)
        val iconSize = if (itemHeight < 48.dp) 18.dp else 20.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = 7.dp, vertical = outerPadV),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(sectionGap),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(badgeShape)
                    .background(if (opticalUi) Color.White.copy(alpha = if (isDarkSurface) 0.08f else 0.55f) else colors.accentSoft)
                    .border(0.75.dp, if (opticalUi) Color.White.copy(alpha = if (isDarkSurface) 0.18f else 0.45f) else colors.accent.copy(alpha = 0.24f), badgeShape)
                    .padding(vertical = badgePadV),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (opticalUi) "a" else AppBrand.NAME,
                    fontFamily = if (opticalUi) UnboundedFamily else MonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (opticalUi) (if (compactHeight) 14.sp else 15.5.sp) else 10.sp,
                    letterSpacing = if (opticalUi) 0.sp else 0.8.sp,
                    color = if (opticalUi) colors.text1 else colors.accent,
                )
            }

            LookaheadScope {
                Box(modifier = Modifier.fillMaxWidth()) {
                    val capsuleY by animateDpAsState(
                        targetValue = (itemHeight + itemGap) * selectedIndex,
                        animationSpec = spring(dampingRatio = if (opticalUi) 0.92f else 0.72f, stiffness = 400f),
                        label = "rail_capsule_y",
                    )
                    Box(
                        modifier = Modifier
                            .offset(y = capsuleY)
                            .fillMaxWidth()
                            .height(itemHeight)
                            .clip(tileShape)
                            .background(if (opticalUi) Color.White.copy(alpha = if (isDarkSurface) 0.12f else 0.82f) else colors.accentSoft)
                            .border(0.75.dp, if (opticalUi) Color.White.copy(alpha = if (isDarkSurface) 0.22f else 0.65f) else colors.accent.copy(alpha = 0.30f), tileShape),
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(itemGap),
                    ) {
                        items.forEach { item ->
                            val selected = item.id == selectedId
                            val tileTint by animateColorAsState(
                                targetValue = when {
                                    opticalUi && selected -> colors.text1
                                    opticalUi -> colors.text2.copy(alpha = 0.80f)
                                    selected -> colors.accent
                                    else -> colors.text2
                                },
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
                                            .size(iconSize)
                                            .graphicsLayer {
                                                scaleX = iconScale
                                                scaleY = iconScale
                                            },
                                    )
                                    Spacer(Modifier.height(if (compactHeight) 1.5.dp else 3.dp))
                                    Text(
                                        text = item.label,
                                        fontFamily = GolosFamily,
                                        fontSize = if (compactHeight) 9.sp else 9.5.sp,
                                        lineHeight = if (compactHeight) 10.sp else 11.sp,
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
}
