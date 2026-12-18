package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class WatermarkColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val incoming: Color,
    val chip: Color,
    val scrim: Color,
    val window: Float,
) {
    internal companion object {
        val Out1 = Color(0xFF2F6FE0)
        val Out2 = Color(0xFF2459C7)
        val OutInk = Color(0xFFFFFFFF)
        val Avatar = Color(0xFFC0753D)
        val AvatarInk = Color(0xFFFFFFFF)

        val Light =
            WatermarkColors(
                background = Color(0xFFFFFFFF),
                ink = Color(0xFF16181C),
                muted = Color(0xFF6B717B),
                line = Color(0xFFECEEF1),
                incoming = Color(0xFFEEF0F3),
                chip = Color(0xFFF1F2F5),
                scrim = Color(0xFF140F0A),
                window = 1f,
            )
        val Dark =
            WatermarkColors(
                background = Color(0xFF0E1013),
                ink = Color(0xFFECEEF2),
                muted = Color(0xFF8B919B),
                line = Color(0xFF1D2026),
                incoming = Color(0xFF22252C),
                chip = Color(0xFF1B1E23),
                scrim = Color(0xFF05060A),
                window = .82f,
            )
    }
}
