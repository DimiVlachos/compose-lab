package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

// card is in dp, not in the scope's pixels.
internal fun DrawScope.drawCard(art: SecretMirrorArtwork, card: Rect) {
    drawImage(
        art.page,
        srcOffset = IntOffset(BakeBorder, BakeBorder),
        srcSize = IntSize((card.width * art.scale).toInt(), (card.height * art.scale).toInt()),
        dstOffset =
            IntOffset((card.left * density).roundToInt(), (card.top * density).roundToInt()),
        dstSize =
            IntSize((card.width * density).roundToInt(), (card.height * density).roundToInt()),
    )
}

// The body's mesh is in dp too.
internal fun DrawScope.drawReflection(brass: MeshBatch, body: MirrorBodyMesh) {
    drawIntoCanvas { canvas ->
        canvas.save()
        canvas.scale(density, density)
        brass.draw(canvas, body.mesh.positions, body.mesh.texCoords, body.mesh.indices)
        canvas.restore()
    }
}
