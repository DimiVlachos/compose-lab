package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SweepGradientShader
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Only the page follows the theme: the room and street look the same by day and night.
internal class PinholeRoomColors(
    val background: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    val result: Color,
) {
    internal companion object {
        val Light =
            PinholeRoomColors(
                background = Color(0xFFF4F3EA),
                card = Color(0xFFFFFFFF),
                ink = Color(0xFF1F2419),
                muted = Color(0xFF646A57),
                line = Color(0xFFDCDCCB),
                accent = Color(0xFF3E622C),
                onAccent = Color(0xFFFFFFFF),
                result = Color(0xFFFFFFFF),
            )
        val Dark =
            PinholeRoomColors(
                background = Color(0xFF121511),
                card = Color(0xFF1D211B),
                ink = Color(0xFFECECE0),
                muted = Color(0xFFA3A896),
                line = Color(0xFF30362C),
                accent = Color(0xFF96BE70),
                onAccent = Color(0xFF121C0A),
                result = Color(0xFF1D211B),
            )
    }
}

internal object PinholeSceneColors {
    val Sky = listOf("#2f74b8", "#66a5d8", "#b4d7ea", "#f0e6cf")
    val Cloud = listOf("rgba(255,255,255,.55)", "rgba(250,250,252,.3)", "rgba(235,240,248,0)")
    val Hills = listOf("#8fa3b4", "#a08a7c", "#9a6a42")
    val HillTrees = listOf("#b5672c", "#c98a35", "#7f7a3c", "#94492a", "#5f6e3e")

    val Houses =
        listOf(
            "#e9e2d2" to "#5b5f66",
            "#7f9aa6" to "#454a50",
            "#c9563f" to "#4d4540",
            "#e6cf96" to "#66584c",
            "#8ea58a" to "#4a4b48",
            "#f1ede4" to "#7a4a3c",
        )
    const val Clapboard = "rgba(40,30,25,.13)"
    const val HouseShade = "rgba(35,30,50,.17)"
    const val Chimney = "#8a4b3a"
    const val Trim = "#fbf8f0"
    const val Glass = "#4b6478"
    const val Glint = "rgba(210,232,245,.6)"
    const val PorchRoof = "#4f4038"
    const val PorchShade = "rgba(30,24,30,.34)"
    const val Door = "#a5382a"
    val Shrubs = listOf("#56713f", "#47623a", "#6d8449")
    val Lawn = listOf("#6f8a48", "#87a052")
    const val MapleShadow = "rgba(38,52,36,.36)"
    const val Sidewalk = "#d2c9b8"
    const val SidewalkSeam = "rgba(80,70,60,.25)"
    const val Curb = "#efe7d6"
    const val Gutter = "#7c776f"
    val Road = listOf("#77777b", "#5f6067")
    val RoadGrit = listOf("rgba(255,255,255,.06)", "rgba(0,0,0,.08)")
    const val Lane = "#e8c765"
    const val FarCurb = "#e4dccb"
    val Verge = listOf("#7f9a4b", "#5d7c3a", "#2f4824")
    val Grass = listOf("rgba(170,196,96,.35)", "rgba(30,54,24,.35)")
    val FallenLeaves = listOf("#e2622a", "#f09a35", "#c63f25", "#f3c04b", "#b5522a")
    const val Trunk = "#51392b"
    const val TrunkLight = "rgba(255,214,160,.2)"
    const val NearBranch = "#3c2b22"

    val Crown =
        listOf(
            intArrayOf(122, 38, 22),
            intArrayOf(196, 66, 30),
            intArrayOf(232, 112, 40),
            intArrayOf(250, 168, 62),
            intArrayOf(255, 212, 112),
        )
    val DriftingLeaves = listOf("#ef8a34", "#d2512a")
    const val CyclistShadow = "rgba(25,25,40,.3)"
    const val Tyre = "#1f2126"
    const val Spokes = "rgba(220,222,226,.55)"
    const val FarLeg = "#26364f"
    const val Bicycle = "#1d7a72"
    const val Saddle = "#2b2320"
    const val NearLeg = "#33486a"
    const val Jacket = "#f0b429"
    const val Arm = "#e2a31e"
    const val Skin = "#c98f68"
    const val Helmet = "#f5f2ea"
}

internal object PinholeRoomShades {
    const val Dark = "#0e0b0a"
    const val Ceiling = "#15110f"
    const val Floor = "#1d1510"
    const val LeftWall = "#1a1614"
    const val RightWall = "#171311"

    val SideLight = Color(206, 186, 160)

    val SkyLight = intArrayOf(150, 190, 214)
    val StreetLight = intArrayOf(206, 150, 92)

