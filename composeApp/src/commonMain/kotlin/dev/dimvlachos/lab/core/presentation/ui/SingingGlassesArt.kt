package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// The prototype's own colours: art, the same whatever the app's palette.
internal class SingingGlassesColors(
    val dark: Boolean,
    val sky: List<Pair<Float, Color>>,
    val sun: Color,
    val glow: Color,
    val farHill: Color,
    val midHill: Color,
    val nearHill: Color,
    val table: List<Color>,
    val ink: Color,
    val sub: Color,
    val card: Color,
    val line: Color,
    val caustic: Color,
    val side: Color,
    val etch: Color,
    val tableGlow: Color,
    val streakShade: Color,
    val streakLight: Color,
    val tableEdge: Color,
    val contactShadow: Color,
    val footBack: Color,
    val footFront: Color,
    val footEdge: Color,
    val footGlint: Color,
    val rimBack: Color,
    val rimShade: Color,
    val surface: List<Pair<Float, Color>>,
    val waterLineShade: Color,
    val singGlow: Color,
    val streamShade: Color,
    val dropTint: Color,
    val flowTint: Color,
    val flowMix: Float,
    val flowAlpha: Float,
    val pill: Color,
    val track: Color,
    val pillInk: Color,
    val focus: Color,
) {
    val water = Color(92, 164, 208)
    val footInnerGlint = Color(255, 247, 236).copy(alpha = .4f)
    val markShadow = Color(40, 24, 30).copy(alpha = .3f)
    val mark = Color(255, 250, 242).copy(alpha = .6f)
    val rimLight = Color(255, 250, 243).copy(alpha = .92f)
    val shine = Color(255, 251, 244)
    val waterLine = Color(255, 250, 242).copy(alpha = .86f)
    val waterLineBack = Color(255, 250, 242).copy(alpha = .34f)
    val ripple = Color(255, 252, 246)
    val streamLight = Color(255, 253, 246).copy(alpha = .88f)
    val splashRing = Color(255, 253, 247)
    val splashPool = Color(255, 252, 245).copy(alpha = .7f)
    val drop = Color(255, 252, 245).copy(alpha = .85f)

    internal companion object {
        val Light =
            SingingGlassesColors(
                dark = false,
                sky =
                    listOf(
                        0f to Color(0xFFC9DAE6),
                        .35f to Color(0xFFE2E3E3),
                        .62f to Color(0xFFF6DCCB),
                        .84f to Color(0xFFFBC7A0),
                        1f to Color(0xFFFDB98B),
                    ),
                sun = Color(255, 250, 236),
                glow = Color(255, 214, 170),
                farHill = Color(0xFFB9B6C6),
                midHill = Color(0xFF8F98B0),
                nearHill = Color(0xFF66738F),
                table = listOf(Color(0xFFEFE2D8), Color(0xFFE8DFD9), Color(0xFFDDD6D3)),
                ink = Color(0xFF2B2630),
                sub = Color(43, 38, 48).copy(alpha = .68f),
                card = Color.White.copy(alpha = .44f),
                line = Color(43, 38, 48).copy(alpha = .18f),
                caustic = Color(255, 220, 184),
                side = Color(240, 246, 255),
                etch = Color.White.copy(alpha = .98f),
                tableGlow = Color(255, 190, 146),
                streakShade = Color.Black.copy(alpha = .025f),
                streakLight = Color(255, 236, 215).copy(alpha = .16f),
                tableEdge = Color(120, 90, 80).copy(alpha = .22f),
                contactShadow = Color(90, 64, 60).copy(alpha = .34f),
                footBack = Color.White.copy(alpha = .3f),
                footFront = Color.White.copy(alpha = .66f),
                footEdge = Color(96, 84, 96).copy(alpha = .35f),
                footGlint = Color(255, 247, 236),
                rimBack = Color(62, 66, 92).copy(alpha = .6f),
                rimShade = Color(52, 56, 84).copy(alpha = .6f),
                surface =
                    listOf(
                        0f to Color(255, 250, 242).copy(alpha = .92f),
                        .5f to Color(216, 212, 220).copy(alpha = .86f),
                        1f to Color(112, 142, 178).copy(alpha = .9f),
                    ),
                waterLineShade = Color(44, 62, 100).copy(alpha = .6f),
                singGlow = Color.White,
                streamShade = Color(52, 76, 120).copy(alpha = .42f),
                dropTint = Color(104, 140, 184).copy(alpha = .75f),
                flowTint = Color(92, 164, 208),
                flowMix = .62f,
                flowAlpha = .62f,
                pill = Color.White.copy(alpha = .82f),
                track = Color.White.copy(alpha = .34f),
                pillInk = Color(0xFF2B2630),
                focus = Color(0xFF7A3416),
            )

        val Dark =
            SingingGlassesColors(
                dark = true,
                sky =
                    listOf(
                        0f to Color(0xFF0C1322),
                        .3f to Color(0xFF1D2944),
                        .56f to Color(0xFF5A4560),
                        .78f to Color(0xFFB9694F),
                        1f to Color(0xFFF0A262),
                    ),
                sun = Color(255, 214, 156),
                glow = Color(255, 150, 86),
                farHill = Color(0xFF4A3A56),
                midHill = Color(0xFF2C2740),
                nearHill = Color(0xFF171829),
                table = listOf(Color(0xFF33201C), Color(0xFF150F12), Color(0xFF0C0A0E)),
                ink = Color(0xFFF6EBDF),
                sub = Color(246, 232, 218).copy(alpha = .72f),
                card = Color(16, 14, 24).copy(alpha = .42f),
                line = Color(255, 240, 225).copy(alpha = .2f),
                caustic = Color(255, 190, 120),
                side = Color(150, 150, 190),
                etch = Color(255, 246, 234).copy(alpha = .85f),
                tableGlow = Color(255, 150, 86),
                streakShade = Color.Black.copy(alpha = .13f),
                streakLight = Color(255, 236, 215).copy(alpha = .022f),
                tableEdge = Color.Black.copy(alpha = .4f),
                contactShadow = Color.Black.copy(alpha = .62f),
                footBack = Color(190, 150, 140).copy(alpha = .16f),
                footFront = Color(255, 214, 176).copy(alpha = .34f),
                footEdge = Color(20, 14, 20).copy(alpha = .5f),
                footGlint = Color(255, 247, 236).copy(alpha = .8f),
                rimBack = Color(255, 240, 225).copy(alpha = .5f),
                rimShade = Color(40, 26, 36).copy(alpha = .34f),
                surface =
                    listOf(
                        0f to Color(255, 214, 170).copy(alpha = .72f),
                        .45f to Color(206, 140, 124).copy(alpha = .6f),
                        1f to Color(96, 86, 122).copy(alpha = .72f),
                    ),
                waterLineShade = Color(28, 14, 26).copy(alpha = .42f),
                singGlow = Color(255, 226, 184),
                streamShade = Color(70, 38, 52).copy(alpha = .4f),
                dropTint = Color(255, 196, 150).copy(alpha = .8f),
                flowTint = Color(255, 214, 176),
                flowMix = .66f,
                flowAlpha = .46f,
                pill = Color(255, 226, 196).copy(alpha = .92f),
                track = Color(16, 14, 22).copy(alpha = .46f),
                pillInk = Color(0xFF33201A),
                focus = Color(0xFFFFD9A8),
            )
    }
}
