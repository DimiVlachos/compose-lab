package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.components.perspective.Homography
import dev.dimvlachos.lab.core.presentation.ui.FridgeDoorColors
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Read while drawing, never in composition: a frame of the swing must recompose nothing.
internal interface FridgeDoorPose {
    val angle: Float
    val pull: Float
    val seal: Float
    val light: Float
    val mist: Float
        get() = 0f

    val fall: Float
        get() = 0f

    val mistTime: Float
        get() = 0f
}

private const val CornerSize = 11f
internal const val PullShift = 5f
private const val GasketWidth = 20f
private const val GasketRib = 5f
private const val CastWidth = 70f
private const val HaloRadius = 100f
private const val RibPitch = 2.7f
private const val EdgeGrain = .03f
private const val GrainTile = 128

internal fun Modifier.fridgeInterior(
    colors: FridgeDoorColors,
    pose: FridgeDoorPose,
    picture: () -> ImageBitmap?,
    shown: () -> Float = { 1f },
): Modifier = drawWithCache {
    val layout = FridgeDoorLayout(size.width / density, size.height / density)
    val cast =
        Brush.horizontalGradient(
            0f to FridgeDoorColors.Cast.copy(alpha = 0f),
            .35f to FridgeDoorColors.Cast.copy(alpha = .05f),
            .7f to FridgeDoorColors.Cast.copy(alpha = .16f),
            1f to FridgeDoorColors.Cast.copy(alpha = .34f),
            startX = 0f,
            endX = CastWidth,
        )
    onDrawWithContent {
        val angle = pose.angle
        val shift = pose.pull * PullShift
        // What the page covers is not drawn under it: from past its round corners to short of
        // the hinge, with a dp to spare for its soft edges.
        val covered = layout.screenX(layout.doorWidth - CornerSize - 1f, angle, shift = shift) + 1f
        val hinge = layout.width + min(0f, shift) - 1f
        // On whole pixels: a soft clip changes how the edges of what is under it are drawn.
        val from = ceil(covered * density)
        clipRect(
            left = from,
            right = max(from, floor(hinge * density)),
            clipOp = ClipOp.Difference,
        ) {
            drawRect(colors.interior)
            picture()?.let {
                val whole = IntSize(size.width.roundToInt(), size.height.roundToInt())
                drawImage(it, dstSize = whole, alpha = shown())
            }
            this@onDrawWithContent.drawContent()
            val back = layout.screenX(layout.doorWidth, angle, DoorDepth, shift)
            scale(density, Offset.Zero) {
                val strength = smooth(4f, 30f, angle)
                if (strength > 0f) {
                    translate(left = back - (CastWidth - 1f)) {
                        drawRect(cast, size = Size(CastWidth, layout.height), alpha = strength)
                    }
                }
            }
            val dark = (1f - pose.light).coerceIn(0f, 1f)
            if (dark > 0f) drawRect(colors.void, alpha = dark)
        }
    }
}

internal fun Modifier.fridgeDoor(
    colors: FridgeDoorColors,
    pose: FridgeDoorPose,
    grain: () -> ImageBitmap? = { null },
): Modifier = drawWithCache {
    val door = DoorPainter(colors, grain(), size.width / density, size.height / density)
    val scratch = FloatArray(9)
    val matrix = Matrix()
    onDrawWithContent {
        val angle = pose.angle
        val shift = pose.pull * PullShift
        val free = door.layout.screenX(door.layout.doorWidth, angle, shift = shift)

        scale(density, Offset.Zero) { with(door) { gasket(free, pose.seal) } }

        door.layout.edgeProjection(angle, shift, density, scratch)
        withTransform({ transform(Homography.toMatrix(scratch, matrix)) }) {
            scale(density, Offset.Zero) { with(door) { edge(pose.light) } }
        }

        door.layout.pageProjection(angle, shift, density, scratch)
        withTransform({ transform(Homography.toMatrix(scratch, matrix)) }) {
            this@onDrawWithContent.drawContent()
            scale(density, Offset.Zero) { with(door) { veils(pose) } }
        }

        scale(density, Offset.Zero) { with(door) { halo(free, angle, pose.light) } }
    }
}

internal fun Modifier.fridgeDoorPage(
    colors: FridgeDoorColors,
    grain: () -> ImageBitmap? = { null },
): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}
    .drawWithCache {
        val width = size.width / density - RevealStrip
        val height = size.height / density
        val enamel = Enamel(colors, grain(), width, height)
        val corners = freeCorners(height)
        // Painted once into its own layer: a page sliding over it would repaint all its passes
        // every frame.
        val sheet = obtainGraphicsLayer()
        sheet.compositingStrategy = LayerStrategy.Offscreen
        sheet.record {
            scale(density, Offset.Zero) {
                translate(left = RevealStrip) { with(enamel) { draw() } }
            }
        }
        onDrawWithContent {
            drawLayer(sheet)
            drawContent()
            scale(density, Offset.Zero) {
                drawPath(corners, Color.Black, blendMode = BlendMode.Clear)
            }
        }
    }
    .padding(start = RevealStrip.dp)

