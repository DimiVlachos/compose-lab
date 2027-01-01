package dev.dimvlachos.lab.core.presentation.components.buttermelt

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val Rays = 120
private val Deep = floatArrayOf(-1.1f, .4f, 1.2f, 2.2f, 3.6f, 5.6f, 9f)
private val Inner = floatArrayOf(.72f, .44f, .2f, 0f)
private val Outer = floatArrayOf(30f, 18f, 10f, 4f, .5f)
private val PoolRings = Deep.size + Inner.size
private val RimRings = Outer.size + Deep.size
private val Points = Rays * PoolRings
private const val MostBubbles = 512

internal const val PoolTile = 256
internal const val BubbleSize = 32

// The melted butter: a sheet of rays grown to the edge of its blobs, the light on it, the warm
// rim round it and its bubbles.
internal class ButterPool {
    val positions = FloatArray(Points * 2)
    val tileUv = FloatArray(Points * 2)
    val hot = IntArray(Points)
    val cooled = IntArray(Points)
    val capUv = FloatArray(Points * 2)
    val gloss = IntArray(Points)
    val glints = IntArray(Points)
    val rimPositions = FloatArray(Rays * RimRings * 2)
    val rim = IntArray(Rays * RimRings)

    // How far each ray reaches before it leaves the pool.
    val radius = FloatArray(Rays)

    val bubblePositions = FloatArray(MostBubbles * 8)
    val bubbleUv = FloatArray(MostBubbles * 8)
    val bubbleColours = IntArray(MostBubbles * 4)

    var bubbles = 0
        private set

    var cooledShows = false
        private set

    private lateinit var shape: ButterShape
    private lateinit var noise: ButterNoise

    init {
        val corners = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        for (i in bubbleUv.indices) bubbleUv[i] = corners[i % 8] * BubbleSize
    }

    // The signed distance to the pool's edge.
    fun distance(x: Float, y: Float): Float {
        val blobs = shape.blobs
        var d = 1e3f
        var i = 0
        while (i < blobs.size) {
            val dx = x - blobs[i]
            val dy = y - blobs[i + 1]
            val e = sqrt(dx * dx + dy * dy) - blobs[i + 2]
            val h = (.5f + .5f * (e - d) / 17).coerceIn(0f, 1f)
            d = e + (d - e) * h - 17 * h * (1 - h)
            i += 3
        }
        val seed = shape.seed
        return d + (noise.at(x / 210 + seed + .6f, y / 210 + seed + .6f, 0) - .5f) * 9
    }

    private fun swell(d: Float): Float {
        val x = (-d / 9).coerceIn(0f, 1f)
        return 3.2f * sqrt(max(x * (2 - x), 0f))
    }

    fun set(shape: ButterShape, noise: ButterNoise) {
        this.shape = shape
        this.noise = noise
        sheet()
        grazing()
        rise()
    }

