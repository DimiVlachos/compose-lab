package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

internal sealed interface ColdBreathSound {
    class Murmur(val syllable: Syllable) : ColdBreathSound

    class Breath(val volume: Float) : ColdBreathSound

    data object Cooling : ColdBreathSound

    data object Warming : ColdBreathSound
}

// In dp of the finger's way.
private const val Slop = 7f
private const val SlopTaken = 5f
private const val TapAside = 12f

private const val StepsPerSecond = 120f
private const val PlayRampSeconds = .28f
private const val FlickPerSecond = 1.6f
private const val FlickMillis = 90L
private const val SeekClears = .4f

private class Pull(
    val id: Long,
    val x: Float,
    var y: Float,
    var lastY: Float,
    var lastMillis: Long,
    val fullPull: Float,
    val mute: Boolean,
) {
    var moved = false
    var from = 0f
    var target = 0f
    var speed = 0f
}

internal class ColdBreathState(position: Float = StartPosition, captions: Boolean = false) {
    var cold by mutableFloatStateOf(if (captions) 1f else 0f)
        private set

    var position by mutableFloatStateOf(position)
        private set

    // 0 paused, 1 playing, between the two while it speeds up or slows down.
    var playAmount by mutableFloatStateOf(0f)
        private set

    var playing by mutableStateOf(false)
        private set

    var captionsOn by mutableStateOf(captions)
        private set

    // What captions were last turned to, for saying it. Null until they have been.
    var turned by mutableStateOf<Boolean?>(null)
        private set

    var frame by mutableIntStateOf(0)
        private set

    val settled: Boolean
        get() = !playing && playAmount == 0f && direction == 0 && pull?.moved != true && !scrubbing

    var reducedMotion = false
        set(value) {
            if (value == field) return
            field = value
            nodHeads()
            frame++
        }

    val figures = ColdBreathFigures()
    var onSound: (ColdBreathSound) -> Unit = {}
    var onPuff: (speaker: Speaker, strength: Float, idle: Boolean) -> Unit = { _, _, _ -> }
    var onSeek: () -> Unit = {}

    private var pull: Pull? = null
    private var direction = 0
    private var velocity = 0f
    private var lastTurn = captions
    private var scrubbing = false
    private var clearedAt = Float.NaN
    private val nodding = FloatArray(2)
    private val blink = floatArrayOf(2f, 3.3f)

    init {
        nodHeads()
    }

    // Moves everything on by [dt] seconds, and says how many seconds of film that was.
    fun step(dt: Float): Float {
        if (settled || dt <= 0f) return 0f
        val toward = if (playing) 1f else 0f
        playAmount =
            (playAmount + sign(toward - playAmount) * dt / PlayRampSeconds).let {
                if (playing) min(1f, it) else max(0f, it)
            }
        val film = if (scrubbing) 0f else dt * smooth(0f, 1f, playAmount)
        if (film > 0f) {
            play(film)
        } else if (scrubbing) {
            move(dt, position)
            nodHeads()
        }
        temperature(dt)
        frame++
        return film
    }

    private fun play(dt: Float) {
        val from = position
        var to = from + dt
        val wrapped = to >= ColdBreathScript.duration
        if (wrapped) to -= ColdBreathScript.duration
        position = to
        figures.time += dt
        move(dt, to)
        for (i in 0 until 2) {
            blink[i] -= dt
            if (blink[i] < 0f) blink[i] = 2.6f + (figures.time * 7.3f + i * 3) % 3f
            figures.shut[i] = max(0f, sin(PI.toFloat() * (blink[i] / .2f).coerceIn(0f, 1f)))
        }
        nodHeads()
        for (syllable in ColdBreathScript.syllables) {
            val after = syllable.start > from
            val before = syllable.start <= to
            val crossed = if (wrapped) after || before else after && before
            if (!crossed) continue
            if (!reducedMotion) {
                onPuff(syllable.speaker, if (syllable.index > 0) .55f else 1f, false)
            }
            if (playing) {
                onSound(ColdBreathSound.Murmur(syllable))
                if (cold > .5f && syllable.index == 0) onSound(ColdBreathSound.Breath(cold))
            }
        }
        if (!reducedMotion) breatheIdly(from, to, dt)
    }

