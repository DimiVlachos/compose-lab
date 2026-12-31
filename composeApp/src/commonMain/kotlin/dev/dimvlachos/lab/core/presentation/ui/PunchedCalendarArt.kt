package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class PunchedCalendarColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val segment: Color,
    val segmentMuted: Color,
    val selected: Color,
    val paper: Color,
    val print: Color,
    val faint: Color,
    val red: Color,
    val dark: Boolean,
) {
    internal companion object {
        val Light =
            PunchedCalendarColors(
                background = Color(0xFFE3E7EA),
                ink = Color(0xFF1D2A40),
                muted = Color(0xFF5A6573),
                segment = Color(0xFFD3DADF),
                segmentMuted = Color(0xFF55606D),
                selected = Color(0xFFFBFAF6),
                paper = Color(0xFFE7E5DE),
                print = Color(0xFF1D2A40),
                faint = Color(0xFF62676F),
                red = Color(0xFFA8431F),
                dark = false,
            )
        val Dark =
            PunchedCalendarColors(
                background = Color(0xFF10151D),
                ink = Color(0xFFE6E9EF),
                muted = Color(0xFF98A3B2),
                segment = Color(0xFF1B232E),
                segmentMuted = Color(0xFF98A3B2),
                selected = Color(0xFF33404F),
                paper = Color(0xFF2B3443),
                print = Color(0xFFE4E8EF),
                faint = Color(0xFF94A0B1),
                red = Color(0xFFF0A267),
                dark = true,
            )
    }
}

internal object PunchedCalendarFixedColors {
    val boxDark = Color(0xFF8A4B22)
    val boxLight = Color(0xFFF2BE75)
    val ledgeShade = Color(0xFF3C1900)
    val cutDark = Color(0xFFFFB861)
    val cutLight = Color(0xFFFFCC80)
    val punchEdge = Color(0x8C3C260A)
    val punchGroove = Color(0xFF462C0C)
    val punchShadow = Color(0xBF321E08)
    val knurlDark = Color(0x593C260A)
    val knurlLight = Color(0x4DFFF0C8)
    val domeLight = Color(0xF2FFF8DE)
    val domeMiddle = Color(0x8CECC87E)
    val domeRim = Color(0x8078521C)
}
