package com.remontyash.relay.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.remontyash.relay.R
import com.remontyash.relay.data.BackdropPreset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

val UnboundedFamily = FontFamily(
    Font(R.font.unbounded_semibold, FontWeight.SemiBold),
    Font(R.font.unbounded_bold, FontWeight.Bold),
)

val GolosFamily = FontFamily(
    Font(R.font.golos_text_regular, FontWeight.Normal),
    Font(R.font.golos_text_semibold, FontWeight.SemiBold),
    Font(R.font.golos_text_semibold, FontWeight.Bold),
)

val MonoFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

@Immutable
data class GlassBackdropPalette(
    val bgBase: Color,
    val orbCore: Color,
    val orbMid: Color,
    val orbCrown: Color,
    val orbBloom: Color,
    val accent: Color,
    val onAccent: Color,
    val swatchStart: Color,
    val swatchEnd: Color,
    val shapeSeed: Float,
    val monochrome: Boolean = false,
)

fun glassPaletteFor(preset: BackdropPreset, dark: Boolean): GlassBackdropPalette {
    return when (preset) {
        BackdropPreset.SPOTIFY_WRAPPED -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0E0C12) else Color(0xFFF6F2EF),
            orbCore = if (dark) Color(0xFF280B14) else Color(0xFFF3D5C8),
            orbMid = if (dark) Color(0xFFC83F2E) else Color(0xFFF09D78),
            orbCrown = if (dark) Color(0xFFFF8E33) else Color(0xFFFFC896),
            orbBloom = if (dark) Color(0xFFFFC182) else Color(0xFFFFEFE0),
            accent = if (dark) Color(0xFFF59B56) else Color(0xFFC84B18),
            onAccent = if (dark) Color(0xFF1D0C05) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFFC63A2B),
            swatchEnd = Color(0xFFFF8A2B),
            shapeSeed = 0.4f,
        )
        BackdropPreset.SILICON_FROST -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF090D15) else Color(0xFFF0F5FB),
            orbCore = if (dark) Color(0xFF0B1938) else Color(0xFFCDE2FA),
            orbMid = if (dark) Color(0xFF2169DE) else Color(0xFF8CC5FF),
            orbCrown = if (dark) Color(0xFF6BD8FF) else Color(0xFFBCE8FF),
            orbBloom = if (dark) Color(0xFFC6F0FF) else Color(0xFFEAF7FF),
            accent = if (dark) Color(0xFF56CAFF) else Color(0xFF0B6BB8),
            onAccent = if (dark) Color(0xFF041624) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF1E63D6),
            swatchEnd = Color(0xFF69D6FF),
            shapeSeed = 1.7f,
        )
        BackdropPreset.BIOS_MIDNIGHT -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0B0B15) else Color(0xFFF2F1FA),
            orbCore = if (dark) Color(0xFF151038) else Color(0xFFDAD5FA),
            orbMid = if (dark) Color(0xFF5143CF) else Color(0xFFA79DF7),
            orbCrown = if (dark) Color(0xFFA194FF) else Color(0xFFD2CBFF),
            orbBloom = if (dark) Color(0xFFD5CEFF) else Color(0xFFF0EEFF),
            accent = if (dark) Color(0xFF9A8EFF) else Color(0xFF4C42BD),
            onAccent = if (dark) Color(0xFF0D0A24) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF493CC4),
            swatchEnd = Color(0xFF9D8FFF),
            shapeSeed = 2.9f,
        )
        BackdropPreset.KERNEL_MATRIX -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF08100F) else Color(0xFFEFF7F4),
            orbCore = if (dark) Color(0xFF08221D) else Color(0xFFC6ECE1),
            orbMid = if (dark) Color(0xFF129479) else Color(0xFF7ADBC1),
            orbCrown = if (dark) Color(0xFF50E8BA) else Color(0xFFB5F4E1),
            orbBloom = if (dark) Color(0xFFB2F9E3) else Color(0xFFE6FBF4),
            accent = if (dark) Color(0xFF3FDCA8) else Color(0xFF0A7D5C),
            onAccent = if (dark) Color(0xFF041D15) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF0F8C73),
            swatchEnd = Color(0xFF4BE6B8),
            shapeSeed = 4.1f,
        )
        BackdropPreset.THERMAL_THROTTLING -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF110A0E) else Color(0xFFFAF1F3),
            orbCore = if (dark) Color(0xFF260A15) else Color(0xFFF6CFD8),
            orbMid = if (dark) Color(0xFFC22B55) else Color(0xFFF091A9),
            orbCrown = if (dark) Color(0xFFFF7F91) else Color(0xFFFFC5D0),
            orbBloom = if (dark) Color(0xFFFFC9D1) else Color(0xFFFFEDF1),
            accent = if (dark) Color(0xFFFF7D92) else Color(0xFFBD2A4F),
            onAccent = if (dark) Color(0xFF22060C) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFFBA264F),
            swatchEnd = Color(0xFFFF7A8C),
            shapeSeed = 5.3f,
        )
        BackdropPreset.CYBERDECK_CRT -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0F0A14) else Color(0xFFF7F1FA),
            orbCore = if (dark) Color(0xFF220D2D) else Color(0xFFEAD1F6),
            orbMid = if (dark) Color(0xFFA63BBF) else Color(0xFFD694EC),
            orbCrown = if (dark) Color(0xFFF492E3) else Color(0xFFF7C9F2),
            orbBloom = if (dark) Color(0xFFFACDF2) else Color(0xFFFDF0FC),
            accent = if (dark) Color(0xFFE08AF2) else Color(0xFF872CA6),
            onAccent = if (dark) Color(0xFF1D0724) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF9E36B5),
            swatchEnd = Color(0xFFF28CE0),
            shapeSeed = 6.6f,
        )
        BackdropPreset.GRAPHITE_CORE -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0B0C11) else Color(0xFFF3F5F8),
            orbCore = if (dark) Color(0xFF11151E) else Color(0xFFDCE2EC),
            orbMid = if (dark) Color(0xFF556176) else Color(0xFFB3C0D4),
            orbCrown = if (dark) Color(0xFFD4DFED) else Color(0xFFDCE5F2),
            orbBloom = if (dark) Color(0xFFEEF3FA) else Color(0xFFF6F9FC),
            accent = if (dark) Color(0xFFA9C5EB) else Color(0xFF334155),
            onAccent = if (dark) Color(0xFF0D121C) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF515C70),
            swatchEnd = Color(0xFFD0DAE8),
            shapeSeed = 7.9f,
            monochrome = true,
        )
        BackdropPreset.AURORA_TEAL -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF080E14) else Color(0xFFEEF7F8),
            orbCore = if (dark) Color(0xFF0C1D36) else Color(0xFFC9EAF2),
            orbMid = if (dark) Color(0xFF148AA6) else Color(0xFF7AD2E3),
            orbCrown = if (dark) Color(0xFF5CEAD4) else Color(0xFFB3F3EC),
            orbBloom = if (dark) Color(0xFFC2FCF2) else Color(0xFFE9FCFA),
            accent = if (dark) Color(0xFF4BE2CA) else Color(0xFF0B7B8A),
            onAccent = if (dark) Color(0xFF041C19) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF148AA6),
            swatchEnd = Color(0xFF5CEAD4),
            shapeSeed = 9.1f,
        )
        BackdropPreset.VELVET_SUNSET -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF120B12) else Color(0xFFFBF2F0),
            orbCore = if (dark) Color(0xFF2B1126) else Color(0xFFF5D1DF),
            orbMid = if (dark) Color(0xFFD44A5E) else Color(0xFFF39AA4),
            orbCrown = if (dark) Color(0xFFFFA56B) else Color(0xFFFFCFAF),
            orbBloom = if (dark) Color(0xFFFFD8BA) else Color(0xFFFFF1E6),
            accent = if (dark) Color(0xFFFF9676) else Color(0xFFC84638),
            onAccent = if (dark) Color(0xFF240905) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFFD44A5E),
            swatchEnd = Color(0xFFFFA56B),
            shapeSeed = 10.4f,
        )
        BackdropPreset.OCEAN_ABYSS -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF070B14) else Color(0xFFEFF4FA),
            orbCore = if (dark) Color(0xFF091638) else Color(0xFFC8DCFA),
            orbMid = if (dark) Color(0xFF1849C6) else Color(0xFF81AEF7),
            orbCrown = if (dark) Color(0xFF4AB7FF) else Color(0xFFB3DEFF),
            orbBloom = if (dark) Color(0xFFB8E4FF) else Color(0xFFE8F5FF),
            accent = if (dark) Color(0xFF5BB9FF) else Color(0xFF1A56C4),
            onAccent = if (dark) Color(0xFF051326) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF1849C6),
            swatchEnd = Color(0xFF4AB7FF),
            shapeSeed = 11.7f,
        )
        BackdropPreset.MATCHA_MIST -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0A0F0C) else Color(0xFFF2F6F1),
            orbCore = if (dark) Color(0xFF122619) else Color(0xFFD4EBD6),
            orbMid = if (dark) Color(0xFF3E8E5A) else Color(0xFF97D3AA),
            orbCrown = if (dark) Color(0xFFA7E39F) else Color(0xFFCBEEC4),
            orbBloom = if (dark) Color(0xFFE2F9D8) else Color(0xFFF0FAEC),
            accent = if (dark) Color(0xFF84D98E) else Color(0xFF2B7A4B),
            onAccent = if (dark) Color(0xFF081D0F) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF3E8E5A),
            swatchEnd = Color(0xFFA7E39F),
            shapeSeed = 13.0f,
        )
        BackdropPreset.CHAMPAGNE_GOLD -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF110E0A) else Color(0xFFFAF5EE),
            orbCore = if (dark) Color(0xFF271B0E) else Color(0xFFF2DFC7),
            orbMid = if (dark) Color(0xFFB87835) else Color(0xFFE6BD8E),
            orbCrown = if (dark) Color(0xFFF4CA84) else Color(0xFFFCE2BA),
            orbBloom = if (dark) Color(0xFFFFECC9) else Color(0xFFFFF6E8),
            accent = if (dark) Color(0xFFF0BD70) else Color(0xFFA8641E),
            onAccent = if (dark) Color(0xFF211204) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFFB87835),
            swatchEnd = Color(0xFFF4CA84),
            shapeSeed = 14.3f,
        )
        BackdropPreset.ASTAT_OBSIDIAN -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF05060A) else Color(0xFFF2F5FA),
            orbCore = if (dark) Color(0xFF1048D6) else Color(0xFFCDE0FA),
            orbMid = if (dark) Color(0xFF2694FF) else Color(0xFF8EC2F8),
            orbCrown = if (dark) Color(0xFF7BC6FF) else Color(0xFFBEE4FF),
            orbBloom = if (dark) Color(0xFFDCEEFF) else Color(0xFFEBF6FF),
            accent = if (dark) Color(0xFF5CC8FF) else Color(0xFF1256B8),
            onAccent = if (dark) Color(0xFF041422) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF1048D6),
            swatchEnd = Color(0xFF7BC6FF),
            shapeSeed = 0.0f,
        )
    }
}

