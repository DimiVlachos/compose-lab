package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class PianoRollColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val paper: Color,
    val card: Color,
    val accent: Color,
    val accentInk: Color,
    val fibreLight: Color,
    val fibreDark: Color,
    val guide: Color,
    val bend: Color,
    val bendStrength: Float,
    val crest: Float,
    val barShadow: Color,
    val spoolShade: Color,
    val spoolSheen: Float,
    val lip: Color,
    val holeEdge: Color,
    val holeGlow: Float,
    val mark: Float,
    val focusRing: Color,
) {
    internal companion object {
        val Light =
            PianoRollColors(
                background = Color(0xFFFBF8F2),
                ink = Color(0xFF241D15),
                muted = Color(0xFF7A6F61),
                line = Color(0xFFE7DFD1),
                paper = Color(0xFFF1E4C8),
                card = Color(0xFFFFFDF8),
                accent = Color(0xFF8F3F2C),
                accentInk = Color(0xFFFFF8EF),
                fibreLight = Color(0x66FFFFFF),
                fibreDark = Color(0x1A785628),
                guide = Color(0x388F3F2C),
                bend = Color(0xFF6E4214),
                bendStrength = .26f,
                crest = .5f,
                barShadow = Color(0x18542E0A),
                spoolShade = Color(0xFF683C10),
                spoolSheen = .5f,
                lip = Color(0xBFFFFFFF),
                holeEdge = Color(0xFF4A2F14),
                holeGlow = .13f,
                mark = .22f,
                focusRing = Color(0xFF7A6F61),
            )
        val Dark =
            PianoRollColors(
                background = Color(0xFF16130F),
                ink = Color(0xFFEFE6D6),
                muted = Color(0xFFA39783),
                line = Color(0xFF2C2720),
                paper = Color(0xFF3A3126),
                card = Color(0xFF1F1B16),
                accent = Color(0xFFEBA765),
                accentInk = Color(0xFF2A1706),
                fibreLight = Color(0x0DFFEBC8),
                fibreDark = Color(0x1F000000),
                guide = Color(0x29EBBE82),
                bend = Color(0xFF0E0702),
                bendStrength = .5f,
                crest = .07f,
                barShadow = Color(0x1C080400),
                spoolShade = Color(0xFF0A0501),
                spoolSheen = .1f,
                lip = Color(0x66FFE2B0),
                holeEdge = Color(0xFF0C0906),
                holeGlow = .2f,
                mark = .3f,
                focusRing = Color(0xFFF2C27A),
            )
    }
}

// Not themed: the inside of the case has its own light.
internal object PianoRollCaseColors {
    val walnut = Color(0xFF2B190E)
    val grainLight = Color(0xFF784624)
    val grainDark = Color(0xFF0A0502)
    val shadow = Color(0xFF000000)
    val warmth = Color(0xFFFFA046)
    val warmthEdge = Color(0xFFFF8C3C)

    val lampBack = Color(0xFF7A3208)
    val lampTop = Color(0xFFC65F12)
    val lampMiddle = Color(0xFFF08C22)
    val lampAtBar = Color(0xFFFFC65C)
    val lampUnderBar = Color(0xFFFFB347)
    val lampFoot = Color(0xFF6B2C08)
    val lampCore = Color(0xFFFFF0BE)
    val lampHalo = Color(0xFFFFDC8C)

    val crestLight = Color(0xFFFFF5DC)
    val sheen = Color(0xFFFFF4D6)

    val brass =
        listOf(
            0f to Color(0xFFFFF0BD),
            .08f to Color(0xFFE9C877),
            .3f to Color(0xFFC5994A),
            .52f to Color(0xFFE6C37A),
            .74f to Color(0xFFA97B33),
            1f to Color(0xFF6D4A1B),
        )
    val brushLight = Color(0x1AFFF5C8)
    val brushDark = Color(0x17502D0A)
    val brassShine = Color(0xB3FFFADC)
    val holeRim = Color(0xA6FFF0BE)
    val hole = Color(0xFF2A1605)
    val screwLight = Color(0xFFFFEEBB)
    val screwDark = Color(0xFF7C5720)
    val screwSlot = Color(0xFF4B300D)

    val knob =
        listOf(
            0f to Color(0xFF2A1206),
            .2f to Color(0xFF7C4320),
            .36f to Color(0xFFC98A52),
            .5f to Color(0xFF8A4C24),
            .82f to Color(0xFF46210D),
            1f to Color(0xFF170802),
        )
    val knobCapTop = Color(0xFF6D4A1B)
    val knobCapShine = Color(0xFFFFE9AE)
    val knobCapFoot = Color(0xFF5A3A12)
    val knobNotch = Color(0xFF1C0A02)

    val glow =
        listOf(
            0f to Color(0xF2FFD682),
            .16f to Color(0x80FFB250),
            .45f to Color(0x29FF9632),
            1f to Color(0x00FF8C28),
        )
    val litHole = Color(0xFFFFF3CF)
    val mark = Color(0xFFF09A35)
    val underline = Color(0xFFEE9430)
    val cardShadow = Color(0x47000000)
}
