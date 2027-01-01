package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.core.presentation.components.perspective.Homography
import dev.dimvlachos.lab.core.presentation.components.secretmirror.MeshBatch
import dev.dimvlachos.lab.core.presentation.ui.GeodeColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val Roundness = 2.35f
private const val CameraDistance = 7f

// The solid's half is this many cells round and from its cut face to its tip.
private const val Around = 48
private const val Along = 24
private const val Stride = Around + 1
private const val Vertices = Stride * (Along + 1)
private const val Pole = Along * Stride
private const val Triangles = (Along - 1) * Around * 2 + Around

internal const val GeodeRimPoints = Stride

// The rim's points towards the viewer of the closed stone, at z of 0 and more.
private const val FrontFrom = 12
private const val FrontTo = 36

// The glow stops short of the two ends, where a wide line would leave the stone.
private const val GlowInset = 3

// The faces' pictures: the opened page seen straight on, the stone's centre in the middle.
private const val FaceAcross = 336f
private const val FaceDown = 474f
private const val FaceTexels = 300f

// The five lights the faces were lit under, in their files' order: at rest, then the corners of the
// light's range.
internal val GeodeFaceLights =
    listOf(
        GeodeLight.Rest,
        GeodeLight(-1.15f, 1f),
        GeodeLight(1.15f, 1f),
        GeodeLight(1.15f, -1f),
        GeodeLight(-1.15f, -1f),
    )

// The share of each picture in the face under [light]. Four triangles meet at the resting light,
// one to each side of the range, and the share is the light's place in its triangle.
internal fun geodeFaceWeights(light: GeodeLight, into: FloatArray = FloatArray(5)): FloatArray {
    val x = light.x.coerceIn(-1.15f, 1.15f)
    val y = light.y.coerceIn(-1f, 1f)
    val rest = GeodeLight.Rest
    into.fill(0f)
    for (i in 1..4) {
        val next = i % 4 + 1
        val a = GeodeFaceLights[i]
        val b = GeodeFaceLights[next]
        val ax = a.x - rest.x
        val ay = a.y - rest.y
        val bx = b.x - rest.x
        val by = b.y - rest.y
        val det = ax * by - bx * ay
        val first = ((x - rest.x) * by - bx * (y - rest.y)) / det
        val second = (ax * (y - rest.y) - (x - rest.x) * ay) / det
        if (first >= -1e-4f && second >= -1e-4f && first + second <= 1.0001f) {
            into[i] = max(0f, first)
            into[next] = max(0f, second)
            into[0] = max(0f, 1f - into[i] - into[next])
            val sum = into[0] + into[i] + into[next]
            for (at in into.indices) into[at] /= sum
            return into
        }
    }
    into[0] = 1f
    return into
}

// How far down the screen the closed seam runs at [x] units across, fading as the stone grows.
internal fun geodeBend(x: Float): Float = .024f * sin(3.4f * x + .8f) + .012f * sin(9.1f * x)

internal fun geodeSeamDrop(x: Float, grow: Float): Float =
    -geodeBend(x) * (1f - smoothStep(0f, .5f, grow))

// Takes the px of a face's picture to the screen, for the half above the hinge (-1) or below (1).
internal fun geodeFaceProjection(pose: GeodePose, half: Int, into: FloatArray): FloatArray {
    val texel = pose.unit / FaceTexels
    val c = cos(pose.tilt)
    val s = sin(pose.tilt)
    val open = sin(pose.hinge)
    val ux = c * texel
    val uy = s * texel
    val vx = -s * open * texel
    val vy = c * open * texel
    val vz = -half * cos(pose.hinge) * texel
    return Homography.of(
        ox = pose.center.x - ux * FaceAcross - vx * FaceDown,
        oy = pose.center.y - uy * FaceAcross - vy * FaceDown,
        oz = -vz * FaceDown,
        ux = ux,
        uy = uy,
        uz = 0f,
        vx = vx,
        vy = vy,
        vz = vz,
        cx = pose.center.x,
        cy = pose.center.y,
        perspective = CameraDistance * pose.unit,
        out = into,
    )
}

// The picture's own px for each point of the rim on screen, so the face's edge runs through the
// skin's vertices however the closed seam bends them.
internal fun geodeFaceOutline(projection: FloatArray, rim: FloatArray, into: FloatArray) {
    for (i in 0 until GeodeRimPoints) {
        val at = Homography.unproject(projection, Offset(rim[2 * i], rim[2 * i + 1])) ?: Offset.Zero
        into[2 * i] = at.x
        into[2 * i + 1] = at.y
    }
}