    const val FloorSeam = "rgba(6,3,2,.55)"
    val WallRib = Color(255, 236, 205)
    val FarWall = listOf("#2c2520", "#1a1512")
    val Wash = Color(255, 246, 226)
    val ChairShadow = Color(5, 3, 2)
    val TopScrim = Color(10, 18, 28)
    val FootScrim = Color(8, 14, 8)
    const val Leaves = "#2b2118"
    const val LeafEdge = "rgba(224,180,108,.4)"
    const val Pinhole = "#060403"
    val Daylight = listOf("#cfe6f5", "#fff9ea", "#ffe9bd")
    val LeakEdge = Color(255, 222, 160)
    val PlankShade = Color(8, 5, 4)

    fun baseboard(light: Float): Color =
        Color(
            (60 + light * 50).toInt(),
            (48 + light * 42).toInt(),
            (40 + light * 34).toInt(),
            (.75f * 255).toInt(),
        )

    fun skirting(light: Float): Color =
        Color((70 + light * 60).toInt(), (56 + light * 56).toInt(), (46 + light * 50).toInt())
}

internal object PinholeControlColors {
    val Finds = listOf("#8f3b26", "#dba92f", "#86923f")
    const val SugarMaple = "#e2662b"
    const val Midrib = "rgba(0,0,0,.28)"
    val OverPicture = Color(0xFFFFFFFF)
}

private object PinholeWoodColors {
    const val PlankTop = "#4a3122"
    const val PlankFoot = "#2b1b12"
    const val GrainLight = "rgba(255,214,160,.05)"
    const val PlankShine = "rgba(255,220,170,.26)"
    const val PlankShadow = "rgba(0,0,0,.3)"
    const val SlotRim = "#8f6b34"
    const val SlotEdge = "#5a4120"
    const val Slot = "#120b07"
    const val ArrowShine = "rgba(255,220,175,.3)"
    const val ArrowCut = "rgba(14,7,3,.8)"
    val Screw = listOf("#e9c583", "#6b4a1f")
    const val ScrewSlit = "rgba(30,16,5,.75)"
    val Brass =
        listOf(
            0f to Color(0xFFF7DFA8),
            .12f to Color(0xFFC39345),
            .3f to Color(0xFF7A5522),
            .45f to Color(0xFFB98A40),
            .55f to Color(0xFFE9C883),
            .68f to Color(0xFF94692B),
            .85f to Color(0xFF6D4B1D),
            1f to Color(0xFFF7DFA8),
        )
    const val RingShadow = "rgba(0,0,0,.55)"
    const val CoverShadow = "rgba(0,0,0,.6)"
    const val NoShadow = "rgba(0,0,0,0)"
    const val Knurl = "rgba(48,28,8,.5)"
    const val RingShine = "rgba(255,238,195,.6)"
    const val Bore = "#4a3214"
    const val BoreLip = "#8b6630"
    const val BoreDark = "#0c0806"
    const val TurnedLight = "rgba(255,240,200,.13)"
    const val TurnedDark = "rgba(60,36,10,.16)"
    const val CoverShine = "rgba(255,240,200,.65)"
    const val KnobShadow = "rgba(40,22,5,.5)"
    val Knob = listOf("#fff1c9", "#d9ac5f", "#80591f")
    const val ChairFar = "#3a281b"
    const val ChairNear = "#1d130d"
    const val ChairSeatEdge = "rgba(214,196,170,.4)"
}

private object PinholeLightColors {
    val Glow =
        listOf(
            0f to "rgba(255,246,224,1)",
            .25f to "rgba(236,232,220,.5)",
            .6f to "rgba(170,196,216,.13)",
            1f to "rgba(150,180,210,0)",
        )
    val Vignette =
        listOf(0f to "rgba(14,11,10,0)", .55f to "rgba(14,11,10,.34)", 1f to "rgba(14,11,10,.95)")
    const val GrainLight = "rgba(255,240,215,.035)"
    const val GrainDark = "rgba(20,12,6,.11)"
    const val Crack = "rgba(15,9,5,.3)"
}

// The prototype's Park-Miller numbers, so each leaf falls where it does there.
internal fun pinholeRandom(seed: Int): () -> Double {
    var s = seed.toLong()
    return {
        s = (s * 16807) % 2147483647
        s / 2147483647.0
    }
}

internal class PinholeMote(
    val u: Float,
    val v: Float,
    val t: Float,
    val p: Float,
    val q: Float,
    val s: Float,
    val w: Float,
)

