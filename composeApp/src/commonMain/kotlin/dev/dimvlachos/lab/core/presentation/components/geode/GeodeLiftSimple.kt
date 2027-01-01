package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import kotlin.math.PI
import kotlin.math.atan2

private const val OutlinePoints = 240
private const val Texels = 300f
private const val Across = 336f
private const val Down = 474f

// The lifted crystal without shaders: the same outline, filled with the picture the crystal already
// shows and then the full photo, with a light edge that thins to nothing.
internal class GeodeLiftSimple(maps: GeodeSimpleMaps) {
    private val faces = maps.faces.map { Paint().apply { shader = smoothImageShader(it) } }
    private var shown: ImageBitmap? = null
    private val whole = Paint()
    private val weights = FloatArray(GeodeFaceLights.size)
    private val outer = FloatArray(OutlinePoints * 2)
    private val inner = FloatArray(OutlinePoints * 2)
    private val path = Path()
    private val ring = Path().apply { fillType = PathFillType.EvenOdd }
    private val shadow = Paint().apply { strokeJoin = StrokeJoin.Round }
    private val side = Paint()
    private val edge = Paint().apply { style = PaintingStyle.Stroke }

    val holdsPhoto
        get() = shown != null || whole.shader != null

    fun forget() {
        shown = null
        whole.shader = null
    }

    // full is the photo at its own size, null until it is decoded.
    fun DrawScope.drawLift(lift: GeodeLiftPose, full: ImageBitmap?, light: GeodeLight) {
        val e = smoothStep(0f, 1f, lift.u)
        val share = if (full == null) 0f else geodeFullShare(lift.u)
        lift.outline(outer)
        drawIntoCanvas { canvas ->
            drawShadow(canvas, lift)
            canvas.save()
            // The squash, along the tilt the photo still has.
            val turn = atan2(lift.axis.y, lift.axis.x) * (180f / PI.toFloat())
            canvas.translate(lift.center.x, lift.center.y)
            canvas.rotate(turn)
            canvas.scale(lift.squash, 1f)
            canvas.rotate(-turn)
            if (share < 1f) drawFace(canvas, lift, light)
            if (full != null && share > 0f) drawFull(canvas, lift, full, share)
            drawEdges(canvas, lift, e)
            canvas.restore()
        }
    }

    private fun drawShadow(canvas: Canvas, lift: GeodeLiftPose) {
        val alpha = minOf(1f, lift.shadow / (10f * lift.dp))
        path.rewind()
        for (i in 0 until OutlinePoints) {
            val at = lift.toScreen(outer[2 * i], outer[2 * i + 1])
            val y = at.y + lift.shadow * .55f
            if (i == 0) path.moveTo(at.x, y) else path.lineTo(at.x, y)
        }
        path.close()
        shadow.style = PaintingStyle.Fill
        shadow.color = Color.Black.copy(alpha = .16f * alpha)
        canvas.drawPath(path, shadow)
        shadow.style = PaintingStyle.Stroke
        for (i in 0..1) {
            shadow.strokeWidth = lift.shadow * (2 - i)
            shadow.color = Color.Black.copy(alpha = (.10f + .02f * i) * alpha)
            canvas.drawPath(path, shadow)
        }
    }

    // The outline as a path in the picture's px, where (x, y) of the picture is the crystal's
    // centre or the box's, and one px of it takes [scale] on screen.
    private fun trace(into: Path, points: FloatArray, scale: Float, x: Float, y: Float) {
        for (i in 0 until OutlinePoints) {
            val px = x + points[2 * i] / scale
            val py = y + points[2 * i + 1] / scale
            if (i == 0) into.moveTo(px, py) else into.lineTo(px, py)
        }
        into.close()
    }

    private fun drawFace(canvas: Canvas, lift: GeodeLiftPose, light: GeodeLight) {
        val scale = lift.pictureScale / Texels
        val x = Across + lift.crystal.center.x * Texels
        val y = Down + lift.crystal.center.y * Texels
        geodeFaceWeights(light, weights)
        path.rewind()
        trace(path, outer, scale, x, y)
        canvas.save()
        canvas.scale(scale, scale)
        canvas.translate(-x, -y)
        var total = 0f
        for (i in weights.indices) {
            if (weights[i] < 1f / 255f) continue
            total += weights[i]
            faces[i].alpha = weights[i] / total
            canvas.drawPath(path, faces[i])
        }
        canvas.restore()
    }

    private fun drawFull(
        canvas: Canvas,
        lift: GeodeLiftPose,
        full: ImageBitmap,
        share: Float,
    ) {
        if (full !== shown) {
            shown = full
            whole.shader = smoothImageShader(full)
        }
        val across = lift.size.width / full.width
        val down = lift.size.height / full.height
        val x = full.width / 2f
        val y = full.height * (.5f + lift.focus)
        path.rewind()
        for (i in 0 until OutlinePoints) {
            val px = x + outer[2 * i] / across
            val py = y + outer[2 * i + 1] / down
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.save()
        canvas.scale(across, down)
        canvas.translate(-x, -y)
        whole.alpha = share
        canvas.drawPath(path, whole)
        canvas.restore()
    }

    // The slanted sides' tint and the light along the flat front's edge.
    private fun drawEdges(canvas: Canvas, lift: GeodeLiftPose, e: Float) {
        val left = (1f - e) * smoothStep(0f, .1f, lift.u)
        if (left <= .01f) return
        lift.outline(inner, inset = lift.bevel)
        ring.rewind()
        trace(ring, outer, 1f, 0f, 0f)
        trace(ring, inner, 1f, 0f, 0f)
        side.color = Color(.36f, .16f, .62f, .45f * left)
        canvas.drawPath(ring, side)
        path.rewind()
        trace(path, inner, 1f, 0f, 0f)
        edge.strokeWidth = 1.4f * lift.dp * (1f - e)
        edge.color = Color(.95f, .86f, 1f, .8f * left)
        canvas.drawPath(path, edge)
    }
}
