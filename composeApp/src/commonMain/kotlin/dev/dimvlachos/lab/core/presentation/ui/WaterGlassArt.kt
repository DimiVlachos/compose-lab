package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// The flights screen in the prototype's own colours. The glass, its light and the wall behind it
// are worked out from [app] and [ink].
internal class WaterGlassColors(
    val app: Color,
    val ink: Color,
    val muted: Color,
    val card: Color,
    val hair: Color,
    val button: Color,
    val buttonInk: Color,
    val edge: Color,
    val cast: Color,
    val accent: Color,
    val dark: Boolean,
) {
    internal companion object {
        val Light =
            WaterGlassColors(
                app = Color(0xFFD9E2E5),
                ink = Color(0xFF10252E),
                muted = Color(0xFF455C66),
                card = Color(0xFFF6F9F9),
                hair = Color(0xFFDBE4E6),
                button = Color(0xFF10323F),
                buttonInk = Color(0xFFFFFFFF),
                edge = Color(0x47FFFFFF),
                cast = Color(0x470A2834),
                accent = Color(0xFF0A5A73),
                dark = false,
            )
        val Dark =
            WaterGlassColors(
                app = Color(0xFF141E23),
                ink = Color(0xFFE9F1F2),
                muted = Color(0xFF9DB0B7),
                card = Color(0xFF1C282E),
                hair = Color(0xFF2B3A41),
                button = Color(0xFFD9EBEF),
                buttonInk = Color(0xFF0C2129),
                edge = Color(0x12FFFFFF),
                cast = Color(0x99000000),
                accent = Color(0xFF86CFE2),
                dark = true,
            )
    }
}
