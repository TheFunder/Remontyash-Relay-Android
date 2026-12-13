package com.remontyash.relay.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.ui.theme.LocalRelayColors
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Optical Obsidian Backdrop (v3.2.0):
 * - AGSL RuntimeShader (API 33+, HIGH/BALANCED) with vertical fluted refractive glass in upper-right,
 *   perspective isometric matrix of beveled obsidian glass tiles in foreground, cobalt chiaroscuro light,
 *   optical micro-grain, and full-screen physical connect ripple.
 * - Pre-allocated Compose Canvas fallback for API < 33 or LITE graphics mode.
 * - Zero background render loops when disconnected and idle (~0% GPU).
 */
@Composable
fun ObsidianBackdrop(
    dark: Boolean,
    connected: Boolean,
    graphicsQuality: GraphicsQuality,
    rippleProgress: Float,
    rippleOrigin: Offset,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var timeSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lifecycleOwner, connected, graphicsQuality) {
        if (!connected || graphicsQuality != GraphicsQuality.HIGH) {
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(50L)
                timeSec = (timeSec + 0.05f) % 1000f
            }
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && graphicsQuality != GraphicsQuality.LITE) {
        AgslObsidianBackdrop(
            dark = dark,
            connected = connected,
            timeSec = timeSec,
            rippleProgress = rippleProgress,
            rippleOrigin = rippleOrigin,
            modifier = modifier,
        )
    } else {
        CanvasObsidianBackdrop(
            dark = dark,
            connected = connected,
            rippleProgress = rippleProgress,
            rippleOrigin = rippleOrigin,
            modifier = modifier,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslObsidianBackdrop(
    dark: Boolean,
    connected: Boolean,
    timeSec: Float,
    rippleProgress: Float,
    rippleOrigin: Offset,
    modifier: Modifier = Modifier,
) {
    val shader = remember { runCatching { RuntimeShader(OBSIDIAN_AGSL) }.getOrNull() }
    if (shader == null) {
        CanvasObsidianBackdrop(dark, connected, rippleProgress, rippleOrigin, modifier)
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }

    Canvas(modifier = modifier.fillMaxSize().graphicsLayer()) {
        val w = max(size.width, 1f)
        val h = max(size.height, 1f)
        val ox = if (rippleOrigin == Offset.Zero) w * 0.24f else rippleOrigin.x
        val oy = if (rippleOrigin == Offset.Zero) h * 0.34f else rippleOrigin.y
        shader.setFloatUniform("uRes", w, h)
        shader.setFloatUniform("uTime", timeSec)
        shader.setFloatUniform("uConnected", if (connected) 1f else 0f)
        shader.setFloatUniform("uRippleOrigin", ox, oy)
        shader.setFloatUniform("uRippleProg", rippleProgress)
        shader.setFloatUniform("uDark", if (dark) 1f else 0f)
        drawRect(brush = brush)
    }
}

@Composable
private fun CanvasObsidianBackdrop(
    dark: Boolean,
    connected: Boolean,
    rippleProgress: Float,
    rippleOrigin: Offset,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val tilePath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize().graphicsLayer()) {
        drawRect(color = colors.bgBase)

        val w = max(size.width, 1f)
        val h = max(size.height, 1f)
        val rp = rippleProgress.coerceIn(0f, 1f)
        val rippling = rp in 0.002f..0.998f
        val origin = if (rippleOrigin == Offset.Zero) Offset(w * 0.24f, h * 0.34f) else rippleOrigin
        val maxRad = hypot(w, h) * 1.15f
        val waveRadius = rp.pow(0.74f) * maxRad
        val waveFade = if (rippling) ((1f - rp) * (rp / 0.08f).coerceIn(0f, 1f)) else 0f

        // Upper-right cobalt volumetric + subtle vertical fluted glass ribs
        val fluteWidth = w * 0.48f
        val fluteStartX = w - fluteWidth
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.cobalt.copy(alpha = if (connected) 0.22f else 0.14f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.78f, h * 0.24f),
                radius = w * 0.65f,
            ),
            radius = w * 0.65f,
            center = Offset(w * 0.78f, h * 0.24f),
        )

        val ribPitch = 13.dp.toPx()
        var rx = fluteStartX
        while (rx < w) {
            val fadeX = ((rx - fluteStartX) / fluteWidth).coerceIn(0f, 1f)
            val distWaveRib = kotlin.math.abs(rx - (origin.x + waveRadius * 0.6f))
            val ribWave = if (rippling) exp(-((distWaveRib / (w * 0.14f)).pow(2))) * waveFade else 0f
            val alpha = (0.045f + 0.06f * ribWave) * fadeX * (if (dark) 1f else 0.7f)
            drawLine(
                color = colors.fluteHighlight.copy(alpha = alpha),
                start = Offset(rx, h * 0.04f),
                end = Offset(rx, h * 0.56f),
                strokeWidth = 1.4.dp.toPx(),
            )
            rx += ribPitch
        }

        // Foreground isometric beveled obsidian glass tile matrix (lower-right focus)
        val step = 68.dp.toPx()
        val halfDiag = step * 0.44f
        val startY = h * 0.52f
        val cos45 = 0.70710677f
        val lightCenter = Offset(w * 0.76f, h * 0.78f)
        val cols = (w / step).toInt() + 3
        val rows = ((h - startY) / (step * 0.52f)).toInt() + 3

        for (r in 0..rows) {
            for (c in -1..cols) {
                val cx = c * step + (if (r % 2 == 1) step * 0.5f else 0f)
                val cy = startY + r * step * 0.52f
                val distPool = hypot(cx - lightCenter.x, cy - lightCenter.y) / (w * 0.72f)
                val pool = exp(-distPool * distPool * 2.4f)
                val distWave = kotlin.math.abs(hypot(cx - origin.x, cy - origin.y) - waveRadius)
                val waveHit = if (rippling) exp(-((distWave / (w * 0.16f)).pow(2))) * waveFade else 0f

                val energy = (pool * (if (connected) 0.95f else 0.75f) + waveHit * 1.1f).coerceIn(0f, 1.35f)
                val perspectiveY = 0.62f + 0.32f * ((cy - startY) / max(h - startY, 1f))
                val dx = halfDiag * cos45 * 1.16f
                val dy = halfDiag * cos45 * perspectiveY

                tilePath.reset()
                tilePath.moveTo(cx, cy - dy)
                tilePath.lineTo(cx + dx, cy)
                tilePath.lineTo(cx, cy + dy)
                tilePath.lineTo(cx - dx, cy)
                tilePath.close()

                val fillColor = if (dark) {
                    Color(
                        red = (0.025f + 0.10f * energy).coerceIn(0f, 1f),
                        green = (0.035f + 0.28f * energy).coerceIn(0f, 1f),
                        blue = (0.060f + 0.62f * energy).coerceIn(0f, 1f),
                        alpha = 0.92f,
                    )
                } else {
                    Color(
                        red = (0.86f - 0.18f * energy).coerceIn(0f, 1f),
                        green = (0.90f - 0.08f * energy).coerceIn(0f, 1f),
                        blue = (0.96f).coerceIn(0f, 1f),
                        alpha = 0.92f,
                    )
                }
                drawPath(path = tilePath, color = fillColor)

                // Top-left bevel ice-rim catchlight
                val rimAlpha = (0.06f + 0.42f * energy).coerceIn(0f, 0.85f)
                drawLine(
                    color = Color(0xFFE2F2FF).copy(alpha = rimAlpha),
                    start = Offset(cx - dx, cy),
                    end = Offset(cx, cy - dy),
                    strokeWidth = 1.4.dp.toPx(),
                )
                drawLine(
                    color = colors.accent.copy(alpha = rimAlpha * 0.75f),
                    start = Offset(cx, cy - dy),
                    end = Offset(cx + dx, cy),
                    strokeWidth = 1.1.dp.toPx(),
                )
            }
        }

        // Full-screen physical light wavefront
        if (rippling) {
            drawCircle(
                color = colors.accent.copy(alpha = 0.28f * waveFade),
                radius = max(waveRadius, 1f),
                center = origin,
                style = Stroke(width = 36.dp.toPx()),
            )
            drawCircle(
                color = Color(0xFFE2F2FF).copy(alpha = 0.42f * waveFade),
                radius = max(waveRadius, 1f),
                center = origin,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

private const val OBSIDIAN_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uConnected;
uniform float2 uRippleOrigin;
uniform float uRippleProg;
uniform float uDark;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float tileBevel(float2 local, out float dTop) {
    dTop = sdRoundBox(local, float2(0.415), 0.075);
    float edge = clamp(-dTop / 0.072, 0.0, 1.0);
    return 1.0 - pow(max(1.0 - edge, 0.0001), 2.1);
}

half4 main(float2 fragCoord) {
    float2 res = max(uRes, float2(1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float2 aspectScale = float2(aspect, 1.0);
    float drift = uTime * (0.28 + 0.18 * uConnected);

    // Physical ripple wavefront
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
        float sigma = mix(0.045, 0.095, uRippleProg);
        wave = exp(-((dist - radius) * (dist - radius)) / (2.0 * sigma * sigma)) * fade;
        float r2 = max(radius - 0.11, 0.0);
        waveTrail = exp(-((dist - r2) * (dist - r2)) / (2.0 * (sigma * 0.85) * (sigma * 0.85))) * fade * 0.45;
    }

    float3 voidBase = uDark > 0.5 ? float3(0.018, 0.025, 0.044) : float3(0.922, 0.946, 0.980);
    float3 cobaltDeep = uDark > 0.5 ? float3(0.035, 0.135, 0.440) : float3(0.110, 0.340, 0.780);
    float3 cobaltBright = uDark > 0.5 ? float3(0.145, 0.415, 0.940) : float3(0.090, 0.440, 0.910);
    float3 cyanIce = uDark > 0.5 ? float3(0.220, 0.745, 0.975) : float3(0.020, 0.520, 0.820);
    float3 rimWhite = float3(0.880, 0.950, 1.000);

    float3 col = voidBase;

    // Cobalt directional underglow near Hero & bottom zone
    float2 heroDelta = (uv - float2(0.50, 0.30 + 0.015 * sin(drift * 0.6))) * float2(1.0, 1.45);
    float heroGlow = exp(-dot(heroDelta, heroDelta) * 4.5);
    col += cobaltDeep * heroGlow * mix(0.24, 0.44, uConnected) * (uDark > 0.5 ? 1.0 : 0.20);

    // Upper-right vertical fluted refractive glass (Ref 2)
    float ribPitch = max(res.x / 28.0, 26.0);
    float flutePhase = fract(fragCoord.x / ribPitch);
    float cyl = (flutePhase - 0.5) * 2.0;
    float refractedX = uv.x + cyl * 0.026;
    float fluteMask = smoothstep(0.28, 0.65, uv.x) * (1.0 - smoothstep(0.46, 0.78, uv.y));
    if (fluteMask > 0.002) {
        float ribbon = smoothstep(-0.25, 0.95, sin(uv.y * 5.2 - drift * 0.85 + sin(refractedX * 8.0) * 0.8)) * smoothstep(0.2, 0.95, refractedX);
        float caustic = pow(max(1.0 - abs(cyl + 0.16), 0.0001), 4.5);
        float ribSpec = smoothstep(0.82, 0.98, flutePhase) * 0.55 + smoothstep(0.14, 0.0, flutePhase) * 0.22;
        float ribGroove = smoothstep(0.06, 0.0, flutePhase) + smoothstep(0.95, 1.0, flutePhase);
        float3 fCol = mix(cobaltDeep, cobaltBright, 0.45 + 0.55 * ribbon);
        fCol = mix(fCol, cyanIce, 0.25 * uConnected + 0.50 * wave);
        float energy = 0.14 + 0.34 * ribbon + 0.20 * uConnected + 0.70 * (wave + waveTrail);
        if (uDark > 0.5) {
            col = mix(col, col * (1.0 - 0.38 * ribGroove) + fCol * energy * (0.45 + 0.65 * caustic) + rimWhite * ribSpec * (0.10 + 0.24 * ribbon + 0.35 * wave), fluteMask);
        } else {
            col = mix(col, col - float3(0.03 * ribGroove) + cobaltBright * energy * 0.20 * caustic + rimWhite * ribSpec * 0.26, fluteMask);
        }
    }

    // Perspective isometric beveled obsidian tile matrix (Ref 1)
    float horizon = smoothstep(0.28, 0.54, uv.y + 0.10 * (uv.x - 0.4));
    if (horizon > 0.002) {
        float py = uv.y - 0.20;
        float depth = 1.0 / max(py + 0.36, 0.10);
        float2 plane = float2((uv.x - 0.54) * aspect * depth * 0.72, depth * 0.98);
        float c45 = 0.70710678;
        float2 iso = float2(c45 * plane.x - c45 * plane.y, c45 * plane.x + c45 * plane.y) * 2.3 + float2(0.35, -0.25);
        float2 cell = floor(iso);
        float2 local = fract(iso) - 0.5;

        float dTop = 0.0;
        float hC = tileBevel(local, dTop);
        float dSide = sdRoundBox(local - float2(0.036, 0.044), float2(0.422), 0.078);
        float aa = clamp(0.011 * depth, 0.010, 0.034);
        float topMask = 1.0 - smoothstep(-aa, aa, dTop);
        float sideMask = (1.0 - smoothstep(-aa, aa, dSide)) * (1.0 - topMask);

        float eps = 0.006;
        float dummy = 0.0;
        float hX = tileBevel(local + float2(eps, 0.0), dummy);
        float hY = tileBevel(local + float2(0.0, eps), dummy);
        float3 normal = normalize(float3(-(hX - hC) / eps, -(hY - hC) / eps, 1.35));

        float cellSeed = hash12(cell);
        float2 lp1 = (uv - float2(0.76 + 0.02 * cos(drift * 0.6), 0.76)) * float2(1.1, 1.3);
        float2 lp2 = (uv - float2(0.35, 0.88)) * float2(1.2, 1.5);
        float pool = clamp((exp(-dot(lp1, lp1) * 3.8) + 0.65 * exp(-dot(lp2, lp2) * 4.5)) * (0.86 + 0.24 * cellSeed), 0.0, 1.25);

        float3 keyDir = normalize(float3(-0.48, -0.58, 0.66));
        float3 halfVec = normalize(keyDir + float3(0.0, 0.0, 1.0));
        float diff = clamp(dot(normal, keyDir), 0.0, 1.0);
        float spec = pow(max(dot(normal, halfVec), 0.0001), 26.0);
        float bevelEdge = smoothstep(-0.065, -0.004, dTop) * topMask;

        float2 waveIso = normalize(float2(c45 * waveDir.x - c45 * waveDir.y, c45 * waveDir.x + c45 * waveDir.y));
        float waveHit = clamp(dot(normal.xy, -waveIso) * 2.2 + 0.45, 0.0, 1.0);
        float rippleLight = wave * (0.75 + 1.45 * bevelEdge * waveHit) + waveTrail * 0.55;

        float3 tileFace;
        float3 tileRim;
        if (uDark > 0.5) {
            float sheen = pool * (0.25 + 0.75 * diff) + 0.14 * uConnected * diff;
            tileFace = float3(0.022, 0.028, 0.044)
                + cobaltDeep * sheen * 0.95
                + cobaltBright * pow(max(pool, 0.0001), 1.4) * (0.28 + 0.25 * diff)
                + mix(cobaltBright, cyanIce, 0.55) * rippleLight * 0.72
                + rimWhite * spec * (0.14 + 0.72 * pool + 0.55 * wave);
            tileRim = mix(float3(0.06, 0.12, 0.25), mix(cobaltBright, rimWhite, 0.78), clamp(pool * 0.95 + 0.20 * uConnected + 1.15 * wave, 0.0, 1.0));
        } else {
            tileFace = float3(0.86, 0.90, 0.955) + cobaltBright * (0.18 * pool * diff + 0.36 * rippleLight) + rimWhite * spec * (0.35 + 0.45 * pool);
            tileRim = mix(float3(0.72, 0.80, 0.92), cobaltBright, clamp(0.3 + 0.6 * pool + wave, 0.0, 1.0));
        }

        float3 gapCol = uDark > 0.5 ? float3(0.006, 0.008, 0.014) : float3(0.79, 0.84, 0.91);
        float3 matCol = mix(gapCol, tileRim * (uDark > 0.5 ? 0.52 : 0.85), sideMask);
        matCol = mix(matCol, tileFace, topMask);
        float innerRim = bevelEdge * clamp(dot(normal.xy, normalize(float2(-0.55, -0.68))) * 1.4 + 0.32, 0.0, 1.0);
        matCol += rimWhite * innerRim * (0.05 + 0.48 * pool + 0.12 * uConnected + 0.75 * rippleLight);
        col = mix(col, matCol, horizon);
    }

    if (wave + waveTrail > 0.001) {
        col += mix(cobaltBright, cyanIce, 0.58) * (wave * 0.26 + waveTrail * 0.12) * (uDark > 0.5 ? 1.0 : 0.6);
        col += rimWhite * wave * 0.08;
    }

    col += (hash12(fragCoord + fract(uTime * 11.3)) - 0.5) * 0.018;
    return half4(half3(clamp(col, 0.0, 1.0)), half(1.0));
}
"""
