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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.ConnectionState
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private data class Rgb(val r: Float, val g: Float, val b: Float)
private typealias MeshPalette = Array<Rgb>

private val DARK_BASE = Rgb(8f / 255f, 22f / 255f, 24f / 255f)
private val LIGHT_BASE = Rgb(224f / 255f, 238f / 255f, 244f / 255f)

private fun darkPalette(preset: BackdropPreset, conn: ConnectionState): MeshPalette = when (conn) {
    ConnectionState.Connecting, ConnectionState.Disconnecting -> arrayOf(
        Rgb(0.40f, 0.25f, 0.07f), Rgb(0.50f, 0.32f, 0.08f),
        Rgb(0.45f, 0.20f, 0.07f), Rgb(0.52f, 0.36f, 0.12f)
    )
    ConnectionState.Connected -> arrayOf(
        Rgb(0.05f, 0.40f, 0.30f), Rgb(0.06f, 0.34f, 0.45f),
        Rgb(0.12f, 0.45f, 0.25f), Rgb(0.08f, 0.48f, 0.40f)
    )
    is ConnectionState.Error -> arrayOf(
        Rgb(0.42f, 0.10f, 0.14f), Rgb(0.52f, 0.14f, 0.20f),
        Rgb(0.36f, 0.08f, 0.16f), Rgb(0.48f, 0.16f, 0.18f)
    )
    ConnectionState.Disconnected -> when (preset) {
        BackdropPreset.SPOTIFY_WRAPPED -> arrayOf(Rgb(0.03f, 0.46f, 0.36f), Rgb(0.04f, 0.42f, 0.56f), Rgb(0.06f, 0.58f, 0.44f), Rgb(0.08f, 0.34f, 0.62f))
        BackdropPreset.GRAPHITE_CORE -> arrayOf(Rgb(0.18f, 0.22f, 0.30f), Rgb(0.22f, 0.27f, 0.37f), Rgb(0.28f, 0.33f, 0.43f), Rgb(0.15f, 0.30f, 0.35f))
        BackdropPreset.KERNEL_MATRIX -> arrayOf(Rgb(0.05f, 0.33f, 0.22f), Rgb(0.06f, 0.42f, 0.30f), Rgb(0.10f, 0.37f, 0.18f), Rgb(0.05f, 0.30f, 0.38f))
        BackdropPreset.BIOS_MIDNIGHT -> arrayOf(Rgb(0.07f, 0.18f, 0.45f), Rgb(0.09f, 0.28f, 0.55f), Rgb(0.20f, 0.20f, 0.55f), Rgb(0.06f, 0.34f, 0.50f))
        BackdropPreset.THERMAL_THROTTLING -> arrayOf(Rgb(0.40f, 0.15f, 0.12f), Rgb(0.50f, 0.26f, 0.10f), Rgb(0.42f, 0.12f, 0.25f), Rgb(0.52f, 0.33f, 0.12f))
        BackdropPreset.CYBERDECK_CRT -> arrayOf(Rgb(0.30f, 0.12f, 0.48f), Rgb(0.08f, 0.30f, 0.52f), Rgb(0.46f, 0.12f, 0.38f), Rgb(0.10f, 0.42f, 0.48f))
        BackdropPreset.SILICON_FROST -> arrayOf(Rgb(0.10f, 0.28f, 0.45f), Rgb(0.14f, 0.40f, 0.56f), Rgb(0.22f, 0.46f, 0.58f), Rgb(0.28f, 0.48f, 0.56f))
    }
}

