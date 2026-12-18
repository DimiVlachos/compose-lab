package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

// The ship in a bottle's colours, as the prototype's. The reading app's surfaces and text, its
// accent, the thread, the pages' and bottles' shadows and edges, the glass and the painting's
// dusk sky follow the theme; the rest of the painting, the wood, the putty sea, the sails, the
// hull, the cork and the tag are the same in both.
@Immutable
internal class ShipBottleColors(
    val background: Color,
    val paper: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val shelfInk: Color,
    val thread: Color,
    val pageShadow: Color,
    val pageEdge: Color,
    val bottleShadow: Color,
    val glassTop: Color,
    val glassFoot: Color,
    val glassEdge: Color,
    val rim: Color,
    val lip: Color,
    val skyTop: Color,
    val skyMid: Color,
    val skyLow: Color,
) {
    val sea = Color(0xFF5D6F86)
    val seaDeep = Color(0xFF1F3146)
    val sunStreak = Color(0xFFFFC896)
    val star = Color(0xFFFFF5E1)
    val ledge = Color(0xFF5A4A48)
    val ledgeLit = Color(0xFF7D625A)
    val spruce = Color(0xFF26302A)
    val beam = Color(0xFFFFECBE)
    val tower = Color(0xFFF1ECE2)
    val towerShade = Color(0xFF786E78)
    val gallery = Color(0xFF2D2A2A)
    val lantern = Color(0xFFFFE6A6)
    val roof = Color(0xFF9C2F2A)
    val house = Color(0xFFE9E3D6)
    val houseRoof = Color(0xFF8B2F2A)
    val shelfWood = Color(0xFF6B4A2C)
    val plankLit = Color(0xFFA57A50)
    val plank = Color(0xFF7D5534)
    val plankDeep = Color(0xFF5D3D24)
    val plankSheen = Color(0xFFFFEBC8)
    val cradle = Color(0xFF6D4A2D)
    val cradleSheen = Color(0xFFFFE1B4)
    val putty = Color(0xFF4F8FA0)
    val puttyDeep = Color(0xFF244B5A)
    val glint = Color(0xFFFFFFFF)
    val sailPaper = Color(0xFFF3EAD6)
    val sailTint = Color(0xFFF6ECD6)
    val sailShade = Color(0xFF503C1E)
    val rigLine = Color(0xFF46321E)
    val fakePaper = Color(0xFFF7F1E3)
    val fakeTitle = Color(0xFF7A3B2E)
    val fakeLines = Color(0xFF3C3228)
    val hull = Color(0xFF6E4329)
    val keel = Color(0xFF2F1E14)
    val stripe = Color(0xFFEFE2C4)
    val port = Color(0xFF2A1A10)
    val spar = Color(0xFF3B2617)
    val pennant = Color(0xFFA8342C)
    val cork = Color(0xFFB88A57)
    val corkEnd = Color(0xFFD3AA78)
    val corkGrain = Color(0xFF5A3719)
    val tag = Color(0xFFF2E6C9)
    val tagEdge = Color(0xFF5A4628)
    val eyelet = Color(0xFFB48A3C)
    val tagInk = Color(0xFF5A4428)

    internal companion object {
        val Dark =
            ShipBottleColors(
                background = Color(0xFF121416),
                paper = Color(0xFF1B1D1F),
                ink = Color(0xFFEBE7DF),
                muted = Color(0xFF9D978B),
                line = Color(0xFF2B2D2F),
                accent = Color(0xFF8CC3D3),
                shelfInk = Color(0xFFB9A58A),
                thread = Color(0xFFD8C7A6),
                pageShadow = Color(0x59000000),
                pageEdge = Color(0x1FFFFFFF),
                bottleShadow = Color(0x73000000),
                glassTop = Color(0x1AAAD7CD),
                glassFoot = Color(0x3878AAA0),
                glassEdge = Color(0x59000000),
                rim = Color(0xCC141E1E),
                lip = Color(0x40B4DCD2),
                skyTop = Color(0xFF1B2440),
                skyMid = Color(0xFF6B4F63),
                skyLow = Color(0xFFD08A5E),
            )

        val Light =
            ShipBottleColors(
                background = Color(0xFFEFECE4),
                paper = Color(0xFFFBF8F1),
                ink = Color(0xFF22201B),
                muted = Color(0xFF77705F),
                line = Color(0xFFE4DDCF),
                accent = Color(0xFF2F6577),
                shelfInk = Color(0xFF6C5A44),
                thread = Color(0xFF6A5233),
                pageShadow = Color(0x24281E14),
                pageEdge = Color(0x2E3C321E),
                bottleShadow = Color(0x383C230F),
                glassTop = Color(0x33CDEBE4),
                glassFoot = Color(0x4D78AA9E),
                glassEdge = Color(0x291E3C37),
                rim = Color(0x73284640),
                lip = Color(0x5996C3B9),
                skyTop = Color(0xFF2C3D66),
                skyMid = Color(0xFF9B6F7E),
                skyLow = Color(0xFFF0A86E),
            )
    }
}

