package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.ui.PinholeSceneColors
import dev.dimvlachos.lab.core.presentation.ui.PinholeSprites
import dev.dimvlachos.lab.core.presentation.ui.buildPinholeSprites
import dev.dimvlachos.lab.core.presentation.ui.pinholeRandom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CrownWidth = 236f
private const val CrownHeight = 206f

@Stable
internal class PinholeStreet(private val painting: CoroutineDispatcher = Dispatchers.Default) {
    private var art by mutableStateOf<StreetArt?>(null)
    private var spritesKey: List<Float>? = null

    var sprites by mutableStateOf<PinholeSprites?>(null)
        private set

    suspend fun paint(width: Float, height: Float, density: Float) {
        if (isPainted(width, height, density)) return
        art = withContext(painting) { StreetArt(width, height, density) }
    }

    fun paintNow(width: Float, height: Float, density: Float) {
        if (!isPainted(width, height, density)) art = StreetArt(width, height, density)
    }

    suspend fun paintSprites(layout: PinholeLayout, density: Float) {
        val key = key(layout, density)
        if (key == spritesKey) return
        val painted = withContext(painting) { sprites(layout, density) }
        sprites = painted
        spritesKey = key
    }

    fun paintSpritesNow(layout: PinholeLayout, density: Float) {
        val key = key(layout, density)
        if (key == spritesKey) return
        sprites = sprites(layout, density)
        spritesKey = key
    }

    private fun isPainted(width: Float, height: Float, density: Float): Boolean {
        val current = art ?: return false
        return current.width == width && current.height == height && current.density == density
    }

    // All that the sprites' look depends on.
    fun key(layout: PinholeLayout, density: Float): List<Float> =
        listOf(
            layout.width,
            layout.hole.x,
            layout.card.left,
            layout.card.right,
            layout.wall.width,
            layout.wall.height,
            density,
        )

    private fun sprites(layout: PinholeLayout, density: Float): PinholeSprites =
        buildPinholeSprites(
            width = layout.width,
            holeX = layout.hole.x,
            cardLeft = layout.card.left,
            cardRight = layout.card.right,
            wallWidth = layout.wall.width,
            wallHeight = layout.wall.height,
            density = density,
            ring = PinholeSizes.Ring,
            hole = PinholeSizes.Wide,
            cover = PinholeSizes.Cover,
            slide = PinholeSizes.Slide,
            plankAbove = PinholeSizes.PlankAbove,
        )

    fun draw(g: Canvas2D, cx: Float, cy: Float, scale: Float, turn: Float, time: Float) {
        art?.draw(g, cx, cy, scale, turn, time)
    }
}

private class Cloud(val image: ImageBitmap, val width: Float, val height: Float)

private class StreetArt(val width: Float, val height: Float, val density: Float) {
    private val side = pinholeSceneSide(width, height)
    private val unit = pinholeStreetUnit(width, height)
    private val scale = min(2f, density)
    private val land = land()
    private val crown = crown()
    private val clouds = listOf(cloud(3, 150f, 54f), cloud(11, 110f, 38f), cloud(29, 190f, 62f))

    fun draw(g: Canvas2D, cx: Float, cy: Float, s: Float, turn: Float, time: Float) {
        g.save()
        g.translate(cx, cy)
        g.rotate(turn)
        g.scale(s, s)
        // A wide stage sees a strip of the square: its sky deepens from the strip's top.
        val skyTop = if (width > height) -height / 2 else -side / 2
        val sky = g.createLinearGradient(0f, skyTop, 0f, 60 * unit)
        listOf(0f, .45f, .8f, 1f).forEachIndexed { i, at ->
            sky.addColorStop(at, PinholeSceneColors.Sky[i])
        }
        g.fillStyle = sky
        g.fillRect(-side / 2, -side / 2, side, side * .62f)
        val e = side / unit / 2
        drifts.forEachIndexed { i, (x, y, pace) ->
            val cloud = clouds[i % 3]
            val span = 2 * e + 260
            val at = (x + pace * time + e + 230).mod(span) - e - 230
            g.drawImage(
                cloud.image,
                at * unit,
                y * unit - cloud.height * unit / 2,
                cloud.width * unit,
                cloud.height * unit,
            )
        }
        g.drawImage(land, -side / 2, -side / 2, side, side)
        cyclist(g, time)
        g.save()
        g.scale(unit, unit)
        g.translate(59f, 14f)
        g.transform(1f, 0f, sin(time * .9f) * .012f + sin(time * 2.1f) * .005f, 1f, 0f, 0f)
        g.drawImage(crown, -118f, -172f, CrownWidth, CrownHeight)
        g.restore()
        fallingLeaves(g, time)
        g.restore()
    }

