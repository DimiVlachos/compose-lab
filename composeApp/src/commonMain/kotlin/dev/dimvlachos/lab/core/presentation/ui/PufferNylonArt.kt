package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// The cover's cloth in one song's colours, from the top of the picture down.
internal class PufferDyes(
    val sky: Color,
    val ring: Color,
    val sun: Color,
    val farHill: Color,
    val nearHill: Color,
    val frontHill: Color,
)

// The puffer jacket's player in the prototype's own colours. [app] is the nylon of the jacket
// itself, and [amb] and [key] are how much light from above and from the window fall on it.
internal class PufferNylonColors(
    val app: Color,
    val print: Color,
    val tape: Color,
    val tapeInk: Color,
    val tapeMuted: Color,
    val thread: Color,
    val seek: Color,
    val icon: Color,
    val amb: Float,
    val key: Float,
    val songs: List<PufferDyes>,
) {
    internal companion object {
        val Light =
            PufferNylonColors(
                app = Color(0xFF22707B),
                print = Color(0xFFFFF6EA),
                tape = Color(0xFFF4F1E8),
                tapeInk = Color(0xFF102A2F),
                tapeMuted = Color(0xFF46605F),
                thread = Color(0xFF8FC3C8),
                seek = Color(0xFF0C3A43),
                icon = Color(0xFFFFF8EA),
                amb = 1f,
                key = 1f,
                songs =
                    listOf(
                        PufferDyes(
                            sky = Color(0xFF2B7C87),
                            ring = Color(0xFF3C909A),
                            sun = Color(0xFFF3E3C6),
                            farHill = Color(0xFF1F6873),
                            nearHill = Color(0xFF175661),
                            frontHill = Color(0xFF10444E),
                        ),
                        PufferDyes(
                            sky = Color(0xFF5D9EA3),
                            ring = Color(0xFF78B1B3),
                            sun = Color(0xFFF6D3B0),
                            farHill = Color(0xFF3F858D),
                            nearHill = Color(0xFF2A6C76),
                            frontHill = Color(0xFF1A545E),
                        ),
                        PufferDyes(
                            sky = Color(0xFF124650),
                            ring = Color(0xFF1B5762),
                            sun = Color(0xFFF2C987),
                            farHill = Color(0xFF1C5C67),
                            nearHill = Color(0xFF2A737E),
                            frontHill = Color(0xFF43909A),
                        ),
                    ),
            )
        val Dark =
            PufferNylonColors(
                app = Color(0xFF13444D),
                print = Color(0xFFF7E9DC),
                tape = Color(0xFFCECCC1),
                tapeInk = Color(0xFF0D2429),
                tapeMuted = Color(0xFF35504F),
                thread = Color(0xFF4F8D95),
                seek = Color(0xFF05191E),
                icon = Color(0xFFF6EAD6),
                amb = .85f,
                key = .85f,
                songs =
                    listOf(
                        PufferDyes(
                            sky = Color(0xFF174C55),
                            ring = Color(0xFF205C66),
                            sun = Color(0xFFE8C99C),
                            farHill = Color(0xFF113E47),
                            nearHill = Color(0xFF0C323A),
                            frontHill = Color(0xFF08262D),
                        ),
                        PufferDyes(
                            sky = Color(0xFF2D636A),
                            ring = Color(0xFF3A747B),
                            sun = Color(0xFFEDBD90),
                            farHill = Color(0xFF1E505A),
                            nearHill = Color(0xFF143F48),
                            frontHill = Color(0xFF0C2F37),
                        ),
                        PufferDyes(
                            sky = Color(0xFF08272E),
                            ring = Color(0xFF0D343C),
                            sun = Color(0xFFE2AB68),
                            farHill = Color(0xFF0E3B44),
                            nearHill = Color(0xFF174A54),
                            frontHill = Color(0xFF235D67),
                        ),
                    ),
            )
    }
}
