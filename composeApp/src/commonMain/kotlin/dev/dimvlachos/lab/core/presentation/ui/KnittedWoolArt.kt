package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class KnittedWoolColors(
    val yarns: IntArray,
    val felt: Int,
    val ink: Color,
    val muted: Color,
    val tape: Color,
    val tapeInk: Color,
    val tapeThread: Color,
    val tapeWeft: Color,
    val tapeEdge: Color,
    val tapeSheen: Color,
    val tapeShadow: Color,
    val focus: Color,
) {
    val ground: Color = Color(felt or 0xFF000000.toInt())

    internal companion object {
        // One scene's yarns, 0xRRGGBB, in Yarn's order.
        private fun scene(
            base: Int,
            rib: Int,
            ink: Int,
            on: Int,
            track: Int,
            knob: Int,
            button: Int,
            glyph: Int,
            iconOff: Int,
            selected: Int,
            flameCore: Int,
        ): IntArray =
            intArrayOf(base, rib, ink, on, track, knob, button, glyph, iconOff, selected, flameCore)

        val Light =
            KnittedWoolColors(
                yarns =
                    scene(
                        base = 0xECE4D3,
                        rib = 0xE3DAC7,
                        ink = 0x234A5C,
                        on = 0xCB8F33,
                        track = 0x9AA09B,
                        knob = 0x234A5C,
                        button = 0xBCC2BD,
                        glyph = 0x1D4254,
                        iconOff = 0x8B918C,
                        selected = 0x234A5C,
                        flameCore = 0xE7C27C,
                    ) +
                        scene(
                            base = 0xB4775A,
                            rib = 0xA96D50,
                            ink = 0xF7ECDC,
                            on = 0xF0C06A,
                            track = 0x8F5A42,
                            knob = 0xFBF3E6,
                            button = 0x94573F,
                            glyph = 0xF7ECDC,
                            iconOff = 0x8A5841,
                            selected = 0x552B1F,
                            flameCore = 0xFBE3B0,
                        ) +
                        scene(
                            base = 0x3B5266,
                            rib = 0x34495C,
                            ink = 0xEFE8DA,
                            on = 0xD9A24C,
                            track = 0x2A3B4B,
                            knob = 0xEFE8DA,
                            button = 0x47617A,
                            glyph = 0xEFE8DA,
                            iconOff = 0x647C90,
                            selected = 0x8FB0BF,
                            flameCore = 0xF2D08C,
                        ),
                felt = 0xC9C5BA,
                ink = Color(0xFF1F2B31),
                muted = Color(0xFF3C484D),
                tape = Color(0xFFF5F0E5),
                tapeInk = Color(0xFF22313A),
                tapeThread = Color(0xFFB88634),
                tapeWeft = Color(0xFF5A4C30),
                tapeEdge = Color(0x335F4E2D),
                tapeSheen = Color(0x29FFFFFF),
                tapeShadow = Color(0xFF14120C),
                focus = Color(0xFF17323F),
            )
        val Dark =
            KnittedWoolColors(
                yarns =
                    scene(
                        base = 0x514D47,
                        rib = 0x48443F,
                        ink = 0xECE4D4,
                        on = 0xD39A45,
                        track = 0x2F2C29,
                        knob = 0xDDD5C5,
                        button = 0x655F58,
                        glyph = 0xECE4D4,
                        iconOff = 0x857D73,
                        selected = 0x7BA4B4,
                        flameCore = 0xF0CD8B,
                    ) +
                        scene(
                            base = 0x55403A,
                            rib = 0x4B3833,
                            ink = 0xF0DCC6,
                            on = 0xDD9F58,
                            track = 0x382925,
                            knob = 0xEAD7C2,
                            button = 0x664D45,
                            glyph = 0xF0DCC6,
                            iconOff = 0x846A60,
                            selected = 0xC88567,
                            flameCore = 0xF3CF93,
                        ) +
                        scene(
                            base = 0x2B3A49,
                            rib = 0x253341,
                            ink = 0xCFDBE0,
                            on = 0xC4934A,
                            track = 0x1B2631,
                            knob = 0xC9D3D6,
                            button = 0x384B5D,
                            glyph = 0xCFDBE0,
                            iconOff = 0x54697B,
                            selected = 0x6E93A8,
                            flameCore = 0xE5C484,
                        ),
                felt = 0x202224,
                ink = Color(0xFFEEEBE3),
                muted = Color(0xFFB9BCBA),
                tape = Color(0xFF34383D),
                tapeInk = Color(0xFFF1ECE1),
                tapeThread = Color(0xFFC9A15A),
                tapeWeft = Color(0xFFFFFFFF),
                tapeEdge = Color(0x40000000),
                tapeSheen = Color(0x12FFFFFF),
                tapeShadow = Color(0xFF14120C),
                focus = Color(0xFFF1ECE1),
            )
    }
}
