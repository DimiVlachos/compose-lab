package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

// The glass a beat behind a rising photo, so the reflection leans.
internal val LaggingGlass =
    ghostScene(.532f, phiOf(.532f) / 2 - .12f, ChairPlace.Home, Velvet.Moss, Velvet.Moss, 1f)

internal val MovedChair =
    ghostScene(.72f, phiOf(.72f) / 2, ChairPlace(.4f, 3.5f), Velvet.Moss, Velvet.Moss, 1f)

// Read as a shader reads it: in pixels, smooth, clamped at the edges.
private class Texels(image: ImageBitmap) {
    val width = image.width
    val height = image.height
    val pixels = IntArray(width * height).also { image.readPixels(it) }

    fun at(x: Float, y: Float): FloatArray {
        val fx = (x - .5f).coerceIn(0f, width - 1f)
        val fy = (y - .5f).coerceIn(0f, height - 1f)
        val i = floor(fx).toInt()
        val j = floor(fy).toInt()
        val i2 = min(i + 1, width - 1)
        val j2 = min(j + 1, height - 1)
        return FloatArray(3) { c ->
            val shift = 16 - 8 * c
            fun texel(u: Int, v: Int) = (pixels[v * width + u] shr shift and 255) / 255f
            mix(
                mix(texel(i, j), texel(i2, j), fx - i),
                mix(texel(i, j2), texel(i2, j2), fx - i),
                fy - j,
            )
        }
    }
}

internal class GhostReference(art: GhostArt) {
    private val studio = Texels(art.studio)
    private val lampPicture = Texels(art.lamp)
    private val side = Texels(art.side)
    private val evening = Texels(art.evening)
    private val lit = Texels(art.lit)

    private fun uv(layout: GhostLayout, x: Float, y: Float, place: ChairPlace): Pair<Float, Float> {
        val m = layout.metre(place.z)
        return ((x - layout.width / 2) / m - place.x - SpriteLeft) / (SpriteRight - SpriteLeft) to
            (SpriteTop - (EyeHeight - (y - layout.horizon) / m)) / (SpriteTop - SpriteBottom)
    }

    private fun inside(u: Float, v: Float) = u in 0f..1f && v in 0f..1f

    // The cloth and the pile at a point of the sprite, part way between two velvets.
    private fun fabric(scene: GhostScene, u: Float, v: Float): Pair<FloatArray, FloatArray> {
        val w = wipeWeight(scene.wipe, u, v)
        return FloatArray(3) { mix(scene.from.cloth[it], scene.to.cloth[it], w) } to
            FloatArray(3) { mix(scene.from.sheen[it], scene.to.sheen[it], w) }
    }

    private fun studioAt(scene: GhostScene, u: Float, v: Float): FloatArray {
        if (!inside(u, v)) return FloatArray(4)
        val t = studio.at(u * studio.width, v * studio.height)
        val wood =
            if (t[2] > .004f) {
                (lampPicture.at(u * lampPicture.width, v * lampPicture.height)[2] / t[2]).coerceIn(
                    0f,
                    1f,
                )
            } else 0f
        val (cloth, pile) = fabric(scene, u, v)
        val out = FloatArray(4)
        for (c in 0 until 3) {
            out[c] = studioLight(cloth, pile, decodedLight(t[0]), decodedLight(t[1]), wood, c)
        }
        out[3] = t[2]
        return out
    }

    private fun inRoom(scene: GhostScene, u: Float, v: Float): FloatArray {
        if (!inside(u, v)) return FloatArray(4)
        val t = studio.at(u * studio.width, v * studio.height)
        val l = lampPicture.at(u * lampPicture.width, v * lampPicture.height)
        val s = side.at(u * side.width, v * side.height)
        val wood = if (t[2] > .004f) (l[2] / t[2]).coerceIn(0f, 1f) else 0f
        val (cloth, pile) = fabric(scene, u, v)
        val light = RoomLight(scene.place, scene.light)
        val out = FloatArray(4)
        for (c in 0 until 3) {
            out[c] =
                light.on(
                    cloth,
                    pile,
                    decodedLight(l[0]),
                    decodedLight(l[1]),
                    decodedLight(s[0]),
                    decodedLight(s[1]),
                    wood,
                    c,
                )
        }
        out[3] = t[2]
        return out
    }

    private fun roundedDistance(x: Float, y: Float): Float =
        hypot(max(x, 0f), max(y, 0f)) + min(max(x, y), 0f) - 14

