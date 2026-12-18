package dev.dimvlachos.lab.core.presentation.components.cloudsteam

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamState.Companion.ease
import dev.dimvlachos.lab.core.presentation.ui.CloudSteamScreenColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Kept apart from the state so a demo run again can take the paintings over without painting again.
internal class CloudSteamArtwork {
    var key = ""
        private set

    var scenes: List<ImageBitmap> = emptyList()
        private set

    var sprites: List<ImageBitmap> = emptyList()
        private set

    var tick: ImageBitmap? = null
        private set

    var empty: ImageBitmap? = null
        private set

    val ready: Boolean
        get() = scenes.size == 24 && tick != null && empty != null

    private var painted: List<PaintedScene> = emptyList()
    private var cols: List<IntArray> = emptyList()
    private var tickDensity = 0f
    private var emptyDensity = 0f
    private var emptyMuted = Color.Unspecified

    // The photos are painted at no more than the prototype's 1.5 px per dp: the strokes over them
    // are the point, and 24 of them at 3.5x would take 30 MB.
    fun build(state: CloudSteamState, density: Float, muted: Color) {
        val cs = state.cellSize
        if (cs <= 0f) return
        val scale = min(1.5f, density)
        val k = "${cs.roundToInt()},$scale"
        if (k != key) {
            painted = state.cells.map { CloudSteamScenes.paint(it.scene, it.index + 1, cs, scale) }
            cols = painted.map { CloudSteamScenes.pickColors(it.pixels, it.px) }
            scenes = painted.map { it.image }
            key = k
            sprites = emptyList()
        }
        if (density != tickDensity) {
            tick = tick(density)
            tickDensity = density
        }
        if (density != emptyDensity || muted != emptyMuted) {
            empty = empty(density, muted)
            emptyDensity = density
            emptyMuted = muted
        }
        if (state.cells[0].pixels !== painted[0].pixels) {
            painted.forEachIndexed { i, p -> state.setArt(i, cols[i], p.pixels, p.px) }
        }
        if (sprites.isEmpty()) sprites = state.cells.flatMap { c -> c.cols.map { puff(it) } }
    }

    private fun puff(colour: Int): ImageBitmap {
        val c = Canvas2D.create(64, 64)
        val col = rgb(colour)
        val pale = lerp(col, Color.White, .3f)
        val g = c.createRadialGradient(32f, 32f, 0f, 32f, 32f, 32f)
        g.addColorStop(0f, pale)
        g.addColorStop(.35f, pale.copy(alpha = .62f))
        g.addColorStop(.7f, col.copy(alpha = .18f))
        g.addColorStop(1f, col.copy(alpha = 0f))
        c.fillStyle = g
        c.fillRect(0f, 0f, 64f, 64f)
        return c.bitmap
    }

    private fun tick(density: Float): ImageBitmap {
        val px = (24 * density).roundToInt()
        val c = Canvas2D.create(px, px)
        c.scale(density, density)
        c.shadowColor = "rgba(0,0,0,.35)"
        c.shadowBlur = 3f
        cloudGlyph(c, 12f, 12f, 15f)
        c.fillStyle = CloudSteamScreenColors.TickCloud
        c.fill()
        c.shadowColor = "rgba(0,0,0,0)"
        c.shadowBlur = 0f
        c.strokeStyle = CloudSteamScreenColors.TickInk
        c.lineWidth = 1.4f
        c.lineCap = "round"
        c.lineJoin = "round"
        c.beginPath()
        c.moveTo(9f, 12.5f)
        c.lineTo(11.2f, 14.6f)
        c.lineTo(15.2f, 10.4f)
        c.stroke()
        return c.bitmap
    }

    private fun empty(density: Float, muted: Color): ImageBitmap {
        val px = (24 * density).roundToInt()
        val c = Canvas2D.create(px, px)
        c.scale(density, density)
        cloudGlyph(c, 12f, 12f, 16f)
        c.strokeStyle = muted.copy(alpha = .35f)
        c.lineWidth = 1.2f
        c.stroke()
        return c.bitmap
    }

