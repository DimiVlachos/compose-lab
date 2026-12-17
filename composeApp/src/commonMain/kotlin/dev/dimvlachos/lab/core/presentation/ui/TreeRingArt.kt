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
