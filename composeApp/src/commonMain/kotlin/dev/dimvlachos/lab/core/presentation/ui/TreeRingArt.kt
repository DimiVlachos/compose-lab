package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// A chat's own content colours (a month's photo tint, a photo's sky) come as 0xRRGGBB, opaque.
internal fun treeRingRgb(rgb: Int): Color = Color(0xFF000000 or rgb.toLong())

// Art: the same in both themes; the wood is only dimmed in the dark one.
internal object TreeRingWoodColors {
    const val Early = 0xE4C79E
    const val Late = 0xA87448
    const val Line = 0x845632
    const val Pith = 0x785434
    const val BarkLight = 0x684A34
    const val BarkDeep = 0x3A281D
    const val InnerBark = 0xB88A5E
    const val Check = 0x2C1C12
    const val Vignette = 0x46280F
    const val Under = 0x8F6A48
    const val UnderDark = 0x5A412C
    const val Shadow = 0x46280F
    const val ShadowDark = 0x000000
}

internal class TreeRingScreenColors(
    val background: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val me: Color,
    val them: Color,
    val accent: Color,
    val pillGlowInk: Color,
    val pen: Color,
    val selFill: Color,
    val sheen: Color,
    val barDim: Color,
    val dark: Boolean,
) {
    val meInk = Color(0xFFFFFFFF)
    val calendarOn = Color(0xFF9A6430)
    val calendarOnBack = Color(0x2EB07A45)
    val pillGlow = Color(0x4DD9A465)
    val label = Color(0xDB201812)
    val labelInk = Color(0xFFFBF3E8)
    val labelShadow = Color(0x80281400)
    val dot = Color(0xFFFFF8EC)
    val dotRing = Color(0xBF28180A)
    val dotShadow = Color(0x59000000)
    val selLine = Color(0xD9FFFAEC)
    val cambium = Color(0xFF96683E)
    val avatarLight = Color(0xFFD08A4E)
    val avatarDeep = Color(0xFF9A4F2B)
    val avatarInk = Color(0xFFFFFFFF)
    val sun = Color(0x99FFFFFF)
    val photoShade = Color(0x24000000)

    internal companion object {
        val Light =
            TreeRingScreenColors(
                background = Color(0xFFFFFFFF),
                card = Color(0xFFF4F4F6),
                ink = Color(0xFF1C1E21),
                muted = Color(0xFF757A80),
                line = Color(0xFFE7E8EA),
                me = Color(0xFF2F6FE4),
                them = Color(0xFFECEEF1),
                accent = Color(0xFF2F6FE4),
                pillGlowInk = Color(0xFF8A5421),
                pen = Color(0x9E3A2C22),
                selFill = Color(0x6BFFF6E0),
                sheen = Color(0x38FFF8E8),
                barDim = Color(38, 30, 22, 61),
                dark = false,
            )
        val Dark =
            TreeRingScreenColors(
                background = Color(0xFF111315),
                card = Color(0xFF1D2023),
                ink = Color(0xFFE9EBEE),
                muted = Color(0xFF8F959B),
                line = Color(0xFF25292D),
                me = Color(0xFF3A78E6),
                them = Color(0xFF23272B),
                accent = Color(0xFF7AA7F5),
                pillGlowInk = Color(0xFFECC08A),
                pen = Color(0xB82E2016),
                selFill = Color(0x3DFFECC8),
                sheen = Color(0x1AFFF8E8),
                barDim = Color(0, 0, 0, 102),
                dark = true,
            )
    }
}