    fun colour(
        layout: GhostLayout,
        scene: GhostScene,
        dark: Boolean,
        px: Int,
        py: Int,
        density: Float,
    ): IntArray {
        val backdrop = if (dark) BackdropDark else BackdropLight
        val w = layout.width
        val h = layout.height
        val x = (px + .5f) / density
        val y = (py + .5f) / density
        val pixel = 1 / density
        val colour = FloatArray(3)
        val photo = layout.hinge(x, y, scene.phi)
        val phX = photo?.x ?: 0f
        val phY = photo?.down ?: -1e4f
        val phReach = photo?.reach ?: 0f
        var pin =
            (1 - smoothStep(h - pixel, h + pixel, phY)) *
                (if (phY >= 0) 1f else 0f) *
                (if (phX in 0f..w) 1f else 0f)
        if (scene.phi < .002f) pin = 1f
        if (pin < 1) room(layout, scene, backdrop, x, y, pixel, phY, phReach, colour)
        if (pin > 0) {
            val sx = if (scene.phi < .002f) x else phX
            val sy = if (scene.phi < .002f) y else phY
            val print = print(layout, scene, backdrop, sx, sy)
            for (c in 0 until 3) colour[c] = mix(colour[c], print[c], pin)
        }
        val cx = px + .5f
        val cy = py + .5f
        val grain = fraction(52.9829189f * fraction(cx * .06711056f + cy * .00583715f))
        return IntArray(3) {
            ((tone(colour[it]) + (grain - .5f) / 200).coerceIn(0f, 1f) * 255).roundToInt()
        }
    }

    private fun fraction(x: Float) = x - floor(x)

    // The photo itself, at a point of its own plane.
    private fun print(
        layout: GhostLayout,
        scene: GhostScene,
        backdrop: Array<FloatArray>,
        x: Float,
        y: Float,
    ): FloatArray {
        val w = layout.width
        val h = layout.height
        val wall = layout.horizon + EyeHeight * layout.focal / 4.4f
        val sweep = smoothStep(wall - 70, wall + 90, y)
        val vx = (x - w * .40f) / h
        val vy = (y - h * .42f) / h
        var shade = 1.10f - .34f * (vx * vx + vy * vy)
        if (y > layout.horizon + 4) {
            val floor = layout.floorAt(x, y)
            val out = FloatArray(2)
            floorShade(floor.x, floor.z, ChairPlace.Home, StudioShadow, out)
            val near = 1 - smoothStep(3.6f, 4.6f, floor.z)
            shade *= (1 - .60f * out[0] * near) * (1 - .40f * out[1] * near)
        }
        val (u, v) = uv(layout, x, y, ChairPlace.Home)
        val chair = studioAt(scene, u, v)
        val dim = mix(1f, .80f, sin(scene.phi))
        val rim = (1 - smoothStep(0f, 2.2f, h - y)) * smoothStep(.03f, .2f, scene.phi)
        val dusk = floatArrayOf(.012f, .013f, .012f)
        val edge = floatArrayOf(.5f, .55f, .5f)
        return FloatArray(3) { c ->
            val studioWall = mix(backdrop[0][c], backdrop[1][c], sweep) * shade
            val behind = mix(studioWall, dusk[c], scene.backdrop * .94f)
            (behind * (1 - chair[3]) + chair[c]) * dim + edge[c] * rim
        }
    }