    private fun cloudGlyph(c: Canvas2D, x: Float, y: Float, s: Float) {
        val pi = PI.toFloat()
        c.beginPath()
        c.moveTo(x - s * .5f, y + s * .22f)
        c.arc(x - s * .26f, y + .02f * s, s * .21f, pi * .55f, pi * 1.45f)
        c.arc(x + .02f * s, y - .1f * s, s * .28f, pi * 1.1f, pi * 1.95f)
        c.arc(x + .3f * s, y + .05f * s, s * .2f, pi * 1.5f, pi * .5f)
        c.closePath()
    }
}

private class PoolShape {
    val path = Path()
    var puddles = -1
    var reach = -1f
    var fill = -1f
    var cell = -1f
}

private fun rgb(c: Int) = Color(red = c shr 16 and 255, green = c shr 8 and 255, blue = c and 255)

internal class CloudSteamPainter {
    private val cloud = Path()
    private val pools = Array(24) { PoolShape() }
    private val oval = Path()
    private val check = Path()
    private val checkPart = Path()
    private val checkMeasure = PathMeasure()
    private val cloudCircles = FloatArray(CloudSteamState.BandPuffs * 3)
    private val cloudRect = FloatArray(4)
    private var cloudTop = 0f
    private var body: Brush? = null
    private var bodyTop = Color.Unspecified
    private var bodyBottom = Color.Unspecified
    private var bodyY0 = 0f
    private var bodyY1 = 0f
    private var light: Brush? = null
    private var lightDark = false
    private var lightY0 = 0f
    private var lightY1 = 0f
    private var sheen: Brush? = null
    private var sheenSize = -1f
    private val matrix = Matrix()
    private val paint = Paint()
    private val at = FloatArray(2)

    fun DrawScope.drawLibrary(
        s: CloudSteamState,
        art: CloudSteamArtwork,
        colors: CloudSteamScreenColors,
        dark: Boolean,
        badge: (Int) -> TextLayoutResult,
    ) {
        if (s.cellSize <= 0f) return
        scale(density, density, pivot = Offset.Zero) {
            clipRect(s.gridX, s.gridY, s.gridX + s.gridW, s.gridY + s.gridH) {
                for (c in s.cells) {
                    if (c.y > s.gridY + s.gridH) continue
                    drawCell(s, c, art, colors)
                }
                for (r in s.rings) {
                    drawOval(
                        Color.White.copy(alpha = .9f * r.a * .5f),
                        Offset(r.x - r.r, r.y - r.r * .8f),
                        Size(r.r * 2, r.r * 1.6f),
                        style = RingStroke,
                    )
                }
                for (p in s.splashes) {
                    val a = p.a.coerceIn(0f, 1f)
                    drawCircle(rgb(p.colour).copy(alpha = a), p.r, Offset(p.x, p.y))
                    drawCircle(
                        Color.White.copy(alpha = .6f * a),
                        p.r * .35f,
                        Offset(p.x - p.r * .3f, p.y - p.r * .3f),
                    )
                }
            }
            drawSteam(s, art, dark)
            drawCloud(s, art, colors, dark, badge)
            for (d in s.drops) {
                val len = (d.vy * .028f).coerceIn(4f, 18f)
                drawLine(
                    rgb(d.colour).copy(alpha = .9f),
                    Offset(d.x, d.y - len),
                    Offset(d.x, d.y),
                    2.4f,
                    StrokeCap.Round,
                )
                drawLine(
                    Color.White.copy(alpha = .55f),
                    Offset(d.x - .5f, d.y - len * .9f),
                    Offset(d.x - .5f, d.y - len * .4f),
                    .8f,
                    StrokeCap.Round,
                )
            }
        }
    }

