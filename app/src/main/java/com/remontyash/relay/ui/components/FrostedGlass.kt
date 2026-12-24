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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.ui.haptics.HapticKind
import com.remontyash.relay.ui.haptics.LocalAstatHaptics
import com.remontyash.relay.ui.theme.AstatMotion
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily
import com.remontyash.relay.ui.theme.UnboundedFamily

fun Modifier.bounceClickable(
    enabled: Boolean = true,
    scaleTarget: Float = 0.97f,
    haptic: Boolean = false,
    hapticKind: HapticKind? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleTarget else 1f,
        animationSpec = AstatMotion.spatialFast(),
        label = "bounce_scale",
    )
    val haptics = LocalAstatHaptics.current
    val view = LocalView.current
    val effectiveKind = hapticKind ?: if (haptic) HapticKind.TAP else HapticKind.NONE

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
                haptics.perform(effectiveKind, view)
                onClick()
            },
        )
}

private val SHADOW_SPREADS_DP = floatArrayOf(1.5f, 4.5f, 9f)
private val SHADOW_Y_OFFSETS_DP = floatArrayOf(1.5f, 3f, 6f)
private val SHADOW_ALPHAS = floatArrayOf(0.40f, 0.24f, 0.12f)

internal fun DrawScope.drawOutsideSoftShadow(
    radiusPx: Float,
    shadowColor: Color,
    shadowPath: Path,
) {
    if (shadowColor.alpha <= 0.005f) return
    shadowPath.reset()
    shadowPath.addRoundRect(
        RoundRect(
            rect = Rect(Offset.Zero, size),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
        ),
    )
    clipPath(shadowPath, clipOp = ClipOp.Difference) {
        val baseAlpha = shadowColor.alpha
        for (i in SHADOW_SPREADS_DP.indices) {
            val s = SHADOW_SPREADS_DP[i].dp.toPx()
            val dy = SHADOW_Y_OFFSETS_DP[i].dp.toPx()
            val r = radiusPx + s
            drawRoundRect(
                color = shadowColor.copy(alpha = baseAlpha * SHADOW_ALPHAS[i]),
                topLeft = Offset(-s, -s + dy),
                size = Size(size.width + s * 2f, size.height + s * 2f),
                cornerRadius = CornerRadius(r, r),
            )
        }
    }
}

/**
 * Caches the snapshot RenderEffect and last recorded GraphicsLayer inputs for fluted glass
 * so we never re-allocate JNI RenderEffects or re-record GPU layers when inputs are unchanged.
 */
internal class FlutedEffectCache {
    private var w = -1f
    private var h = -1f
    private var radius = -1f
    private var scale = -1f
    private var pitchDp = -1f
    private var fluteStrength = -1f
    private var disp = -1f
    private var dark = -1f
    private var tint = -1f
    private var lx = -99f
    private var ly = -99f
    private var accentMix = -1f
    private var ar = -1f
    private var ag = -1f
    private var ab = -1f

    private var recClock = Float.NaN
    private var recEpoch = -1
    private var recPosX = Float.NaN
    private var recPosY = Float.NaN
    private var recW = -1
    private var recH = -1

    private var shaderFailed = false

    fun drawFluted(
        drawScope: DrawScope,
        shader: RuntimeShader,
        layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
        backdrop: GlassBackdropState,
        posInRoot: Offset,
        radiusPx: Float,
        scale: Float,
        pitchDp: Float,
        fluteStrength: Float,
        disp: Float,
        isDark: Boolean,
        tintOpacity: Float,
        lightX: Float,
        lightY: Float,
        accentMix: Float,
        accent: Color,
    ): Boolean {
        if (shaderFailed || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val clock = backdrop.animClock
        val epoch = backdrop.themeEpoch
        val width = drawScope.size.width
        val height = drawScope.size.height
        val szW = width.toInt()
        val szH = height.toInt()
        if (szW <= 1 || szH <= 1) return false

        val darkF = if (isDark) 1f else 0f
        val uniformsChanged = width != w || height != h || radiusPx != radius ||
            scale != this.scale || pitchDp != this.pitchDp || fluteStrength != this.fluteStrength ||
            disp != this.disp || darkF != dark || tintOpacity != tint ||
            lightX != lx || lightY != ly || accentMix != this.accentMix ||
            accent.red != ar || accent.green != ag || accent.blue != ab

        if (uniformsChanged) {
            val ok = runCatching {
                shader.setFloatUniform("uRes", width, height)
                shader.setFloatUniform("uRadius", radiusPx)
                shader.setFloatUniform("uScale", scale)
                shader.setFloatUniform("uPitchDp", pitchDp)
                shader.setFloatUniform("uFluteStrength", fluteStrength)
                shader.setFloatUniform("uDispersion", disp)
                shader.setFloatUniform("uDark", darkF)
                shader.setFloatUniform("uTintOpacity", tintOpacity)
                shader.setFloatUniform("uLightDir", lightX, lightY)
                shader.setFloatUniform("uAccentMix", accentMix)
                shader.setFloatUniform("uAccent", accent.red, accent.green, accent.blue)
                layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "uInput").asComposeRenderEffect()
            }.isSuccess
            if (!ok) {
                shaderFailed = true
                layer.renderEffect = null
                return false
            }
            w = width; h = height; radius = radiusPx; this.scale = scale; this.pitchDp = pitchDp
            this.fluteStrength = fluteStrength; this.disp = disp; dark = darkF; tint = tintOpacity
            lx = lightX; ly = lightY; this.accentMix = accentMix
            ar = accent.red; ag = accent.green; ab = accent.blue
        }

        val needsRecord = uniformsChanged || clock != recClock || epoch != recEpoch ||
            posInRoot.x != recPosX || posInRoot.y != recPosY || szW != recW || szH != recH
        with(drawScope) {
            if (needsRecord) {
                layer.record(IntSize(szW, szH)) {
                    translate(left = -posInRoot.x, top = -posInRoot.y) {
                        drawLayer(backdrop.sourceLayer)
                    }
                }
                recClock = clock; recEpoch = epoch
                recPosX = posInRoot.x; recPosY = posInRoot.y
                recW = szW; recH = szH
            }
            drawLayer(layer)
        }
        return true
    }
}

