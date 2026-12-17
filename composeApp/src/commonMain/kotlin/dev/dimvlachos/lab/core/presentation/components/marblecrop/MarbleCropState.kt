package dev.dimvlachos.lab.core.presentation.components.marblecrop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

// T and L move inward as their fraction grows, R and B as it falls.
internal enum class MarbleSide(val outX: Float, val outY: Float) {
    T(0f, -1f),
    R(1f, 0f),
    B(0f, 1f),
    L(-1f, 0f);

    val across: Boolean
        get() = this == T || this == B

    val leading: Boolean
        get() = this == T || this == L
}

internal enum class Chisel(val angle: Float, vararg val sides: MarbleSide) {
    T(-PI.toFloat() / 2, MarbleSide.T),
    R(0f, MarbleSide.R),
    B(PI.toFloat() / 2, MarbleSide.B),
    L(PI.toFloat(), MarbleSide.L),
    TL(-PI.toFloat() * .75f, MarbleSide.T, MarbleSide.L),
    TR(-PI.toFloat() * .25f, MarbleSide.T, MarbleSide.R),
    BR(PI.toFloat() * .25f, MarbleSide.B, MarbleSide.R),
    BL(PI.toFloat() * .75f, MarbleSide.B, MarbleSide.L);

    val corner: Boolean
        get() = sides.size == 2
}

internal enum class Aspect(val ratio: Float) {
    Original(.8f),
    Square(1f),
    ThreeTwo(1.5f),
    SixteenNine(1.7778f),
}

internal data class CropRect(val l: Float, val t: Float, val r: Float, val b: Float) {
    operator fun get(side: MarbleSide): Float =
        when (side) {
            MarbleSide.T -> t
            MarbleSide.R -> r
            MarbleSide.B -> b
            MarbleSide.L -> l
        }

    fun same(other: CropRect): Boolean =
        MarbleSide.entries.all { abs(this[it] - other[it]) < 1e-4f }

    val isFull: Boolean
        get() = same(Full)

    companion object {
        val Full = CropRect(0f, 0f, 1f, 1f)
    }
}

internal data class DpBox(val x: Float, val y: Float, val w: Float, val h: Float)

internal data class HandleAt(val x: Float, val y: Float, val angle: Float)

// Each side starts at its current speed, so a second tap bends the motion instead of restarting
// it.
internal class CropAnim(
    val from: CropRect,
    val to: CropRect,
    val duration: Float,
    private val v0: FloatArray,
) {
    var t = 0f

    fun position(side: MarbleSide, p: Float): Float {
        val p2 = p * p
        val p3 = p2 * p
        return (2 * p3 - 3 * p2 + 1) * from[side] +
            (-2 * p3 + 3 * p2) * to[side] +
            (p3 - 2 * p2 + p) * duration * v0[side.ordinal]
    }

    fun velocity(side: MarbleSide, p: Float): Float {
        val p2 = p * p
        return ((6 * p2 - 6 * p) * from[side] +
            (-6 * p2 + 6 * p) * to[side] +
            (3 * p2 - 4 * p + 1) * duration * v0[side.ordinal]) / duration
    }
}

internal enum class ChipPhase {
    Fly,
    Land,
    Fall,
    Back,
    Fuse,
}

internal class Chip(
    var x: Float,
    var y: Float,
    val points: FloatArray,
    val stone: Boolean,
    val tone: Int,
    val photoX: Float,
    val photoY: Float,
    var rotation: Float,
    var spin: Float,
) {
    var z = 0f
    var vx = 0f
    var vy = 0f
    var vz = 0f
    var scale = 1f
    var alpha = 1f
    var t = 0f
    var phase = ChipPhase.Fly
    var visible = true

    var x0 = 0f
    var y0 = 0f
    var z0 = 0f
    var rot0 = 0f
    var homeX = 0f
    var homeY = 0f
    var startTime = 0f
    var landTime = 0f
    var edgeTime = Float.NaN
    var fuseFrom = 0f
}

internal class Dust(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var r: Float,
    var a: Float,
)

internal sealed interface MarbleEvent {
    data class Strike(val volume: Float) : MarbleEvent

