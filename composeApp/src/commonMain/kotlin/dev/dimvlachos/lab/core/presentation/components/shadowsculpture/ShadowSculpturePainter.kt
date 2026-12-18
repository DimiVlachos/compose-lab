package dev.dimvlachos.lab.core.presentation.components.shadowsculpture

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.BarH
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.BarW
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.Cam
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.LZ
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.shadowOf
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.lerp
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureTimeline.smooth
import dev.dimvlachos.lab.core.presentation.ui.ShadowSculptureScreenColors
import dev.dimvlachos.lab.core.presentation.ui.ShadowSculptureScreenColors.Companion as Art
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class SculptureLayers(
    val room: GraphicsLayer,
    val home: GraphicsLayer,
    val words: GraphicsLayer,
) {
    val pieces = HashMap<PieceKind, GraphicsLayer>()
}

internal class ShadowSculpturePainter {
    private val clip = Path()
    private val quad = Path()
    private val bodies = HashMap<PieceKind, Path>()
    private val shadows = HashMap<PieceKind, Path>()
    private var shapesFor: ShadowSculptureScene? = null
    private var poolRadius = 0f
    private var pool: Brush = SolidColor(Color.Transparent)
    private var glowRadius = 0f
    private var glow: Brush = SolidColor(Color.Transparent)
    private var roomFor: Any? = null
    private var homeFor: Any? = null
    private var wordsFor: Any? = null
    private var homeText: ShadowSculptureText? = null
    private var wordsColors: ShadowSculptureScreenColors? = null
    private var wordsText: ShadowSculptureText? = null
    private val layerPaint = Paint()

    fun DrawScope.drawLaunch(
        scene: ShadowSculptureScene,
        tau: Float,
        lampOffset: Offset,
        colors: ShadowSculptureScreenColors,
        layers: SculptureLayers,
        text: ShadowSculptureText,
        measurer: TextMeasurer,
        crossfade: Float = 0f,
        crossfadeTo: Float = tau,
        heldFade: Float = 0f,
        heldFadeTo: Float = tau,
    ) {
        val d = density
        shapes(scene)
        val roomKey = scene
        if (roomFor != roomKey) {
            roomFor = roomKey
            layers.room.record(Density(d, fontScale), LayoutDirection.Ltr, pxSize(scene, d)) {
                withTransform({ scale(d, d, Offset.Zero) }) { drawRoom(scene) }
            }
        }
        if (homeFor !== scene || homeText !== text) {
            homeFor = scene
            homeText = text
            layers.home.record(Density(d, fontScale), LayoutDirection.Ltr, pxSize(scene, d)) {
                withTransform({ scale(d, d, Offset.Zero) }) {
                    drawHome(scene, text.apps, measurer)
                }
            }
        }
        if (wordsFor !== scene || wordsColors !== colors || wordsText !== text) {
            wordsFor = scene
            wordsColors = colors
            wordsText = text
            layers.words.record(Density(d, fontScale), LayoutDirection.Ltr, pxSize(scene, d)) {
                withTransform({ scale(d, d, Offset.Zero) }) {
                    drawWords(scene, colors, text, measurer)
                }
            }
        }
        withTransform({ scale(d, d, Offset.Zero) }) {
            drawFrame(scene, tau, lampOffset, colors, layers, text, measurer)
            if (heldFade > 0f) {
                layer(Rect(0f, 0f, scene.width, scene.height), heldFade) {
                    drawFrame(scene, heldFadeTo, Offset.Zero, colors, layers, text, measurer)
                }
            }
            if (crossfade > 0f) {
                layer(Rect(0f, 0f, scene.width, scene.height), crossfade) {
                    drawFrame(scene, crossfadeTo, Offset.Zero, colors, layers, text, measurer)
                }
            }
        }
    }

    private fun DrawScope.drawFrame(
        scene: ShadowSculptureScene,
        tau: Float,
        lampOffset: Offset,
        colors: ShadowSculptureScreenColors,
        layers: SculptureLayers,
        text: ShadowSculptureText,
        measurer: TextMeasurer,
    ) {
        val ha = ShadowSculptureTimeline.home(tau)
        if (ha > 0f) drawWindow(scene, tau, lampOffset, colors, layers, ha)
        else drawScene(scene, tau, lampOffset, colors, layers)
        drawChrome(scene, tau, ha, colors, text.clock, measurer)
    }

