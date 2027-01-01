package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// Only the page follows the theme: the room behind the glass is the same evening in both.
internal class PeppersGhostColors(
    val dark: Boolean,
    val background: Color,
    val ink: Color,
    val muted: Color,
    val cta: Color,
    val onCta: Color,
    val pill: Color,
    val pillInk: Color,
    val lamp: Color,
    val headerInk: Color,
    val headerCream: Color,
) {
    internal companion object {
        val Light =
            PeppersGhostColors(
                dark = false,
                background = Color(0xFFF7F5EF),
                ink = Color(0xFF1C2621),
                muted = Color(0xFF67695F),
                cta = Color(0xFF22402F),
                onCta = Color(0xFFF7F5EF),
                pill = Color(0xFFFCFAF5),
                pillInk = Color(0xFF1C2621),
                lamp = Color(0xFFA8651A),
                headerInk = Color(0xFF1C2621),
                headerCream = Color(0xFFF6EEE0),
            )
        val Dark =
            PeppersGhostColors(
                dark = true,
                background = Color(0xFF151815),
                ink = Color(0xFFEBE9DF),
                muted = Color(0xFFA2A598),
                cta = Color(0xFFA9D0B4),
                onCta = Color(0xFF10231A),
                pill = Color(0xFF212521),
                pillInk = Color(0xFFEBE9DF),
                lamp = Color(0xFFF0B765),
                headerInk = Color(0xFFEBE9DF),
                headerCream = Color(0xFFF6EEE0),
            )
    }
}

internal object PeppersGhostSwatches {
    val Moss = listOf(Color(0xFF7FA57F), Color(0xFF2F5F42), Color(0xFF12291C))
    val Rust = listOf(Color(0xFFD98A63), Color(0xFF9A4425), Color(0xFF4B1C0E))
    val Midnight = listOf(Color(0xFF8199C4), Color(0xFF2C4170), Color(0xFF111B33))
    val Oat = listOf(Color(0xFFEFE3CB), Color(0xFFC9B591), Color(0xFF87734F))
}
