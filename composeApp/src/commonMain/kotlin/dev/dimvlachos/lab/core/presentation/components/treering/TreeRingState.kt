package dev.dimvlachos.lab.core.presentation.components.treering

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal enum class TreeRingPhase {
    Chat,
    Growing,
    Slice,
    Ungrowing,
}

internal sealed interface TreeRingEvent {
    data class Opened(val month: Int) : TreeRingEvent

    data class Picked(val month: Int, val tick: Float) : TreeRingEvent

    data class Jumped(val month: Int) : TreeRingEvent
}

internal class BubbleBox(
    val id: Int,
    val month: Int,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
)

internal class Flyer(val id: Int, val path: CurlPath)

internal class Strip(val left: Float, val right: Float)

internal fun chatColumnWidth(w: Float, h: Float): Float =
    if (isWideStage(w.dp, h.dp)) min(w / 2, TreeRingState.WideColumn) else w

// A request to scroll the chat to [month]'s date pill; a new one each time, so the same month asked
// for twice scrolls twice.
internal class ScrollRequest(val month: Int, val glide: Boolean = false)

@Stable
internal class TreeRingState(val months: List<MonthRing>) {
    val count = months.size

    var phase by mutableStateOf(TreeRingPhase.Chat)
        private set

    var p by mutableFloatStateOf(0f)
        private set

    // Bumped whenever something drawn moves without p: the label, the sheen, a glow.
    var frame by mutableIntStateOf(0)
        private set

    var sel by mutableIntStateOf(-1)
        private set

    var flock: List<Flyer> by mutableStateOf(emptyList())
        private set

    var scroll: ScrollRequest? by mutableStateOf(null)
        private set

    var reducedMotion = false

    var entry = count - 1
        private set

    var dest = -1
        private set

    var slice: SliceGeometry? by mutableStateOf(null)
        private set

    // The wood drawn for the last slice, kept with the state so a demo run again draws at once.
    var wood: TreeRingWood? by mutableStateOf(null)

    var width = 0f
        private set

    var height = 0f
        private set

    var chatTop = 0f
        private set

    var chatH = 0f
        private set

    var chatW = 0f
        private set

    var wide by mutableStateOf(false)
        private set

    var hidden: Set<Int> by mutableStateOf(emptySet())
        private set

    private var gliding = false

    var bubbles: () -> List<BubbleBox> = { emptyList() }
    var landing: (Int) -> List<BubbleBox> = { emptyList() }
    var topMonth: () -> Int = { count - 1 }
    var onEvent: ((TreeRingEvent) -> Unit)? = null

    var grows = true
        private set

    var touch: Offset? = null
        private set

    var labelW = 0f
    var labelH = 0f

    var labelTh = -PI.toFloat() / 2
        private set

    var labelR = 0f
        private set

    var labelT = 0f
        private set

    var labelLift = 16f
        private set

    var sheenX = 0f
        private set

    var sheenY = 0f
        private set

    private var labelOn = false
    private var labelAim = -PI.toFloat() / 2
    private var vTh = 0f
    private var vR = 0f
    private var vT = 0f
    private var vLift = 0f

    private var now = 0f
    private var pVel = 0f

    private class Tween(
        val from: Float,
        val to: Float,
        val seconds: Float,
        val v: Float,
        val herm: Boolean,
        val then: () -> Unit,
    ) {
        var t = 0f
    }

    private var tween: Tween? = null

    // Grown from the chat with no turn on the way, so its arrival is announced.
    private var fresh = false

    private class Press(
        val x: Float,
        val y: Float,
        val t0: Float,
        val prevSel: Int,
        val transit: Boolean,
        val onLabel: Boolean,
    ) {
        var moved = false
    }

    private var press: Press? = null
    private var pinching = false
    private var backing = false
    private var velT = 0f
    private var velP = 0f
    private var vel = 0f

    private var glowMonth = -1
    private var glowAt = 0f

    val open: Boolean
        get() = phase != TreeRingPhase.Chat

    val settled: Boolean
        get() =
            tween == null &&
                !pinching &&
                !backing &&
                !springing() &&
                !sheenMoving() &&
                (glowMonth < 0 || now - glowAt > GlowHold + GlowOut)

