package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class FridgeDoorColors(
    val app: Color,
    val appInk: Color,
    val appMuted: Color,
    val rule: Color,
    val tick: Color,
    val tickInk: Color,
    val face: Color,
    val inInk: Color,
    val inMuted: Color,
    val jarInk: Color,
    val here: Color,
    // The traced picture's mean colour, which stands in until the picture is ready.
    val interior: Color,
    val void: Color,
    val glow: Color,
    val mist: Color,
    val photoDim: Float,
    val haloAjar: Float,
    val haloOpen: Float,
    val sheen: List<Color>,
    val gleam: List<Color>,
    val rim: List<Color>,
    val grain: Float,
    val pull: List<Color>,
    val pullMiddle: Float,
    val pullFoot: Color,
    val pullOutline: Color,
    val steel: List<Color>,
    val groove: List<Color>,
    val rib: List<Color>,
    val gasket: List<Color>,
) {
    internal companion object {
        val Shade = Color(0xFF061416)
        val Cast = Color(0xFF081C2A)

        val SheenShade = Color(0xFF00140C)
        val RimShade = Color(0xFF00190F)
        val PullShade = Color(0xFF00120A)

        val PhotoShade = Color(0xFF081820)
        val PhotoDim = Color(0xFF081216)
        val PhotoInk = Color(0xFFFFFFFF)

        val Light =
            FridgeDoorColors(
                app = Color(0xFFD3DDD3),
                appInk = Color(0xFF17251F),
                appMuted = Color(0xFF43564D),
                rule = Color(0xFF172D23).copy(alpha = .15f),
                tick = Color(0xFF2F6A50),
                tickInk = Color(0xFFFFFFFF),
                face = Color(0xFFB9C9BD),
                inInk = Color(0xFF0F2330),
                inMuted = Color(0xFF3A5261),
                jarInk = Color(0xFF1C3A4B),
                here = Color(0xFF124F6B),
                interior = Color(0xFFD6DCDF),
                void = Color(0xFF0A1319),
                glow = Color(0xFFE8F6FF),
                mist = Color(0xFFF4FBFF),
                photoDim = 0f,
                haloAjar = .9f,
                haloOpen = .25f,
                sheen =
                    listOf(
                        Color.White.copy(alpha = .34f),
                        Color.White.copy(alpha = .08f),
                        SheenShade.copy(alpha = 0f),
                        SheenShade.copy(alpha = .075f),
                    ),
                gleam = listOf(Color.White.copy(alpha = .17f), Color.White.copy(alpha = .15f)),
                rim =
                    listOf(
                        RimShade.copy(alpha = .24f),
                        Color.White.copy(alpha = .75f),
                        Color.White.copy(alpha = .2f),
                        Color.White.copy(alpha = 0f),
                    ),
                grain = .028f,
                pull = listOf(Color(0xFF74887A), Color(0xFF9EB0A3), Color(0xFFC8D4CA)),
                pullMiddle = .5f,
                pullFoot = Color.White.copy(alpha = .5f),
                pullOutline = Color.White.copy(alpha = .7f),
                steel =
                    listOf(
                        Color(0xFFF3F7F1),
                        Color(0xFFC6D2C6),
                        Color(0xFFB0BEB1),
                        Color(0xFFA2B2A5),
                    ),
                groove = listOf(Color(0xFF5D6C63), Color(0xFF77867C), Color(0xFF54625A)),
                rib = listOf(Color(0xFF8B989D), Color(0xFFDFE7EA), Color(0xFFA3B0B5)),
                gasket = listOf(Color(0xFF55646A), Color(0xFFA9B6BA), Color(0xFF69787E)),
            )
        val Dark =
            FridgeDoorColors(
                app = Color(0xFF17211D),
                appInk = Color(0xFFE7EFEA),
                appMuted = Color(0xFF9DB0A6),
                rule = Color(0xFFD6ECE1).copy(alpha = .12f),
                tick = Color(0xFF9FD0B6),
                tickInk = Color(0xFF0F2018),
                face = Color(0xFF2C3B34),
                inInk = Color(0xFFF0F8FD),
                inMuted = Color(0xFFB4CAD8),
                jarInk = Color(0xFF10293A),
                here = Color(0xFFA9DCF6),
                interior = Color(0xFF3D4D59),
                void = Color(0xFF04080B),
                glow = Color(0xFFBEE0F6),
                mist = Color(0xFFC5E1F4),
                photoDim = .2f,
                haloAjar = 1f,
                haloOpen = .42f,
                sheen =
                    listOf(
                        Color.White.copy(alpha = .05f),
                        Color.White.copy(alpha = .015f),
                        SheenShade.copy(alpha = 0f),
                        SheenShade.copy(alpha = .28f),
                    ),
                gleam = listOf(Color.White.copy(alpha = .035f), Color.White.copy(alpha = .03f)),
                rim =
                    listOf(
                        RimShade.copy(alpha = .5f),
                        Color.White.copy(alpha = .2f),
                        Color.White.copy(alpha = .05f),
                        Color.White.copy(alpha = 0f),
                    ),
                grain = .022f,
                pull = listOf(Color(0xFF050C09), Color(0xFF101915), Color(0xFF2A3831)),
                pullMiddle = .55f,
                pullFoot = Color.White.copy(alpha = .16f),
                pullOutline = Color.White.copy(alpha = .13f),
                steel =
                    listOf(
                        Color(0xFF5B6F66),
                        Color(0xFF33433C),
                        Color(0xFF222E29),
                        Color(0xFF1A2420),
                    ),
                groove = listOf(Color(0xFF0B100E), Color(0xFF131A17), Color(0xFF0A0E0C)),
                rib = listOf(Color(0xFF3B464B), Color(0xFF77868D), Color(0xFF4B585E)),
                gasket = listOf(Color(0xFF0D1417), Color(0xFF2E3A40), Color(0xFF141C20)),
            )
    }
}