private fun shadeOf(x: Float, y: Float, z: Float): Float {
    val facing = (-.50f * x + .60f * y + .62f * z) / SunLength
    return (.34f + .80f * smoothStep(-.35f, 1f, facing)) * lerp(.5f, 1f, smoothStep(0f, .62f, z))
}

private val SunLength = sqrt(.50f * .50f + .60f * .60f + .62f * .62f)

// The black laid over the skin's colour: its alpha is one minus the shade, looked up by the normal,
// in a tile for each step of the stone's growth, which dims it towards the sand's.
private const val ShadeTile = 64
private const val ShadeColumns = 4
private const val ShadeLevels = ShadeColumns * ShadeColumns
private const val ShadeRadius = 31.5f
private const val SkinGain = 1.2f

private fun shadeAtlas(sandDim: Float): ImageBitmap {
    val side = ShadeTile * ShadeColumns
    val pixels =
        IntArray(side * side) {
            val x = it % side
            val y = it / side
            val level = y / ShadeTile * ShadeColumns + x / ShadeTile
            val dim = lerp(1f, lerp(sandDim, 1f, .45f), level / (ShadeLevels - 1f))
            var nx = (x % ShadeTile + .5f - ShadeTile / 2) / ShadeRadius
            var ny = -(y % ShadeTile + .5f - ShadeTile / 2) / ShadeRadius
            val length = hypot(nx, ny)
            if (length > 1f) {
                nx /= length
                ny /= length
            }
            val nz = sqrt(max(0f, 1f - nx * nx - ny * ny))
            val shade = (shadeOf(nx, ny, nz) * dim / SkinGain).coerceIn(0f, 1f)
            ((1f - shade) * 255f).roundToInt() shl 24
        }
    return imageBitmapOf(pixels, side, side)
}

// image is the skin in plain colour under an octahedral map, colour its mean.
internal class GeodeSkin(val image: ImageBitmap, val colour: Color)

// packed holds the albedo in red and the bumps' tilt of the octahedral normal in green and blue.
// The bumps are lit here for the closed stone, the pose they show in.
internal fun litSkin(packed: IntArray, side: Int): GeodeSkin {
    var red = 0f
    var green = 0f
    var blue = 0f
    val normal = FloatArray(3)
    val encoded = FloatArray(2)
    val pixels =
        IntArray(side * side) {
            val texel = packed[it]
            val albedo = (texel shr 16 and 255) / 255f
            octDecode(
                (it % side + .5f) / side * 2f - 1f,
                (it / side + .5f) / side * 2f - 1f,
                normal,
            )
            superNormal(
                normal[0],
                normal[1] * GeodeShape.Height,
                normal[2] * GeodeShape.Depth,
                normal,
            )
            val plain = shadeOf(normal[0], -normal[1], normal[2])
            octEncode(normal, encoded)
            octDecode(
                encoded[0] + ((texel shr 8 and 255) / 255f - .5f) * .5f,
                encoded[1] + ((texel and 255) / 255f - .5f) * .5f,
                normal,
            )
            val gain = albedo * shadeOf(normal[0], -normal[1], normal[2]) / plain * SkinGain
            val r = (gain * 1.02f).coerceIn(0f, 1f)
            val g = (gain * .987f).coerceIn(0f, 1f)
            val b = (gain * .953f * .97f).coerceIn(0f, 1f)
            red += r
            green += g
            blue += b
            (255 shl 24) or
                ((r * 255f).roundToInt() shl 16) or
                ((g * 255f).roundToInt() shl 8) or
                (b * 255f).roundToInt()
        }
    val count = side * side * SkinGain
    return GeodeSkin(
        imageBitmapOf(pixels, side, side).sent(),
        Color(red / count, green / count, blue / count),
    )
}

private fun octEncode(n: FloatArray, into: FloatArray) {
    val sum = abs(n[0]) + abs(n[1]) + abs(n[2])
    var x = n[0] / sum
    var y = n[1] / sum
    if (n[2] < 0f) {
        val folded = (1f - abs(y)) * if (x < 0f) -1f else 1f
        y = (1f - abs(x)) * if (y < 0f) -1f else 1f
        x = folded
    }
    into[0] = x
    into[1] = y
}

