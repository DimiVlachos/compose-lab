package dev.dimvlachos.lab.core.presentation.components.amberpin

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal enum class AmberPhase {
    Idle,
    Pressing,
    Flow,
    Set,
    Lift,
    Pinned,
    Descend,
    Melt,
}

internal enum class AmberEvent {
    MenuOpened,
    Pour,
    Tink,
    Lift,
    Landed,
    Glow,
    Soften,
    Plip,
    Unpinned,
}

internal data class Drip(val x0: Float, val born: Float, val r: Float) {
    var t = -1f
    var len = 0f
    var y = 0f
    var fall = false
    var ft = 0f
    var v = 0f
}

@Stable
internal class AmberPinState {
    var phase by mutableStateOf(AmberPhase.Idle)
        private set

    var pinned by mutableStateOf(false)
        private set

    var menuOpen by mutableStateOf(false)
        private set

    var menuBelow by mutableStateOf(false)
        private set

    var glowing by mutableStateOf(false)
        private set

    // Draw reads this, not the plain floats, so a step redraws without recomposing.
    var frame by mutableIntStateOf(0)
        private set

    var reducedMotion = false

    var onEvent: ((AmberEvent) -> Unit)? = null

    var cover = 0f
        private set

    var set = 0f
        private set

    var lift = 0f
        private set

    var descend = 0f
        private set

    var melt = 0f
        private set

    var warm = 0f
        private set

    var warmX = 0f
        private set

    var warmY = 0f
        private set

    var drips: List<Drip> = emptyList()
        private set

    // In dp: the screen's while it is still, this state's while [scrolling].
    var scroll = 0f

    var now = 0f
        private set

    private var viewH = 0f
    private var maxScroll = 0f
    private var msgTop = 0f
    private var msgH = 0f

    private class Press(val x0: Float, val y0: Float, val t0: Float, val scripted: Boolean) {
        var menu = false
        var c0 = 0f
    }

    private var press: Press? = null

    private class Hold(val x0: Float, val y0: Float, val t0: Float, val scripted: Boolean) {
        var w0 = 0f
    }

    private var hold: Hold? = null

    private var takeOverAt = -1f

    private class Tween(val from: Float, val to: Float, val ms: Float, val t0: Float) {
        fun at(now: Float): Float = from + (to - from) * ease(progress(now))

        fun progress(now: Float): Float = if (ms <= 0f) 1f else ((now - t0) / ms).coerceIn(0f, 1f)
    }

    private var coverTween: Tween? = null
    private var warmTween: Tween? = null
    private var scrollTween: Tween? = null

    private enum class Stage {
        None,
        PinScroll,
        Flow,
        Set,
        Pause,
        Lift,
        DescScroll,
        Descend,
        Melt,
    }

    private var stage = Stage.None
    private var stageT0 = 0f
    private var flowC0 = 0f
    private var rang = false
    private var shown = false
    private var hid = false

    private var jumping = false
    private var glowUntil = -1f

    val busyDrawing: Boolean
        get() =
            stage != Stage.None ||
                phase == AmberPhase.Pressing ||
                press != null ||
                hold != null ||
                coverTween != null ||
                warmTween != null ||
                scrollTween != null ||
                jumping ||
                glowing ||
                warm > 0f ||
                drips.isNotEmpty()

    val scrolling: Boolean
        get() = scrollTween != null

    val scripted: Boolean
        get() = press?.scripted == true || hold?.scripted == true

    fun layoutChat(viewH: Float, maxScroll: Float, msgTop: Float, msgH: Float) {
        this.viewH = viewH
        this.maxScroll = maxScroll
        this.msgTop = msgTop
        this.msgH = msgH
    }

    private fun busy() =
        !(phase == AmberPhase.Idle || phase == AmberPhase.Pinned || phase == AmberPhase.Pressing) ||
            stage != Stage.None

    fun tapPin() {
        if (pinned) unpin() else pin()
    }

    fun pin() {
        if (busy() || pinned) return
        closeMenu()
        coverTween = null
        press = null
        if (reducedMotion) {
            phase = AmberPhase.Pinned
            cover = 1f
            set = 1f
            lift = 1f
            pinned = true
            onEvent?.invoke(AmberEvent.Landed)
            frame++
            return
        }
        startStage(Stage.PinScroll)
        ensureVisible()
        sequence()
        frame++
    }