    private fun sheet() {
        val cos = shape.cosTh
        val cx = shape.cx
        val cy = shape.cy
        val alpha = shape.alpha
        val cool = shape.cool
        val thin = shape.thin
        val poolShows = shape.poolShows
        val cover = 1 - butterSmooth(.45f, 1f, thin)
        val driftX = shape.time * .008f
        val driftY = shape.seed - shape.time * .005f
        val lightScale = 1 / sqrt(150f * 150 * 2 + 120f * 120)
        val lx = -150 * lightScale
        val ly = 150 * lightScale
        cooledShows = cool > .01f
        val setGreen = butterMix(.72f, .86f, cool)
        val setBlue = butterMix(.25f, .5f, cool)
        for (i in 0 until Rays) {
            val a = i.toFloat() / Rays * (PI * 2).toFloat()
            val ca = cos(a)
            val ux = ca * abs(ca)
            val uy = sin(a)
            val length = butterLength(ux, uy)
            val dx = ux / length
            val dy = uy / length
            val fromX = 6 + 62 * (ca * (1.35f - .35f * ca * ca)) * butterMix(.75f, 1f, shape.m)
            val fromY = 1f
            var r = 150f
            for (k in 0 until 24) {
                val q = distance(fromX + dx * r, fromY + dy * r)
                if (q < .05f || r <= 0) break
                r -= q * .95f
            }
            if (r <= 0 || distance(fromX + dx * r, fromY + dy * r) > .6f) r = 0f
            radius[i] = r
            val edgeX = fromX + dx * r
            val edgeY = fromY + dy * r
            val g = .6f
            val gx = distance(edgeX + g, edgeY) - distance(edgeX - g, edgeY)
            val gy = distance(edgeX, edgeY + g) - distance(edgeX, edgeY - g)
            val steep = butterLength(gx, gy).takeIf { it > 0f } ?: 1f
            val slant = ((gx * dx + gy * dy) / steep).coerceIn(.45f, 1f)
            for (j in Outer.indices) {
                val o = j * Rays + i
                val d = Outer[j]
                rimPositions[o * 2] = cx + fromX + dx * (r + d)
                rimPositions[o * 2 + 1] = cy - (fromY + dy * (r + d)) * cos
                val light = if (j == 0) 0f else exp(-d / 9) * .10f * poolShows * (1 - thin) * alpha
                rim[o] = butterColour(.9f, .5f, .1f, light)
            }
            for (j in 0 until PoolRings) {
                val rr =
                    if (j < Deep.size) max(0f, r - min(Deep[j] / slant, r * .8f))
                    else max(0f, r - min(9 / slant, r * .8f)) * Inner[j - Deep.size]
                val x = fromX + dx * rr
                val y = fromY + dy * rr
                val d = distance(x, y)
                val h = swell(d)
                val ex = swell(distance(x + .8f, y)) - h
                val ey = swell(distance(x, y + .8f)) - h
                var nx = -ex * 1.1f
                var ny = -ey * 1.1f
                val norm = sqrt(nx * nx + ny * ny + 1)
                nx /= norm
                ny /= norm
                val k = j * Rays + i
                val opaque = (if (j == 0) 0f else 1f) * cover * alpha
                val lit = (ex * ButterLightX + ey * ButterLightY) / (butterLength(ex, ey) + 1e-4f)
                val edge = butterSmooth(-4.5f, -1f, d) * .35f * (.4f + .6f * lit.coerceIn(0f, 1f))
                val body = ((1 - exp(-h * .25f)) / .55f)
                val full = body.coerceIn(0f, 1f)
                val bright =
                    butterMix(.55f, 1.02f, full) *
                        butterMix(1f, .93f + .25f * (nx * lx + ny * ly), .9f)
                val px = cx + x
                val py = cy - y * cos
                if (j < Deep.size) {
                    val o = (j + Outer.size) * Rays + i
                    rimPositions[o * 2] = px
                    rimPositions[o * 2 + 1] = py
                    val band = if (j == 0) .07f * poolShows else if (j == 1) .12f else 1f
                    rim[o] =
                        butterColour(
                            1f,
                            setGreen,
                            setBlue,
                            band * edge * .62f * cover * alpha * (1 - thin),
                        )
                }
                positions[k * 2] = px
                positions[k * 2 + 1] = py
                tileUv[k * 2] = (x / 95 + driftX) * PoolTile
                tileUv[k * 2 + 1] = -(y / 95 + driftY) * PoolTile
                val q = bright.coerceIn(0f, 1f)
                val film = opaque * butterMix(.8f, .97f, full) * (1 - thin * .3f)
                val green = (q * butterMix(.86f, 1f, full)).coerceIn(0f, 1f)
                hot[k] = butterColour(q, green, q * .98f, film)
                cooled[k] = butterColour(q, green, q * .98f, film * cool)
                capUv[k * 2] = (nx * .5f + .5f) * CapSize
                capUv[k * 2 + 1] = (ny * .5f + .5f) * CapSize
                val shine =
                    opaque *
                        (1 - thin * .75f) *
                        butterMix(1f, .22f, cool) *
                        butterSmooth(.03f, .2f, butterLength(nx, ny)) *
                        .9f
                gloss[k] = butterColour(1f, 1f, 1f, shine)
            }
        }
    }