private fun octDecode(x: Float, y: Float, into: FloatArray) {
    val z = 1f - abs(x) - abs(y)
    var nx = x
    var ny = y
    if (z < 0f) {
        nx = (1f - abs(y)) * if (x < 0f) -1f else 1f
        ny = (1f - abs(x)) * if (y < 0f) -1f else 1f
    }
    val length = sqrt(nx * nx + ny * ny + z * z)
    into[0] = nx / length
    into[1] = ny / length
    into[2] = z / length
}

// The surface's normal at a point, leaving its wobble out, as the shader does.
private fun superNormal(x: Float, y: Float, z: Float, into: FloatArray) {
    val ax = max(abs(x), 1e-4f)
    val ay = max(abs(y) / GeodeShape.Height, 1e-4f)
    val az = max(abs(z) / GeodeShape.Depth, 1e-4f)
    val r = (ax.pow(Roundness) + ay.pow(Roundness) + az.pow(Roundness)).pow(1f / Roundness)
    val gx = (ax / r).pow(Roundness - 1f) * if (x < 0f) -1f else 1f
    val gy = (ay / r).pow(Roundness - 1f) / GeodeShape.Height * if (y < 0f) -1f else 1f
    val gz = (az / r).pow(Roundness - 1f) / GeodeShape.Depth * if (z < 0f) -1f else 1f
    val length = sqrt(gx * gx + gy * gy + gz * gz)
    into[0] = gx / length
    into[1] = gy / length
    into[2] = gz / length
}

// One half of the solid. Its first ring of vertices is the cut face's outline, and both halves are
// the same solid, so one mesh is shaped for each in turn.
internal class GeodeSkinMesh {
    private val points = FloatArray(Vertices * 3)
    private val normals = FloatArray(Vertices * 3)
    private val skinAbove = FloatArray(Vertices * 2)
    private val skinBelow = FloatArray(Vertices * 2)
    private val corners = IntArray(Triangles * 3)
    private val facing = BooleanArray(Triangles)

    // For each edge, its two ends and the one or two triangles that share it, -1 where there is
    // one.
    private val edges: IntArray

    val positions = FloatArray(Vertices * 2)
    val shade = FloatArray(Vertices * 2)
    val front = ShortArray(Triangles * 3)
    val silhouette = Path()

    // The cut face's own edges facing the viewer. On the closed stone they are the seam.
    val rim = Path()

    init {
        val normal = FloatArray(3)
        for (ring in 0..Along) {
            val up = ring * (PI / 2 / Along).toFloat()
            for (column in 0..Around) {
                val round = column * (2 * PI / Around).toFloat() - (PI / 2).toFloat()
                val x = cos(round) * cos(up)
                val y = sin(up) * GeodeShape.Height
                val z = sin(round) * cos(up) * GeodeShape.Depth
                var reach = 1f
                repeat(12) { reach /= GeodeShape.rho(x * reach, y * reach, z * reach) }
                val at = ring * Stride + column
                points[3 * at] = x * reach
                points[3 * at + 1] = y * reach
                points[3 * at + 2] = z * reach
                superNormal(x * reach, y * reach, z * reach, normal)
                normal.copyInto(normals, 3 * at)
                // The first and last columns meet at the back, on two sides of the map's fold.
                val across =
                    when (column) {
                        0 -> 1e-5f
                        Around -> -1e-5f
                        else -> x * reach
                    }
                val deep = max(y * reach, 1e-5f)
                val above = GeodeShape.skinAt(across, -deep, z * reach)
                val below = GeodeShape.skinAt(across, deep, z * reach)
                skinAbove[2 * at] = above.x
                skinAbove[2 * at + 1] = above.y
                skinBelow[2 * at] = below.x
                skinBelow[2 * at + 1] = below.y
            }
        }
        var next = 0
        fun triangle(a: Int, b: Int, c: Int) {
            corners[next++] = a
            corners[next++] = b
            corners[next++] = c
        }
        for (ring in 0 until Along) {
            for (column in 0 until Around) {
                val a = ring * Stride + column
                val c = a + Stride
                triangle(a, a + 1, c)
                if (ring < Along - 1) triangle(c, a + 1, c + 1)
            }
        }
        fun same(vertex: Int) =
            when {
                vertex >= Pole -> Pole
                vertex % Stride == Around -> vertex - Around
                else -> vertex
            }
        val found = LinkedHashMap<Int, IntArray>()
        for (t in 0 until Triangles) {
            for (side in 0..2) {
                val a = corners[3 * t + side]
                val b = corners[3 * t + (side + 1) % 3]
                val low = minOf(same(a), same(b))
                val high = maxOf(same(a), same(b))
                if (low == high) continue
                val edge = found.getOrPut(low * Vertices + high) { intArrayOf(a, b, -1, -1) }
                edge[if (edge[2] < 0) 2 else 3] = t
            }
        }
        edges = IntArray(found.size * 4)
        found.values.forEachIndexed { i, edge -> edge.copyInto(edges, 4 * i) }
    }