    private fun DrawScope.drawCell(
        s: CloudSteamState,
        c: SteamCell,
        art: CloudSteamArtwork,
        colors: CloudSteamScreenColors,
    ) {
        val cs = s.cellSize
        drawRect(colors.empty, Offset(c.x, c.y), Size(cs, cs))
        if (!art.ready) return
        val shown = if (c.mode == CellMode.Pool) 0f else ease(c.vis)
        if (shown < .999f) {
            image(art.empty!!, c.x + cs / 2 - 12, c.y + cs / 2 - 12, 24f, 24f, 1 - shown)
        }
        val scene = art.scenes[c.index]
        if (c.mode == CellMode.Photo && c.vis > .001f) {
            image(scene, c.x, c.y, cs, cs, shown)
        } else if (c.mode == CellMode.Pool) {
            drawPool(s, c, scene)
        }
        if (c.wet > .01f && c.mode == CellMode.Photo) {
            drawRect(
                CloudSteamScreenColors.Water.copy(alpha = s.waterAlpha(c)),
                Offset(c.x, c.y),
                Size(cs, cs),
            )
            translate(c.x, c.y) { drawRect(sheen(cs), size = Size(cs, cs), alpha = c.wet) }
        }
        if (c.warm > .01f) {
            drawRect(
                CloudSteamScreenColors.Warm.copy(alpha = .2f * c.warm),
                Offset(c.x, c.y),
                Size(cs, cs),
            )
            drawRect(
                CloudSteamScreenColors.WarmLift.copy(alpha = .1f * c.warm),
                Offset(c.x, c.y),
                Size(cs, cs),
            )
        }
        if (c.tickA > .01f) {
            val e = ease(c.tickA)
            val ts = 24 * (.6f + .4f * e)
            image(art.tick!!, c.x + cs - 13 - ts / 2, c.y + cs - 12 - ts / 2, ts, ts, e)
        }
    }

    private fun DrawScope.drawPool(s: CloudSteamState, c: SteamCell, scene: ImageBitmap) {
        val cs = s.cellSize
        val shape = pools[c.index]
        var reach = 0f
        for (p in c.puddles) reach += p.r
        if (
            shape.puddles != c.puddles.size ||
                shape.reach != reach ||
                shape.fill != c.fill ||
                shape.cell != cs
        ) {
            shape.path.reset()
            for (p in c.puddles) {
                val r = p.r * cs
                if (r < .5f) continue
                oval.reset()
                oval.addOval(Rect(-r * 1.05f, -r * .95f, r * 1.05f, r * .95f))
                matrix.reset()
                matrix.translate(p.x * cs, p.y * cs)
                matrix.rotateZ(p.seed * 180f / PI.toFloat())
                oval.transform(matrix)
                shape.path.addPath(oval)
            }
            if (c.fill > 0f) {
                val r = c.fill * cs * .78f
                val m = cs / 2
                shape.path.addOval(Rect(m - r, m - r, m + r, m + r))
            }
            shape.puddles = c.puddles.size
            shape.reach = reach
            shape.fill = c.fill
            shape.cell = cs
        }
        translate(c.x, c.y) {
            clipPath(shape.path) {
                image(scene, 0f, 0f, cs, cs, 1f)
                drawRect(
                    CloudSteamScreenColors.Water.copy(alpha = s.waterAlpha(c)),
                    size = Size(cs, cs),
                )
                drawRect(sheen(cs), size = Size(cs, cs), alpha = c.wet)
            }
        }
        for (p in c.puddles) {
            val a = .3f * (1 - (p.t / .8f).coerceIn(0f, 1f))
            val r = p.r * cs
            if (a < .02f || r < 2f) continue
            val gx = c.x + p.x * cs - r * .35f
            val gy = c.y + p.y * cs - r * .4f
            rotateRad(-.6f, pivot = Offset(gx, gy)) {
                drawOval(
                    Color.White.copy(alpha = a),
                    Offset(gx - r * .28f, gy - r * .14f),
                    Size(r * .56f, r * .28f),
                )
            }
        }
    }

