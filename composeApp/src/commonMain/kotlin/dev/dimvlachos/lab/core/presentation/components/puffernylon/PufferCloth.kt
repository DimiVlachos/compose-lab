@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.puffernylon

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// Inline on purpose: a JIT-only phone can leave small functions in hot loops interpreted.

// The dent and crease fields have a value every so many dp.
internal const val ClothSpacing = 2.5f
internal const val FingerSlots = 3

private const val Block = 8
private const val Asleep = .002f
private const val Creased = .01f
private const val Felt = .002f

internal fun clothColumns(width: Float): Int = ceil(width / ClothSpacing).toInt() + 1

// Three, so that the creases of earlier presses keep healing beside the new one.
internal class PufferFingers {
    val x = FloatArray(FingerSlots)
    val y = FloatArray(FingerSlots)
    // Where the cloth last saw each one, so that a fast finger leaves a whole line.
    val fromX = FloatArray(FingerSlots)
    val fromY = FloatArray(FingerSlots)
    val press = FloatArray(FingerSlots)
    val weight = FloatArray(FingerSlots)
    val strength = FloatArray(FingerSlots) { 1f }
    val chamber = IntArray(FingerSlots) { -1 }
    val down = BooleanArray(FingerSlots)
    private var last = 0

    val settled: Boolean
        get() {
            for (i in 0 until FingerSlots) {
                if (down[i] || press[i] > 0f || weight[i] > 0f) return false
            }
            return true
        }

    fun touch(x: Float, y: Float, strength: Float, chamber: Int): Int {
        var slot = last
        for (i in 1..FingerSlots) {
            slot = (last + i) % FingerSlots
            if (!down[slot]) break
        }
        last = slot
        this.x[slot] = x
        this.y[slot] = y
        fromX[slot] = x
        fromY[slot] = y
        press[slot] = 0f
        weight[slot] = 0f
        this.strength[slot] = strength
        this.chamber[slot] = chamber
        down[slot] = true
        return slot
    }

    fun move(slot: Int, x: Float, y: Float, chamber: Int) {
        this.x[slot] = x
        this.y[slot] = y
        this.chamber[slot] = chamber
    }

    fun lift(slot: Int) {
        down[slot] = false
        chamber[slot] = -1
    }

    fun advance(h: Float, reducedMotion: Boolean) {
        for (i in 0 until FingerSlots) {
            if (down[i]) {
                press[i] += (1 - press[i]) * (1 - exp(-h * 15))
                weight[i] += (1 - weight[i]) * (1 - exp(-h * 9))
            } else {
                press[i] *= exp(-h * 16)
                weight[i] *= exp(-h * if (reducedMotion) 9f else 1.9f)
                if (press[i] < .002f) press[i] = 0f
                if (weight[i] < .004f) weight[i] = 0f
            }
        }
    }

    fun seen() {
        x.copyInto(fromX)
        y.copyInto(fromY)
    }
}

// Only blocks near a finger or still healing are worked on: the whole stage is
// too many cells for a frame.
internal class PufferCloth(width: Float, height: Float) {
    val columns = clothColumns(width)
    val rows = ceil(height / ClothSpacing).toInt() + 1
    val dent = FloatArray(columns * rows)
    val crease = FloatArray(columns * rows)
    private val blocksAcross = (columns + Block - 1) / Block
    private val blocksDown = (rows + Block - 1) / Block
    private val awake = BooleanArray(blocksAcross * blocksDown)
    // The swept line of each finger that still presses: from, along, its length squared, how hard,
    // its spread and how far it reaches.
    private val startX = FloatArray(FingerSlots)
    private val startY = FloatArray(FingerSlots)
    private val alongX = FloatArray(FingerSlots)
    private val alongY = FloatArray(FingerSlots)
    private val squared = FloatArray(FingerSlots)
    private val force = FloatArray(FingerSlots)
    private val spread = FloatArray(FingerSlots)
    private val reach = FloatArray(FingerSlots)

    // Cells worked on by the last advance.
    var cells = 0
        private set

