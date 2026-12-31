package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Constraints
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.rememberPixelShader
import dev.dimvlachos.lab.resources.Res
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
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
internal suspend fun loadGhostPictures(vararg names: String): List<ImageBitmap> = coroutineScope {
    names
        .map { name ->
            async(Dispatchers.Default) {
                Res.readBytes("files/peppersghost/$name.webp").decodeToImageBitmap().also {
                    it.freeze()
                }
            }
        }
        .awaitAll()
}

internal suspend fun loadGhostArt(): GhostArt {
    val pictures =
        loadGhostPictures("chair_studio", "chair_lamp", "chair_side", "room_evening", "room_lamp")
    return GhostArt(pictures[0], pictures[1], pictures[2], pictures[3], pictures[4])
}

internal fun DrawScope.drawGhostShader(
    shader: PixelShader,
    art: GhostArt,
    layout: GhostLayout,
    scene: GhostScene,
    dark: Boolean,
    alpha: Float = 1f,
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
    drawRect(ShaderBrush(shader.shader()), alpha = alpha)
}

private fun PixelShader.colour(name: String, rgb: FloatArray) = set(name, rgb[0], rgb[1], rgb[2])

// One opening of the page keeps these, so nothing is read or baked twice.
@Stable
internal class GhostPictures {
    private var art by mutableStateOf<GhostArt?>(null)
    val baked = SimplePictures()

    fun ready(shaded: Boolean): Boolean =
        if (shaded) art != null else baked.room != null && baked.chairs.isNotEmpty()

    fun shaderArt(): GhostArt? = art

    suspend fun load(shaded: Boolean, first: Velvet, velvets: List<Velvet> = Velvet.entries) {
        if (shaded) {
            if (art == null) art = loadGhostArt()
        } else {
            baked.bake(first, velvets)
        }
    }
}

private const val FadeInMillis = 200

// A phone's GPU is slowest in the first frames after a rest, and the simple version's fills have to
// fit a frame even then, so a denser screen draws it at this many pixels a dp and scales it up.
private const val SimplePixelsPerDp = 8f / 3

// Measured and drawn that much smaller, in a layer of its own that is scaled back over the same
// pixels. Without the layer the scale would be applied to each draw, at the screen's own density.
internal fun Modifier.cappedPixels(): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val shrink = SimplePixelsPerDp / density
    if (shrink >= 1f) {
        val whole = measurable.measure(constraints)
        return@layout layout(whole.width, whole.height) { whole.place(0, 0) }
    }
    val small =
        measurable.measure(
            Constraints.fixed((width * shrink).roundToInt(), (height * shrink).roundToInt()),
        )
    layout(width, height) {
        small.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = width / small.width.toFloat()
            scaleY = height / small.height.toFloat()
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }
}

@Composable
internal fun GhostHero(
    state: PeppersGhostState,
    pictures: GhostPictures,
    layout: GhostLayout,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    // A preview draws one frame, on a host that has no runtime shaders to rely on.
    val inspection = LocalInspectionMode.current
    val shader = if (inspection) null else rememberPixelShader(PeppersGhostShaderSource)
    val shaded = shader != null
    if (inspection) {
        remember(pictures) {
            val shown = state.scene().from
            runBlocking { pictures.load(shaded = false, shown, listOf(shown)) }
        }
    } else {
        LaunchedEffect(pictures, shaded) { pictures.load(shaded, state.scene().from) }
    }
    val ready = pictures.ready(shaded)
    val velvets = if (shaded) Velvet.entries.toSet() else pictures.baked.chairs.keys.toSet()
    SideEffect {
        state.pictured = ready
        state.readyVelvets = velvets
    }
    val shown = remember(pictures) { Animatable(if (ready) 1f else 0f) }
    LaunchedEffect(shown, ready) { if (ready) shown.animateTo(1f, tween(FadeInMillis)) }
    val tiles = remember { SimpleTiles() }
    val bare = remember { SimplePictures() }
    // The shader draws at the screen's own density.
    Canvas(if (shader == null) modifier.cappedPixels() else modifier) {
        val scene = state.scene()
        val alpha = if (ready) shown.value else 0f
        // Pixels to a dp of the hero here: fewer than the screen's where it is drawn small.
        val across = size.width / (layout.width * density).roundToInt() * density
        val down = size.height / (layout.height * density).roundToInt() * density
        // Until the pictures are in, the photo's own backdrop, and the chair fades in over it.
        if (alpha < 1f) drawGhostSimple(bare, tiles, layout, scene, dark, across, down)
        if (alpha <= 0f) return@Canvas
        val art = pictures.shaderArt()
        if (shader != null && art != null) {
            drawGhostShader(shader, art, layout, scene, dark, alpha)
            return@Canvas
        }
        if (alpha < 1f) {
            val paint = Paint().also { it.alpha = alpha }
            drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), paint) }
        }
        drawGhostSimple(pictures.baked, tiles, layout, scene, dark, across, down)
        if (alpha < 1f) drawIntoCanvas { it.restore() }
    }
}