    private fun fallingLeaves(g: Canvas2D, time: Float) {
        for (i in 0 until 7) {
            val life = 7 + i % 3
            val u = ((time + i * 2.3f) % life) / life
            val x = 20 + i * 17 + sin(u * 9 + i) * 9 - u * 14
            val y = lerp(-20f, 84f, u)
            g.save()
            g.translate(x * unit, y * unit)
            g.rotate(u * 7 + i)
            g.scale(unit * 2.2f, unit * 1.3f * (.35f + .65f * abs(cos(u * 11 + i))))
            g.globalAlpha = minOf(1f, u * 8, (1 - u) * 10)
            g.fillStyle = PinholeSceneColors.DriftingLeaves[if (i % 2 != 0) 0 else 1]
            g.beginPath()
            g.arc(0f, 0f, 1f, 0f, 7f)
            g.fill()
            g.restore()
        }
    }

    private fun cyclist(g: Canvas2D, time: Float) {
        g.save()
        g.scale(unit, unit)
        g.translate(pinholeCyclistX(time, width, height), 122f)
        g.lineCap = "round"
        g.lineJoin = "round"
        g.fillStyle = PinholeSceneColors.CyclistShadow
        g.beginPath()
        g.ellipse(0f, 1.5f, 27f, 2.6f, 0f, 0f, 7f)
        g.fill()
        val wheel = 40 * time / 10
        fun line(style: String, width: Float, vararg p: Float) {
            g.strokeStyle = style
            g.lineWidth = width
            g.beginPath()
            g.moveTo(p[0], p[1])
            for (i in 2 until p.size step 2) g.lineTo(p[i], p[i + 1])
            g.stroke()
        }
        for (x in listOf(-16f, 16f)) {
            g.strokeStyle = PinholeSceneColors.Tyre
            g.lineWidth = 1.7f
            g.beginPath()
            g.arc(x, -10f, 10f, 0f, 7f)
            g.stroke()
            for (i in 0 until 3) {
                val a = wheel + i * 1.047f
                line(
                    PinholeSceneColors.Spokes,
                    .5f,
                    x - cos(a) * 9,
                    -10 - sin(a) * 9,
                    x + cos(a) * 9,
                    -10 + sin(a) * 9,
                )
            }
        }
        val pedal = wheel * .5f
        val px = cos(pedal) * 4.6f
        val py = sin(pedal) * 4.6f
        val hipX = -7f
        val hipY = -29f
        fun leg(footX: Float, footY: Float, style: String) {
            val d = hypot(footX - hipX, footY - hipY)
            val bend = sqrt(max(0f, 14.6f * 14.6f - d * d / 4))
            val nx = -(footY - hipY) / d
            val ny = (footX - hipX) / d
            val sign = if (nx < 0) -1 else 1
            line(
                style,
                3.4f,
                hipX,
                hipY,
                (hipX + footX) / 2 + nx * bend * sign,
                (hipY + footY) / 2 + ny * bend * sign,
                footX,
                footY,
            )
        }
        leg(-1 - px, -10 - py, PinholeSceneColors.FarLeg)
        val bicycle = PinholeSceneColors.Bicycle
        line(bicycle, 2f, -16f, -10f, -6f, -23f, 11f, -24f, -1f, -10f, -16f, -10f)
        line(bicycle, 2f, -6f, -23f, -1f, -10f)
        line(bicycle, 2f, 16f, -10f, 11f, -27f, 14f, -29f)
        line(PinholeSceneColors.Saddle, 2.6f, -10f, -26f, -4f, -26f)
        leg(-1 + px, -10 + py, PinholeSceneColors.NearLeg)
        line(PinholeSceneColors.Jacket, 7f, hipX, hipY - 2, 2f, -44f)
        line(PinholeSceneColors.Arm, 2.8f, 2f, -43f, 7f, -34f, 14f, -30f)
        g.fillStyle = PinholeSceneColors.Skin
        g.beginPath()
        g.arc(6f, -51f, 4.3f, 0f, 7f)
        g.fill()
        g.fillStyle = PinholeSceneColors.Helmet
        g.beginPath()
        g.arc(5.6f, -52f, 5f, PI.toFloat() * .98f, PI.toFloat() * 2.02f)
        g.fill()
        g.restore()
    }

