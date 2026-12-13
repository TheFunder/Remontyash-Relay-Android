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
)

val DarkRelayColors = RelayColors(
    dark = true,
    bgBase = Color(0xFF0B0E14),
    card1 = Color(0xFF11161F),
    card2 = Color(0xFF161C27),
    control = Color(0xFF1A2230),
    input = Color(0xFF0E131B),
    chip = Color(0xFF1A2230),
    chipFg = Color(0xFFCBD5E1),
    modal = Color(0xFF11161F),
    item = Color(0x0FFFFFFF),
    pillTrack = Color(0xFF0E131B),
    toggleOff = Color(0xFF273142),
    text1 = Color(0xFFF1F5F9),
    text2 = Color(0xFF8B98A9),
    textMuted = Color(0xFF8B98A9),
    accent = Color(0xFF22D3EE),
    accentDot = Color(0xFF22D3EE),
    accentSoft = Color(0x1F22D3EE),
    onAccent = Color(0xFF051319),
    rowSelected = Color(0x1A22D3EE),
    mutedBtnBg = Color(0x2422D3EE),
    mutedBtnFg = Color(0xFFCFFAFE),
    pingOk = Color(0xFF10B981),
    warn = Color(0xFFF59E0B),
    danger = Color(0xFFEF4444),
    glassBorder = Color(0x12FFFFFF),
    glassHighlight = Color(0x12FFFFFF),
)

val LightRelayColors = RelayColors(
    dark = false,
    bgBase = Color(0xFFF3F6FA),
    card1 = Color(0xFFFFFFFF),
    card2 = Color(0xFFF8FAFC),
    control = Color(0xFFE8EEF5),
    input = Color(0xFFFFFFFF),
    chip = Color(0xFFE8EEF5),
    chipFg = Color(0xFF334155),
    modal = Color(0xFFFFFFFF),
    item = Color(0x120F172A),
    pillTrack = Color(0xFFE8EEF5),
    toggleOff = Color(0xFFCBD5E1),
    text1 = Color(0xFF0F172A),
    text2 = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    accent = Color(0xFF0891B2),
    accentDot = Color(0xFF0891B2),
    accentSoft = Color(0x1E0891B2),
    onAccent = Color(0xFFFFFFFF),
    rowSelected = Color(0x1A0891B2),
    mutedBtnBg = Color(0x240891B2),
    mutedBtnFg = Color(0xFF0E7490),
    pingOk = Color(0xFF059669),
    warn = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    glassBorder = Color(0x170F172A),
    glassHighlight = Color(0x170F172A),
)

val LocalRelayColors = staticCompositionLocalOf { DarkRelayColors }

@Composable
fun RemontyashTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val relayColors = if (darkTheme) DarkRelayColors else LightRelayColors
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
