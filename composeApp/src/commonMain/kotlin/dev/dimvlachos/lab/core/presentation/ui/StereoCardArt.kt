package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// The duplicates screen is the prototype's own app, with its own paper and accent.
internal class StereoCardColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val accentInk: Color,
    val soft: Color,
    val bar: Color,
    val avatar: Color,
    val cardTop: Color,
    val cardMiddle: Color,
    val cardBottom: Color,
    val board: Color,
    val rowTop: Color,
    val rowBottom: Color,
    val cardShadow: Float,
) {
    internal companion object {
        val Light =
            StereoCardColors(
                background = Color(0xFFFBFAF7),
                ink = Color(0xFF1D1B18),
                muted = Color(0xFF726D65),
                line = Color(0xFFE7E3DA),
                accent = Color(0xFF8A4B1C),
                accentInk = Color(0xFFFFFFFF),
                soft = Color(0xFFEFEBE2),
                bar = Color(0xFFFFFFFF),
                avatar = Color(0xFF3F7280),
                cardTop = Color(0xFFEFD4A4),
                cardMiddle = Color(0xFFE4C18A),
                cardBottom = Color(0xFFD3A96D),
                board = Color(0xFFD9B27A),
                rowTop = Color(0xFFEBCD9B),
                rowBottom = Color(0xFFD9B27A),
                cardShadow = .26f,
            )
        val Dark =
            StereoCardColors(
                background = Color(0xFF121314),
                ink = Color(0xFFEEECE7),
                muted = Color(0xFF9C9A94),
                line = Color(0xFF2A2B2C),
                accent = Color(0xFFE9B36A),
                accentInk = Color(0xFF2A1A05),
                soft = Color(0xFF28292B),
                bar = Color(0xFF191A1B),
                avatar = Color(0xFF3C5A62),
                cardTop = Color(0xFFC9A878),
                cardMiddle = Color(0xFFBB9766),
                cardBottom = Color(0xFFA37F52),
                board = Color(0xFFA88458),
                rowTop = Color(0xFFC09D6C),
                rowBottom = Color(0xFFA9855A),
                cardShadow = .5f,
            )
    }
}

// What is printed, worn and lit on the card is the same in both themes.
internal object StereoCardInks {
    val GrainLight = Color(0xFFFFF6DE).copy(alpha = .1f)
    val GrainDark = Color(0xFF5C3614).copy(alpha = .075f)
    val Foxing = Color(0xFF7A481A).copy(alpha = .16f)
    val FoxingEdge = Color(0xFF7A481A).copy(alpha = 0f)
    val BoardRim = Color(0xFF583212).copy(alpha = .28f)
    val BowLeft = Color(0xFF502A0A).copy(alpha = .24f)
    val BowLeftFade = Color(0xFF502A0A).copy(alpha = .04f)
    val BowCrest = Color(0xFFFFFAE6).copy(alpha = .2f)
    val BowCrestFade = Color(0xFFFFFAE6).copy(alpha = .05f)
    val BowRight = Color(0xFF502A0A).copy(alpha = .26f)
    val LipLit = Color(0xFFFFFAEA).copy(alpha = .45f)
    val LipLitEnd = Color(0xFFFFFAEA).copy(alpha = 0f)
    val LipShadeStart = Color(0xFF462408).copy(alpha = 0f)
    val LipShade = Color(0xFF462408).copy(alpha = .4f)
    val SideCaption = Color(0xFF4E2A14).copy(alpha = .82f)
    val Caption = Color(0xFF4E2A14).copy(alpha = .9f)
    val Border = Color(0xFF5E3614).copy(alpha = .45f)
    val Shadow = Color(0xFF000000)
    val PrintShadow = Color(0xFF2A1404)
    val EdgeDark = Color(0xFF301808).copy(alpha = .5f)
    val EdgeLight = Color(0xFFFFF8E6).copy(alpha = .22f)
    val Frame = Color(0xFF160A04)
    val Glare = Color(0xFFFFFCF0)
    val GlareEdge = Color(0x00FFFFFF)
    val AvatarInk = Color(0xFFFFFFFF)
}