    private fun pxSize(scene: ShadowSculptureScene, d: Float) =
        IntSize((scene.width * d).roundToInt(), (scene.height * d).roundToInt())

    // Rebuilt only when the screen's size changes: every frame reuses them.
    private fun shapes(scene: ShadowSculptureScene) {
        if (shapesFor === scene) return
        shapesFor = scene
        for (p in scene.pieces) {
            bodies[p.kind] = outline(p, p.h)
            shadows[p.kind] = outline(p, p.shadowHeight)
        }
        poolRadius = 2.25f * scene.focal / Cam.z
        pool =
            Brush.radialGradient(
                0f to Art.PoolCore,
                .35f to Art.PoolWarm,
                .7f to Art.PoolEdge,
                1f to Art.PoolOut,
                center = Offset.Zero,
                radius = poolRadius,
            )
        glowRadius = 70f * scene.lampScale / 120f + 20f
        glow =
            Brush.radialGradient(
                0f to Art.Glow,
                1f to Art.GlowOut,
                center = Offset.Zero,
                radius = glowRadius,
            )
    }

    private fun outline(p: ShadowPiece, h: Float): Path {
        val w = p.w
        val path = Path()
        if (p.kind == PieceKind.AvatarA || p.kind == PieceKind.AvatarB) {
            path.addOval(Rect(-w / 2f, -w / 2f, w / 2f, w / 2f))
        } else {
            val r = min(p.corner, min(w, h) / 2f)
            path.addRoundRect(RoundRect(-w / 2f, -h / 2f, w / 2f, h / 2f, CornerRadius(r)))
        }
        return path
    }

    private fun DrawScope.drawPx(layer: GraphicsLayer) {
        val k = 1f / density
        withTransform({ scale(k, k, Offset.Zero) }) { drawLayer(layer) }
    }

    private fun DrawScope.drawWindow(
        scene: ShadowSculptureScene,
        tau: Float,
        lampOffset: Offset,
        colors: ShadowSculptureScreenColors,
        layers: SculptureLayers,
        ha: Float,
    ) {
        val m = ShadowSculptureTimeline.window(scene, tau)
        val icon = scene.icon.center
        withTransform({ scale(m.homeZoom, m.homeZoom, icon) }) { drawPx(layers.home) }
        if (1f - ha < .002f) return
        drawRect(Art.Dim.copy(alpha = m.dim), size = Size(scene.width, scene.height))
        val r = m.rect
        clip.reset()
        clip.addRoundRect(RoundRect(r, CornerRadius(m.corner)))
        clipPath(clip) {
            withTransform(
                {
                    translate(r.left, r.top)
                    scale(r.width / scene.width, r.height / scene.height, Offset.Zero)
                },
            ) {
                drawScene(scene, tau, lampOffset, colors, layers)
            }
            if (m.iconArt > 0f) {
                layer(r, m.iconArt) {
                    drawRect(Art.WindowFill, r.topLeft, r.size)
                    val sz = min(r.width, r.height)
                    drawIcon(
                        r.left + (r.width - sz) / 2f,
                        r.top + (r.height - sz) / 2f,
                        sz,
                    )
                }
            }
        }
    }

    private inline fun DrawScope.layer(bounds: Rect, alpha: Float, block: DrawScope.() -> Unit) {
        layerPaint.alpha = alpha
        drawIntoCanvas { it.saveLayer(bounds, layerPaint) }
        block()
        drawIntoCanvas { it.restore() }
    }

