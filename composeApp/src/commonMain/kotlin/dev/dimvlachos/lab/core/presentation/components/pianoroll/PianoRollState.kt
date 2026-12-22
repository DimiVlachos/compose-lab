package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

internal enum class PianoRollMode {
    Article,
    Roll,
}

internal sealed interface PianoRollEvent {
    data class Listening(val sentence: String) : PianoRollEvent

    data object Playing : PianoRollEvent

    data class Paused(val sentence: String) : PianoRollEvent

    data object Rewound : PianoRollEvent

    data object Ended : PianoRollEvent

    // No sentence when the roll had not reached a word.
    data class Closed(val sentence: String?) : PianoRollEvent

    // A word at the bar that the voice does not say, so it wants a note.
    data class Reached(val pitch: Float) : PianoRollEvent
}

internal interface RollVoice {
    // Silent from this frame on.
    fun hush()

    // Whether the voice says this word, asked as it reaches the bar.
    fun speaks(word: Int): Boolean

    object Silent : RollVoice {
        override fun hush() = Unit

        override fun speaks(word: Int) = false
    }
}

@Stable
internal class PianoRollState(val score: RollScore) {
    var layout: RollLayout? by mutableStateOf(null)
        private set

    var mode by mutableStateOf(PianoRollMode.Article)
        private set

    var playing by mutableStateOf(false)
        private set

    var resumed by mutableStateOf(false)
        private set

    var word by mutableIntStateOf(0)
        private set

    var m by mutableFloatStateOf(0f)
        private set

    var pos by mutableFloatStateOf(-RollLead)
        private set

    var scroll by mutableFloatStateOf(0f)
        private set

    var pauseIcon by mutableFloatStateOf(0f)
        private set

    // Bumped by every input, to wake a frame loop that sleeps while the state is settled.
    var frame by mutableIntStateOf(0)
        private set

    // Seconds of roll per second.
    var speed = 0f
        private set

    var reducedMotion = false
    var voice: RollVoice = RollVoice.Silent
    var onEvent: ((PianoRollEvent) -> Unit)? = null

    private class Spring(val to: Float, val rate: Float)

    private class Drag(
        val onPaper: Boolean,
        val y: Float,
        val origin: Float,
        var time: Long,
        val wasGliding: Boolean,
        val wasPlaying: Boolean,
    ) {
        var lastY = y
        var velocity = 0f
        var moved = 0f
    }

    private var spring: Spring? = null
    private var drag: Drag? = null
    private var backing = false
    private var morphSpeed = 0f
    private var scrollSpeed = 0f
    private var reached = -1

    val held: Boolean
        get() = backing || drag?.onPaper == true

    val settled: Boolean
        get() =
            drag == null &&
                !backing &&
                spring == null &&
                !playing &&
                speed == 0f &&
                scrollSpeed == 0f &&
                morphSpeed == 0f &&
                m == (if (mode == PianoRollMode.Roll) 1f else 0f) &&
                pauseIcon == 0f &&
                pos >= -RollLead &&
                pos <= score.total

    fun layout(next: RollLayout) {
        if (next === layout) return
        layout = next
        drag = null
        scroll = scroll.coerceIn(0f, next.articleHeight)
        frame++
    }

    fun listen() {
        val layout = layout ?: return
        if (mode == PianoRollMode.Roll) return
        if (m <= 0f) {
            if (pos >= score.total - .7f) {
                pos = -RollLead
            } else if (placeOutOfView(layout)) {
                layout.firstSentenceBelow(scroll)?.let { pos = score.words[it.first].start - .5f }
            }
            speed = 0f
        }
        mode = PianoRollMode.Roll
        playing = true
        drag = null
        scrollSpeed = 0f
        if (reducedMotion) m = 1f
        word = score.wordAt(pos)
        frame++
        emit(PianoRollEvent.Listening(score.sentenceText(word)))
    }

    private fun placeOutOfView(layout: RollLayout): Boolean {
        val stage = layout.stage
        val y = layout.places[score.wordAt(pos)].articleY
        return if (pos > 0f) {
            y - scroll < stage.top || y - scroll > stage.height - stage.insetBottom - 90
        } else {
            scroll > y - stage.top
        }
    }

