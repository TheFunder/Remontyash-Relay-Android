package com.remontyash.relay.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.remontyash.relay.data.GraphicsQuality
import com.remontyash.relay.ui.theme.LocalGraphicsQuality
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class SnowLayer { FAR, MID, NEAR }

private data class Flake(
    var nx: Float,
    var ny: Float,
    val layer: SnowLayer,
    val radius: Float,
    val fallSpeed: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val phase: Float,
    var spin: Float,
    val spinSpeed: Float,
    val crystal: Boolean,
    val alpha: Int,
    val driftWeight: Float,
)

private const val POOL_SIZE = 100
private const val DRIFT_BINS = 140
private const val RENDER_SAMPLES = 96
private const val MAX_DRIFT_DP = 76f
private const val TARGET_ACCUM_SECONDS = 18_000f
private const val TAU = (PI * 2.0).toFloat()
private val KERNEL_OFFSETS = intArrayOf(-3, -2, -1, 0, 1, 2, 3)
private val KERNEL_WEIGHTS = floatArrayOf(0.07f, 0.13f, 0.19f, 0.22f, 0.19f, 0.13f, 0.07f)

private class DeterministicRng(seed: Int) {
    private var state = seed.toUInt()
    fun nextFloat(): Float {
        state += 0x6d2b79f5u
        var t = state
        t = (t xor (t shr 15)) * (t or 1u)
        t = t xor (t + (t xor (t shr 7)) * (t or 61u))
        return ((t xor (t shr 14)).toLong().toDouble() / 4294967296.0).toFloat()
    }
}

private class SnowSimulation {
    private val rng = DeterministicRng(0x5eedf00d)
    val drifts = FloatArray(DRIFT_BINS)
    val flakes = Array(POOL_SIZE) { i ->
        val layer = when {
            i < 45 -> SnowLayer.FAR
            i < 80 -> SnowLayer.MID
            else -> SnowLayer.NEAR
        }
        spawnFlake(layer, 700f).apply {
            nx = rng.nextFloat()
            ny = rng.nextFloat()
        }
    }
    var elapsed = 0f
    var stormIntensity = 0.15f
    var windVx = 8f

    fun clearDrifts() {
        drifts.fill(0f)
    }

    private fun spawnFlake(layer: SnowLayer, refH: Float): Flake {
        val r = rng.nextFloat()
        val s = rng.nextFloat()
        val radius: Float
        val speed: Float
        val sway: Float
        val swayFreq: Float
        val alpha: Int
        val weight: Float
        var crystal = false
        when (layer) {
            SnowLayer.FAR -> {
                radius = 1.1f + r * 0.9f
                speed = 20f + s * 15f
                sway = 5f + rng.nextFloat() * 7f
                swayFreq = 0.65f + rng.nextFloat() * 0.55f
                alpha = 60 + (rng.nextFloat() * 52f).toInt()
                weight = 0.35f
            }
            SnowLayer.MID -> {
                radius = 2.0f + r * 1.4f
                speed = 38f + s * 26f
                sway = 10f + rng.nextFloat() * 12f
                swayFreq = 0.85f + rng.nextFloat() * 0.75f
                alpha = 118 + (rng.nextFloat() * 68f).toInt()
                weight = 0.75f
            }
            SnowLayer.NEAR -> {
                crystal = rng.nextFloat() > 0.40f
                radius = if (crystal) 4.2f + r * 2.6f else 3.1f + r * 2.0f
                speed = 60f + s * 42f
                sway = 14f + rng.nextFloat() * 15f
                swayFreq = 1.05f + rng.nextFloat() * 0.85f
                alpha = 160 + (rng.nextFloat() * 76f).toInt()
                weight = 1.15f
            }
        }
        return Flake(
            nx = rng.nextFloat(),
            ny = -(radius / maxOf(refH, 640f)) - rng.nextFloat() * 0.035f,
            layer = layer,
            radius = radius,
            fallSpeed = speed,
            swayAmp = sway,
            swayFreq = swayFreq,
            phase = rng.nextFloat() * TAU,
            spin = rng.nextFloat() * TAU,
            spinSpeed = (if (rng.nextFloat() >= 0.5f) 1f else -1f) * (0.45f + rng.nextFloat() * 0.95f),
            crystal = crystal,
            alpha = alpha,
            driftWeight = weight,
        )
    }