private fun lightPalette(preset: BackdropPreset, conn: ConnectionState): MeshPalette = when (conn) {
    ConnectionState.Connecting, ConnectionState.Disconnecting -> arrayOf(
        Rgb(0.92f, 0.72f, 0.42f), Rgb(0.945f, 0.785f, 0.48f),
        Rgb(0.93f, 0.68f, 0.45f), Rgb(0.96f, 0.84f, 0.60f)
    )
    ConnectionState.Connected -> arrayOf(
        Rgb(0.34f, 0.76f, 0.62f), Rgb(0.31f, 0.73f, 0.79f),
        Rgb(0.48f, 0.81f, 0.56f), Rgb(0.58f, 0.85f, 0.76f)
    )
    is ConnectionState.Error -> arrayOf(
        Rgb(0.91f, 0.49f, 0.54f), Rgb(0.935f, 0.58f, 0.62f),
        Rgb(0.86f, 0.41f, 0.48f), Rgb(0.95f, 0.67f, 0.70f)
    )
    ConnectionState.Disconnected -> when (preset) {
        BackdropPreset.SPOTIFY_WRAPPED -> arrayOf(Rgb(0.35f, 0.72f, 0.62f), Rgb(0.32f, 0.67f, 0.82f), Rgb(0.48f, 0.52f, 0.86f), Rgb(0.60f, 0.82f, 0.76f))
        BackdropPreset.GRAPHITE_CORE -> arrayOf(Rgb(0.68f, 0.72f, 0.78f), Rgb(0.61f, 0.66f, 0.73f), Rgb(0.74f, 0.78f, 0.84f), Rgb(0.81f, 0.84f, 0.89f))
        BackdropPreset.KERNEL_MATRIX -> arrayOf(Rgb(0.34f, 0.71f, 0.59f), Rgb(0.30f, 0.68f, 0.73f), Rgb(0.50f, 0.78f, 0.45f), Rgb(0.62f, 0.84f, 0.72f))
        BackdropPreset.BIOS_MIDNIGHT -> arrayOf(Rgb(0.42f, 0.56f, 0.89f), Rgb(0.36f, 0.70f, 0.89f), Rgb(0.54f, 0.58f, 0.91f), Rgb(0.66f, 0.78f, 0.94f))
        BackdropPreset.THERMAL_THROTTLING -> arrayOf(Rgb(0.91f, 0.61f, 0.46f), Rgb(0.93f, 0.72f, 0.42f), Rgb(0.89f, 0.53f, 0.54f), Rgb(0.95f, 0.80f, 0.62f))
        BackdropPreset.CYBERDECK_CRT -> arrayOf(Rgb(0.69f, 0.52f, 0.91f), Rgb(0.35f, 0.74f, 0.84f), Rgb(0.86f, 0.50f, 0.69f), Rgb(0.66f, 0.77f, 0.91f))
        BackdropPreset.SILICON_FROST -> arrayOf(Rgb(0.39f, 0.69f, 0.83f), Rgb(0.47f, 0.75f, 0.88f), Rgb(0.56f, 0.82f, 0.87f), Rgb(0.70f, 0.87f, 0.93f))
    }
}

private fun presetFrequency(preset: BackdropPreset): Float = when (preset) {
    BackdropPreset.SPOTIFY_WRAPPED -> 1.00f
    BackdropPreset.GRAPHITE_CORE -> 0.92f
    BackdropPreset.KERNEL_MATRIX -> 1.10f
    BackdropPreset.BIOS_MIDNIGHT -> 0.96f
    BackdropPreset.THERMAL_THROTTLING -> 1.06f
    BackdropPreset.CYBERDECK_CRT -> 1.16f
    BackdropPreset.SILICON_FROST -> 0.94f
}

