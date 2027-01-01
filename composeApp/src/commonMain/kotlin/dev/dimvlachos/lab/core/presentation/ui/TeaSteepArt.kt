package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class TeaSteepColors(
    val page: Color,
    val ink: Color,
    val muted: Color,
    val tag: Color,
    val tagInk: Color,
    val tagMuted: Color,
    val focus: Color,
) {
    companion object {
        val Light =
            TeaSteepColors(
                page = Color(0xFFF5F7F7),
                ink = Color(0xFF182023),
                muted = Color(0xFF526065),
                tag = Color(0xFFFBF7EC),
                tagInk = Color(0xFF2C2013),
                tagMuted = Color(0xFF6D5A43),
                focus = Color(0xFF8A4B12),
            )
        val Dark =
            TeaSteepColors(
                page = Color(0xFF11181B),
                ink = Color(0xFFE8EBE9),
                muted = Color(0xFFA3AFB1),
                tag = Color(0xFFD9D0BD),
                tagInk = Color(0xFF251A0E),
                tagMuted = Color(0xFF57462F),
                focus = Color(0xFFF0B670),
            )
    }
}

internal object TeaSteepInk {
    // How much green a dark screen adds where the tea is stronger than the deepest pull, so that
    // the strands read as amber and not as red.
    const val AmberInDark = .45f

    val stringShadow = Color(0x331E1408)
    val stringBody = Color(0xFFA08C6C)
    val stringThread = Color(0xFFFBF5E6)
    val lakeInDark = Color(0xFFC7C7C7)
    val lemonInDark = Color(0xFFDBDBDB)
    val tagShine = Color(0x80FFFFFF)
    val tagShade = Color(0x1278501E)
    val tagShadowNear = Color(0x38281A0A)
    val tagShadowFar = Color(0x29281A0A)
}