    fun done() {
        val layout = layout ?: return
        if (mode != PianoRollMode.Roll) return
        voice.hush()
        playing = false
        spring = null
        drag = null
        mode = PianoRollMode.Article
        resumed = pos > 0f
        val at = score.wordAt(pos)
        if (m >= 1f) scroll = layout.scrollFor(at)
        if (reducedMotion) m = 0f
        frame++
        emit(PianoRollEvent.Closed(if (resumed) score.sentenceText(at) else null))
    }

    fun toggle(on: Boolean = !playing) {
        if (mode != PianoRollMode.Roll) return
        if (on && pos >= score.total - .05f) seek(-.6f, RewindAllRate)
        playing = on
        if (!on) voice.hush()
        frame++
        emit(
            if (on) PianoRollEvent.Playing
            else PianoRollEvent.Paused(score.sentenceText(score.wordAt(pos))),
        )
    }

    fun rewind() {
        if (mode != PianoRollMode.Roll) return
        seek((spring?.to ?: pos) - RewindSeconds, SeekRate)
        emit(PianoRollEvent.Rewound)
    }

    fun stepWord(by: Int) {
        if (mode != PianoRollMode.Roll) return
        val next = (score.wordAt(spring?.to ?: pos) + by).coerceIn(0, score.words.lastIndex)
        if (playing) toggle(false)
        seek(score.words[next].start + .04f, KeyRate)
    }

    private fun seek(to: Float, rate: Float) {
        voice.hush()
        spring = Spring(to.coerceIn(-RollLead, score.total), rate)
        frame++
    }

    fun pointerDown(x: Float, y: Float, time: Long) {
        val stage = layout?.stage ?: return
        if (drag != null) return
        if (mode == PianoRollMode.Article) {
            if (y <= stage.top || y >= stage.height - stage.insetBottom) return
            scrollSpeed = 0f
            drag = Drag(onPaper = false, y, scroll, time, wasGliding = false)
        } else {
            if (y <= stage.paperTop - 20 || y >= stage.paperBottom + 20) return
            if (stage.wide && x >= stage.cardLeft) return
            voice.hush()
            spring = null
            drag = Drag(onPaper = true, y, pos, time, wasGliding = abs(speed) > FastRoll)
            speed = 0f
        }
        frame++
    }

    fun pointerMove(y: Float, time: Long) {
        val drag = drag ?: return
        val layout = layout ?: return
        val millis = max(4L, time - drag.time).toFloat()
        drag.moved = max(drag.moved, abs(y - drag.y))
        drag.velocity =
            lerp(drag.velocity, (drag.lastY - y) / millis * 1000, (millis / 40).coerceIn(.25f, 1f))
        drag.time = time
        drag.lastY = y
        if (drag.onPaper) {
            var to = drag.origin + (drag.y - y) / RollPace
            if (to < -RollLead) to = -RollLead + (to + RollLead) * PastEnd
            if (to > score.total) to = score.total + (to - score.total) * PastEnd
            pos = to
        } else {
            scroll = (drag.origin + drag.y - y).coerceIn(0f, layout.articleHeight)
        }
    }

    fun pointerUp(time: Long, cancelled: Boolean = false) {
        val drag = drag ?: return
        this.drag = null
        val velocity = if (time - drag.time < 90) drag.velocity else 0f
        when {
            !drag.onPaper -> if (drag.moved > 6) scrollSpeed = velocity.coerceIn(-2600f, 2600f)
            // A roll put to rest under the finger, as when headphones are unplugged, stays at rest.
            drag.moved < 7 ->
                if (!cancelled && !drag.wasGliding && playing == drag.wasPlaying) toggle()
            else -> {
                speed = (velocity / RollPace).coerceIn(-26f, 26f)
                pos = pos.coerceIn(-RollLead - .4f, score.total + .4f)
            }
        }
        frame++
    }

