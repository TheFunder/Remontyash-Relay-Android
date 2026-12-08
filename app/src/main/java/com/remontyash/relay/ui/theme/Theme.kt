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
    val warn: Color,
    val danger: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
)

val DarkRelayColors = RelayColors(
    dark = true,
    bgBase = Color(0xFF081618),
    card1 = Color(0x7A12161D),
    card2 = Color(0x8A181E28),
    control = Color(0xAD222832),
    input = Color(0xD90E1014),
    chip = Color(0xEB262A33),
    chipFg = Color(0xFFD1D5DB),
    modal = Color(0xF214161B),
    item = Color(0x0DFFFFFF),
    pillTrack = Color(0xE614161C),
    toggleOff = Color(0xFF323640),
    text1 = Color(0xFFF8FAFC),
    text2 = Color(0xFF9CA3AF),
    textMuted = Color(0xFF8A93A2),
    accent = Color(0xFF10B981),
    accentDot = Color(0xFF34D399),
    accentSoft = Color(0x2410B981),
    onAccent = Color(0xFF05140E),
    rowSelected = Color(0x2E10B981),
    mutedBtnBg = Color(0xFF1D4D3E),
    mutedBtnFg = Color(0xFFECFDF5),
    warn = Color(0xFFF59E0B),
    danger = Color(0xFFF87171),
    glassBorder = Color(0x29FFFFFF),
    glassHighlight = Color(0x33FFFFFF),
)

val LightRelayColors = RelayColors(
    dark = false,
    bgBase = Color(0xFFE0EEF4),
    card1 = Color(0x94FFFFFF),
    card2 = Color(0xA6F8FAFC),
    control = Color(0xC7E2E8F0),
    input = Color(0xE6FFFFFF),
    chip = Color(0xF2E2E8F0),
    chipFg = Color(0xFF334155),
    modal = Color(0xF5F8FAFC),
    item = Color(0x0F0F172A),
    pillTrack = Color(0xDBCBD5E1),
    toggleOff = Color(0xFFCBD5E1),
    text1 = Color(0xFF0F172A),
    text2 = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    accent = Color(0xFF10B981),
    accentDot = Color(0xFF34D399),
    accentSoft = Color(0x2110B981),
    onAccent = Color(0xFF05140E),
    rowSelected = Color(0x2910B981),
    mutedBtnBg = Color(0xFF1D4D3E),
    mutedBtnFg = Color(0xFFECFDF5),
    warn = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    glassBorder = Color(0xBDFFFFFF),
    glassHighlight = Color(0xE6FFFFFF),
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
            fontSize = 21.sp,
            letterSpacing = (-0.5).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = GolosFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = GolosFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = GolosFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = MonoFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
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
