package dev.dimvlachos.lab.core.presentation.components.watermark

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkGeometry.Companion.clamp
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkGeometry.Companion.ease
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkGeometry.Companion.lerp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

internal class WatermarkInfo(
    val sent: String,
    val delivered: String,
    val readBy: String,
    val readAt: String,
)

internal enum class WatermarkEvent {
    Pick,
    Lift,
    Glow,
    Lower,
    Closed,
}

@Stable
internal class WatermarkState(private val random: Random = Random(9)) {
    val geometry = WatermarkGeometry()

    var reducedMotion = false

    var onEvent: ((WatermarkEvent) -> Unit)? = null

    var veil by mutableStateOf(false)
        private set

    var backEnabled by mutableStateOf(false)
        private set

    var hint by mutableStateOf(false)
        private set

    var hintCount by mutableIntStateOf(0)
        private set

    var resets by mutableIntStateOf(0)
        private set

    var frame by mutableIntStateOf(0)
        private set

    var t = 0f
        private set

    var target = 0f
        private set

    var velocity = 0f
        private set

    var sway = 0f
        private set

    var rot = 0f
        private set

    var now = 0.0
        private set

    val bob: Float
        get() = if (reducedMotion) 0f else sin(now / 1500).toFloat() * 1.2f * sway

    val tweening: Boolean
        get() = tw

    val lifted: Boolean
        get() = press && pressLifted

    val pressing: Boolean
        get() = press

    val lowering: Boolean
        get() = lower

    val busy: Boolean
        get() = press || lower || tw || !want.isNaN() || (t > 0f && !reducedMotion)

    val moteX = FloatArray(Motes)
    val moteY = FloatArray(Motes)
    val moteVx = FloatArray(Motes)
    val moteVy = FloatArray(Motes)
    val moteS = FloatArray(Motes)
    val motePh = FloatArray(Motes)

    private var tw = false
    private var twFrom = 0f
    private var twTo = 0f
    private var twT0 = 0.0
    private var twMs = 0.0
    private var twM0 = 0f

    private var want = Float.NaN
    private var wantS = Float.NaN
    private var said = 0

    private var press = false
    private var pressScripted = false
    private var pressX = 0f
    private var pressY = 0f
    private var pressCx = 0f
    private var pressCy = 0f
    private var pressT0 = 0.0
    private var pressLifted = false
    private var pressMoved = false
    private var pressDragged = false
    private var pressBase = 0f
    private var pressLy = 0f

    private var lower = false
    private var lowerScripted = false
    private var lowerY0 = 0f
    private var lowerT0 = 0f
    private var lowerMoved = false

    private var backing = false
    private var backT0 = 0f

    private var moteW = 0f
    private var moteH = 0f

    fun layout(w: Float, h: Float, bw: Float, bh: Float, sx: Float, sy: Float) {
        geometry.layout(w, h, bw, bh, sx, sy)
        if (w != moteW || h != moteH) seedMotes(w, h)
        frame++
    }

    private fun seedMotes(w: Float, h: Float) {
        moteW = w
        moteH = h
        val r = prototypeRandom(9)
        for (i in 0 until Motes) {
            moteX[i] = r() * w
            moteY[i] = h * .12f + r() * h * .66f
            moteVx[i] = (r() - .5f) * 5
            moteVy[i] = -2 - r() * 5
            moteS[i] = 1 + r() * 2.2f
            motePh[i] = r() * 6.28f
        }
    }

    fun setTarget(v: Float, vel: Float = 0f) {
        target = v
        want = Float.NaN
        val from = t
        val d = v - from
        if (abs(d) < 1e-4f && abs(vel) < .05f) {
            tw = false
            t = v
            velocity = 0f
            refresh()
            return
        }
        var ms = (if (v > 0f) UpMs else DownMs) * max(.35f, abs(d)).toDouble()
        var m0 = (vel * ms / 1000).toFloat()
        if (sign(m0) == sign(d) && abs(m0) > 3 * abs(d)) {
            ms = max(160.0, 3 * abs(d) * 1000.0 / abs(vel))
            m0 = (vel * ms / 1000).toFloat()
        } else if (sign(m0) != sign(d)) {
            m0 = clamp(m0, -2 * abs(d) - .05f, 2 * abs(d) + .05f)
        }
        if (reducedMotion) {
            tw = false
            t = v
            velocity = 0f
        } else {
            tw = true
            twFrom = from
            twTo = v
            twT0 = now
            twMs = ms
            twM0 = m0
        }
        onEvent?.invoke(if (v > 0f) WatermarkEvent.Lift else WatermarkEvent.Lower)
        refresh()
    }

