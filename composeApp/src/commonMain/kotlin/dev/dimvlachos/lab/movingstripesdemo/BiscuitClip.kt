package dev.dimvlachos.lab.movingstripesdemo

import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.components.movingstripes.MovingStripesClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private const val HalfPi = (PI / 2).toFloat()

private class Point(val x: Float, val y: Float)

private class Joint(val x: Float, val y: Float, val endX: Float, val endY: Float)

private class Paw(val x: Float, val y: Float, val turn: Float)

// The prototype's drawing, number for number.
internal object BiscuitClip : MovingStripesClip {
    const val ThumbnailCount = 3
    const val ThumbnailWidth = 104f
    const val ThumbnailHeight = 62f

    override fun backdrop(g: Canvas2D, w: Float, h: Float) {
        val horizon = h * .5f
        var wash = g.createLinearGradient(0f, 0f, 0f, horizon)
        wash.addColorStop(0f, "#5fb4c4")
        wash.addColorStop(.42f, "#bfe0cf")
        wash.addColorStop(.75f, "#ffe3a6")
        wash.addColorStop(1f, "#ffb877")
        g.fillStyle = wash
        g.fillRect(0f, 0f, w, horizon + 1)
        val sx = w * .69f
        val sy = h * .34f
        val glow = g.createRadialGradient(sx, sy, 0f, sx, sy, h * .55f)
        glow.addColorStop(0f, "rgba(255,250,225,.95)")
        glow.addColorStop(.3f, "rgba(255,236,180,.55)")
        glow.addColorStop(1f, "rgba(255,220,160,0)")
        g.fillStyle = glow
        g.fillRect(0f, 0f, w, horizon)
        g.fillStyle = "#fffdf0"
        g.disc(sx, sy, h * .125f)
        g.fillStyle = "rgba(255,248,226,.75)"
        g.oval(w * .16f, h * .13f, w * .2f * .5f, h * .012f)
        g.oval(w * .3f, h * .175f, w * .13f * .5f, h * .012f)
        g.oval(w * .9f, h * .1f, w * .16f * .5f, h * .012f)
        g.fillStyle = "#4d8790"
        g.beginPath()
        g.moveTo(0f, h * .36f)
        g.bezierCurveTo(w * .07f, h * .345f, w * .12f, h * .39f, w * .17f, h * .42f)
        g.bezierCurveTo(w * .21f, h * .45f, w * .25f, h * .47f, w * .31f, horizon)
        g.lineTo(0f, horizon)
        g.fill()
        g.fillStyle = "#fff6e2"
        g.beginPath()
        g.moveTo(w * .083f, h * .375f)
        g.lineTo(w * .088f, h * .27f)
        g.lineTo(w * .102f, h * .27f)
        g.lineTo(w * .107f, h * .385f)
        g.fill()
        g.fillStyle = "#c2472c"
        g.fillRect(w * .086f, h * .245f, w * .018f, h * .028f)
        wash = g.createLinearGradient(0f, horizon, 0f, h * .75f)
        wash.addColorStop(0f, "#a5dccb")
        wash.addColorStop(.5f, "#74c9c2")
        wash.addColorStop(1f, "#58b6b6")
        g.fillStyle = wash
        g.fillRect(0f, horizon, w, h * .27f)
        g.fillStyle = "rgba(255,244,206,.8)"
        for (i in 0 until 9) {
            val k = i / 9f
            val wide = h * (.1f + .16f * k) * (if (i % 2 != 0) .7f else 1f)
            g.fillRect(sx - wide / 2, horizon + 2 + i * h * .014f, wide, h * .006f)
        }
        wash = g.createLinearGradient(0f, h * .74f, 0f, h)
        wash.addColorStop(0f, "#ffdfae")
        wash.addColorStop(.4f, "#f3bd86")
        wash.addColorStop(1f, "#d08d5f")
        g.fillStyle = wash
        g.fillRect(0f, h * .74f, w, h * .26f)
    }

    override fun moment(g: Canvas2D, w: Float, h: Float, phase: Float) {
        surf(g, w, h, phase)
        sand(g, w, h, phase)
        gull(g, w, h, phase)
        spray(g, w, h, phase)
        dog(g, w, h, phase)
    }

    fun thumbnail(g: Canvas2D, index: Int) {
        when (index) {
            0 -> {
                shore(g, "#8fd0dc", "#fff0c8", "#e6b980")
                kite(g)
            }
            1 -> {
                shore(g, "#33506f", "#f3a27a", "#1f3a44")
                lighthouse(g)
            }
            else -> {
                shore(g, "#bfe3de", "#8fc7c2", "#486a66")
                tidePools(g)
            }
        }
    }

