package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class CloudSteamScreenColors(
    val background: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val empty: Color,
    val accent: Color,
    val accentInk: Color,
    val badge: Color,
    val cloudTop: Color,
    val cloudBottom: Color,
    val rainTop: Color,
    val rainBottom: Color,
    val cloudShadow: Color,
    val check: Color,
) {
    internal companion object {
        val AvatarFrom = Color(0xFFC98B5A)
        val AvatarTo = Color(0xFF7D4B3A)
        val AvatarInk = Color(0xFFFFFFFF)
        val TickCloud = Color(0xF2FFFFFF)
        val TickInk = Color(0xFF2F74B5)
        val BadgeInk = Color(0xFFFFFFFF)
        val Warm = Color(0xFFFFA85C)
        val WarmLift = Color(0xFFFFEEDC)
        val Water = Color(0xFF142846)
        val Sheen = Color(0xFFFFFFFF)

        val Light =
            CloudSteamScreenColors(
                background = Color(0xFFFBFBFA),
                card = Color(0xFFFFFFFF),
                ink = Color(0xFF1D2226),
                muted = Color(0xFF6F767C),
                line = Color(0xFFE4E6E3),
                empty = Color(0xFFECEEF0),
                accent = Color(0xFF2F74B5),
                accentInk = Color(0xFFFFFFFF),
                badge = Color(0xFFE0782F),
                cloudTop = Color(0xFFFFFFFF),
                cloudBottom = Color(0xFFDEE7F0),
                rainTop = Color(0xFFC4CDD8),
                rainBottom = Color(0xFF929EAE),
                cloudShadow = Color(0xFF283C5A),
                check = Color(0xFF2F74B5),
            )
        val Dark =
            CloudSteamScreenColors(
                background = Color(0xFF111416),
                card = Color(0xFF1B1F22),
                ink = Color(0xFFE9ECEE),
                muted = Color(0xFF98A0A6),
                line = Color(0xFF2A3034),
                empty = Color(0xFF1C2125),
                accent = Color(0xFF8CC3F2),
                accentInk = Color(0xFF0B2133),
                badge = Color(0xFFE98D4A),
                cloudTop = Color(0xFF5C6C7C),
                cloudBottom = Color(0xFF3E4A58),
                rainTop = Color(0xFF545F6E),
                rainBottom = Color(0xFF3A4350),
                cloudShadow = Color(0xFF000000),
                check = Color(0xFFD2E6F5),
            )
    }
}