    fun step(dtRaw: Float, widthPx: Float, heightPx: Float, density: Float, maxFlakes: Int) {
        if (widthPx < 100f || heightPx < 100f) return
        val dt = dtRaw.coerceIn(0f, 0.08f)
        elapsed += dt

        val t = elapsed
        val baseWave = 0.5f + 0.5f * sin(t * (TAU / 116f) - 1.1f)
        val modWave = 0.5f + 0.5f * sin(t * (TAU / 49f) + 0.7f)
        val stormRaw = 0.65f * baseWave + 0.35f * modWave
        val storm = ((stormRaw - 0.18f) / 0.76f).coerceIn(0f, 1f).pow(1.35f)
        stormIntensity = storm

        val calmBreeze = 12f * sin(t * (TAU / 29f))
        val gust = 0.5f + 0.5f * sin(t * (TAU / 13f) + 0.4f)
        val blizzardWind = 95f + 115f * storm + 40f * storm * gust
        val dir = if (sin(t * (TAU / 240f)) >= -0.35f) 1f else -0.85f
        windVx = calmBreeze * (1f - storm) + dir * blizzardWind * storm

        val minFlakes = (maxFlakes * 0.48f).roundToInt().coerceAtLeast(12)
        val activeCount = (minFlakes + (maxFlakes - minFlakes) * storm).roundToInt().coerceIn(1, POOL_SIZE)
        val refW = maxOf(widthPx, 480f)
        val refH = maxOf(heightPx, 640f)
        val maxDriftPx = min(heightPx * 0.16f, MAX_DRIFT_DP * density)
        val baseDeposit = (maxDriftPx / TARGET_ACCUM_SECONDS) * 2.8f

        for (i in 0 until activeCount) {
            val f = flakes[i]
            val layerWind = when (f.layer) {
                SnowLayer.FAR -> 0.35f
                SnowLayer.MID -> 0.72f
                SnowLayer.NEAR -> 1.15f
            }
            val speedMul = 1f + storm * 0.85f
            val sway = sin(t * f.swayFreq + f.phase) * f.swayAmp * density
            val turb = cos(t * 3.1f + f.phase * 2.3f) * 22f * storm * density
            val vx = windVx * density * layerWind + sway + turb
            val vy = f.fallSpeed * density * speedMul

            f.nx = (((f.nx + (vx / refW) * dt) % 1f) + 1f) % 1f
            f.ny += (vy / refH) * dt
            f.spin = (f.spin + f.spinSpeed * (1f + storm * 0.6f) * dt) % TAU

            val bin = (f.nx * (DRIFT_BINS - 1)).roundToInt().coerceIn(0, DRIFT_BINS - 1)
            val dh = min(drifts[bin], maxDriftPx)
            val surfaceNy = 1f - dh / heightPx
            if (f.ny >= surfaceNy) {
                deposit(f.nx, f.driftWeight, baseDeposit, maxDriftPx)
                flakes[i] = spawnFlake(f.layer, refH)
            }
        }
        relaxDrifts(dt, maxDriftPx)
    }

    private fun deposit(nx: Float, weight: Float, baseDeposit: Float, maxDrift: Float) {
        val x = nx.coerceIn(0f, 1f)
        val center = (x * (DRIFT_BINS - 1)).roundToInt()
        val duneShape = 0.62f +
            0.46f * abs(cos(x * TAU * 1.45f - 0.6f)) +
            0.34f * (abs(x - 0.5f) * 2f).pow(1.4f)
        val amount = baseDeposit * (0.72f + 0.58f * stormIntensity) * weight * duneShape * 7.5f
        for (i in KERNEL_OFFSETS.indices) {
            val idx = (center + KERNEL_OFFSETS[i]).coerceIn(0, DRIFT_BINS - 1)
            drifts[idx] = min(drifts[idx] + amount * KERNEL_WEIGHTS[i], maxDrift)
        }
    }

