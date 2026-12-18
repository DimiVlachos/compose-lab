package dev.dimvlachos.lab.core.presentation.components.cloudsteam

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal enum class CloudPhase {
    Idle,
    BackingUp,
    BackedUp,
    Freeing,
    Empty,
    Restoring,
    Restored,
}

internal enum class CellMode {
    Photo,
    Pool,
}

internal enum class CloudPill {
    BackUp,
    FreeUp,
    Restore,
    StartOver,
}

internal data class PillModel(val label: CloudPill?, val ghost: Boolean)

internal enum class CloudSay {
    BackingUp,
    BackedUp,
    Freed,
    Restoring,
    Restored,
    AllSafe,
    StartedOver,
}

internal sealed interface CloudSteamEvent {
    data class Say(val what: CloudSay) : CloudSteamEvent

    data object Start : CloudSteamEvent

    data class Safe(val rate: Float) : CloudSteamEvent

    data object Done : CloudSteamEvent

    data object Rain : CloudSteamEvent

    data class Drip(val rate: Float, val volume: Float) : CloudSteamEvent
}

// The strip's copy; the two counters are templates with `%1$d`.
internal data class CloudSteamText(
    val idleTitle: String,
    val idleSub: String,
    val backingTitle: String,
    val backingSub: String,
    val backedTitle: String,
    val backedSub: String,
    val freeingTitle: String,
    val freeingSub: String,
    val emptyTitle: String,
    val emptySub: String,
    val restoringTitle: String,
    val restoringSub: String,
    val restoredTitle: String,
    val restoredSub: String,
    val cloudIdle: String,
    val cloudBacking: String,
    val cloudSafe: String,
    val cloudFreeing: String,
    val cloudEmpty: String,
    val cloudRestoring: String,
) {
    fun title(s: CloudSteamState): String =
        when (s.phase) {
            CloudPhase.Idle -> idleTitle
            CloudPhase.BackingUp -> backingTitle.replace("%1\$d", (24 - s.pending).toString())
            CloudPhase.BackedUp -> backedTitle
            CloudPhase.Freeing -> freeingTitle
            CloudPhase.Empty -> emptyTitle
            CloudPhase.Restoring -> restoringTitle.replace("%1\$d", s.here.toString())
            CloudPhase.Restored -> restoredTitle
        }

    fun sub(s: CloudSteamState): String =
        when (s.phase) {
            CloudPhase.Idle -> idleSub
            CloudPhase.BackingUp -> backingSub
            CloudPhase.BackedUp -> backedSub
            CloudPhase.Freeing -> freeingSub
            CloudPhase.Empty -> emptySub
            CloudPhase.Restoring -> restoringSub
            CloudPhase.Restored -> restoredSub
        }

    fun cloudLabel(s: CloudSteamState): String =
        when (s.phase) {
            CloudPhase.Idle -> cloudIdle
            CloudPhase.BackingUp -> cloudBacking
            CloudPhase.BackedUp,
            CloudPhase.Restored -> cloudSafe
            CloudPhase.Freeing -> cloudFreeing
            CloudPhase.Empty -> cloudEmpty
            CloudPhase.Restoring -> cloudRestoring
        }
}

internal class Puddle(val x: Float, val y: Float, val big: Float, val seed: Float) {
    var r = 0f
    var t = 0f
}

internal class RainTarget(val x: Float, val y: Float, val big: Float, val k: Float)

internal class SteamCell(val index: Int, val scene: Int) {
    var x = 0f
    var y = 0f
    var local = true
    var backed = false
    var vis = 1f
    var warm = 0f
    var emit = 0f
    var acc = 0f
    var tickA = 0f
    var mode = CellMode.Photo
    val puddles = ArrayList<Puddle>()
    var drops = 0
    var landed = 0
    var wet = 0f
    var fill = 0f
    var fillT = -1f
    var targets: List<RainTarget> = emptyList()
    var order = 0

    var cols = intArrayOf(0xD0D4D8, 0xD0D4D8, 0xD0D4D8)
    internal var pixels: IntArray? = null
    internal var px = 0
}

