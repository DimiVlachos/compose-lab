package dev.dimvlachos.lab.core.presentation.components.knittedwool

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val KnitGap = 11f

private const val Reach = 54f
private const val Near = 150f
private const val Still = .03f
private const val Highest = 2.4f
private const val Seen = .02f

// How far past a stirred point the cubic read, and the slope taken beside it, can feel it.
private const val Spread = 2 * KnitGap + 3

// The finger drives a fast part, which drives a slow one, so the wool springs most of the way back
// and then takes its time.
internal class KnitCloth(width: Float, height: Float) {
    val across = ceil(width / KnitGap).toInt() + 4
    val down = ceil(height / KnitGap).toInt() + 4
    private val fast = FloatArray(across * down * 3)
    private val slow = FloatArray(across * down * 3)
    private val lift = FloatArray(across * down)
    // x, y and z of each point, z up towards the eye. The first point lies a gap before the stage.
    val field = FloatArray(across * down * 3)
    private val aim = FloatArray(3)
    private val alongX = FloatArray(4)
    private val alongY = FloatArray(4)

    var calm = true
        private set

    private var left = 0f
    private var top = 0f
    private var right = -1f
    private var bottom = -1f

    private var pressed = false
    private var amount = 0f
    private var x = 0f
    private var y = 0f
    private var toX = 0f
    private var toY = 0f
    private var anchorX = 0f
    private var anchorY = 0f
    private var soft = 1f

    fun press(atX: Float, atY: Float, soft: Float) {
        pressed = true
        x = atX
        y = atY
        toX = atX
        toY = atY
        anchorX = atX
        anchorY = atY
        this.soft = soft
        calm = false
    }

    fun drag(atX: Float, atY: Float) {
        toX = atX
        toY = atY
    }

    fun release() {
        pressed = false
    }

    fun bump(atX: Float, atY: Float, by: Float) {
        val i = ((atX / KnitGap).roundToInt() + 1).coerceIn(0, across - 1)
        val j = ((atY / KnitGap).roundToInt() + 1).coerceIn(0, down - 1)
        val n = j * across + i
        lift[n] = (lift[n] + by).coerceAtMost(Highest)
        calm = false
    }

    fun step(h: Float, reduced: Boolean) {
        amount += ((if (pressed) 1f else 0f) - amount) * (1 - exp(-h * if (pressed) 16f else 9f))
        if (!pressed && amount < .002f) amount = 0f
        if (pressed) follow(h)
        if (calm && amount == 0f) return

        val pull = if (reduced) 0f else soft
        val shearX = (x - anchorX) * .42f * pull * amount
        val shearY = (y - anchorY) * .42f * pull * amount
        val rise = 1 - exp(-h * 24)
        val fall = 1 - exp(-h * 9)
        val take = 1 - exp(-h * 7)
        val give = exp(-h * 1.9f)
        val settle = exp(-h * 7)
        var most = 0f
        var n = 0
        var first = across
        var last = -1
        var highest = down
        var lowest = -1
        for (j in 0 until down) {
            for (i in 0 until across) {
                aimAt((i - 1) * KnitGap - x, (j - 1) * KnitGap - y, shearX, shearY)
                lift[n] *= settle
                val k = n * 3
                for (q in 0 until 3) {
                    val f = fast[k + q]
                    val to = aim[q]
                    fast[k + q] = f + (to - f) * if (abs(to) > abs(f)) rise else fall
                    val s = slow[k + q]
                    val half = fast[k + q] * .5f
                    slow[k + q] = if (abs(half) > abs(s)) s + (half - s) * take else s * give
                    val at = fast[k + q] * .6f + slow[k + q] * .8f + if (q == 2) lift[n] else 0f
                    field[k + q] = at
                    most = max(most, abs(at))
                }
                if (abs(field[k]) > Seen || abs(field[k + 1]) > Seen || abs(field[k + 2]) > Seen) {
                    first = min(first, i)
                    last = max(last, i)
                    highest = min(highest, j)
                    lowest = max(lowest, j)
                }
                n++
            }
        }
        calm = !pressed && amount == 0f && most < Still
        if (calm) {
            fast.fill(0f)
            slow.fill(0f)
            lift.fill(0f)
            field.fill(0f)
            last = -1
        }
        if (last < 0) {
            right = -1f
            bottom = -1f
            left = 0f
            top = 0f
        } else {
            left = (first - 1) * KnitGap - Spread
            top = (highest - 1) * KnitGap - Spread
            right = (last - 1) * KnitGap + Spread
            bottom = (lowest - 1) * KnitGap + Spread
        }
    }

