package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.max
import kotlin.math.min

// In dp on the stage. r is the mirror's radius on a ring.
internal data class MirrorLayout(
    val r: Float,
    val card: Rect,
    val rings: List<Offset>,
    val park: Offset,
    val eye: Offset,
    val headerBottom: Float,
    val showActions: Boolean,
    val wide: Boolean,
) {
    val textScale: Float
        get() = min(1.5f, 92f / r)

    val titleBaseline: Float
        get() = if (wide) 34f else 38f

    val rowHeight: Float
        get() = card.height / 3f
}

private const val LargestRadius = 84
private const val SmallestRadius = 40

internal fun mirrorLayout(width: Float, height: Float): MirrorLayout {
    val wide = width > height
    val eye = Offset(width - 38f, if (wide) 26f else 38f)
    val park = Offset(width - 102f, if (wide) 44f else 56f)
    val cardLeft = 14f
    val cardWidth = width - 28f
    val layout =
        if (wide) {
            wideLayout(Rect(cardLeft, 52f, cardLeft + cardWidth, height - 8f), eye, park)
        } else {
            tallLayout(cardLeft, cardWidth, height - 84f, eye, park)
        }
    val lidClear = 4f + (MirrorOptics.Height + MirrorOptics.Squash) * .4f * layout.r
    return layout.copy(park = Offset(park.x, max(park.y, lidClear)))
}

private const val TallHeaderBottom = 66f
private const val TallCardTop = 76f

// Two columns, the middle ring to the right, as far apart as the card allows. The first ring is
// low enough that the mirror standing on it stays under the header.
private fun tallLayout(
    cardLeft: Float,
    cardWidth: Float,
    foot: Float,
    eye: Offset,
    park: Offset,
): MirrorLayout {
    val showActions = foot - TallCardTop >= 480f
    val cardHeight = min(foot - 8f - TallCardTop - if (showActions) 76f else 0f, cardWidth * 1.62f)
    val card = Rect(cardLeft, TallCardTop, cardLeft + cardWidth, TallCardTop + cardHeight)

    fun first(r: Float) =
        max(
            card.top + 8f + r * MirrorOptics.Squash,
            TallHeaderBottom + 4f + (MirrorOptics.Height + MirrorOptics.Squash) * r,
        )

    // Both in radii: across, and down the page between one ring and the next.
    fun across(r: Float) = (cardWidth - 10f - 2f * inkHalfWidth * r) / r

    fun down(r: Float) =
        (card.bottom - 6f - inkDepth * MirrorOptics.Squash * r - first(r)) /
            (2f * MirrorOptics.Squash * r)

    var radius = LargestRadius
    var stacked = false
    while (radius > SmallestRadius) {
        val r = radius.toFloat()
        val x = across(r)
        val y = down(r)
        if (x >= 0f && y >= 1.5f) {
            if (ringsClear(x, y)) break
            if (ringsClear(0f, y)) {
                stacked = true
                break
            }
        }
        radius--
    }
    val r = radius.toFloat()
    val columns = if (stacked) 0f else max(0f, across(r)) * r
    val step = down(r) * MirrorOptics.Squash * r
    val rings =
        List(3) { i ->
            Offset(card.center.x - columns / 2f + (i and 1) * columns, first(r) + i * step)
        }
    return MirrorLayout(r, card, rings, park, eye, TallHeaderBottom, showActions, wide = false)
}

private const val WideHeaderBottom = 44f

private fun wideLayout(card: Rect, eye: Offset, park: Offset): MirrorLayout {
    val top = WideHeaderBottom + 4f

    fun apart(r: Float) = (card.width - 10f - 2f * inkHalfWidth * r) / (2f * r)

    fun fits(r: Float): Boolean {
        val foot = top + (MirrorOptics.Height + MirrorOptics.Squash) * r
        val x = apart(r)
        return foot + inkDepth * MirrorOptics.Squash * r <= card.bottom - 6f &&
            x >= 0f &&
            ringsClear(x, 0f)
    }

    var radius = LargestRadius
    while (radius > SmallestRadius && !fits(radius.toFloat())) radius--
    val r = radius.toFloat()
    val step = max(0f, apart(r)) * r
    val y = top + (MirrorOptics.Height + MirrorOptics.Squash) * r
    val rings = List(3) { i -> Offset(card.center.x + (i - 1) * step, y) }
    return MirrorLayout(
        r,
        card,
        rings,
        park,
        eye,
        WideHeaderBottom,
        showActions = false,
        wide = true,
    )
}