    fun skin(half: Int): FloatArray = if (half < 0) skinAbove else skinBelow

    // Turns and projects the half as the shader does, and keeps the triangles that face the viewer.
    fun shape(pose: GeodePose, half: Int) {
        val st = sin(pose.hinge)
        val ct = cos(pose.hinge)
        val c = cos(pose.tilt)
        val s = sin(pose.tilt)
        val closed = 1f - smoothStep(0f, .5f, pose.grow)
        val level = (smoothStep(.1f, .9f, pose.grow) * (ShadeLevels - 1)).roundToInt()
        val tileX = (level % ShadeColumns * ShadeTile + ShadeTile / 2).toFloat()
        val tileY = (level / ShadeColumns * ShadeTile + ShadeTile / 2).toFloat()
        for (i in 0 until Vertices) {
            val x = points[3 * i]
            val y = points[3 * i + 1]
            val fromHinge = points[3 * i + 2] + GeodeShape.Depth
            val down = y * ct + fromHinge * st
            val towards = fromHinge * ct - y * st
            val k = CameraDistance / (CameraDistance - towards)
            val across = x * k
            val bend = if (closed > 0f) -geodeBend(across) * closed else 0f
            val below = half * down * k + bend
            positions[2 * i] = pose.center.x + (c * across - s * below) * pose.unit
            positions[2 * i + 1] = pose.center.y + (s * across + c * below) * pose.unit

            var nx = normals[3 * i]
            var ny = (normals[3 * i + 1] * ct + normals[3 * i + 2] * st) * -half
            if (normals[3 * i + 2] * ct - normals[3 * i + 1] * st < 0f) {
                val length = max(hypot(nx, ny), 1e-4f)
                nx /= length
                ny /= length
            }
            shade[2 * i] = tileX + nx * ShadeRadius
            shade[2 * i + 1] = tileY - ny * ShadeRadius
        }
        var count = 0
        for (t in 0 until Triangles) {
            val a = corners[3 * t]
            val b = corners[3 * t + 1]
            val d = corners[3 * t + 2]
            val ax = positions[2 * a]
            val ay = positions[2 * a + 1]
            val area =
                (positions[2 * b] - ax) * (positions[2 * d + 1] - ay) -
                    (positions[2 * b + 1] - ay) * (positions[2 * d] - ax)
            facing[t] = area * half < 0f
            if (facing[t]) {
                front[count++] = a.toShort()
                front[count++] = b.toShort()
                front[count++] = d.toShort()
            }
        }
        front.fill(0, count)
        silhouette.reset()
        rim.reset()
        for (at in edges.indices step 4) {
            val one = facing[edges[at + 2]]
            val other = edges[at + 3]
            val outer = if (other < 0) one else one != facing[other]
            if (!outer) continue
            val a = edges[at]
            val b = edges[at + 1]
            val path = if (other < 0) rim else silhouette
            path.moveTo(positions[2 * a], positions[2 * a + 1])
            path.lineTo(positions[2 * b], positions[2 * b + 1])
        }
    }
}

private const val DiscSide = 128
private const val DiscReach = 1.35f
private const val LightSide = 128
private const val ThrownReach = 2.6f
private const val VignetteSide = 32
private const val HeartRadius = 102f

private fun discImage(alpha: Float, from: Float, to: Float): ImageBitmap =
    imageBitmapOf(
        IntArray(DiscSide * DiscSide) {
            val x = (it % DiscSide + .5f) / DiscSide * 2f - 1f
            val y = (it / DiscSide + .5f) / DiscSide * 2f - 1f
            val r = hypot(x, y) * DiscReach
            (alpha * (1f - smoothStep(from, to, r)) * 255f).roundToInt() shl 24
        },
        DiscSide,
        DiscSide,
    )

private fun hash(x: Float, y: Float): Float {
    var px = x * 123.34f
    var py = y * 345.45f
    px -= floor(px)
    py -= floor(py)
    val d = px * (px + 34.345f) + py * (py + 34.345f)
    px += d
    py += d
    val product = px * py
    return product - floor(product)
}

