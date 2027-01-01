package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.floor

// The most px per dp the stone's shader is run at. Android draws a smaller layer and scales it up,
// which costs a touch of sharpness; Skia would replay such a layer at full size, so it gains
// nothing there.
internal expect val GeodeStonePxPerDp: Float

// draw gets the size of one of its own pixels in screen pixels.
internal fun DrawScope.drawReduced(
    layer: GraphicsLayer,
    tile: Rect,
    draw: DrawScope.(px: Float) -> Unit,
) {
    val small = minOf(1f, GeodeStonePxPerDp / density)
    if (small >= 1f) {
        draw(1f)
        return
    }
    val left = floor(tile.left) - 2f
    val top = floor(tile.top) - 2f
    val size =
        IntSize(ceil((tile.width + 5f) * small).toInt(), ceil((tile.height + 5f) * small).toInt())
    layer.compositingStrategy = CompositingStrategy.Offscreen
    // With the DrawScope's own density and direction left to default, the record calls itself.
    layer.record(Density(density, fontScale), layoutDirection, size) {
        scale(small, pivot = Offset.Zero) { translate(-left, -top) { draw(1f / small) } }
    }
    translate(left, top) { scale(1f / small, pivot = Offset.Zero) { drawLayer(layer) } }
}