internal class Wisp(
    var x: Float,
    var y: Float,
    var r: Float,
    val rmax: Float,
    val colour: Int,
    val sprite: Int,
) {
    var vx = 0f
    var vy = -30f
    var a = 0f
    var age = 0f
    internal val trail = FloatArray(TrailMax * 2)
    internal var trailN = 0
    private var head = 0

    init {
        push(x, y)
    }

    internal fun push(px: Float, py: Float) {
        head = (head + 1) % TrailMax
        trail[head * 2] = px
        trail[head * 2 + 1] = py
        if (trailN < TrailMax) trailN++
    }

    internal fun lastX() = trail[head * 2]

    internal fun lastY() = trail[head * 2 + 1]

    fun behind(d: Float, out: FloatArray) {
        var x = this.x
        var y = this.y
        var left = d
        var i = 0
        while (i < trailN && left > 0f) {
            val k = ((head - i) % TrailMax + TrailMax) % TrailMax
            val tx = trail[k * 2]
            val ty = trail[k * 2 + 1]
            val l = hypot(x - tx, y - ty)
            if (l >= left) {
                val f = left / l
                out[0] = x + (tx - x) * f
                out[1] = y + (ty - y) * f
                return
            }
            left -= l
            x = tx
            y = ty
            i++
        }
        out[0] = x
        out[1] = y
    }

    internal companion object {
        const val TrailMax = 12
    }
}

internal class Drop(
    val cell: Int,
    val target: RainTarget,
    val jx: Float,
    var y: Float,
    var vy: Float,
    val colour: Int,
) {
    var x = 0f
    var ty = 0f
}

internal class Splash(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val r: Float,
    val colour: Int,
) {
    var a = .95f
}

internal class Ring(val x: Float, val y: Float) {
    var r = 1f
    var a = 1f
}

internal class TintBlob(val id: Int, val sprite: Int) {
    var a = 0f
    var leaving = false
}

@Stable
internal class CloudSteamState(private val random: Random = Random.Default) {
    var reducedMotion = false

    var onEvent: ((CloudSteamEvent) -> Unit)? = null

    var frame by mutableIntStateOf(0)
        private set

    var version by mutableIntStateOf(0)
        private set

    var phase = CloudPhase.Idle
        private set

    val cells = List(24) { SteamCell(it, CloudSteamScenes.Order[it]) }
    val wisps = ArrayList<Wisp>()
    val drops = ArrayList<Drop>()
    val splashes = ArrayList<Splash>()
    val rings = ArrayList<Ring>()

    val tints = ArrayList<TintBlob>()
    private var tintIds = 0

    var t = 0f
        private set

    var now = 0.0
        private set

    var ambientMs = 0.0
        private set

    var ambientSpeed = 0f
        private set

    var swell = 0f
        private set

    var swellIn = 0f
        private set

    var grow = 0f
        private set

    var tint = 0f
        private set

    var spread = 0f
        private set

    var dark = 0f
        private set

    var pull = 0f
        private set

    var checkA = 0f
        private set

    var badgeA = 1f
        private set

    var badgeN = 24
        private set

    var hiss = 0f
        private set

    var absorbed = 0
        private set

    var expired = 0
        private set

    var goneAlpha = 0f
        private set

    private var restoreEnd = 1e9f
    private var lastDrip = -1e9
    private var press: Press? = null

    private class Press(val x0: Float, val y0: Float, val at: Double) {
        var x = x0
        var y = y0
        var pull = 0f
        var moved = 0f
    }

    var width = 0f
        private set

    var height = 0f
        private set

    var gridX = 0f
        private set

    var gridY = 0f
        private set

    var gridW = 0f
        private set

    var gridH = 0f
        private set

    var cellSize = 0f
        private set

    var cloudX = 0f
        private set

    var cloudY = 0f
        private set

    var band = 0f
        private set