    // A soft breath now and then from whoever is not talking.
    private fun breatheIdly(from: Float, to: Float, dt: Float) {
        for (speaker in Speaker.entries) {
            val at = (from + speaker.ordinal * 1.9f) % 3.6f
            if (at >= 1.2f || at + dt < 1.2f) continue
            val talking =
                ColdBreathScript.lines.any {
                    it.speaker == speaker && to > it.start - .5f && to < it.end + .3f
                }
            if (!talking) onPuff(speaker, .4f, true)
        }
    }

    // The mouths, and the nod each gives as the other ends a line.
    private fun move(dt: Float, at: Float) {
        for (speaker in Speaker.entries) {
            val i = speaker.ordinal
            val open = ColdBreathScript.mouthOpen(speaker, at)
            figures.open[i] += (open - figures.open[i]) * (1f - exp(-dt * 26f))
            var nod = 0f
            for (line in ColdBreathScript.lines) {
                if (line.speaker == speaker) continue
                val through = (at - line.end + .15f) / .75f
                if (through > 0f && through < 1f) {
                    val wave = sin(PI.toFloat() * through)
                    nod = wave * wave
                }
            }
            nodding[i] += (nod - nodding[i]) * (1f - exp(-dt * 12f))
        }
    }

    private fun nodHeads() {
        val t = figures.time
        for (i in 0 until 2) {
            figures.nod[i] =
                if (reducedMotion) {
                    0f
                } else {
                    .018f * sin(t * .7f + i * 2) + .012f * sin(t * 1.63f + i) -
                        .03f * figures.open[i] * (.6f + .4f * sin(t * 2.1f + i)) +
                        .055f * nodding[i]
                }
        }
    }

    private fun temperature(dt: Float) {
        val steps = ceil(dt * StepsPerSecond).toInt()
        val h = dt / steps
        repeat(steps) {
            val pull = pull
            if (pull != null && pull.moved) {
                val from = cold
                cold = (from + (pull.target - from) * (1f - exp(-h * 20f))).coerceIn(0f, 1f)
                velocity = lerp(velocity, (cold - from) / h, .2f)
            } else if (direction != 0) {
                val left = if (direction > 0) 1f - cold else cold
                val wanted = direction * min(.95f, .06f + left * 2.4f)
                velocity += (wanted - velocity) * (1f - exp(-h * 6f))
                val next = cold + velocity * h
                if ((direction > 0 && next >= 1f) || (direction < 0 && next <= 0f)) {
                    cold = if (direction > 0) 1f else 0f
                    velocity = 0f
                    direction = 0
                } else {
                    cold = next.coerceIn(0f, 1f)
                }
            }
        }
    }

    fun pointerDown(
        x: Float,
        y: Float,
        id: Long,
        millis: Long,
        fullPull: Float,
        mute: Boolean = false,
    ) {
        if (pull != null) return
        pull = Pull(id, x, y, y, millis, fullPull, mute)
    }

    fun pointerMove(y: Float, id: Long, millis: Long) {
        val pull = pull?.takeIf { it.id == id } ?: return
        if (!pull.moved) {
            if (abs(y - pull.y) < Slop) return
            pull.moved = true
            pull.from = cold
            pull.y += sign(y - pull.y) * SlopTaken
            direction = 0
        }
        val seconds = max(8L, millis - pull.lastMillis) / 1000f
        val speed = (y - pull.lastY) / pull.fullPull / seconds
        pull.speed = lerp(pull.speed, speed, min(1f, seconds / .05f))
        pull.lastMillis = millis
        pull.lastY = y
        val raw = pull.from + (y - pull.y) / pull.fullPull
        pull.target = raw.coerceIn(0f, 1f)
        // Turning back at either end answers at once.
        if (raw > 1f) pull.y = y - (1f - pull.from) * pull.fullPull
        if (raw < 0f) pull.y = y + pull.from * pull.fullPull
        captionsOn = pull.target > .5f
        frame++
    }

