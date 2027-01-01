package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.ui.KnittedWoolColors
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Draws the state's room as it was arranged when this was made: a new size needs a new one.
internal class KnittedRoomPainter
private constructor(
    private val state: KnittedRoomState,
    private val layout: KnitLayout,
    private val stitches: KnitStitches,
    private val cloth: KnitCloth,
    atlas: KnitAtlas,
    felt: ImageBitmap,
    colors: KnittedWoolColors,
    reach: FeltReach,
) {
    constructor(
        state: KnittedRoomState,
        atlas: KnitAtlas,
        felt: ImageBitmap,
        colors: KnittedWoolColors,
        reach: FeltReach = FeltReach(),
    ) : this(
        state,
        checkNotNull(state.layout),
        checkNotNull(state.stitches),
        checkNotNull(state.cloth),
        atlas,
        felt,
        colors,
        reach,
    )

    private val shapes = CardShapes(layout)
    private val palette = colors.yarns
    private val wool = SpritePen(atlas.image)
    private val ground = SpritePen(felt)

    val cards: List<KnitCardMesh> =
        layout.cards.map { KnitCardMesh(layout, it, stitches, atlas, shapes) }
    val felt = KnitFeltMesh(layout, shapes, atlas.density, reach)

    private val cardOf =
        IntArray(layout.columns * layout.rows).also { cardOf ->
            layout.cards.forEachIndexed { i, card ->
                for (row in card.row until card.row + card.height) {
                    val from = row * layout.columns + card.column
                    cardOf.fill(i, from, from + card.width)
                }
            }
        }

    private val rects = layout.cards.map { layout.rect(it.column, it.row, it.width, it.height) }
    private var dirty = 0
    private val mark = KnitVisit { dirty = dirty or cardBit(cardOf[it]) }
    private var drawn = false
    private val bent = BooleanArray(layout.cards.size)
    private var feltBent = false
    private var leanX = 0f
    private var leanY = 0f

    fun update(): Int {
        dirty = 0
        if (!drawn) {
            dirty = FeltBit
            cards.indices.forEach { dirty = dirty or cardBit(it) }
        }
        stitches.takeChanged(mark)
        if (state.lightShiftX != leanX || state.lightShiftY != leanY) {
            leanX = state.lightShiftX
            leanY = state.lightShiftY
            cards.indices.forEach { dirty = dirty or cardBit(it) }
        }
        cards.forEachIndexed { i, card ->
            if (
                card.follow(
                    state.thumbPosition,
                    state.knobPosition(0),
                    state.knobPosition(1),
                    state.patchPosition,
                )
            ) {
                dirty = dirty or cardBit(i)
            }
        }
        // Once more after the wool under a card has come to rest, to draw it there.
        rects.forEachIndexed { i, rect ->
            val stirs = cloth.stirs(rect)
            if (stirs || bent[i]) dirty = dirty or cardBit(i)
            bent[i] = stirs
        }
        if (!cloth.calm || feltBent) dirty = dirty or FeltBit
        feltBent = !cloth.calm
        drawn = true

        val x = LightX + leanX
        val y = LightY + leanY
        val length = sqrt(x * x + y * y + LightZ * LightZ)
        cards.forEachIndexed { i, card ->
            if (dirty and cardBit(i) != 0) {
                card.write(cloth, palette, x / length, y / length, LightZ / length)
            }
        }
        if (dirty and FeltBit != 0) felt.write(cloth)
        return dirty
    }

    private fun lay(thumb: Float, music: Float, fireplace: Float, patch: Float) {
        for (card in cards) {
            card.follow(thumb, music, fireplace, patch)
            card.lay()
        }
    }

    fun drawFelt(canvas: Canvas) = ground.draw(canvas, felt.quads)

    fun drawCard(canvas: Canvas, card: Int) = wool.draw(canvas, cards[card].quads)

    private fun SpritePen.draw(canvas: Canvas, quads: KnitQuads) {
        draw(canvas, quads.corners, quads.inSprite, quads.colors, quads.order, quads.quads, null)
    }

    companion object {
        // The meshes are made off the caller's thread, with what it may change meanwhile read
        // first. The first update, which reads the rest, is the caller's.
        suspend fun offThread(
            state: KnittedRoomState,
            atlas: KnitAtlas,
            felt: ImageBitmap,
            colors: KnittedWoolColors,
            reach: FeltReach,
        ): KnittedRoomPainter {
            val layout = checkNotNull(state.layout)
            val stitches = checkNotNull(state.stitches)
            val cloth = checkNotNull(state.cloth)
            val thumb = state.thumbPosition
            val music = state.knobPosition(0)
            val fireplace = state.knobPosition(1)
            val patch = state.patchPosition
            return withContext(Dispatchers.Default) {
                KnittedRoomPainter(state, layout, stitches, cloth, atlas, felt, colors, reach)
                    .also {
                        it.lay(thumb, music, fireplace, patch)
                    }
            }
        }
    }
}