    data object Fuse : MarbleEvent

    data object Polish : MarbleEvent

    data class Cropped(val to: CropRect) : MarbleEvent

    data class Undone(val to: CropRect) : MarbleEvent

    data object Reset : MarbleEvent

    data class Saved(val crop: CropRect) : MarbleEvent
}

/**
 * The marble crop: the crop asked for ([crop]), the edge seen chasing it ([visible]), the history,
 * the chips and dust, the chisels' lift and Done's sheen, stepped by [step]. Positions are in dp on
 * the screen, laid out by [layout] as the prototype lays out its block. [onEvent] hears what is
 * heard and said.
 */
internal class MarbleCropState(private val random: Random = Random(11)) {
    var reducedMotion = false
    var onEvent: ((MarbleEvent) -> Unit)? = null

    var width = 0f
        private set

    var height = 0f
        private set

    /** The photo's box, and the marble slab round it. */
    var photo = DpBox(0f, 0f, 0f, 0f)
        private set

    var slab = DpBox(0f, 0f, 0f, 0f)
        private set

    private val c = floatArrayOf(0f, 1f, 1f, 0f)
    private val v = floatArrayOf(0f, 1f, 1f, 0f)
    private val vel = FloatArray(4)
    private val jag = FloatArray(4)
    private val acc = FloatArray(4)
    private val lifts = FloatArray(Chisel.entries.size)
    private val hist = ArrayList<CropRect>()

    val history: List<CropRect>
        get() = hist

    var anim: CropAnim? = null
        private set

    // Done's polish runs 0 to 1 round the bevel; below 0 there is none.
    var sheen = -1f
        private set

    var grid = 0f
        private set

    private var carveAcc = 0f
    private var fuseCool = 0f

    private class Press(
        val chisel: Chisel,
        val x0: Float,
        val y0: Float,
        val start: CropRect,
        val scripted: Boolean,
        val pointer: Long,
    )

    private var press: Press? = null

    val held: Chisel?
        get() = press?.chisel

    val heldByScript: Boolean
        get() = press?.scripted == true

    val chips = ArrayList<Chip>()
    val dust = ArrayList<Dust>()

    var chipsMade = 0
        private set

    val crop: CropRect
        get() = rectOf(c)

    val visible: CropRect
        get() = rectOf(v)

    // Read per side by the painter every frame, so it makes no rect.
    fun visible(side: MarbleSide): Float = v[side.ordinal]

    fun velocity(side: MarbleSide): Float = vel[side.ordinal]

    fun jag(side: MarbleSide): Float = jag[side.ordinal]

    fun lift(chisel: Chisel): Float = lifts[chisel.ordinal]

    val canUndo: Boolean
        get() = hist.isNotEmpty()

    val canReset: Boolean
        get() = !crop.isFull

    fun isLit(aspect: Aspect): Boolean {
        val now = crop
        if (aspect == Aspect.Original) return now.isFull
        val r = aspectRect(aspect)
        return MarbleSide.entries.all { abs(now[it] - r[it]) < .004f }
    }

    val busy: Boolean
        get() =
            anim != null ||
                press != null ||
                chips.isNotEmpty() ||
                dust.isNotEmpty() ||
                sheen >= 0f ||
                (grid > 0f && grid < 1f) ||
                (0..3).any { jag[it] > 0f || v[it] != c[it] } ||
                lifts.any { it > 0f && it < 1f }

    /**
     * Lays the block out on a [width] by [height] dp screen whose stage starts [stageTop] down and
     * is [stageHeight] tall: the photo is 4:5, 46 dp in from the sides, inside a 16 dp rim. A new
     * size clears the chips, which carry the old one's places.
     */
    fun layout(width: Float, height: Float, stageTop: Float, stageHeight: Float) {
        this.width = width
        this.height = height
        var pw = width - 2 * Margin
        var ph = pw * 1.25f
        val maxH = stageHeight - 2 * (Rim + 12f)
        if (ph > maxH) {
            ph = maxH
            pw = ph / 1.25f
        }
        val w = pw.roundToInt().toFloat()
        val h = ph.roundToInt().toFloat()
        val p =
            DpBox(
                ((width - w) / 2).roundToInt().toFloat(),
                (stageTop + (stageHeight - h) / 2).roundToInt().toFloat(),
                w,
                h,
            )
        if (p != photo) {
            if (p.w != photo.w || p.h != photo.h) {
                chips.clear()
                dust.clear()
            }
            photo = p
            slab = DpBox(p.x - Rim, p.y - Rim, p.w + 2 * Rim, p.h + 2 * Rim)
        }
    }