private fun noise(x: Float, y: Float): Float {
    val ix = floor(x)
    val iy = floor(y)
    val fx = (x - ix).let { it * it * (3f - 2f * it) }
    val fy = (y - iy).let { it * it * (3f - 2f * it) }
    return lerp(
        lerp(hash(ix, iy), hash(ix + 1f, iy), fx),
        lerp(hash(ix, iy + 1f), hash(ix + 1f, iy + 1f), fx),
        fy,
    )
}

// The light an open stone throws on the sand beside one half, at rest: the shader's rays, around
// an ellipse with ThrownReach of its radius to each side of the picture's middle.
private fun thrownLight(): ImageBitmap {
    val spinX = GeodeLight.Rest.x * .5f
    val spinY = -GeodeLight.Rest.y * .5f
    return imageBitmapOf(
        IntArray(LightSide * LightSide) {
            val x = ((it % LightSide + .5f) / LightSide * 2f - 1f) * ThrownReach
            val y = ((it / LightSide + .5f) / LightSide * 2f - 1f) * ThrownReach
            val ox = x * 1.06f
            val oy = y * 1.06f * GeodeShape.Depth
            val length = hypot(ox, oy)
            val dx = ox / max(length, .01f)
            val dy = oy / max(length, .01f)
            val n1 = noise(dx * 5.5f + spinX * 2f + 3f, dy * 5.5f + spinY * 2f + 3f)
            val n2 = noise(dx * 13f + spinX * 3f + 9f, dy * 13f + spinY * 3f + 9f)
            val n3 = noise(dx * 3.1f + dy * 1.7f + spinX, length * 3f + spinY)
            val ray = smoothStep(.45f, .95f, n1) * .7f + smoothStep(.55f, 1f, n2) * .6f * n3
            val from = hypot(x, y)
            val fall = exp(-max(0f, from - .95f) * 3f) * (1f - smoothStep(2f, ThrownReach, from))
            val warm = smoothStep(.35f, .65f, n3)
            // .45 is what the shader's multiple of the dusk sand comes to.
            val r = (lerp(.80f, 1f, warm) * ray * .9f + .52f * .40f) * fall * .45f
            val g = (lerp(.50f, .74f, warm) * ray * .9f + .32f * .40f) * fall * .45f
            val b = (lerp(.92f, .52f, warm) * ray * .9f + .60f * .40f) * fall * .45f
            val alpha = max(r, max(g, b)).coerceAtMost(1f)
            if (alpha < 1f / 255f) {
                0
            } else {
                ((alpha * 255f).roundToInt() shl 24) or
                    ((r / alpha).coerceAtMost(1f).times(255f).roundToInt() shl 16) or
                    ((g / alpha).coerceAtMost(1f).times(255f).roundToInt() shl 8) or
                    (b / alpha).coerceAtMost(1f).times(255f).roundToInt()
            }
        },
        LightSide,
        LightSide,
    )
}

// A printed photo at rest: a slight fall-off to the corners.
private fun vignette(): ImageBitmap =
    imageBitmapOf(
        IntArray(VignetteSide * VignetteSide) {
            val x = it % VignetteSide / (VignetteSide - 1f) - .5f
            val y = it / VignetteSide / (VignetteSide - 1f) - .5f
            (.30f * (x * x + y * y) * 255f).roundToInt() shl 24
        },
        VignetteSide,
        VignetteSide,
    )

private fun warmGlow(): Paint {
    val stops = listOf(0f, .2f, .35f, .5f, .65f, .8f, .95f, 1.02f)
    val colours = stops.map {
        val warm = 1f - smoothStep(.2f, .95f, it)
        Color(
            red = lerp(.62f, 1f, warm),
            green = lerp(.30f, .74f, warm),
            blue = lerp(.86f, .52f, warm),
            alpha = 1f - smoothStep(.25f, 1.02f, it),
        )
    }
    return Paint().apply {
        shader =
            RadialGradientShader(
                Offset.Zero,
                HeartRadius,
                colours,
                stops.map { it / 1.02f },
                TileMode.Clamp,
            )
        blendMode = BlendMode.Plus
    }
}

private val Halves = intArrayOf(-1, 1)

private val GlowWidths = floatArrayOf(.20f, .13f, .07f)

// The simple stone's mesh and the pictures its code works out, too slow to make in a frame.
internal class GeodeSimpleArt {
    val mesh = GeodeSkinMesh()
    val shadow = discImage(.62f, .64f, 1.29f).sent()
    val contact = discImage(.45f, .94f, 1.12f).sent()
    val light = thrownLight().sent()
    val vignette = vignette().sent()
    private val shades = HashMap<Float, ImageBitmap>()

