package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.text.TextRange
import kotlin.math.hypot
import kotlin.math.max

internal const val Step = 1f / 120f

private const val LetterWidth = 11f

internal class FakeText(
    override var text: String = "",
    override var selection: TextRange = TextRange(text.length),
    override var scroll: Int = 0,
) : SinkPlugText {
    override fun clear() {
        text = ""
        selection = TextRange.Zero
        scroll = 0
    }

    override fun restore(text: String, selection: TextRange, scroll: Int) {
        this.text = text
        this.selection = selection
        this.scroll = scroll
    }
}

internal class Drawn(val letter: Floating, val x: Float, val y: Float, val alpha: Float)

internal class SinkPlugRig(
    start: String = "sea glass",
    val width: Float = 380f,
    reducedMotion: Boolean = false,
) {
    val field = FakeText(start)
    val sounds = mutableListOf<SinkPlugSound>()
    val state = SinkPlugState(field) { sounds += it }

    val geometry
        get() = state.geometry

    var seconds = 0f
        private set

    init {
        state.reducedMotion = reducedMotion
        state.resize(width)
        lay(quiet = true)
    }

    private fun lay(quiet: Boolean = false) {
        val text = field.text
        state.sync(
            text.indices.map { Piece(text[it].toString(), it, it + 1) },
            FloatArray(text.length) { LetterWidth * it + LetterWidth / 2f },
            quiet,
        )
    }

    fun type(more: String) {
        field.text += more
        lay()
    }

    fun tap() {
        state.toggle()
        lay()
    }

    fun down(x: Float, y: Float) = state.down(x, y, 1)

    fun move(x: Float, y: Float) {
        state.move(x, y, 1)
    }

    fun up(x: Float, y: Float) {
        state.up(x, y, 1)
        lay()
    }

    fun step() {
        state.step(Step)
        seconds += Step
        // The field lays its text out again after anything the plug did to it.
        lay()
    }

    fun run(duration: Float, each: () -> Unit = {}) {
        var left = duration
        while (left > Step / 2f) {
            step()
            each()
            left -= Step
        }
    }

    fun runUntil(limit: Float = 6f, condition: () -> Boolean): Boolean {
        var left = limit
        while (!condition() && left > 0f) {
            step()
            left -= Step
        }
        return condition()
    }

    val drained
        get() = state.level == 1f && state.batches.all { it.returning || it.q == 1f }

    val full
        get() = state.level == 0f && state.batches.isEmpty() && state.place == PlugPlace.Seated

    fun drawn(): List<Drawn> {
        val pose = LetterPose()
        val found = mutableListOf<Drawn>()
        state.forEachLetter { letter ->
            state.pose(letter, pose)
            found += Drawn(letter, pose.x, pose.y, pose.alpha)
        }
        return found
    }

    // How far the letter that moved most since [before] has come.
    fun farthestFrom(before: List<Drawn>): Float {
        var most = 0f
        for (now in drawn()) {
            val was = before.firstOrNull { it.letter === now.letter } ?: continue
            most = max(most, hypot(now.x - was.x, now.y - was.y))
        }
        return most
    }
}
