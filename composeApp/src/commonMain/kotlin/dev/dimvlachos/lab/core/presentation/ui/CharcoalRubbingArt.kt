package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class CharcoalRubbingColors(
    val page: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val chip: Color,
    val paperShade: Float,
) {
    companion object {
        val Light =
            CharcoalRubbingColors(
                page = Color(0xFFFBFAF7),
                ink = Color(0xFF23211D),
                muted = Color(0xFF78736A),
                line = Color(0xFFE7E3DA),
                accent = Color(0xFF2F6B58),
                chip = Color(0xFFE6EEE9),
                paperShade = 1f,
            )
        val Dark =
            CharcoalRubbingColors(
                page = Color(0xFF171816),
                ink = Color(0xFFE9E6DE),
                muted = Color(0xFF9A958A),
                line = Color(0xFF2C2D2A),
                accent = Color(0xFF8FCDB5),
                chip = Color(0xFF25302B),
                paperShade = .84f,
            )
    }
}

internal object CharcoalRubbingPigments {
    val Charcoal = Color(0xFF222021)
    val Paper = Color(0xFFF9F0DC)
    val FibreDark = Color(0x2178623E)
    val FibreLight = Color(0x47FFFFFA)
    val PaperEdge = Color(0x66FFFDF5)
    val Warm = Color(0x1A96703E)

    val EdgeShadow = Color(0x1F140E06)
    val RollShadow = Color(0xFF120C05)
    val CurveShade = Color(0xFF342410)

    val StickTop = Color(0xFF5A5654)
    val StickSide = Color(0xFF34312F)
    val StickBottom = Color(0xFF151414)
    val StickShine = Color(0x17FFFFFF)
    val StickPit = Color(0x47000000)
    val StickShadow = Color(0x33140E08)

    val BronzeDeep = Color(0xFF58422C)
    val BronzePatina = Color(0xFF546C5C)
    val BronzePolished = Color(0xFFBE8E54)
    val Highlight = Color(0xFF78684A)
    val Mortar = Color(0xFF625E56)
    val Stone = Color(0xFF807A70)
    val StoneLight = Color(0xFFA29886)
    val Moss = Color(0xFF5C6E42)
    val GroovedShadow = Color(0x210C0A06)

    val StonePlate = Color(0xFF6E6A60)
    val BronzePlate = Color(0xFF564430)
}