    init {
        shade(GeodeColors.Light.sandDim)
        shade(GeodeColors.Dark.sandDim)
    }

    fun shade(sandDim: Float): ImageBitmap = shades.getOrPut(sandDim) { shadeAtlas(sandDim).sent() }
}

// The stone without shaders, for Android 12 and wherever one doesn't compile: the skin is a mesh of
// the same solid, the cut faces are pictures lit beforehand and laid on the opening page.
internal class GeodeStoneSimple(private val maps: GeodeSimpleMaps) {
    private val mesh = maps.art.mesh
    private val skin = MeshBatch(maps.skin.image, maps.skin.image.width.toFloat(), 0f)
    private var shadeDim = Float.NaN
    private var shade: MeshBatch? = null

    private val sand = ShaderBrush(ImageShader(maps.sand, TileMode.Repeated, TileMode.Repeated))
    private val shadow = maps.art.shadow
    private val contact = maps.art.contact
    private val light = ShaderBrush(smoothImageShader(maps.art.light))
    private val corners = ShaderBrush(smoothImageShader(maps.art.vignette))

    private val faces = maps.faces.map { Paint().apply { shader = smoothImageShader(it) } }
    private val veil = Paint()
    private val hole = Paint()
    private val holePath = Path()
    // Each crystal's outline with its sides, in the face picture's px.
    private val holes =
        GeodeShape.crystals.map { crystal ->
            geodeCutPolygon(crystal.planes, GeodeBevel).map {
                Offset(
                    FaceAcross + (crystal.center.x + it.x) * FaceTexels,
                    FaceDown + (crystal.center.y + it.y) * FaceTexels,
                )
            }
        }
    private val glow = warmGlow()
    private val weights = FloatArray(GeodeFaceLights.size)
    private val rims = Array(2) { FloatArray(GeodeRimPoints * 2) }
    private val projection = FloatArray(9)
    private val matrix = Matrix()
    private val outline = FloatArray(GeodeRimPoints * 2)
    private val facePath = Path()
    private val heartPath = Path()
    private val seamPath = Path()

    fun DrawScope.drawStone(frame: GeodeStoneFrame) {
        val pose = frame.pose
        val tile = pose.tile
        clipRect(tile.left - 1f, tile.top - 1f, tile.right + 1f, tile.bottom + 1f) {
            drawGround(frame)
            drawSkins(frame)
            drawSeam(frame)
            drawFaces(frame)
        }
    }

    private fun DrawScope.drawGround(frame: GeodeStoneFrame) {
        val pose = frame.pose
        val tile = pose.tile
        val dusk = smoothStep(0f, .8f, pose.grow)
        val dim = 1f - .30f * smoothStep(0f, 1f, frame.lift)
        drawRoundRect(
            brush = sand,
            topLeft = tile.topLeft,
            size = tile.size,
            cornerRadius = CornerRadius(pose.radius),
            colorFilter =
                ColorFilter.tint(
                    Color(
                        lerp(1f, .86f * frame.sandDim, dusk) * dim,
                        lerp(1f, .80f * frame.sandDim, dusk) * dim,
                        lerp(1f, frame.sandDim, dusk) * dim,
                    ),
                    BlendMode.Modulate,
                ),
        )
        val open = sin(pose.hinge)
        val tall = lerp(GeodeShape.Height, GeodeShape.Depth, open)
        val apart = GeodeShape.Depth * open
        val cast = lerp(1f, .8f, pose.grow)
        drawDiscs(pose, shadow, Offset(.13f, .15f) * cast, 1.05f, tall * 1.08f, apart * 1.08f)
        drawDiscs(pose, contact, Offset.Zero, 1.06f, tall * 1.06f, apart * 1.06f)
        if (frame.lit > .01f) drawThrownLight(pose, tall, apart * 1.06f, frame.lit)
        if (pose.grow < 1f) {
            val wide = tile.width / VignetteSide
            val high = tile.height / VignetteSide
            translate(tile.left, tile.top) {
                scale(wide, high, Offset.Zero) {
                    drawRoundRect(
                        brush = corners,
                        size = Size(VignetteSide.toFloat(), VignetteSide.toFloat()),
                        cornerRadius = CornerRadius(pose.radius / wide, pose.radius / high),
                        alpha = 1f - pose.grow,
                    )
                }
            }
        }
    }