    // The sky is left clear: it is a gradient drawn behind, with the clouds between.
    private fun land(): ImageBitmap {
        val g = Canvas2D.create((side * scale).roundToInt(), (side * scale).roundToInt())
        g.scale(scale, scale)
        g.translate(side / 2, side / 2)
        g.scale(unit, unit)
        val e = side / unit / 2 + 4
        val r = pinholeRandom(77)
        hills(g, e, r)
        houses(g, e, r)
        ground(g, e, r)
        leaves(g, e, r)
        maple(g, e, r)
        return g.bitmap.also { it.freeze() }
    }

    private fun hills(g: Canvas2D, e: Float, r: () -> Double) {
        val ridges =
            listOf(Triple(-2f, 26f, .011f), Triple(14f, 18f, .017f), Triple(30f, 12f, .027f))
        ridges.forEachIndexed { i, (y, rise, f) ->
            g.fillStyle = PinholeSceneColors.Hills[i]
            g.beginPath()
            g.moveTo(-e, 80f)
            var x = -e
            while (x <= e) {
                g.lineTo(
                    x,
                    y - rise * sin(x * f + i * 1.9f) - rise * .4f * sin(x * f * 2.7f + i),
                )
                x += 6
            }
            g.lineTo(e, 80f)
            g.fill()
        }
        repeat(520) {
            val x = ((r() * 2 - 1) * e).toFloat()
            val y = (26 + r() * 34).toFloat()
            g.fillStyle = PinholeSceneColors.HillTrees[(r() * 5).toInt()]
            g.beginPath()
            val rx = (5 + r() * 5).toFloat()
            val ry = (4 + r() * 5).toFloat()
            g.ellipse(x, y, rx, ry, 0f, 0f, 7f)
            g.fill()
        }
    }

    private fun houses(g: Canvas2D, e: Float, r: () -> Double) {
        var x = -e - 20
        var i = -5
        while (x < e) {
            val w = (82 + r() * 22).toFloat()
            val h = (50 + r() * 16).toFloat()
            house(g, r, x, w, h, i + 5)
            x = (x + w + 30 + r() * 26).toFloat()
            i++
        }
    }

