package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal data class BedsheetColors(
    val page: Color,
    val pageInk: Color,
    val pageMuted: Color,
    val rule: Color,
    val chip: Color,
    val linen: Color,
    val dye: Color,
    val hemHole: Color,
    val hemThread: Color,
    val ambient: Color,
    val sun: Color,
    val shine: Color,
    val shadow: Color,
    val shadowStrength: Float,
    val bandTint: Float,
    // The light that a full vertex colour stands for, at least the most that falls on the cloth.
    val headroom: Float,
    val printShade: Float,
    // The form, with the room's light already on it as it lies: the prototype lights what is
    // printed on the cloth too.
    val ink: Color,
    val soft: Color,
    val button: Color,
    val stitch: Color,
    val buttonInk: Color,
    val focusRing: Color,
) {
    internal companion object {
        val Light =
            BedsheetColors(
                page = Color(0xFFE3E8E6),
                pageInk = Color(0xFF1B292E),
                pageMuted = Color(0xFF4C5C61),
                rule = Color(0xFFC5CFCD),
                chip = Color(0xD1FFFFFF),
                linen = Color(red = .958f, green = .940f, blue = .905f),
                dye = Color(red = .20f, green = .31f, blue = .50f),
                hemHole = Color(0x80564C3E),
                hemThread = Color(0xE6FFFFFF),
                ambient = Color(red = .70f, green = .725f, blue = .765f),
                sun = Color(red = .335f, green = .285f, blue = .215f),
                shine = Color(red = .30f, green = .235f, blue = .15f),
                shadow = Color(red = .10f, green = .12f, blue = .13f),
                shadowStrength = 1f,
                bandTint = .07f,
                headroom = 1.3f,
                printShade = 1f,
                ink = Color(0xFF1D2B44),
                soft = Color(0xFF3E4C61),
                button = Color(0xFF263C61),
                stitch = Color(0xC7E1D9CA),
                buttonInk = Color(0xFFE5E3E2),
                focusRing = Color(0xFF2C4773),
            )
        val Dark =
            BedsheetColors(
                page = Color(0xFF0F1417),
                pageInk = Color(0xFFE9ECE8),
                pageMuted = Color(0xFF9DAAAC),
                rule = Color(0xFF263036),
                chip = Color(0xB8101519),
                linen = Color(red = .235f, green = .285f, blue = .365f),
                dye = Color(red = .70f, green = .76f, blue = .84f),
                hemHole = Color(0x9E06090E),
                hemThread = Color(0x57E1E6EB),
                ambient = Color(red = .62f, green = .66f, blue = .76f),
                sun = Color(red = .52f, green = .37f, blue = .21f),
                shine = Color(red = .26f, green = .16f, blue = .08f),
                shadow = Color.Black,
                shadowStrength = 1.45f,
                bandTint = .12f,
                headroom = 1.4f,
                printShade = .2f,
                ink = Color(0xFFF4E1D3),
                soft = Color(0xFFD0C4BE),
                button = Color(0xFFDCC5B3),
                stitch = Color(0xBF323B4F),
                buttonInk = Color(0xFF192030),
                focusRing = Color(0xFFC9D8F2),
            )
    }
}