    private fun DrawScope.drawScene(
        scene: ShadowSculptureScene,
        tau: Float,
        lampOffset: Offset,
        colors: ShadowSculptureScreenColors,
        layers: SculptureLayers,
    ) {
        val w = scene.width
        val h = scene.height
        val ra = ShadowSculptureTimeline.room(tau)
        val li = ShadowSculptureTimeline.light(tau)
        val lamp = ShadowSculptureTimeline.lamp(tau, lampOffset)
        if (ra > 0f) {
            drawPx(layers.room)
            if (li > .002f) {
                // The light pool on its own layer, every shadow cut out of it: where shadows
                // overlap they union, and the gaps between them, the window, stay lit.
                layer(Rect(0f, 0f, w, h), li * ra) {
                    val aim = scene.aim(lamp)
                    val pq = scene.project(aim.pool.x, aim.pool.y, 0f)
                    val radius = poolRadius
                    withTransform({ translate(pq.x, pq.y) }) {
                        drawRect(pool, Offset(-radius, -radius), Size(2f * radius, 2f * radius))
                    }
                    for (p in scene.pieces) {
                        val s = shadowOf(p, lamp)
                        val q = scene.project(s.x, s.y, 0f)
                        val k = p.worldLength * p.depthK * q.scale / max(p.w, p.h)
                        withTransform(
                            {
                                translate(q.x, q.y)
                                rotate(-degrees(p.part.rot), Offset.Zero)
                                scale(k, k, Offset.Zero)
                                if (p.w < p.h) rotate(90f, Offset.Zero)
                            },
                        ) {
                            drawPath(
                                shadows.getValue(p.kind),
                                Color.Black,
                                blendMode = BlendMode.DstOut,
                            )
                        }
                    }
                    val base = scene.project(0f, 0f, 0f).y
                    drawRect(
                        Color.Black,
                        Offset(0f, base),
                        Size(w, h - base),
                        blendMode = BlendMode.DstOut,
                    )
                }
            }
        }
        if (ra < 1f) drawRect(colors.background.copy(alpha = 1f - ra), size = Size(w, h))
        val lit = .2f + .8f * li
        for (p in scene.byDepth) {
            val q = ShadowSculptureTimeline.pose(p, tau)
            withTransform(
                {
                    translate(q.x, q.y)
                    rotate(-degrees(q.rot), Offset.Zero)
                    scale(q.scale, q.scale, Offset.Zero)
                    if (p.w < p.h) rotate(90f, Offset.Zero)
                },
            ) {
                layers.pieces[p.kind]?.let { piece ->
                    withTransform({ translate(-p.w / 2f, -p.h / 2f) }) { drawPx(piece) }
                }
                val body = bodies.getValue(p.kind)
                val dark = (1f - lit) * .88f * ra * (1f - q.landed * .6f)
                if (dark > .01f) drawPath(body, Art.Shade.copy(alpha = dark))
                if (li > .01f && ra > .01f) drawPath(body, Art.Warm.copy(alpha = .1f * li * ra))
            }
        }
        if (ra > .01f) drawLamp(scene, lamp, ra, li, colors)
        val ta = ShadowSculptureTimeline.words(tau)
        if (ta > 0f) {
            layers.words.alpha = ta
            drawPx(layers.words)
        }
    }

    private fun DrawScope.drawLamp(
        scene: ShadowSculptureScene,
        lamp: Offset,
        ra: Float,
        li: Float,
        colors: ShadowSculptureScreenColors,
    ) {
        val lq = scene.project(lamp.x, lamp.y, LZ)
        val aim = scene.aim(lamp)
        // The prototype aims at a fixed depth of 1.9: its heap centre has no z.
        val cq = scene.project(aim.centre.x, aim.centre.y, 1.9f)
        val angle = atan2(cq.y - lq.y, cq.x - lq.x)
        val sc = lq.scale / 120f
        val fq = scene.project(lamp.x, 0f, LZ)
        drawLine(
            Art.Stand.copy(alpha = ra),
            Offset(lq.x, lq.y),
            Offset(fq.x, fq.y),
            strokeWidth = max(1.5f, 4f * sc),
        )
        val rx = 22f * sc + 6f
        val ry = 5f * sc + 2f
        drawOval(
            Art.Foot.copy(alpha = ra),
            Offset(fq.x - rx, fq.y - ry),
            Size(2 * rx, 2 * ry),
        )
        if (li > .01f) {
            withTransform({ translate(lq.x, lq.y) }) {
                drawCircle(glow, glowRadius, Offset.Zero, alpha = ra * li)
            }
        }
        val hs = (sc * .7f).coerceIn(.55f, 1.05f)
        withTransform(
            {
                translate(lq.x, lq.y)
                rotate(degrees(angle), Offset.Zero)
                scale(hs, hs, Offset.Zero)
            },
        ) {
            quad.reset()
            quad.moveTo(-8f, -7f)
            quad.lineTo(16f, -11f)
            quad.lineTo(16f, 11f)
            quad.lineTo(-8f, 7f)
            quad.close()
            drawPath(quad, Brass, alpha = ra)
            drawOval(Art.Lens, Offset(12f, -11f), Size(8f, 22f), alpha = ra)
            drawOval(Art.LensBack, Offset(-10.5f, -7f), Size(5f, 14f), alpha = ra)
            if (li < .99f)
                drawOval(
                    Art.LensOff,
                    Offset(12f, -11f),
                    Size(8f, 22f),
                    alpha = ra * (1f - li) * .75f,
                )
        }
    }

