package com.remontyash.relay.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.ui.haptics.HapticKind
import com.remontyash.relay.ui.haptics.LocalAstatHaptics
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.UnboundedFamily
import kotlin.math.roundToInt

/** Subtle grounded text shadow over transparent fluted glass (disabled in Light Mode). */
fun clearGlassTextShadow(dark: Boolean): Shadow? =
    if (dark) Shadow(color = Color(0xB802040A), offset = Offset(0f, 1.2f), blurRadius = 5f) else null

/**
 * Vertical "drum-roll" numeric transition:
 * - value increased -> rolls smoothly bottom-to-top
 * - value decreased -> rolls smoothly top-to-bottom
 */
@Composable
fun RollingMetricText(
    numericValue: Float,
    displayText: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = displayText to numericValue,
        transitionSpec = {
            val goingUp = targetState.second >= initialState.second
            val enterDir = if (goingUp) 1 else -1
            val exitDir = -enterDir
            (slideInVertically(tween(300, easing = FastOutSlowInEasing)) { (it * 0.85f * enterDir).roundToInt() } +
                fadeIn(tween(240, easing = FastOutSlowInEasing))) togetherWith
                (slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { (it * 0.85f * exitDir).roundToInt() } +
                    fadeOut(tween(160))) using
                SizeTransform(clip = true)
        },
        modifier = modifier.clipToBounds(),
        contentKey = { it.first },
        label = "rolling_metric",
    ) { (text, _) ->
        Text(
            text = text,
            maxLines = 1,
            softWrap = false,
            style = style.copy(fontFeatureSettings = "tnum"),
        )
    }
}

/**
 * Caches RenderEffect snapshots and GraphicsLayer recordings for crystal lens surfaces
 * (segmented switch & ConnectOrb) so uniforms/effects aren't rebuilt on every frame.
 */
private class CrystalEffectCache {
    private var w = -1f
    private var h = -1f
    private var scale = -1f
    private var isOrb = -1f
    private var dark = -1f
    private var time = Float.NaN
    private var connectMix = -1f
    private var connectingPulse = -1f
    private var tCx = Float.NaN
    private var tCy = Float.NaN
    private var tHw = Float.NaN
    private var tHh = Float.NaN

    private var recClock = Float.NaN
    private var recEpoch = -1
    private var recPosX = Float.NaN
    private var recPosY = Float.NaN
    private var recW = -1
    private var recH = -1

    private var shaderFailed = false