    fun layout(
        w: Float,
        h: Float,
        gridX: Float,
        gridY: Float,
        gridW: Float,
        gridH: Float,
        cloudX: Float,
        cloudY: Float,
    ) {
        val same =
            w == width &&
                h == height &&
                gridX == this.gridX &&
                gridY == this.gridY &&
                gridW == this.gridW &&
                gridH == this.gridH &&
                cloudX == this.cloudX &&
                cloudY + 1 == this.cloudY
        if (same) return
        width = w
        height = h
        this.gridX = gridX
        this.gridY = gridY
        this.gridW = gridW
        this.gridH = gridH
        cellSize = (gridW - Gap * 3) / 4
        this.cloudX = cloudX
        this.cloudY = cloudY + 1
        band = gridY - 7 + BandDrop
        for (c in cells) {
            c.x = gridX + (c.index % 4) * (cellSize + Gap)
            c.y = gridY + (c.index / 4) * (cellSize + Gap)
        }
        version++
    }

    fun setArt(cell: Int, cols: IntArray, pixels: IntArray, px: Int) {
        val c = cells[cell]
        c.cols = IntArray(3) { lift(cols[it]) }
        c.pixels = pixels
        c.px = px
        frame++
    }

    val pending: Int
        get() = cells.count { !it.backed }

    val here: Int
        get() = cells.count { it.local }

    val pill: PillModel
        get() =
            when (phase) {
                CloudPhase.Idle -> PillModel(CloudPill.BackUp, ghost = false)
                CloudPhase.BackedUp -> PillModel(CloudPill.FreeUp, ghost = true)
                CloudPhase.Empty -> PillModel(CloudPill.Restore, ghost = false)
                CloudPhase.Restored -> PillModel(CloudPill.StartOver, ghost = true)
                else -> PillModel(null, ghost = false)
            }

    fun waterAlpha(c: SteamCell) = .1f * c.wet

    // The prototype's busy signature: while nothing moves, the loop can sleep.
    val settled: Boolean
        get() = ambientSpeed == 0f && calm()

    private fun tintFloor() = if (phase == CloudPhase.Idle) 0f else .45f

    private fun growTarget() =
        when (phase) {
            CloudPhase.BackingUp -> (1 - pending / 24f).coerceIn(0f, 1f)
            CloudPhase.Idle -> 0f
            else -> .4f
        }

    private fun calm(): Boolean {
        if (wisps.isNotEmpty() || drops.isNotEmpty() || splashes.isNotEmpty()) return false
        if (rings.isNotEmpty() || press != null) return false
        if (phase == CloudPhase.BackingUp || phase == CloudPhase.Restoring) return false
        if (phase == CloudPhase.Freeing) return false
        if (swell > .002f || pull > .1f || swellIn > .001f) return false
        if (abs(tint - tintFloor()) > .002f || abs(grow - growTarget()) > .002f) return false
        for (b in tints) if (b.a != if (b.leaving) 0f else 1f) return false
        if (abs(spread - if (phase == CloudPhase.Restoring) 1f else 0f) > .002f) return false
        if (badgeA > .002f && badgeA < .998f) return false
        val wantCheck = if (checkWanted()) 1f else 0f
        if (abs(checkA - wantCheck) > .002f) return false
        for (c in cells) {
            if (c.wet > .002f) return false
            if (abs(c.tickA - if (c.backed && c.local) 1f else 0f) > .002f) return false
            if (c.local && c.vis < 1f && phase != CloudPhase.Freeing) return false
        }
        return true
    }

    val circles = FloatArray(BandPuffs * 3)

    val rect = FloatArray(4)

    var shapeK = 1f
        private set

    fun updateShape() {
        val k = 1 + .2f * grow + .16f * swell
        val sp = ease(spread)
        val cx = cloudX
        val cy = cloudY + pull * .55f
        val sy = 1 + pull * .004f
        val drift = (now / 900.0).toFloat()
        for (i in 0 until BandPuffs) {
            val ic = i % Icon.size
            val f = i / (BandPuffs - 1f)
            val ax = cx + Icon[ic][0] * CloudSize * k
            val ay = cy + Icon[ic][1] * CloudSize * k * sy
            val ar = Icon[ic][2] * CloudSize * k * (if (i < Icon.size) 1f else .6f)
            val low = i % 2 == 1
            val bx = 6 + f * (width - 12) + sin(i * 2.3f) * 5
            val by =
                band + (if (low) 6f else -4f) + sin(i * 1.7f + 1) * 4 + sin(drift + i) * 1.5f * sp
            val br = if (low) 10 + 4 * abs(sin(i * 3.1f)) else 13 + 7 * abs(sin(i * 2.9f + .4f))
            circles[i * 3] = lerp(ax, bx, sp)
            circles[i * 3 + 1] = lerp(ay, by, sp)
            circles[i * 3 + 2] = lerp(ar, br, sp)
        }
        rect[0] = lerp(cx - .55f * CloudSize * k, 14f, sp)
        rect[1] = lerp(cy + .06f * CloudSize * k * sy, band - 2, sp)
        rect[2] = lerp(CloudSize * k, width - 28, sp)
        rect[3] = lerp(.27f * CloudSize * k * sy, 12f, sp)
        shapeK = k
    }