    private fun DrawScope.drawChrome(
        scene: ShadowSculptureScene,
        tau: Float,
        ha: Float,
        colors: ShadowSculptureScreenColors,
        clock: String,
        measurer: TextMeasurer,
    ) {
        val ra = ShadowSculptureTimeline.room(tau)
        val lt = if (colors === ShadowSculptureScreenColors.Dark) 1f else smooth(.3f, .7f, ra)
        val t = 1f - (1f - lt) * (1f - ha)
        val ink = mix(Art.StatusDark, Art.StatusLight, t)
        val w = scene.width
        val text =
            measurer.measure(clock, TextStyle(fontSize = 13.sp, fontWeight = FontWeight(650)))
        drawBaseline(text, 22f, 26f, ink)
        drawRoundRect(
            ink,
            Offset(w - 44f, 17f),
            Size(22f, 10f),
            CornerRadius(3f),
            style = Stroke(1.5f),
        )
        drawRect(ink, Offset(w - 42f, 19f), Size(14f, 6f))
        drawRoundRect(
            mix(Art.BarDark, Art.BarLight, t),
            Offset(w / 2f - BarW / 2f, scene.height - scene.barY),
            Size(BarW, BarH),
            CornerRadius(BarH / 2f),
        )
    }

    private fun DrawScope.drawBaseline(
        text: TextLayoutResult,
        x: Float,
        baseline: Float,
        color: Color,
        centred: Boolean = false,
    ) {
        val k = 1f / density
        val w = text.size.width * k
        val left = if (centred) x - w / 2f else x
        withTransform(
            {
                translate(left, baseline - text.firstBaseline * k)
                scale(k, k, Offset.Zero)
            },
        ) {
            drawText(text, color)
        }
    }

    fun DrawScope.drawWords(
        scene: ShadowSculptureScene,
        colors: ShadowSculptureScreenColors,
        text: ShadowSculptureText,
        measurer: TextMeasurer,
    ) {
        val t = scene.text
        val compact = scene.compact
        val title = measure(measurer, text.title, 25f, FontWeight.Bold, FontFamily.Serif)
        drawBaseline(title, 16f, t.top + 22f, colors.ink)
        drawBaseline(measure(measurer, text.greeting, 13f), 16f, t.top + 41f, colors.muted)
        if (!compact)
            drawBaseline(
                measure(measurer, text.thisWeek, 15.5f, FontWeight.Bold),
                16f,
                t.eventY - 12f,
                colors.ink,
            )
        drawBaseline(
            measure(measurer, text.fromNeighbors, 15.5f, FontWeight.Bold),
            16f,
            t.recentY - (if (compact) 9f else 12f),
            colors.ink,
        )
        val x0 = 16f + t.photo + 14f + t.avatar + 10f
        val name = measure(measurer, text.poster, 13.5f, FontWeight(650))
        drawBaseline(name, x0, t.recentY + 15f, colors.ink)
        val nameW = name.size.width / density
        drawBaseline(
            measure(measurer, text.posterPlace, 12f),
            x0 + nameW * 1.12f + 6f,
            t.recentY + 15f,
            colors.muted,
        )
        val bx = if (compact) x0 else 16f + t.photo + 14f
        val maxW = scene.width - 16f - bx - 64f
        val post =
            measure(
                measurer,
                if (compact) text.postShort else text.post,
                if (compact) 12.5f else 13.5f,
                lineHeight = if (compact) 16f else 18f,
                maxWidth = maxW,
            )
        drawBaseline(post, bx, t.recentY + (if (compact) 33f else 58f), colors.ink)
    }

