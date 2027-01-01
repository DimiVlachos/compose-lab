package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// The photo app in the prototype's own colours. The glass's green is the shader's.
internal class RibbedGlassColors(
    val app: Color,
    val ink: Color,
    val muted: Color,
    val heart: Color,
    val glassInk: Color,
    val scrim: Color,
    val dark: Boolean,
) {
    internal companion object {
        val Light =
            RibbedGlassColors(
                app = Color(0xFFF7F8F6),
                ink = Color(0xFF131A18),
                muted = Color(0xFF59645F),
                heart = Color(0xFFC9264B),
                glassInk = Color(0xFF0C1714),
                scrim = Color(0xFF0C1814),
                dark = false,
            )
        val Dark =
            RibbedGlassColors(
                app = Color(0xFF0C100F),
                ink = Color(0xFFEAF0ED),
                muted = Color(0xFF9AA8A2),
                heart = Color(0xFFFF6E8C),
                glassInk = Color(0xFFFFFFFF),
                scrim = Color(0xFF000000),
                dark = true,
            )
    }
}
