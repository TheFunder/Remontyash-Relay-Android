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
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.remontyash.relay.ui.theme.GlassBackdropPalette
import com.remontyash.relay.ui.theme.glassPaletteFor
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

@Stable
class GlassBackdropState(
    val sourceLayer: GraphicsLayer,
    val blurredLayer: GraphicsLayer,
) {
    var animClock by mutableFloatStateOf(0f)
    var rippleClock by mutableFloatStateOf(1f)
    var themeEpoch by mutableIntStateOf(0)
    var blurEnabled by mutableStateOf(true)
}

@Composable
fun rememberGlassBackdropState(): GlassBackdropState {
    val sourceLayer = rememberGraphicsLayer()
    val blurredLayer = rememberGraphicsLayer()
    return remember(sourceLayer, blurredLayer) {
        GlassBackdropState(sourceLayer = sourceLayer, blurredLayer = blurredLayer)
    }
}

val LocalGlassBackdropState = staticCompositionLocalOf<GlassBackdropState?> { null }

/**
 * Glassmorphism Floating Sculpture Backdrop (v3.2.1):
 * - Single-pass rendering into `sourceLayer` + shared O(1) GPU blur into `blurredLayer` (`BlurEffect` on API 31+,
 *   analytical pre-diffused glow fallback on API 26-30), so every FrostedCard / FrostedBottomBar samples
 *   real diffused background blur behind its exact screen bounds.
 * - AGSL RuntimeShader (API 33+, HIGH/BALANCED) renders a 3-lobe smooth-min organic volume with 3D crescent
 *   lighting, smooth theme crossfade, liquid connection ripple, and 2-sample triangular dithering.
 * - Lifecycle-aware timer (repeatOnLifecycle(STARTED)) stops completely in background (~0% GPU).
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
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    val targetPalette = remember(preset, dark) { glassPaletteFor(preset, dark) }
    val baseCol by animateColorAsState(targetPalette.bgBase, tween(380), label = "gb_base")
    val coreCol by animateColorAsState(targetPalette.orbCore, tween(380), label = "gb_core")
    val midCol by animateColorAsState(targetPalette.orbMid, tween(380), label = "gb_mid")
    val crownCol by animateColorAsState(targetPalette.orbCrown, tween(380), label = "gb_crown")
    val bloomCol by animateColorAsState(targetPalette.orbBloom, tween(380), label = "gb_bloom")
    val connBlend by animateFloatAsState(if (connected) 1f else 0f, tween(420), label = "gb_conn")
    val darkBlend by animateFloatAsState(if (dark) 1f else 0f, tween(380), label = "gb_dark")
    val shapeSeed by animateFloatAsState(targetPalette.shapeSeed, tween(380), label = "gb_seed")

    LaunchedEffect(rippleProgress) {
        backdropState.rippleClock = rippleProgress
    }

    LaunchedEffect(dark, preset, connected, graphicsQuality) {
        backdropState.blurEnabled = graphicsQuality != GraphicsQuality.LITE
        backdropState.themeEpoch = (backdropState.themeEpoch + 1) and 0x7FFFFFFF
    }

    LaunchedEffect(lifecycleOwner, graphicsQuality) {
        if (graphicsQuality == GraphicsQuality.LITE) {
            return@LaunchedEffect
        }
        val frameDelayMs = if (graphicsQuality == GraphicsQuality.HIGH) 33L else 50L
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = System.nanoTime()
            while (true) {
                delay(frameDelayMs)
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNs = nowNs
                backdropState.animClock = (backdropState.animClock + dt) % 10000f
            }
        }
    }

    val blurPx = with(density) {
        when (graphicsQuality) {
            GraphicsQuality.HIGH -> 26.dp.toPx()
            GraphicsQuality.BALANCED -> 18.dp.toPx()
            GraphicsQuality.LITE -> 0f
        }
    }
    val blurEffect = remember(blurPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx > 0.5f) {
            BlurEffect(blurPx, blurPx, TileMode.Clamp)
        } else {
            null
        }
    }

    val agslShader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && graphicsQuality != GraphicsQuality.LITE) {
        remember { runCatching { RuntimeShader(GLASS_SCULPTURE_AGSL) }.getOrNull() }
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurEffect != null) {
                backdropState.blurredLayer.renderEffect = blurEffect
                backdropState.blurredLayer.record(size = intSize) {
                    drawLayer(backdropState.sourceLayer)
                }
            } else {
                backdropState.blurredLayer.renderEffect = null
                backdropState.blurredLayer.record(size = intSize) {
                    drawCanvasSculpture(
                        palette = animatedPalette,
                        dark = dark,
                        connectedBlend = connBlend,
                        shapeSeed = shapeSeed,
                        timeSec = t,
                        rippleProgress = rp,
                        rippleOrigin = rippleOrigin,
                        diffused = true,
                    )
                }
            }
        } else {
            backdropState.blurredLayer.renderEffect = null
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
    shader.setFloatUniform("uDark", darkBlend)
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
    shapeSeed: Float,
    timeSec: Float,
    rippleProgress: Float,
    rippleOrigin: Offset,
    diffused: Boolean,
) {
    val w = max(size.width, 1f)
    val h = max(size.height, 1f)
    val minDim = min(w, h)
    val t = timeSec * (0.68f + 0.28f * connectedBlend)
    val spread = if (diffused) 1.42f else 1.0f

    drawRect(color = palette.bgBase)

    val center = Offset(
        w * (0.52f + 0.035f * sin(t * 0.31f + shapeSeed)),
        h * (0.45f + 0.03f * cos(t * 0.25f + shapeSeed * 1.3f)),
    )

    val rp = rippleProgress.coerceIn(0f, 1f)
    val rippling = rp in 0.002f..0.998f
    val origin = if (rippleOrigin == Offset.Zero) Offset(w * 0.25f, h * 0.34f) else rippleOrigin
    val maxRad = hypot(w, h) * 1.15f
    val waveRadius = rp.pow(0.72f) * maxRad
    val waveFade = if (rippling) ((1f - rp) * (rp / 0.08f).coerceIn(0f, 1f)) else 0f

    // Outer ambient bloom
    val bloomCenter = Offset(center.x + minDim * 0.14f, center.y - minDim * 0.14f)
    val bloomRad = minDim * 0.72f * spread
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbCrown.copy(alpha = (0.34f + 0.12f * connectedBlend) * (if (diffused) 0.85f else 1f)),
                palette.orbMid.copy(alpha = 0.14f),
                Color.Transparent,
            ),
            center = bloomCenter,
            radius = bloomRad,
        ),
        radius = bloomRad,
        center = bloomCenter,
    )

    // Deep sculpted core lobe (offset bottom-left)
    val coreCenter = Offset(
        center.x - minDim * (0.09f + 0.02f * cos(t * 0.22f + shapeSeed)),
        center.y + minDim * (0.09f + 0.02f * sin(t * 0.27f - shapeSeed)),
    )
    val coreRad = minDim * 0.44f * spread
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbCore.copy(alpha = if (dark) 0.94f else 0.84f),
                palette.orbMid.copy(alpha = 0.56f),
                Color.Transparent,
            ),
            center = coreCenter,
            radius = coreRad,
        ),
        radius = coreRad,
        center = coreCenter,
    )

    // Mid-volume organic body
    val midRad = minDim * 0.46f * spread
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbMid.copy(alpha = 0.78f + 0.10f * connectedBlend),
                palette.orbMid.copy(alpha = 0.32f),
                Color.Transparent,
            ),
            center = center,
            radius = midRad,
        ),
        radius = midRad,
        center = center,
    )

    // Luminous crescent crown (offset upper-right)
    val crownCenter = Offset(
        center.x + minDim * (0.12f + 0.025f * sin(t * 0.18f + shapeSeed)),
        center.y - minDim * (0.14f + 0.02f * cos(t * 0.24f + shapeSeed)),
    )
    val crownRad = minDim * 0.36f * spread
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.orbBloom.copy(alpha = 0.62f + 0.12f * connectedBlend),
                palette.orbCrown.copy(alpha = 0.48f),
                Color.Transparent,
            ),
            center = crownCenter,
            radius = crownRad,
        ),
        radius = crownRad,
        center = crownCenter,
    )

    if (rippling) {
        val distCenter = kotlin.math.abs(hypot(center.x - origin.x, center.y - origin.y) - waveRadius)
        val orbBoost = exp(-((distCenter / (minDim * 0.22f)).pow(2))) * waveFade
        if (orbBoost > 0.01f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.orbBloom.copy(alpha = 0.24f * orbBoost),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = midRad * 1.1f,
                ),
                radius = midRad * 1.1f,
                center = center,
            )
        }
        drawCircle(
            color = palette.orbCrown.copy(alpha = 0.24f * waveFade),
            radius = max(waveRadius, 1f),
            center = origin,
            style = Stroke(width = (34.dp.toPx() * spread)),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.28f * waveFade),
            radius = max(waveRadius, 1f),
            center = origin,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

private const val GLASS_SCULPTURE_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uConnected;
uniform float uDark;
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

float smin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

float mapOrb(float2 q, float t, float seed, float conn) {
    float2 c1 = float2(0.052 * sin(t * 0.31 + seed), 0.040 * cos(t * 0.25 + seed * 1.3));
    float2 c2 = float2(0.165 * cos(t * 0.22 + seed * 0.7), 0.135 * sin(t * 0.27 - seed * 0.5));
    float2 c3 = float2(-0.155 * sin(t * 0.18 + seed * 1.6), 0.125 * cos(t * 0.24 + seed));

    float r1 = 0.34 + 0.018 * conn + 0.011 * sin(t * 0.42 + seed);
    float r2 = 0.235 + 0.012 * conn;
    float r3 = 0.195;

    float d1 = length(q - c1) - r1;
    float d2 = length(q - c2) - r2;
    float d3 = length(q - c3) - r3;

    float d = smin(d1, d2, 0.32);
    d = smin(d, d3, 0.36);
    d += 0.014 * sin(q.x * 2.3 + t * 0.36 + seed) * cos(q.y * 2.1 - t * 0.31);
    return d;
}

half4 main(float2 fragCoord) {
    float2 res = max(uRes, float2(1.0));
    float2 uv = fragCoord / res;
    float minDim = max(min(res.x, res.y), 1.0);
    float2 aspectScale = res / minDim;
    float t = uTime * (0.68 + 0.28 * uConnected);

    float wave = 0.0;
    float waveTrail = 0.0;
    float2 waveDir = float2(0.0, 1.0);
    if (uRippleProg > 0.001 && uRippleProg < 0.999) {
        float maxRad = length(aspectScale) * 1.18;
        float radius = pow(max(uRippleProg, 0.0001), 0.72) * maxRad;
        float2 originUv = uRippleOrigin / res;
        float2 diff = (uv - originUv) * aspectScale;
        float dist = length(diff);
        waveDir = dist > 0.0001 ? diff / dist : float2(0.0, 1.0);
        float fade = (1.0 - smoothstep(0.58, 1.0, uRippleProg)) * smoothstep(0.0, 0.05, uRippleProg);
        float sigma = mix(0.045, 0.105, uRippleProg);
        wave = exp(-((dist - radius) * (dist - radius)) / (2.0 * sigma * sigma)) * fade;
        float r2 = max(radius - 0.11, 0.0);
        waveTrail = exp(-((dist - r2) * (dist - r2)) / (2.0 * (sigma * 0.88) * (sigma * 0.88))) * fade * 0.42;
    }

    float2 p = (uv - float2(0.52, 0.45)) * aspectScale;
    p -= waveDir * (wave * 0.032 + waveTrail * 0.012);

    float d = mapOrb(p, t, uShapeSeed, uConnected);
    float eps = 0.008;
    float dx = mapOrb(p + float2(eps, 0.0), t, uShapeSeed, uConnected) - d;
    float dy = mapOrb(p + float2(0.0, eps), t, uShapeSeed, uConnected) - d;
    float2 grad = float2(dx, dy) / eps;
    float gradSq = dot(grad, grad);
    float3 normal = normalize(float3(grad * 0.90, sqrt(max(0.09, 1.0 - min(gradSq * 0.70, 0.88)))));

    float3 keyLight = normalize(float3(0.58 + 0.08 * sin(t * 0.18), -0.62 + 0.06 * cos(t * 0.15), 0.52));
    float ndotl = dot(normal, keyLight);
    float lightTerm = smoothstep(-0.62, 0.92, ndotl);

    float body = smoothstep(0.28, -0.16, d);
    float shadowCore = smoothstep(0.24, -0.75, ndotl) * smoothstep(0.20, -0.08, d);
    float crescent = pow(max(smoothstep(0.20, 0.96, ndotl), 0.0001), 1.65)
                   * smoothstep(0.24, -0.02, d)
                   * (1.0 - 0.32 * smoothstep(-0.16, -0.38, d));

    float radialDir = smoothstep(-0.25, 0.85, dot(normalize(p + float2(0.0001)), normalize(float2(0.56, -0.54))));
    float outerBleed = exp(-max(d, 0.0) * 4.2) * radialDir;
    float ambientHalo = exp(-max(d, 0.0) * 2.8) * 0.28;

    float vignette = length((uv - float2(0.5, 0.5)) * float2(1.0, 0.88));
    float3 col = uBase * (1.0 - vignette * (uDark > 0.5 ? 0.14 : 0.06));

    col = mix(col, mix(uMid, uCrown, 0.55), clamp(ambientHalo * (0.28 + 0.14 * uConnected), 0.0, 0.45));
    col = mix(col, mix(uCrown, uBloom, 0.45), clamp(outerBleed * (0.42 + 0.16 * uConnected), 0.0, 0.62));

    float3 volCol = mix(uCore, uMid, smoothstep(0.05, 0.72, lightTerm));
    volCol = mix(volCol, uCrown, smoothstep(0.50, 0.98, lightTerm) * 0.92);
    volCol = mix(volCol, uCore * (uDark > 0.5 ? 0.55 : 0.72), shadowCore * 0.62);
    volCol += uBloom * crescent * (uDark > 0.5 ? (0.26 + 0.08 * uConnected) : (0.20 + 0.06 * uConnected));

    col = mix(col, volCol, body * (uDark > 0.5 ? 0.94 : 0.88));

    if (wave + waveTrail > 0.001) {
        float3 waveCol = mix(uCrown, uBloom, 0.55);
        col += waveCol * (wave * 0.28 + waveTrail * 0.12) * (uDark > 0.5 ? 1.0 : 0.65);
        col += float3(1.0) * wave * (uDark > 0.5 ? 0.11 : 0.16);
    }

    float dither = (hash12(fragCoord) + hash12(fragCoord + float2(17.3, 31.7)) - 1.0) / 255.0;
    col += float3(dither);

    return half4(half3(clamp(col, 0.0, 1.0)), half(1.0));
}
"""
