package com.remontyash.relay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.remontyash.relay.R
import com.remontyash.relay.data.BackdropPreset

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
)

fun glassPaletteFor(preset: BackdropPreset, dark: Boolean): GlassBackdropPalette {
    return when (preset) {
        BackdropPreset.SPOTIFY_WRAPPED -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0E0C12) else Color(0xFFC6C2CC),
            orbCore = Color(0xFF240A12),
            orbMid = Color(0xFFC63A2B),
            orbCrown = Color(0xFFFF8A2B),
            orbBloom = Color(0xFFFFBA78),
            accent = if (dark) Color(0xFFF59B56) else Color(0xFFD45520),
            onAccent = if (dark) Color(0xFF1D0C05) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFFC63A2B),
            swatchEnd = Color(0xFFFF8A2B),
            shapeSeed = 0.4f,
        )
        BackdropPreset.SILICON_FROST -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0A0D14) else Color(0xFFCDD4DF),
            orbCore = Color(0xFF0A1633),
            orbMid = Color(0xFF1E63D6),
            orbCrown = Color(0xFF69D6FF),
            orbBloom = Color(0xFFC2EEFF),
            accent = if (dark) Color(0xFF56CAFF) else Color(0xFF0C74C4),
            onAccent = if (dark) Color(0xFF041624) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF1E63D6),
            swatchEnd = Color(0xFF69D6FF),
            shapeSeed = 1.7f,
        )
        BackdropPreset.BIOS_MIDNIGHT -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0B0B14) else Color(0xFFCECEDE),
            orbCore = Color(0xFF120E30),
            orbMid = Color(0xFF493CC4),
            orbCrown = Color(0xFF9D8FFF),
            orbBloom = Color(0xFFCFC8FF),
            accent = if (dark) Color(0xFF9A8EFF) else Color(0xFF4E44C4),
            onAccent = if (dark) Color(0xFF0D0A24) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF493CC4),
            swatchEnd = Color(0xFF9D8FFF),
            shapeSeed = 2.9f,
        )
        BackdropPreset.KERNEL_MATRIX -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF090F0F) else Color(0xFFC8D4D1),
            orbCore = Color(0xFF071E1A),
            orbMid = Color(0xFF0F8C73),
            orbCrown = Color(0xFF4BE6B8),
            orbBloom = Color(0xFFABF7DF),
            accent = if (dark) Color(0xFF3FDCA8) else Color(0xFF0C8563),
            onAccent = if (dark) Color(0xFF041D15) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF0F8C73),
            swatchEnd = Color(0xFF4BE6B8),
            shapeSeed = 4.1f,
        )
        BackdropPreset.THERMAL_THROTTLING -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF100B0E) else Color(0xFFD2C7CC),
            orbCore = Color(0xFF210912),
            orbMid = Color(0xFFBA264F),
            orbCrown = Color(0xFFFF7A8C),
            orbBloom = Color(0xFFFFC4CC),
            accent = if (dark) Color(0xFFFF7D92) else Color(0xFFC43054),
            onAccent = if (dark) Color(0xFF22060C) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFFBA264F),
            swatchEnd = Color(0xFFFF7A8C),
            shapeSeed = 5.3f,
        )
        BackdropPreset.CYBERDECK_CRT -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0E0A13) else Color(0xFFCFC5D4),
            orbCore = Color(0xFF1D0B26),
            orbMid = Color(0xFF9E36B5),
            orbCrown = Color(0xFFF28CE0),
            orbBloom = Color(0xFFF9C6F0),
            accent = if (dark) Color(0xFFE08AF2) else Color(0xFF8C30AB),
            onAccent = if (dark) Color(0xFF1D0724) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF9E36B5),
            swatchEnd = Color(0xFFF28CE0),
            shapeSeed = 6.6f,
        )
        BackdropPreset.GRAPHITE_CORE -> GlassBackdropPalette(
            bgBase = if (dark) Color(0xFF0B0C10) else Color(0xFFCECFD4),
            orbCore = Color(0xFF0D1016),
            orbMid = Color(0xFF515C70),
            orbCrown = Color(0xFFD0DAE8),
            orbBloom = Color(0xFFECF1F8),
            accent = if (dark) Color(0xFFA9C5EB) else Color(0xFF334155),
            onAccent = if (dark) Color(0xFF0D121C) else Color(0xFFFFFFFF),
            swatchStart = Color(0xFF515C70),
            swatchEnd = Color(0xFFD0DAE8),
            shapeSeed = 7.9f,
        )
    }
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

