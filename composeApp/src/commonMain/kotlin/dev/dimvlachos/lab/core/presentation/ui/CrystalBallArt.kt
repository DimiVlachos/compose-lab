package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class CrystalBallScreenColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val field: Color,
    val card: Color,
    val accent: Color,
    val mark: Color,
    val amber: Color,
    val wispFrom: Color,
    val wispTo: Color,
    val dark: Boolean,
) {
    val clearDisc = Color(0x2478648C)

    val picked = Color(0x1AC2601C)
    val active = Color(0x12C2601C)

    val shadow = Color(0x40281432)

    internal companion object {
        val GlassHi = Color(0xFF45306E)
        val GlassMid = Color(0xFF21153D)
        val GlassRim = Color(0xFF0E0819)

        val Brass0 = Color(0xFF6C4A1E)
        val Brass1 = Color(0xFFD8AB5C)
        val Brass2 = Color(0xFFF3D58E)
        val Brass3 = Color(0xFF5A3C16)

        val Mist =
            listOf(Color(0xFF9E70FF), Color(0xFF60D0C8), Color(0xFFFF9650), Color(0xFFD678D2))

        val MistWarm = Color(0xFFFFC478)

        val Strand = Color(0xFFE6D2FF)

        val Fog0 = Color(0xFFF0E8FC)
        val Fog1 = Color(0xFFDED2F4)
        val Fog2 = Color(0xFFBEACE2)

        val Underglow = Color(0xFFFFBE78)
        val InnerRim = Color(0xFFC8B0FF)

        val HaloCold = Color(0xFFFF965A)
        val HaloWarm = Color(0xFFFFB05A)
        val HaloOuter = Color(0xFF9664FF)

        val PumpkinArt = Color(0xFFF0A24F) to Color(0xFFB5482B)
        val LanternArt = Color(0xFF8A6AD8) to Color(0xFF3C2A78)
        val BonfireArt = Color(0xFFD27A4A) to Color(0xFF6E3D2A)
        val Avatar = Color(0xFFE79A5A) to Color(0xFF9B4F8E)

        val Light =
            CrystalBallScreenColors(
                background = Color(0xFFF5EFE6),
                ink = Color(0xFF241A2E),
                muted = Color(0xFF6F6577),
                line = Color(0xFFE6DCCF),
                field = Color(0xFFFFFAF3),
                card = Color(0xFFFFFAF3),
                accent = Color(0xFFC2601C),
                mark = Color(0xFFA9521A),
                amber = Color(0xFFD67A28),
                wispFrom = Color(0xFFD27828),
                wispTo = Color(0xFF764EC4),
                dark = false,
            )
        val Dark =
            CrystalBallScreenColors(
                background = Color(0xFF15111B),
                ink = Color(0xFFEFE8F2),
                muted = Color(0xFFA198AA),
                line = Color(0xFF2F2738),
                field = Color(0xFF221B2B),
                card = Color(0xFF1F1827),
                accent = Color(0xFFF0964A),
                mark = Color(0xFFFFB066),
                amber = Color(0xFFFFB668),
                wispFrom = Color(0xFFFFC482),
                wispTo = Color(0xFFC4A0FF),
                dark = true,
            )
    }
}