    fun backProgress(progress: Float) {
        val layout = layout ?: return
        if (mode != PianoRollMode.Roll) return
        if (!backing) {
            backing = true
            drag = null
            voice.hush()
            // While the roll still covers the article, so the scroll does not show.
            if (m >= 1f) scroll = layout.scrollFor(score.wordAt(pos))
        }
        if (!reducedMotion) {
            m = 1 - clamp01(progress)
            morphSpeed = 0f
        }
        frame++
    }

    fun backCompleted() {
        backing = false
        done()
    }

    fun backCancelled() {
        if (!backing) return
        backing = false
        frame++
    }

    fun reset() {
        voice.hush()
        spring = null
        drag = null
        backing = false
        mode = PianoRollMode.Article
        playing = false
        resumed = false
        word = 0
        m = 0f
        morphSpeed = 0f
        pos = -RollLead
        speed = 0f
        scroll = 0f
        scrollSpeed = 0f
        pauseIcon = 0f
        reached = -1
        frame++
    }

    fun step(dt: Float) {
        var left = dt
        while (left > 1e-6f) {
            val h = min(left, SubStep)
            stepMorph(h)
            stepIcon(h)
            stepRoll(h)
            stepPage(h)
            reach()
            left -= h
        }
    }

    private fun stepMorph(h: Float) {
        if (backing) return
        val open = mode == PianoRollMode.Roll
        // Its speed eases, so it can turn round anywhere.
        morphSpeed += ((if (open) OpenSpeed else CloseSpeed) - morphSpeed) * (1 - exp(-h * 10))
        m = clamp01(m + morphSpeed * h)
        if (m == if (open) 1f else 0f) morphSpeed = 0f
    }

    private fun stepIcon(h: Float) {
        val to = if (playing) 1f else 0f
        pauseIcon += (to - pauseIcon) * (1 - exp(-h * 13))
        if (abs(to - pauseIcon) < .002f) pauseIcon = to
    }

    private fun stepRoll(h: Float) {
        if (drag?.onPaper == true) return
        val spring = spring
        if (spring != null) {
            speed += (spring.rate * spring.rate * (spring.to - pos) - 2 * spring.rate * speed) * h
            pos += speed * h
            if (abs(spring.to - pos) < .06f && abs(speed) < 1) this.spring = null
            return
        }
        val target = if (playing && mode == PianoRollMode.Roll) smooth(.9f, 1f, m) else 0f
        speed += (target - speed) * (1 - exp(-h * if (abs(speed) > FastRoll) 2.6f else 6f))
        if (!playing && abs(speed) < .004f) speed = 0f
        pos += speed * h
        if (pos < -RollLead) springBack(-RollLead, h)
        if (pos >= score.total && speed >= 0 && playing) {
            playing = false
            emit(PianoRollEvent.Ended)
        }
        if (pos > score.total) springBack(score.total, h)
    }

    private fun springBack(end: Float, h: Float) {
        speed += ((end - pos) * 90 - speed * 16) * h
        if (abs(end - pos) < .001f && abs(speed) < .01f) pos = end
    }

    private fun stepPage(h: Float) {
        val layout = layout ?: return
        if (scrollSpeed == 0f || drag != null) return
        val to = scroll + scrollSpeed * h
        scroll = to.coerceIn(0f, layout.articleHeight)
        scrollSpeed *= exp(-h * 3.2f)
        if (abs(scrollSpeed) < 4 || scroll != to) scrollSpeed = 0f
    }

    private fun reach() {
        word = score.wordAt(pos)
        val at = if (mode == PianoRollMode.Roll) score.spokenAt(pos) else -1
        if (at == reached) return
        reached = at
        if (at >= 0 && !voice.speaks(at)) emit(PianoRollEvent.Reached(score.words[at].pitch))
    }

    private fun emit(event: PianoRollEvent) {
        onEvent?.invoke(event)
    }

    private companion object {
        const val SubStep = 1f / 120
        const val OpenSpeed = .78f
        const val CloseSpeed = -.86f
        const val SeekRate = 4.2f
        const val RewindAllRate = 1.9f
        const val KeyRate = 9f
        const val RewindSeconds = 10f
        const val PastEnd = .3f
        const val FastRoll = 1.6f
    }
}