    private fun house(
        g: Canvas2D,
        r: () -> Double,
        x: Float,
        w: Float,
        h: Float,
        i: Int,
    ) {
        val y = 66f
        val (wall, roof) = PinholeSceneColors.Houses[i.mod(6)]
        fun rect(style: String, left: Float, top: Float, across: Float, down: Float) {
            g.fillStyle = style
            g.fillRect(left, top, across, down)
        }
        rect(wall, x, y - h, w, h)
        g.beginPath()
        g.moveTo(x - 1, y - h)
        g.lineTo(x + w / 2, y - h - w * .42f)
        g.lineTo(x + w + 1, y - h)
        g.fill()
        g.strokeStyle = PinholeSceneColors.Clapboard
        g.lineWidth = .6f
        g.beginPath()
        var board = y - h - w * .36f
        while (board < y) {
            val half =
                if (board < y - h) (board - (y - h - w * .42f)) / (w * .42f) * w / 2 else w / 2
            g.moveTo(x + w / 2 - half, board)
            g.lineTo(x + w / 2 + half, board)
            board += 3.2f
        }
        g.stroke()
        rect(PinholeSceneColors.HouseShade, x + w * .72f, y - h, w * .28f, h)
        g.strokeStyle = roof
        g.lineWidth = 4.5f
        g.lineJoin = "miter"
        g.beginPath()
        g.moveTo(x - 6, y - h + 3)
        g.lineTo(x + w / 2, y - h - w * .45f)
        g.lineTo(x + w + 6, y - h + 3)
        g.stroke()
        rect(PinholeSceneColors.Chimney, x + w * .7f, y - h - w * .42f, 7f, 18f)
        fun window(wx: Float, wy: Float) {
            rect(PinholeSceneColors.Trim, wx - 6.5f, wy - 8, 13f, 17f)
            rect(PinholeSceneColors.Glass, wx - 5, wy - 6.5f, 10f, 14f)
            g.fillStyle = PinholeSceneColors.Glint
            g.beginPath()
            g.moveTo(wx - 5, wy - 6.5f)
            g.lineTo(wx + 4, wy - 6.5f)
            g.lineTo(wx - 5, wy + 4)
            g.fill()
            rect(PinholeSceneColors.Trim, wx - 5, wy - .2f, 10f, 1.1f)
            g.fillRect(wx - .5f, wy - 6.5f, 1f, 14f)
        }
        window(x + w / 2, y - h - w * .1f)
        window(x + w * .22f, y - h * .7f)
        window(x + w * .78f, y - h * .7f)
        rect(PinholeSceneColors.PorchRoof, x - 3, y - h * .44f, w + 6, 3.4f)
        rect(PinholeSceneColors.PorchShade, x, y - h * .44f + 3.4f, w, h * .44f - 3.4f)
        rect(PinholeSceneColors.Door, x + w * .42f, y - 21, 11f, 21f)
        window(x + w * .2f, y - 13)
        window(x + w * .8f, y - 13)
        g.fillStyle = PinholeSceneColors.Trim
        for (q in 0 until 4) {
            g.fillRect(x + q * (w - 2.4f) / 3, y - h * .44f + 3, 2.4f, h * .44f - 3)
        }
        g.fillRect(x, y - 8.5f, w * .38f, 1.6f)
        g.fillRect(x + w * .62f, y - 8.5f, w * .38f, 1.6f)
        for (q in 0 until 14) {
            g.fillStyle = PinholeSceneColors.Shrubs[(r() * 3).toInt()]
            g.beginPath()
            val sx = (x + r() * w * .38 + (q % 2) * w * .62).toFloat()
            val sy = (y + 1 - r() * 4).toFloat()
            g.ellipse(sx, sy, 5f, 4f, 0f, 0f, 7f)
            g.fill()
        }
    }