internal class PinholeSprites(
    val plank: ImageBitmap,
    val ring: ImageBitmap,
    val cover: ImageBitmap,
    val chair: ImageBitmap,
    val glow: ImageBitmap,
    val vignette: ImageBitmap,
    val cone: ImageBitmap,
    val grain: ImageBitmap,
    val motes: List<PinholeMote>,
)

internal const val PinholePlankHeight = 130f

internal const val PinholeRingSpan = 88f
internal const val PinholeCoverSpan = 72f

internal fun buildPinholeSprites(
    width: Float,
    holeX: Float,
    cardLeft: Float,
    cardRight: Float,
    wallWidth: Float,
    wallHeight: Float,
    density: Float,
    ring: Float,
    hole: Float,
    cover: Float,
    slide: Float,
    plankAbove: Float,
): PinholeSprites =
    PinholeSprites(
        plank = plank(width, holeX, cardLeft + 18, cardRight - 18, density, slide, plankAbove),
        ring = ring(ring, hole, density),
        cover = cover(cover, density),
        chair = chair(density),
        glow = radial(PinholeLightColors.Glow, 0f, 64f),
        vignette = radial(PinholeLightColors.Vignette, 34f, 92f),
        cone = cone(),
        grain = grain(wallWidth * density, wallHeight * density),
        motes = motes(),
    )

private fun canvas(width: Float, height: Float): Canvas2D =
    Canvas2D.create(width.roundToInt(), height.roundToInt())

private fun Canvas2D.painted(): ImageBitmap = bitmap.also { it.freeze() }

private fun Canvas2D.line(x0: Float, y0: Float, x1: Float, y1: Float) {
    beginPath()
    moveTo(x0, y0)
    lineTo(x1, y1)
    stroke()
}

private fun Canvas2D.disc(x: Float, y: Float, r: Float, style: Any) {
    beginPath()
    arc(x, y, r, 0f, 7f)
    fillStyle = style
    fill()
}

private fun Canvas2D.ring(x: Float, y: Float, r: Float, style: String, width: Float) {
    beginPath()
    arc(x, y, r, 0f, 7f)
    strokeStyle = style
    lineWidth = width
    stroke()
}

private fun Canvas2D.wood(w: Float, h: Float, seed: Int) {
    val base = createLinearGradient(0f, 0f, 0f, h)
    base.addColorStop(0f, PinholeWoodColors.PlankTop)
    base.addColorStop(1f, PinholeWoodColors.PlankFoot)
    fillStyle = base
    fillRect(0f, 0f, w, h)
    val r = pinholeRandom(seed)
    repeat(54) {
        val y = r() * h
        val wave = 1 + r() * 3
        val frequency = .008 + r() * .012
        val phase = r() * 6
        strokeStyle =
            if (r() < .6) Color(12, 6, 3).copy(alpha = (.12 + r() * .2).toFloat())
            else PinholeWoodColors.GrainLight
        lineWidth = (.5 + r() * 1.2).toFloat()
        beginPath()
        var x = 0f
        while (x <= w) {
            val at = (y + sin(x * frequency + phase) * wave).toFloat()
            if (x == 0f) moveTo(x, at) else lineTo(x, at)
            x += 8
        }
        stroke()
    }
}

private fun plank(
    width: Float,
    holeX: Float,
    leftScrew: Float,
    rightScrew: Float,
    density: Float,
    slide: Float,
    plankAbove: Float,
): ImageBitmap {
    val c = canvas(width * density, PinholePlankHeight * density)
    c.scale(density, density)
    c.wood(width, PinholePlankHeight, 21)
    c.fillStyle = PinholeWoodColors.PlankShine
    c.fillRect(0f, 0f, width, 1.4f)
    c.fillStyle = PinholeWoodColors.PlankShadow
    c.fillRect(0f, 1.4f, width, 2.4f)
    val cy = plankAbove
    val x0 = holeX - 12
    val x1 = holeX + slide + 12
    fun slot(x: Float, y: Float, w: Float, h: Float, r: Float, style: String) {
        c.beginPath()
        c.roundRect(x, y, w, h, r)
        c.fillStyle = style
        c.fill()
    }
    slot(x0, cy - 9, x1 - x0, 18f, 9f, PinholeWoodColors.SlotRim)
    slot(x0, cy - 8, x1 - x0, 17f, 8.5f, PinholeWoodColors.SlotEdge)
    slot(x0 + 2, cy - 5.5f, x1 - x0 - 4, 11f, 5.5f, PinholeWoodColors.Slot)
    c.lineWidth = 1.8f
    c.lineCap = "round"
    c.lineJoin = "round"
    repeat(3) { i ->
        val x = holeX - 78 + i * 12
        listOf(PinholeWoodColors.ArrowShine to 1f, PinholeWoodColors.ArrowCut to 0f).forEach {
            (style, o) ->
            c.strokeStyle = style
            c.beginPath()
            c.moveTo(x, cy - 6 + o)
            c.lineTo(x + 5, cy + o)
            c.lineTo(x, cy + 6 + o)
            c.stroke()
        }
    }
    for (x in listOf(leftScrew, rightScrew)) {
        val head = c.createRadialGradient(x - 1.5f, cy - 2, 0f, x, cy, 5f)
        head.addColorStop(0f, PinholeWoodColors.Screw[0])
        head.addColorStop(1f, PinholeWoodColors.Screw[1])
        c.disc(x, cy, 4.5f, head)
        c.strokeStyle = PinholeWoodColors.ScrewSlit
        c.lineWidth = 1.2f
        c.stroke()
        c.line(x - 2.8f, cy - 1.6f, x + 2.8f, cy + 1.6f)
    }
    return c.painted()
}