    fun step(h: Float) {
        now += h * 1000.0
        frame++
        if (h <= 0f) return
        t += h
        run {
            val d = swellIn * (1 - exp(-h * 12))
            swellIn -= d
            swell = min(1f, swell + d)
        }
        swell = max(0f, swell - h * .9f * swell - h * .02f)
        val p = press
        pull += ((p?.pull ?: 0f) - pull) * (1 - exp(-h * (if (p != null) 20f else 9f)))
        val wantSpread = phase == CloudPhase.Restoring && t < restoreEnd
        spread = (spread + if (wantSpread) h / .9f else -h / 1.1f).coerceIn(0f, 1f)
        dark = (dark + if (wantSpread) h / 1.2f else -h / 1.4f).coerceIn(0f, 1f)
        checkA = (checkA + if (checkWanted()) h / .6f else -h / .4f).coerceIn(0f, 1f)
        val nP = pending
        val wantBadge = nP > 0 && phase != CloudPhase.Restoring
        if (nP > 0) badgeN = nP
        badgeA = (badgeA + if (wantBadge) h / .45f else -h / .45f).coerceIn(0f, 1f)
        grow += (growTarget() - grow) * (1 - exp(-h * 2))
        updateShape()

        if (phase == CloudPhase.BackingUp) stepBackup(h)
        if (phase == CloudPhase.Freeing) {
            for (c in cells) if (t > c.order * .035f) c.vis = max(0f, c.vis - h / .55f)
            if (cells.all { it.vis == 0f }) {
                cells.forEach { it.local = false }
                phase = CloudPhase.Empty
                say(CloudSay.Freed)
                version++
            }
        }
        if (phase == CloudPhase.Restoring) stepRestore(h)
        for (c in cells) {
            // Reduced motion restores by crossfading each photo back in.
            if (c.local && c.vis < 1f && phase != CloudPhase.Freeing)
                c.vis = min(1f, c.vis + h / .6f)
            val ticked = c.backed && c.local && c.mode == CellMode.Photo
            c.tickA = (c.tickA + if (ticked) h / .35f else -h / .4f).coerceIn(0f, 1f)
            c.wet =
                if (c.mode == CellMode.Pool) min(1f, c.wet + h * 4) else max(0f, c.wet - h / 1.6f)
        }
        if (phase != CloudPhase.Restoring && phase != CloudPhase.BackingUp) {
            val floor = tintFloor()
            tint =
                if (tint > floor) max(floor, tint - h * .25f)
                else tint + (floor - tint) * (1 - exp(-h * 1.6f / 1.3f))
        }
        stepSteam(h)
        stepRain(h)
        stepTints(h)
        // The tint keeps drifting while anything else moves, then eases to a stop so the loop can
        // sleep.
        ambientSpeed = (ambientSpeed + if (calm()) -h / 1f else h / 1f).coerceIn(0f, 1f)
        ambientMs += h * 1000.0 * ease(ambientSpeed)
        val hissTo = if (phase == CloudPhase.BackingUp) (wisps.size / 120f).coerceIn(0f, 1f) else 0f
        hiss = lerp(hiss, hissTo, .05f)
    }

    private fun checkWanted() =
        ((phase == CloudPhase.BackingUp && pending == 0) ||
            phase == CloudPhase.BackedUp ||
            phase == CloudPhase.Restored ||
            phase == CloudPhase.Empty) && spread < .05f

