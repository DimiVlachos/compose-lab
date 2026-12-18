package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class MarbleCropColors(
    val screen: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val chip: Color,
    val accent: Color,
) {
    internal companion object {
        val Slab = Color(0xFFDDD8CF)
        val ChipEdge = Color(0xFFCFC8BC)
        val ChiselSteel = Color(0xFFB9C0C7)
        val ChiselBrass = Color(0xFFF0D088)
        val ChiselWalnut = Color(0xFF8A5A34)
        val PhotoSky = Color(0xFF2D4466)
        val PhotoSea = Color(0xFF23344A)

        val Light =
            MarbleCropColors(
                screen = Color(0xFFECEBE7),
                ink = Color(0xFF1F1D1A),
                muted = Color(0xFF6E6862),
                line = Color(0xFFDCD8D1),
                chip = Color(0xFFDFDCD5),
                accent = Color(0xFF925D22),
            )
        val Dark =
            MarbleCropColors(
                screen = Color(0xFF121211),
                ink = Color(0xFFECE9E4),
                muted = Color(0xFF9D968D),
                line = Color(0xFF2C2A27),
                chip = Color(0xFF2A2825),
                accent = Color(0xFFE5B97C),
            )
    }
}
