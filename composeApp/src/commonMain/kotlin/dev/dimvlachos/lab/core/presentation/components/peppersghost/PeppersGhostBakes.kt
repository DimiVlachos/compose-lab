package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

// The simple version's pictures: the same light as the shader's, toned for the screen once.

private const val SpriteWidth = 720
private const val SpriteHeight = 662

private const val ToneSteps = 1024

// How much of the raised lamp's room a full lift adds, and the light the dim chair is toned at.
private const val LampShare = .74f
internal const val DimChairLight = .35f

// Indexed by the stored encoding, sqrt(light / 2): by linear light the table would step by several
// levels in the dark room, and band.
internal object ToneTable {
    private val table = FloatArray(ToneSteps) { tone(decodedLight(it / (ToneSteps - 1f))) }

    fun stored(encoded: Float): Float {
        val at = encoded.coerceIn(0f, 1f) * (ToneSteps - 1)
        val i = min(at.toInt(), ToneSteps - 2)
        return mix(table[i], table[i + 1], at - i)
    }

    fun of(light: Float): Float = stored(sqrt(max(light, 0f) / 2))
}

private fun byteOf(value: Float): Int = (value * 255).roundToInt()

private fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
    (alpha shl 24) or (red shl 16) or (green shl 8) or blue

private fun ImageBitmap.pixels(): IntArray = IntArray(width * height).also { readPixels(it) }

// Sent to the GPU as it is made, not in the first frame that draws it.
private fun bakedBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    imageBitmapOf(pixels, width, height).also { it.prepareToDraw() }

internal class BakedRoom(val dim: ImageBitmap, val lit: ImageBitmap) {
    val dimBrush = ShaderBrush(smoothImageShader(dim))
    val litBrush = ShaderBrush(smoothImageShader(lit))
}

internal class BakedChair(
    val studio: ImageBitmap,
    val dim: ImageBitmap,
    val front: ImageBitmap,
    val back: ImageBitmap,
)

private fun bakeRoom(byEvening: ImageBitmap, byLamp: ImageBitmap): BakedRoom {
    val evening = byEvening.pixels()
    val added = byLamp.pixels()
    val dim = IntArray(256) { byteOf(ToneTable.stored(it / 255f)) }
    val lit =
        IntArray(256 * 256) {
            val a = (it shr 8) / 255f
            val b = (it and 255) / 255f
            byteOf(ToneTable.stored(sqrt(a * a + LampShare * b * b)))
        }
    val dimPixels =
        IntArray(evening.size) { i ->
            val p = evening[i]
            argb(255, dim[p shr 16 and 255], dim[p shr 8 and 255], dim[p and 255])
        }
    val litPixels =
        IntArray(evening.size) { i ->
            val a = evening[i]
            val b = added[i]
            fun of(shift: Int) = lit[((a shr shift and 255) shl 8) or (b shr shift and 255)]
            argb(255, of(16), of(8), of(0))
        }
    val width = byEvening.width
    val height = byEvening.height
    return BakedRoom(
        bakedBitmap(dimPixels, width, height),
        bakedBitmap(litPixels, width, height),
    )
}

// The chair's light maps at the sprites' size, decoded.
private class ChairMaps(inStudio: ImageBitmap, byLamp: ImageBitmap, fromSide: ImageBitmap) {
    val alpha = FloatArray(SpriteWidth * SpriteHeight)
    val wood = FloatArray(alpha.size)
    val studioDiffuse = FloatArray(alpha.size)
    val studioGloss = FloatArray(alpha.size)
    val lampDiffuse = FloatArray(alpha.size)
    val lampGloss = FloatArray(alpha.size)
    val side = FloatArray(alpha.size)
    val dusk = FloatArray(alpha.size)

