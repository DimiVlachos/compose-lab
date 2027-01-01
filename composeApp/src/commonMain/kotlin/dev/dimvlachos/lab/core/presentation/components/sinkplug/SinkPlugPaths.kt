package dev.dimvlachos.lab.core.presentation.components.sinkplug

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

internal const val BasinHeight = 60f
internal const val BasinCorner = 22f

// The letters' stagger and each letter's share of the way from full to empty.
internal const val Spread = .40f
internal const val LetterSpan = .50f

private const val Travel = .56f
private const val Ring = 15f
private const val Turns = 8.9f
private const val Start = (-PI / 2 - .35).toFloat()

internal const val ChainLength = 47f
internal const val ChainSteps = 28
internal const val ChainBeads = 13

// The field's places in dp from its own top left corner, as the prototype lays them out.
internal class SinkPlugGeometry(val width: Float) {
    val drainX = width - 54f
    val drainY = 30f
    val parkX = width - 24f
    val parkY = 31f
    val anchorX = width - 27f
    val anchorY = 4.5f
    val textStart = 22f
    val textWidth = max(0f, drainX - 30f - textStart)
}

// Inline, as the bake calls it for every pixel and a debug build does not inline.
@Suppress("NOTHING_TO_INLINE")
internal inline fun smooth(from: Float, to: Float, value: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun mix(from: Float, to: Float, t: Float): Float = from + (to - from) * t

private fun ease(t: Float): Float =
    if (t < .5f) {
        4f * t * t * t
    } else {
        val back = -2f * t + 2f
        1f - back * back * back / 2f
    }

internal fun letterProgress(q: Float, delay: Float): Float =
    ((q - delay) / LetterSpan).coerceIn(0f, 1f)

internal class PathPoint {
    var x = 0f
    var y = 0f
    var turn = 0f
    var scale = 1f
}

// A letter speeds up towards the top of the whirlpool, then winds clockwise into the drain.
internal fun SinkPlugGeometry.letterPath(
    homeX: Float,
    homeY: Float,
    progress: Float,
    into: PathPoint,
) {
    if (progress <= 0f) {
        into.x = homeX
        into.y = homeY
        into.turn = 0f
        into.scale = 1f
        return
    }
    if (progress < Travel) {
        val endX = drainX + Ring * cos(Start)
        val endY = drainY + Ring * sin(Start)
        val u = progress / Travel
        val away = max(endX - homeX, 1f)
        val speed = min(Ring * Turns * .62f * Travel / (1f - Travel), away * 2.7f)
        val k = u * u * (3f - 2f * u)
        into.x = homeX + (endX - homeX) * k + speed * (u * u * u - u * u)
        into.y = homeY + (endY - homeY) * smooth(.15f, 1f, u)
        into.turn = .25f * k
        into.scale = 1f
        return
    }
    val s = (progress - Travel) / (1f - Travel)
    val angle = Start + Turns * (.62f * s + .38f * s * s)
    val radius = Ring * (1f - s).pow(.86f)
    into.x = drainX + radius * cos(angle)
    into.y = drainY + radius * sin(angle)
    into.turn = .25f + angle - Start
    into.scale = mix(1f, .2f, s.pow(1.5f)) * (1f - smooth(.9f, 1f, s))
}

internal class LetterPose {
    var x = 0f
    var y = 0f
    var scale = 1f
    var turn = 0f
    var alpha = 0f
    var shadow = 0f
}

// [drop] below 1 is a letter still falling in, [gone] above 0 one that was deleted. [spare] is how
// much further than a letter's own edge a joined word's is from its middle: it fades by its edges.
internal fun SinkPlugGeometry.poseLetter(
    point: PathPoint,
    progress: Float,
    drop: Float,
    gone: Float,
    time: Float,
    seed: Int,
    wave: Float,
    slope: Float,
    still: Boolean,
    into: LetterPose,
    spare: Float = 0f,
) {
    val fallen = max(drop, 0f)
    val afloat = if (progress > 0f) 1f - smooth(0f, .3f, progress) else 1f
    val bob = if (still) 0f else afloat
    val falling = 1f - ease(fallen)
    val hash = sin(seed * 78.233f) * 43758.5f
    val lean = (hash - kotlin.math.floor(hash) - .5f) * .09f
    val rightFade =
        if (progress > 0f) 1f
        else ((textStart + textWidth + 8f - point.x + spare) / 8f).coerceIn(0f, 1f)
    val edge = ((point.x + spare - 13f) / 9f).coerceIn(0f, 1f) * rightFade
    into.x = point.x
    into.y =
        point.y + sin(time * 1.7f + seed * 1.9f) * .75f * bob -
            wave * 1.5f * afloat -
            falling * 15f + gone * 3f
    into.scale = max(.01f, point.scale * (1f + falling * .22f) * (1f - gone * .28f))
    into.turn =
        lean * afloat +
            (slope * .5f).coerceIn(-.2f, .2f) * afloat +
            sin(time * 1.2f + seed) * .018f * bob +
            point.turn
    into.alpha =
        (1f - gone) * smooth(0f, .35f, fallen) * edge * (point.scale * 4f - .5f).coerceIn(0f, 1f)
    into.shadow =
        (1f - gone) * smooth(.5f, 1f, fallen) * edge * (point.scale * 2f - .3f).coerceIn(0f, 1f)
}

// How far inside the basin's rim the water stands: lower as it drains.
internal fun waterInset(level: Float): Float = 8.2f + 4f * smooth(0f, .55f, level)

// The waterline's distance from the drain, below 0 once nothing is wet. The prototype's numbers,
// grown with a basin wider than its own so the full one stays wet to its far end.
internal fun SinkPlugGeometry.waterRadius(level: Float): Float {
    if (level >= 1f) return -20f
    val reach = max(1f, drainX / 326f)
    if (level < Spread) return (430f - 130f * smooth(0f, Spread, level)) * reach
    val p = (level - Spread) / (1f - Spread)
    val a = .62f
    return if (p < a) {
        mix(300f * reach, 34f, p / a * (.55f + .45f * p / a))
    } else {
        34f * (1f - (p - a) / (1f - a))
    }
}

// The plug's chain, from the plug at (x[0], y[0]) to its anchor. It keeps its length: its slack is
// turned into a bow towards the open end of the basin.
internal class SinkPlugChain {
    val x = FloatArray(ChainSteps + 1)
    val y = FloatArray(ChainSteps + 1)
    val beadX = FloatArray(ChainBeads)
    val beadY = FloatArray(ChainBeads)

    fun hang(geometry: SinkPlugGeometry, plugX: Float, plugY: Float) {
        var low = 0f
        var high = 60f
        repeat(12) {
            val middle = (low + high) / 2f
            if (bow(geometry, plugX, plugY, middle) < ChainLength) low = middle else high = middle
        }
        val total = bow(geometry, plugX, plugY, low)
        var k = 1
        var walked = 0f
        for (bead in 0 until ChainBeads) {
            val target = total * (bead + .9f) / (ChainBeads + .2f)
            while (k < ChainSteps && walked + link(k) < target) walked += link(k++)
            val length = link(k)
            val f = (target - walked) / if (length == 0f) 1f else length
            beadX[bead] = mix(x[k - 1], x[k], f)
            beadY[bead] = mix(y[k - 1], y[k], f)
        }
    }

    private fun link(i: Int): Float = hypot(x[i] - x[i - 1], y[i] - y[i - 1])

    private fun bow(geometry: SinkPlugGeometry, plugX: Float, plugY: Float, b: Float): Float {
        val dx = geometry.anchorX - plugX
        val dy = geometry.anchorY - plugY
        val away = hypot(dx, dy).let { if (it == 0f) 1f else it }
        val nx = -dy / away
        val ny = dx / away
        val ax = plugX + dx * .05f + nx * b * 1.15f
        val ay = plugY + dy * .05f + ny * b * 1.15f
        val bx = plugX + dx * .86f + nx * b * .9f
        val by = plugY + dy * .86f + ny * b * .9f
        var length = 0f
        for (i in 0..ChainSteps) {
            val t = i / ChainSteps.toFloat()
            val u = 1f - t
            val k0 = u * u * u
            val k1 = 3f * u * u * t
            val k2 = 3f * u * t * t
            val k3 = t * t * t
            x[i] = k0 * plugX + k1 * ax + k2 * bx + k3 * geometry.anchorX
            y[i] = k0 * plugY + k1 * ay + k2 * by + k3 * geometry.anchorY
            if (i > 0) length += link(i)
        }
        // Exactly, whatever the sum of the weights rounds to.
        x[0] = plugX
        y[0] = plugY
        x[ChainSteps] = geometry.anchorX
        y[ChainSteps] = geometry.anchorY
        return length
    }
}