    private fun stepBackup(h: Float) {
        for (c in cells) {
            val start = c.order * .16f
            if (t < start || c.backed) {
                if (c.backed) c.warm = max(0f, c.warm - h / .7f)
                continue
            }
            c.warm = min(1f, c.warm + h / .45f)
            if (c.warm > .5f) {
                c.emit += h / 1.5f
                if (!reducedMotion) emitSteam(c, h)
            }
            if (c.emit >= 1f) {
                c.backed = true
                onEvent?.invoke(CloudSteamEvent.Safe(1f + random.nextFloat() * 300f / 1900f))
                version++
            }
        }
        if (cells.all { it.backed && it.warm == 0f }) {
            phase = CloudPhase.BackedUp
            say(CloudSay.BackedUp)
            onEvent?.invoke(CloudSteamEvent.Done)
            version++
        }
    }

    private fun stepRestore(h: Float) {
        if (t > .7f) {
            for (c in cells) {
                if (c.local) continue
                val start = .7f + c.order * .13f
                while (c.drops < c.targets.size && t > start + c.drops * .045f) {
                    spawnDrop(c, c.targets[c.drops++])
                }
                for (p in c.puddles) {
                    p.t += h
                    p.r = p.big * easeOut(p.t / 1f)
                }
                if (c.drops == c.targets.size && c.landed == c.targets.size) {
                    if (c.fillT < 0f) c.fillT = t
                    c.fill = easeOut((t - c.fillT) / .75f)
                    if (c.fill >= 1f) {
                        c.local = true
                        c.mode = CellMode.Photo
                        c.vis = 1f
                        c.puddles.clear()
                        version++
                    }
                }
            }
        }
        if (cells.all { it.local } && drops.isEmpty()) {
            if (restoreEnd > 1e8f) restoreEnd = t
            if (spread == 0f) {
                phase = CloudPhase.Restored
                say(CloudSay.Restored)
                onEvent?.invoke(CloudSteamEvent.Done)
                version++
            }
        }
        tint = max(0f, tint - h * .12f)
    }

    private fun stepSteam(h: Float) {
        val time = (now / 1000.0).toFloat()
        var i = wisps.size - 1
        while (i >= 0) {
            val p = wisps[i]
            p.age += h
            curl(p.x, p.y, time)
            val cx = curlX
            val cy = curlY
            val dx = cloudX - p.x
            val dy = cloudY - p.y
            val dist = hypot(dx, dy).takeIf { it > 0f } ?: 1f
            // Rises slowly and curls first, like steam off a cup; then the cloud draws it up.
            val pullK = min(1f, smooth(.7f, 2.2f, p.age) + smooth(0f, 1f, 1 - dist / 110))
            val sp = 120 + 180 * smooth(1f, 2.8f, p.age)
            val wob = 95 * (1 - pullK * .65f)
            val tx = cx * wob + dx / dist * sp * pullK
            val ty = -45 * (1 - pullK) + cy * wob + dy / dist * sp * pullK
            val k = 1 - exp(-h * (2.4f + 6 * smooth(90f, 20f, dist)))
            p.vx += (tx - p.vx) * k
            p.vy += (ty - p.vy) * k
            p.x += p.vx * h
            p.y += p.vy * h
            if (hypot(p.x - p.lastX(), p.y - p.lastY()) > 4f) p.push(p.x, p.y)
            p.r = min(p.rmax, p.r + h * 8) * (if (dist < 80) lerp(.3f, 1f, dist / 80) else 1f)
            // Fully faded by the time it is absorbed or expires, so no wisp ever blinks out.
            val reach = CloudSize * .55f
            p.a =
                min(1f, p.age / .45f) *
                    smooth(reach, reach + 30, dist) *
                    (1 - smooth(4.8f, 5.5f, p.age))
            if (dist < reach || p.age > 5.5f) {
                goneAlpha = max(goneAlpha, p.a)
                wisps.removeAt(i)
                if (p.age <= 5.5f) {
                    absorbed++
                    swellIn += .035f
                    tint = min(1f, tint + .02f)
                    if (random.nextFloat() < .08f) addTint(p.sprite)
                } else {
                    expired++
                }
            }
            i--
        }
    }

