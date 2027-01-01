package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.drawText
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.components.singingglasses.drawTriangles
import dev.dimvlachos.lab.core.presentation.components.singingglasses.smoothShader
import dev.dimvlachos.lab.core.presentation.ui.ButterMeltColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.TimeSource

private const val PanPictureWidth = 424f
private const val PanPictureHeight = 194f
// As far in from each end of the pan's picture as its corners reach, in dp.
private const val PanEnd = 86f
private const val PanTop = 92f
private const val LoggedFrames = 120
private const val Flat = .001f
private val AnyName = ButterName(100f, 0f, 0f, 100f, 24f, 100, 24, 100, 24)

internal class ButterKit(
    val colors: ButterMeltColors,
    val texts: ButterTexts,
    val art: ButterArt?,
    val pan: ImageBitmap?,
    val rowArt: (ButterRow) -> ButterRowArt?,
)

// The pan's picture cut in three across, so its ends keep their shape at any width.
internal class ButterPanSlices {
    val positions = FloatArray(16)
    val picture = FloatArray(16)
    val colours = IntArray(8)

    fun set(
        left: Float,
        top: Float,
        width: Float,
        alpha: Float,
        pictureWidth: Int,
        pictureHeight: Int,
    ) {
        val scale = pictureWidth / PanPictureWidth
        val end = min(PanEnd, width / 2)
        val colour = butterColour(1f, 1f, 1f, alpha)
        for (i in 0 until 4) {
            val x =
                when (i) {
                    0 -> left
                    1 -> left + end
                    2 -> left + width - end
                    else -> left + width
                }
            val u =
                when (i) {
                    0 -> 0f
                    1 -> end * scale
                    2 -> pictureWidth - end * scale
                    else -> pictureWidth.toFloat()
                }
            for (row in 0 until 2) {
                val k = row * 4 + i
                positions[k * 2] = x
                positions[k * 2 + 1] = top + row * PanPictureHeight
                picture[k * 2] = u
                picture[k * 2 + 1] = (row * pictureHeight).toFloat()
                colours[k] = colour
            }
        }
    }

    companion object {
        val Indices = shortArrayOf(0, 1, 4, 1, 5, 4, 1, 2, 5, 2, 6, 5, 2, 3, 6, 3, 7, 6)
    }
}

internal class ButterPainter {
    private val shape = ButterShape()
    private val mesh = ButterMesh()
    private val pool = ButterPool()
    private val shade = ButterShade()
    private val slices = ButterPanSlices()

    private val plain = Paint().apply { color = Color.White }
    private val added =
        Paint().apply {
            color = Color.White
            blendMode = BlendMode.Plus
        }
    private val dent = Paint()
    private val sharp = Paint()
    private val soft = Paint()
    private val small = Paint()

    private var art: ButterArt? = null
    private lateinit var tiles: ArtPaints
    private var pan: ImageBitmap? = null
    private val panPaint = Paint()
    private var colors: ButterMeltColors? = null
    private lateinit var tone: ButterTone

    var warmed = false
        private set

    private var frames = 0
    private var spent = 0.0
    private var slowest = 0.0

    private class ArtPaints(art: ButterArt) {
        private fun paint(shader: Shader, add: Boolean = false) =
            Paint().also {
                it.shader = shader
                if (add) it.blendMode = BlendMode.Plus
            }

        val grain = paint(butterTile(art.grain))
        val lumps = paint(butterTile(art.lumps))
        val hot = paint(butterTile(art.hot))
        val cooled = paint(butterTile(art.cooled))
        val glint = paint(butterTile(art.glint), add = true)
        val wetLight = paint(smoothShader(art.wetLight), add = true)
        val poolLight = paint(smoothShader(art.poolLight), add = true)
        val bubble = paint(smoothShader(art.bubble))

        val all = listOf(grain, lumps, hot, cooled, glint, wetLight, poolLight, bubble)
    }