    private fun ground(g: Canvas2D, e: Float, r: () -> Double) {
        fun rect(style: Any, y: Float, height: Float) {
            g.fillStyle = style
            g.fillRect(-e, y, 2 * e, height)
        }
        fun across(step: Float, mark: (Float) -> Unit) {
            var x = -e
            while (x < e) {
                mark(x)
                x += step
            }
        }
        val lawn = g.createLinearGradient(0f, 62f, 0f, 90f)
        lawn.addColorStop(0f, PinholeSceneColors.Lawn[0])
        lawn.addColorStop(1f, PinholeSceneColors.Lawn[1])
        rect(lawn, 64f, 26f)
        g.fillStyle = PinholeSceneColors.MapleShadow
        g.beginPath()
        g.ellipse(30f, 83f, 92f, 6f, 0f, 0f, 7f)
        g.fill()
        rect(PinholeSceneColors.Sidewalk, 89f, 9f)
        g.fillStyle = PinholeSceneColors.SidewalkSeam
        across(22f) { g.fillRect(it, 89f, .9f, 9f) }
        rect(PinholeSceneColors.Curb, 98f, 2.4f)
        rect(PinholeSceneColors.Gutter, 100.4f, 2f)
        val road = g.createLinearGradient(0f, 102f, 0f, 160f)
        road.addColorStop(0f, PinholeSceneColors.Road[0])
        road.addColorStop(1f, PinholeSceneColors.Road[1])
        rect(road, 102f, 58f)
        repeat(900) {
            g.fillStyle = PinholeSceneColors.RoadGrit[if (r() < .5) 0 else 1]
            val x = ((r() * 2 - 1) * e).toFloat()
            val y = (102 + r() * 58).toFloat()
            g.fillRect(x, y, (2 + r() * 4).toFloat(), 1f)
        }
        g.fillStyle = PinholeSceneColors.Lane
        across(46f) { g.fillRect(it, 134f, 24f, 2.2f) }
        rect(PinholeSceneColors.FarCurb, 160f, 5f)
        val verge = g.createLinearGradient(0f, 165f, 0f, e)
        listOf(0f, .35f, 1f).forEachIndexed { i, at ->
            verge.addColorStop(at, PinholeSceneColors.Verge[i])
        }
        rect(verge, 165f, e)
        repeat(1500) {
            val y = (166 + r().pow(1.3) * (e - 166)).toFloat()
            val s = 2 + (y - 160) * .035f
            g.strokeStyle = PinholeSceneColors.Grass[if (r() < .5) 0 else 1]
            g.lineWidth = .8f
            val x = ((r() * 2 - 1) * e).toFloat()
            g.beginPath()
            g.moveTo(x, y)
            g.lineTo((x + (r() - .5) * s).toFloat(), y - s * 1.6f)
            g.stroke()
        }
    }

    private fun leaf(g: Canvas2D, r: () -> Double, x: Float, y: Float, s: Float) {
        g.save()
        g.translate(x, y)
        g.rotate((r() * 6.3).toFloat())
        g.scale(s, (s * (.45 + r() * .4)).toFloat())
        g.fillStyle = PinholeSceneColors.FallenLeaves[(r() * 5).toInt()]
        g.beginPath()
        for (q in 0 until 10) {
            val a = q / 10f * 6.283f
            val d = if (q % 2 != 0) .45f else 1f
            if (q == 0) g.moveTo(cos(a) * d, sin(a) * d) else g.lineTo(cos(a) * d, sin(a) * d)
        }
        g.fill()
        g.restore()
    }

    private fun leaves(g: Canvas2D, e: Float, r: () -> Double) {
        repeat(260) {
            val x = (30 + (r() + r() - 1) * 170).toFloat()
            val y = (70 + r() * 19).toFloat()
            leaf(g, r, x, y, 1.5f)
        }
        repeat(90) {
            val x = ((r() * 2 - 1) * e).toFloat()
            val drop = r() * 6
            val y = (102 + drop + if (r() < .3) 48 else 0).toFloat()
            leaf(g, r, x, y, 1.8f)
        }
        repeat(230) {
            val y = (168 + r() * (e - 168)).toFloat()
            val x = ((r() * 2 - 1) * e).toFloat()
            leaf(g, r, x, y, 2 + (y - 160) * .022f)
        }
    }

    private fun maple(g: Canvas2D, e: Float, r: () -> Double) {
        g.strokeStyle = PinholeSceneColors.Trunk
        g.lineCap = "round"
        fun limb(x0: Float, y0: Float, x1: Float, y1: Float, width: Float) {
            g.lineWidth = width
            g.beginPath()
            g.moveTo(x0, y0)
            g.quadraticCurveTo((x0 + x1) / 2 + 2, y0 + (y1 - y0) * .6f, x1, y1)
            g.stroke()
        }
        g.fillStyle = PinholeSceneColors.Trunk
        g.beginPath()
        g.moveTo(47f, 85f)
        g.quadraticCurveTo(53f, 74f, 53f, 30f)
        g.lineTo(55f, -10f)
        g.lineTo(65f, -10f)
        g.lineTo(66f, 30f)
        g.quadraticCurveTo(66f, 74f, 73f, 85f)
        g.fill()
        limb(59f, 20f, 18f, -36f, 6f)
        limb(60f, 12f, 100f, -44f, 6f)
        limb(60f, 0f, 58f, -80f, 6f)
        g.fillStyle = PinholeSceneColors.TrunkLight
        g.fillRect(54f, -4f, 3.4f, 78f)
        val top = -height / unit / 2
        // The branch reaches in from the stage's side, wherever a wide stage puts it.
        g.save()
        g.translate(min(0f, 180 - width / unit / 2), 0f)
        g.strokeStyle = PinholeSceneColors.NearBranch
        limb(-196f, top + 26, -70f, top + 74, 5f)
        limb(-140f, top + 44, -104f, top + 104, 3f)
        repeat(210) {
            val t = r().toFloat()
            val x = (lerp(-190f, -62f, t) + (r() - .5) * 34).toFloat()
            val y = (top + lerp(28f, 76f, t) + (r() - .4) * 50).toFloat()
            leaf(g, r, x, y, (4.5 + r() * 3.5).toFloat())
        }
        g.restore()
    }