    // The soft shape under each half, of which each draws only its own side of the line between
    // them, so that together they are the nearer of the two and never both.
    private fun DrawScope.drawDiscs(
        pose: GeodePose,
        image: ImageBitmap,
        shift: Offset,
        radiusX: Float,
        radiusY: Float,
        apart: Float,
    ) {
        val far = pose.tile.width + pose.tile.height
        val x = pose.center.x + shift.x * pose.unit
        val middle = pose.center.y + shift.y * pose.unit
        val wide = radiusX * DiscReach * pose.unit
        val high = radiusY * DiscReach * pose.unit
        rotate(pose.tilt * (180f / PI.toFloat()), pose.center) {
            for (half in Halves) {
                clipRect(
                    left = x - far,
                    top = if (half < 0) middle - far else middle,
                    right = x + far,
                    bottom = if (half < 0) middle else middle + far,
                ) {
                    translate(x - wide, middle + half * apart * pose.unit - high) {
                        scale(2f * wide / DiscSide, 2f * high / DiscSide, Offset.Zero) {
                            drawImage(image)
                        }
                    }
                }
            }
        }
    }

    private fun DrawScope.drawThrownLight(pose: GeodePose, tall: Float, apart: Float, lit: Float) {
        val tile = pose.tile
        val wide = 2f * ThrownReach * 1.06f * pose.unit / LightSide
        val high = 2f * ThrownReach * tall * 1.06f * pose.unit / LightSide
        for (half in Halves) {
            clipRect(
                left = tile.left,
                top = if (half < 0) tile.top else pose.center.y,
                right = tile.right,
                bottom = if (half < 0) pose.center.y else tile.bottom,
            ) {
                // The upper half's rays are the lower's in a mirror.
                val down = high * half
                val left = pose.center.x - LightSide / 2 * wide
                val top = pose.center.y + half * apart * pose.unit - LightSide / 2 * down
                translate(left, top) {
                    scale(wide, down, Offset.Zero) {
                        val first = (tile.top - top) / down
                        val last = (tile.bottom - top) / down
                        drawRoundRect(
                            brush = light,
                            topLeft = Offset((tile.left - left) / wide, minOf(first, last)),
                            size = Size(tile.width / wide, abs(last - first)),
                            cornerRadius = CornerRadius(pose.radius / wide, pose.radius / high),
                            alpha = lit,
                            blendMode = BlendMode.Plus,
                        )
                    }
                }
            }
        }
    }

    private fun DrawScope.drawSkins(frame: GeodeStoneFrame) {
        val pose = frame.pose
        if (frame.sandDim != shadeDim) {
            shadeDim = frame.sandDim
            shade = MeshBatch(maps.art.shade(frame.sandDim), 1f, 0f)
        }
        // The mesh has no anti-aliasing, so a line in the rim's colour goes over its edge.
        val dim = lerp(1f, lerp(frame.sandDim, 1f, .45f), smoothStep(.1f, .9f, pose.grow))
        val colour = maps.skin.colour
        fun rim(share: Float) =
            Color(colour.red * share * dim, colour.green * share * dim, colour.blue * share * dim)
        val lit = rim(.62f)
        val dark = rim(.19f)
        val sunwards = Offset(-.64f, -.77f) * pose.unit
        Halves.forEachIndexed { i, half ->
            mesh.shape(pose, half)
            mesh.positions.copyInto(rims[i], endIndex = GeodeRimPoints * 2)
            drawIntoCanvas {
                skin.draw(it, mesh.positions, mesh.skin(half), mesh.front)
                shade?.draw(it, mesh.positions, mesh.shade, mesh.front)
            }
            val middle = pose.toScreen(Offset(0f, half * GeodeShape.Depth))
            val edge =
                Brush.linearGradient(
                    listOf(lit, dark),
                    start = middle + sunwards,
                    end = middle - sunwards,
                )
            val thin = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(mesh.silhouette, edge, style = thin)
            // Under the face's smoothed edge, which would otherwise let the sand through.
            val show = faceShows(pose)
            if (show > 0f) drawPath(mesh.rim, edge, alpha = show, style = thin)
        }
    }

    // A face seen edge on has no picture to show.
    private fun faceShows(pose: GeodePose): Float = smoothStep(.0005f, .03f, sin(pose.hinge))

    private fun frontRim(rim: FloatArray, inset: Int = 0) {
        seamPath.reset()
        for (i in FrontFrom + inset..FrontTo - inset) {
            if (i == FrontFrom + inset) seamPath.moveTo(rim[2 * i], rim[2 * i + 1])
            else seamPath.lineTo(rim[2 * i], rim[2 * i + 1])
        }
    }