fun tuneBackdropPalette(
    palette: GlassBackdropPalette,
    dark: Boolean,
    hueShiftDeg: Int,
    saturationPct: Int,
): GlassBackdropPalette {
    val hueDelta = hueShiftDeg.coerceIn(-180, 180).toFloat()
    val satMult = (saturationPct.coerceIn(40, 150) / 100f)
    if (hueDelta == 0f && satMult == 1f) return palette

    fun transform(
        color: Color,
        minL: Float,
        maxL: Float,
        minS: Float,
        maxS: Float,
        satScale: Float = satMult,
    ): Color {
        val hsl = rgbToHsl(color)
        val shiftedH = ((hsl[0] + hueDelta) % 360f + 360f) % 360f
        val newS = (hsl[1] * satScale).coerceIn(minS, maxS)
        val newL = hsl[2].coerceIn(minL, maxL)
        return hslToColor(shiftedH, newS, newL, color.alpha)
    }

    val maxAccS = if (palette.monochrome) 0.28f else 0.84f
    return if (dark) {
        palette.copy(
            bgBase = transform(palette.bgBase, 0.03f, 0.085f, 0f, 0.35f, satMult.coerceAtMost(1.1f)),
            orbCore = transform(palette.orbCore, 0.06f, 0.16f, 0.05f, 0.78f),
            orbMid = transform(palette.orbMid, 0.32f, 0.56f, 0.08f, 0.88f),
            orbCrown = transform(palette.orbCrown, 0.58f, 0.78f, 0.08f, 0.92f),
            orbBloom = transform(palette.orbBloom, 0.76f, 0.92f, 0.05f, 0.85f),
            accent = transform(palette.accent, 0.62f, 0.78f, if (palette.monochrome) 0.06f else 0.45f, 0.92f),
            swatchStart = transform(palette.swatchStart, 0.34f, 0.58f, 0.10f, 0.88f),
            swatchEnd = transform(palette.swatchEnd, 0.58f, 0.82f, 0.10f, 0.92f),
        )
    } else {
        // Strict safety bounds in light mode: background stays airy, orbs stay pastel, accent keeps WCAG contrast.
        palette.copy(
            bgBase = transform(palette.bgBase, 0.945f, 0.985f, 0f, 0.14f, satMult.coerceAtMost(1.15f)),
            orbCore = transform(palette.orbCore, 0.80f, 0.92f, 0.04f, 0.54f),
            orbMid = transform(palette.orbMid, 0.68f, 0.84f, 0.06f, 0.72f),
            orbCrown = transform(palette.orbCrown, 0.76f, 0.90f, 0.06f, 0.76f),
            orbBloom = transform(palette.orbBloom, 0.90f, 0.97f, 0.02f, 0.50f),
            accent = transform(palette.accent, 0.33f, 0.45f, if (palette.monochrome) 0.06f else 0.44f, maxAccS),
            swatchStart = transform(palette.swatchStart, 0.36f, 0.56f, 0.08f, 0.82f),
            swatchEnd = transform(palette.swatchEnd, 0.56f, 0.80f, 0.08f, 0.86f),
        )
    }
}

