package com.remontyash.relay.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.ui.theme.AstatMotion
import com.remontyash.relay.ui.theme.GlassBackdropPalette
import com.remontyash.relay.ui.theme.glassPaletteFor
import com.remontyash.relay.ui.theme.tuneBackdropPalette
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

@Stable
class GlassBackdropState(
    val sourceLayer: GraphicsLayer,
    val blurredLayer: GraphicsLayer,
    val blurredDeepLayer: GraphicsLayer,
    val blurScale: Float = 0.5f,
) {
    var animClock by mutableFloatStateOf(Random.nextFloat() * 1000f)
    var rippleClock by mutableFloatStateOf(1f)
    var themeEpoch by mutableIntStateOf(0)
    var blurEnabled by mutableStateOf(true)
    var connectBlend by mutableFloatStateOf(0f)
    var connectingBlend by mutableFloatStateOf(0f)
}

@Composable
fun rememberGlassBackdropState(): GlassBackdropState {
    val sourceLayer = rememberGraphicsLayer()
    val blurredLayer = rememberGraphicsLayer()
    val blurredDeepLayer = rememberGraphicsLayer()
    return remember(sourceLayer, blurredLayer, blurredDeepLayer) {
        GlassBackdropState(
            sourceLayer = sourceLayer,
            blurredLayer = blurredLayer,
            blurredDeepLayer = blurredDeepLayer,
        )
    }
}

val LocalGlassBackdropState = staticCompositionLocalOf<GlassBackdropState?> { null }

/**
 * Glassmorphism Floating Sculpture Backdrop (v3.3.0):
 * - Single-pass rendering into `sourceLayer` + shared O(1) GPU blur into `blurredLayer`.
 * - AGSL RuntimeShader (API 33+, HIGH/BALANCED) & Compose Canvas fallback with clean light mode
 *   (no dark vignette, pastel luminous orbs), customizable intensity/hue/saturation, and a soft
 *   velvet luminous bloom when connecting.
 */