    fun pointerUp(x: Float, id: Long, millis: Long, cancelled: Boolean = false) {
        val pull = pull?.takeIf { it.id == id } ?: return
        this.pull = null
        if (!pull.moved) {
            if (!cancelled && !pull.mute && abs(x - pull.x) < TapAside) togglePlay()
            return
        }
        val speed = if (millis - pull.lastMillis < FlickMillis && !cancelled) pull.speed else 0f
        val on = if (abs(speed) > FlickPerSecond) speed > 0f else pull.target > .5f
        settle(on, velocity.coerceIn(-2.5f, 2.5f))
    }

    fun toggleCaptions() {
        val pull = pull
        val wanted =
            when {
                pull != null && pull.moved -> pull.target > .5f
                direction != 0 -> direction > 0
                else -> cold > .5f
            }
        this.pull = null
        settle(!wanted, 0f)
    }

    private fun settle(on: Boolean, from: Float, hush: Boolean = true) {
        direction = if (on) 1 else -1
        velocity = from
        captionsOn = on
        turned = on
        if (on != lastTurn) {
            lastTurn = on
            if (hush) onSound(if (on) ColdBreathSound.Cooling else ColdBreathSound.Warming)
        }
        if (reducedMotion) {
            cold = if (on) 1f else 0f
            direction = 0
            velocity = 0f
        }
        frame++
    }

    fun togglePlay() {
        playing = !playing
        if (reducedMotion) playAmount = if (playing) 1f else 0f
        frame++
    }

    fun seek(seconds: Float) {
        position = seconds.coerceIn(0f, ColdBreathScript.duration - .05f)
        if (clearedAt.isNaN() || abs(position - clearedAt) > SeekClears) {
            clearedAt = position
            onSeek()
        }
        if (!scrubbing) clearedAt = Float.NaN
        frame++
    }

    // [part] is how far along the scrubber the finger is, 0 to 1.
    fun scrubStart(part: Float) {
        scrubbing = true
        scrubTo(part)
    }

    fun scrubTo(part: Float) {
        if (scrubbing) seek(part * ColdBreathScript.duration)
    }

    fun scrubEnd() {
        scrubbing = false
        clearedAt = Float.NaN
        frame++
    }

    // For a film that goes out of sight: it pauses, and a finger still on it lets go.
    fun rest() {
        val pull = pull
        this.pull = null
        if (pull != null && pull.moved) settle(pull.target > .5f, 0f, hush = false)
        playing = false
        playAmount = 0f
        scrubbing = false
        clearedAt = Float.NaN
        frame++
    }

    // Back to how a new film opens.
    fun reset() {
        pull = null
        direction = 0
        velocity = 0f
        lastTurn = false
        scrubbing = false
        clearedAt = Float.NaN
        cold = 0f
        captionsOn = false
        turned = null
        playing = false
        playAmount = 0f
        position = StartPosition
        figures.open.fill(0f)
        figures.shut.fill(0f)
        figures.time = 0f
        nodding.fill(0f)
        blink[0] = 2f
        blink[1] = 3.3f
        nodHeads()
        onSeek()
        frame++
    }

    companion object {
        // The end of the first line, so a pull while paused has words to show.
        val StartPosition: Float
            get() = ColdBreathScript.lines[0].end

        val Saver: Saver<ColdBreathState, Any> =
            listSaver(
                save = { listOf<Any>(it.position, it.captionsOn) },
                restore = { ColdBreathState(it[0] as Float, it[1] as Boolean) },
            )
    }
}