internal class ShipRandom(seed: Long) {
    private var s = seed

    fun next(): Float {
        s = (s * 16807L) % 2147483647L
        return (s / 2147483647.0).toFloat()
    }
}

// Cape Arden Light at dusk, the article's painting, as the prototype's paintHero() draws it.
internal fun DrawScope.paintShipHero(colors: ShipBottleColors, w: Float, h: Float) {
    val r = ShipRandom(9)
    drawRect(
        Brush.verticalGradient(
            0f to colors.skyTop,
            .55f to colors.skyMid,
            1f to colors.skyLow,
            startY = 0f,
            endY = h * .62f,
        ),
        size = Size(w, h),
    )
    repeat(26) {
        val x = r.next() * w
        val y = r.next() * h * .32f
        val s = r.next() * 1.1f + .3f
        val a = .3f + r.next() * .6f
        drawRect(colors.star.copy(alpha = .8f * a), Offset(x, y), Size(s, s))
    }
    drawRect(
        Brush.verticalGradient(listOf(colors.sea, colors.seaDeep), h * .6f, h),
        Offset(0f, h * .6f),
        Size(w, h * .4f),
    )
    repeat(18) {
        val y = h * (.63f + r.next() * .34f)
        val x = w * (.1f + r.next() * .5f)
        val len = 8f + r.next() * 26f
        drawLine(colors.sunStreak.copy(alpha = .35f), Offset(x, y), Offset(x + len, y), 1f)
    }
    drawPath(
        poly(
            w * .45f to h,
            w * .52f to h * .74f,
            w * .62f to h * .66f,
            w * .76f to h * .62f,
            w * .9f to h * .66f,
            w to h * .64f,
            w to h,
        ),
        colors.ledge,
    )
    drawPath(
        poly(
            w * .55f to h * .74f,
            w * .64f to h * .67f,
            w * .78f to h * .64f,
            w * .72f to h * .72f,
        ),
        colors.ledgeLit,
    )
    repeat(6) { i ->
        val x = w * (.86f + i * .025f)
        val y = h * .64f
        val t = h * (.08f + r.next() * .05f)
        drawPath(poly(x - 5f to y, x to y - t, x + 5f to y), colors.spruce)
    }
    val tx = w * .7f
    val base = h * .63f
    val top = h * .26f
    val bw = w * .045f
    val tw = w * .032f
    drawPath(
        poly(tx to top - 6f, 0f to top - h * .2f, 0f to top + h * .08f),
        colors.beam.copy(alpha = .16f),
    )
    drawPath(
        poly(tx - bw to base, tx - tw to top, tx + tw to top, tx + bw to base),
        colors.tower,
    )
    drawPath(
        poly(tx + bw * .2f to base, tx + tw * .2f to top, tx + tw to top, tx + bw to base),
        colors.towerShade.copy(alpha = .35f),
    )
    drawRect(colors.gallery, Offset(tx - tw * 1.5f, top - 3f), Size(tw * 3f, 3f))
    drawRect(colors.lantern, Offset(tx - tw * .8f, top - 11f), Size(tw * 1.6f, 8f))
    drawPath(poly(tx - tw to top - 11f, tx to top - 18f, tx + tw to top - 11f), colors.roof)
    drawRect(colors.house, Offset(tx + bw, base - 9f), Size(16f, 9f))
    drawPath(
        poly(tx + bw - 1f to base - 9f, tx + bw + 8f to base - 15f, tx + bw + 17f to base - 9f),
        colors.houseRoof,
    )
}

internal fun poly(vararg points: Pair<Float, Float>): Path =
    Path().apply {
        moveTo(points[0].first, points[0].second)
        for (i in 1 until points.size) lineTo(points[i].first, points[i].second)
        close()
    }
