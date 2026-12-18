package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class AmberPinColors(
    val background: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val mine: Color,
    val onMine: Color,
    val bar: Color,
    val amberInk: Color,
) {
    internal companion object {
        val WhoCarol = Color(0xFFB0573F)
        val WhoDan = Color(0xFF3F7194)
        val WhoMaya = Color(0xFF7D5AA6)
        val FaceCarol = Color(0xFFB0695A)
        val FaceDan = Color(0xFF4F7F9E)
        val HoneyLiquidEdge = Color(0xFFFFF0B0)
        val HoneyLiquidMid = Color(0xFFFCCE68)
        val HoneyLiquidCore = Color(0xFFF2AA42)
        val HoneySetEdge = Color(0xFFFFDE8C)
        val HoneySetMid = Color(0xFFF2A038)
        val HoneySetCore = Color(0xFFCC6816)
        val BeadLight = Color(0xFFFFE2A0)
        val BeadMid = Color(0xFFE08A1E)
        val BeadDeep = Color(0xFF8E3C08)
        val GlowRing = Color(0x73E59628)
        val GlowHalo = Color(0x59F0A032)

        val Light =
            AmberPinColors(
                background = Color(0xFFF3F1EC),
                card = Color(0xFFFFFFFF),
                ink = Color(0xFF1F2226),
                muted = Color(0xFF767980),
                line = Color(0xFFE2DED7),
                mine = Color(0xFF2F6F62),
                onMine = Color(0xFFFFFFFF),
                // The prototype's 92% bar is frosted by a backdrop blur; without one, its mix over
                // the background, made opaque, keeps scrolled text from reading through it.
                bar = Color(0xFFF9F8F5),
                amberInk = Color(0xFFB5600E),
            )
        val Dark =
            AmberPinColors(
                background = Color(0xFF121315),
                card = Color(0xFF212226),
                ink = Color(0xFFECEBE8),
                muted = Color(0xFF9A9CA3),
                line = Color(0xFF2E2F34),
                mine = Color(0xFF2B6A5D),
                onMine = Color(0xFFF2FBF8),
                bar = Color(0xFF18191B),
                amberInk = Color(0xFFF0A85A),
            )
    }
}
