package dev.dimvlachos.lab.core.presentation.components.knittedwool

private const val Seconds = .15f

// Interfaces, where a function type would box every index, frame after frame.
internal fun interface KnitDelay {
    fun seconds(column: Int, row: Int): Float
}

internal fun interface KnitStart {
    fun at(column: Int, row: Int)
}

internal fun interface KnitVisit {
    fun stitch(index: Int)
}

internal class KnitStitches(val layout: KnitLayout, first: IntArray) {
    val ribbed: BooleanArray = ribbedStitches(layout)
    val target: IntArray = first.copyOf()
    val old: IntArray = first.copyOf()
    val shown: IntArray = first.copyOf()
    val progress = FloatArray(first.size) { 1f }

    private val delay = FloatArray(first.size)
    private val active = IntArray(first.size)
    private val isActive = BooleanArray(first.size)
    private var count = 0

    private val changed = IntArray(first.size)
    private val isChanged = BooleanArray(first.size)
    private var changes = 0

    val moving: Boolean
        get() = count > 0

    fun knit(want: IntArray, delayOf: KnitDelay?, within: KnitBox? = null): Int {
        var differing = 0
        val left = within?.column ?: 0
        val top = within?.row ?: 0
        for (row in top until top + (within?.height ?: layout.rows)) {
            for (column in left until left + (within?.width ?: layout.columns)) {
                val i = row * layout.columns + column
                if (want[i] == target[i]) continue
                target[i] = want[i]
                val wait = if (delayOf == null) 0f else delayOf.seconds(column, row)
                delay[i] = wait.coerceAtLeast(0f)
                if (!isActive[i]) {
                    isActive[i] = true
                    active[count++] = i
                }
                differing++
            }
        }
        return differing
    }

    // A stitch caught half way unravels, or finishes at double speed, and never jumps.
    fun step(h: Float, started: KnitStart) {
        var kept = 0
        val part = h / Seconds
        for (n in 0 until count) {
            val i = active[n]
            if (delay[i] > 0f) {
                delay[i] -= h
                active[kept++] = i
                continue
            }
            mark(i)
            if (shown[i] == target[i]) {
                progress[i] += part
                if (progress[i] >= 1f) {
                    finish(i)
                    continue
                }
            } else if (progress[i] < 1f && old[i] == target[i]) {
                progress[i] -= part
                if (progress[i] <= 0f) {
                    shown[i] = old[i]
                    finish(i)
                    continue
                }
            } else if (progress[i] < 1f) {
                progress[i] = (progress[i] + part * 2).coerceAtMost(1f)
                if (progress[i] >= 1f) old[i] = shown[i]
            } else {
                old[i] = shown[i]
                shown[i] = target[i]
                progress[i] = 0f
                started.at(i % layout.columns, i / layout.columns)
            }
            active[kept++] = i
        }
        count = kept
    }

    fun takeChanged(visit: KnitVisit) {
        for (n in 0 until changes) {
            val i = changed[n]
            isChanged[i] = false
            visit.stitch(i)
        }
        changes = 0
    }

    private fun finish(i: Int) {
        progress[i] = 1f
        old[i] = shown[i]
        isActive[i] = false
    }

    private fun mark(i: Int) {
        if (isChanged[i]) return
        isChanged[i] = true
        changed[changes++] = i
    }
}