    fun unpin() {
        if (busy() || !pinned) return
        closeMenu()
        hold = null
        if (reducedMotion) {
            warmTween = null
            warm = 0f
            phase = AmberPhase.Idle
            cover = 0f
            set = 0f
            lift = 0f
            pinned = false
            onEvent?.invoke(AmberEvent.Unpinned)
            frame++
            return
        }
        warmTween = if (warm > 0f) Tween(warm, 0f, CoolMs, now) else null
        phase = AmberPhase.Descend
        descend = 0f
        startStage(Stage.DescScroll)
        ensureVisible()
        sequence()
        frame++
    }

    private fun startStage(s: Stage) {
        stage = s
        stageT0 = now
    }

    /** Scrolls the chat so the message is in view, as the script's finger goes to it. */
    fun showMessage() {
        ensureVisible()
        frame++
    }

    /** Back to the chat as it opens, unpinned, with nothing moving: for the clip to loop. */
    fun reset() {
        press = null
        hold = null
        coverTween = null
        warmTween = null
        scrollTween = null
        stage = Stage.None
        jumping = false
        glowing = false
        menuOpen = false
        pinned = false
        phase = AmberPhase.Idle
        cover = 0f
        set = 0f
        lift = 0f
        descend = 0f
        melt = 0f
        warm = 0f
        drips = emptyList()
        frame++
    }

    // Scrolls the chat so the message is in view, under the pinned bar when there is one.
    private fun ensureVisible() {
        if (viewH <= 0f) return
        val top = if (pinned) PinnedClear else 12f
        val ty = msgTop - scroll
        if (ty >= top && ty + msgH <= viewH - 12f) return
        scrollTo((scroll + (ty + msgH / 2) - viewH * .55f).coerceIn(0f, maxScroll))
    }

    private fun scrollTo(to: Float) {
        jumping = false
        if (reducedMotion || abs(to - scroll) < 1f) {
            scrollTween = null
            scroll = to
            return
        }
        scrollTween = Tween(scroll, to, ScrollMs, now)
    }

    fun takeScroll(at: Float) {
        scrollTween ?: return
        scrollTween = null
        scroll = at
        frame++
    }

    fun jump() {
        if (busy() || !pinned) return
        val ty = msgTop - scroll
        val to = (scroll + (ty + msgH / 2) - (BarH + (viewH - BarH) * .45f)).coerceIn(0f, maxScroll)
        scrollTo(to)
        jumping = true
        frame++
    }

    fun pressDown(x: Float, y: Float, scripted: Boolean = false): Boolean {
        if (busy()) return false
        val p = Press(x, y, now, scripted)
        // Pressing again while a let-go bead is still sinking: it stops where it is and grows
        // again from there.
        if (coverTween != null && phase == AmberPhase.Pressing) {
            coverTween = null
            p.c0 = cover
        }
        press = p
        frame++
        return true
    }

    fun pressMove(x: Float, y: Float) {
        val p = press ?: return
        if (hypot(x - p.x0, y - p.y0) > MoveSlop) pressEnd()
    }

    fun pressEnd() {
        press ?: return
        press = null
        if (phase == AmberPhase.Pressing) coverTween = Tween(cover, 0f, SinkMs, now)
        frame++
    }

    fun chatScrolled() {
        val p = press ?: return
        if (!p.scripted && !p.menu) pressEnd()
    }

    fun openMenu() {
        menuBelow = menuGoesBelow(msgTop - scroll, pinned)
        menuOpen = true
    }

    fun closeMenu() {
        menuOpen = false
    }

    private fun pressTick() {
        val p = press ?: return
        val t = now - p.t0
        if (!p.menu && t > MenuAtMs) {
            p.menu = true
            openMenu()
            onEvent?.invoke(AmberEvent.MenuOpened)
        }
        // Holding a pinned message only opens the menu.
        if (pinned) return
        if (
            t > BeadAtMs &&
                (phase == AmberPhase.Idle || phase == AmberPhase.Pressing) &&
                !reducedMotion
        ) {
            if (phase == AmberPhase.Idle) {
                phase = AmberPhase.Pressing
                set = 0f
            }
            val k = smooth(BeadAtMs, PourAtMs, t)
            val g = BeadSize * k
            cover = if (p.c0 > 0f) max(g, lerp(p.c0, BeadSize, k)) else g
        }
        if (t > PourAtMs) {
            press = null
            pin()
        }
    }