    fun layout(w: Float, h: Float, chatTop: Float, chatH: Float) {
        if (w <= 0f || h <= 0f || chatH <= 0f) return
        val colW = chatColumnWidth(w, h)
        val r: Float
        val cx: Float
        val cy: Float
        if (colW < w) {
            val area = w - colW
            r = min(area, h) * .42f
            cx = colW + area / 2
            cy = h / 2
        } else {
            val fit = floor(min(min((w - 52) / 2, (chatH - 216) / 2), 176f))
            r = min(max(fit, MinRadius), chatH / 2)
            cx = w / 2
            cy = min(chatTop + 58 + r, chatTop + chatH - r)
        }
        val old = slice
        if (
            old != null &&
                old.r == r &&
                old.cx == cx &&
                old.cy == cy &&
                height == h &&
                this.chatTop == chatTop &&
                this.chatH == chatH &&
                this.chatW == colW
        )
            return
        val reshaped = old != null && (colW < w) != wide
        width = w
        height = h
        this.chatTop = chatTop
        this.chatH = chatH
        chatW = colW
        wide = colW < w
        slice = SliceGeometry.of(cx, cy, r, IntArray(count) { months[it].count })
        if (old == null || touch == null) {
            sheenX = cx - r * .38f
            sheenY = cy - r * .45f
        }
        if (sel >= 0) snapLabel()
        if (reshaped && open) ungrowForNewShape()
        frame++
    }

    private fun ungrowForNewShape() {
        press = null
        touch = null
        when {
            pinching || backing -> {
                pinching = false
                backing = false
                tweenTo(0f, UngrowPerUnit) { landed() }
            }
            phase == TreeRingPhase.Slice -> exitTo(entry)
            phase == TreeRingPhase.Growing -> turnAround()
            else -> Unit
        }
    }

    fun recapture() {
        if (!grows || !open) return
        flock = capture(if (gliding) landing(dest) else bubbles())
    }

    fun scrolled(req: ScrollRequest) {
        if (req !== scroll) return
        gliding = false
        hidden = emptySet()
        recapture()
    }

    fun inChat(id: Int): Boolean = id !in hidden && flock.none { it.id == id }

    private fun capture(boxes: List<BubbleBox> = bubbles()): List<Flyer> {
        val s = slice ?: return emptyList()
        return boxes
            .filter { it.y + it.h >= chatTop + 2 && it.y <= chatTop + chatH - 2 }
            .map { Flyer(it.id, curlPath(it.x, it.y, it.w, it.h, it.month, s, chatTop, chatH)) }
    }

    fun growth(): Float = if (grows) ease(smooth(.05f, .82f, p)) else 1f

    fun sliceAlpha(): Float = if (grows) smooth(0f, .04f, growth()) else smooth(.1f, .55f, p)

    fun sliceScale(): Float = if (grows) 1f else lerp(.94f, 1f, smooth(.1f, .6f, p))

    fun chatAlpha(): Float = if (wide) 1f else 1 - smooth(0f, .2f, p)

    fun uiAlpha(): Float = smooth(.82f, 1f, p)

    fun barDim(): Float = if (wide) growth() * sliceAlpha() else 0f

    fun hintStrip(): Strip? = slice?.takeIf { wide }?.let { Strip(chatW, it.cx - it.r) }

    fun previewStrip(): Strip? = slice?.takeIf { wide }?.let { Strip(it.cx + it.r, width) }

    fun besideTop(contentH: Float): Float {
        val s = slice ?: return 0f
        return (s.cy - contentH / 2).coerceIn(0f, max(0f, height - contentH))
    }

    fun labelAlpha(): Float = if (sel >= 0 && p > .8f && open) smooth(.85f, 1f, p) else 0f

    fun bubbleProgress(f: Flyer): Float = smooth(.04f + f.path.d, .7f + f.path.d, p)

    fun glow(m: Int): Float {
        if (m != glowMonth) return 0f
        val t = now - glowAt
        if (reducedMotion) return if (t < GlowHoldReduced) 1f else 0f
        return when {
            t < GlowIn -> smooth(0f, GlowIn, t)
            t < GlowHold -> 1f
            else -> 1 - smooth(GlowHold, GlowHold + GlowOut, t)
        }
    }

    fun labelPoint(): Offset? {
        val s = slice ?: return null
        if (sel < 0) return null
        val r = labelR * warp(labelTh)
        return Offset(s.cx + cos(labelTh) * r, s.cy + sin(labelTh) * r)
    }