@Composable
fun GlassSculptureBackdrop(
    dark: Boolean,
    preset: BackdropPreset,
    connected: Boolean,
    graphicsQuality: GraphicsQuality,
    rippleProgress: Float,
    rippleOrigin: Offset,
    backdropState: GlassBackdropState,
    modifier: Modifier = Modifier,
    intensity: Int = 90,
    hueShift: Int = 0,
    saturation: Int = 105,
    speed: Int = 100,
    opticalV2: Boolean = false,
    connecting: Boolean = false,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    val targetPalette = remember(preset, dark, hueShift, saturation) {
        tuneBackdropPalette(glassPaletteFor(preset, dark), dark, hueShift, saturation)
    }
    val baseCol by animateColorAsState(targetPalette.bgBase, AstatMotion.themeMorph(), label = "gb_base")
    val coreCol by animateColorAsState(targetPalette.orbCore, AstatMotion.themeMorph(), label = "gb_core")
    val midCol by animateColorAsState(targetPalette.orbMid, AstatMotion.themeMorph(), label = "gb_mid")
    val crownCol by animateColorAsState(targetPalette.orbCrown, AstatMotion.themeMorph(), label = "gb_crown")
    val bloomCol by animateColorAsState(targetPalette.orbBloom, AstatMotion.themeMorph(), label = "gb_bloom")
    val connBlend by animateFloatAsState(if (connected) 1f else 0f, tween(820), label = "gb_conn")
    val connectingBlend by animateFloatAsState(if (connecting) 1f else 0f, tween(760), label = "gb_connecting")
    val darkBlend by animateFloatAsState(if (dark) 1f else 0f, AstatMotion.themeMorph(), label = "gb_dark")
    val shapeSeed by animateFloatAsState(targetPalette.shapeSeed, AstatMotion.themeMorph(), label = "gb_seed")
    val intensityBlend by animateFloatAsState(
        targetValue = (intensity.coerceIn(35, 100) / 100f),
        animationSpec = tween(220),
        label = "gb_intensity",
    )

    LaunchedEffect(rippleProgress) {
        backdropState.rippleClock = rippleProgress
    }
    LaunchedEffect(connBlend, connectingBlend) {
        backdropState.connectBlend = connBlend
        backdropState.connectingBlend = connectingBlend
    }

    LaunchedEffect(dark, preset, connected, connecting, graphicsQuality, intensity, hueShift, saturation, speed, opticalV2) {
        backdropState.blurEnabled = graphicsQuality != GraphicsQuality.LITE
        backdropState.themeEpoch = (backdropState.themeEpoch + 1) and 0x7FFFFFFF
    }

    val currentSpeed by rememberUpdatedState(speed)
    val currentConnected by rememberUpdatedState(connected)
    val currentConnecting by rememberUpdatedState(connecting)
    val currentRipple by rememberUpdatedState(rippleProgress)
    LaunchedEffect(lifecycleOwner, graphicsQuality, opticalV2) {
        if (graphicsQuality == GraphicsQuality.LITE) {
            return@LaunchedEffect
        }
        val idleDelayMs = if (graphicsQuality == GraphicsQuality.HIGH) 33L else 50L
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = System.nanoTime()
            while (true) {
                // Full display cadence (60/120 Hz) during Connecting or ripple wash; 30/20 FPS calm idle
                val activeMotion = opticalV2 && (currentConnecting || currentRipple in 0.002f..0.998f)
                if (activeMotion) {
                    androidx.compose.runtime.withFrameNanos { }
                } else {
                    delay(idleDelayMs)
                }
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNs = nowNs
                val speedFactor = currentSpeed.coerceIn(0, 250) / 100f
                val connMult = if (currentConnected) 1.06f else 1.0f
                if (speedFactor > 0.001f) {
                    backdropState.animClock = (backdropState.animClock + dt * speedFactor * connMult) % 100000f
                }
            }
        }
    }

    val blurScale = backdropState.blurScale.coerceIn(0.25f, 1f)
    val blurPx = with(density) {
        when (graphicsQuality) {
            GraphicsQuality.HIGH -> (if (opticalV2) 10.dp else 26.dp).toPx()
            GraphicsQuality.BALANCED, GraphicsQuality.AUTO -> (if (opticalV2) 8.dp else 18.dp).toPx()
            GraphicsQuality.LITE -> 0f
        }
    } * blurScale
    val deepBlurPx = with(density) {
        if (opticalV2 && graphicsQuality != GraphicsQuality.LITE) 8.5.dp.toPx() * blurScale else 0f
    }
    val blurEffect = remember(blurPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx > 0.5f) {
            BlurEffect(blurPx, blurPx, TileMode.Clamp)
        } else {
            null
        }
    }
    val deepBlurEffect = remember(deepBlurPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && deepBlurPx > 0.5f) {
            BlurEffect(deepBlurPx, deepBlurPx, TileMode.Clamp)
        } else {
            null
        }
    }

    val agslShader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && graphicsQuality != GraphicsQuality.LITE) {
        remember(opticalV2) {
            val src = if (opticalV2) OpticalShaders.BACKDROP_SCULPTURE_V2_AGSL else GLASS_SCULPTURE_AGSL
            runCatching { RuntimeShader(src) }.getOrNull()
        }
    } else {
        null
    }
    val agslBrush = remember(agslShader) { agslShader?.let { ShaderBrush(it) } }

    val animatedPalette = remember(baseCol, coreCol, midCol, crownCol, bloomCol, targetPalette) {
        targetPalette.copy(
            bgBase = baseCol,
            orbCore = coreCol,
            orbMid = midCol,
            orbCrown = crownCol,
            orbBloom = bloomCol,
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = backdropState.animClock
        val rp = backdropState.rippleClock
        val intSize = IntSize(size.width.toInt(), size.height.toInt())
        if (intSize.width <= 0 || intSize.height <= 0) return@Canvas

        backdropState.sourceLayer.record(size = intSize) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null && agslBrush != null) {
                drawAgslSculpture(
                    shader = agslShader,
                    brush = agslBrush,
                    palette = animatedPalette,
                    darkBlend = darkBlend,
                    connectedBlend = connBlend,
                    connectingBlend = connectingBlend,
                    opticalV2 = opticalV2,
                    intensityBlend = intensityBlend,
                    shapeSeed = shapeSeed,
                    timeSec = t,
                    rippleProgress = rp,
                    rippleOrigin = rippleOrigin,
                )
            } else {
                drawCanvasSculpture(
                    palette = animatedPalette,
                    dark = dark,
                    connectedBlend = connBlend,
                    intensityBlend = intensityBlend,
                    shapeSeed = shapeSeed,
                    timeSec = t,
                    rippleProgress = rp,
                    rippleOrigin = rippleOrigin,
                    diffused = false,
                )
            }
        }

        drawLayer(backdropState.sourceLayer)

        if (graphicsQuality != GraphicsQuality.LITE) {
            val blurSize = IntSize(
                (intSize.width * blurScale).toInt().coerceAtLeast(1),
                (intSize.height * blurScale).toInt().coerceAtLeast(1),
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurEffect != null) {
                backdropState.blurredLayer.renderEffect = blurEffect
                backdropState.blurredLayer.record(size = blurSize) {
                    scale(scaleX = blurScale, scaleY = blurScale, pivot = Offset.Zero) {
                        drawLayer(backdropState.sourceLayer)
                    }
                }
                if (opticalV2 && deepBlurEffect != null) {
                    backdropState.blurredDeepLayer.renderEffect = deepBlurEffect
                    backdropState.blurredDeepLayer.record(size = blurSize) {
                        drawLayer(backdropState.blurredLayer)
                    }
                } else {
                    backdropState.blurredDeepLayer.renderEffect = null
                }
            } else {
                backdropState.blurredLayer.renderEffect = null
                backdropState.blurredDeepLayer.renderEffect = null
                backdropState.blurredLayer.record(size = blurSize) {
                    scale(scaleX = blurScale, scaleY = blurScale, pivot = Offset.Zero) {
                        drawCanvasSculpture(
                            palette = animatedPalette,
                            dark = dark,
                            connectedBlend = connBlend,
                            intensityBlend = intensityBlend,
                            shapeSeed = shapeSeed,
                            timeSec = t,
                            rippleProgress = rp,
                            rippleOrigin = rippleOrigin,
                            diffused = true,
                        )
                    }
                }
            }
        } else {
            backdropState.blurredLayer.renderEffect = null
            backdropState.blurredDeepLayer.renderEffect = null
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.drawAgslSculpture(
    shader: RuntimeShader,
    brush: ShaderBrush,
    palette: GlassBackdropPalette,
    darkBlend: Float,
    connectedBlend: Float,
    connectingBlend: Float,
    opticalV2: Boolean,
    intensityBlend: Float,
    shapeSeed: Float,
    timeSec: Float,
    rippleProgress: Float,
    rippleOrigin: Offset,
) {
    val w = max(size.width, 1f)
    val h = max(size.height, 1f)
    val ox = if (rippleOrigin == Offset.Zero) w * 0.25f else rippleOrigin.x
    val oy = if (rippleOrigin == Offset.Zero) h * 0.34f else rippleOrigin.y

    shader.setFloatUniform("uRes", w, h)
    shader.setFloatUniform("uTime", timeSec)
    shader.setFloatUniform("uConnected", connectedBlend)
    if (opticalV2) {
        shader.setFloatUniform("uConnecting", connectingBlend)
    }
    shader.setFloatUniform("uDark", darkBlend)
    shader.setFloatUniform("uIntensity", intensityBlend)
    shader.setFloatUniform("uShapeSeed", shapeSeed)
    shader.setFloatUniform("uRippleOrigin", ox, oy)
    shader.setFloatUniform("uRippleProg", rippleProgress)
    shader.setFloatUniform("uBase", palette.bgBase.red, palette.bgBase.green, palette.bgBase.blue)
    shader.setFloatUniform("uCore", palette.orbCore.red, palette.orbCore.green, palette.orbCore.blue)
    shader.setFloatUniform("uMid", palette.orbMid.red, palette.orbMid.green, palette.orbMid.blue)
    shader.setFloatUniform("uCrown", palette.orbCrown.red, palette.orbCrown.green, palette.orbCrown.blue)
    shader.setFloatUniform("uBloom", palette.orbBloom.red, palette.orbBloom.green, palette.orbBloom.blue)
    drawRect(brush = brush)
}

private fun DrawScope.drawCanvasSculpture(
    palette: GlassBackdropPalette,
    dark: Boolean,
    connectedBlend: Float,
    intensityBlend: Float,
    shapeSeed: Float,
    timeSec: Float,
    rippleProgress: Float,
    rippleOrigin: Offset,
    diffused: Boolean,
) {
    val w = max(size.width, 1f)
    val h = max(size.height, 1f)
    val minDim = min(w, h)
    val t = timeSec
    val spread = if (diffused) 1.42f else 1.0f
    val presence = (0.48f + 0.64f * intensityBlend).coerceIn(0.35f, 1.15f)
    val lightCap = if (dark) 1f else 0.78f

    drawRect(color = palette.bgBase)

    val center = Offset(
        w * (0.50f + 0.13f * sin(t * 0.53f + shapeSeed) + 0.06f * cos(t * 0.857f - shapeSeed * 0.7f)),
        h * (0.46f + 0.12f * cos(t * 0.413f + shapeSeed * 1.3f) + 0.06f * sin(t * 0.719f)),
    )

    // Broad ambient bloom
    val bloomCenter = Offset(
        center.x + minDim * (0.16f + 0.14f * cos(t * 0.317f - shapeSeed * 1.5f) + 0.06f * sin(t * 0.593f)),
        center.y - minDim * (0.16f + 0.13f * sin(t * 0.491f + shapeSeed * 0.6f) + 0.05f * cos(t * 0.823f)),
    )
    val bloomRad = minDim * 0.86f * spread * (1f + 0.08f * sin(t * 0.61f + shapeSeed))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbCrown.copy(alpha = ((0.38f + 0.05f * connectedBlend) * presence * lightCap).coerceIn(0f, 0.85f)),
                palette.orbMid.copy(alpha = (0.16f * presence * lightCap).coerceIn(0f, 0.5f)),
                Color.Transparent,
            ),
            center = bloomCenter,
            radius = bloomRad,
        ),
        radius = bloomRad,
        center = bloomCenter,
    )

    // Secondary soft counter-lobe for richer presence across full screen
    val counterCenter = Offset(
        w * (0.28f + 0.15f * sin(t * 0.409f + shapeSeed * 2.1f) + 0.07f * cos(t * 0.677f)),
        h * (0.74f + 0.14f * cos(t * 0.347f - shapeSeed * 1.2f) + 0.06f * sin(t * 0.761f)),
    )
    val counterRad = minDim * 0.62f * spread * (1f + 0.09f * cos(t * 0.53f - shapeSeed))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbMid.copy(alpha = (0.28f * presence * lightCap).coerceIn(0f, 0.65f)),
                palette.orbCrown.copy(alpha = (0.12f * presence * lightCap).coerceIn(0f, 0.4f)),
                Color.Transparent,
            ),
            center = counterCenter,
            radius = counterRad,
        ),
        radius = counterRad,
        center = counterCenter,
    )

    // Deep/pastel core lobe
    val coreCenter = Offset(
        center.x - minDim * (0.11f + 0.14f * cos(t * 0.371f + shapeSeed * 1.1f) + 0.06f * sin(t * 0.643f)),
        center.y + minDim * (0.11f + 0.13f * sin(t * 0.467f - shapeSeed) + 0.06f * cos(t * 0.791f)),
    )
    val coreRad = minDim * 0.54f * spread * (1f + 0.08f * sin(t * 0.47f + shapeSeed * 1.7f))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbCore.copy(alpha = ((if (dark) 0.90f else 0.72f) * presence).coerceIn(0f, 0.94f)),
                palette.orbMid.copy(alpha = (0.48f * presence * lightCap).coerceIn(0f, 0.7f)),
                Color.Transparent,
            ),
            center = coreCenter,
            radius = coreRad,
        ),
        radius = coreRad,
        center = coreCenter,
    )

    // Mid-volume organic body
    val midRad = minDim * 0.56f * spread * (1f + 0.09f * cos(t * 0.57f - shapeSeed * 0.8f))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbMid.copy(alpha = ((0.76f + 0.05f * connectedBlend) * presence * lightCap).coerceIn(0f, 0.90f)),
                palette.orbMid.copy(alpha = (0.28f * presence * lightCap).coerceIn(0f, 0.5f)),
                Color.Transparent,
            ),
            center = center,
            radius = midRad,
        ),
        radius = midRad,
        center = center,
    )

    // Luminous crescent crown
    val crownCenter = Offset(
        center.x + minDim * (0.14f + 0.15f * sin(t * 0.443f + shapeSeed * 0.8f) + 0.07f * cos(t * 0.733f)),
        center.y - minDim * (0.15f + 0.14f * cos(t * 0.389f + shapeSeed * 1.4f) + 0.06f * sin(t * 0.691f)),
    )
    val crownRad = minDim * 0.46f * spread * (1f + 0.10f * sin(t * 0.63f + shapeSeed * 0.4f))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbBloom.copy(alpha = ((0.64f + 0.06f * connectedBlend) * presence).coerceIn(0f, 0.92f)),
                palette.orbCrown.copy(alpha = (0.46f * presence * lightCap).coerceIn(0f, 0.75f)),
                Color.Transparent,
            ),
            center = crownCenter,
            radius = crownRad,
        ),
        radius = crownRad,
        center = crownCenter,
    )

    // Velvet luminous bloom on VPN connect (soft atmospheric wash, zero hard ring strokes)
    val rp = rippleProgress.coerceIn(0f, 1f)
    if (rp in 0.002f..0.998f) {
        val origin = if (rippleOrigin == Offset.Zero) Offset(w * 0.25f, h * 0.34f) else rippleOrigin
        val maxRad = hypot(w, h) * 0.88f
        val bloomRadius = minDim * 0.16f + rp.pow(0.68f) * maxRad
        val env = ((rp / 0.12f).coerceIn(0f, 1f) * (1f - rp).pow(1.45f)).coerceIn(0f, 1f)
        val alpha = env * (if (dark) 0.09f else 0.06f)
        if (alpha > 0.004f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.orbBloom.copy(alpha = alpha * 0.85f),
                        palette.orbCrown.copy(alpha = alpha * 0.45f),
                        Color.Transparent,
                    ),
                    center = origin,
                    radius = bloomRadius,
                ),
                radius = bloomRadius,
                center = origin,
            )
        }
    }
}