    private fun x(f: Float) = photo.x + f * photo.w

    private fun y(f: Float) = photo.y + f * photo.h

    fun handle(chisel: Chisel): HandleAt {
        val l = x(v[L])
        val t = y(v[T])
        val r = x(v[R])
        val b = y(v[B])
        val (hx, hy) =
            when (chisel) {
                Chisel.T -> (l + r) / 2 to t
                Chisel.B -> (l + r) / 2 to b
                Chisel.L -> l to (t + b) / 2
                Chisel.R -> r to (t + b) / 2
                Chisel.TL -> l to t
                Chisel.TR -> r to t
                Chisel.BR -> r to b
                Chisel.BL -> l to b
            }
        return HandleAt(hx, hy, chisel.angle)
    }

    fun hit(px: Float, py: Float): Chisel? {
        var best: Chisel? = null
        var bd = HitRadius
        for (id in Chisel.entries) {
            val h = handle(id)
            val d = hypot(h.x - px, h.y - py) - if (id.corner) 0f else SideTie
            if (d < bd) {
                bd = d
                best = id
            }
        }
        return best
    }

    fun aspectRect(aspect: Aspect): CropRect {
        if (aspect == Aspect.Original || photo.w <= 0f || photo.h <= 0f) return CropRect.Full
        val a = aspect.ratio
        val ratio = photo.w / photo.h
        if (a >= ratio) {
            val hn = (photo.w / a) / photo.h
            val t = (.47f - hn / 2).coerceIn(0f, 1f - hn)
            return CropRect(0f, t, 1f, t + hn)
        }
        val wn = (photo.h * a) / photo.w
        val l = (.6f - wn / 2).coerceIn(0f, 1f - wn)
        return CropRect(l, 0f, l + wn, 1f)
    }

    /**
     * A finger (or the script's, [scripted]) comes down at ([px], [py]). It takes the chisel under
     * it, unless a real finger already holds one; a real finger takes over from the script.
     * Grabbing a chisel mid-motion stops the stone where it is.
     */
    fun pressStart(px: Float, py: Float, pointer: Long = 0L, scripted: Boolean = false): Boolean {
        press?.let { if (!it.scripted) return false else pressEnd() }
        val id = hit(px, py) ?: return false
        if (anim != null) {
            v.copyInto(c)
            anim = null
            retireBack()
        }
        vel.fill(0f)
        press = Press(id, px, py, crop, scripted, pointer)
        return true
    }

    /** Stone only comes away: each edge the chisel carves moves inward, never back out. */
    fun pressMove(px: Float, py: Float) {
        val p = press ?: return
        val dx = (px - p.x0) / photo.w
        val dy = (py - p.y0) / photo.h
        val s0 = p.start
        for (s in p.chisel.sides) {
            when (s) {
                MarbleSide.L -> c[L] = max(c[L], min(s0.l + dx, c[R] - Min))
                MarbleSide.R -> c[R] = min(c[R], max(s0.r + dx, c[L] + Min))
                MarbleSide.T -> c[T] = max(c[T], min(s0.t + dy, c[B] - Min))
                MarbleSide.B -> c[B] = min(c[B], max(s0.b + dy, c[T] + Min))
            }
        }
    }

    fun pressEnd() {
        val p = press ?: return
        press = null
        if (!p.start.same(crop)) {
            hist.add(p.start)
            onEvent?.invoke(MarbleEvent.Cropped(crop))
        }
    }

    fun undo() {
        pressEnd()
        if (hist.isEmpty()) return
        val prev = hist.removeAt(hist.lastIndex)
        startAnim(prev, UndoSeconds)
        onEvent?.invoke(MarbleEvent.Undone(prev))
    }