    private fun relaxDrifts(dt: Float, maxDrift: Float) {
        val maxSlope = 1.6f
        val blend = min(dt * 4.5f, 0.45f)
        for (i in 0 until DRIFT_BINS - 1) {
            val diff = drifts[i] - drifts[i + 1]
            if (abs(diff) > maxSlope) {
                val excess = (abs(diff) - maxSlope) * 0.48f * maxOf(blend, 0.22f)
                if (diff > 0f) {
                    drifts[i] -= excess
                    drifts[i + 1] = min(drifts[i + 1] + excess, maxDrift)
                } else {
                    drifts[i] = min(drifts[i] + excess, maxDrift)
                    drifts[i + 1] -= excess
                }
            }
        }
    }

    fun sampleDrift(u: Float): Float {
        val pos = u.coerceIn(0f, 1f) * (DRIFT_BINS - 1)
        val i0 = pos.toInt().coerceIn(0, DRIFT_BINS - 1)
        val i1 = (i0 + 1).coerceIn(0, DRIFT_BINS - 1)
        val frac = pos - i0
        return drifts[i0] * (1f - frac) + drifts[i1] * frac
    }
}

@Composable
fun SnowOverlay(
    enabled: Boolean,
    dark: Boolean,
    resetToken: Int,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val quality = LocalGraphicsQuality.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val maxFlakes = when (quality) {
        GraphicsQuality.HIGH -> POOL_SIZE
        GraphicsQuality.BALANCED -> 55
        GraphicsQuality.LITE -> 24
    }
    val frameStepNs = when (quality) {
        GraphicsQuality.HIGH -> 22_000_000L
        GraphicsQuality.BALANCED -> 33_000_000L
        GraphicsQuality.LITE -> 50_000_000L
    }

    val sim = remember { SnowSimulation() }
    val frameTickState = remember { mutableLongStateOf(0L) }
    val dims = remember { FloatArray(3) }

    LaunchedEffect(resetToken) {
        if (resetToken > 0) sim.clearDrifts()
    }

    LaunchedEffect(lifecycleOwner, enabled, quality) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = withFrameNanos { it }
            var accNs = 0L
            while (enabled) {
                val frameNs = withFrameNanos { it }
                val rawDeltaNs = (frameNs - lastNs).coerceAtLeast(0L)
                lastNs = frameNs
                accNs += rawDeltaNs
                if (accNs < frameStepNs) continue

                val dt = (accNs / 1_000_000_000f).coerceIn(0f, 0.08f)
                accNs = 0L
                val w = dims[0]
                val h = dims[1]
                val d = dims[2]
                if (w > 0f && h > 0f && d > 0f) {
                    sim.step(dt, w, h, d, maxFlakes)
                    frameTickState.longValue = frameNs
                }
            }
        }
    }

    val driftPath = remember { Path() }
    val brushCache = remember {
        object {
            var height = -1f
            var maxRender = -1f
            var dark = true
            var backBrush: Brush? = null
            var crestBrush: Brush? = null
        }
    }

    Canvas(modifier = modifier.fillMaxSize().graphicsLayer()) {
        dims[0] = size.width
        dims[1] = size.height
        dims[2] = density

        // Read frameTick inside draw phase so Compose skips recomposition at 30-45fps
        frameTickState.longValue

        val width = size.width
        val height = size.height
        val minFlakes = (maxFlakes * 0.48f).roundToInt().coerceAtLeast(12)
        val active = (minFlakes + (maxFlakes - minFlakes) * sim.stormIntensity).roundToInt().coerceIn(1, POOL_SIZE)
        val storm = sim.stormIntensity
        val baseColor = if (dark) Color(234, 244, 255) else Color(255, 255, 255)

        for (i in 0 until active) {
            val f = sim.flakes[i]
            if (f.ny < -0.05f) continue
            val x = f.nx * width
            val y = f.ny * height
            val r = f.radius * density
            val alpha = if (dark) f.alpha / 255f else (f.alpha * 0.85f) / 255f

            if (f.layer == SnowLayer.NEAR) {
                val haloColor = if (dark) Color(212, 234, 255).copy(alpha = alpha * 0.22f)
                else Color(245, 252, 255).copy(alpha = alpha * 0.28f)
                val coreColor = Color(246, 251, 255).copy(alpha = alpha * 0.82f)
                if (f.crystal && storm < 0.68f) {
                    drawCircle(haloColor, radius = r * 1.45f, center = Offset(x, y))
                    val armW = maxOf(1f, r * 0.24f)
                    for (arm in 0..2) {
                        val angle = f.spin + arm * (PI.toFloat() / 3f)
                        val dx = cos(angle)
                        val dy = sin(angle)
                        drawLine(
                            color = coreColor,
                            start = Offset(x - dx * r, y - dy * r),
                            end = Offset(x + dx * r, y + dy * r),
                            strokeWidth = armW,
                            cap = StrokeCap.Round,
                        )
                    }
                    drawCircle(coreColor, radius = maxOf(1f, r * 0.26f), center = Offset(x, y))
                } else {
                    drawCircle(haloColor, radius = r * 1.5f, center = Offset(x, y))
                    drawCircle(coreColor, radius = r * 0.72f, center = Offset(x, y))
                }
            } else {
                val col = baseColor.copy(alpha = alpha)
                if (f.layer == SnowLayer.MID && storm > 0.45f) {
                    drawLine(
                        color = col,
                        start = Offset(x - sim.windVx * density * 0.018f, y - f.fallSpeed * density * 0.018f),
                        end = Offset(x, y),
                        strokeWidth = r * 0.9f,
                        cap = StrokeCap.Round,
                    )
                } else if (f.layer == SnowLayer.MID) {
                    drawCircle(col.copy(alpha = alpha * 0.33f), radius = r * 1.45f, center = Offset(x, y))
                    drawCircle(col, radius = r * 0.78f, center = Offset(x, y))
                } else {
                    drawCircle(col, radius = r, center = Offset(x, y))
                }
            }
        }

        // Accumulating snowdrifts at the very bottom
        var maxH = 0f
        for (h in sim.drifts) if (h > maxH) maxH = h
        if (maxH >= 0.5f) {
            val maxRender = min(height * 0.16f, MAX_DRIFT_DP * density)
            if (brushCache.backBrush == null ||
                brushCache.height != height ||
                brushCache.maxRender != maxRender ||
                brushCache.dark != dark
            ) {
                val backTop = if (dark) Color(0x5EA8CCF2) else Color(0x7DC6DEFA)
                val backBottom = if (dark) Color(0x876E94C4) else Color(0x9CACCCEE)
                val crestTop = if (dark) Color(0xE0F4F9FF) else Color(0xEDF0F7FF)
                val crestBottom = if (dark) Color(0xD1CCDEF2) else Color(0xDBECF5FF)
                brushCache.height = height
                brushCache.maxRender = maxRender
                brushCache.dark = dark
                brushCache.backBrush = Brush.verticalGradient(
                    colors = listOf(backTop, backBottom),
                    startY = height - maxRender,
                    endY = height,
                )
                brushCache.crestBrush = Brush.verticalGradient(
                    colors = listOf(crestTop, crestBottom),
                    startY = height - maxRender,
                    endY = height,
                )
            }

            driftPath.rewind()
            driftPath.moveTo(0f, height)
            for (s in 0..RENDER_SAMPLES) {
                val u = s.toFloat() / RENDER_SAMPLES
                val sample = sim.sampleDrift((u + 0.04f).coerceIn(0f, 1f))
                val dh = min(sample * 1.18f + 2f * density, height * 0.19f)
                driftPath.lineTo(u * width, height - dh)
            }
            driftPath.lineTo(width, height)
            driftPath.close()
            drawPath(
                path = driftPath,
                brush = brushCache.backBrush!!,
            )

            driftPath.rewind()
            driftPath.moveTo(0f, height)
            for (s in 0..RENDER_SAMPLES) {
                val u = s.toFloat() / RENDER_SAMPLES
                val du = 1f / RENDER_SAMPLES
                val dh = (0.25f * sim.sampleDrift(u - du) +
                    0.50f * sim.sampleDrift(u) +
                    0.25f * sim.sampleDrift(u + du)).coerceAtMost(maxRender)
                driftPath.lineTo(u * width, height - dh)
            }
            driftPath.lineTo(width, height)
            driftPath.close()
            drawPath(
                path = driftPath,
                brush = brushCache.crestBrush!!,
            )
        }
    }
}