    // The pieces and their words are fixed sizes, as the logo is cut from them, so the text keeps
    // its size whatever the font scale.
    private fun DrawScope.measure(
        measurer: TextMeasurer,
        text: String,
        size: Float,
        weight: FontWeight = FontWeight.Normal,
        family: FontFamily? = null,
        lineHeight: Float? = null,
        maxWidth: Float? = null,
    ): TextLayoutResult =
        measurer.measure(
            text,
            TextStyle(
                fontSize = size.sp,
                fontWeight = weight,
                fontFamily = family,
                lineHeight = lineHeight?.sp ?: TextUnit.Unspecified,
            ),
            constraints =
                if (maxWidth == null) Constraints()
                else Constraints(maxWidth = (maxWidth * density).toInt().coerceAtLeast(1)),
            density = Density(density, 1f),
        )

    fun DrawScope.drawRoom(scene: ShadowSculptureScene) {
        val w = scene.width
        val h = scene.height
        val base = scene.project(0f, 0f, 0f).y
        drawRect(
            Brush.verticalGradient(
                0f to Art.WallTop,
                1f to Art.WallFoot,
                endY = base,
            ),
            size = Size(w, base),
        )
        drawRect(
            Brush.verticalGradient(
                0f to Art.FloorNear,
                1f to Art.FloorFar,
                startY = base,
                endY = h,
            ),
            Offset(0f, base),
            Size(w, h - base),
        )
        drawRect(Art.Skirting, Offset(0f, base), Size(w, 1.5f))
        for (i in -8..8) {
            val a = scene.project(i * .5f, 0f, 0f)
            val b = scene.project(i * .5f, 0f, Cam.z - .6f)
            drawLine(Art.Board, Offset(a.x, a.y), Offset(b.x, b.y), 1f)
        }
        var seed = 7L
        fun r(): Float {
            seed = seed * 16807L % 2147483647L
            return (seed / 2147483647.0).toFloat()
        }
        repeat(1400) {
            val c = if (r() < .5f) Art.GrainLight else Art.GrainDark
            drawRect(c, Offset(r() * w, r() * base), Size(1.2f, 1.2f))
        }
        val pl = scene.plinth
        val a = scene.project(pl.x0, pl.top, pl.z1)
        val b = scene.project(pl.x1, pl.top, pl.z1)
        val c = scene.project(pl.x1, pl.top, pl.z0)
        val dd = scene.project(pl.x0, pl.top, pl.z0)
        val a0 = scene.project(pl.x0, 0f, pl.z1)
        val top = Path()
        top.moveTo(dd.x, dd.y)
        top.lineTo(c.x, c.y)
        top.lineTo(b.x, b.y)
        top.lineTo(a.x, a.y)
        top.close()
        drawPath(top, Art.PlinthTop)
        drawRect(
            Brush.verticalGradient(
                0f to Art.PlinthFront,
                1f to Art.PlinthFoot,
                startY = a.y,
                endY = a0.y,
            ),
            Offset(a.x, a.y),
            Size(b.x - a.x, a0.y - a.y),
        )
        drawRect(Art.PlinthEdge, Offset(a.x, a.y), Size(b.x - a.x, 1f))
        for (p in scene.pieces) {
            val from = scene.project(p.world.x, p.world.y, p.z)
            val to = scene.project(p.world.x + (if (p.world.x > 0f) -.03f else .03f), pl.top, p.z)
            drawLine(Art.Wire, Offset(from.x, from.y), Offset(to.x, to.y), .8f)
        }
    }