    fun labelTopLeft(): Offset? {
        val at = labelPoint() ?: return null
        val x = (at.x - labelW / 2).coerceIn(8f, max(8f, width - 8 - labelW))
        val y = max((if (wide) 0f else chatTop) + 4, at.y - labelLift - labelH)
        return Offset(x, y)
    }

    fun calendar() {
        when (phase) {
            TreeRingPhase.Chat -> openSlice()
            TreeRingPhase.Slice -> exitTo(entry)
            else -> turnAround()
        }
    }

    fun backButton() {
        when (phase) {
            TreeRingPhase.Slice -> exitTo(entry)
            TreeRingPhase.Growing -> turnAround()
            else -> Unit
        }
    }

    fun escape() = backButton()

    fun jumpTo(m: Int) {
        if (phase == TreeRingPhase.Slice && m in 0 until count) exitTo(m)
    }

    fun key(d: Int) {
        if (phase != TreeRingPhase.Slice) return
        val m = ((if (sel < 0) entry else sel) + d).coerceIn(0, count - 1)
        if (m != sel) pick(m)
    }

    fun enterKey() {
        if (phase == TreeRingPhase.Slice && sel >= 0) exitTo(sel)
    }

    private fun openSlice() {
        entry = topMonth().coerceIn(0, count - 1)
        sel = entry
        dest = entry
        touch = null
        labelAim = -PI.toFloat() / 2
        labelOn = false
        snapLabel()
        grows = !reducedMotion
        fresh = true
        phase = TreeRingPhase.Growing
        gliding = false
        flock = if (grows) capture() else emptyList()
        tweenTo(1f, GrowPerUnit) { arrived() }
    }

    private fun exitTo(m: Int) {
        if (phase != TreeRingPhase.Slice) return
        press = null
        touch = null
        prepareExit(m)
        tweenTo(0f, UngrowPerUnit) { landed() }
    }

    private fun prepareExit(m: Int) {
        dest = m
        grows = !reducedMotion
        phase = TreeRingPhase.Ungrowing
        // Beside the slice the chat stays in view, so it glides to the month instead of jumping,
        // and the bubbles curl straight to where it will land.
        gliding = wide && grows
        if (gliding) {
            hidden = hidden + flock.map { it.id }
            flock = capture(landing(m))
        } else {
            hidden = emptySet()
            flock = emptyList()
        }
        scroll = ScrollRequest(m, gliding)
    }

    private fun turnAround() {
        if (pinching || backing) return
        fresh = false
        when (phase) {
            TreeRingPhase.Growing -> {
                phase = TreeRingPhase.Ungrowing
                tweenTo(0f, UngrowPerUnit, pVel) { landed() }
            }
            TreeRingPhase.Ungrowing -> {
                phase = TreeRingPhase.Growing
                tweenTo(1f, GrowPerUnit, pVel) { arrived() }
            }
            else -> Unit
        }
    }

    private fun arrived() {
        phase = TreeRingPhase.Slice
        // Beside the chat, the bubbles that curled stay out of it while the slice is open.
        if (!wide) flock = emptyList()
        if (fresh) onEvent?.invoke(TreeRingEvent.Opened(sel))
        fresh = false
    }

    private fun landed() {
        phase = TreeRingPhase.Chat
        flock = emptyList()
        touch = null
        if (dest >= 0) {
            glowMonth = dest
            glowAt = now
            onEvent?.invoke(TreeRingEvent.Jumped(dest))
        }
    }

    private fun tweenTo(to: Float, perUnit: Float, v0: Float? = null, then: () -> Unit) {
        val seconds = if (reducedMotion) MinSeconds else max(MinSeconds, abs(to - p) * perUnit)
        val herm = v0 != null && !reducedMotion
        val v = if (herm) settleVelocity(p, to, v0, seconds) else 0f
        tween = Tween(p, to, seconds, v, herm, then)
        frame++
    }

    fun pointerDown(x: Float, y: Float) {
        when (phase) {
            TreeRingPhase.Slice -> {
                if (pinching || backing) return
                val onLabel = onLabel(x, y)
                press = Press(x, y, now, sel, transit = false, onLabel = onLabel)
                if (!onLabel) scrubTo(x, y)
            }
            TreeRingPhase.Growing,
            TreeRingPhase.Ungrowing ->
                if (!pinching && !backing) press = Press(x, y, now, sel, true, false)
            TreeRingPhase.Chat -> Unit
        }
    }