    private fun crown(): ImageBitmap {
        val k = unit * scale
        val g = Canvas2D.create((CrownWidth * k).roundToInt(), (CrownHeight * k).roundToInt())
        g.scale(k, k)
        val r = pinholeRandom(1234)
        val palette = PinholeSceneColors.Crown
        for (pass in 0 until 3) {
            repeat(950) {
                val (lx, ly, radius) = lobes[(r() * lobes.size).toInt()]
                val a = r() * 6.283
                val d = sqrt(r()) * radius * if (pass != 0) .97 else 1.03
                val x = lx + cos(a) * d
                val y = ly + sin(a) * d * .86
                val lit =
                    (.5 - (x - lx) / radius * .32 - (y - ly) / radius * .5 +
                            (150 - y) / 420 +
                            (r() - .5) * .3 - (2 - pass) * .12)
                        .coerceIn(0.0, 1.0)
                val q = lit * 3.99
                val j = q.toInt()
                val f = q - j
                val from = palette[j]
                val to = palette[j + 1]
                fun channel(i: Int) = (from[i] + (to[i] - from[i]) * f).toInt()
                g.fillStyle = Color(channel(0), channel(1), channel(2))
                val s =
                    when (pass) {
                        0 -> 7f
                        1 -> 4.4f
                        else -> 2.7f
                    }
                g.beginPath()
                g.ellipse(x.toFloat(), y.toFloat(), s, s * .66f, (r() * 3.1).toFloat(), 0f, 7f)
                g.fill()
            }
        }
        return g.bitmap.also { it.freeze() }
    }

    private fun cloud(seed: Int, w: Float, h: Float): Cloud {
        val k = unit * scale
        val g = Canvas2D.create(((w + 40) * k).roundToInt(), ((h + 40) * k).roundToInt())
        g.scale(k, k)
        val r = pinholeRandom(seed)
        repeat(46) {
            val t = r()
            val x = (34 + t * (w - 28)).toFloat()
            val up = sin(t * PI)
            val y = (20 + h - 10 - r() * up * (h - 18)).toFloat()
            val s = (9 + up * 15 * r() + 5).toFloat()
            val puff = g.createRadialGradient(x, y - s * .2f, 0f, x, y, s)
            listOf(0f, .6f, 1f).forEachIndexed { i, at ->
                puff.addColorStop(at, PinholeSceneColors.Cloud[i])
            }
            g.fillStyle = puff
            g.fillRect(x - s, y - s, 2 * s, 2 * s)
        }
        return Cloud(g.bitmap.also { it.freeze() }, w + 40, h + 40)
    }

    private companion object {
        val drifts =
            listOf(
                Triple(-90f, -118f, 5f),
                Triple(96f, -176f, 3.6f),
                Triple(-200f, -226f, 4.4f),
                Triple(170f, -62f, 2.6f),
            )

        val lobes =
            listOf(
                Triple(118, 66, 56),
                Triple(70, 96, 48),
                Triple(166, 94, 50),
                Triple(118, 112, 62),
                Triple(46, 130, 32),
                Triple(192, 128, 32),
                Triple(92, 146, 36),
                Triple(148, 146, 36),
            )
    }
}