private const val GLASS_SCULPTURE_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uConnected;
uniform float uDark;
uniform float uIntensity;
uniform float uShapeSeed;
uniform float2 uRippleOrigin;
uniform float uRippleProg;
uniform float3 uBase;
uniform float3 uCore;
uniform float3 uMid;
uniform float3 uCrown;
uniform float3 uBloom;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float gauss(float2 p, float2 c, float r) {
    float2 d = (p - c) / max(r, 0.001);
    return exp(-dot(d, d) * 1.32);
}

half4 main(float2 fragCoord) {
    float2 res = max(uRes, float2(1.0));
    float2 uv = fragCoord / res;
    float minDim = max(min(res.x, res.y), 1.0);
    float2 aspectScale = res / minDim;
    float t = uTime;
    float presence = clamp(0.48 + 0.66 * uIntensity, 0.35, 1.15);

    // Velvet luminous wash on connection (gentle and non-blinding)
    float bloomWash = 0.0;
    float2 waveDir = float2(0.0, 1.0);
    if (uRippleProg > 0.001 && uRippleProg < 0.999) {
        float2 originUv = uRippleOrigin / res;
        float2 diff = (uv - originUv) * aspectScale;
        float dist = length(diff);
        waveDir = dist > 0.0001 ? diff / dist : float2(0.0, 1.0);
        float maxRad = length(aspectScale) * 0.95;
        float centerRad = pow(max(uRippleProg, 0.0001), 0.72) * maxRad * 0.72;
        float sigma = mix(0.16, 0.36, uRippleProg);
        float fade = smoothstep(0.0, 0.16, uRippleProg) * pow(max(1.0 - smoothstep(0.12, 1.0, uRippleProg), 0.0001), 1.5);
        bloomWash = exp(-((dist - centerRad) * (dist - centerRad)) / (2.0 * sigma * sigma)) * fade;
    }

    float2 p = (uv - float2(0.50, 0.46)) * aspectScale;
    p -= waveDir * (bloomWash * 0.006);
    float2 warp = float2(
        0.085 * sin(p.y * 2.1 + t * 0.67 + uShapeSeed) + 0.045 * cos(p.x * 1.4 - t * 0.431 + uShapeSeed * 1.7),
        0.078 * cos(p.x * 1.9 - t * 0.583 + uShapeSeed * 1.2) + 0.042 * sin(p.y * 1.5 + t * 0.379 - uShapeSeed * 0.9)
    );
    float2 q = p + warp;

    float2 center = float2(
        0.16 * sin(t * 0.53 + uShapeSeed) + 0.08 * cos(t * 0.857 - uShapeSeed * 0.7),
        0.14 * cos(t * 0.413 + uShapeSeed * 1.3) + 0.07 * sin(t * 0.719)
    );
    float2 corePos = center + float2(
        -0.14 + 0.18 * cos(t * 0.371 + uShapeSeed * 1.1) + 0.09 * sin(t * 0.643),
        0.15 + 0.16 * sin(t * 0.467 - uShapeSeed) + 0.08 * cos(t * 0.791)
    );
    float2 crownPos = center + float2(
        0.16 + 0.20 * sin(t * 0.443 + uShapeSeed * 0.8) + 0.09 * cos(t * 0.733),
        -0.15 + 0.18 * cos(t * 0.389 + uShapeSeed * 1.4) + 0.08 * sin(t * 0.691)
    );
    float2 bloomPos = center + float2(
        0.18 + 0.19 * cos(t * 0.317 - uShapeSeed * 1.5) + 0.08 * sin(t * 0.593),
        -0.16 + 0.17 * sin(t * 0.491 + uShapeSeed * 0.6) + 0.07 * cos(t * 0.823)
    );
    float2 counterPos = float2(
        -0.22 * aspectScale.x + 0.17 * sin(t * 0.409 + uShapeSeed * 2.1) + 0.08 * cos(t * 0.677),
        0.24 * aspectScale.y + 0.16 * cos(t * 0.347 - uShapeSeed * 1.2) + 0.07 * sin(t * 0.761)
    );

    float breatheMain = 1.0 + 0.11 * sin(t * 0.61 + uShapeSeed) + 0.025 * uConnected;
    float breatheAlt = 1.0 + 0.12 * cos(t * 0.53 - uShapeSeed * 1.4) + 0.02 * uConnected;
    float breatheCrown = 1.0 + 0.13 * sin(t * 0.73 + uShapeSeed * 0.5) + 0.03 * uConnected;

    float gOuter = gauss(q, bloomPos, 0.96 * breatheAlt);
    float gCounter = gauss(q, counterPos, 0.78 * breatheMain);
    float gMid = gauss(q, center, 0.64 * breatheMain);
    float gCore = gauss(q, corePos, 0.58 * breatheAlt);
    float gCrown = gauss(q, crownPos, 0.54 * breatheCrown);

    // Light mode stays pure and bright (zero darkening vignette)
    float vignette = dot(uv - float2(0.5), uv - float2(0.5));
    float vignetteDark = uDark > 0.5 ? vignette * 0.14 : 0.0;
    float3 col = uBase * (1.0 - vignetteDark);

    float lightScale = uDark > 0.5 ? 1.0 : 0.76;
    col = mix(col, mix(uMid, uCrown, 0.52), clamp(gOuter * (0.38 + 0.05 * uConnected) * presence * lightScale, 0.0, 0.64));
    col = mix(col, mix(uCore, uMid, 0.45), clamp(gCounter * 0.32 * presence * lightScale, 0.0, 0.48));
    col = mix(col, uCore, clamp(gCore * (uDark > 0.5 ? 0.84 : 0.62) * presence, 0.0, 0.88));
    col = mix(col, uMid, clamp(gMid * (0.78 + 0.04 * uConnected) * presence * lightScale, 0.0, 0.86));
    col = mix(col, uCrown, clamp(gCrown * (0.74 + 0.05 * uConnected) * presence * lightScale, 0.0, 0.84));
    col += uBloom * pow(max(clamp(gCrown, 0.0, 1.0), 0.0001), 1.75) * (uDark > 0.5 ? 0.22 : 0.13) * presence;

    if (bloomWash > 0.001) {
        float3 washCol = mix(uCrown, uBloom, 0.55);
        col = mix(col, washCol, clamp(bloomWash * (uDark > 0.5 ? 0.09 : 0.06), 0.0, 0.11));
    }

    float dither = (hash12(fragCoord) + hash12(fragCoord + float2(17.3, 31.7)) - 1.0) / 255.0;
    col += float3(dither);

    return half4(half3(clamp(col, 0.0, 1.0)), half(1.0));
}
"""
