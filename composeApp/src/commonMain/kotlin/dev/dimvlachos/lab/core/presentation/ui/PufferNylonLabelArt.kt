package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class PufferLabelColors(
    val stitch: Color,
    val shadow: Color,
    val shadowNear: Float,
    val shadowFar: Float,
) {
    internal companion object {
        val Grain = Color(0xFF283232)
        val Line = Color(0xFF1E6973)
        val Shade = Color(0xFF0F2D34)
        val Sheen = Color(0xFFFFFFFF)
        val Dusk = Color(0xFF032026)

        val Light =
            PufferLabelColors(
                stitch = Color(0xFF1F7681),
                shadow = Dusk,
                shadowNear = .5f,
                shadowFar = .35f,
            )
        val Dark =
            PufferLabelColors(
                stitch = Color(0xFF1B5C66),
                shadow = Color(0xFF000A0D),
                shadowNear = .55f,
                shadowFar = .45f,
            )
    }
}