fun relayColorsFor(darkTheme: Boolean, preset: BackdropPreset): RelayColors {
    val pal = glassPaletteFor(preset, darkTheme)
    val accent = pal.accent
    return if (darkTheme) {
        RelayColors(
            dark = true,
            bgBase = pal.bgBase,
            card1 = Color(0x8C12141C),
            card2 = Color(0x16FFFFFF),
            control = Color(0x22FFFFFF),
            input = Color(0x6B0A0B10),
            chip = Color(0x1EFFFFFF),
            chipFg = Color(0xFFE7EDF8),
            modal = Color(0xEB14151D),
            item = Color(0x12FFFFFF),
            pillTrack = Color(0x700A0B10),
            toggleOff = Color(0x30FFFFFF),
            text1 = Color(0xFFF7F8FC),
            text2 = Color(0xC4E8EEFA),
            textMuted = Color(0x94D4DEF0),
            accent = accent,
            accentDot = accent,
            accentSoft = accent.copy(alpha = 0.18f),
            onAccent = pal.onAccent,
            rowSelected = accent.copy(alpha = 0.18f),
            mutedBtnBg = accent.copy(alpha = 0.18f),
            mutedBtnFg = Color(0xFFF3F6FC),
            pingOk = Color(0xFF10B981),
            warn = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
            glassBorder = Color(0x28FFFFFF),
            glassHighlight = Color(0x38FFFFFF),
            glassTopVeil = Color(0x22FFFFFF),
            glassBottomVeil = Color(0x520B0C12),
            orbCore = pal.orbCore,
            orbMid = pal.orbMid,
            orbCrown = pal.orbCrown,
            orbBloom = pal.orbBloom,
            specularTop = Color(0x70FFFFFF),
            specularBottom = Color(0x36FFFFFF),
            shadowOuter = Color(0x52000000),
            divider = Color(0x1EFFFFFF),
        )
    } else {
        RelayColors(
            dark = false,
            bgBase = pal.bgBase,
            card1 = Color(0xB8FFFFFF),
            card2 = Color(0x76FFFFFF),
            control = Color(0x8EFFFFFF),
            input = Color(0xADFFFFFF),
            chip = Color(0x9EFFFFFF),
            chipFg = Color(0xFF1D2230),
            modal = Color(0xF2F7F7FC),
            item = Color(0x1212141E),
            pillTrack = Color(0x75FFFFFF),
            toggleOff = Color(0x38141824),
            text1 = Color(0xFF12151E),
            text2 = Color(0xFF3B4354),
            textMuted = Color(0xFF565F73),
            accent = accent,
            accentDot = accent,
            accentSoft = accent.copy(alpha = 0.15f),
            onAccent = pal.onAccent,
            rowSelected = accent.copy(alpha = 0.14f),
            mutedBtnBg = accent.copy(alpha = 0.15f),
            mutedBtnFg = accent,
            pingOk = Color(0xFF059669),
            warn = Color(0xFFD97706),
            danger = Color(0xFFDC2626),
            glassBorder = Color(0x88FFFFFF),
            glassHighlight = Color(0xE6FFFFFF),
            glassTopVeil = Color(0x6EFFFFFF),
            glassBottomVeil = Color(0x42F4F4FA),
            orbCore = pal.orbCore,
            orbMid = pal.orbMid,
            orbCrown = pal.orbCrown,
            orbBloom = pal.orbBloom,
            specularTop = Color(0xE8FFFFFF),
            specularBottom = Color(0x8CFFFFFF),
            shadowOuter = Color(0x24181422),
            divider = Color(0x1F12151E),
        )
    }
}

val DarkRelayColors = relayColorsFor(darkTheme = true, preset = BackdropPreset.SPOTIFY_WRAPPED)
val LightRelayColors = relayColorsFor(darkTheme = false, preset = BackdropPreset.SPOTIFY_WRAPPED)

val LocalRelayColors = staticCompositionLocalOf { DarkRelayColors }

@Composable
fun RemontyashTheme(
    darkTheme: Boolean = true,
    backdropPreset: BackdropPreset = BackdropPreset.SPOTIFY_WRAPPED,
    content: @Composable () -> Unit,
) {
    val relayColors = relayColorsFor(darkTheme = darkTheme, preset = backdropPreset)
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

    CompositionLocalProvider(LocalRelayColors provides relayColors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = typography,
            content = content,
        )
    }
}