    private fun surf(g: Canvas2D, w: Float, h: Float, p: Float) {
        val wave = w * .5f
        // Each layer moves a whole wavelength a stride, so the cycle loops.
        g.fillStyle = "rgba(40,140,150,.5)"
        for (i in -1 until 7) {
            val x = (i - p) * w * .2f
            g.beginPath()
            g.moveTo(x, h * .575f)
            g.quadraticCurveTo(x + w * .09f, h * .545f, x + w * .19f, h * .575f)
            g.quadraticCurveTo(x + w * .09f, h * .59f, x, h * .575f)
            g.fill()
        }
        for (i in -1 until 4) {
            val x = (i - p) * wave
            val base = h * .755f
            val top = h * .6f
            val water = g.createLinearGradient(0f, top, 0f, base)
            water.addColorStop(0f, "#c4f0dc")
            water.addColorStop(.45f, "#6fcac2")
            water.addColorStop(1f, "#46a9ae")
            g.fillStyle = water
            g.beginPath()
            g.moveTo(x - 1, base)
            g.lineTo(x - 1, h * .69f)
            g.bezierCurveTo(
                x + wave * .22f,
                h * .69f,
                x + wave * .3f,
                top,
                x + wave * .52f,
                top,
            )
            g.bezierCurveTo(
                x + wave * .74f,
                top,
                x + wave * .78f,
                h * .69f,
                x + wave + 1,
                h * .69f,
            )
            g.lineTo(x + wave + 1, base)
            g.fill()
            g.fillStyle = "#fffaf0"
            g.disc(x + wave * .3f, h * .632f, h * .02f)
            g.disc(x + wave * .36f, h * .615f, h * .026f)
            g.disc(x + wave * .43f, h * .603f, h * .032f)
            g.disc(x + wave * .51f, h * .6f, h * .036f)
            g.disc(x + wave * .59f, h * .606f, h * .032f)
            g.disc(x + wave * .66f, h * .625f, h * .027f)
            g.disc(x + wave * .72f, h * .65f, h * .022f)
            g.strokeStyle = "rgba(255,255,255,.55)"
            g.lineWidth = h * .014f
            for (d in floatArrayOf(.42f, .6f)) {
                g.beginPath()
                g.moveTo(x + wave * d, h * .64f)
                g.quadraticCurveTo(
                    x + wave * (d - .03f),
                    h * .69f,
                    x + wave * (d + .01f),
                    h * .735f,
                )
                g.stroke()
            }
        }
        g.fillStyle = "#fff8ea"
        g.beginPath()
        g.moveTo(-2f, h * .745f)
        var x = -2f
        while (x <= w + 4) {
            val u = x / wave + p
            g.lineTo(x, h * (.775f + .016f * sin(u * TAU) + .006f * sin(u * TAU * 3)))
            x += 4
        }
        g.lineTo(w + 4, h * .745f)
        g.fill()
    }

    private fun sand(g: Canvas2D, w: Float, h: Float, p: Float) {
        val wave = w * .5f
        for (i in -1 until 4) {
            val x = (i - p) * wave
            g.fillStyle = "rgba(255,240,205,.75)"
            g.oval(x + wave * .3f, h * .87f, wave * .17f, h * .007f)
            g.oval(x + wave * .82f, h * .955f, wave * .13f, h * .008f)
            g.fillStyle = "#8f4f35"
            g.oval(x + wave * .55f, h * .965f, h * .02f, h * .012f)
            g.oval(x + wave * .08f, h * .935f, h * .016f, h * .01f)
        }
    }

    private fun gull(g: Canvas2D, w: Float, h: Float, p: Float) {
        val flap = .38f + .42f * sin(p * TAU)
        val size = h * .115f
        val x = w * .36f
        val y = h * .22f - flap * size * .15f
        g.fillStyle = "#27484f"
        for (side in intArrayOf(-1, 1)) {
            val tipX = x + side * size * 1.65f
            val tipY = y - flap * size * .95f + size * .12f
            val elbowX = x + side * size * .75f
            val elbowY = y - flap * size * .7f - size * .22f
            g.beginPath()
            g.moveTo(x, y - size * .12f)
            g.quadraticCurveTo(elbowX, elbowY - size * .18f, tipX, tipY)
            g.quadraticCurveTo(elbowX, elbowY + size * .42f, x, y + size * .24f)
            g.fill()
        }
        g.oval(x + size * .08f, y + size * .05f, size * .46f, size * .2f)
    }

