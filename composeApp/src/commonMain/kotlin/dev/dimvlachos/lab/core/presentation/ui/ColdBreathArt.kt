package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class ColdBreathColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val chip: Color,
    val focusRing: Color,
    val scrubWarm: Color,
    val scrubCold: Color,
) {
    internal companion object {
        val Light =
            ColdBreathColors(
                background = Color(0xFFF3F5F6),
                ink = Color(0xFF17222D),
                muted = Color(0xFF5A6873),
                line = Color(0xFFDBE1E5),
                chip = Color(0xFFE3E8EB),
                focusRing = Color(0xFFA4461F),
                scrubWarm = Color(0xFFCC6C34),
                scrubCold = Color(0xFF2C709C),
            )
        val Dark =
            ColdBreathColors(
                background = Color(0xFF0F161D),
                ink = Color(0xFFE8EEF2),
                muted = Color(0xFF97A5B0),
                line = Color(0xFF1F2A34),
                chip = Color(0xFF1C2731),
                focusRing = Color(0xFFF0A070),
                scrubWarm = Color(0xFFCC6C34),
                scrubCold = Color(0xFF78B2D6),
            )
    }
}

// The film is a picture: these are the same in both themes.
internal object ColdBreathFilmColors {
    val captionInk = Color(0xFFF7FBFF)

    // The sky at each end, for the box of a film whose pictures are still being read.
    val warmSky = Color(0xFF8A6A86)
    val coldSky = Color(0xFF17294A)

    val dialShadow = Color(0x8C20160F)
    val dialWarm = Color(0xFFEFE2C8)
    val dialCold = Color(0xFFC4D4E0)
    val dialRim = Color(0xFF7B5A33)
    val dialMarks = Color(0xBF4A3A2C)
    val needle = Color(0xFFB23A1E)
    val needlePin = Color(0xFF3A2B20)
    val degrees = Color(0xFF2F241B)
}