    fun holdDown(x: Float, y: Float, scripted: Boolean = false): Boolean {
        if (busy() || !pinned) return false
        val h = Hold(x, y, now, scripted)
        h.w0 = warm
        warmTween = null
        hold = h
        warmX = x
        warmY = y
        frame++
        return true
    }

    fun holdMove(x: Float, y: Float) {
        val h = hold ?: return
        if (hypot(x - h.x0, y - h.y0) > HoldSlop) holdEnd(cancel = true)
    }

    fun holdEnd(cancel: Boolean) {
        val h = hold ?: return
        hold = null
        val t = now - h.t0
        warmTween = Tween(warm, 0f, CoolMs, now)
        if (!cancel && t < TapMs) jump()
        frame++
    }

    private fun holdTick() {
        val h = hold ?: return
        val t = now - h.t0
        warm = max(h.w0 * (1 - smooth(0f, WarmFromMs, t)), smooth(WarmFromMs, WarmAtMs, t))
        if (t > WarmAtMs) {
            hold = null
            unpin()
        }
    }

    fun stopScript() {
        if (press?.scripted == true) pressEnd()
        if (hold?.scripted == true) holdEnd(cancel = true)
    }

    fun reversePour() {
        if (stage == Stage.PinScroll) {
            stage = Stage.None
            if (phase == AmberPhase.Pressing) coverTween = Tween(cover, 0f, SinkMs, now)
            frame++
            return
        }
        if (phase != AmberPhase.Flow) return
        stage = Stage.None
        phase = AmberPhase.Pressing
        set = 0f
        coverTween = Tween(cover, 0f, SinkMs * (1 + 2 * cover), now)
        frame++
    }

    fun takeOverPour(): Boolean {
        if (phase != AmberPhase.Flow) return false
        takeOverAt = now
        return true
    }

    fun takeOverEnd() {
        val t0 = takeOverAt
        takeOverAt = -1f
        if (t0 >= 0f && now - t0 < TapMs) reversePour()
    }

    fun step(dt: Float) {
        var left = dt * 1000f
        do {
            val h = min(left, 1000f / 120f)
            now += h
            tick(h / 1000f)
            left -= h
        } while (left > 1e-3f)
        frame++
    }

    private fun tick(h: Float) {
        tweens()
        sequence()
        pressTick()
        holdTick()
        if (h > 0f) dripTick(h)
    }

    private fun tweens() {
        coverTween?.let {
            cover = it.at(now)
            if (it.progress(now) >= 1f) {
                coverTween = null
                if (phase == AmberPhase.Pressing && press == null) {
                    phase = AmberPhase.Idle
                    cover = 0f
                }
            }
        }
        warmTween?.let {
            warm = it.at(now)
            if (it.progress(now) >= 1f) {
                warmTween = null
                if (hold == null) warm = 0f
            }
        }
        scrollTween?.let {
            scroll = it.at(now)
            if (it.progress(now) >= 1f) {
                scrollTween = null
                if (jumping) {
                    jumping = false
                    glowing = true
                    glowUntil = now + GlowMs
                    onEvent?.invoke(AmberEvent.Glow)
                }
            }
        }
        if (jumping && scrollTween == null) {
            jumping = false
            glowing = true
            glowUntil = now + GlowMs
            onEvent?.invoke(AmberEvent.Glow)
        }
        if (glowing && now >= glowUntil) glowing = false
    }

