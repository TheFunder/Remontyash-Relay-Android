package com.remontyash.relay.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.remontyash.relay.ui.theme.LocalRelayColors

/**
 * Architectural matte backdrop (#0B0E14) with 24dp engineering micro-grid and a subtle 5% radial cyan glow.
 * Uses zero background animations so idle GPU load stays ~0%.
 */
@Composable
fun ArchitecturalBackdrop(
    dark: Boolean,
    connected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRelayColors.current
    val gridColor = if (dark) Color.White.copy(alpha = 0.025f) else Color(0xFF0F172A).copy(alpha = 0.04f)
    val glowAlpha = if (connected) 0.075f else 0.05f
    val glowColor = colors.accent.copy(alpha = glowAlpha)

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = colors.bgBase)

        val step = 24.dp.toPx()
        var x = step
        while (x < size.width) {
            drawLine(
                color = gridColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1f,
            )
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
            y += step
        }

        val glowCenter = Offset(size.width * 0.5f, size.height * 0.24f)
        val glowRadius = size.width * 0.85f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowColor, Color.Transparent),
                center = glowCenter,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = glowCenter,
        )
    }
}