private fun freeCorners(height: Float): Path {
    val left = RevealStrip
    val across = left + CornerSize * 2f
    return Path().apply {
        moveTo(left, 0f)
        lineTo(left + CornerSize, 0f)
        arcTo(Rect(left, 0f, across, CornerSize * 2f), -90f, -90f, false)
        close()
        moveTo(left, height - CornerSize)
        arcTo(Rect(left, height - CornerSize * 2f, across, height), 180f, -90f, false)
        lineTo(left, height)
        close()
    }
}

private class DoorPainter(
    private val colors: FridgeDoorColors,
    grain: ImageBitmap?,
    width: Float,
    private val height: Float,
) {
    val layout = FridgeDoorLayout(width, height)
    private val speck = grain?.let(::grainBrush)

    private val gasketRibs =
        List(4) {
            val left = it * GasketRib
            Brush.horizontalGradient(
                0f to colors.gasket[0],
                .45f to colors.gasket[1],
                1f to colors.gasket[2],
                startX = left,
                endX = left + GasketRib,
            )
        }

    private val steel =
        Brush.horizontalGradient(
            0f to colors.steel[0],
            .09f to colors.steel[1],
            .3f to colors.steel[2],
            1f to colors.steel[3],
            startX = 0f,
            endX = 14f,
        )
    private val groove =
        Brush.horizontalGradient(
            0f to colors.groove[0],
            .5f to colors.groove[1],
            1f to colors.groove[2],
            startX = 14f,
            endX = 16f,
        )
    private val ribs =
        List(3) {
            val left = 16f + it * RibPitch
            Brush.horizontalGradient(
                0f to colors.rib[0],
                .45f to colors.rib[1],
                1f to colors.rib[2],
                startX = left,
                endX = min(DoorDepth, left + RibPitch),
            )
        }
    private val edgeLight =
        Brush.horizontalGradient(
            0f to colors.glow.copy(alpha = .04f),
            .45f to colors.glow.copy(alpha = .18f),
            .8f to colors.glow.copy(alpha = .5f),
            1f to colors.glow.copy(alpha = .72f),
            startX = 0f,
            endX = DoorDepth,
        )

    private val shade =
        Brush.horizontalGradient(
            0f to FridgeDoorColors.Shade.copy(alpha = .26f),
            .5f to FridgeDoorColors.Shade.copy(alpha = .42f),
            1f to FridgeDoorColors.Shade.copy(alpha = .64f),
            startX = RevealStrip,
            endX = width,
        )
    private val spill =
        Brush.horizontalGradient(
            0f to colors.glow.copy(alpha = .95f),
            .07f to colors.glow.copy(alpha = .62f),
            .2f to colors.glow.copy(alpha = .34f),
            .42f to colors.glow.copy(alpha = .15f),
            .68f to colors.glow.copy(alpha = .05f),
            1f to colors.glow.copy(alpha = 0f),
            startX = RevealStrip,
            endX = RevealStrip + layout.doorWidth * .46f,
        )

    private val halo =
        Brush.radialGradient(
            0f to colors.glow.copy(alpha = .62f),
            .22f to colors.glow.copy(alpha = .36f),
            .48f to colors.glow.copy(alpha = .16f),
            .74f to colors.glow.copy(alpha = .045f),
            1f to colors.glow.copy(alpha = 0f),
            center = Offset(0f, height / 2f),
            radius = HaloRadius,
        )

    fun DrawScope.gasket(free: Float, seal: Float) {
        val wide = max(0f, free + 1f) * seal
        if (wide <= .2f) return
        translate(left = free + 1f - wide) {
            scale(wide / GasketWidth, 1f, Offset.Zero) {
                gasketRibs.forEachIndexed { i, rib ->
                    val left = i * GasketRib
                    val across = min(GasketRib + .3f, GasketWidth - left)
                    drawRect(rib, Offset(left, 0f), Size(across, height))
                }
            }
        }
    }

    fun DrawScope.edge(light: Float) {
        drawRect(steel, Offset.Zero, Size(14f, height))
        drawRect(groove, Offset(14f, 0f), Size(2f, height))
        ribs.forEachIndexed { i, rib ->
            val left = 16f + i * RibPitch
            drawRect(rib, Offset(left, 0f), Size(min(DoorDepth, left + RibPitch) - left, height))
        }
        speck?.let { drawRect(it, size = Size(DoorDepth, height), alpha = EdgeGrain) }
        if (light > 0f) drawRect(edgeLight, size = Size(DoorDepth, height), alpha = min(1f, light))
    }

    fun DrawScope.veils(pose: FridgeDoorPose) {
        val turned = smooth(0f, MaxAngle, pose.angle)
        val spilt = pose.light * lerp(.95f, .5f, turned) + .22f * max(0f, pose.pull) * pose.seal
        if (turned > 0f) veil(shade, layout.doorWidth, turned * .82f)
        if (spilt > 0f) veil(spill, layout.doorWidth * .46f, min(1f, spilt))
    }

    // Rounded as the page is; its far corners lie past the hinge, off the stage.
    private fun DrawScope.veil(brush: Brush, across: Float, alpha: Float) {
        drawRoundRect(
            brush,
            topLeft = Offset(RevealStrip, 0f),
            size = Size(across + CornerSize, height),
            cornerRadius = CornerRadius(CornerSize),
            alpha = alpha,
        )
    }

    fun DrawScope.halo(free: Float, angle: Float, light: Float) {
        val strength = light * lerp(colors.haloAjar, colors.haloOpen, smooth(0f, MaxAngle, angle))
        if (strength <= 0f) return
        val middle = height / 2f
        translate(left = free) {
            scale(1f, height * .6f / HaloRadius, Offset(0f, middle)) {
                drawCircle(halo, HaloRadius, Offset(0f, middle), alpha = min(1f, strength))
            }
        }
    }
}