    fun show() = setTarget(1f)

    fun hide() = setTarget(0f)

    fun toggle() = setTarget(if (target > 0f) 0f else 1f)

    fun lowerFirst(): Boolean {
        if (t <= 0f) return false
        press = false
        lower = false
        backing = false
        if (target > 0f || !tw) setTarget(0f, velocity)
        return true
    }

    fun reset() {
        tw = false
        press = false
        lower = false
        backing = false
        want = Float.NaN
        wantS = Float.NaN
        t = 0f
        target = 0f
        velocity = 0f
        sway = 0f
        rot = -.04f
        said = 0
        hint = false
        resets++
        refresh()
    }

    fun showHint() {
        hint = true
        hintCount++
    }

    fun hideHint() {
        hint = false
    }

    fun step(seconds: Float) {
        var left = seconds
        while (left > 1e-6f) {
            val h = min(left, 1f / 120f)
            now += h * 1000.0
            substep(h)
            left -= h
        }
        refresh()
    }

    private fun substep(h: Float) {
        if (press && !pressLifted && !pressMoved && now - pressT0 > LongPressMs) liftStart()
        val t0 = t
        if (tw) {
            val q = ((now - twT0) / twMs).coerceIn(0.0, 1.0).toFloat()
            t =
                clamp(
                    if (twM0 != 0f) herm(twFrom, twTo, twM0, q) else lerp(twFrom, twTo, ease(q)),
                    0f,
                    1f,
                )
            if (q >= 1f) {
                t = twTo
                tw = false
            }
        } else if (!want.isNaN()) {
            // The sheet follows the finger on a critically damped spring, so sparse touch samples
            // never teleport it and it picks up speed smoothly instead of leaping off.
            if (wantS.isNaN()) wantS = t
            wantS += (want - wantS) * min(1f, h * 40)
            velocity += (Spring * Spring * (wantS - t) - 2 * Spring * velocity) * h
            t = clamp(t + velocity * h, 0f, 1f)
        }
        if (want.isNaN()) wantS = Float.NaN
        if (h > 0f && want.isNaN()) velocity = (t - t0) / h
        val still = t > .97f && !press && !lower && !reducedMotion
        sway += ((if (still) 1f else 0f) - sway) * min(1f, h * 1.6f)
        val w = geometry.width
        var rt = -.04f
        if (press && pressLifted && w > 0f) rt += clamp((pressCx - w / 2) / w, -.6f, .6f) * .09f
        rt += sin(now / 1900).toFloat() * .008f * sway
        rot += (rt - rot) * min(1f, h * 5)
        if (t > 0f && !reducedMotion) moveMotes(h)
        if (t >= 1f && said != 1 && !press && !lower) {
            said = 1
            onEvent?.invoke(WatermarkEvent.Glow)
        }
        if (t <= 0f && said == 1) {
            said = 0
            onEvent?.invoke(WatermarkEvent.Closed)
        }
    }

    private fun moveMotes(h: Float) {
        val w = moteW
        val hh = moteH
        for (i in 0 until Motes) {
            moteX[i] += (moteVx[i] + sin(now / 900 + motePh[i]).toFloat() * 3) * h
            moteY[i] += moteVy[i] * h
            if (moteY[i] < hh * .08f) {
                moteY[i] = hh * .8f
                moteX[i] = random.nextFloat() * w
            }
            if (moteX[i] < -10f) moteX[i] = w + 10f else if (moteX[i] > w + 10f) moteX[i] = -10f
        }
    }

    private fun liftStart() {
        pressLifted = true
        pressLy = pressCy
        tw = false
        want = Float.NaN
        target = 1f
        pressBase = max(t, PickT)
        if (t < PickT) {
            if (reducedMotion) {
                t = PickT
            } else {
                tw = true
                twFrom = t
                twTo = PickT
                twT0 = now
                twMs = PickMs
                twM0 = 0f
            }
        }
        hideHint()
        onEvent?.invoke(WatermarkEvent.Pick)
    }

    fun pressStart(x: Float, y: Float, scripted: Boolean = false) {
        press = true
        pressScripted = scripted
        pressX = x
        pressY = y
        pressCx = x
        pressCy = y
        pressT0 = now
        pressLifted = false
        pressMoved = false
        pressDragged = false
        refresh()
    }

