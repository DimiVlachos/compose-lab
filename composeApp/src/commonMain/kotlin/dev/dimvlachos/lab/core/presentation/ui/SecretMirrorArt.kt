package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class SecretMirrorColors(
    val background: Color,
    val paper: Color,
    val ink: Color,
    val dark: Boolean,
) {
    internal companion object {
        val Light =
            SecretMirrorColors(
                background = Color(0xFFEEE9DF),
                paper = Color(red = .985f, green = .962f, blue = .908f),
                ink = Color(red = .115f, green = .135f, blue = .235f),
                dark = false,
            )
        val Dark =
            SecretMirrorColors(
                background = Color(0xFF12110E),
                paper = Color(red = .137f, green = .124f, blue = .102f),
                ink = Color(red = .925f, green = .872f, blue = .765f),
                dark = true,
            )
    }
}
