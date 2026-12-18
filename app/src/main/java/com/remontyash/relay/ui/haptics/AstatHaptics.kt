package com.remontyash.relay.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

enum class HapticKind {
    NONE,
    TAP,
    TICK,
    SLIDER_STEP,
}

@Immutable
class AstatHaptics(
    private val appContext: Context,
    private val rootView: View,
    private val enabled: Boolean,
) {
    private val vibrator: Vibrator? by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val hasHardware: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)
    }

    private val hasAmplitude: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        hasHardware && runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)
    }

    private val supportsEnvelopes: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        hasHardware && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && runCatching {
            vibrator?.areEnvelopeEffectsSupported() == true
        }.getOrDefault(false)
    }

    /**
     * Wideband X-axis actuators found on modern flagship devices (such as Oplus/ColorOS O-Haptics)
     * have very crisp transient gain; slightly tapering raw composition scales keeps feedback
     * tactile and refined rather than harsh or buzzy.
     */
    private val transientGain: Float by lazy(LazyThreadSafetyMode.NONE) {
        val brand = Build.BRAND.lowercase()
        val mfg = Build.MANUFACTURER.lowercase()
        if (brand in WIDEBAND_BRANDS || mfg in WIDEBAND_BRANDS) 0.88f else 1.0f
    }

    private val touchAttributes: VibrationAttributes? by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH)
                .build()
        } else {
            null
        }
    }

    private var lastSliderTickNs: Long = 0L

    private fun isAllowed(): Boolean {
        if (!enabled || !hasHardware) return false
        return runCatching {
            @Suppress("DEPRECATION")
            Settings.System.getInt(appContext.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
        }.getOrDefault(true)
    }

    private fun playEffect(effect: VibrationEffect): Boolean {
        val vib = vibrator ?: return false
        return runCatching {
            val attrs = touchAttributes
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && attrs != null) {
                vib.vibrate(effect, attrs)
            } else {
                vib.vibrate(effect)
            }
            true
        }.getOrDefault(false)
    }

    private fun performViewFeedback(view: View?, constant: Int): Boolean {
        val target = view ?: rootView
        return runCatching { target.performHapticFeedback(constant) }.getOrDefault(false)
    }

    private fun scale(raw: Float): Float = (raw * transientGain).coerceIn(0.08f, 1.0f)

    private fun canPlayPrimitives(vararg primitives: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val vib = vibrator ?: return false
        return runCatching { vib.areAllPrimitivesSupported(*primitives) }.getOrDefault(false)
    }

    fun perform(kind: HapticKind, view: View? = null) {
        when (kind) {
            HapticKind.NONE -> Unit
            HapticKind.TAP -> tap(view)
            HapticKind.TICK -> tick(view)
            HapticKind.SLIDER_STEP -> sliderStep(view)
        }
    }

    fun tap(view: View? = null) {
        if (!isAllowed()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            canPlayPrimitives(VibrationEffect.Composition.PRIMITIVE_CLICK)
        ) {
            val eff = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, scale(0.55f))
                .compose()
            if (playEffect(eff)) return
        }
        val fb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            HapticFeedbackConstants.CONTEXT_CLICK
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        if (performViewFeedback(view, fb)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            playEffect(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (hasAmplitude) {
            playEffect(VibrationEffect.createOneShot(12L, 90))
        }
    }

    fun tick(view: View? = null) {
        if (!isAllowed()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (performViewFeedback(view, HapticFeedbackConstants.SEGMENT_TICK)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            canPlayPrimitives(VibrationEffect.Composition.PRIMITIVE_TICK)
        ) {
            val eff = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, scale(0.42f))
                .compose()
            if (playEffect(eff)) return
        }
        if (performViewFeedback(view, HapticFeedbackConstants.CLOCK_TICK)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            playEffect(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else if (hasAmplitude) {
            playEffect(VibrationEffect.createOneShot(8L, 64))
        }
    }

    fun sliderStep(view: View? = null) {
        if (!isAllowed()) return
        val nowNs = System.nanoTime()
        if (nowNs - lastSliderTickNs < 28_000_000L) return
        lastSliderTickNs = nowNs

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (performViewFeedback(view, HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            canPlayPrimitives(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
        ) {
            val eff = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale(0.28f))
                .compose()
            if (playEffect(eff)) return
        }
        performViewFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
    }

    fun toggle(checked: Boolean, view: View? = null) {
        if (!isAllowed()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val code = if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
            if (performViewFeedback(view, code)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checked && canPlayPrimitives(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                )
            ) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, scale(0.45f))
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, scale(0.60f), 18)
                    .compose()
                if (playEffect(eff)) return
            } else if (!checked && canPlayPrimitives(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale(0.45f))
                    .compose()
                if (playEffect(eff)) return
            }
        }
        tap(view)
    }

    fun favorite(added: Boolean, view: View? = null) {
        if (!isAllowed()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (added && canPlayPrimitives(
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                )
            ) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, scale(0.40f))
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, scale(0.65f), 32)
                    .compose()
                if (playEffect(eff)) return
            } else if (!added && canPlayPrimitives(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                val eff = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale(0.35f))
                    .compose()
                if (playEffect(eff)) return
            }
        }
        tick(view)
    }

    fun connectStart() {
        if (!isAllowed()) return
        if (supportsEnvelopes && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val eff = runCatching {
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.20f)
                    .addControlPoint(scale(0.45f), 0.40f, 24L)
                    .addControlPoint(0.0f, 0.25f, 46L)
                    .build()
            }.getOrNull()
            if (eff != null && playEffect(eff)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            canPlayPrimitives(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
        ) {
            val eff = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale(0.45f))
                .compose()
            if (playEffect(eff)) return
        }
        tick()
    }

    fun connectSuccess() {
        if (!isAllowed()) return
        if (supportsEnvelopes && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val eff = runCatching {
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.25f)
                    .addControlPoint(scale(0.45f), 0.35f, 45L)
                    .addControlPoint(scale(0.90f), 0.85f, 35L)
                    .addControlPoint(0.0f, 0.25f, 110L)
                    .build()
            }.getOrNull()
            if (eff != null && playEffect(eff)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            canPlayPrimitives(
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK,
            )
        ) {
            val eff = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, scale(0.55f))
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, scale(0.90f), 42)
                .compose()
            if (playEffect(eff)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            performViewFeedback(rootView, HapticFeedbackConstants.CONFIRM)
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            playEffect(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
        } else if (hasAmplitude) {
            playEffect(
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 14L, 38L, 20L),
                    intArrayOf(0, 110, 0, 190),
                    -1,
                ),
            )
        }
    }

    fun disconnect() {
        if (!isAllowed()) return
        if (supportsEnvelopes && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val eff = runCatching {
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.55f)
                    .addControlPoint(scale(0.55f), 0.45f, 25L)
                    .addControlPoint(0.0f, 0.15f, 120L)
                    .build()
            }.getOrNull()
            if (eff != null && playEffect(eff)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            canPlayPrimitives(
                VibrationEffect.Composition.PRIMITIVE_QUICK_FALL,
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
            )
        ) {
            val eff = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, scale(0.50f))
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale(0.35f), 30)
                .compose()
            if (playEffect(eff)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            playEffect(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            tick()
        }
    }

    fun error() {
        if (!isAllowed()) return
        if (supportsEnvelopes && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val eff = runCatching {
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.35f)
                    .addControlPoint(scale(0.80f), 0.40f, 30L)
                    .addControlPoint(0.15f, 0.20f, 45L)
                    .addControlPoint(scale(0.75f), 0.35f, 30L)
                    .addControlPoint(0.0f, 0.15f, 85L)
                    .build()
            }.getOrNull()
            if (eff != null && playEffect(eff)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            canPlayPrimitives(VibrationEffect.Composition.PRIMITIVE_THUD)
        ) {
            val eff = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, scale(0.75f))
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, scale(0.65f), 70)
                .compose()
            if (playEffect(eff)) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            performViewFeedback(rootView, HapticFeedbackConstants.REJECT)
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            playEffect(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        } else if (hasAmplitude) {
            playEffect(
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 28L, 45L, 28L),
                    intArrayOf(0, 180, 0, 160),
                    -1,
                ),
            )
        }
    }

    private companion object {
        val WIDEBAND_BRANDS = setOf("oneplus", "oppo", "realme")
    }
}

val LocalAstatHaptics = staticCompositionLocalOf<AstatHaptics> {
    error("LocalAstatHaptics is not provided")
}

@Composable
fun ProvideAstatHaptics(
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    val haptics = remember(context, view, enabled) {
        AstatHaptics(appContext = context, rootView = view, enabled = enabled)
    }
    CompositionLocalProvider(LocalAstatHaptics provides haptics, content = content)
}