    fun reset() {
        pressEnd()
        if (crop.isFull) return
        hist.add(crop)
        startAnim(CropRect.Full, ResetSeconds)
        onEvent?.invoke(MarbleEvent.Reset)
    }

    fun aspect(aspect: Aspect) {
        pressEnd()
        if (aspect == Aspect.Original) return reset()
        val to = aspectRect(aspect)
        if (to.same(crop)) return
        hist.add(crop)
        startAnim(to, AspectSeconds)
        onEvent?.invoke(MarbleEvent.Cropped(to))
    }

    fun done() {
        pressEnd()
        if (reducedMotion) {
            sheen = -1f
        } else if (sheen < 0f) {
            sheen = 0f
            onEvent?.invoke(MarbleEvent.Polish)
        }
        onEvent?.invoke(MarbleEvent.Saved(crop))
    }

    /** Back to the whole photo at once, with nothing to undo, as a fresh run starts. */
    fun clear() {
        press = null
        chips.clear()
        dust.clear()
        CropRect.Full.let {
            fill(c, it)
            fill(v, it)
        }
        vel.fill(0f)
        jag.fill(0f)
        acc.fill(0f)
        lifts.fill(0f)
        hist.clear()
        anim = null
        sheen = -1f
        grid = 0f
        carveAcc = 0f
    }

    private fun startAnim(to: CropRect, seconds: Float) {
        val from = visible
        val d = if (reducedMotion) 0f else seconds
        val v0 = if (reducedMotion) FloatArray(4) else vel.copyOf()
        fill(c, to)
        anim = CropAnim(from, to, max(.001f, d), v0)
        retireBack()
        scheduleBack(from, to, d)
    }

    // Chips still flying home when the motion changes don't vanish: those in the air or landed
    // melt into the stone.
    private fun retireBack() {
        for (i in chips.indices.reversed()) {
            val k = chips[i]
            if (k.phase != ChipPhase.Back) continue
            if (!k.visible || k.alpha <= .01f) {
                chips.removeAt(i)
            } else {
                k.phase = ChipPhase.Fuse
                k.t = 0f
                k.fuseFrom = k.alpha
            }
        }
    }

    fun step(seconds: Float) {
        var left = seconds
        while (left > 1e-6f) {
            val h = min(left, 1f / 120f)
            stepOnce(h)
            left -= h
        }
    }

    private val prev = FloatArray(4)

    private fun stepOnce(h: Float) {
        v.copyInto(prev)
        val a = anim
        if (a != null) {
            a.t += h
            val p = (a.t / a.duration).coerceIn(0f, 1f)
            for (s in MarbleSide.entries) {
                v[s.ordinal] = a.position(s, p)
                vel[s.ordinal] = if (p < 1f) a.velocity(s, p) else 0f
            }
            if (p >= 1f) {
                fill(v, a.to)
                anim = null
                retireBack()
            }
        } else {
            for (s in MarbleSide.entries) {
                val i = s.ordinal
                val d = c[i] - v[i]
                val size = if (s.across) photo.h else photo.w
                if (reducedMotion || (abs(d) < 1e-4f && abs(vel[i]) * size < 6f)) {
                    v[i] = c[i]
                    vel[i] = 0f
                    continue
                }
                // A critically damped spring chases the finger: sparse touch samples move the
                // target in jumps, and the spring turns each jump into a smooth speed-up and
                // settle.
                val cap = TopSpeed / size
                vel[i] = (vel[i] + (W0 * W0 * d - 2 * W0 * vel[i]) * h).coerceIn(-cap, cap)
                v[i] += vel[i] * h
                if (sign(c[i] - v[i]) != sign(d)) {
                    v[i] = c[i]
                    vel[i] = 0f
                }
            }
        }
        var carved = 0f
        for (s in MarbleSide.entries) {
            val i = s.ordinal
            val size = if (s.across) photo.h else photo.w
            val inward = (if (s.leading) v[i] - prev[i] else prev[i] - v[i]) * size
            if (inward > .02f) {
                val e0 = if (s.across) y(prev[i]) else x(prev[i])
                val e1 = if (s.across) y(v[i]) else x(v[i])
                spawnChips(s, e0, e1)
                carved += inward
                jag[i] = if (reducedMotion) 0f else min(3.2f, jag[i] + h * 26f)
            } else {
                jag[i] *= exp(-h * 3.2f)
                if (jag[i] < .03f) jag[i] = 0f
            }
        }
        carveAcc += carved
        if (carveAcc > 5f + random.nextFloat() * 6f) {
            onEvent?.invoke(MarbleEvent.Strike((carveAcc / 14f).coerceIn(.4f, 1f)))
            carveAcc = 0f
        }
        if (carved == 0f && carveAcc > 0f) carveAcc = max(0f, carveAcc - h * 20f)
        val held = press
        val gridGoal = if (held != null) 1f else 0f
        grid += (gridGoal - grid) * (1f - exp(-h * 8f))
        if (abs(grid - gridGoal) < .003f) grid = gridGoal
        for (id in Chisel.entries) {
            val goal = if (held?.chisel == id) 1f else 0f
            var n = lifts[id.ordinal] + (goal - lifts[id.ordinal]) * (1f - exp(-h * 14f))
            if (abs(n - goal) < .003f) n = goal
            lifts[id.ordinal] = n
        }
        if (sheen >= 0f) {
            sheen += h / SheenSeconds
            if (sheen > 1f) sheen = -1f
        }
        fuseCool = max(0f, fuseCool - h)
        stepChips(h)
    }