    private fun sequence() {
        val t = now - stageT0
        when (stage) {
            Stage.None -> Unit
            Stage.PinScroll ->
                if (scrollTween == null) {
                    flowC0 = cover
                    phase = AmberPhase.Flow
                    set = 0f
                    onEvent?.invoke(AmberEvent.Pour)
                    startStage(Stage.Flow)
                }
            Stage.Flow -> {
                val ms = FlowMs * (1 - flowC0 * .6f)
                val p = (t / ms).coerceIn(0f, 1f)
                cover = lerp(flowC0, 1f, p)
                if (p >= 1f) {
                    phase = AmberPhase.Set
                    rang = false
                    startStage(Stage.Set)
                }
            }
            Stage.Set -> {
                val p = (t / SetMs).coerceIn(0f, 1f)
                set = ease(p)
                if (p > .55f && !rang) {
                    rang = true
                    onEvent?.invoke(AmberEvent.Tink)
                }
                if (p >= 1f) startStage(Stage.Pause)
            }
            Stage.Pause ->
                if (t >= PauseMs) {
                    phase = AmberPhase.Lift
                    lift = 0f
                    shown = false
                    onEvent?.invoke(AmberEvent.Lift)
                    startStage(Stage.Lift)
                }
            Stage.Lift -> {
                val p = (t / LiftMs).coerceIn(0f, 1f)
                lift = p
                if (p > .3f && !shown) {
                    shown = true
                    pinned = true
                }
                if (p >= 1f) {
                    stage = Stage.None
                    phase = AmberPhase.Pinned
                    onEvent?.invoke(AmberEvent.Landed)
                }
            }
            Stage.DescScroll ->
                if (scrollTween == null) {
                    hid = false
                    startStage(Stage.Descend)
                }
            Stage.Descend -> {
                val p = (t / DescendMs).coerceIn(0f, 1f)
                descend = p
                if (p > .25f && !hid) {
                    hid = true
                    pinned = false
                }
                if (p >= 1f) {
                    phase = AmberPhase.Melt
                    melt = 0f
                    set = 1f
                    drips =
                        listOf(.3f, .56f, .78f).mapIndexed { i, x ->
                            Drip(x, .22f + i * .14f, 3.6f + (i % 2) * .8f)
                        }
                    onEvent?.invoke(AmberEvent.Soften)
                    startStage(Stage.Melt)
                }
            }
            Stage.Melt -> {
                val p = (t / MeltMs).coerceIn(0f, 1f)
                melt = smooth(.12f, 1f, p)
                set = 1 - smooth(0f, .35f, p)
                if (p >= 1f) {
                    stage = Stage.None
                    phase = AmberPhase.Idle
                    cover = 0f
                    set = 0f
                    melt = 0f
                    lift = 0f
                    descend = 0f
                    onEvent?.invoke(AmberEvent.Unpinned)
                }
            }
        }
    }

    private fun dripTick(h: Float) {
        if (drips.isEmpty()) return
        for (d in drips) {
            if (d.t < 0f && phase == AmberPhase.Melt && melt > d.born) d.t = 0f
            if (d.t < 0f) continue
            d.t += h
            if (!d.fall) {
                d.len = min(10f, d.t * 16f / Soft)
                d.y = -2f + d.len * .6f + d.r * smooth(0f, .4f * Soft, d.t) * .6f
                if (d.t > DripHangS) {
                    d.fall = true
                    d.v = DripLetGo
                    onEvent?.invoke(AmberEvent.Plip)
                }
            } else {
                d.ft += h
                d.v += Gravity * h
                d.y += d.v * h
                d.len = max(d.r * 1.2f, d.len - h * 40f)
            }
        }
        drips = drips.filter { !(it.fall && it.ft > DripHangS) }
        if (phase != AmberPhase.Melt && drips.all { it.t < 0f }) drips = emptyList()
    }

    internal companion object {
        // The prototype's timings, 1.3 times slower: the menu at 450 ms, the bead at 700 and the
        // pour at 1200; the bar warm enough to let go at 850, warming from 150, and a tap under
        // 350; the bead's sink 380, the cool-down 360; the flow 2600, the set 1000, the pause 420,
        // the lift 1050, the descent 900, the melt 2000; a scroll 520, the glow 1300, and a drip
        // hanging 0.7 s before it falls.
        const val Soft = 1.3f
        const val MenuAtMs = 585f
        const val BeadAtMs = 910f
        const val PourAtMs = 1560f
        const val WarmAtMs = 1105f
        const val WarmFromMs = 195f
        const val TapMs = 455f
        const val SinkMs = 494f
        const val CoolMs = 468f
        const val FlowMs = 3380f
        const val SetMs = 1300f
        const val PauseMs = 546f
        const val LiftMs = 1365f
        const val DescendMs = 1170f
        const val MeltMs = 2600f
        const val ScrollMs = 676f
        const val GlowMs = 1690f
        const val DripHangS = .91f

        const val BeadSize = .14f

        const val MoveSlop = 10f
        const val HoldSlop = 12f

        const val BarH = 58f
        const val PinnedClear = 66f
        const val MenuRise = 52f

        // The prototype's drip let go at 40 dp/s and fell at 700 dp/s², softened like its time.
        const val DripLetGo = 40f / Soft
        const val Gravity = 700f / (Soft * Soft)

        fun menuGoesBelow(msgTop: Float, pinned: Boolean): Boolean =
            msgTop - MenuRise < if (pinned) 62f else 4f

        fun ease(t: Float): Float = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).let { it * it } / 2

        fun smooth(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }

        fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    }
}