private const val FBM_AGSL_SRC = """
uniform float2 uRes;
uniform float uTime;
uniform float uIntensity;
uniform float3 uPal0;
uniform float3 uPal1;
uniform float3 uPal2;
uniform float3 uPal3;
uniform float3 uBase;
uniform float uDark;
uniform float uFreq;

float hash(float2 p) {
    p = fract(p * float2(123.34, 345.45));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + float2(1.0, 0.0));
    float c = hash(i + float2(0.0, 1.0));
    float d = hash(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float2x2 rot(float a) {
    float c = cos(a);
    float s = sin(a);
    return float2x2(c, -s, s, c);
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = rot(0.62) * p * 2.03 + float2(11.7, 5.3);
        a *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - 0.5 * uRes) / max(uRes.y, 1.0);
    uv.y = -uv.y;
    float t = uTime * 2.15;
    float2 p = uv * (1.16 * uFreq) + float2(0.0, 0.12);

    float2 q = float2(
        fbm(p * 1.35 + float2(t * 0.065, -t * 0.038)),
        fbm(p * 1.35 + float2(5.2, 1.3) - float2(t * 0.048, t * 0.032))
    );
    float2 r = float2(
        fbm(p * 1.9 + q * 1.55 + float2(t * 0.088, t * 0.044)),
        fbm(p * 1.8 + q * 1.35 + float2(-t * 0.062, t * 0.072))
    );
    float f = fbm(p * 1.08 + r * 1.28 + q * 0.25);
    float breath = 0.5 + 0.5 * sin(t * 0.22 + f * 3.2);

    float2 a0 = float2(-0.62 + 0.19 * sin(t * 0.08), 0.46 + 0.12 * cos(t * 0.06));
    float2 a1 = float2(0.70 + 0.16 * cos(t * 0.055 + 1.7), 0.30 + 0.14 * sin(t * 0.072));
    float2 a2 = float2(-0.24 + 0.22 * sin(t * 0.04 + 3.1), -0.58 + 0.12 * cos(t * 0.052));
    float2 a3 = float2(0.48 + 0.20 * sin(t * 0.064 + 4.4), -0.36 + 0.20 * cos(t * 0.045));

    float d0 = exp(-1.95 * length(uv - a0 - r * 0.24));
    float d1 = exp(-2.30 * length(uv - a1 + q * 0.20));
    float d2 = exp(-2.15 * length(uv - a2 - q * 0.22));
    float d3 = exp(-2.45 * length(uv - a3 + r * 0.18));

    float w0 = d0 * (0.5 + 0.5 * smoothstep(0.22, 0.90, f));
    float w1 = d1 * (0.45 + 0.55 * smoothstep(0.18, 0.85, r.x));
    float w2 = d2 * (0.5 + 0.5 * smoothstep(0.22, 0.90, 1.0 - r.y));
    float w3 = d3 * (0.45 + 0.55 * smoothstep(0.18, 0.90, q.x));
    float wsum = max(0.0001, w0 + w1 + w2 + w3);

    float3 mesh = (uPal0 * w0 + uPal1 * w1 + uPal2 * w2 + uPal3 * w3) / wsum;
    mesh = mix(mesh, (uPal0 + uPal1 + uPal2 + uPal3) * 0.25, 0.16 + 0.12 * breath);

    float band = smoothstep(0.24, 0.92, fbm(p * 0.62 + q * 0.6 + float2(t * 0.02, 0.0)));
    mesh += (uPal2 * 0.30 + uPal1 * 0.18) * band * 0.44;
    float ribbon = sin((uv.x * 2.1 + uv.y * 0.8 + f * 3.6 + t * 0.13) * 3.14159);
    ribbon = smoothstep(0.68, 1.0, ribbon) * smoothstep(0.08, 0.92, f);
    mesh += uPal3 * ribbon * 0.11;

    float grain = hash(fragCoord + fract(t) * 91.7) - 0.5;
    mesh += grain * 0.0025;

    float inten = mix(0.42, 1.0, clamp(uIntensity, 0.0, 1.0));
    float3 col = mix(uBase, mesh, inten);
    col = mix(uBase, col, mix(0.86, 1.0, inten));

    float vig = smoothstep(1.48, 0.25, length(uv * float2(0.82, 1.05)));
    col *= mix(0.84, 1.0, vig);
    col += float3(0.045, 0.11, 0.11) * exp(-2.2 * length(uv - float2(-0.75, 0.62))) * mix(0.4, 1.0, uDark);

    return half4(clamp(col, 0.0, 1.0), 1.0);
}
"""