    private fun r() = random.nextFloat()

    private fun newChip(px: Float, py: Float, stone: Boolean): Chip {
        val big = r() < .08f
        val size = if (big) 5f + r() * 3.4f else 2.2f + r() * 2.6f
        val n = 4 + floor(r() * 3f).toInt()
        val a0 = r() * 6.28f
        val pts = FloatArray(2 * n)
        for (i in 0 until n) {
            val a = a0 + i.toFloat() / n * 6.283f + (r() - .5f) * .7f
            val rr = size * (.55f + r() * .5f)
            pts[2 * i] = cos(a) * rr * (if (big) 1.3f else 1f)
            pts[2 * i + 1] = sin(a) * rr
        }
        val tone =
            (0xFF shl 24) or
                ((236 + (r() * 12).toInt()) shl 16) or
                ((232 + (r() * 12).toInt()) shl 8) or
                (224 + (r() * 12).toInt())
        return Chip(
            px,
            py,
            pts,
            stone,
            tone,
            px - photo.x,
            py - photo.y,
            r() * 6.28f,
            (r() - .5f) * 14f,
        )
    }

    private fun spawnChips(s: MarbleSide, e0: Float, e1: Float) {
        if (reducedMotion) return
        val i = s.ordinal
        val d = abs(e1 - e0)
        val a0 = if (s.across) x(v[L]) else y(v[T])
        val a1 = if (s.across) x(v[R]) else y(v[B])
        val len = max(0f, a1 - a0)
        acc[i] += d * len / 120f
        while (acc[i] >= 1f && chips.size < MaxChips) {
            acc[i] -= 1f
            val u = lerp(a0, a1, r())
            val e = lerp(e0, e1, r())
            val px = if (s.across) u else e
            val py = if (s.across) e else u
            val k = newChip(px, py, r() < .35f)
            val sp = 35f + r() * 95f
            k.vx = s.outX * sp + if (s.across) (r() - .5f) * 70f else 0f
            k.vy = s.outY * sp + if (s.across) 0f else (r() - .5f) * 70f
            k.vz = 60f + r() * 170f
            k.z = .5f
            chips.add(k)
            chipsMade++
            if (r() < .35f && dust.size < MaxDust) {
                dust.add(
                    Dust(
                        px,
                        py,
                        s.outX * (20f + r() * 40f) + (r() - .5f) * 20f,
                        s.outY * (20f + r() * 40f) + (r() - .5f) * 20f - 8f,
                        4f + r() * 6f,
                        .6f + r() * .4f,
                    ),
                )
            }
        }
        if (acc[i] > 0f && chips.size >= MaxChips) acc[i] = 0f
    }