    private fun room(
        layout: GhostLayout,
        scene: GhostScene,
        backdrop: Array<FloatArray>,
        x: Float,
        y: Float,
        pixel: Float,
        photoDown: Float,
        photoReach: Float,
        colour: FloatArray,
    ) {
        val w = layout.width
        val h = layout.height
        val f = layout.focal
        val theta = scene.theta
        val hit = layout.hinge(x, y, theta)
        val gx = (hit?.x ?: 0f) - w / 2
        val gy = hit?.down ?: -1e4f
        val pw = pixel / max(hit?.reach ?: 0f, .4f)
        val half = layout.glassHalfWidth(theta)
        val depth = layout.glassDepth(theta)
        var gd = roundedDistance(abs(gx) - half + 14, gy - depth + 14)
        if (gy < 0) gd = 1e3f
        val on = smoothStep(.02f, .16f, theta)
        val inside = (1 - smoothStep(-pw, pw, gd)) * on
        val strip = inside * 5 * smoothStep(-9f, -1f, gd)
        val rx = x + sign(gx) * strip
        val ry = y - 2.6f * sin(theta) * inside + strip
        val roomX = ((rx - w / 2) / f + RoomReachSide) * (1009 / .9f)
        val roomY = ((ry - layout.horizon) / f + RoomReachUp) * 1121f
        val a = evening.at(roomX, roomY)
        val b = lit.at(roomX, roomY)
        val shade = FloatArray(2)
        if (scene.solid > 0 && y > layout.horizon + 4) {
            val fz = EyeHeight * f / (y - layout.horizon)
            val fx = (x - w / 2) * fz / f
            floorShade(fx, fz, scene.place, RoomShadow, shade)
            val near = 1 - smoothStep(5.05f, 5.2f, fz)
            shade[0] *= near
            shade[1] *= near
        }
        val solid = scene.solid
        val light = scene.light
        val tint = floatArrayOf(.90f, .935f, .915f)
        for (c in 0 until 3) {
            colour[c] =
                decodedLight(a[c]) * (1 - shade[0] * .84f * solid) * (1 - shade[1] * .35f * solid) +
                    decodedLight(b[c]) *
                        light.pow(1.25f) *
                        .74f *
                        (1 - shade[0] * .85f * solid) *
                        (1 - shade[1] * .86f * solid)
            colour[c] *= mix(1f, tint[c], inside)
        }
        val (u, v) = uv(layout, x, y, scene.place)
        var chair = FloatArray(4)
        var gained = 0f
        if (solid > 0 && inside(u, v)) {
            chair = inRoom(scene, u, v)
            gained = solidAt(solid, 1 - v)
        }
        if (inside > 0) {
            val image = layout.hinge(x, y, scene.psi)
            val ix = image?.x ?: 0f
            val iy = image?.down ?: -1e4f
            val up = smoothStep(-40f, 20f, iy) * (if (iy >= 0) 1f else 0f)
            val wash = FloatArray(3) { mix(backdrop[0][it], BackdropInDark, scene.backdrop) }
            val reflected = wash.copyOf()
            if (solid < 1) {
                val (u1, v1) = uv(layout, ix, iy, scene.place)
                val (u2, v2) = uv(layout, ix + 2.2f, iy - 3.6f, scene.place)
                val first = studioAt(scene, u1, v1)
                val second = studioAt(scene, u2, v2)
                val keep = 1 - smoothStep(.9f, 1f, solid)
                for (c in 0 until 3) {
                    reflected[c] +=
                        ((first[c] - first[3] * wash[c]) * .8f +
                            (second[c] - second[3] * wash[c]) * .2f) * keep
                }
            }
            for (c in 0 until 3) {
                colour[c] += reflected[c] * scene.ghost * inside * up * (1 - gained * chair[3])
            }
        }
        for (c in 0 until 3) colour[c] = colour[c] * (1 - chair[3] * gained) + chair[c] * gained
        glass(layout, scene, gx, gy, gd, inside, on, colour)
        val top = 1 - .62f * (1 - smoothStep(18f, 118f, y)) * smoothStep(.3f, 1.3f, scene.phi)
        val hang = photoDown - h
        val below =
            if (hang >= 0 && photoReach <= 1 && photoReach >= .01f) {
                1 - .42f * exp(-hang / 46) * smoothStep(0f, .06f, scene.phi)
            } else 1f
        for (c in 0 until 3) colour[c] *= top * below
    }

    private fun glass(
        layout: GhostLayout,
        scene: GhostScene,
        gx: Float,
        gy: Float,
        gd: Float,
        inside: Float,
        on: Float,
        colour: FloatArray,
    ) {
        val theta = scene.theta
        val light = scene.light
        val half = layout.glassHalfWidth(theta)
        val depth = layout.glassDepth(theta)
        val along = (gx * .8f + gy * .45f) / layout.height
        val wide = (along - mix(-.75f, .30f, theta / .785f)) / .16f
        val thin = (along - mix(-.55f, .47f, theta / .785f)) / .05f
        val streak =
            (.030f * exp(-wide * wide) + .022f * exp(-thin * thin)) * inside * (1 - .92f * light)
        val rim = (gd + 2.2f) / 1.5f
        val edge = if (gd <= 0) exp(-rim * rim) else 0f
        val bottom = smoothStep(depth - 40, depth - 4, gy)
        val line = edge * inside * mix(.16f, .40f, bottom) * mix(1f, .42f, light)
        val glint = floatArrayOf(.80f, .92f, .95f)
        val green = floatArrayOf(.62f, .86f, .80f)
        for (c in 0 until 3) colour[c] += glint[c] * streak + green[c] * line
        val thick = 8 * sin(theta)
        val under = roundedDistance(abs(gx) - half + 14, gy - thick - depth + 14)
        val face =
            (1 - smoothStep(-.5f, .5f, under)) *
                smoothStep(-.5f, .5f, gd) *
                on *
                (if (gy >= depth * .5f) 1f else 0f)
        val shine = .5f + .5f * sin(gx * .018f + theta * 5)
        val body = floatArrayOf(.10f, .24f, .20f)
        val lift = floatArrayOf(.62f, .86f, .78f)
        for (c in 0 until 3) {
            val side = body[c] + lift[c] * (.34f + .5f * shine * shine * shine) + colour[c] * .4f
            colour[c] = mix(colour[c], side * mix(.8f, .62f, light), face * mix(.86f, .62f, light))
        }
    }
}