    private fun sheen(size: Float): Brush {
        if (size != sheenSize) {
            sheen =
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0f),
                    .42f to Color.White.copy(alpha = .28f),
                    .5f to Color.White.copy(alpha = .05f),
                    1f to Color.White.copy(alpha = 0f),
                    start = Offset.Zero,
                    end = Offset(size, size),
                )
            sheenSize = size
        }
        return sheen!!
    }

    private fun bodyBrush(top: Color, bottom: Color, y0: Float, y1: Float): Brush {
        if (top != bodyTop || bottom != bodyBottom || y0 != bodyY0 || y1 != bodyY1) {
            body = Brush.verticalGradient(listOf(top, bottom), y0, y1)
            bodyTop = top
            bodyBottom = bottom
            bodyY0 = y0
            bodyY1 = y1
        }
        return body!!
    }

    private fun lightBrush(dark: Boolean, y0: Float, y1: Float): Brush {
        if (light == null || dark != lightDark || y0 != lightY0 || y1 != lightY1) {
            light =
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (dark) .14f else .5f),
                        Color.White.copy(alpha = 0f),
                    ),
                    y0,
                    y1,
                )
            lightDark = dark
            lightY0 = y0
            lightY1 = y1
        }
        return light!!
    }

    private fun DrawScope.drawSteam(s: CloudSteamState, art: CloudSteamArtwork, dark: Boolean) {
        val base = if (dark) .16f else .2f
        drawIntoCanvas { canvas ->
            for (p in s.wisps) {
                if (p.a < .01f) continue
                val v = hypot(p.vx, p.vy).takeIf { it > 0f } ?: 1f
                val ux = p.vx / v
                val uy = p.vy / v
                val st = 1 + min(.9f, v / 220)
                val sprite = art.sprites.getOrNull(p.sprite) ?: continue
                for (f in TrailF) {
                    p.behind((1 - f) * 15, at)
                    val r = p.r * (1.5f - .5f * f)
                    paint.alpha = (p.a * base * 1.15f * (.45f + .55f * f)).coerceIn(0f, 1f)
                    val a = ux * st
                    val b = uy * st
                    val cc = -uy
                    val d = ux
                    val k = 2 * r / sprite.width
                    matrix.reset()
                    matrix.values[Matrix.ScaleX] = a * k
                    matrix.values[Matrix.SkewY] = b * k
                    matrix.values[Matrix.SkewX] = cc * k
                    matrix.values[Matrix.ScaleY] = d * k
                    matrix.values[Matrix.TranslateX] = at[0] - (a + cc) * r
                    matrix.values[Matrix.TranslateY] = at[1] - (b + d) * r
                    canvas.save()
                    canvas.concat(matrix)
                    canvas.drawImage(sprite, Offset.Zero, paint)
                    canvas.restore()
                }
            }
        }
        paint.alpha = 1f
    }

    private fun DrawScope.drawCloud(
        s: CloudSteamState,
        art: CloudSteamArtwork,
        colors: CloudSteamScreenColors,
        dark: Boolean,
        badge: (Int) -> TextLayoutResult,
    ) {
        s.updateShape()
        val sp = ease(s.spread)
        val dk = ease(s.dark)
        val top = lerp(colors.cloudTop, colors.rainTop, dk)
        val bottom = lerp(colors.cloudBottom, colors.rainBottom, dk)
        val rx = s.rect[0]
        val ry = s.rect[1]
        val rw = s.rect[2]
        val rh = s.rect[3]
        if (!s.circles.contentEquals(cloudCircles) || !s.rect.contentEquals(cloudRect)) {
            cloud.reset()
            var top = Float.MAX_VALUE
            for (i in 0 until CloudSteamState.BandPuffs) {
                val x = s.circles[i * 3]
                val y = s.circles[i * 3 + 1]
                val r = s.circles[i * 3 + 2]
                cloud.addOval(Rect(x - r, y - r, x + r, y + r))
                top = min(top, y - r)
            }
            cloud.addRoundRect(RoundRect(rx, ry, rx + rw, ry + rh, CornerRadius(rh / 2)))
            s.circles.copyInto(cloudCircles)
            s.rect.copyInto(cloudRect)
            cloudTop = top
        }
        val y0 = cloudTop
        val y1 = ry + rh
        // A soft shadow from two offset fills, no blur.
        val shade =
            if (dark) colors.cloudShadow.copy(alpha = .18f)
            else colors.cloudShadow.copy(alpha = .05f + .05f * sp)
        translate(0f, 2 + 3 * sp) { drawPath(cloud, shade) }
        translate(0f, 4 + 5 * sp) { drawPath(cloud, shade) }
        drawPath(cloud, bodyBrush(top, bottom, y0, y1))
        if (s.tint > .01f && s.tints.isNotEmpty()) {
            clipPath(cloud) {
                val cx = rx + rw / 2
                val cy = (y0 + y1) / 2
                val span = rw / 2
                val spanY = (y1 - y0) / 2
                val time = (s.ambientMs / 2600.0).toFloat()
                for (b in s.tints) {
                    val sprite = art.sprites.getOrNull(b.sprite) ?: continue
                    val i = b.id
                    val a = time + i * 2.39f
                    val x = cx + cos(a) * span * .55f * (.5f + .5f * sin(i * 1.3f))
                    val y = cy + sin(a * 1.3f) * spanY * .45f
                    val rad = max(span * .7f, 12f)
                    val alpha = .55f * s.tint * ease(b.a) * (1 - .6f * dk) * (if (dark) .7f else 1f)
                    image(sprite, x - rad, y - rad, rad * 2, rad * 2, alpha)
                }
            }
        }
        // A thin outline while it is just an icon, so it reads as a button.
        if (sp < 1f) {
            drawPath(
                cloud,
                colors.muted.copy(alpha = if (dark) .55f else .45f),
                alpha = 1 - sp,
                style = OutlineStroke,
            )
        }
        drawPath(cloud, lightBrush(dark, y0, y0 + (y1 - y0) * .5f))
        if (sp >= .2f) return
        val a = 1 - sp * 5
        val k = s.shapeK
        val x = s.cloudX
        val y = s.cloudY + s.pull * .55f
        if (s.checkA > .01f) {
            val e = ease(s.checkA)
            check.reset()
            check.moveTo(x - 5 * k, y + 1 * k)
            check.lineTo(x - 1.5f * k, y + 4.5f * k)
            check.lineTo(x + 5.5f * k, y - 3 * k)
            checkMeasure.setPath(check, false)
            checkPart.reset()
            checkMeasure.getSegment(0f, checkMeasure.length * e, checkPart, true)
            drawPath(checkPart, colors.check, alpha = a * min(1f, e * 3), style = CheckStroke)
        }
        if (s.badgeA > .01f) {
            val e = ease(s.badgeA)
            val bx = x + CloudSteamState.CloudSize * .5f * k
            val by = s.cloudY - CloudSteamState.CloudSize * .4f + s.pull * .55f
            val text = badge(s.badgeN)
            val tw = max(16f, text.size.width + 9f)
            scale(.4f + .6f * e, .4f + .6f * e, pivot = Offset(bx, by)) {
                val corner = Offset(bx - tw / 2, by - 8)
                val size = Size(tw, 16f)
                drawRoundRect(colors.badge, corner, size, CornerRadius(8f), alpha = a * e)
                drawRoundRect(
                    colors.background,
                    corner,
                    size,
                    CornerRadius(8f),
                    style = BadgeStroke,
                    alpha = a * e,
                )
                drawText(
                    text,
                    topLeft = Offset(bx - text.size.width / 2f, by + .5f - text.size.height / 2f),
                    alpha = a * e,
                )
            }
        }
    }

    // An image drawn into a fractional rectangle, which drawImage's whole-pixel destination can't.
    private fun DrawScope.image(
        image: ImageBitmap,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        alpha: Float,
    ) {
        if (alpha <= 0f) return
        translate(x, y) {
            scale(w / image.width, h / image.height, pivot = Offset.Zero) {
                drawImage(image, alpha = alpha.coerceIn(0f, 1f))
            }
        }
    }

    private companion object {
        val TrailF = floatArrayOf(0f, 2f / 3f, 1f)
        val RingStroke = Stroke(1f)
        val OutlineStroke = Stroke(1.3f)
        val BadgeStroke = Stroke(2f)
        val CheckStroke = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
}