    // The ripples' glints where the light grazes the pool.
    private fun grazing() {
        val cover = 1 - butterSmooth(.45f, 1f, shape.thin)
        val strength =
            cover * shape.alpha * butterMix(1f, .22f, shape.cool) * (1 - shape.thin * .75f)
        for (i in 0 until Points) {
            if (i < Rays || strength <= 0f) {
                glints[i] = 0
                continue
            }
            val x = positions[i * 2] - shape.cx
            val y = (shape.cy - positions[i * 2 + 1]) / shape.cosTh
            var lx = -150 - x
            var ly = 150 - y
            var lz = 120f
            var length = butterLength(butterLength(lx, ly), lz)
            lx /= length
            ly /= length
            lz /= length
            val hy = ly - shape.sinTh
            val hz = lz + shape.cosTh
            length = butterLength(butterLength(lx, hy), hz)
            val off = butterLength(lx, hy) / length
            glints[i] = butterColour(1f, 1f, 1f, strength * butterSmooth(.36f, .12f, off))
        }
    }

    private fun rise() {
        var n = 0
        if (shape.bubbles > 0f) {
            n = bubblesOf(n, 3.6f, 1f, 0f, .12f, .6f)
            n = bubblesOf(n, 5.6f, 4f, 2.3f, .4f, .9f)
        }
        bubbles = n
        bubblePositions.fill(0f, n * 8)
        bubbleColours.fill(0, n * 4)
    }

    private fun bubblesOf(
        from: Int,
        size: Float,
        salt: Float,
        off: Float,
        low: Float,
        high: Float,
    ): Int {
        var n = from
        val live = shape.live
        for (gy in floor(-50 / size).toInt()..floor(50 / size).toInt()) {
            for (gx in floor(-120 / size).toInt()..floor(130 / size).toInt()) {
                val rx = chance(gx * 127.1 + gy * 311.7 + salt)
                val ry = chance(gx * 269.5 + gy * 183.3 + salt)
                val life = .5f + .5f * sin(shape.time * (.7f + rx * 1.1f) + ry * 6.28f)
                val r = (.13f + .27f * rx * rx) * butterSmooth(.1f, .6f, life) + .001f
                if (r < .06f) continue
                val x = (gx + .5f + (rx - .5f) * (.92f - 2 * r)) * size - off
                val y = (gy + .5f + (ry - .5f) * (.92f - 2 * r)) * size - off
                val d = distance(x, y)
                if (d > -.9f) continue
                val fromPat = if (live) shape.box(x - shape.slide, y) else 99f
                if (fromPat < 0) continue
                val near = butterSmooth(9f, 2f, fromPat)
                val rimward = butterSmooth(-8f, -3f, d) * butterSmooth(-.6f, -1.8f, d)
                val curd =
                    butterSmooth(.44f, .78f, noise.at(x / 110 + shape.seed, y / 110, 0)) * .45f
                val patch = butterSmooth(.45f, .62f, noise.at(x / 88 + .1f, y / 88 + .1f, 0))
                val here =
                    (near + rimward * .75f * patch + curd * .25f).coerceIn(0f, 1f) * shape.bubbles
                val a = butterSmooth(low, high, here)
                if (a <= .02f || n == MostBubbles) continue
                bubble(
                    n,
                    shape.cx + x,
                    shape.cy - y * shape.cosTh,
                    r * size * 1.14f,
                    a * shape.alpha,
                )
                n++
            }
        }
        return n
    }

    private fun bubble(n: Int, x: Float, y: Float, r: Float, alpha: Float) {
        val p = n * 8
        bubblePositions[p] = x - r
        bubblePositions[p + 1] = y - r
        bubblePositions[p + 2] = x + r
        bubblePositions[p + 3] = y - r
        bubblePositions[p + 4] = x + r
        bubblePositions[p + 5] = y + r
        bubblePositions[p + 6] = x - r
        bubblePositions[p + 7] = y + r
        bubbleColours.fill(butterColour(1f, 1f, 1f, alpha), n * 4, n * 4 + 4)
    }

    private fun chance(of: Double): Float {
        val v = kotlin.math.sin(of) * 437.585
        return (v - floor(v)).toFloat()
    }

    companion object {
        val Sheet = butterGrid(Rays, PoolRings)
        val Rim = butterGrid(Rays, RimRings)
        val Bubbles =
            ShortArray(MostBubbles * 6) {
                val corner = intArrayOf(0, 1, 2, 0, 2, 3)[it % 6]
                (it / 6 * 4 + corner).toShort()
            }
    }
}
