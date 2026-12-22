package dev.dimvlachos.lab.core.presentation.components.stereocard

import androidx.compose.ui.graphics.Color
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.Gradient2D
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Photo units, with spare width all round so no view shows a hole.
internal const val PhotoW = 100f
internal const val PhotoH = 116f
internal const val MarginX = 26f
internal const val MarginY = 10f

// A layer's disparity is `a + b·y` photo units, and `near` is that at its front.
internal class StereoLayer(
    val name: String,
    val a: Float,
    val b: Float,
    val near: Float,
    val paint: Canvas2D.() -> Unit,
)

private fun flat(name: String, d: Float, paint: Canvas2D.() -> Unit) =
    StereoLayer(name, d, 0f, d, paint)

private fun ground(
    name: String,
    d0: Float,
    y0: Float,
    d1: Float,
    y1: Float,
    paint: Canvas2D.() -> Unit,
): StereoLayer {
    val (a, b) = groundPlane(d0, y0, d1, y1)
    return StereoLayer(name, a, b, d1, paint)
}

// Park-Miller, as the prototype draws its scenes with: the order of the calls is part of the
// drawing.
internal fun parkMiller(seed: Int): () -> Float {
    var s = seed.toLong()
    return {
        s = s * 16807 % 2147483647
        (s / 2147483647.0).toFloat()
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun Canvas2D.lin(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    vararg stops: Pair<Float, String>,
): Gradient2D =
    createLinearGradient(x0, y0, x1, y1).also { g ->
        for ((offset, color) in stops) g.addColorStop(offset, color)
    }

private fun Canvas2D.rad(x: Float, y: Float, r: Float, vararg stops: Pair<Float, String>) =
    createRadialGradient(x, y, 0f, x, y, r).also { g ->
        for ((offset, color) in stops) g.addColorStop(offset, color)
    }

private fun Canvas2D.poly(fill: Any, vararg points: Number) {
    beginPath()
    for (i in points.indices step 2) {
        val x = points[i].toFloat()
        val y = points[i + 1].toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    closePath()
    fillStyle = fill
    fill()
}

private fun Canvas2D.ell(
    x: Float,
    y: Float,
    rx: Float,
    ry: Float,
    fill: Any,
    rotation: Float = 0f,
) {
    beginPath()
    ellipse(x, y, rx, ry, rotation, 0f, 7f)
    fillStyle = fill
    fill()
}

private fun Canvas2D.box(color: String, x: Float, y: Float, w: Float, h: Float) {
    fillStyle = color
    fillRect(x, y, w, h)
}

private fun Canvas2D.line(x0: Float, y0: Float, x1: Float, y1: Float) {
    beginPath()
    moveTo(x0, y0)
    lineTo(x1, y1)
    stroke()
}

private fun Canvas2D.sky(vararg stops: Pair<Float, String>) {
    fillStyle = lin(0f, -MarginY, 0f, 70f, *stops)
    fillRect(-MarginX, -MarginY, PhotoW + 2 * MarginX, PhotoH + 2 * MarginY)
}

private fun Canvas2D.ridge(
    seed: Int,
    base: Float,
    amp: Float,
    step: Double,
    fill: Any,
    bottom: Float = 80f,
) {
    val r = parkMiller(seed)
    beginPath()
    moveTo(-MarginX, bottom)
    var x = -26.0
    while (x <= 126.0) {
        val wave = sin(x * .055 + seed) * cos(x * .021 + seed * 2)
        val y = base - amp * (.5 + .5 * wave).toFloat() - r() * amp * .28f
        lineTo(x.toFloat(), y)
        x += step
    }
    lineTo(PhotoW + MarginX, bottom)
    closePath()
    fillStyle = fill
    fill()
}

private fun Canvas2D.clouds(seed: Int, y: Float, n: Int, color: Any) {
    val r = parkMiller(seed)
    fillStyle = color
    repeat(n) {
        val x = -MarginX + r() * 152
        val at = y + r() * 22
        val w = 12 + r() * 26
        beginPath()
        ellipse(x, at, w, .7f + r() * 1.1f, 0f, 0f, 7f)
        fill()
    }
}

private fun Canvas2D.pine(
    x: Float,
    y: Float,
    h: Float,
    dark: String,
    lit: String,
    r: () -> Float,
) {
    strokeStyle = dark
    lineWidth = h * .035f
    line(x, y, x, y - h)
    val n = max(7, (h * .75f).roundToInt())
    for (i in 0 until n) {
        val t = i.toFloat() / n
        val at = y - h * (.08f + .92f * t)
        val w = h * .24f * (1 - t) * (.75f + r() * .45f) + .3f
        for (side in intArrayOf(-1, 1)) {
            beginPath()
            moveTo(x, at - h * .05f)
            quadraticCurveTo(x + side * w * .6f, at - h * .01f, x + side * w, at + h * .035f)
            quadraticCurveTo(x + side * w * .4f, at + h * .03f, x, at + h * .02f)
            fillStyle = if (side > 0 && r() < .55f) lit else dark
            fill()
        }
    }
}

private fun Canvas2D.bough(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    r: () -> Float,
    dark: String,
    lit: String,
    len: Float,
) {
    lineCap = "round"
    strokeStyle = "#2b2018"
    lineWidth = 1.1f
    val mx = (x0 + x1) / 2
    val my = (y0 + y1) / 2 - 3
    beginPath()
    moveTo(x0, y0)
    quadraticCurveTo(mx, my, x1, y1)
    stroke()
    repeat(150) {
        val t = .12f + .88f * r()
        val x = (1 - t) * (1 - t) * x0 + 2 * t * (1 - t) * mx + t * t * x1
        val y = (1 - t) * (1 - t) * y0 + 2 * t * (1 - t) * my + t * t * y1
        val a = atan2(y1 - y0, x1 - x0) + (r() - .5f) * 2.5f
        val l = len * (.5f + r() * .6f) * (1.1f - t * .45f)
        strokeStyle = if (r() < .3f) lit else dark
        lineWidth = .42f
        line(x, y, x + cos(a) * l, y + sin(a) * l + 1)
    }
}

private fun Canvas2D.sitter(
    x: Float,
    y: Float,
    h: Float,
    shirt: String,
    shirtLit: String,
    hair: String,
    hat: Boolean = false,
) {
    val w = h * .3f
    beginPath()
    moveTo(x - w * 1.02f, y)
    bezierCurveTo(
        x - w * 1.15f,
        y - h * .35f,
        x - w * .95f,
        y - h * .62f,
        x - w * .3f,
        y - h * .66f,
    )
    lineTo(x + w * .3f, y - h * .66f)
    bezierCurveTo(
        x + w * .95f,
        y - h * .62f,
        x + w * 1.15f,
        y - h * .35f,
        x + w * 1.02f,
        y,
    )
    closePath()
    fillStyle = lin(x - w, 0f, x + w, 0f, 0f to shirt, .6f to shirt, 1f to shirtLit)
    fill()
    strokeStyle = "rgba(20,14,20,.25)"
    lineWidth = .3f
    beginPath()
    moveTo(x, y - h * .6f)
    quadraticCurveTo(x - .5f, y - h * .3f, x, y - 1)
    stroke()
    box("#b98363", x - h * .05f, y - h * .74f, h * .1f, h * .1f)
    ell(
        x,
        y - h * .84f,
        h * .125f,
        h * .15f,
        lin(x - 2, 0f, x + 2, 0f, 0f to hair, .65f to hair, 1f to "#e9a869"),
    )
    if (hat) {
        ell(x, y - h * .86f, h * .27f, h * .05f, "#d9b57c")
        beginPath()
        ellipse(x, y - h * .87f, h * .14f, h * .13f, 0f, PI.toFloat(), 0f)
        fillStyle = "#e8c890"
        fill()
    }
    strokeStyle = "rgba(255,222,160,.9)"
    lineWidth = .45f
    beginPath()
    moveTo(x + w * .42f, y - h * .65f)
    bezierCurveTo(
        x + w * .95f,
        y - h * .6f,
        x + w * 1.13f,
        y - h * .35f,
        x + w,
        y - .4f,
    )
    stroke()
}

private fun Canvas2D.planks(
    l0: Float,
    r0: Float,
    y0: Float,
    l1: Float,
    r1: Float,
    y1: Float,
    n: Int,
    colorA: String,
    colorB: String,
    r: () -> Float,
) {
    fun p(t: Float) = t.pow(1.75f)
    for (i in 0 until n) {
        val t0 = p(i.toFloat() / n)
        val t1 = p((i + 1f) / n)
        val ya = lerp(y0, y1, t0)
        val yb = lerp(y0, y1, t1)
        fun x(y: Float, a: Float, b: Float) = lerp(a, b, (y - y0) / (y1 - y0))
        poly(
            if (r() < .5f) colorA else colorB,
            x(ya, l0, l1),
            ya,
            x(ya, r0, r1),
            ya,
            x(yb, r0, r1),
            yb,
            x(yb, l0, l1),
            yb,
        )
        strokeStyle = "rgba(30,18,14,.6)"
        lineWidth = .15f + t1 * .5f
        line(x(yb, l0, l1), yb, x(yb, r0, r1), yb)
        strokeStyle = "rgba(255,214,160,.3)"
        lineWidth = .1f + t1 * .3f
        line(x(ya, l0, l1), ya + .3f, x(ya, r0, r1), ya + .3f)
        repeat(5) {
            val xx = lerp(x(yb, l0, l1), x(yb, r0, r1), r())
            strokeStyle = "rgba(40,24,18,.14)"
            lineWidth = .2f
            line(xx, lerp(ya, yb, .5f), xx + 5 * t1 + 1, lerp(ya, yb, .5f))
        }
    }
}

internal object StereoScenes {
    fun layers(scene: StereoScene): List<StereoLayer> =
        when (scene) {
            StereoScene.Dock -> dock
            StereoScene.Barn -> barn
            StereoScene.Lighthouse -> lighthouse
            StereoScene.Saguaros -> saguaros
        }

    private val dock =
        listOf(
            flat("sky", 0f) {
                sky(0f to "#4f7fa6", .45f to "#a9bfc0", .78f to "#f3cf9a", 1f to "#fbe3b4")
                fillStyle =
                    rad(
                        66f,
                        47f,
                        46f,
                        0f to "rgba(255,246,214,.95)",
                        .12f to "rgba(255,232,176,.8)",
                        1f to "rgba(255,205,140,0)",
                    )
                fillRect(-MarginX, -MarginY, 152f, 90f)
                clouds(11, 8f, 9, "rgba(255,232,205,.5)")
                ell(66f, 47f, 3.4f, 3.4f, "#fffbe9")
            },
            flat("mountains", 1.2f) {
                ridge(3, 50f, 20f, 2.5, lin(0f, 28f, 0f, 62f, 0f to "#7487a1", 1f to "#d3b9a4"))
            },
            flat("foothills", 2.4f) {
                ridge(8, 55f, 11f, 1.6, lin(0f, 42f, 0f, 62f, 0f to "#56716f", 1f to "#a59f84"))
            },
            ground("water", 3.4f, 60f, 11f, 116f) {
                fillStyle =
                    lin(
                        0f,
                        60f,
                        0f,
                        118f,
                        0f to "#f2cd97",
                        .25f to "#b9b4a0",
                        .6f to "#5f8491",
                        1f to "#2c4f63",
                    )
                fillRect(-MarginX, 60f, 152f, 70f)
                val r = parkMiller(5)
                fillStyle = "rgba(32,58,52,.5)"
                var x = -26.0
                while (x < 126.0) {
                    fillRect(x.toFloat(), 60f, 1.7f, 5 + r() * 9)
                    x += 1.6
                }
                repeat(260) {
                    val t = r() * r()
                    val y = 61 + t * 56
                    val at = -MarginX + r() * 152
                    val near = abs(at - 66) < 7 + t * 9
                    val glint: Any =
                        if (near) Color(255, 238, 190).copy(alpha = .35f + r() * .5f)
                        else if (r() < .5f) "rgba(255,226,180,.16)" else "rgba(20,44,58,.16)"
                    fillStyle = glint
                    beginPath()
                    ellipse(at, y, 1.2f + t * 6, .18f + t * .55f, 0f, 0f, 7f)
                    fill()
                }
            },
            flat("pines", 3.6f) {
                val r = parkMiller(21)
                box("#28443a", -MarginX, 58.5f, 152f, 2.4f)
                var x = -26.0
                while (x < 126.0) {
                    val at = x.toFloat()
                    val left = at + r() * 1.6f
                    var height = 6 + r() * 8
                    if (at < 26) height += 9 * (1 - (at + MarginX) / 60)
                    if (at > 88) height += 5
                    pine(left, 60f, height, "#28443a", "#6d7f4d", r)
                    x += 2.1
                }
                box("#7a3b2c", 82f, 55.6f, 5f, 4f)
                poly("#4a2b24", 81, 55.8f, 84.5f, 53, 88, 55.8f)
                box("#ffd98c", 83f, 57f, 1.2f, 1.3f)
            },
            ground("dock", 6.4f, 80f, 11.4f, 118f) {
                val r = parkMiller(31)
                poly("rgba(18,30,40,.45)", 36, 80, 61, 80, 88, 128, 4, 128)
                val posts =
                    listOf(
                        floatArrayOf(37.5f, 77f, 11f, 1.7f),
                        floatArrayOf(60f, 77f, 11f, 1.7f),
                        floatArrayOf(31f, 86f, 16f, 2.4f),
                        floatArrayOf(67f, 86f, 16f, 2.4f),
                    )
                for ((x, y, h, w) in posts) {
                    fillStyle =
                        lin(
                            x - w,
                            0f,
                            x + w,
                            0f,
                            0f to "#3d2c25",
                            .7f to "#6b4d3b",
                            1f to "#e0ab72",
                        )
                    fillRect(x - w, y, 2 * w, h)
                    ell(x, y, w, w * .4f, "#b48a62")
                }
                planks(38f, 59.5f, 80f, 9f, 84f, 127f, 17, "#8f6a50", "#7d5b46", r)
                poly("rgba(30,18,24,.3)", 43, 80, 50, 80, 36, 96, 24, 96)
            },
            flat("family", 6.6f) {
                sitter(43.5f, 81.6f, 17f, "#35566f", "#8fb0bd", "#2d211c", hat = true)
                sitter(50.2f, 81.8f, 11.5f, "#c9503d", "#f6a06e", "#6d4327")
                sitter(56f, 81.4f, 16f, "#d9c9a7", "#fff0ca", "#54301f")
                ell(53.6f, 74.6f, .95f, 1.5f, "#54301f")
            },
            flat("chair", 9.4f) {
                val c1 = "#b23a2c"
                val c2 = "#7f2720"
                val lit = "#ec8a62"
                for (i in 0 until 5) {
                    val a = -.16f + i * .07f
                    val x = 2.5f + i * 4.6f
                    save()
                    translate(x + 1.8f, 104f)
                    rotate(a)
                    val h = 25 - abs(i - 2) * 1.8f
                    beginPath()
                    roundRect(-1.9f, -h, 3.8f, h, 1.9f)
                    fillStyle = lin(-2f, 0f, 2f, 0f, 0f to c2, .65f to c1, 1f to lit)
                    fill()
                    restore()
                }
                poly(c1, -3, 100, 27, 100, 31, 107, -5, 107)
                poly(c2, -5, 107, 31, 107, 31, 109.6f, -5, 109.6f)
                poly(lit, 26, 91, 36, 93.6f, 36, 96, 25, 93.6f)
                poly(c2, -4, 91, 2, 91, 0, 95, -6, 95)
                box(c2, 31.6f, 95.6f, 2.8f, 30f)
                box(lit, 33.8f, 95.6f, .7f, 30f)
                box(lit, -3f, 95f, 2.6f, 30f)
                box(c2, 2f, 109f, 3f, 18f)
                box(c2, 24f, 109f, 3f, 18f)
            },
            flat("branch", 12.5f) {
                val r = parkMiller(44)
                bough(128f, 2f, 74f, 15f, r, "#1c3029", "#5f7440", 9f)
                bough(128f, 14f, 88f, 30f, r, "#1a2c26", "#6d7f45", 8f)
                bough(112f, -10f, 58f, 1f, r, "#1c3029", "#5f7440", 8f)
            },
        )

    private val barn =
        listOf(
            flat("sky", 0f) {
                sky(0f to "#5b93bd", .6f to "#b9d4dc", 1f to "#efe6cd")
                clouds(5, 12f, 10, "rgba(255,255,255,.7)")
            },
            flat("hills", 1.4f) {
                ridge(6, 58f, 14f, 2.0, lin(0f, 40f, 0f, 66f, 0f to "#9a6a45", 1f to "#c69a5e"))
                val r = parkMiller(3)
                val colors = listOf("#b5542c", "#d28a35", "#8c6a34", "#c2702d")
                repeat(260) {
                    val x = -MarginX + r() * 152
                    val y = 52 + r() * 12
                    ell(x, y, 1.6f, 1.3f, colors[(r() * 4).toInt()])
                }
            },
            ground("field", 3f, 63f, 11.4f, 116f) {
                fillStyle =
                    lin(0f, 63f, 0f, 118f, 0f to "#c9b066", .5f to "#9d9143", 1f to "#6f7030")
                fillRect(-MarginX, 63f, 152f, 66f)
                val r = parkMiller(9)
                repeat(500) {
                    val t = r() * r()
                    val y = 64 + t * 58
                    val x = -MarginX + r() * 152
                    strokeStyle = if (r() < .5f) "rgba(238,214,130,.5)" else "rgba(70,74,28,.4)"
                    lineWidth = .2f + t * .4f
                    line(x, y, x + .5f, y - .8f - t * 4)
                }
                poly("rgba(214,188,140,.75)", 56, 63, 59, 63, 92, 128, 48, 128)
            },
            flat("barn", 4.4f) {
                poly("#a93a2a", 24, 72, 24, 50, 36, 39, 48, 50, 48, 72)
                poly("#6d5a52", 48, 50, 36, 39, 62, 41, 72, 51)
                poly("#81291f", 48, 50, 72, 51, 72, 71, 48, 72)
                strokeStyle = "rgba(60,14,10,.35)"
                lineWidth = .3f
                for (x in 26 until 72 step 2) {
                    line(x.toFloat(), if (x < 48) 50f else 51f, x.toFloat(), 72f)
                }
                strokeStyle = "#f3ead9"
                lineWidth = .9f
                beginPath()
                rect(31f, 58f, 10f, 14f)
                stroke()
                beginPath()
                moveTo(31f, 58f)
                lineTo(41f, 72f)
                moveTo(41f, 58f)
                lineTo(31f, 72f)
                moveTo(23f, 51f)
                lineTo(36f, 39f)
                lineTo(49f, 51f)
                stroke()
                box("#f3ead9", 34f, 47f, 4f, 4.4f)
                box("#c9c4bb", 75f, 40f, 8f, 32f)
                ell(79f, 40f, 4f, 3f, "#8f9196")
            },
            flat("fence", 7f) {
                strokeStyle = "#6d5a48"
                lineCap = "round"
                for (x in -24 until 124 step 15) {
                    if (x in 49 until 70) continue
                    lineWidth = 1.9f
                    line(x.toFloat(), 76f, x.toFloat(), 91f)
                }
                lineWidth = 1.1f
                for (y in floatArrayOf(79.5f, 85f)) {
                    beginPath()
                    moveTo(-MarginX, y)
                    lineTo(37f, y + .6f)
                    moveTo(79f, y)
                    lineTo(126f, y - .4f)
                    stroke()
                }
            },
            flat("pumpkins", 10f) {
                val pumpkins =
                    listOf(
                        floatArrayOf(14f, 106f, 11f),
                        floatArrayOf(32f, 111f, 8.5f),
                        floatArrayOf(-6f, 112f, 10f),
                        floatArrayOf(84f, 111f, 9f),
                    )
                for ((x, y, q) in pumpkins) {
                    for (k in floatArrayOf(-.62f, .62f, -.3f, .3f, 0f)) {
                        ell(
                            x + k * q,
                            y,
                            q * .5f,
                            q * .74f,
                            lin(
                                x - q,
                                0f,
                                x + q,
                                0f,
                                0f to "#b2511a",
                                .7f to "#e98530",
                                1f to "#ffbf6a",
                            ),
                        )
                    }
                    strokeStyle = "#5d6a2c"
                    lineWidth = 1.8f
                    beginPath()
                    moveTo(x, y - q * .66f)
                    quadraticCurveTo(x + .5f, y - q, x + 2.5f, y - q * 1.08f)
                    stroke()
                }
            },
            flat("leaves", 12.5f) {
                val r = parkMiller(12)
                strokeStyle = "#3e2b20"
                lineWidth = 1.4f
                beginPath()
                moveTo(-MarginX, 4f)
                quadraticCurveTo(10f, 4f, 38f, 14f)
                stroke()
                val colors = listOf("#d9541f", "#efa02f", "#b5341c", "#f2bd4a")
                repeat(90) {
                    val t = r()
                    val x = -MarginX + t * 64
                    val y = 3 + t * t * 10 + (r() - .4f) * 17
                    val color = colors[(r() * 4).toInt()]
                    ell(x, y, 2.7f, 1.5f, color, r() * 6)
                }
            },
        )

    private val lighthouse =
        listOf(
            flat("sky", 0f) {
                sky(0f to "#3f82b8", .7f to "#a7d0e2", 1f to "#e8f1ec")
                clouds(15, 16f, 12, "rgba(255,255,255,.75)")
            },
            ground("sea", .6f, 58f, 8f, 116f) {
                fillStyle =
                    lin(0f, 58f, 0f, 112f, 0f to "#4d8fae", .5f to "#2c6f8f", 1f to "#1f5673")
                fillRect(-MarginX, 58f, 152f, 70f)
                val r = parkMiller(4)
                repeat(220) {
                    val t = r() * r()
                    fillStyle = Color.White.copy(alpha = .12f + r() * .3f)
                    beginPath()
                    ellipse(
                        -MarginX + r() * 152,
                        59 + t * 56,
                        1 + t * 6,
                        .15f + t * .5f,
                        0f,
                        0f,
                        7f,
                    )
                    fill()
                }
            },
            flat("headland", 3.6f) {
                poly("#6b6258", 34, 74, 42, 64, 54, 57, 80, 55, 126, 52, 126, 80, 70, 82, 44, 80)
                poly("#7f9a55", 42, 64, 54, 57, 80, 55, 126, 52, 126, 60, 84, 62, 58, 64)
                fillStyle = "rgba(255,255,255,.75)"
                for (i in 0 until 16) {
                    ell(38 + i * 5.6f, 80 + sin(i * 2f) * .8f, 3.4f, .9f, "rgba(255,255,255,.75)")
                }
                poly(
                    lin(66f, 0f, 77f, 0f, 0f to "#cfd4d6", .6f to "#ffffff", 1f to "#fff6df"),
                    66,
                    57,
                    67.6f,
                    26,
                    75.4f,
                    26,
                    77,
                    57,
                )
                for (y in floatArrayOf(33f, 45f)) {
                    val flare = (y - 26) * .05f
                    poly(
                        "#c23c30",
                        67.3f - flare,
                        y,
                        75.7f + flare,
                        y,
                        76 + flare,
                        y + 6,
                        67 - flare,
                        y + 6,
                    )
                }
                box("#2b3338", 66.4f, 24.6f, 10.2f, 1.6f)
                box("#ffe9a6", 68.6f, 19.6f, 5.8f, 5f)
                poly("#b8332a", 67.6f, 19.8f, 71.5f, 15, 75.4f, 19.8f)
                poly("#f4f1e8", 80, 57, 80, 50, 93, 49, 93, 56)
                poly("#4b5154", 78.6f, 50.4f, 86, 44.6f, 94.6f, 49.4f)
            },
            ground("dune", 6.4f, 84f, 11f, 116f) {
                beginPath()
                moveTo(-MarginX, 86f)
                bezierCurveTo(10f, 78f, 40f, 94f, 70f, 92f)
                bezierCurveTo(95f, 90f, 110f, 88f, 126f, 90f)
                lineTo(126f, 128f)
                lineTo(-MarginX, 128f)
                closePath()
                fillStyle = lin(0f, 82f, 0f, 118f, 0f to "#ecd9ae", 1f to "#c5a672")
                fill()
                save()
                clip()
                val r = parkMiller(23)
                repeat(190) {
                    val y = 82 + r() * 40
                    val x = -MarginX + r() * 152
                    val w = 3 + r() * 8
                    strokeStyle = if (r() < .5f) "rgba(134,98,54,.28)" else "rgba(255,246,218,.5)"
                    lineWidth = .3f + (y - 80) * .014f
                    beginPath()
                    moveTo(x, y)
                    quadraticCurveTo(x + w / 2, y - 1.2f, x + w, y + .3f)
                    stroke()
                }
                restore()
            },
            flat("walker", 7.6f) {
                fillStyle = "#c94a3a"
                beginPath()
                roundRect(45f, 81f, 5f, 8f, 2f)
                fill()
                ell(47.5f, 78.8f, 1.9f, 2.1f, "#5b3826")
                box("#2c4052", 45.6f, 88f, 1.7f, 6.4f)
                box("#2c4052", 48f, 88f, 1.7f, 6.4f)
                ell(55f, 91.4f, 3.2f, 1.5f, "#a8743f")
                ell(58.4f, 89.8f, 1.4f, 1.2f, "#a8743f")
                for (x in floatArrayOf(52.8f, 54f, 56.4f, 57.4f)) box("#a8743f", x, 92f, .6f, 3f)
            },
            flat("grass", 12f) {
                val r = parkMiller(17)
                lineCap = "round"
                val colors = listOf("#5d7a3b", "#86994c", "#b9b063", "#44602f")
                for (i in 0 until 230) {
                    val left = i % 3 > 0
                    val x = if (left) -22 + r() * 46 else 80 + r() * 44
                    val h = 14 + r() * 24
                    val b = (r() - .3f) * 14
                    strokeStyle = colors[(r() * 4).toInt()]
                    lineWidth = .55f
                    beginPath()
                    moveTo(x, 126f)
                    quadraticCurveTo(x, 126 - h * .7f, x + b, 126 - h - 6)
                    stroke()
                }
            },
        )

    private val saguaros =
        listOf(
            flat("sky", 0f) {
                sky(0f to "#3d3a6b", .45f to "#a05a80", .8f to "#ef8d62", 1f to "#fbc779")
                clouds(19, 18f, 9, "rgba(255,170,140,.45)")
                ell(30f, 52f, 5f, 5f, "#ffe9b5")
            },
            flat("mesa", 1.3f) {
                poly(
                    lin(0f, 38f, 0f, 66f, 0f to "#6e3d57", 1f to "#c2695a"),
                    -26,
                    64,
                    -26,
                    50,
                    2,
                    49,
                    6,
                    58,
                    40,
                    60,
                    48,
                    46,
                    52,
                    40,
                    78,
                    39,
                    82,
                    46,
                    90,
                    58,
                    126,
                    54,
                    126,
                    70,
                    -26,
                    70,
                )
            },
            ground("desert", 2.8f, 63f, 11.4f, 116f) {
                fillStyle =
                    lin(0f, 63f, 0f, 118f, 0f to "#cf7c56", .5f to "#97513f", 1f to "#5f3530")
                fillRect(-MarginX, 63f, 152f, 66f)
                val r = parkMiller(6)
                repeat(240) {
                    val t = r() * r()
                    val x = -MarginX + r() * 152
                    ell(
                        x,
                        64 + t * 56,
                        .6f + t * 2.4f,
                        .3f + t,
                        if (r() < .5f) "rgba(60,30,34,.45)" else "rgba(240,170,110,.35)",
                    )
                }
                poly("rgba(70,44,50,.55)", 60, 63, 61.6f, 63, 70, 128, 30, 128)
            },
            flat("far cacti", 5f) {
                strokeStyle = "#3c3f3c"
                lineCap = "round"
                val cacti = listOf(8f to 16f, 38f to 12f, 74f to 18f, 92f to 11f)
                for ((x, h) in cacti) {
                    lineWidth = h * .14f
                    beginPath()
                    moveTo(x, 74f)
                    lineTo(x, 74 - h)
                    moveTo(x, 74 - h * .4f)
                    lineTo(x + h * .22f, 74 - h * .45f)
                    lineTo(x + h * .22f, 74 - h * .72f)
                    moveTo(x, 74 - h * .5f)
                    lineTo(x - h * .2f, 74 - h * .55f)
                    lineTo(x - h * .2f, 74 - h * .78f)
                    stroke()
                }
            },
            flat("saguaro", 8.4f) {
                lineCap = "round"
                lineJoin = "round"
                fun trace() {
                    beginPath()
                    moveTo(76f, 104f)
                    lineTo(76f, 30f)
                    moveTo(76f, 72f)
                    quadraticCurveTo(61f, 73f, 61f, 62f)
                    lineTo(61f, 47f)
                    moveTo(76f, 63f)
                    quadraticCurveTo(90f, 64f, 90f, 53f)
                    lineTo(90f, 40f)
                }
                strokeStyle = "#2d4336"
                lineWidth = 9f
                trace()
                stroke()
                save()
                translate(-1.6f, 0f)
                strokeStyle = "#4e6a48"
                lineWidth = 4.4f
                trace()
                stroke()
                translate(-1.9f, 0f)
                strokeStyle = "#f0a06c"
                lineWidth = .9f
                trace()
                stroke()
                restore()
                strokeStyle = "rgba(20,32,28,.6)"
                lineWidth = .4f
                for (o in floatArrayOf(-1.4f, .8f, 2.6f)) {
                    save()
                    translate(o, 0f)
                    trace()
                    stroke()
                    restore()
                }
            },
            flat("agave", 12.2f) {
                for (i in 0 until 17) {
                    val a = -PI.toFloat() + (i + .5f) / 17 * PI.toFloat()
                    val l = 24f + (i % 3) * 4
                    val x = 14 + cos(a) * l
                    val y = 120 + sin(a) * l * .95f
                    val nx = -sin(a) * 2.8f
                    val ny = cos(a) * 2.8f
                    val midX = 14 + cos(a) * l * .5f
                    val midY = 120 + sin(a) * l * .5f
                    beginPath()
                    moveTo(14 - nx, 120 - ny)
                    quadraticCurveTo(midX - nx * 1.3f, midY - ny * 1.3f, x, y)
                    quadraticCurveTo(midX + nx * 1.3f, midY + ny * 1.3f, 14 + nx, 120 + ny)
                    closePath()
                    fillStyle =
                        lin(14f, 120f, x, y, 0f to "#23413d", .8f to "#5d8a78", 1f to "#e6a878")
                    fill()
                }
            },
        )
}