@Composable
fun FrostedCard(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    connectedGlow: Boolean = false,
    isModal: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalRelayColors.current
    val backdrop = LocalGlassBackdropState.current
    val opticalUi = LocalOpticalUiEnabled.current
    val fluteStrength = LocalFluteStrength.current
    val quality = LocalEffectiveGraphicsQuality.current
    val tilt = LocalTiltSpecularState.current
    val densityPx = LocalDensity.current.density
    val shape = remember(radius) { RoundedCornerShape(radius) }
    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    val shadowPath = remember { Path() }

    val useFlutedAgsl = opticalUi && !isModal &&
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

    val bottomRimTarget = if (connectedGlow) {
        colors.accent.copy(alpha = 0.26f)
    } else {
        colors.specularBottom
    }
    val bottomRim by animateColorAsState(
        targetValue = bottomRimTarget,
        animationSpec = AstatMotion.effectsDefault(),
        label = "card_rim_bottom",
    )
    val isDarkSurface = colors.bgBase.luminance() < 0.5f

    val veilBrush = remember(colors.glassTopVeil, colors.glassBottomVeil) {
        Brush.verticalGradient(listOf(colors.glassTopVeil, colors.glassBottomVeil))
    }

    val fallbackBrush = remember(colors.modal, colors.card1, isModal) {
        if (isModal) {
            Brush.verticalGradient(listOf(colors.modal, colors.modal))
        } else {
            Brush.verticalGradient(
                listOf(
                    colors.card1,
                    colors.card1.copy(alpha = (colors.card1.alpha + 0.06f).coerceAtMost(0.95f)),
                ),
            )
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (!isModal) {
                    val next = coords.positionInRoot()
                    if (posInRoot != next) posInRoot = next
                }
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
                        pitchDp = 28f,
                        fluteStrength = fluteStrength,
                        disp = if (quality == GraphicsQuality.HIGH) 1f else 0f,
                        isDark = isDarkSurface,
                        tintOpacity = if (isDarkSurface) 0.33f else 0.18f,
                        lightX = tilt?.tiltX ?: -0.32f,
                        lightY = tilt?.tiltY ?: -0.56f,
                        accentMix = if (connectedGlow) 0.40f else 0.15f,
                        accent = colors.accent,
                    )
                } else {
                    false
                }
                if (!flutedActive) {
                    val canBlur = !isModal &&
                        backdrop != null &&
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
                        translate(left = -posInRoot.x, top = -posInRoot.y) {
                            scale(scaleX = inv, scaleY = inv, pivot = Offset.Zero) {
                                drawLayer(backdrop.blurredLayer)
                            }
                        }
                        drawRect(brush = veilBrush)
                    } else {
                        drawRect(brush = fallbackBrush)
                    }
                }
            }
            .then(
                if (useFlutedAgsl && flutedShader != null) {
                    Modifier
                } else {
                    Modifier.liquidGlassBezel(
                        radius = radius,
                        specularTop = colors.specularTop,
                        specularBottom = bottomRim,
                        borderColor = colors.glassBorder,
                        dark = isDarkSurface,
                        accentGlow = connectedGlow,
                        accentColor = colors.accent,
                        isModal = isModal,
                    )
                },
            )
            .padding(contentPadding),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun FrostedNested(
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalRelayColors.current
    val shape = remember(radius) { RoundedCornerShape(radius) }
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.rowSelected else colors.card2,
        animationSpec = AstatMotion.effectsFast(),
        label = "nested_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.40f) else colors.glassBorder,
        animationSpec = AstatMotion.effectsFast(),
        label = "nested_border",
    )

    val clickableMod = if (onClick != null) {
        Modifier.bounceClickable(hapticKind = HapticKind.TAP, onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(0.75.dp, borderColor, shape)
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
    val bg by animateColorAsState(
        targetValue = if (accented) colors.accentSoft else colors.chip,
        animationSpec = AstatMotion.effectsFast(),
        label = "chip_bg",
    )
    val fg by animateColorAsState(
        targetValue = if (accented) colors.accent else colors.chipFg,
        animationSpec = AstatMotion.effectsFast(),
        label = "chip_fg",
    )
    val border by animateColorAsState(
        targetValue = if (accented) colors.accent.copy(alpha = 0.28f) else colors.glassBorder,
        animationSpec = AstatMotion.effectsFast(),
        label = "chip_border",
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = bg,
        contentColor = fg,
        border = BorderStroke(0.75.dp, border),
    ) {
        Text(
            text = text,
            fontFamily = MonoFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
        )
    }
}

@Composable
fun FrostedToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalRelayColors.current
    val haptics = LocalAstatHaptics.current
    val view = LocalView.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.toggleOff,
        animationSpec = AstatMotion.effectsFast(),
        label = "toggle_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 16.dp else 0.dp,
        animationSpec = AstatMotion.spatialFast(),
        label = "toggle_thumb",
    )
    val visualAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.45f,
        animationSpec = AstatMotion.effectsFast(),
        label = "toggle_alpha",
    )

    Box(
        modifier = modifier
            .size(width = 40.dp, height = 24.dp)
            .graphicsLayer { alpha = visualAlpha }
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = {
                    val next = !checked
                    haptics.toggle(next, view)
                    onCheckedChange(next)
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
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = colors.text2.copy(alpha = 0.9f),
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
            val targetSegCol = if (active) segColor.copy(alpha = alpha) else colors.item
            val animatedSegCol by animateColorAsState(
                targetValue = targetSegCol,
                animationSpec = AstatMotion.effectsDefault(),
                label = "ping_seg_$i",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(animatedSegCol)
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
    val tileShape = remember { RoundedCornerShape(16.dp) }

    val veilBrush = remember(colors.glassTopVeil, colors.glassBottomVeil) {
        Brush.verticalGradient(listOf(colors.glassTopVeil, colors.glassBottomVeil))
    }
    val isDarkSurface = colors.bgBase.luminance() < 0.5f
    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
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
                        translate(left = -posInRoot.x, top = -posInRoot.y) {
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
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        LookaheadScope {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val gap = 4.dp
                val count = items.size.coerceAtLeast(1)
                val slotWidth = ((maxWidth - gap * (count - 1)) / count).coerceAtLeast(0.dp)
                val capsuleOffset by animateDpAsState(
                    targetValue = (slotWidth + gap) * selectedIndex,
                    animationSpec = spring(dampingRatio = if (opticalUi) 0.92f else 0.72f, stiffness = 400f),
                    label = "nav_capsule_x",
                )
                Box(
                    modifier = Modifier
                        .offset(x = capsuleOffset)
                        .size(width = slotWidth, height = 42.dp)
                        .clip(tileShape)
                        .background(if (opticalUi) Color.White.copy(alpha = if (isDarkSurface) 0.14f else 0.72f) else colors.accentSoft)
                        .border(
                            0.75.dp,
                            if (opticalUi) Color.White.copy(alpha = if (isDarkSurface) 0.24f else 0.55f) else colors.accent.copy(alpha = 0.30f),
                            tileShape,
                        ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically,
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
                            label = "nav_tile_tint",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.08f else 1f,
                            animationSpec = AstatMotion.spatialFast(),
                            label = "nav_icon_scale",
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(tileShape)
                                .bounceClickable(scaleTarget = 0.96f, hapticKind = HapticKind.TICK) { onSelect(item.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = tileTint,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                )
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = item.label,
                                    fontFamily = GolosFamily,
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = tileTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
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
    if (LocalOpticalUiEnabled.current) {
        LiquidCrystalSwitch(
            options = options,
            selected = selected,
            onSelect = onSelect,
            modifier = modifier,
            height = 34.dp,
            fontSizeSp = 11.2f,
            equalWidth = false,
        )
        return
    }
    val colors = LocalRelayColors.current
    val outerShape = remember { RoundedCornerShape(14.dp) }
    val innerShape = remember { RoundedCornerShape(11.dp) }
    Row(
        modifier = modifier
            .clip(outerShape)
            .background(colors.pillTrack)
            .border(0.75.dp, colors.glassBorder, outerShape)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            val activeBg by animateColorAsState(
                targetValue = if (active) colors.control else Color.Transparent,
                animationSpec = AstatMotion.effectsFast(),
                label = "pill_bg",
            )
            val activeBorder by animateColorAsState(
                targetValue = if (active) colors.glassBorder else Color.Transparent,
                animationSpec = AstatMotion.effectsFast(),
                label = "pill_border",
            )
            val textColor by animateColorAsState(
                targetValue = if (active) colors.text1 else colors.text2,
                animationSpec = AstatMotion.effectsFast(),
                label = "pill_text",
            )
            Box(
                modifier = Modifier
                    .widthIn(max = 220.dp)
                    .clip(innerShape)
                    .background(activeBg)
                    .border(0.75.dp, activeBorder, innerShape)
                    .bounceClickable(scaleTarget = 0.96f, hapticKind = HapticKind.TICK) { onSelect(value) }
                    .padding(horizontal = 11.dp, vertical = 5.5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontFamily = GolosFamily,
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
