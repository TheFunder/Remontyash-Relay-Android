package com.remontyash.relay.ui.components

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.ui.theme.LocalRelayColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Holds smoothed tilt-reactive light direction offsets (-1f..1f).
 * Updated only while the app is RESUMED and effective graphics quality is HIGH.
 */
@Stable
class TiltSpecularState {
    var tiltX by mutableFloatStateOf(-0.32f)
    var tiltY by mutableFloatStateOf(-0.56f)
}

val LocalTiltSpecularState = staticCompositionLocalOf<TiltSpecularState?> { null }
val LocalEffectiveGraphicsQuality = staticCompositionLocalOf { GraphicsQuality.BALANCED }

@Composable
fun rememberTiltSpecularState(enabled: Boolean): TiltSpecularState {
    val state = remember { TiltSpecularState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            state.tiltX = -0.32f
            state.tiltY = -0.56f
            return@DisposableEffect onDispose { }
        }
        val sensorManager = runCatching {
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }.getOrNull()
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose { }
        }

        val rotMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var registered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3) return
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orientation)
                // pitch (-PI/2..PI/2), roll (-PI..PI) -> subtle specular offset
                val targetX = (-(orientation[2] / 0.85f)).coerceIn(-0.95f, 0.95f)
                val targetY = (-(orientation[1] / 0.85f) - 0.25f).coerceIn(-0.95f, 0.95f)
                val alpha = 0.12f
                state.tiltX += (targetX - state.tiltX) * alpha
                state.tiltY += (targetY - state.tiltY) * alpha
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            if (!registered) {
                registered = runCatching {
                    sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                }.getOrDefault(false)
            }
        }

        fun unregister() {
            if (registered) {
                runCatching { sensorManager.unregisterListener(listener) }
                registered = false
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return state
}

/**
 * Liquid Glass 2.0 optical bezel modifier:
 * - API 33+ & HIGH effective quality: AGSL sdRoundRect bezel refraction, micro chromatic rim (~0.8 px
 *   strictly along the outer edge, zero rainbow wash), and tilt-reactive specular highlight.
 * - API 26-32 / BALANCED / LITE: clean O(1) hairline gradient rim border fallback.
 */
fun Modifier.liquidGlassBezel(
    radius: Dp,
    specularTop: Color,
    specularBottom: Color,
    borderColor: Color,
    dark: Boolean,
    accentGlow: Boolean = false,
    accentColor: Color = Color.Transparent,
    isModal: Boolean = false,
): Modifier = composed {
    val quality = LocalEffectiveGraphicsQuality.current
    val tilt = LocalTiltSpecularState.current
    val shape = remember(radius) { RoundedCornerShape(radius) }
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        quality == GraphicsQuality.HIGH &&
        !isModal

    if (useAgsl) {
        val shader = remember { runCatching { RuntimeShader(LIQUID_GLASS_BEZEL_AGSL) }.getOrNull() }
        if (shader != null) {
            val brush = remember(shader) { ShaderBrush(shader) }
            val accentMix = if (accentGlow) 1f else 0f
            return@composed this.drawWithCache {
                val radiusPx = radius.toPx()
                val strokePx = 0.85.dp.toPx().coerceAtLeast(1f)
                onDrawWithContent {
                    drawContent()
                    drawAgslBezel(
                        shader = shader,
                        brush = brush,
                        radiusPx = radiusPx,
                        strokePx = strokePx,
                        dark = dark,
                        lightX = tilt?.tiltX ?: -0.32f,
                        lightY = tilt?.tiltY ?: -0.56f,
                        accentMix = accentMix,
                        accentColor = accentColor,
                    )
                }
            }
        }
    }

    val rimBrush = remember(specularTop, borderColor, specularBottom) {
        Brush.linearGradient(colors = listOf(specularTop, borderColor, specularBottom))
    }
    this.border(BorderStroke(0.75.dp, rimBrush), shape)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAgslBezel(
    shader: RuntimeShader,
    brush: ShaderBrush,
    radiusPx: Float,
    strokePx: Float,
    dark: Boolean,
    lightX: Float,
    lightY: Float,
    accentMix: Float,
    accentColor: Color,
) {
    val w = max(size.width, 1f)
    val h = max(size.height, 1f)
    shader.setFloatUniform("uRes", w, h)
    shader.setFloatUniform("uRadius", radiusPx.coerceAtMost(minOf(w, h) * 0.5f))
    shader.setFloatUniform("uRimPx", strokePx)
    shader.setFloatUniform("uLightDir", lightX, lightY)
    shader.setFloatUniform("uDark", if (dark) 1f else 0f)
    shader.setFloatUniform("uAccentMix", accentMix)
    shader.setFloatUniform("uAccent", accentColor.red, accentColor.green, accentColor.blue)
    drawRect(brush = brush)
}

private const val LIQUID_GLASS_BEZEL_AGSL = """
uniform float2 uRes;
uniform float uRadius;
uniform float uRimPx;
uniform float2 uLightDir;
uniform float uDark;
uniform float uAccentMix;
uniform float3 uAccent;

float sdRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float2 sdNormal(float2 p, float2 b, float r) {
    float eps = 1.0;
    float dx = sdRoundRect(p + float2(eps, 0.0), b, r) - sdRoundRect(p - float2(eps, 0.0), b, r);
    float dy = sdRoundRect(p + float2(0.0, eps), b, r) - sdRoundRect(p - float2(0.0, eps), b, r);
    float len = max(length(float2(dx, dy)), 0.0001);
    return float2(dx, dy) / len;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uRes * 0.5;
    float2 p = fragCoord - halfSize;
    float d = sdRoundRect(p, halfSize, uRadius);

    // Strictly on the glass edge/bezel; interior stays 100% transparent for crisp text.
    if (d > 0.75 || d < -9.0) {
        return half4(0.0);
    }

    float2 n = sdNormal(p, halfSize, uRadius);
    float2 ld = normalize(uLightDir + float2(0.0001, -0.0001));
    float specAlign = max(dot(n, ld), 0.0);
    float backAlign = max(dot(n, -ld), 0.0);

    // Outer optical rim (hairline) + soft inner refraction lip.
    float rim = 1.0 - smoothstep(0.0, max(uRimPx * 1.35, 1.0), abs(d + uRimPx * 0.45));
    float innerLip = exp(-max(-d, 0.0) * 0.62) * smoothstep(-8.5, -0.6, d);

    // Ultra-delicate micro chromatic rim (~0.75 px dispersion strictly on edge, zero rainbow wash).
    float dWarm = sdRoundRect(p - n * 0.75, halfSize, uRadius);
    float dCool = sdRoundRect(p + n * 0.75, halfSize, uRadius);
    float rimWarm = 1.0 - smoothstep(0.0, max(uRimPx * 1.1, 0.9), abs(dWarm + uRimPx * 0.45));
    float rimCool = 1.0 - smoothstep(0.0, max(uRimPx * 1.1, 0.9), abs(dCool + uRimPx * 0.45));
    float dispStrength = uDark > 0.5 ? 0.065 : 0.042;
    float3 chromaPremul = float3(rimWarm * 0.90, rim * 0.48, rimCool * 1.0) * dispStrength * (0.35 + 0.65 * specAlign);
    float chromaAlpha = max(max(chromaPremul.r, chromaPremul.g), chromaPremul.b);

    float specPower = pow(max(specAlign, 0.0001), 2.8);
    float baseRimAlpha = uDark > 0.5 ? 0.11 : 0.16;
    float specAlpha = (uDark > 0.5 ? 0.22 : 0.26) * specPower;
    float backWeight = uDark > 0.5 ? 0.08 : (0.05 + uAccentMix * 0.08);
    float lipAlpha = (uDark > 0.5 ? 0.04 : 0.05) * innerLip * (0.25 + 0.75 * specAlign);

    float3 rimBase = float3(1.0);
    float3 backCol = mix(rimBase, uAccent, uAccentMix * 0.50);

    float mainRimAlpha = rim * (baseRimAlpha + specAlpha);
    float backRimAlpha = rim * backAlign * backWeight;
    float3 outRgb = rimBase * (mainRimAlpha + lipAlpha) + backCol * backRimAlpha + chromaPremul;
    float outA = clamp(mainRimAlpha + backRimAlpha + lipAlpha + chromaAlpha, 0.0, 0.42);
    // AGSL/SkSL strictly requires premultiplied alpha (rgb <= a).
    return half4(half3(clamp(outRgb, 0.0, outA)), half(outA));
}
"""

/**
 * Smooth organic wavy progress indicator (zero dependency on newer Material3 expressive APIs).
 * Pass [progress] in 0f..1f for determinate wave fill, or null for gentle indeterminate wave.
 */
@Composable
fun WavyProgressIndicator(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    color: Color = LocalRelayColors.current.accent,
    trackColor: Color = LocalRelayColors.current.item,
    strokeWidth: Dp = 3.dp,
    amplitude: Dp = 2.4.dp,
) {
    val quality = LocalEffectiveGraphicsQuality.current
    val phase = if (quality != GraphicsQuality.LITE) {
        val transition = rememberInfiniteTransition(label = "wavy_progress")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave_phase",
        ).value
    } else {
        0f
    }
    val wavePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height((amplitude * 2) + strokeWidth + 2.dp),
    ) {
        val strokePx = strokeWidth.toPx()
        val ampPx = if (quality == GraphicsQuality.LITE) 0f else amplitude.toPx()
        val cy = size.height * 0.5f
        val left = strokePx * 0.5f
        val right = (size.width - strokePx * 0.5f).coerceAtLeast(left)
        val span = (right - left).coerceAtLeast(1f)

        // Straight subtle track
        drawLine(
            color = trackColor,
            start = Offset(left, cy),
            end = Offset(right, cy),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )

        val segStart: Float
        val segEnd: Float
        if (progress != null) {
            segStart = left
            segEnd = left + span * progress.coerceIn(0f, 1f)
        } else {
            val t = phase / (2f * PI).toFloat()
            val head = (t * 1.35f).coerceIn(0f, 1f)
            val tail = (head - 0.42f).coerceIn(0f, 1f)
            segStart = left + span * tail
            segEnd = left + span * head
        }
        val activeLen = segEnd - segStart
        if (activeLen <= 1f) return@Canvas

        wavePath.reset()
        val wavelengthPx = 22.dp.toPx().coerceAtLeast(8f)
        val steps = (activeLen / 3f).toInt().coerceIn(8, 96)
        for (i in 0..steps) {
            val f = i.toFloat() / steps.toFloat()
            val x = segStart + activeLen * f
            val edgeFade = sin(f * PI.toFloat()).coerceIn(0f, 1f)
            val y = cy + sin((x / wavelengthPx) * 2f * PI.toFloat() - phase) * ampPx * edgeFade
            if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
        }

        drawPath(
            path = wavePath,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

/**
 * Wraps modal/dialog card content with native predictive back animation (smooth scale + edge shift).
 */
@Composable
fun PredictiveBackDialogContainer(
    enabled: Boolean = true,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var backProgress by remember { mutableFloatStateOf(0f) }
    var swipeDir by remember { mutableFloatStateOf(1f) }

    PredictiveBackHandler(enabled = enabled) { progress: Flow<BackEventCompat> ->
        try {
            progress.collect { event ->
                backProgress = event.progress.coerceIn(0f, 1f)
                swipeDir = if (event.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
            }
            backProgress = 0f
            onDismiss()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = backProgress
            val s = 1f - 0.08f * p
            scaleX = s
            scaleY = s
            translationX = swipeDir * 28.dp.toPx() * p
            alpha = 1f - 0.22f * p
        },
    ) {
        content()
    }
}