    fun DrawScope.draw(state: ButterMeltState, kit: ButterKit) {
        // Read so that a change redraws.
        state.frame
        val layout = state.layout ?: return
        val started = TimeSource.Monotonic.markNow()
        prepare(kit)
        drawRect(kit.colors.ground)
        header(state, layout, kit)
        rows(state, layout, kit)
        if (state.panShows) pan(state, layout)
        bodies(state, layout, kit)
        if (state.undoShows) undo(state, layout, kit)
        val butter = kit.art
        if (!warmed && butter != null && state.bodies.isEmpty()) {
            warm(state, layout, butter.noise)
        }
        if (state.bodies.isNotEmpty()) timed(started.elapsedNow().inWholeMicroseconds / 1000.0)
    }

    fun flush() {
        if (frames == 0) return
        val mean = (spent / frames * 100).roundToInt() / 100.0
        val worst = (slowest * 100).roundToInt() / 100.0
        Logger.withTag("ButterMelt").d { "draw $mean ms mean, $worst ms max" }
        frames = 0
        spent = 0.0
        slowest = 0.0
    }

    private fun timed(milliseconds: Double) {
        frames++
        spent += milliseconds
        if (milliseconds > slowest) slowest = milliseconds
        if (frames == LoggedFrames) flush()
    }

    private fun prepare(kit: ButterKit) {
        if (kit.art !== art) {
            art = kit.art
            kit.art?.let { tiles = ArtPaints(it) }
            warmed = false
        }
        if (kit.pan !== pan) {
            pan = kit.pan
            panPaint.shader = kit.pan?.let { smoothShader(it) }
        }
        if (kit.colors !== colors) {
            colors = kit.colors
            val ground = kit.colors.ground
            val ink = kit.colors.ink
            tone =
                ButterTone(
                    floatArrayOf(ground.red, ground.green, ground.blue),
                    floatArrayOf(ink.red, ink.green, ink.blue),
                    kit.colors.warm,
                )
        }
    }