    private fun addTint(sprite: Int) {
        tints += TintBlob(tintIds++, sprite)
        if (tints.count { !it.leaving } > MaxTints) tints.first { !it.leaving }.leaving = true
    }

    private fun stepTints(h: Float) {
        var i = tints.size - 1
        while (i >= 0) {
            val b = tints[i]
            b.a = (b.a + if (b.leaving) -h / .6f else h / .6f).coerceIn(0f, 1f)
            if (b.leaving && b.a == 0f) tints.removeAt(i)
            i--
        }
        if (phase == CloudPhase.Idle && tint == 0f) tints.clear()
    }

    private fun emitSteam(c: SteamCell, h: Float) {
        val rate =
            if (wisps.size > 240) 0f else 11 * sin(PI.toFloat() * c.emit.coerceIn(0f, 1f)) + 3
        c.acc += rate * h
        while (c.acc >= 1f) {
            c.acc--
            val j = random.nextInt(3)
            val x = c.x + cellSize * (.12f + random.nextFloat() * .76f)
            val y = c.y + cellSize * (.25f + random.nextFloat() * .6f)
            val r = 4 + random.nextFloat() * 3
            wisps += Wisp(x, y, r, 13 + random.nextFloat() * 8, c.cols[j], c.index * 3 + j)
        }
    }

    private fun spawnDrop(c: SteamCell, tg: RainTarget) {
        val y0 = rect[1] + rect[3] - 4
        val d =
            Drop(
                c.index,
                tg,
                (random.nextFloat() - .5f) * 3,
                y0,
                120 + random.nextFloat() * 60,
                pixelAt(c, tg.x * cellSize, tg.y * cellSize),
            )
        d.x = c.x + tg.x * cellSize + d.jx
        d.ty = c.y + tg.y * cellSize
        drops += d
    }

    private fun pixelAt(c: SteamCell, lx: Float, ly: Float): Int {
        val px = c.pixels ?: return 0x8A9099
        val n = c.px
        val x = (lx / cellSize * n).roundToInt().coerceIn(0, n - 1)
        val y = (ly / cellSize * n).roundToInt().coerceIn(0, n - 1)
        return px[y * n + x] and 0xFFFFFF
    }

    private fun stepRain(h: Float) {
        var i = drops.size - 1
        while (i >= 0) {
            val d = drops[i]
            val c = cells[d.cell]
            d.vy = min(900f, d.vy + 1500 * h)
            d.y += d.vy * h
            d.x = c.x + d.target.x * cellSize + d.jx
            d.ty = c.y + d.target.y * cellSize
            if (d.y >= d.ty) {
                drops.removeAt(i)
                c.landed++
                c.mode = CellMode.Pool
                c.puddles += Puddle(d.target.x, d.target.y, d.target.big, random.nextFloat() * 6)
                if (!reducedMotion) {
                    repeat(5) {
                        val a = -PI.toFloat() * (.15f + .7f * random.nextFloat())
                        val v = 40 + random.nextFloat() * 60
                        val r = .9f + random.nextFloat() * 1.1f
                        splashes += Splash(d.x, d.ty, cos(a) * v, sin(a) * v, r, d.colour)
                    }
                    rings += Ring(d.x, d.ty)
                }
                drip()
            }
            i--
        }
        i = splashes.size - 1
        while (i >= 0) {
            val s = splashes[i]
            s.vy += 420 * h
            s.x += s.vx * h
            s.y += s.vy * h
            s.a -= h * 2.6f
            if (s.a <= 0f) splashes.removeAt(i)
            i--
        }
        i = rings.size - 1
        while (i >= 0) {
            val r = rings[i]
            r.r += h * 26
            r.a -= h * 2.4f
            if (r.a <= 0f) rings.removeAt(i)
            i--
        }
    }

    private fun drip() {
        if (now - lastDrip < 30.0) return
        lastDrip = now
        val f = 700 + random.nextFloat() * 900
        val volume = (.018f + random.nextFloat() * .02f) / .038f
        onEvent?.invoke(CloudSteamEvent.Drip(f / DripHz, volume))
    }

