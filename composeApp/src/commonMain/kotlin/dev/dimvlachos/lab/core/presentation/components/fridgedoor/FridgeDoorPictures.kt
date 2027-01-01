package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.resources.Res
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

internal const val FridgeLake = "lake.jpg"

// The stages the inside was traced for, in dp.
private const val TallWidth = 412f
private const val TallHeight = 790f
private const val WideWidth = 780f
private const val WideHeight = 270f

internal fun fridgeInteriorName(dark: Boolean, wide: Boolean): String =
    (if (wide) "wide" else "shelves") + (if (dark) "-dark.jpg" else "-light.jpg")

internal suspend fun readFridgePicture(name: String): ImageBitmap =
    Res.readBytes("files/fridgedoor/$name").decodeToImageBitmap()

internal suspend fun loadFridgeInterior(
    dark: Boolean,
    width: Int,
    height: Int,
    density: Float,
    bottomInset: Float = 0f,
): ImageBitmap =
    withContext(Dispatchers.Default) {
        readFridgeInterior(dark, width, height, density, bottomInset).also { it.prepareToDraw() }
    }

// On the caller's thread, for a preview, which draws only one frame.
internal suspend fun readFridgeInterior(
    dark: Boolean,
    width: Int,
    height: Int,
    density: Float,
    bottomInset: Float = 0f,
): ImageBitmap {
    val wide = FridgeDoorLayout(width / density, height / density).wide
    val picture = readFridgePicture(fridgeInteriorName(dark, wide))
    return stretchFridgeInterior(picture, width, height, density, bottomInset)
}

internal suspend fun loadFridgeLake(): ImageBitmap =
    withContext(Dispatchers.Default) {
        readFridgePicture(FridgeLake).also {
            it.freeze()
            it.prepareToDraw()
        }
    }

internal fun stretchFridgeInterior(
    picture: ImageBitmap,
    width: Int,
    height: Int,
    density: Float,
    bottomInset: Float = 0f,
): ImageBitmap {
    val to = FridgeDoorLayout(width / density, height / density, bottomInset)
    val from =
        if (to.wide) FridgeDoorLayout(WideWidth, WideHeight)
        else FridgeDoorLayout(TallWidth, TallHeight)
    val scale = picture.width / from.width
    val stretched = ImageBitmap(width, height)
    val canvas = Canvas(stretched)
    val paint = Paint()
    for (row in 0 until to.cutsY.size - 1) {
        val top = to.cutsY[row] * density
        val bottom = to.cutsY[row + 1] * density
        val sourceTop = from.cutsY[row] * scale
        val down = (bottom - top) / (from.cutsY[row + 1] * scale - sourceTop)
        for (column in 0 until to.cutsX.size - 1) {
            val left = to.cutsX[column] * density
            val right = to.cutsX[column + 1] * density
            val sourceLeft = from.cutsX[column] * scale
            val across = (right - left) / (from.cutsX[column + 1] * scale - sourceLeft)
            canvas.save()
            // Whole pixels, which neighbouring pieces share: a soft clip would leave a seam.
            canvas.clipRect(
                left.roundToInt().toFloat(),
                top.roundToInt().toFloat(),
                right.roundToInt().toFloat(),
                bottom.roundToInt().toFloat(),
            )
            canvas.translate(left, top)
            canvas.scale(across, down)
            canvas.translate(-sourceLeft, -sourceTop)
            canvas.drawImage(picture, Offset.Zero, paint)
            canvas.restore()
        }
    }
    stretched.freeze()
    return stretched
}