@Composable
fun LivingBackdrop(
    dark: Boolean,
    preset: BackdropPreset,
    intensity: Int,
    animated: Boolean,
    connection: ConnectionState,
    modifier: Modifier = Modifier,
) {
    val targetPalette = remember(dark, preset, connection) {
        if (dark) darkPalette(preset, connection) else lightPalette(preset, connection)
    }
    val curPalette = remember {
        Array(4) { i -> floatArrayOf(targetPalette[i].r, targetPalette[i].g, targetPalette[i].b) }
    }

    var simTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(animated, targetPalette) {
        var lastNs = withFrameNanos { it }
        while (true) {
            val frameNs = withFrameNanos { it }
            val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNs = frameNs
            if (animated) {
                simTime += dt
            }
            val blend = 1f - exp(-dt * 4.5f)
            var settling = false
            for (i in 0..3) {
                val tr = targetPalette[i].r
                val tg = targetPalette[i].g
                val tb = targetPalette[i].b
                val dr = tr - curPalette[i][0]
                val dg = tg - curPalette[i][1]
                val db = tb - curPalette[i][2]
                if (kotlin.math.abs(dr) > 0.001f || kotlin.math.abs(dg) > 0.001f || kotlin.math.abs(db) > 0.001f) {
                    settling = true
                }
                curPalette[i][0] += dr * blend
                curPalette[i][1] += dg * blend
                curPalette[i][2] += db * blend
            }
            if (!animated && !settling) {
                // Keep low-cost wait only when palette changes or animated resumes
                kotlinx.coroutines.awaitCancellation()
            }
        }
    }

    val intensityNorm = (intensity.coerceIn(0, 100) / 100f)
    val base = if (dark) DARK_BASE else LIGHT_BASE
    val freq = presetFrequency(preset)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslMeshBackdrop(
            modifier = modifier.fillMaxSize(),
            simTime = simTime,
            intensity = intensityNorm,
            curPalette = curPalette,
            base = base,
            dark = dark,
            freq = freq,
        )
    } else {
        FallbackMeshBackdrop(
            modifier = modifier.fillMaxSize(),
            simTime = simTime,
            intensity = intensityNorm,
            curPalette = curPalette,
            base = base,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslMeshBackdrop(
    modifier: Modifier,
    simTime: Float,
    intensity: Float,
    curPalette: Array<FloatArray>,
    base: Rgb,
    dark: Boolean,
    freq: Float,
) {
    val shader = remember { RuntimeShader(FBM_AGSL_SRC) }
    val brush = remember(shader) { ShaderBrush(shader) }

    Canvas(modifier = modifier) {
        shader.setFloatUniform("uRes", size.width, size.height)
        shader.setFloatUniform("uTime", simTime)
        shader.setFloatUniform("uIntensity", intensity)
        shader.setFloatUniform("uPal0", curPalette[0][0], curPalette[0][1], curPalette[0][2])
        shader.setFloatUniform("uPal1", curPalette[1][0], curPalette[1][1], curPalette[1][2])
        shader.setFloatUniform("uPal2", curPalette[2][0], curPalette[2][1], curPalette[2][2])
        shader.setFloatUniform("uPal3", curPalette[3][0], curPalette[3][1], curPalette[3][2])
        shader.setFloatUniform("uBase", base.r, base.g, base.b)
        shader.setFloatUniform("uDark", if (dark) 1f else 0f)
        shader.setFloatUniform("uFreq", freq)
        drawRect(brush = brush)
    }
}

@Composable
private fun FallbackMeshBackdrop(
    modifier: Modifier,
    simTime: Float,
    intensity: Float,
    curPalette: Array<FloatArray>,
    base: Rgb,
) {
    Canvas(modifier = modifier) {
        drawRect(color = Color(base.r, base.g, base.b, 1f))
        val t = simTime * 2.15f
        val centers = arrayOf(
            Offset(size.width * (0.20f + 0.14f * sin(t * 0.08f)), size.height * (0.18f + 0.09f * cos(t * 0.06f))),
            Offset(size.width * (0.82f + 0.12f * cos(t * 0.055f + 1.7f)), size.height * (0.30f + 0.11f * sin(t * 0.072f))),
            Offset(size.width * (0.35f + 0.15f * sin(t * 0.04f + 3.1f)), size.height * (0.78f + 0.10f * cos(t * 0.052f))),
            Offset(size.width * (0.75f + 0.14f * sin(t * 0.064f + 4.4f)), size.height * (0.70f + 0.12f * cos(t * 0.045f))),
        )
        val radius = maxOf(size.width, size.height) * 0.78f
        val alpha = 0.42f + 0.52f * intensity
        for (i in 0..3) {
            val c = Color(curPalette[i][0], curPalette[i][1], curPalette[i][2], alpha)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c, c.copy(alpha = alpha * 0.35f), Color.Transparent),
                    center = centers[i],
                    radius = radius,
                ),
                radius = radius,
                center = centers[i],
            )
        }
    }
}