    // The hairline of the closed stone, and the light in the crack as it opens.
    private fun DrawScope.drawSeam(frame: GeodeStoneFrame) {
        val pose = frame.pose
        val closed = 1f - smoothStep(0f, .10f, sin(pose.hinge))
        fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (closed > 0f) {
            frontRim(rims[1])
            drawPath(seamPath, Color.Black, alpha = .30f * closed, style = line(1.2f * density))
            translate(top = 1.6f * density) {
                drawPath(seamPath, Color.White, alpha = .07f * closed, style = line(1.2f * density))
            }
        }
        if (frame.spill > 0f) {
            val pink = Color(.92f, .62f, .80f)
            for (rim in rims) {
                frontRim(rim, GlowInset)
                for (width in GlowWidths) {
                    drawPath(
                        seamPath,
                        pink,
                        alpha = .09f * frame.spill,
                        style = line(width * pose.unit),
                        blendMode = BlendMode.Plus,
                    )
                }
            }
        }
    }

    private fun DrawScope.drawFaces(frame: GeodeStoneFrame) {
        val pose = frame.pose
        val show = faceShows(pose)
        if (show <= 0f) return
        val dim = 1f - .72f * smoothStep(0f, 1f, frame.lift)
        val bright = lerp(.10f, 1f, frame.lit) * dim
        val filter = ColorFilter.tint(Color(bright, bright, bright), BlendMode.Modulate)
        geodeFaceWeights(frame.light, weights)
        drawIntoCanvas { canvas ->
            Halves.forEachIndexed { i, half ->
                geodeFaceProjection(pose, half, projection)
                geodeFaceOutline(projection, rims[i], outline)
                trace(facePath, 0f, 0f, 1f, 1f)
                canvas.save()
                canvas.concat(Homography.toMatrix(projection, matrix))
                drawFace(canvas, filter, show)
                // Until its photos are there the face stays under dark amethyst.
                if (frame.photos < 1f) {
                    veil.color =
                        Color(
                            .11f * bright,
                            .055f * bright,
                            .19f * bright,
                            (1f - frame.photos.coerceIn(0f, 1f)) * .88f * show,
                        )
                    canvas.drawPath(facePath, veil)
                }
                drawHole(canvas, frame, half, bright, show)
                if (frame.spill > 0f) {
                    // In the shader's measure: from the face's middle, its depth counted as wide.
                    val middle = FaceDown + half * GeodeShape.Depth * FaceTexels
                    val across = FaceTexels / 100f
                    val down = half * GeodeShape.Depth * FaceTexels / 100f
                    trace(heartPath, FaceAcross, middle, across, down)
                    canvas.translate(FaceAcross, middle)
                    canvas.scale(across, down)
                    glow.alpha = .55f * frame.spill * show
                    canvas.drawPath(heartPath, glow)
                }
                canvas.restore()
            }
        }
    }

    // Bare amethyst where the lifted crystal was.
    private fun drawHole(
        canvas: Canvas,
        frame: GeodeStoneFrame,
        half: Int,
        bright: Float,
        show: Float,
    ) {
        val out = smoothStep(0f, .35f, frame.lift)
        if (out <= 0f || frame.lifted < 0) return
        val crystal = GeodeShape.crystals[frame.lifted]
        if ((if (crystal.half == 0) -1 else 1) != half) return
        holePath.reset()
        holes[frame.lifted].forEachIndexed { i, corner ->
            if (i == 0) holePath.moveTo(corner.x, corner.y) else holePath.lineTo(corner.x, corner.y)
        }
        holePath.close()
        hole.color = Color(.145f * bright, .072f * bright, .25f * bright, .92f * out * show)
        canvas.drawPath(holePath, hole)
    }

    // The outline as a path, from (x, y) in steps of (perX, perY) of the picture's px.
    private fun trace(path: Path, x: Float, y: Float, perX: Float, perY: Float) {
        path.reset()
        for (i in 0 until GeodeRimPoints - 1) {
            val px = (outline[2 * i] - x) / perX
            val py = (outline[2 * i + 1] - y) / perY
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
    }

    // Each picture over the ones before by its share of all so far, which leaves their mix.
    private fun drawFace(canvas: Canvas, filter: ColorFilter, show: Float) {
        var total = 0f
        for (i in weights.indices) {
            if (weights[i] < 1f / 255f) continue
            total += weights[i]
            val paint = faces[i]
            paint.alpha = weights[i] / total * show
            paint.colorFilter = filter
            canvas.drawPath(facePath, paint)
        }
    }
}