// The browser's conic gradient, begun at -2.3 radians.
private fun Canvas2D.brassDisc(radius: Float) {
    drawUnder { canvas ->
        canvas.rotate(-2.3f * 180f / PI.toFloat())
        val paint =
            Paint().apply {
                shader =
                    SweepGradientShader(
                        Offset.Zero,
                        PinholeWoodColors.Brass.map { it.second },
                        PinholeWoodColors.Brass.map { it.first },
                    )
            }
        canvas.drawCircle(Offset.Zero, radius, paint)
    }
}

private fun brassPart(
    span: Float,
    density: Float,
    shadow: String,
    from: Float,
    to: Float,
): Canvas2D {
    val scale = maxOf(2f, density)
    val c = canvas(span * scale, span * scale)
    c.scale(scale, scale)
    c.translate(span / 2, span / 2)
    val cast = c.createRadialGradient(0f, 3f, from, 0f, 3f, to)
    cast.addColorStop(0f, shadow)
    cast.addColorStop(1f, PinholeWoodColors.NoShadow)
    c.fillStyle = cast
    c.fillRect(-span / 2, -span / 2, span, span)
    return c
}

private fun ring(radius: Float, hole: Float, density: Float): ImageBitmap {
    val c =
        brassPart(
            PinholeRingSpan,
            density,
            PinholeWoodColors.RingShadow,
            radius - 6,
            radius + 11,
        )
    c.brassDisc(radius)
    c.strokeStyle = PinholeWoodColors.Knurl
    c.lineWidth = .9f
    repeat(72) { i ->
        val a = i / 72f * 6.283f
        c.line(
            cos(a) * (radius - 3.6f),
            sin(a) * (radius - 3.6f),
            cos(a) * radius,
            sin(a) * radius,
        )
    }
    c.ring(0f, 0f, radius - 4.4f, PinholeWoodColors.RingShine, .8f)
    c.disc(0f, 0f, hole + 3.4f, PinholeWoodColors.Bore)
    c.disc(0f, .8f, hole + 2.6f, PinholeWoodColors.BoreLip)
    c.disc(0f, 0f, hole + 1.4f, PinholeWoodColors.BoreDark)
    return c.painted()
}

private fun cover(radius: Float, density: Float): ImageBitmap {
    val c =
        brassPart(
            PinholeCoverSpan,
            density,
            PinholeWoodColors.CoverShadow,
            radius - 5,
            radius + 9,
        )
    c.brassDisc(radius)
    var r = 9.0
    while (r < radius - 1) {
        c.ring(
            0f,
            0f,
            r.toFloat(),
            if (r * 10 % 3 < 1.5) PinholeWoodColors.TurnedLight else PinholeWoodColors.TurnedDark,
            .6f,
        )
        r += 1.3
    }
    c.ring(0f, 0f, radius - .6f, PinholeWoodColors.CoverShine, .9f)
    c.disc(0f, 1.8f, 9.5f, PinholeWoodColors.KnobShadow)
    val knob = c.createRadialGradient(-3f, -4f, 0f, 0f, 0f, 9f)
    knob.addColorStop(0f, PinholeWoodColors.Knob[0])
    knob.addColorStop(.35f, PinholeWoodColors.Knob[1])
    knob.addColorStop(1f, PinholeWoodColors.Knob[2])
    c.disc(0f, 0f, 8.4f, knob)
    return c.painted()
}