    // Drawn before the dog so it never cuts the legs.
    private fun spray(g: Canvas2D, w: Float, h: Float, p: Float) {
        val k = (p - .64f).mod(1f) / .75f
        if (k > 1) return
        g.fillStyle = "#fffdf4"
        for (i in 0 until 4) {
            g.disc(
                w * .4f - h * (.1f + k * (.16f + i * .07f)),
                h * (.885f - (.06f + i * .035f) * 4 * k * (1 - k)),
                h * .024f * (1 - k * .7f),
            )
        }
    }

    private fun dog(g: Canvas2D, w: Float, h: Float, p: Float) {
        val unit = h * .42f
        val ground = .68f
        val stretch = cos(p * TAU)
        val air = abs(stretch).pow(1.5f)
        g.save()
        g.translate(w * .485f, h * .905f - ground * unit)
        g.scale(unit, unit)
        g.lineJoin = "round"
        g.lineCap = "round"
        g.fillStyle = "rgba(110,52,34,.42)"
        g.oval(.02f, ground + .035f, .72f + .16f * stretch, .045f)
        val lift = .07f * air
        val pitch = .05f * sin(p * TAU)
        val hip = Point(-.46f - .07f * stretch, .02f - lift + pitch + .03f * (1 - stretch) / 2)
        val shoulder = Point(.42f + .05f * stretch, -lift - pitch)
        val arch = .13f * (1 - stretch) / 2 - .015f

        fun paw(phase: Float, centre: Float, reach: Float, rise: Float): Paw {
            val t = phase * TAU
            val y =
                ground -
                    lift * .8f -
                    rise * max(0f, -sin(t)).pow(.8f) -
                    .1f * max(0f, cos(t)).pow(2) -
                    .05f * max(0f, -cos(t)).pow(2)
            return Paw(centre + reach * cos(t), y, t)
        }

        fun coat(far: Boolean) {
            g.fillStyle = if (far) "#5a2716" else "#6e2f1a"
        }

        fun front(offset: Float, far: Boolean) {
            val a = paw(p + offset, shoulder.x + .05f, .6f, .3f)
            val s = Point(shoulder.x + .02f, shoulder.y + .12f)
            val k = reach(s.x, s.y, a.x, a.y, .33f, .4f, 1f)
            val fold = max(0f, -sin(a.turn))
            coat(far)
            limb(g, s.x, s.y, .135f, k.x, k.y, .09f)
            limb(g, k.x, k.y, .09f, k.endX, k.endY, .062f)
            limb(g, k.endX, k.endY, .064f, k.endX + .085f, k.endY + .01f + .06f * fold, .052f)
        }

        fun hind(offset: Float, far: Boolean) {
            val a = paw(p + .5f + offset, hip.x + .06f, .56f, .24f)
            val s = Point(hip.x + .02f, hip.y + .08f)
            val back = max(0f, -cos(a.turn))
            val hockAngle = -HalfPi - .5f + back * -.75f + .3f * max(0f, cos(a.turn))
            val hockX = a.x + cos(hockAngle) * .25f
            val hockY = a.y + sin(hockAngle) * .25f
            val k = reach(s.x, s.y, hockX, hockY, .33f, .32f, -1f)
            coat(far)
            limb(g, s.x, s.y, .19f, k.x, k.y, .115f)
            limb(g, k.x, k.y, .112f, k.endX, k.endY, .068f)
            val footX = k.endX - cos(hockAngle) * .25f
            val footY = k.endY - sin(hockAngle) * .25f
            limb(g, k.endX, k.endY, .068f, footX, footY, .056f)
            limb(g, footX, footY, .06f, footX + .085f, footY + .008f, .05f)
        }

        front(.07f, true)
        hind(.07f, true)
        tail(g, hip, p)

        val nod = .04f * sin(p * TAU + .6f)
        val head = Point(shoulder.x + .43f, shoulder.y - .31f + nod)
        val coatLight = g.createLinearGradient(0f, -.3f, 0f, .32f)
        coatLight.addColorStop(0f, "#a4502a")
        coatLight.addColorStop(.5f, "#7a351c")
        coatLight.addColorStop(1f, "#4d2115")

        fun back() {
            g.beginPath()
            g.moveTo(hip.x - .15f, hip.y + .1f)
            g.bezierCurveTo(
                hip.x - .2f,
                hip.y - .1f,
                hip.x - .08f,
                hip.y - .19f - arch * .4f,
                hip.x + .1f,
                hip.y - .17f - arch,
            )
            g.bezierCurveTo(
                -.1f,
                -.17f - lift - arch,
                .16f,
                -.15f - lift - arch * .6f,
                shoulder.x - .04f,
                shoulder.y - .2f,
            )
            g.bezierCurveTo(
                shoulder.x + .1f,
                shoulder.y - .25f,
                head.x - .2f,
                head.y - .06f,
                head.x - .08f,
                head.y - .1f,
            )
        }

        g.fillStyle = coatLight
        back()
        g.lineTo(head.x + .06f, head.y + .1f)
        g.bezierCurveTo(
            head.x - .08f,
            head.y + .2f,
            shoulder.x + .27f,
            shoulder.y + .02f,
            shoulder.x + .2f,
            shoulder.y + .13f,
        )
        g.bezierCurveTo(
            shoulder.x + .12f,
            shoulder.y + .3f,
            shoulder.x - .1f,
            shoulder.y + .33f,
            shoulder.x - .22f,
            shoulder.y + .29f,
        )
        g.bezierCurveTo(
            -.02f,
            .2f - lift,
            hip.x + .34f,
            hip.y + .1f - arch * .4f,
            hip.x + .2f,
            hip.y + .15f,
        )
        g.closePath()
        g.fill()
        hind(0f, false)
        front(0f, false)
        g.fillStyle = "#7a351c"
        g.oval(hip.x + .02f, hip.y + .05f, .175f, .17f)
        g.oval(shoulder.x + .02f, shoulder.y + .07f, .15f, .2f, -.25f)

        head(g, head, nod, p)
        bandana(g, shoulder, p)
        g.strokeStyle = "#ffd890"
        g.lineWidth = .045f
        back()
        g.stroke()
        g.restore()
    }

