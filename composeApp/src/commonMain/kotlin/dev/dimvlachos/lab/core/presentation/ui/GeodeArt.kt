package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// The photo app around the stone. The stone itself looks the same in both themes, but for how far
// the sand around the opened halves dims.
internal class GeodeColors(
    val background: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val chip: Color,
    val sandDim: Float,
) {
    internal companion object {
        val Light =
            GeodeColors(
                background = Color(0xFFF6F4F1),
                text = Color(0xFF221E2A),
                muted = Color(0xFF6B6573),
                line = Color(0xFFE2DEDD),
                accent = Color(0xFF6B3A94),
                chip = Color(0xFFE9E5E4),
                sandDim = .46f,
            )
        val Dark =
            GeodeColors(
                background = Color(0xFF131217),
                text = Color(0xFFEFEBF2),
                muted = Color(0xFFA49DAF),
                line = Color(0xFF28242F),
                accent = Color(0xFFC79BF0),
                chip = Color(0xFF26222D),
                sandDim = .34f,
            )
        val Caption = Color(0xFFF6EEE6)
        val Sand = Color(0xFFC4B49B)
        val Pebble = Color(0xFF8C837A)
    }
}