    fun pressMove(x: Float, y: Float, scripted: Boolean = false) {
        if (!press || scripted != pressScripted) return
        pressCx = x
        pressCy = y
        val dx = x - pressX
        val dy = y - pressY
        if (!pressLifted) {
            if (hypot(dx, dy) > SlopDp) pressMoved = true
            return
        }
        val up = pressLy - y
        if (abs(up) > 6f) pressDragged = true
        if (pressDragged) {
            tw = false
            want = clamp(pressBase + up / 170f, 0f, 1f)
        }
    }

    fun pressEnd(scripted: Boolean = false) {
        if (!press || scripted != pressScripted) return
        press = false
        if (!pressLifted) {
            if (!pressMoved) showHint()
            refresh()
            return
        }
        if (!pressDragged) setTarget(1f)
        else setTarget(if ((if (want.isNaN()) t else want) > .4f) 1f else 0f, velocity)
    }

    fun pressCancel() {
        if (!press) return
        press = false
        if (pressLifted) setTarget(if (t > .4f) 1f else 0f, velocity) else refresh()
    }

    val pressScriptedNow: Boolean
        get() = press && pressScripted

    val lowerScriptedNow: Boolean
        get() = lower && lowerScripted

    fun lowerStart(x: Float, y: Float, scripted: Boolean = false) {
        catchSheet()
        lower = true
        lowerScripted = scripted
        lowerY0 = y
        lowerT0 = t
        lowerMoved = false
        refresh()
    }

    // Both ways, unlike the prototype's veil, so a sheet caught on its way down can go back up.
    fun lowerMove(y: Float, scripted: Boolean = false) {
        if (!lower || scripted != lowerScripted) return
        val dy = y - lowerY0
        if (!lowerMoved && abs(dy) > 8f) {
            lowerMoved = true
            lowerT0 = t
        }
        if (lowerMoved) {
            tw = false
            want = clamp(lowerT0 - dy / 210f, 0f, 1f)
        }
    }

    fun lowerEnd(scripted: Boolean = false) {
        if (!lower || scripted != lowerScripted) return
        lower = false
        if (!lowerMoved) setTarget(0f, velocity)
        else setTarget(if ((if (want.isNaN()) t else want) > .7f) 1f else 0f, velocity)
    }

    fun lowerCancel() {
        if (!lower) return
        lower = false
        setTarget(if (t > .7f) 1f else 0f, velocity)
    }

    // The user's own drag owns the sheet, so a back gesture during it is used up and ignored.
    fun backProgress(f: Float) {
        if (press || lower) return
        if (!backing) {
            if (t <= 0f) return
            catchSheet()
            backing = true
            backT0 = t
        }
        tw = false
        want = clamp(backT0 * (1 - clamp(f, 0f, 1f)), 0f, 1f)
        refresh()
    }

    fun backCompleted() {
        val was = backing
        backing = false
        if (press || lower || t <= 0f) return
        if (was || target > 0f || !tw) setTarget(0f, velocity)
    }

    fun backCancelled() {
        if (!backing) return
        backing = false
        if (press || lower) return
        setTarget(1f, velocity)
    }

    // A touch or a back gesture on a moving sheet, rising or settling, hands it with the speed it
    // had to the spring follower, so it is caught where it is with no jump.
    private fun catchSheet() {
        if (!tw || reducedMotion) return
        tw = false
        want = t
        wantS = t
        // The spring coasts v / (ω·e) past its goal, so a fast sheet is caught with its speed
        // capped, to stop within about .05 of the finger.
        velocity = clamp(velocity, -CatchSpeed, CatchSpeed)
    }

    private fun refresh() {
        val v = (t > 0f || lower) && !press
        if (v != veil) veil = v
        // While the Watch tour's hand moves the sheet, back leaves the demo, as it always did.
        val b = t > 0f && !(press && pressScripted) && !(lower && lowerScripted)
        if (b != backEnabled) backEnabled = b
        frame++
    }

    internal companion object {
        const val Motes = 34
        const val LongPressMs = 380.0
        const val UpMs = 1500.0
        const val DownMs = 1235.0
        const val PickMs = 280.0
        const val PickT = .14f
        const val SlopDp = 14f
        const val Spring = 24f
        const val CatchSpeed = 2.9f

        fun herm(a: Float, b: Float, m0: Float, q: Float): Float {
            val q2 = q * q
            val q3 = q2 * q
            return (2 * q3 - 3 * q2 + 1) * a + (q3 - 2 * q2 + q) * m0 + (3 * q2 - 2 * q3) * b
        }

        // The prototype's Park–Miller generator, so the motes start where its did.
        fun prototypeRandom(seed: Int): () -> Float {
            var s = seed.toLong()
            return {
                s = (s * 16807) % 2147483647
                (s.toDouble() / 2147483647).toFloat()
            }
        }
    }
}