    private fun tail(g: Canvas2D, hip: Point, p: Float) {
        val wag = sin(p * TAU + 1) * .1f
        val x = hip.x - .13f
        val y = hip.y - .07f
        g.fillStyle = "#7d381d"
        g.beginPath()
        g.moveTo(x + .04f, y - .08f)
        g.bezierCurveTo(
            x - .16f,
            y - .16f + wag * .3f,
            x - .36f,
            y - .27f + wag,
            x - .6f,
            y - .2f + wag * 1.5f,
        )
        g.bezierCurveTo(
            x - .5f,
            y + .02f + wag * 1.3f,
            x - .34f,
            y + .12f + wag,
            x - .18f,
            y + .1f + wag * .5f,
        )
        g.bezierCurveTo(x - .1f, y + .09f, x - .02f, y + .1f, x + .05f, y + .1f)
        g.closePath()
        g.fill()
    }

    private fun head(g: Canvas2D, at: Point, nod: Float, p: Float) {
        g.save()
        g.translate(at.x, at.y)
        g.rotate(.1f + nod * 1.5f)
        g.fillStyle = "#e8785f"
        g.beginPath()
        g.moveTo(.14f, .06f)
        g.quadraticCurveTo(.2f, .17f, .1f, .2f + nod)
        g.quadraticCurveTo(.05f, .14f, .08f, .06f)
        g.fill()
        g.fillStyle = "#8c4022"
        g.beginPath()
        g.moveTo(-.13f, .06f)
        g.bezierCurveTo(-.16f, -.12f, -.02f, -.17f, .09f, -.12f)
        g.bezierCurveTo(.14f, -.09f, .17f, -.06f, .31f, -.045f)
        g.bezierCurveTo(.37f, -.03f, .36f, .05f, .3f, .06f)
        g.bezierCurveTo(.2f, .08f, .1f, .09f, .03f, .13f)
        g.closePath()
        g.fill()
        g.fillStyle = "#5b2716"
        g.beginPath()
        g.moveTo(.02f, .1f)
        g.quadraticCurveTo(.12f, .15f, .22f, .125f)
        g.quadraticCurveTo(.14f, .1f, .1f, .08f)
        g.fill()
        g.fillStyle = "#1d0e0a"
        g.oval(.335f, -.025f, .035f, .028f)
        g.disc(.105f, -.055f, .019f)
        g.translate(-.03f, -.07f)
        g.rotate(-.25f + .55f * sin(p * TAU + 2.2f))
        g.fillStyle = "#54210f"
        g.beginPath()
        g.moveTo(.05f, -.03f)
        g.bezierCurveTo(-.08f, -.08f, -.26f, -.05f, -.31f, .05f)
        g.bezierCurveTo(-.26f, .12f, -.1f, .12f, .04f, .06f)
        g.closePath()
        g.fill()
        g.restore()
    }