    fun DrawScope.drawHome(
        scene: ShadowSculptureScene,
        apps: List<String>,
        measurer: TextMeasurer,
    ) {
        val w = scene.width
        val h = scene.height
        drawRect(
            Brush.verticalGradient(
                0f to Art.SkyTop,
                .55f to Art.SkyMid,
                .82f to Art.SkyLow,
                1f to Art.SkyFoot,
                endY = h,
            ),
            size = Size(w, h),
        )
        val hills = Path()
        hills.moveTo(0f, h * .86f)
        hills.quadraticTo(w * .3f, h * .78f, w * .62f, h * .85f)
        hills.quadraticTo(w * .85f, h * .9f, w, h * .84f)
        hills.lineTo(w, h)
        hills.lineTo(0f, h)
        hills.close()
        drawPath(hills, Art.Hills)
        val tiles =
            listOf(
                Art.Weather,
                Art.Notes,
                Art.Camera,
                Art.Photos,
                Art.Clock,
                null,
                Art.Maps,
                Art.Music,
            )
        val size = min(62f, (w - 48f) / 4f - 18f)
        val gap = (w - 4 * size) / 5f
        tiles.forEachIndexed { i, tile ->
            val x = gap + (i % 4) * (size + gap)
            val y = 76f + (i / 4) * (size + 34f)
            val round = Path()
            round.addRoundRect(RoundRect(x, y, x + size, y + size, CornerRadius(size * .24f)))
            clipPath(round) {
                if (tile != null) {
                    drawRect(tile, Offset(x, y), Size(size, size))
                    drawRect(Art.Sheen, Offset(x, y), Size(size, size * .45f))
                } else {
                    drawIcon(x, y, size)
                }
            }
            val label = apps.getOrNull(i) ?: return@forEachIndexed
            drawBaseline(
                measure(measurer, label, 11.5f, FontWeight.Medium),
                x + size / 2f,
                y + size + 15f,
                Art.Label,
                centred = true,
            )
        }
    }

    fun DrawScope.drawIcon(x: Float, y: Float, s: Float) {
        withTransform(
            {
                translate(x, y)
                scale(s, s, Offset.Zero)
            },
        ) {
            drawUnitIcon()
        }
    }

    private fun DrawScope.drawUnitIcon() {
        drawRect(IconFill, size = Size(1f, 1f))
        drawRect(IconGlow, size = Size(1f, 1f))
        val u = .26f
        val cx = .5f
        val by = .8f
        quad.reset()
        quad.moveTo(cx - 1.05f * u, by - 1.03f * u)
        quad.lineTo(cx, by - 1.95f * u)
        quad.lineTo(cx + 1.05f * u, by - 1.03f * u)
        quad.lineTo(cx + .81f * u, by - 1.03f * u)
        quad.lineTo(cx + .81f * u, by)
        quad.lineTo(cx - .81f * u, by)
        quad.lineTo(cx - .81f * u, by - 1.03f * u)
        quad.close()
        drawPath(quad, Art.IconHouse)
        drawRect(
            Art.IconHouse,
            Offset(cx + .44f * u, by - 1.95f * u),
            Size(.25f * u, .5f * u),
        )
        drawRect(
            Art.IconWindow,
            Offset(cx - .23f * u, by - .85f * u),
            Size(.46f * u, .39f * u),
        )
    }

    private companion object {
        val Brass =
            Brush.verticalGradient(
                0f to Art.BrassLight,
                .5f to Art.Brass,
                1f to Art.BrassDeep,
                startY = -11f,
                endY = 11f,
            )
        val IconFill = Brush.verticalGradient(0f to Art.IconTop, 1f to Art.IconFoot, endY = 1f)
        val IconGlow =
            Brush.radialGradient(
                0f to Art.IconGlow,
                1f to Art.IconGlowOut,
                center = Offset(.5f, .5f),
                radius = .6f,
            )

        fun degrees(radians: Float): Float = radians * 180f / PI.toFloat()

        // As the prototype mixes them: each channel straight, not in a perceptual space.
        fun mix(a: Color, b: Color, t: Float): Color =
            Color(
                red = lerp(a.red, b.red, t),
                green = lerp(a.green, b.green, t),
                blue = lerp(a.blue, b.blue, t),
                alpha = lerp(a.alpha, b.alpha, t),
            )
    }
}