    // The first swipe would otherwise pay for the first run of the geometry and for building the
    // GPU programs, so both are done at rest, with triangles that are wholly transparent.
    private fun DrawScope.warm(state: ButterMeltState, layout: ButterLayout, noise: ButterNoise) {
        warmed = true
        val body = ButterBody(state.rows.first())
        body.f = 1f
        body.m = .3f
        val top = state.rowTop(body.row)
        shape.set(body, layout, top, state.panY, state.time, 0f, AnyName, false)
        mesh.set(shape, noise, tone)
        pool.set(shape, noise)
        shade.set(shape)
        val corners = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f)
        val clear = IntArray(3)
        val indices = shortArrayOf(0, 1, 2)
        drawIntoCanvas { canvas ->
            for (paint in listOf(plain, added)) {
                drawTriangles(canvas, corners, null, clear, 3, indices, 3, paint)
            }
            for (paint in tiles.all) {
                drawTriangles(canvas, corners, corners, clear, 3, indices, 3, paint)
            }
        }
    }

    private fun DrawScope.header(state: ButterMeltState, layout: ButterLayout, kit: ButterKit) {
        val d = layout.density
        val side = (22 * d).roundToInt().toFloat()
        val top = (butterHeadTop(layout.wide) * d).roundToInt().toFloat()
        val title = kit.texts.title
        drawText(title, topLeft = Offset(side, top))
        val count = kit.texts.counts[state.savedCount]
        drawText(
            count,
            topLeft =
                Offset(
                    (layout.listWidth * d).roundToInt() - side - count.size.width,
                    top + (title.firstBaseline - count.firstBaseline).roundToInt(),
                ),
        )
    }

    private fun DrawScope.rows(state: ButterMeltState, layout: ButterLayout, kit: ButterKit) {
        val d = layout.density
        val left = (layout.rowLeft * d).roundToInt()
        val below = (layout.listTop * d).roundToInt()
        clipRect(top = below.toFloat()) {
            for (row in state.rows) {
                if (row.gone || state.isHeld(row)) continue
                val top = (state.rowTop(row) * d).roundToInt()
                if (top >= size.height || top + layout.rowHeight * d < below) continue
                row(layout, kit, row, left, top)
            }
        }
    }

    private fun DrawScope.row(
        layout: ButterLayout,
        kit: ButterKit,
        row: ButterRow,
        left: Int,
        top: Int,
    ) {
        val text = kit.texts.rows[row.index]
        val places = ButterPlaces(layout, text)
        fun at(x: Int, y: Int) = Offset((left + x).toFloat(), (top + y).toFloat())
        drawText(text.name, topLeft = at(places.nameX, places.nameY))
        drawText(text.from, topLeft = at(places.fromX, places.fromY))
        drawText(text.time, topLeft = at(places.timeX, places.timeY))
        drawRect(
            kit.colors.line,
            at(places.inset, 0),
            Size((places.width - 2 * places.inset).toFloat(), places.line.toFloat()),
        )
    }

    private fun DrawScope.pan(state: ButterMeltState, layout: ButterLayout) {
        val picture = pan ?: return
        slices.set(
            layout.panLeft - PanEdge,
            state.panY - PanTop,
            layout.panWidth + 2 * PanEdge,
            state.panAlpha,
            picture.width,
            picture.height,
        )
        drawIntoCanvas { canvas ->
            canvas.save()
            canvas.scale(layout.density, layout.density)
            drawTriangles(
                canvas,
                slices.positions,
                slices.picture,
                slices.colours,
                slices.colours.size,
                ButterPanSlices.Indices,
                ButterPanSlices.Indices.size,
                panPaint,
            )
            canvas.restore()
        }
    }

    private fun order(body: ButterBody) =
        when (body.phase) {
            ButterPhase.Film,
            ButterPhase.Rushed -> 0
            ButterPhase.Melting -> 1
            ButterPhase.Falling -> 2
            ButterPhase.Returning -> 3
            ButterPhase.Back -> 4
            ButterPhase.Drag -> 5
        }

    private fun DrawScope.bodies(state: ButterMeltState, layout: ButterLayout, kit: ButterKit) {
        for (layer in 0..5) {
            for (body in state.bodies) {
                if (order(body) == layer) body(state, layout, kit, body)
            }
        }
    }

    private fun DrawScope.body(
        state: ButterMeltState,
        layout: ButterLayout,
        kit: ButterKit,
        body: ButterBody,
    ) {
        val d = layout.density
        val butter = kit.art
        val pictures = if (butter == null) null else kit.rowArt(body.row)
        // The raster rounds a fine mesh's shared edges by a few levels, so a pat that is still flat
        // is drawn as the row itself and the swap shows nothing.
        val off =
            max(
                abs(state.centreX(body) - layout.rowCentre - body.dx),
                abs(state.centreY(body) - state.rowTop(body.row) - layout.rowHeight / 2),
            )
        val flat = butterMatter(body.dx, body.f) < Flat && off * d < .5f
        // A row that has hardly left its place stays under the header as it was.
        val under = layout.listTop * (1 - butterSmooth(0f, .15f, body.f))
        clipRect(top = (under * d).roundToInt().toFloat()) {
            if (butter == null || pictures == null || flat) {
                if (body.holdsRow) {
                    translate(left = body.dx * d) {
                        val left = (layout.rowLeft * d).roundToInt()
                        val top = (state.rowTop(body.row) * d).roundToInt()
                        row(layout, kit, body.row, left, top)
                    }
                }
                return@clipRect
            }
            shape.set(
                body,
                layout,
                state.rowTop(body.row),
                state.panY,
                state.time,
                state.cool,
                pictures.name,
                state.reducedMotion,
            )
            drawIntoCanvas { canvas ->
                canvas.save()
                canvas.scale(d, d)
                butter(canvas, butter.noise, pictures)
                canvas.restore()
            }
        }
    }

    private fun butter(canvas: Canvas, noise: ButterNoise, pictures: ButterRowArt) {
        if (shape.live) mesh.set(shape, noise, tone)
        val pooled = shape.poolShows > 0
        if (pooled) {
            pool.set(shape, noise)
            pool(canvas)
        }
        if (shape.live) {
            shade.set(shape)
            shade(canvas)
        }
        if (pooled && pool.bubbles > 0) {
            drawTriangles(
                canvas,
                pool.bubblePositions,
                pool.bubbleUv,
                pool.bubbleColours,
                pool.bubbleColours.size,
                ButterPool.Bubbles,
                ButterPool.Bubbles.size,
                tiles.bubble,
            )
        }
        if (shape.live) pat(canvas, pictures)
    }

    private fun sheet(
        canvas: Canvas,
        positions: FloatArray,
        picture: FloatArray?,
        colours: IntArray,
        indices: ShortArray,
        paint: Paint,
    ) =
        drawTriangles(
            canvas,
            positions,
            picture,
            colours,
            colours.size,
            indices,
            indices.size,
            paint,
        )

    private fun pool(canvas: Canvas) {
        val sheet = ButterPool.Sheet
        sheet(canvas, pool.positions, pool.tileUv, pool.hot, sheet, tiles.hot)
        if (pool.cooledShows) {
            sheet(canvas, pool.positions, pool.tileUv, pool.cooled, sheet, tiles.cooled)
        }
        sheet(canvas, pool.positions, pool.capUv, pool.gloss, sheet, tiles.poolLight)
        sheet(canvas, pool.rimPositions, null, pool.rim, ButterPool.Rim, added)
        sheet(canvas, pool.positions, pool.tileUv, pool.glints, sheet, tiles.glint)
    }

    private fun shade(canvas: Canvas) {
        if (shade.shadowShows) {
            sheet(canvas, shade.shadow, null, shade.shadowColours, ButterShade.Rings, plain)
            sheet(canvas, shade.core, null, shade.coreColours, ButterShade.Fan, plain)
        }
        if (shade.onPanShows) {
            sheet(canvas, shade.contact, null, shade.contactColours, ButterShade.Rings, plain)
            sheet(canvas, shade.glow, null, shade.glowColours, ButterShade.Rings, added)
        }
    }

    private fun pat(canvas: Canvas, pictures: ButterRowArt) {
        val at = mesh.positions
        val top = ButterMesh.Top
        dent.shader = pictures.dent
        sharp.shader = pictures.ink
        soft.shader = pictures.soft
        small.shader = pictures.small
        sheet(canvas, at, null, mesh.base, ButterMesh.All, plain)
        if (mesh.grainShows) sheet(canvas, at, mesh.grainUv, mesh.grain, top, tiles.grain)
        if (mesh.lumpsShow) {
            sheet(canvas, at, mesh.lumpUv, mesh.lumps, ButterMesh.Lumps, tiles.lumps)
        }
        if (mesh.dentShows) sheet(canvas, at, mesh.inkUv, mesh.dent, top, dent)
        if (mesh.sharpShows) sheet(canvas, at, mesh.inkUv, mesh.sharp, top, sharp)
        if (mesh.softShows) sheet(canvas, at, mesh.inkUv, mesh.soft, top, soft)
        if (mesh.smallShows) sheet(canvas, at, mesh.smallUv, mesh.small, top, small)
        if (mesh.wetShows) sheet(canvas, at, mesh.wetUv, mesh.wet, ButterMesh.All, tiles.wetLight)
    }

    private fun DrawScope.undo(state: ButterMeltState, layout: ButterLayout, kit: ButterKit) {
        val alpha = state.panAlpha * state.undoShade
        if (alpha <= 0f) return
        val d = layout.density
        val left = state.undoLeft * d
        val top = state.undoTop * d
        val width = UndoWidth * d
        val height = UndoHeight * d
        val round = CornerRadius(16 * d)
        drawRoundRect(
            ButterMeltColors.Button.copy(alpha = butterMix(.09f, .22f, state.pressed) * alpha),
            Offset(left, top),
            Size(width, height),
            round,
        )
        drawRoundRect(
            ButterMeltColors.Button.copy(alpha = .28f * alpha),
            Offset(left + d / 2, top + d / 2),
            Size(width - d, height - d),
            CornerRadius(15.5f * d),
            style = Stroke(d),
        )
        val label = kit.texts.undo
        val caption = if (state.paused) kit.texts.paused else kit.texts.deleted
        val first = top + (height - 2 * d - label.size.height - caption.size.height) / 2 + 2 * d
        drawText(
            label,
            topLeft = Offset(left + (width - label.size.width) / 2, first),
            alpha = alpha,
        )
        drawText(
            caption,
            topLeft = Offset(left + (width - caption.size.width) / 2, first + label.size.height),
            alpha = alpha,
        )
    }
}