    private fun say(what: CloudSay) {
        onEvent?.invoke(CloudSteamEvent.Say(what))
    }

    private fun orderBy(key: (SteamCell) -> Float) {
        cells.sortedBy(key).forEachIndexed { k, c -> c.order = k }
    }

    fun backUp() {
        if (phase != CloudPhase.Idle) return
        phase = CloudPhase.BackingUp
        t = 0f
        // Nearest the cloud first, so the steam starts right under it.
        orderBy { hypot(it.x - cloudX, it.y - cloudY) }
        for (c in cells) {
            c.emit = 0f
            c.warm = 0f
            c.acc = 0f
        }
        if (reducedMotion) {
            cells.forEach { it.backed = true }
            phase = CloudPhase.BackedUp
        }
        say(if (reducedMotion) CloudSay.BackedUp else CloudSay.BackingUp)
        onEvent?.invoke(CloudSteamEvent.Start)
        version++
    }

    fun freeUp() {
        if (phase != CloudPhase.BackedUp && phase != CloudPhase.Restored) return
        phase = CloudPhase.Freeing
        t = 0f
        orderBy { it.index.toFloat() }
        version++
    }

    fun restore() {
        if (phase != CloudPhase.Empty) return
        phase = CloudPhase.Restoring
        t = 0f
        restoreEnd = 1e9f
        orderBy { it.index + sin(it.index * 12.9f) * 1.2f }
        for (c in cells) {
            c.drops = 0
            c.landed = 0
            c.puddles.clear()
            c.fill = 0f
            c.fillT = -1f
            c.mode = CellMode.Pool
            c.vis = 1f
            val r = CloudSteamScenes.parkMiller(c.index * 31 + 5)
            val targets = ArrayList<RainTarget>(16)
            for (gy in 0 until 4) for (gx in 0 until 4) {
                val x = (gx + .2f + r().toFloat() * .6f) / 4
                val y = (gy + .2f + r().toFloat() * .6f) / 4
                val big = .16f * (.8f + r().toFloat() * .45f)
                targets += RainTarget(x, y, big, r().toFloat())
            }
            c.targets = targets.sortedBy { it.k }
        }
        if (reducedMotion) {
            for (c in cells) {
                c.local = true
                c.mode = CellMode.Photo
                c.vis = 0f
            }
            phase = CloudPhase.Restored
            restoreEnd = 0f
        }
        say(if (reducedMotion) CloudSay.Restored else CloudSay.Restoring)
        onEvent?.invoke(CloudSteamEvent.Rain)
        version++
    }

    fun startOver() {
        if (phase != CloudPhase.Restored && phase != CloudPhase.BackedUp) return
        for (c in cells) {
            c.backed = false
            c.local = true
            c.vis = 1f
            c.mode = CellMode.Photo
        }
        phase = CloudPhase.Idle
        say(CloudSay.StartedOver)
        version++
    }

    fun cloudAction() {
        when (phase) {
            CloudPhase.Idle -> backUp()
            CloudPhase.Empty -> restore()
            CloudPhase.BackedUp,
            CloudPhase.Restored -> {
                say(CloudSay.AllSafe)
                swellIn += .3f
                version++
            }
            else -> Unit
        }
    }

    fun pillAction() {
        when (phase) {
            CloudPhase.Idle -> backUp()
            CloudPhase.BackedUp -> freeUp()
            CloudPhase.Empty -> restore()
            CloudPhase.Restored -> startOver()
            else -> Unit
        }
    }

    fun pressStart(x: Float, y: Float) {
        press = Press(x, y, now)
        version++
    }

    fun pressMove(x: Float, y: Float) {
        val p = press ?: return
        p.x = x
        p.y = y
        val dy = y - p.y0
        p.moved = max(p.moved, hypot(x - p.x0, dy))
        p.pull = if (dy > 0f) 90 * (1 - exp(-dy / 90)) else 0f
    }

    fun pressEnd() {
        val p = press ?: return
        press = null
        val quick = now - p.at < 600.0
        if (p.y - p.y0 > 36f || (p.moved < 12f && quick)) cloudAction()
        version++
    }