    init {
        val studio = inStudio.pixels()
        val lamp = byLamp.pixels()
        val sides = fromSide.pixels()
        val width = inStudio.width
        val height = inStudio.height
        for (y in 0 until SpriteHeight) {
            val sy = ((y + .5f) * height / SpriteHeight - .5f).coerceIn(0f, height - 1f)
            val j = floor(sy).toInt()
            val j2 = min(j + 1, height - 1)
            for (x in 0 until SpriteWidth) {
                val sx = ((x + .5f) * width / SpriteWidth - .5f).coerceIn(0f, width - 1f)
                val i = floor(sx).toInt()
                val i2 = min(i + 1, width - 1)
                fun read(pixels: IntArray, shift: Int): Float {
                    fun texel(u: Int, v: Int) = (pixels[v * width + u] shr shift and 255) / 255f
                    return mix(
                        mix(texel(i, j), texel(i2, j), sx - i),
                        mix(texel(i, j2), texel(i2, j2), sx - i),
                        sy - j,
                    )
                }
                val at = y * SpriteWidth + x
                val a = read(studio, 0)
                if (a < .004f) continue
                alpha[at] = a
                wood[at] = (read(lamp, 0) / a).coerceIn(0f, 1f)
                studioDiffuse[at] = decodedLight(read(studio, 16))
                studioGloss[at] = decodedLight(read(studio, 8))
                lampDiffuse[at] = decodedLight(read(lamp, 16))
                lampGloss[at] = decodedLight(read(lamp, 8))
                side[at] = decodedLight(read(sides, 16))
                dusk[at] = decodedLight(read(sides, 8))
            }
        }
    }

    // A sprite of [light], which gives one channel of a point, times its alpha.
    inline fun sprite(light: (at: Int, channel: Int) -> Float): ImageBitmap {
        val pixels = IntArray(alpha.size)
        for (at in pixels.indices) {
            val a = alpha[at]
            if (a == 0f) continue
            pixels[at] =
                argb(
                    byteOf(a),
                    byteOf(ToneTable.of(light(at, 0) / a)),
                    byteOf(ToneTable.of(light(at, 1) / a)),
                    byteOf(ToneTable.of(light(at, 2) / a)),
                )
        }
        return bakedBitmap(pixels, SpriteWidth, SpriteHeight)
    }
}

private suspend fun bakeChair(
    maps: ChairMaps,
    velvet: Velvet,
    painters: CoroutineDispatcher = Dispatchers.Default,
): BakedChair = coroutineScope {
    fun inRoom(z: Float, light: Float) =
        async(painters) {
            val lights = RoomLight(ChairPlace(0f, z), light)
            maps.sprite { at, c ->
                lights.on(
                    velvet.cloth,
                    velvet.sheen,
                    maps.lampDiffuse[at],
                    maps.lampGloss[at],
                    maps.side[at],
                    maps.dusk[at],
                    maps.wood[at],
                    c,
                )
            }
        }
    val studio =
        async(painters) {
            maps.sprite { at, c ->
                studioLight(
                    velvet.cloth,
                    velvet.sheen,
                    maps.studioDiffuse[at],
                    maps.studioGloss[at],
                    maps.wood[at],
                    c,
                )
            }
        }
    val dim = inRoom(HomeZ, DimChairLight)
    val front = inRoom(NearZ, 1f)
    val back = inRoom(FarZ, 1f)
    BakedChair(studio.await(), dim.await(), front.await(), back.await())
}

@Stable
internal class SimplePictures {
    var room by mutableStateOf<BakedRoom?>(null)
        private set

    val chairs = mutableStateMapOf<Velvet, BakedChair>()

    // The room and the velvet on screen first, then the other velvets. The source pictures and the
    // maps made of them are only held here, so they can be let go afterwards.
    suspend fun bake(first: Velvet, velvets: List<Velvet> = Velvet.entries) {
        val wanted = velvets.filterNot { it in chairs }
        if (room != null && wanted.isEmpty()) return
        // All decoded side by side, but the chair's maps wait for the room: together with its
        // pictures they would take too much memory.
        val (baked, maps) =
            withContext(Dispatchers.Default) {
                val chair = async {
                    loadGhostPictures("chair_studio", "chair_lamp", "chair_side")
                }
                val baked =
                    room
                        ?: loadGhostPictures("room_evening", "room_lamp").let {
                            bakeRoom(it[0], it[1])
                        }
                val pictures = chair.await()
                baked to ChairMaps(pictures[0], pictures[1], pictures[2])
            }
        if (first in wanted) chairs[first] = bakeChair(maps, first)
        room = baked
        // One velvet at a time and two sprites at once: each being painted is held twice over.
        val pairs = Dispatchers.Default.limitedParallelism(2)
        for (velvet in wanted - first) chairs[velvet] = bakeChair(maps, velvet, pairs)
    }
}
