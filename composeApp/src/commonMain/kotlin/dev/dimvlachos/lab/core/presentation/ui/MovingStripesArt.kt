package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class MovingStripesColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val chip: Color,
    val accent: Color,
    val accentInk: Color,
    val pageDim: Color,
    val filmMargin: Color,
    val filmMark: Color,
) {
    companion object {
        val PrintInk = Color(0xCC07090C)
        val Avatar = Color(0xFF2F7F86)
        val AvatarInk = Color(0xFFFFFFFF)

        // The film's own light and shade, the same over either theme's page.
        val ContactShadow = Color.Black
        val SheenInk = Color(235, 248, 255)
        val EdgeLight = Color.White
        val EdgeShade = Color.Black

        val Light =
            MovingStripesColors(
                background = Color(0xFFFBFAF7),
                ink = Color(0xFF182221),
                muted = Color(0xFF66716F),
                line = Color(0xFFE4E3DC),
                chip = Color(0xFFECEAE3),
                accent = Color(0xFFC2472C),
                accentInk = Color(0xFFFFFFFF),
                pageDim = Color(0xFF04090B).copy(alpha = .3f),
                filmMargin = Color(150, 180, 188).copy(alpha = .3f),
                filmMark = Color(30, 44, 48).copy(alpha = .6f),
            )

        val Dark =
            MovingStripesColors(
                background = Color(0xFF0F1415),
                ink = Color(0xFFE9EFED),
                muted = Color(0xFF93A19E),
                line = Color(0xFF232C2D),
                chip = Color(0xFF1E2728),
                accent = Color(0xFFFF8F68),
                accentInk = Color(0xFF34120A),
                pageDim = Color(0xFF04090B).copy(alpha = .42f),
                filmMargin = Color(190, 220, 228).copy(alpha = .17f),
                filmMark = Color(225, 238, 240).copy(alpha = .6f),
            )
    }
}