    var creased = false
        private set

    fun advance(dt: Float, fingers: PufferFingers, reducedMotion: Boolean) {
        val follow = 1 - exp(-dt / .055f)
        val dentOut = 1 - exp(-dt / if (reducedMotion) .12f else .62f)
        val creaseOut = 1 - exp(-dt / if (reducedMotion) .12f else 1.25f)
        var count = 0
        for (i in 0 until FingerSlots) {
            if (fingers.press[i] < Felt) continue
            val z = 15 + 7 * fingers.strength[i]
            startX[count] = fingers.fromX[i]
            startY[count] = fingers.fromY[i]
            alongX[count] = fingers.x[i] - fingers.fromX[i]
            alongY[count] = fingers.y[i] - fingers.fromY[i]
            squared[count] =
                max(alongX[count] * alongX[count] + alongY[count] * alongY[count], 1e-4f)
            force[count] = fingers.press[i] * fingers.strength[i]
            spread[count] = 4.5f * z * z
            reach[count] = 13 + 4.6f * z
            count++
        }
        var worked = 0
        var any = false
        for (bj in 0 until blocksDown) {
            val cy = (bj * Block + 3.5f) * ClothSpacing
            for (bi in 0 until blocksAcross) {
                val cx = (bi * Block + 3.5f) * ClothSpacing
                var near = false
                for (f in 0 until count) {
                    if (distanceSquared(f, cx, cy) < reach[f] * reach[f]) near = true
                }
                val block = bj * blocksAcross + bi
                if (!near && !awake[block]) continue
                val most = work(bi, bj, if (near) count else 0, follow, dentOut, creaseOut)
                worked +=
                    (min(columns, bi * Block + Block) - bi * Block) *
                        (min(rows, bj * Block + Block) - bj * Block)
                awake[block] = near || most > Asleep
                if (!awake[block]) still(bi, bj)
                if (most > Creased) any = true
            }
        }
        cells = worked
        creased = any
        fingers.seen()
    }

    private fun work(
        bi: Int,
        bj: Int,
        count: Int,
        follow: Float,
        dentOut: Float,
        creaseOut: Float,
    ): Float {
        val dent = dent
        val crease = crease
        val columns = columns
        val right = min(columns, bi * Block + Block)
        val foot = min(rows, bj * Block + Block)
        var most = 0f
        for (j in bj * Block until foot) {
            val y = j * ClothSpacing
            for (i in bi * Block until right) {
                val x = i * ClothSpacing
                var deep = 0f
                var wide = 0f
                for (f in 0 until count) {
                    val e = exp(-distanceSquared(f, x, y) / spread[f])
                    val hard = force[f]
                    // e to the power 2.25: the dent is narrower than the creases round it.
                    deep = max(deep, hard * e * e * sqrt(sqrt(e)))
                    wide = max(wide, hard * e)
                }
                val o = j * columns + i
                var d = dent[o]
                d += max(deep - d, 0f) * follow
                dent[o] = d * (1 - dentOut * (1 - min(1f, deep * 1.2f)))
                var c = crease[o]
                c += max(wide - c, 0f) * follow
                c *= 1 - creaseOut * (1 - min(1f, wide * 1.2f))
                crease[o] = c
                most = max(most, c)
            }
        }
        return most
    }

    private inline fun distanceSquared(f: Int, x: Float, y: Float): Float {
        val wx = x - startX[f]
        val wy = y - startY[f]
        val bx = alongX[f]
        val by = alongY[f]
        var t = (wx * bx + wy * by) / squared[f]
        t = if (t < 0f) 0f else if (t > 1f) 1f else t
        val dx = wx - bx * t
        val dy = wy - by * t
        return dx * dx + dy * dy
    }

    private fun still(bi: Int, bj: Int) {
        val right = min(columns, bi * Block + Block)
        for (j in bj * Block until min(rows, bj * Block + Block)) {
            dent.fill(0f, j * columns + bi * Block, j * columns + right)
            crease.fill(0f, j * columns + bi * Block, j * columns + right)
        }
    }
}