    private fun bandana(g: Canvas2D, shoulder: Point, p: Float) {
        val x = shoulder.x + .2f
        val y = shoulder.y - .12f
        val flutter = .06f * sin(p * TAU + 3)
        g.fillStyle = "#ff5a36"
        g.beginPath()
        g.moveTo(x - .06f, y - .12f)
        g.quadraticCurveTo(x + .02f, y - .02f, x + .1f, y + .13f)
        g.quadraticCurveTo(x - .02f, y + .16f + flutter * .5f, x - .1f, y + .2f + flutter)
        g.quadraticCurveTo(x - .06f, y + .04f, x - .12f, y - .1f)
        g.closePath()
        g.fill()
    }

    private fun reach(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        first: Float,
        second: Float,
        side: Float,
    ): Joint {
        var dx = bx - ax
        var dy = by - ay
        var d = hypot(dx, dy)
        val longest = (first + second) * .995f
        if (d > longest) {
            dx *= longest / d
            dy *= longest / d
            d = longest
        }
        val cosine = (first * first + d * d - second * second) / (2 * first * d)
        val angle = atan2(dy, dx) + side * acos(cosine.coerceIn(-1f, 1f))
        return Joint(ax + cos(angle) * first, ay + sin(angle) * first, ax + dx, ay + dy)
    }

    private fun limb(
        g: Canvas2D,
        x0: Float,
        y0: Float,
        r0: Float,
        x1: Float,
        y1: Float,
        r1: Float,
    ) {
        val a = atan2(y1 - y0, x1 - x0)
        g.beginPath()
        g.arc(x0, y0, r0, a + HalfPi, a - HalfPi)
        g.arc(x1, y1, r1, a - HalfPi, a + HalfPi)
        g.closePath()
        g.fill()
    }

    private fun shore(g: Canvas2D, skyTop: String, skyFoot: String, ground: String) {
        val sky = g.createLinearGradient(0f, 0f, 0f, 40f)
        sky.addColorStop(0f, skyTop)
        sky.addColorStop(1f, skyFoot)
        g.fillStyle = sky
        g.fillRect(0f, 0f, ThumbnailWidth, ThumbnailHeight)
        g.fillStyle = ground
        g.beginPath()
        g.moveTo(0f, 42f)
        g.quadraticCurveTo(50f, 34f, 104f, 42f)
        g.lineTo(104f, 62f)
        g.lineTo(0f, 62f)
        g.fill()
    }

    private fun kite(g: Canvas2D) {
        g.fillStyle = "#e2452f"
        g.beginPath()
        g.moveTo(66f, 9f)
        g.lineTo(80f, 22f)
        g.lineTo(68f, 33f)
        g.lineTo(57f, 20f)
        g.fill()
        g.strokeStyle = "#6a3a28"
        g.lineWidth = 1f
        g.beginPath()
        g.moveTo(68f, 33f)
        g.quadraticCurveTo(50f, 44f, 30f, 52f)
        g.stroke()
        g.fillStyle = "#31424a"
        g.fillRect(27f, 47f, 4f, 9f)
        g.disc(29f, 45f, 2.6f)
    }

    private fun lighthouse(g: Canvas2D) {
        g.fillStyle = "#fbf3e2"
        g.beginPath()
        g.moveTo(46f, 50f)
        g.lineTo(49f, 16f)
        g.lineTo(57f, 16f)
        g.lineTo(60f, 50f)
        g.fill()
        g.fillStyle = "#c2472c"
        g.fillRect(48f, 24f, 10f, 6f)
        g.fillRect(47f, 37f, 12f, 6f)
        g.fillStyle = "#ffe9a8"
        g.fillRect(49.5f, 10f, 7f, 6f)
        g.fillStyle = "rgba(255,233,168,.35)"
        g.beginPath()
        g.moveTo(56f, 13f)
        g.lineTo(104f, 2f)
        g.lineTo(104f, 24f)
        g.fill()
    }

    private fun tidePools(g: Canvas2D) {
        g.fillStyle = "#1f7f8a"
        g.oval(28f, 46f, 20f, 7f)
        g.fillStyle = "#2b929a"
        g.oval(70f, 52f, 24f, 7f)
        g.oval(84f, 40f, 14f, 4f)
        g.fillStyle = "#f0793f"
        for (i in 0 until 5) {
            val a = i * TAU / 5
            g.oval(68 + cos(a) * 5, 51 + sin(a) * 2.6f, 4f, 1.8f, a)
        }
    }

    private fun Canvas2D.disc(x: Float, y: Float, r: Float) {
        beginPath()
        arc(x, y, r, 0f, TAU)
        fill()
    }

    private fun Canvas2D.oval(x: Float, y: Float, rx: Float, ry: Float, turn: Float = 0f) {
        beginPath()
        ellipse(x, y, rx, ry, turn, 0f, TAU)
        fill()
    }
}
