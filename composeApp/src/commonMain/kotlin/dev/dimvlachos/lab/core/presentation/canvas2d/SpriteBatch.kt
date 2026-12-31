package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.roundToInt

internal const val CornersPerQuad = 4
internal const val IndicesPerQuad = 6

// Draws whole pictures as quads of one triangle list. The arrays may be longer than what is in
// them: past [quads] every triangle is empty.
// With adds the sprites are laid on as light.
internal expect class SpritePen(sprite: ImageBitmap, adds: Boolean = false) {
    fun draw(
        canvas: Canvas,
        corners: FloatArray,
        inSprite: FloatArray,
        colors: IntArray,
        order: ShortArray,
        quads: Int,
        tint: ColorFilter?,
    )
}

// One small picture drawn many times over in a single call, where a call for each would be most of
// what a frame draws.
internal class SpriteBatch(
    sprite: ImageBitmap,
    private val capacity: Int,
    adds: Boolean = false,
) {
    private val pen = SpritePen(sprite, adds)
    private val corners = FloatArray(capacity * CornersPerQuad * 2)
    private val colors = IntArray(capacity * CornersPerQuad)
    private val inSprite = FloatArray(corners.size)
    private val order = ShortArray(capacity * IndicesPerQuad)
    private var quads = 0
    private var filled = 0

    init {
        val right = sprite.width.toFloat()
        val bottom = sprite.height.toFloat()
        for (quad in 0 until capacity) {
            putCorners(inSprite, quad, 0f, 0f, right, bottom)
            val corner = quad * CornersPerQuad
            val at = quad * IndicesPerQuad
            order[at] = corner.toShort()
            order[at + 1] = (corner + 1).toShort()
            order[at + 2] = (corner + 2).toShort()
            order[at + 3] = corner.toShort()
            order[at + 4] = (corner + 2).toShort()
            order[at + 5] = (corner + 3).toShort()
        }
    }

    fun add(left: Int, top: Int, size: Int, alpha: Float) {
        if (quads == capacity || size <= 0) return
        putCorners(
            corners,
            quads,
            left.toFloat(),
            top.toFloat(),
            (left + size).toFloat(),
            (top + size).toFloat(),
        )
        val color = ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or 0xFFFFFF
        val corner = quads * CornersPerQuad
        colors.fill(color, corner, corner + CornersPerQuad)
        quads++
    }

    // Draws what was added since the last draw.
    fun draw(canvas: Canvas, tint: ColorFilter? = null) {
        if (filled > quads) {
            corners.fill(0f, quads * CornersPerQuad * 2, filled * CornersPerQuad * 2)
        }
        filled = quads
        if (quads > 0) pen.draw(canvas, corners, inSprite, colors, order, quads, tint)
        quads = 0
    }

    private fun putCorners(
        into: FloatArray,
        quad: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        val at = quad * CornersPerQuad * 2
        into[at] = left
        into[at + 1] = top
        into[at + 2] = right
        into[at + 3] = top
        into[at + 4] = right
        into[at + 5] = bottom
        into[at + 6] = left
        into[at + 7] = bottom
    }
}