    fun pressCancel() {
        if (press == null) return
        press = null
        version++
    }

    val pressed: Boolean
        get() = press != null

    fun reset() {
        press = null
        wisps.clear()
        drops.clear()
        splashes.clear()
        rings.clear()
        tints.clear()
        phase = CloudPhase.Idle
        t = 0f
        swell = 0f
        swellIn = 0f
        grow = 0f
        tint = 0f
        ambientSpeed = 0f
        spread = 0f
        dark = 0f
        pull = 0f
        checkA = 0f
        badgeA = 1f
        badgeN = 24
        hiss = 0f
        restoreEnd = 1e9f
        for (c in cells) {
            c.local = true
            c.backed = false
            c.vis = 1f
            c.warm = 0f
            c.emit = 0f
            c.tickA = 0f
            c.mode = CellMode.Photo
            c.wet = 0f
            c.fill = 0f
            c.fillT = -1f
            c.drops = 0
            c.landed = 0
            c.puddles.clear()
        }
        updateShape()
        frame++
        version++
    }

    private var curlX = 0f
    private var curlY = 0f

    private fun curl(x: Float, y: Float, t: Float) {
        val e = .6f
        curlX = (field(x, y + e, t) - field(x, y - e, t)) / (2 * e)
        curlY = -(field(x + e, y, t) - field(x - e, y, t)) / (2 * e)
    }

    private fun field(a: Float, b: Float, t: Float): Float {
        val s = .018f
        return noise(a * s + t * .13f, b * s - t * .09f) +
            .5f * noise(a * s * 2.1f - t * .2f, b * s * 2.1f + 7.3f)
    }

    internal companion object {
        const val Gap = 2f
        const val CloudSize = 34f
        const val BandPuffs = 17
        const val MaxTints = 9

        // How much lower the rain band hangs than the prototype's, so it clears the strip's
        // subtitle while restoring.
        const val BandDrop = 8f

        // The drip clip's own pitch: a drop of f Hz plays it at f / DripHz.
        const val DripHz = 1150f

        val Icon =
            arrayOf(
                floatArrayOf(-.36f, .1f, .25f),
                floatArrayOf(-.08f, -.14f, .33f),
                floatArrayOf(.27f, -.02f, .27f),
                floatArrayOf(.44f, .14f, .18f),
                floatArrayOf(-.55f, .16f, .15f),
            )

        fun ease(t: Float): Float = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).pow(2) / 2

        fun easeOut(t: Float): Float = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)

        fun smooth(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }

        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        fun lift(rgb: Int): Int {
            fun ch(v: Int) = (v + (255 - v) * .22f).toInt()
            return (ch(rgb shr 16 and 255) shl 16) or
                (ch(rgb shr 8 and 255) shl 8) or
                ch(rgb and 255)
        }

        private val perm =
            IntArray(512).also { perm ->
                val r = CloudSteamScenes.parkMiller(7)
                val p = IntArray(256) { it }
                for (i in 255 downTo 1) {
                    val j = floor(r() * (i + 1)).toInt()
                    val tmp = p[i]
                    p[i] = p[j]
                    p[j] = tmp
                }
                for (i in 0 until 512) perm[i] = p[i and 255]
            }

        private fun grad(hash: Int, x: Float, y: Float): Float {
            val a = hash * .0245436926f
            return cos(a) * x + sin(a) * y
        }

        private fun fade(t: Float) = t * t * t * (t * (t * 6 - 15) + 10)

        fun noise(x0: Float, y0: Float): Float {
            val fx = floor(x0)
            val fy = floor(y0)
            val xi = fx.toInt() and 255
            val yi = fy.toInt() and 255
            val x = x0 - fx
            val y = y0 - fy
            val u = fade(x)
            val v = fade(y)
            val a = perm[xi] + yi
            val b = perm[xi + 1] + yi
            return lerp(
                lerp(grad(perm[a], x, y), grad(perm[b], x - 1, y), u),
                lerp(grad(perm[a + 1], x, y - 1), grad(perm[b + 1], x - 1, y - 1), u),
                v,
            )
        }
    }
}
