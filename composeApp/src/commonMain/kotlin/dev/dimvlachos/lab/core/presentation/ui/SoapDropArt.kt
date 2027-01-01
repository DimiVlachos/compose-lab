package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class SoapDropColors(
    val night: Boolean,
    val chip: Color,
    val chipLow: Color,
    val chipInk: Color,
    val chipRim: Color,
    val chipEdge: Color,
    val heart: Color,
    val text: Color,
    val textSecond: Color,
    val deep: Color,
) {
    internal companion object {
        val TextShadow = Color(0xFF040C12)
        val Focus = Color.White

        val Light =
            SoapDropColors(
                night = false,
                chip = Color(0xFFFBFAF7),
                chipLow = Color(0xFFE6E6E2),
                chipInk = Color(0xFF17232D),
                chipRim = Color(0xF2FFFFFF),
                chipEdge = Color(0x33283846),
                heart = Color(0xFFC8372F),
                text = Color(0xFFFFFFFF),
                textSecond = Color(0xFFDFE8EC),
                deep = Color(red = .045f, green = .105f, blue = .135f),
            )

        val Dark =
            SoapDropColors(
                night = true,
                chip = Color(0xFF26323B),
                chipLow = Color(0xFF18222A),
                chipInk = Color(0xFFEDF3F5),
                chipRim = Color(0x57CDE4F0),
                chipEdge = Color(0x80000000),
                heart = Color(0xFFFF8273),
                text = Color(0xFFF4F7F8),
                textSecond = Color(0xFFCFDBE0),
                deep = Color(red = .022f, green = .052f, blue = .072f),
            )
    }
}