private class Enamel(
    private val colors: FridgeDoorColors,
    grain: ImageBitmap?,
    private val width: Float,
    private val height: Float,
) {
    private val speck = grain?.let(::grainBrush)
    private val sheen =
        Brush.verticalGradient(
            0f to colors.sheen[0],
            .34f to colors.sheen[1],
            .7f to colors.sheen[2],
            1f to colors.sheen[3],
            startY = 0f,
            endY = height,
        )
    private val gleam =
        Brush.linearGradient(
            .3f to Color.White.copy(alpha = 0f),
            .5f to colors.gleam[0],
            .62f to colors.gleam[1],
            .78f to Color.White.copy(alpha = 0f),
            start = Offset(width * .2f, 0f),
            end = Offset(width * 1.05f, height * .5f),
        )
    private val rim =
        Brush.horizontalGradient(
            0f to colors.rim[0],
            .16f to colors.rim[1],
            .42f to colors.rim[2],
            1f to colors.rim[3],
            startX = 0f,
            endX = 9f,
        )

    private val tall = min(118f, height * .2f)
    private val top = height * .5f - tall / 2f
    private val scoop =
        Path().apply {
            val deep = PullDepth
            moveTo(0f, top)
            cubicTo(1f, top + 9f, deep, top + 8f, deep, top + 24f)
            lineTo(deep, top + tall - 24f)
            cubicTo(deep, top + tall - 8f, 1f, top + tall - 9f, 0f, top + tall)
            close()
        }
    private val outline =
        Path().apply {
            val deep = PullDepth + .5f
            moveTo(.5f, top + tall + .5f)
            cubicTo(1.5f, top + tall - 8.5f, deep, top + tall - 7.5f, deep, top + tall - 24f)
            lineTo(deep, top + 24f)
        }
    private val hollow =
        Brush.horizontalGradient(
            0f to colors.pull[0],
            colors.pullMiddle to colors.pull[1],
            1f to colors.pull[2],
            startX = 0f,
            endX = PullDepth,
        )
    private val scoopLight =
        Brush.verticalGradient(
            0f to FridgeDoorColors.PullShade.copy(alpha = .5f),
            .2f to FridgeDoorColors.PullShade.copy(alpha = .06f),
            .8f to Color.White.copy(alpha = 0f),
            1f to colors.pullFoot,
            startY = top,
            endY = top + tall,
        )
    private val hairline = Stroke(width = 1f)

    fun DrawScope.draw() {
        val all = Size(width, height)
        drawRect(colors.app, size = all)
        drawRect(sheen, size = all)
        drawRect(gleam, size = all)
        speck?.let { drawRect(it, size = all, alpha = colors.grain) }
        drawRect(rim, size = Size(9f, height))
        clipRect(0f, top, PullDepth, top + tall) {
            drawPath(scoop, hollow)
            drawPath(scoop, scoopLight)
        }
        drawPath(outline, colors.pullOutline, style = hairline)
    }

    private companion object {
        const val PullDepth = 11f
    }
}

private fun grainBrush(tile: ImageBitmap): Brush =
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))

internal fun fridgeGrainImage(): ImageBitmap {
    var seed = 7L
    fun next(): Float {
        seed = seed * 16807L % 2147483647L
        return seed / 2147483647f
    }
    val pixels =
        IntArray(GrainTile * GrainTile) {
            val shade = if (next() > .5f) 0xffffff else 0
            ((next() * 255f).roundToInt() shl 24) or shade
        }
    return imageBitmapOf(pixels, GrainTile, GrainTile)
}

internal suspend fun loadFridgeGrain(): ImageBitmap =
    withContext(Dispatchers.Default) { fridgeGrainImage().also { it.prepareToDraw() } }

private fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