private fun chair(density: Float): ImageBitmap {
    val scale = maxOf(3f, density)
    val c = canvas(60 * scale, 100 * scale)
    c.scale(scale, scale)
    c.lineCap = "round"
    fun leg(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, style: String) {
        c.strokeStyle = style
        c.lineWidth = width
        c.line(x0, y0, x1, y1)
    }
    val near = PinholeWoodColors.ChairNear
    val far = PinholeWoodColors.ChairFar
    leg(12f, 6f, 14f, 58f, 3.6f, far)
    leg(42f, 3f, 43f, 54f, 3.6f, far)
    leg(13f, 12f, 42f, 9f, 4.6f, far)
    leg(13f, 26f, 42f, 23f, 3f, far)
    leg(14f, 40f, 43f, 37f, 3f, far)
    leg(14f, 58f, 10f, 97f, 3.6f, near)
    leg(43f, 54f, 47f, 90f, 3.2f, near)
    leg(24f, 62f, 22f, 99f, 3.6f, far)
    leg(53f, 58f, 56f, 94f, 3.4f, far)
    leg(12f, 80f, 22f, 83f, 2f, near)
    leg(23f, 82f, 54f, 78f, 2f, near)
    c.fillStyle = far
    c.beginPath()
    c.moveTo(10f, 57f)
    c.lineTo(43f, 53f)
    c.lineTo(57f, 59f)
    c.lineTo(23f, 64f)
    c.closePath()
    c.fill()
    c.strokeStyle = PinholeWoodColors.ChairSeatEdge
    c.lineWidth = .9f
    c.beginPath()
    c.moveTo(10f, 56.4f)
    c.lineTo(43f, 52.4f)
    c.lineTo(57f, 58.4f)
    c.stroke()
    return c.painted()
}

private fun radial(stops: List<Pair<Float, String>>, from: Float, to: Float): ImageBitmap {
    val c = canvas(128f, 128f)
    val gradient = c.createRadialGradient(64f, 64f, from, 64f, 64f, to)
    stops.forEach { (offset, color) -> gradient.addColorStop(offset, color) }
    c.fillStyle = gradient
    c.fillRect(0f, 0f, 128f, 128f)
    return c.painted()
}

private fun cone(): ImageBitmap {
    val w = 160
    val h = 200
    val pixels = IntArray(w * h)
    for (y in 0 until h) {
        val t = 1 - (y + .5f) / h
        val half = mix(.07f, 1f, (t / .5f).coerceIn(0f, 1f))
        val fall =
            (1 - t).coerceAtLeast(0f).pow(2.5f) * smooth(0f, .03f, t + .02f) +
                .05f * smooth(1f, .45f, t)
        for (x in 0 until w) {
            val u = abs((x + .5f) / w * 2 - 1) / half
            val a = fall * (1 - smooth(.35f, 1f, u))
            val alpha = (255 * a.coerceIn(0f, 1f)).roundToInt()
            val red = mix(196f, 255f, 1 - t).roundToInt()
            val green = mix(212f, 242f, 1 - t).roundToInt()
            val blue = mix(228f, 216f, 1 - t).roundToInt()
            pixels[y * w + x] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
        }
    }
    return imageBitmapOf(pixels, w, h)
}

private fun mix(from: Float, to: Float, t: Float) = from + (to - from) * t

private fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

private fun grain(width: Float, height: Float): ImageBitmap {
    val c = canvas(width, height)
    val w = c.width.toFloat()
    val h = c.height.toFloat()
    val r = pinholeRandom(91)
    repeat(2600) {
        c.fillStyle = if (r() < .5) PinholeLightColors.GrainLight else PinholeLightColors.GrainDark
        val x = (r() * w).toFloat()
        val y = (r() * h).toFloat()
        val across = (1 + r() * 2).toFloat()
        val down = (1 + r()).toFloat()
        c.fillRect(x, y, across, down)
    }
    c.strokeStyle = PinholeLightColors.Crack
    c.lineWidth = 1f
    c.beginPath()
    var x = w * .78f
    var y = 0f
    c.moveTo(x, y)
    while (y < h * .36f) {
        x += ((r() - .55) * 9).toFloat()
        y += (4 + r() * 6).toFloat()
        c.lineTo(x, y)
    }
    c.stroke()
    return c.painted()
}

private fun motes(): List<PinholeMote> {
    val r = pinholeRandom(5)
    return List(54) {
        PinholeMote(
            u = r().toFloat(),
            v = r().toFloat(),
            t = (.06 + r() * .86).toFloat(),
            p = (r() * 6.28).toFloat(),
            q = (r() * 6.28).toFloat(),
            s = (.7 + r() * 1.5).toFloat(),
            w = (.25 + r() * .5).toFloat(),
        )
    }
}
