package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class SecretMirrorColors(
    val background: Color,
    val paper: Color,
    val ink: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val chip: Color,
    val dark: Boolean,
) {
    internal companion object {
        val Light =
            SecretMirrorColors(
                background = Color(0xFFEEE9DF),
                paper = Color(red = .985f, green = .962f, blue = .908f),
                ink = Color(red = .115f, green = .135f, blue = .235f),
                text = Color(0xFF1D2238),
                muted = Color(0xFF6D6A66),
                line = Color(0xFFDCD4C4),
                accent = Color(0xFF8A5F1C),
                chip = Color(0xFFE4DCCB),
                dark = false,
            )
        val Dark =
            SecretMirrorColors(
                background = Color(0xFF12110E),
                paper = Color(red = .137f, green = .124f, blue = .102f),
                ink = Color(red = .925f, green = .872f, blue = .765f),
                text = Color(0xFFEFE7D6),
                muted = Color(0xFFA2978A),
                line = Color(0xFF2D2922),
                accent = Color(0xFFE0B062),
                chip = Color(0xFF23201A),
                dark = true,
            )
    }
}

internal object SecretMirrorBrass {
    val Tint = Color(red = 1f, green = .865f, blue = .60f)
    val Lift = Color(red = .085f, green = .062f, blue = .03f)
    val Rim = Color(red = .30f, green = .185f, blue = .065f)
    val Highlight = Color(red = 1f, green = .86f, blue = .58f)
    val Sheen = Color(red = 1f, green = .93f, blue = .75f)
    val BandLow = Color(red = .40f, green = .26f, blue = .095f)
    val BandHigh = Color(red = .98f, green = .80f, blue = .46f)
    val LidLow = Color(red = .60f, green = .41f, blue = .17f)
    val LidHigh = Color(red = 1f, green = .88f, blue = .60f)
    val LidGlint = Color(red = 1f, green = .9f, blue = .65f)
    val BevelLow = Color(red = .45f, green = .29f, blue = .11f)
    val BevelHigh = Color(red = 1f, green = .90f, blue = .64f)
}