    fun stirs(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom

    fun stirs(rect: KnitRect): Boolean =
        rect.left <= right && rect.right >= left && rect.top <= bottom && rect.bottom >= top

    // As at, but bent smoothly from point to point, for the mesh's corners.
    fun smoothed(atX: Float, atY: Float, out: FloatArray) {
        val u = atX / KnitGap + 1
        val v = atY / KnitGap + 1
        val i = floor(u).toInt()
        val j = floor(v).toInt()
        weigh(u - i, alongX)
        weigh(v - j, alongY)
        out.fill(0f)
        for (b in 0 until 4) {
            val row = (j + b - 1).coerceIn(0, down - 1) * across
            for (a in 0 until 4) {
                val n = (row + (i + a - 1).coerceIn(0, across - 1)) * 3
                val part = alongX[a] * alongY[b]
                out[0] += field[n] * part
                out[1] += field[n + 1] * part
                out[2] += field[n + 2] * part
            }
        }
    }

    // smoothed for the depth alone, which is all a slope beside a point takes.
    fun smoothedDepth(atX: Float, atY: Float): Float {
        val u = atX / KnitGap + 1
        val v = atY / KnitGap + 1
        val i = floor(u).toInt()
        val j = floor(v).toInt()
        weigh(u - i, alongX)
        weigh(v - j, alongY)
        var depth = 0f
        for (b in 0 until 4) {
            val row = (j + b - 1).coerceIn(0, down - 1) * across
            for (a in 0 until 4) {
                val n = (row + (i + a - 1).coerceIn(0, across - 1)) * 3
                depth += field[n + 2] * (alongX[a] * alongY[b])
            }
        }
        return depth
    }

    private fun weigh(f: Float, into: FloatArray) {
        val rest = 1 - f
        into[0] = rest * rest * rest / 6
        into[1] = (3 * f * f * f - 6 * f * f + 4) / 6
        into[2] = (-3 * f * f * f + 3 * f * f + 3 * f + 1) / 6
        into[3] = f * f * f / 6
    }

    fun at(atX: Float, atY: Float, out: FloatArray) {
        val u = (atX / KnitGap + 1).coerceIn(0f, across - 1.001f)
        val v = (atY / KnitGap + 1).coerceIn(0f, down - 1.001f)
        val i = u.toInt()
        val j = v.toInt()
        val a = u - i
        val b = v - j
        val n = (j * across + i) * 3
        val m = n + across * 3
        for (k in 0 until 3) {
            val top = field[n + k] + (field[n + 3 + k] - field[n + k]) * a
            val bottom = field[m + k] + (field[m + 3 + k] - field[m + k]) * a
            out[k] = top + (bottom - top) * b
        }
    }

    private fun follow(h: Float) {
        val closer = 1 - exp(-h * 34)
        x += (toX - x) * closer
        y += (toY - y) * closer
        val far = hypot(x - anchorX, y - anchorY)
        if (far > Reach) {
            anchorX += (x - anchorX) * (1 - Reach / far)
            anchorY += (y - anchorY) * (1 - Reach / far)
        }
    }

    private fun aimAt(dx: Float, dy: Float, shearX: Float, shearY: Float) {
        aim.fill(0f)
        if (amount == 0f || abs(dx) >= Near || abs(dy) >= Near) return
        val square = dx * dx + dy * dy
        val wide = exp(-square / (46f * 46f))
        val pinch = exp(-square / (38f * 38f)) * .17f * amount
        aim[0] = shearX * wide - dx * pinch
        aim[1] = shearY * wide - dy * pinch
        aim[2] = -8.5f * exp(-square / (25f * 25f)) * amount
    }
}