    fun pointerMove(x: Float, y: Float) {
        val pr = press ?: return
        if (hypot(x - pr.x, y - pr.y) > 9f) pr.moved = true
        if (!pr.transit && !pr.onLabel) scrubTo(x, y)
    }

    fun pointerUp(x: Float, y: Float, cancel: Boolean = false) {
        val pr = press ?: return
        press = null
        touch = null
        frame++
        if (cancel || pr.moved || now - pr.t0 >= TapSeconds) return
        when {
            pr.transit -> turnAround()
            pr.onLabel -> exitTo(sel)
            else -> {
                val m = slice?.hitMonth(x, y) ?: -1
                exitTo(if (m >= 0) m else entry)
            }
        }
    }

    private fun onLabel(x: Float, y: Float): Boolean {
        if (labelAlpha() < .5f || labelW <= 0f) return false
        val at = labelTopLeft() ?: return false
        return x >= at.x && x <= at.x + labelW && y >= at.y && y <= at.y + labelH
    }

    private fun scrubTo(x: Float, y: Float) {
        val m = slice?.hitMonth(x, y) ?: -1
        touch = Offset(x, y)
        slice?.let { labelAim = atan2(y - it.cy, x - it.cx) }
        if (m >= 0 && m != sel) pick(m)
        frame++
    }

    private fun pick(m: Int) {
        val tick = slice?.let { it.ringThick(m) / 8 } ?: 1f
        val first = sel < 0
        sel = m
        if (!labelOn) snapLabel()
        onEvent?.invoke(TreeRingEvent.Picked(m, if (first) 0f else tick))
        frame++
    }

    fun pinchStart() {
        if (phase != TreeRingPhase.Slice || backing) return
        press?.let {
            sel = it.prevSel
            press = null
        }
        touch = null
        prepareExit(if (sel >= 0) sel else entry)
        pinching = true
        startVelocity()
    }

    fun pinch(ratio: Float) {
        if (!pinching) return
        moveTo(1 - clamp01((ratio - 1) / .8f))
        trackVelocity()
    }

    fun pinchEnd() {
        if (!pinching) return
        pinching = false
        val v = releaseVelocity()
        if (p + v * .18f < .65f) tweenTo(0f, PinchClosePerUnit, v) { landed() }
        else {
            phase = TreeRingPhase.Growing
            tweenTo(1f, PinchOpenPerUnit, v) { arrived() }
        }
    }

    fun backProgress(f: Float) {
        if (pinching) return
        if (!backing) {
            if (phase != TreeRingPhase.Slice) return
            press = null
            touch = null
            prepareExit(entry)
            backing = true
            startVelocity()
        }
        moveTo(1 - clamp01(f))
        trackVelocity()
    }

    fun backCompleted() {
        if (backing) {
            backing = false
            tweenTo(0f, PinchClosePerUnit, releaseVelocity()) { landed() }
        } else backButton()
    }

    fun backCancelled() {
        if (!backing) return
        backing = false
        phase = TreeRingPhase.Growing
        tweenTo(1f, PinchOpenPerUnit, releaseVelocity()) { arrived() }
    }

    private fun moveTo(v: Float) {
        p = clamp01(v)
    }

    private fun startVelocity() {
        vel = 0f
        velT = now
        velP = p
    }

    private fun trackVelocity() {
        val dt = now - velT
        if (dt > .0005f) {
            vel = lerp(vel, (p - velP) / max(dt, .008f), .6f)
            velT = now
            velP = p
        }
    }

    private fun releaseVelocity() = if (now - velT > .12f) 0f else vel

    fun step(dt: Float) {
        var left = dt
        while (left > 1e-6f) {
            val h = min(left, 1f / 120)
            stepOnce(h)
            left -= h
        }
    }

