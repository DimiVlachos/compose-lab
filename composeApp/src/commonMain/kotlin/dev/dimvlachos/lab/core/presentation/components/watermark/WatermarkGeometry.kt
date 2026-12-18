package dev.dimvlachos.lab.core.presentation.components.watermark

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class SheetPose {
    var k = 1f
    var cx = 0f
    var cy = 0f
    var hv = 0f
    var rot = 0f
    var paper = 0f
    var light = 0f
    var dim = 0f
    var win = 0f
    var shadow = 0f
}

internal class WatermarkGeometry {
    var width = 0f
        private set

    var height = 0f
        private set

    var bubbleW = 0f
        private set

    var bubbleH = 0f
        private set

    var sheetH = 0f
        private set

    var lift = 1f
        private set

    var slotX = 0f
        private set

    var slotY = 0f
        private set

    fun layout(w: Float, h: Float, bw: Float, bh: Float, sx: Float, sy: Float) {
        width = w
        height = h
        bubbleW = bw
        bubbleH = bh
        sheetH = bh + (bw * .62f).roundToInt()
        lift = if (bw > 0f && sheetH > 0f) min(min((w - 34) / bw, h * .62f / sheetH), 1.5f) else 1f
        slotX = sx
        slotY = sy
    }

    fun pose(t: Float, rot: Float, bob: Float, out: SheetPose) {
        val m = smooth(0f, .9f, t)
        val grow = smooth(.12f, .7f, t)
        val hv = lerp(bubbleH, sheetH, grow)
        val pick = smooth(0f, .14f, t)
        out.k = lerp(1f, lift, m) * (1 + .035f * pick * (1 - m))
        out.cx = lerp(slotX + bubbleW / 2, width / 2, m)
        val cy0 = slotY + bubbleH / 2 + (hv - bubbleH) / 2 * (1 - m)
        val held = clamp(height * .44f, sheetH * lift / 2 + 70, height - sheetH * lift / 2 - 60)
        out.cy = lerp(cy0, held, m) + bob - 8 * pick * (1 - m)
        out.hv = hv
        out.rot = rot * smooth(0f, .35f, t)
        out.paper = smooth(.17f, .5f, t)
        out.light = smooth(.42f, .95f, t)
        out.dim = smooth(.06f, .8f, t)
        out.win = smooth(.22f, .9f, t)
        out.shadow = smooth(0f, .16f, t) * (1 - smooth(.35f, .8f, t))
    }

    fun corner(i: Int, paper: Float): Float = lerp(BubbleCorners[i], SheetCorner, paper)

    internal companion object {
        val BubbleCorners = floatArrayOf(19f, 19f, 6f, 19f)
        const val SheetCorner = 12f

        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        // The prototype's clamp, which gives the lower bound when the bounds cross.
        fun clamp(v: Float, lo: Float, hi: Float) = max(lo, min(hi, v))

        fun smooth(a: Float, b: Float, x: Float): Float {
            val t = clamp((x - a) / (b - a), 0f, 1f)
            return t * t * (3 - 2 * t)
        }

        fun ease(t: Float): Float =
            if (t < .5f) 4 * t * t * t else 1 - (-2 * t + 2).let { it * it * it } / 2
    }
}