private fun rgbToHsl(c: Color): FloatArray {
    val r = c.red
    val g = c.green
    val b = c.blue
    val max = max(r, max(g, b))
    val min = min(r, min(g, b))
    val d = max - min
    val l = (max + min) * 0.5f
    if (d < 1e-5f) return floatArrayOf(0f, 0f, l)
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f)) * 60f
        g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    return floatArrayOf((h % 360f + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

private fun hslToColor(hDeg: Float, s: Float, l: Float, alpha: Float): Color {
    if (s <= 1e-4f) return Color(l, l, l, alpha)
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((hDeg / 60f) % 2f - 1f))
    val m = l - c * 0.5f
    val (r1, g1, b1) = when {
        hDeg < 60f -> Triple(c, x, 0f)
        hDeg < 120f -> Triple(x, c, 0f)
        hDeg < 180f -> Triple(0f, c, x)
        hDeg < 240f -> Triple(0f, x, c)
        hDeg < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha,
    )
}

@Immutable
data class RelayColors(
    val dark: Boolean,
    val bgBase: Color,
    val card1: Color,
    val card2: Color,
    val control: Color,
    val input: Color,
    val chip: Color,
    val chipFg: Color,
    val modal: Color,
    val item: Color,
    val pillTrack: Color,
    val toggleOff: Color,
    val text1: Color,
    val text2: Color,
    val textMuted: Color,
    val accent: Color,
    val accentDot: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val rowSelected: Color,
    val mutedBtnBg: Color,
    val mutedBtnFg: Color,
    val pingOk: Color,
    val warn: Color,
    val danger: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val glassTopVeil: Color,
    val glassBottomVeil: Color,
    val orbCore: Color,
    val orbMid: Color,
    val orbCrown: Color,
    val orbBloom: Color,
    val specularTop: Color,
    val specularBottom: Color,
    val shadowOuter: Color,
    val divider: Color,
)

fun relayColorsFor(
    darkTheme: Boolean,
    preset: BackdropPreset,
    hueShiftDeg: Int = 0,
    saturationPct: Int = 105,
): RelayColors {
    val pal = tuneBackdropPalette(glassPaletteFor(preset, darkTheme), darkTheme, hueShiftDeg, saturationPct)
    val accent = pal.accent
    return if (darkTheme) {
        RelayColors(
            dark = true,
            bgBase = pal.bgBase,
            card1 = Color(0x760B0C12),
            card2 = Color(0x460D0F17),
            control = Color(0x58131620),
            input = Color(0x6B090A10),
            chip = Color(0x18FFFFFF),
            chipFg = Color(0xFFE7EDF8),
            modal = Color(0xEE11131C),
            item = Color(0x11FFFFFF),
            pillTrack = Color(0x680A0B10),
            toggleOff = Color(0x2BFFFFFF),
            text1 = Color(0xFFF7F8FC),
            text2 = Color(0xC8E8EEFA),
            textMuted = Color(0x98D4DEF0),
            accent = accent,
            accentDot = accent,
            accentSoft = accent.copy(alpha = 0.17f),
            onAccent = pal.onAccent,
            rowSelected = accent.copy(alpha = 0.17f),
            mutedBtnBg = accent.copy(alpha = 0.17f),
            mutedBtnFg = Color(0xFFF3F6FC),
            pingOk = Color(0xFF10B981),
            warn = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
            glassBorder = Color(0x17FFFFFF),
            glassHighlight = Color(0x24FFFFFF),
            glassTopVeil = Color(0x0BFFFFFF),
            glassBottomVeil = Color(0x440A0C12),
            orbCore = pal.orbCore,
            orbMid = pal.orbMid,
            orbCrown = pal.orbCrown,
            orbBloom = pal.orbBloom,
            specularTop = Color(0x26FFFFFF),
            specularBottom = Color(0x10FFFFFF),
            shadowOuter = Color(0x28000000),
            divider = Color(0x17FFFFFF),
        )
    } else {
        RelayColors(
            dark = false,
            bgBase = pal.bgBase,
            card1 = Color(0xCCFFFFFF),
            card2 = Color(0xA6FFFFFF),
            control = Color(0xBAFFFFFF),
            input = Color(0xD6FFFFFF),
            chip = Color(0xB8FFFFFF),
            chipFg = Color(0xFF1D2230),
            modal = Color(0xF6FAFBFD),
            item = Color(0x0D151C28),
            pillTrack = Color(0x94FFFFFF),
            toggleOff = Color(0x2A151C28),
            text1 = Color(0xFF121620),
            text2 = Color(0xFF3E4759),
            textMuted = Color(0xFF5D677B),
            accent = accent,
            accentDot = accent,
            accentSoft = accent.copy(alpha = 0.13f),
            onAccent = pal.onAccent,
            rowSelected = accent.copy(alpha = 0.12f),
            mutedBtnBg = accent.copy(alpha = 0.13f),
            mutedBtnFg = accent,
            pingOk = Color(0xFF059669),
            warn = Color(0xFFD97706),
            danger = Color(0xFFDC2626),
            glassBorder = Color(0x16151C28),
            glassHighlight = Color(0x7AFFFFFF),
            glassTopVeil = Color(0xA2FFFFFF),
            glassBottomVeil = Color(0x88F8FAFD),
            orbCore = pal.orbCore,
            orbMid = pal.orbMid,
            orbCrown = pal.orbCrown,
            orbBloom = pal.orbBloom,
            specularTop = Color(0x88FFFFFF),
            specularBottom = Color(0x18151C28),
            shadowOuter = Color(0x0F151C28),
            divider = Color(0x14151C28),
        )
    }
}

val DarkRelayColors = relayColorsFor(darkTheme = true, preset = BackdropPreset.SPOTIFY_WRAPPED)
val LightRelayColors = relayColorsFor(darkTheme = false, preset = BackdropPreset.SPOTIFY_WRAPPED)

val LocalRelayColors = staticCompositionLocalOf { DarkRelayColors }
val LocalOpticalUiEnabled = staticCompositionLocalOf { false }
val LocalFluteStrength = staticCompositionLocalOf { 0.88f }

@Composable
private fun animCol(target: Color, label: String): Color =
    animateColorAsState(targetValue = target, animationSpec = AstatMotion.themeMorph(), label = label).value

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemontyashTheme(
    darkTheme: Boolean = true,
    backdropPreset: BackdropPreset = BackdropPreset.SPOTIFY_WRAPPED,
    backdropHueShift: Int = 0,
    backdropSaturation: Int = 105,
    opticalUiEnabled: Boolean = false,
    fluteStrength: Float = 0.88f,
    content: @Composable () -> Unit,
) {
    val target = remember(darkTheme, backdropPreset, backdropHueShift, backdropSaturation) {
        relayColorsFor(
            darkTheme = darkTheme,
            preset = backdropPreset,
            hueShiftDeg = backdropHueShift,
            saturationPct = backdropSaturation,
        )
    }

    val relayColors = target.copy(
        bgBase = animCol(target.bgBase, "t_bgBase"),
        card1 = animCol(target.card1, "t_card1"),
        card2 = animCol(target.card2, "t_card2"),
        control = animCol(target.control, "t_control"),
        input = animCol(target.input, "t_input"),
        chip = animCol(target.chip, "t_chip"),
        chipFg = animCol(target.chipFg, "t_chipFg"),
        modal = animCol(target.modal, "t_modal"),
        item = animCol(target.item, "t_item"),
        pillTrack = animCol(target.pillTrack, "t_pillTrack"),
        toggleOff = animCol(target.toggleOff, "t_toggleOff"),
        text1 = animCol(target.text1, "t_text1"),
        text2 = animCol(target.text2, "t_text2"),
        textMuted = animCol(target.textMuted, "t_textMuted"),
        accent = animCol(target.accent, "t_accent"),
        accentDot = animCol(target.accentDot, "t_accentDot"),
        accentSoft = animCol(target.accentSoft, "t_accentSoft"),
        onAccent = animCol(target.onAccent, "t_onAccent"),
        rowSelected = animCol(target.rowSelected, "t_rowSelected"),
        mutedBtnBg = animCol(target.mutedBtnBg, "t_mutedBtnBg"),
        mutedBtnFg = animCol(target.mutedBtnFg, "t_mutedBtnFg"),
        glassBorder = animCol(target.glassBorder, "t_glassBorder"),
        glassHighlight = animCol(target.glassHighlight, "t_glassHighlight"),
        glassTopVeil = animCol(target.glassTopVeil, "t_glassTopVeil"),
        glassBottomVeil = animCol(target.glassBottomVeil, "t_glassBottomVeil"),
        specularTop = animCol(target.specularTop, "t_specularTop"),
        specularBottom = animCol(target.specularBottom, "t_specularBottom"),
        shadowOuter = animCol(target.shadowOuter, "t_shadowOuter"),
        divider = animCol(target.divider, "t_divider"),
    )

    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = relayColors.accent,
            onPrimary = relayColors.onAccent,
            surface = relayColors.card1,
            onSurface = relayColors.text1,
            onSurfaceVariant = relayColors.text2,
            background = relayColors.bgBase,
            onBackground = relayColors.text1,
            error = relayColors.danger,
        )
    } else {
        lightColorScheme(
            primary = relayColors.accent,
            onPrimary = relayColors.onAccent,
            surface = relayColors.card1,
            onSurface = relayColors.text1,
            onSurfaceVariant = relayColors.text2,
            background = relayColors.bgBase,
            onBackground = relayColors.text1,
            error = relayColors.danger,
        )
    }

    val typography = Typography(
        headlineMedium = TextStyle(
            fontFamily = UnboundedFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            letterSpacing = (-0.5).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = GolosFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.5.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = GolosFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = GolosFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = MonoFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 10.5.sp,
        ),
    )

    CompositionLocalProvider(
        LocalRelayColors provides relayColors,
        LocalOpticalUiEnabled provides opticalUiEnabled,
        LocalFluteStrength provides fluteStrength.coerceIn(0f, 1f),
    ) {
        if (opticalUiEnabled) {
            CompositionLocalProvider(LocalRippleConfiguration provides null) {
                MaterialTheme(
                    colorScheme = m3Scheme,
                    typography = typography,
                    content = content,
                )
            }
        } else {
            MaterialTheme(
                colorScheme = m3Scheme,
                typography = typography,
                content = content,
            )
        }
    }
}
