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
    val cobalt: Color,
    val cobaltDeep: Color,
    val specularTop: Color,
    val specularBottom: Color,
    val fluteHighlight: Color,
)

val DarkRelayColors = RelayColors(
    dark = true,
    bgBase = Color(0xFF05070C),
    card1 = Color(0xBA0A0E16),
    card2 = Color(0xC4101724),
    control = Color(0xCC162032),
    input = Color(0xD9080C14),
    chip = Color(0xD6162032),
    chipFg = Color(0xFFCBD8EB),
    modal = Color(0xEB0A0F18),
    item = Color(0x11BADCFF),
    pillTrack = Color(0xD9080C14),
    toggleOff = Color(0xFF222E42),
    text1 = Color(0xFFF3F7FF),
    text2 = Color(0xFF92A4BF),
    textMuted = Color(0xFF7688A6),
    accent = Color(0xFF38BDF8),
    accentDot = Color(0xFF38BDF8),
    accentSoft = Color(0x2438BDF8),
    onAccent = Color(0xFF041320),
    rowSelected = Color(0x292563EB),
    mutedBtnBg = Color(0x2438BDF8),
    mutedBtnFg = Color(0xFFD6F3FF),
    pingOk = Color(0xFF10B981),
    warn = Color(0xFFF59E0B),
    danger = Color(0xFFEF4444),
    glassBorder = Color(0x1AB8DCFF),
    glassHighlight = Color(0x18E2F2FF),
    cobalt = Color(0xFF2563EB),
    cobaltDeep = Color(0xFF0B2C8F),
    specularTop = Color(0x5CE2F2FF),
    specularBottom = Color(0x3D2563EB),
    fluteHighlight = Color(0x20D6F0FF),
)

val LightRelayColors = RelayColors(
    dark = false,
    bgBase = Color(0xFFEEF3FA),
    card1 = Color(0xCCFFFFFF),
    card2 = Color(0xD9F4F8FD),
    control = Color(0xE0E8EFF9),
    input = Color(0xEBFFFFFF),
    chip = Color(0xEAE2EBF8),
    chipFg = Color(0xFF1E2D44),
    modal = Color(0xF5FFFFFF),
    item = Color(0x110F172A),
    pillTrack = Color(0xEAE4ECF7),
    toggleOff = Color(0xFFC6D2E3),
    text1 = Color(0xFF0B1220),
    text2 = Color(0xFF42526B),
    textMuted = Color(0xFF60718C),
    accent = Color(0xFF0284C7),
    accentDot = Color(0xFF0284C7),
    accentSoft = Color(0x1F0284C7),
    onAccent = Color(0xFFFFFFFF),
    rowSelected = Color(0x1A2563EB),
    mutedBtnBg = Color(0x240284C7),
    mutedBtnFg = Color(0xFF0369A1),
    pingOk = Color(0xFF059669),
    warn = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    glassBorder = Color(0x1A0F2242),
    glassHighlight = Color(0xE0FFFFFF),
    cobalt = Color(0xFF2563EB),
    cobaltDeep = Color(0xFF1D4ED8),
    specularTop = Color(0xE0FFFFFF),
    specularBottom = Color(0x2E2563EB),
    fluteHighlight = Color(0x52FFFFFF),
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
