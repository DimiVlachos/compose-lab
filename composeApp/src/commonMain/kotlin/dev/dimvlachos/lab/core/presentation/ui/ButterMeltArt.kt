package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// The butter, the pan and what is written on it are the same by day and by night.
internal class ButterMeltColors(
    val ground: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val focus: Color,
    // By night a row warms through toffee brown, so its white name stays readable on the way.
    val warm: Boolean,
) {
    internal companion object {
        val Undo = Color(0xFFFFE7A6)
        val Caption = Color(0xFFCDBFA9)
        val Button = Color(0xFFFFE296)

        val Light =
            ButterMeltColors(
                ground = Color(0xFFFBFAF7),
                ink = Color(0xFF211B15),
                muted = Color(0xFF6D6357),
                line = Color(0xFFE9E4DA),
                focus = Color(0xFF80530A),
                warm = false,
            )
        val Dark =
            ButterMeltColors(
                ground = Color(0xFF171412),
                ink = Color(0xFFF1EAE0),
                muted = Color(0xFFAA9F91),
                line = Color(0xFF2A2521),
                focus = Color(0xFFECC566),
                warm = true,
            )
    }
}