    private fun stepOnce(h: Float) {
        now += h
        val before = p
        tween?.let { tw ->
            tw.t += h
            val k = clamp01(tw.t / tw.seconds)
            moveTo(
                if (tw.herm) hermite(tw.from, tw.to, tw.v, tw.seconds, k)
                else lerp(tw.from, tw.to, k),
            )
            if (k >= 1f) {
                tween = null
                tw.then()
            }
        }
        if (!pinching && !backing) pVel = (p - before) / h
        var moved = false
        if (sel >= 0) {
            if (!labelOn || p < .8f) snapLabel()
            labelOn = p >= .8f
            if (labelOn && springing()) {
                springStep(h)
                moved = true
            }
        }
        val s = slice
        if (s != null) {
            val t = touch
            val tx = t?.x ?: (s.cx - s.r * .38f)
            val ty = t?.y ?: (s.cy - s.r * .45f)
            if (abs(sheenX - tx) + abs(sheenY - ty) > .3f) {
                val k = 1 - exp(-h * SheenRate)
                sheenX = lerp(sheenX, tx, k)
                sheenY = lerp(sheenY, ty, k)
                if (p > 0f) moved = true
            }
        }
        if (glowMonth >= 0 && now - glowAt <= GlowHold + GlowOut + h) moved = true
        if (moved) frame++
    }

    private fun labelTargets(): FloatArray {
        val s = slice ?: return floatArrayOf(0f, 0f, 0f)
        return floatArrayOf(s.ringMid(sel), s.ringThick(sel), if (touch != null) 58f else 16f)
    }

    private fun snapLabel() {
        if (sel < 0) return
        val (r, t, lift) = labelTargets()
        labelTh = labelAim
        labelR = r
        labelT = t
        labelLift = lift
        vTh = 0f
        vR = 0f
        vT = 0f
        vLift = 0f
    }

    private fun springing(): Boolean {
        if (sel < 0 || !labelOn) return false
        val (r, t, lift) = labelTargets()
        val dth = atan2(sin(labelAim - labelTh), cos(labelAim - labelTh))
        return abs(dth) > 1e-4f ||
            abs(r - labelR) > .02f ||
            abs(t - labelT) > .02f ||
            abs(lift - labelLift) > .05f ||
            abs(vTh) + abs(vR) + abs(vT) + abs(vLift) > .01f
    }

    private fun springStep(h: Float) {
        val (r, t, lift) = labelTargets()
        val w = SpringRate
        val dth = atan2(sin(labelAim - labelTh), cos(labelAim - labelTh))
        vT += ((t - labelT) * w * w - 2 * w * vT) * h
        labelT += vT * h
        vTh += (dth * w * w - 2 * w * vTh) * h
        labelTh += vTh * h
        vR += ((r - labelR) * w * w - 2 * w * vR) * h
        labelR += vR * h
        vLift += ((lift - labelLift) * w * w - 2 * w * vLift) * h
        labelLift += vLift * h
    }

    private fun sheenMoving(): Boolean {
        val s = slice ?: return false
        val t = touch
        val tx = t?.x ?: (s.cx - s.r * .38f)
        val ty = t?.y ?: (s.cy - s.r * .45f)
        return abs(sheenX - tx) + abs(sheenY - ty) > .3f
    }

    fun reset() {
        tween = null
        press = null
        pinching = false
        backing = false
        flock = emptyList()
        phase = TreeRingPhase.Chat
        p = 0f
        sel = -1
        entry = count - 1
        dest = -1
        touch = null
        glowMonth = -1
        labelAim = -PI.toFloat() / 2
        labelOn = false
        grows = true
        gliding = false
        hidden = emptySet()
        scroll = ScrollRequest(-1)
        slice?.let {
            sheenX = it.cx - it.r * .38f
            sheenY = it.cy - it.r * .45f
        }
        frame++
    }

    internal companion object {
        // The prototype's times, 1.3 times slower: the calendar's growth takes 1.9 s for the whole
        // way there, the un-grow 1.6 s; after a pinch or a back swipe, 1.3 s to close and 0.7 s to
        // spring back; 220 ms for any of them with reduced motion.
        const val GrowPerUnit = 1.9f * 1.3f
        const val UngrowPerUnit = 1.6f * 1.3f
        const val PinchClosePerUnit = 1.3f * 1.3f
        const val PinchOpenPerUnit = .7f * 1.3f
        const val MinSeconds = .22f * 1.3f
        const val SpringRate = 20f / 1.3f
        const val SheenRate = 6f / 1.3f
        const val GlowIn = .5f * 1.3f
        const val GlowHold = 1.3f * 1.3f
        const val GlowOut = 1.8f * 1.3f
        const val GlowHoldReduced = .9f * 1.3f
        const val TapSeconds = .6f
        const val MinRadius = 64f
        const val WideColumn = 420f

        // The chat's glide to the exit month ends as the first bubble peels off the rings.
        const val GlideSeconds = (1 - .7f) * UngrowPerUnit
    }
}
