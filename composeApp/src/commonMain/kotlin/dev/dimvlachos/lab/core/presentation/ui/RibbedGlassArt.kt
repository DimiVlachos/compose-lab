package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal val GlassGroove = Color(0xFF081E18)

// The photo app in the prototype's own colours. The shader has its own for the glass; the ones from
// tint on are for the glass drawn without it.
internal class RibbedGlassColors(
    val app: Color,
    val ink: Color,
    val muted: Color,
    val heart: Color,
    val glassInk: Color,
    val scrim: Color,
    val dark: Boolean,
    // Washed over the photos behind the glass, by its alpha, once their saturation is changed.
    val tint: Color,
    val saturation: Float,
    val groove: Float,
    val glint: Float,
    val farGlint: Float,
    val lens: Color,
    val lensRim: Color,
    val windowRim: Color,
    val cut: Color,
) {
    internal companion object {
        val Light =
            RibbedGlassColors(
                app = Color(0xFFF7F8F6),
                ink = Color(0xFF131A18),
                muted = Color(0xFF59645F),
                heart = Color(0xFFC9264B),
                glassInk = Color(0xFF0C1714),
                scrim = Color(0xFF0C1814),
                dark = false,
                tint = Color(0x99F0FAF6),
                saturation = 1.9f,
                groove = .14f,
                glint = .55f,
                farGlint = .20f,
                lens = Color(0x47FFFFFF),
                lensRim = Color(0xD9FFFFFF),
                windowRim = Color(0xCCFFFFFF),
                cut = Color(0xFF4D927B),
            )
        val Dark =
            RibbedGlassColors(
                app = Color(0xFF0C100F),
                ink = Color(0xFFEAF0ED),
                muted = Color(0xFF9AA8A2),
                heart = Color(0xFFFF6E8C),
                glassInk = Color(0xFFFFFFFF),
                scrim = Color(0xFF000000),
                dark = true,
                tint = Color(0x9E040C09),
                saturation = 1.1f,
                groove = .30f,
                glint = .07f,
                farGlint = .03f,
                lens = Color(0x12C8E6DA),
                lensRim = Color(0x47C8E6DA),
                windowRim = Color(0x59C8E6DA),
                cut = Color(0xFF24493D),
            )
    }
}

// Each photographer's initials stand on a colour of their own, in the order of the photos. The
// profile is the lake's.
internal val GlassAvatars =
    listOf(
        Color(0xFFA8420F),
        Color(0xFF8A2F6B),
        Color(0xFFB03048),
        Color(0xFF3C4F9A),
        Color(0xFF0E6674),
        Color(0xFF7D3A14),
        Color(0xFF6A2C86),
        Color(0xFF1D4F43),
        Color(0xFF1D4F43),
    )