    private fun insideSlab(px: Float, py: Float) =
        px > slab.x && px < slab.x + slab.w && py > slab.y && py < slab.y + slab.h

    private fun stepChips(h: Float) {
        for (i in chips.indices.reversed()) {
            val k = chips[i]
            when (k.phase) {
                ChipPhase.Back -> {
                    val now = anim?.t ?: 1e9f
                    if (now < k.startTime) {
                        k.visible = false
                        continue
                    }
                    k.visible = true
                    val p =
                        ((now - k.startTime) / max(.05f, k.landTime - k.startTime)).coerceIn(0f, 1f)
                    val e = easeInOutCubic(p)
                    k.x = lerp(k.x0, k.homeX, e)
                    k.y = lerp(k.y0, k.homeY, e)
                    k.z = lerp(k.z0, 0f, e) + sin(PI.toFloat() * e) * 18f
                    k.rotation = k.rot0 * (1 - e)
                    k.alpha = (p / .15f).coerceIn(0f, 1f)
                    if (p >= 1f && now >= k.edgeTime + .02f) {
                        k.phase = ChipPhase.Fuse
                        k.t = 0f
                        k.fuseFrom = k.alpha
                        if (r() < .3f && dust.size < MaxDust) {
                            dust.add(Dust(k.homeX, k.homeY, 0f, 0f, 3f + r() * 3f, .35f))
                        }
                        fuseTick()
                    }
                }
                ChipPhase.Fuse -> {
                    k.t += h
                    k.alpha =
                        k.fuseFrom * (1 - easeInOutCubic((k.t / FuseSeconds).coerceIn(0f, 1f)))
                    if (k.t >= FuseSeconds) chips.removeAt(i)
                }
                ChipPhase.Fly -> {
                    k.t += h
                    k.x += k.vx * h
                    k.y += k.vy * h
                    k.vz -= 900f * h
                    k.z += k.vz * h
                    k.rotation += k.spin * h
                    if (k.z <= 0f) {
                        k.z = 0f
                        if (!insideSlab(k.x, k.y)) {
                            k.phase = ChipPhase.Fall
                            k.t = 0f
                        } else if (abs(k.vz) < 50f) {
                            k.phase = ChipPhase.Land
                            k.t = 0f
                        } else {
                            k.vz = -k.vz * .3f
                            k.vx *= .5f
                            k.vy *= .5f
                            k.spin *= .45f
                        }
                    }
                }
                ChipPhase.Land -> {
                    k.t += h
                    val f = exp(-h * 6.5f)
                    k.vx *= f
                    k.vy *= f
                    k.spin *= f
                    k.x += k.vx * h
                    k.y += k.vy * h
                    k.rotation += k.spin * h
                    if (!insideSlab(k.x, k.y)) {
                        k.phase = ChipPhase.Fall
                        k.t = 0f
                    } else if (k.t > 1f) {
                        k.alpha = 1f - (k.t - 1f) / .7f
                        if (k.alpha <= 0f) chips.removeAt(i)
                    }
                }
                ChipPhase.Fall -> {
                    k.t += h
                    k.x += k.vx * h * .4f
                    k.y += (k.vy * .4f + 30f) * h
                    k.scale = 1f - .5f * (k.t / .3f).coerceIn(0f, 1f)
                    k.alpha = 1f - k.t / .3f
                    if (k.t >= .3f) chips.removeAt(i)
                }
            }
        }
        for (i in dust.indices.reversed()) {
            val d = dust[i]
            d.x += d.vx * h
            d.y += d.vy * h
            d.vx *= exp(-h * 2f)
            d.vy *= exp(-h * 2f)
            d.r += h * 14f
            d.a -= h * .55f
            if (d.a <= 0f) dust.removeAt(i)
        }
    }

