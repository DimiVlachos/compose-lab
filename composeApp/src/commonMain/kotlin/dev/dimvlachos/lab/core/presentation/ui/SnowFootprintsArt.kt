package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// Art: the same in both themes; the light that falls on it is what changes.
internal object SnowTownPaint {
    val Snow = Color(0xFFFFFFFF)
    val Roofs = listOf(Color(0xFF8D7466), Color(0xFF7D8792), Color(0xFF97847A))
    val RoofSnow = Color(0xFFFFFDFA)
    val Chimney = Color(0xFFA5644F)
    val NeedleDeep = Color(0x9E2C544A)
    val NeedlePale = Color(0x80466C5C)
    val Grass = Color(0xFFAEBB9F)
    val MapHouse = Color(0xFFB77D62)
    val MapTree = Color(0xFF4C7A63)
    val LampCore = Color(0xFFFFC460)
    val LampMid = Color(0xFFFFB050)
    val LampEdge = Color(0xFFFFAA46)

    val FaceBackground = Color(0xFFD9A04C)
    val Coat = Color(0xFF2F4A6B)
    val Neck = Color(0xFFC9864F)
    val Scarf = Color(0xFFB8473A)
    val Skin = Color(0xFFD99A66)
    val Beard = Color(0xFF5A3A22)
    val Hat = Color(0xFFB8473A)
    val HatBrim = Color(0xFFD8695A)
    val Bobble = Color(0xFFF4ECE2)
    val Eyes = Color(0xFF2C1E14)

    val Bristles =
        listOf(Color(0xFFD8BD8A), Color(0xFFB99A63), Color(0xFFECD9B0), Color(0xFF8F744A))
    val WoodLight = Color(0xFFE2AE72)
    val WoodMid = Color(0xFFC1864A)
    val WoodDark = Color(0xFF8A5628)
    val HandleHole = Color(0xFF5B3718)
    val WoodGrain = Color(0x40502D0F)
    val WoodShine = Color(0x8CFFF0D2)

    val MarkerRim = Color(0xFFFFFFFF)
    val MeShadow = Color(0x73142446)
    val FriendShadow = Color(0x6B142446)
}

internal class SnowFootprintsColors(
    val card: Color,
    val cardInk: Color,
    val cardMuted: Color,
    val cardLine: Color,
    val soft: Color,
    val stop: Color,
    val me: Color,
    val ambient: FloatArray,
    val sunlight: FloatArray,
    val flake: Color,
    val kerb: Color,
    val asphalt: Color,
    val lane: Color,
    val laneWidth: Float,
    // By night the bared map is lifted, or its roads would be lost in the dark.
    val mapGain: Float,
    val lampStrength: Float,
    val window: Color,
    val labelInk: Color,
    val labelShadow: Color,
    val drift: List<Pair<Float, Color>>,
    val brushShadow: Color,
    val meInk: Color,
    val meGlow: Color,
) {
    internal companion object {
        val Light =
            SnowFootprintsColors(
                card = Color(0xFFFBFCFE),
                cardInk = Color(0xFF1B2433),
                cardMuted = Color(0xFF5B6779),
                cardLine = Color(0xFFDDE4EE),
                soft = Color(0xFFE9EEF6),
                stop = Color(0xFFA83A2C),
                me = Color(0xFF2F6FD0),
                ambient = floatArrayOf(.39f, .5f, .74f),
                sunlight = floatArrayOf(1.06f, .87f, .57f),
                flake = Color(0xFFFFFFFF),
                kerb = Color(0xFFCFCDC9),
                asphalt = Color(0xFF4B586E),
                lane = Color(0xFFF0C768),
                laneWidth = 1.6f,
                mapGain = 1f,
                lampStrength = .5f,
                window = Color(0xFFFFD689),
                labelInk = Color(0xFF2C4474),
                labelShadow = Color(0xF2FFFCF4),
                drift =
                    listOf(
                        0f to Color(0xFFFFFFFF),
                        .55f to Color(0xFFEEF3FB),
                        1f to Color(0xFFB9C8E0),
                    ),
                brushShadow = Color(0x80263A68),
                meInk = Color(0xFF17315F),
                meGlow = Color(0xFFFFFFFF),
            )

        val Dark =
            SnowFootprintsColors(
                card = Color(0xFF18202D),
                cardInk = Color(0xFFE8EDF6),
                cardMuted = Color(0xFF9AA8BD),
                cardLine = Color(0xFF2A3546),
                soft = Color(0xFF232E40),
                stop = Color(0xFFF0988A),
                me = Color(0xFF5B9BF5),
                ambient = floatArrayOf(.095f, .135f, .235f),
                sunlight = floatArrayOf(.47f, .54f, .67f),
                flake = Color(0xFFC7DBFF),
                kerb = Color(0xFFE2DCCF),
                asphalt = Color(0xFF7F7A70),
                lane = Color(0xFFFFE09A),
                laneWidth = 2f,
                mapGain = 1.45f,
                lampStrength = .72f,
                window = Color(0xFFFFE2A0),
                labelInk = Color(0xFFDFE9FF),
                labelShadow = Color(0xD9081024),
                drift = listOf(0f to Color(0xFF8B9CBD), 1f to Color(0xFF4A5A7A)),
                brushShadow = Color(0x99030712),
                meInk = Color(0xFFDFE9FF),
                meGlow = Color(0xFF0A1430),
            )
    }
}
