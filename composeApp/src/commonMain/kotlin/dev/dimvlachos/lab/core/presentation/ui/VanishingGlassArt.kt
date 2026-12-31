package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal object VanishingGlassOil {
    val Top = Color(red = 1f, green = .965f, blue = .84f)
    val Deep = Color(red = 1f, green = .93f, blue = .74f)
    val Ribbon = Color(red = 1f, green = .88f, blue = .60f)
    val Shade = Color(red = .45f, green = .30f, blue = .06f)
    val Glint = Color(red = 1f, green = .96f, blue = .82f)
}

internal class VanishingGlassColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val chip: Color,
    val chipLine: Color,
    val gold: Color,
    val button: Color,
    val buttonInk: Color,
) {
    internal companion object {
        val Light =
            VanishingGlassColors(
                background = Color(0xFFF2F4F3),
                ink = Color(0xFF16252A),
                muted = Color(0xFF55666A),
                chip = Color(0xFFE2E8E7),
                chipLine = Color(0xFFCDD7D6),
                gold = Color(0xFF8A5809),
                button = Color(0xFF16252A),
                buttonInk = Color(0xFFFFFFFF),
            )
        val Dark =
            VanishingGlassColors(
                background = Color(0xFF0F1719),
                ink = Color(0xFFE8EEED),
                muted = Color(0xFF97A7A9),
                chip = Color(0xFF1B2629),
                chipLine = Color(0xFF2B393D),
                gold = Color(0xFFEDBF68),
                button = Color(0xFFE8EEED),
                buttonInk = Color(0xFF10191B),
            )
    }
}

// What is drawn on the photo itself, which is the same in both themes.
internal object VanishingGlassPhotoInk {
    // The photo's mean colour, shown until it is decoded.
    val Placeholder = Color(0xFFC9B299)
    val Under = Color(0xFF3A2408)
    val Line = Color(0xFFFFFAF0)
    val Grip = Color(red = 1f, green = .969f, blue = .886f, alpha = .88f)
    val GripShadow = Color(red = .235f, green = .137f, blue = 0f, alpha = .35f)
    val GripMark = Color(0xFF7A4D05)
}