    fun drawCrystal(
        drawScope: androidx.compose.ui.graphics.drawscope.DrawScope,
        shader: RuntimeShader,
        layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
        backdrop: GlassBackdropState,
        posInRoot: Offset,
        scale: Float,
        orb: Boolean,
        isDark: Boolean,
        thumbCx: Float,
        thumbCy: Float,
        thumbHw: Float,
        thumbHh: Float,
    ): Boolean {
        if (shaderFailed || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val clock = backdrop.animClock
        val epoch = backdrop.themeEpoch
        val width = drawScope.size.width
        val height = drawScope.size.height
        val szW = width.toInt()
        val szH = height.toInt()
        if (szW <= 1 || szH <= 1) return false
        val src = if (backdrop.blurredDeepLayer.size.width > 0 && backdrop.blurredDeepLayer.size.height > 0) {
            backdrop.blurredDeepLayer
        } else {
            backdrop.blurredLayer
        }
        if (src.size.width <= 0 || src.size.height <= 0) return false

        val orbF = if (orb) 1f else 0f
        val darkF = if (isDark) 1f else 0f
        val cMix = backdrop.connectBlend
        val cPulse = backdrop.connectingBlend
        // uTime only modulates the shader during Connecting sweep on the orb!
        val effectiveTime = if (orb && cPulse > 0.001f) clock else 0f

        val uniformsChanged = width != w || height != h || scale != this.scale ||
            orbF != isOrb || darkF != dark || effectiveTime != time ||
            cMix != connectMix || cPulse != connectingPulse ||
            thumbCx != tCx || thumbCy != tCy || thumbHw != tHw || thumbHh != tHh

        if (uniformsChanged) {
            val ok = runCatching {
                shader.setFloatUniform("uRes", width, height)
                shader.setFloatUniform("uScale", scale)
                shader.setFloatUniform("uIsOrb", orbF)
                shader.setFloatUniform("uDark", darkF)
                shader.setFloatUniform("uTime", effectiveTime)
                shader.setFloatUniform("uConnectMix", cMix)
                shader.setFloatUniform("uConnectingPulse", cPulse)
                shader.setFloatUniform("uThumb", thumbCx, thumbCy, thumbHw, thumbHh)
                layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "uInput").asComposeRenderEffect()
            }.isSuccess
            if (!ok) {
                shaderFailed = true
                layer.renderEffect = null
                return false
            }
            w = width; h = height; this.scale = scale; isOrb = orbF; dark = darkF
            time = effectiveTime; connectMix = cMix; connectingPulse = cPulse
            tCx = thumbCx; tCy = thumbCy; tHw = thumbHw; tHh = thumbHh
        }

        val needsRecord = uniformsChanged || clock != recClock || epoch != recEpoch ||
            posInRoot.x != recPosX || posInRoot.y != recPosY || szW != recW || szH != recH
        with(drawScope) {
            if (needsRecord) {
                val inv = 1f / backdrop.blurScale.coerceIn(0.25f, 1f)
                layer.record(IntSize(szW, szH)) {
                    translate(left = -posInRoot.x, top = -posInRoot.y) {
                        scale(scaleX = inv, scaleY = inv, pivot = Offset.Zero) {
                            drawLayer(src)
                        }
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

/** Smooth clamped Catmull-Rom cubic Bezier sparkline (zero jagged zigzags, zero negative overshoot). */
@Composable
fun SmoothSparkline(
    samples: FloatArray,
    versionTick: Int,
    connected: Boolean,
    downColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val dark = colors.dark
    val targetMax = remember(versionTick, connected) {
        var m = if (connected) 64f * 1024f else 1f
        for (v in samples) if (v > m) m = v
        m * 1.15f
    }
    val animMax by animateFloatAsState(
        targetValue = targetMax,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "spark_max",
    )
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    val ysHolder = remember { arrayOf(FloatArray(0)) }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = versionTick
        if (samples.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val baseY = h - 3f
        val topY = 5f
        val safeMax = animMax.coerceAtLeast(1f)
        val stepX = w / (samples.size - 1).coerceAtLeast(1)

        val gridCol = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)
        drawLine(gridCol, Offset(0f, h * 0.35f), Offset(w, h * 0.35f), 1f)
        drawLine(gridCol, Offset(0f, h * 0.72f), Offset(w, h * 0.72f), 1f)

        val ys = if (ysHolder[0].size == samples.size) ysHolder[0] else FloatArray(samples.size).also { ysHolder[0] = it }
        for (i in samples.indices) {
            val norm = kotlin.math.sqrt((samples[i] / safeMax).coerceIn(0f, 1f))
            ys[i] = baseY - norm * (baseY - topY)
        }
        linePath.reset()
        fillPath.reset()
        linePath.moveTo(0f, ys[0])
        fillPath.moveTo(0f, baseY)
        fillPath.lineTo(0f, ys[0])
        for (i in 0 until samples.size - 1) {
            val y0 = ys[(i - 1).coerceAtLeast(0)]
            val y1 = ys[i]
            val y2 = ys[i + 1]
            val y3 = ys[(i + 2).coerceAtMost(samples.size - 1)]
            val x1 = i * stepX
            val x2 = (i + 1) * stepX
            val cp1x = x1 + stepX * 0.333f
            val cp2x = x2 - stepX * 0.333f
            val cp1y = (y1 + (y2 - y0) / 6f).coerceIn(topY, baseY)
            val cp2y = (y2 - (y3 - y1) / 6f).coerceIn(topY, baseY)
            linePath.cubicTo(cp1x, cp1y, cp2x, cp2y, x2, y2)
            fillPath.cubicTo(cp1x, cp1y, cp2x, cp2y, x2, y2)
        }
        fillPath.lineTo(w, baseY)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(downColor.copy(alpha = if (connected) 0.16f else 0.05f), Color.Transparent),
            ),
        )
        drawPath(
            path = linePath,
            color = downColor.copy(alpha = if (connected) 0.86f else 0.42f),
            style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Origin-inspired lowercase Unbounded "astat" with superscript "core".
 * Neutral crisp silver/white regardless of VPN connection state.
 */
@Composable
fun AstatWordmark(
    mainSize: TextUnit = 44.sp,
    coreSize: TextUnit = 10.sp,
    coreOffsetY: Dp = (-18).dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val shadow = clearGlassTextShadow(colors.dark)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "astat",
            fontFamily = UnboundedFamily,
            fontWeight = FontWeight.Bold,
            fontSize = mainSize,
            letterSpacing = (-1.4).sp,
            color = colors.text1.copy(alpha = 0.94f),
            style = TextStyle(shadow = shadow),
            maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "core",
            fontFamily = UnboundedFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = coreSize,
            color = colors.text2.copy(alpha = 0.85f),
            style = TextStyle(shadow = shadow),
            modifier = Modifier.offset(y = coreOffsetY),
            maxLines = 1,
        )
    }
}

/**
 * Unified smooth crystal segmented switch (`crystal_lens.agsl` on API 33+ HIGH,
 * matching refractive fallback on BALANCED / LITE). Zero flutes inside capsule, zero ripple!
 */
@Composable
fun <T> LiquidCrystalSwitch(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
    fontSizeSp: Float = 11.5f,
    equalWidth: Boolean = false,
) {
    val colors = LocalRelayColors.current
    val backdrop = LocalGlassBackdropState.current
    val quality = LocalEffectiveGraphicsQuality.current
    val haptics = LocalAstatHaptics.current
    val view = LocalView.current
    val densityObj = LocalDensity.current
    val density = densityObj.density
    val padDp = 3.dp
    val padPx = with(densityObj) { padDp.toPx() }

    val selectedIdx = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val segLefts = remember(options.size) { mutableStateListOf<Float>().apply { repeat(options.size) { add(0f) } } }
    val segWidths = remember(options.size) { mutableStateListOf<Float>().apply { repeat(options.size) { add(0f) } } }
    val animThumbLeft = remember { Animatable(0f) }
    val animThumbWidth = remember { Animatable(0f) }

    val targetLeftPx = segLefts.getOrElse(selectedIdx) { 0f }
    val targetWidthPx = segWidths.getOrElse(selectedIdx) { 0f }
    LaunchedEffect(selectedIdx, targetLeftPx, targetWidthPx) {
        if (targetWidthPx <= 2f) return@LaunchedEffect
        if (animThumbWidth.value <= 2f) {
            animThumbLeft.snapTo(targetLeftPx)
            animThumbWidth.snapTo(targetWidthPx)
        } else {
            kotlinx.coroutines.coroutineScope {
                val spec = spring<Float>(stiffness = 380f, dampingRatio = 0.92f)
                launch { animThumbLeft.animateTo(targetLeftPx, spec) }
                launch { animThumbWidth.animateTo(targetWidthPx, spec) }
            }
        }
    }

    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        quality == GraphicsQuality.HIGH &&
        backdrop != null &&
        backdrop.blurEnabled
    val shader = remember(useAgsl) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(OpticalShaders.CRYSTAL_LENS_AGSL) }.getOrNull()
        } else null
    }
    val layer = rememberGraphicsLayer()
    val crystalCache = remember(shader) { CrystalEffectCache() }
    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    val shadowPath = remember { Path() }
    val shape = remember { CircleShape }

    Box(
        modifier = modifier
            .height(height)
            .onGloballyPositioned {
                val next = it.positionInRoot()
                if (posInRoot != next) posInRoot = next
            }
            .drawBehind {
                drawOutsideSoftShadow(
                    radiusPx = size.height * 0.5f,
                    shadowColor = colors.shadowOuter,
                    shadowPath = shadowPath,
                )
            }
            .clip(shape),
    ) {
        if (useAgsl && shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val thumbW = animThumbWidth.value
                val thumbCx = animThumbLeft.value + thumbW * 0.5f
                val innerHPx = (size.height - padPx * 2f).coerceAtLeast(2f)
                crystalCache.drawCrystal(
                    drawScope = this,
                    shader = shader,
                    layer = layer,
                    backdrop = backdrop,
                    posInRoot = posInRoot,
                    scale = density,
                    orb = false,
                    isDark = colors.dark,
                    thumbCx = if (thumbW > 2f) thumbCx else 0f,
                    thumbCy = size.height * 0.5f,
                    thumbHw = if (thumbW > 2f) thumbW * 0.5f else 0f,
                    thumbHh = if (thumbW > 2f) innerHPx * 0.5f else 0f,
                )
            }
        } else {
            val outerBorder = remember(colors.dark) {
                Brush.verticalGradient(
                    if (colors.dark) listOf(Color(0x40FFFFFF), Color(0x14FFFFFF), Color(0x38FFFFFF))
                    else listOf(Color(0x88FFFFFF), Color(0x28151C28), Color(0x38151C28)),
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(if (colors.dark) Color(0x6E0A0D16) else Color(0xFFDCE2EC))
                    .border(0.8.dp, outerBorder, shape),
            ) {
                val thumbW = animThumbWidth.value
                if (thumbW > 2f) {
                    val thumbLeftDp = with(densityObj) { animThumbLeft.value.toDp() }
                    val thumbWidthDp = with(densityObj) { thumbW.toDp() }
                    Box(
                        modifier = Modifier
                            .offset(x = thumbLeftDp, y = padDp)
                            .size(width = thumbWidthDp, height = (height - padDp * 2).coerceAtLeast(2.dp))
                            .clip(shape)
                            .background(if (colors.dark) Color(0x2EFFFFFF) else Color(0xF8FFFFFF))
                            .border(0.65.dp, outerBorder, shape),
                    )
                }
            }
        }

        Row(
            modifier = (if (equalWidth) Modifier.fillMaxWidth() else Modifier)
                .fillMaxHeight()
                .padding(padDp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { idx, (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = (if (equalWidth) Modifier.weight(1f) else Modifier.widthIn(min = 48.dp, max = 180.dp))
                        .fillMaxHeight()
                        .onGloballyPositioned { coords ->
                            val nextL = coords.positionInParent().x + padPx
                            val nextW = coords.size.width.toFloat()
                            if (segLefts[idx] != nextL) segLefts[idx] = nextL
                            if (segWidths[idx] != nextW) segWidths[idx] = nextW
                        }
                        .clip(shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (value != selected) {
                                haptics.tick(view)
                                onSelect(value)
                            }
                        }
                        .padding(horizontal = if (equalWidth) 4.dp else 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontFamily = GolosFamily,
                        fontSize = fontSizeSp.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) colors.text1 else colors.text2.copy(alpha = 0.80f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(shadow = clearGlassTextShadow(colors.dark)),
                    )
                }
            }
        }
    }
}

/**
 * Calm sculptural glass Connect Orb:
 * - Compact 60dp on phones (COMPACT), large 96dp accent lens on tablets/landscape (MEDIUM/EXPANDED).
 * - Fixed integer layout for icon + label -> ZERO shimmer/jitter on press or state change!
 * - Slow meditative rotating arc (~75 deg/s) while Connecting.
 */
@Composable
fun OpticalConnectOrb(
    sizeDp: Dp,
    showLabel: Boolean,
    isConnected: Boolean,
    isConnecting: Boolean,
    isDisconnecting: Boolean,
    emptyNodes: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val backdrop = LocalGlassBackdropState.current
    val quality = LocalEffectiveGraphicsQuality.current
    val haptics = LocalAstatHaptics.current
    val density = LocalDensity.current.density
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lensScale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.90f),
        label = "orb_lens_scale",
    )

    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        quality == GraphicsQuality.HIGH &&
        backdrop != null &&
        backdrop.blurEnabled
    val shader = remember(useAgsl) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(OpticalShaders.CRYSTAL_LENS_AGSL) }.getOrNull()
        } else null
    }
    val layer = rememberGraphicsLayer()
    val crystalCache = remember(shader) { CrystalEffectCache() }
    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    val shadowPath = remember { Path() }

    Box(
        modifier = modifier
            .size(sizeDp)
            .onGloballyPositioned {
                val next = it.positionInRoot()
                if (posInRoot != next) posInRoot = next
            }
            .drawBehind {
                drawOutsideSoftShadow(
                    radiusPx = size.minDimension * 0.5f,
                    shadowColor = colors.shadowOuter,
                    shadowPath = shadowPath,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // Only the optical lens scales on press — icon & label stay locked to crisp pixels!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = lensScale
                    scaleY = lensScale
                }
                .clip(CircleShape),
        ) {
            if (useAgsl && shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    crystalCache.drawCrystal(
                        drawScope = this,
                        shader = shader,
                        layer = layer,
                        backdrop = backdrop,
                        posInRoot = posInRoot,
                        scale = density,
                        orb = true,
                        isDark = colors.dark,
                        thumbCx = 0f,
                        thumbCy = 0f,
                        thumbHw = 0f,
                        thumbHh = 0f,
                    )
                }
            } else {
                val irisColor = when {
                    isConnected -> colors.pingOk.copy(alpha = 0.48f)
                    isConnecting -> colors.accent.copy(alpha = 0.50f)
                    else -> colors.glassBorder
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (colors.dark) Color(0x780B0F1A) else Color(0xCCFFFFFF))
                        .border(1.25.dp, irisColor, CircleShape),
                )
            }
        }

        // Fixed-pixel interactive hit area + crisp neutral white/silver glyph & label
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = !isDisconnecting,
                ) {
                    haptics.tap()
                    onClick()
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isDisconnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(if (showLabel) 24.dp else 19.dp),
                        strokeWidth = 2.dp,
                        color = colors.text1,
                    )
                } else {
                    Canvas(modifier = Modifier.size(if (showLabel) 28.dp else 22.dp)) {
                        val clock = if (isConnecting) (backdrop?.animClock ?: 0f) else 0f
                        val sw = 2.2.dp.toPx()
                        val r = size.minDimension * 0.39f
                        val c = Offset(size.width * 0.5f, size.height * 0.5f)
                        val startAngle = if (isConnecting) (clock * 75f) % 360f else -52f
                        val sweep = if (isConnecting) 210f else 284f
                        val fg = if (emptyNodes && !isConnected) colors.text1 else colors.text1.copy(alpha = 0.94f)
                        drawArc(
                            color = fg,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(c.x - r, c.y - r),
                            size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
                            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        if (!isConnecting) {
                            drawLine(
                                color = fg,
                                start = Offset(c.x, c.y - r * 1.10f),
                                end = Offset(c.x, c.y - r * 0.08f),
                                strokeWidth = sw,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
                if (showLabel) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            isConnected -> "Отключить"
                            isConnecting -> "Отмена"
                            isDisconnecting -> "…"
                            emptyNodes -> "Добавить"
                            else -> "Подключить"
                        },
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = colors.text1,
                        style = TextStyle(shadow = clearGlassTextShadow(colors.dark)),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