    // Undo: chips come back from the floor and the block's edge, each landing just before the edge
    // reaches its spot, timed off the same curve the edge follows.
    private fun scheduleBack(from: CropRect, to: CropRect, duration: Float) {
        val a = anim
        if (reducedMotion || duration <= 0f || a == null) return
        fun reach(s: MarbleSide, f: Float): Float {
            val span = to[s] - from[s]
            for (i in 1..96) {
                val q = i / 96f
                if ((a.position(s, q) - from[s]) / span >= f) return q * duration
            }
            return duration
        }
        val ul = min(from.l, to.l)
        val ut = min(from.t, to.t)
        val ur = max(from.r, to.r)
        val ub = max(from.b, to.b)
        val counts = IntArray(4)
        for (s in MarbleSide.entries) {
            val size = if (s.across) photo.h else photo.w
            val out = if (s.leading) from[s] - to[s] else to[s] - from[s]
            if (out * size < 1f) continue
            val a0 = if (s.across) x(ul) else y(ut)
            val a1 = if (s.across) x(ur) else y(ub)
            counts[s.ordinal] = min(110, (out * size * (a1 - a0) / 130f).roundToInt())
        }
        // Chips still in the air count against the cap, so each side gets its share of what is
        // left.
        val room = max(0, MaxChips - chips.size)
        val wanted = counts.sum()
        if (wanted > room) for (i in counts.indices) counts[i] = counts[i] * room / wanted
        for (s in MarbleSide.entries) {
            val a0 = if (s.across) x(ul) else y(ut)
            val a1 = if (s.across) x(ur) else y(ub)
            for (j in 0 until counts[s.ordinal]) {
                val f = r()
                val value = lerp(from[s], to[s], f)
                val e = if (s.across) y(value) else x(value)
                val u = lerp(a0, a1, r())
                val edge = reach(s, f)
                val hx = if (s.across) u else e
                val hy = if (s.across) e else u
                val k = newChip(hx, hy, r() < .2f)
                k.phase = ChipPhase.Back
                k.homeX = hx
                k.homeY = hy
                val dist = 26f + r() * 50f
                k.x0 = hx + s.outX * dist + if (s.across) (r() - .5f) * 70f else 0f
                k.y0 = hy + s.outY * dist + if (s.across) 0f else (r() - .5f) * 70f
                k.z0 = 30f + r() * 50f
                k.rot0 = (r() - .5f) * 9f
                k.x = k.x0
                k.y = k.y0
                k.visible = false
                k.alpha = 0f
                k.edgeTime = edge
                k.landTime = max(.08f, edge - .04f)
                k.startTime = max(0f, k.landTime - (.5f + r() * .25f))
                chips.add(k)
            }
        }
    }

    private fun fuseTick() {
        if (fuseCool > 0f) return
        fuseCool = .05f
        onEvent?.invoke(MarbleEvent.Fuse)
    }

    internal companion object {
        const val Min = .24f
        const val Rim = 16f
        const val Margin = 46f
        const val HitRadius = 30f
        const val SideTie = 2f

        // The prototype's motion, softened 1.3 times.
        private const val Soften = 1.3f
        const val UndoSeconds = 1.05f * Soften
        const val ResetSeconds = 1.25f * Soften
        const val AspectSeconds = 1.4f * Soften
        const val SheenSeconds = 1.9f * Soften
        const val TopSpeed = 760f / Soften
        const val W0 = 17f / Soften
        const val FuseSeconds = .14f
        const val MaxChips = 340
        const val MaxDust = 160

        fun pixels(rect: CropRect): Pair<Int, Int> =
            (3024 * (rect.r - rect.l)).roundToInt() to (3780 * (rect.b - rect.t)).roundToInt()

        fun ease(t: Float): Float = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2) * (-2 * t + 2) / 2

        fun easeInOutCubic(t: Float): Float =
            if (t < .5f) 4 * t * t * t else 1 - (-2 * t + 2) * (-2 * t + 2) * (-2 * t + 2) / 2

        private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        private const val T = 0
        private const val R = 1
        private const val B = 2
        private const val L = 3

        private fun rectOf(a: FloatArray) = CropRect(a[L], a[T], a[R], a[B])

        private fun fill(a: FloatArray, rect: CropRect) {
            a[T] = rect.t
            a[R] = rect.r
            a[B] = rect.b
            a[L] = rect.l
        }
    }
}
