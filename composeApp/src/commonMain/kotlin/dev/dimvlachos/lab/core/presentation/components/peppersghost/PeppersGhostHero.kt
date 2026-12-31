package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.resources.Res
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.jetbrains.compose.resources.decodeToImageBitmap

// The pictures hold light, not colour: the chair under the studio's lights (diffuse, sheen,
// alpha), under the raised lamp (diffuse, sheen, wood) and from the side (floor lamp, window), and
// the room by evening with what the raised lamp adds.
internal class GhostArt(
    val studio: ImageBitmap,
    val lamp: ImageBitmap,
    val side: ImageBitmap,
    val evening: ImageBitmap,
    val lit: ImageBitmap,
)

// Read as bytes, never as drawables, so no screen density scales the light stored in them.
internal suspend fun loadGhostArt(): GhostArt = coroutineScope {
    val pictures =
        listOf("chair_studio", "chair_lamp", "chair_side", "room_evening", "room_lamp")
            .map { name ->
                async(Dispatchers.Default) {
                    Res.readBytes("files/peppersghost/$name.webp").decodeToImageBitmap().also {
                        it.freeze()
                    }
                }
            }
            .awaitAll()
    GhostArt(pictures[0], pictures[1], pictures[2], pictures[3], pictures[4])
}

internal fun DrawScope.drawGhostShader(
    shader: PixelShader,
    art: GhostArt,
    layout: GhostLayout,
    scene: GhostScene,
    dark: Boolean,
) {
    val backdrop = if (dark) BackdropDark else BackdropLight
    val lights = RoomLight(scene.place, scene.light)
    shader.set("size", layout.width, layout.height)
    shader.set("density", density)
    shader.set("horizon", layout.horizon)
    shader.set("focal", layout.focal)
    shader.set("depth", layout.depth)
    shader.set("phi", scene.phi)
    shader.set("theta", scene.theta)
    shader.set("photo", sin(scene.phi), cos(scene.phi))
    shader.set("glass", sin(scene.theta), cos(scene.theta))
    shader.set("mirror", sin(scene.psi), cos(scene.psi))
    shader.set("pane", layout.glassDepth(scene.theta), layout.glassHalfWidth(scene.theta))
    shader.set("light", scene.light)
    shader.set("ghost", scene.ghost)
    shader.set("solid", scene.solid)
    shader.set("backdrop", scene.backdrop)
    shader.set("wipe", scene.wipe)
    shader.set("place", scene.place.x, scene.place.z, shadeReach(scene.place, RoomShadow))
    shader.set("homeReach", shadeReach(ChairPlace.Home, StudioShadow))
    shader.colour("cloth0", scene.from.cloth)
    shader.colour("sheen0", scene.from.sheen)
    shader.colour("cloth1", scene.to.cloth)
    shader.colour("sheen1", scene.to.sheen)
    shader.colour("wall0", backdrop[0])
    shader.colour("wall1", backdrop[1])
    shader.colour("front", lights.front)
    shader.colour("lamp", lights.lamp)
    shader.colour("floorLamp", lights.floorLamp)
    shader.set("studioPicture", art.studio)
    shader.set("lampPicture", art.lamp)
    shader.set("sidePicture", art.side)
    shader.set("eveningPicture", art.evening)
    shader.set("litPicture", art.lit)
    drawRect(ShaderBrush(shader.shader()))
}

private fun PixelShader.colour(name: String, rgb: FloatArray) = set(name, rgb[0], rgb[1], rgb[2])
