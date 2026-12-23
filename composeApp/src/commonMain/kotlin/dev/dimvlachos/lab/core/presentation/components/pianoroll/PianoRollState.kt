package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.speech.SpeechRenderer
import dev.dimvlachos.lab.core.platform.speech.SpokenSentence
import dev.dimvlachos.lab.core.platform.speech.VoiceFocus
import dev.dimvlachos.lab.core.platform.speech.VoicePcm
import dev.dimvlachos.lab.core.platform.speech.VoicePlayer
import dev.dimvlachos.lab.core.platform.speech.sentenceStarts
import dev.dimvlachos.lab.core.platform.speech.stitch
import dev.dimvlachos.lab.core.platform.speech.words
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    data class Reached(val pitch: Float) : PianoRollEvent
}

internal interface RollVoice {
    fun hush()

    fun rest() = hush()

    fun speaks(word: Int): Boolean

    val score: RollScore?
        get() = null

    val preparing: Boolean
        get() = false

    val pace: Float?
        get() = null

    fun opened() = Unit

    fun missed() = Unit

    fun frame(dt: Float) = Unit

    object Silent : RollVoice {
        override fun hush() = Unit

        override fun speaks(word: Int) = false
    }
}

@Stable
internal class PianoRollState(score: RollScore) {
    // Changes only on the article, so no slot is seen to move. The layout has to follow it.
    var score by mutableStateOf(score)
        private set

    var layout: RollLayout? by mutableStateOf(null)
        private set

    var mode by mutableStateOf(PianoRollMode.Article)
        private set

    var playing by mutableStateOf(false)
        private set

    var resumed by mutableStateOf(false)
        private set

    var warming by mutableStateOf(false)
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

    var speed = 0f
        private set

    var reducedMotion = false
    var voice: RollVoice = RollVoice.Silent
    var onEvent: ((PianoRollEvent) -> Unit)? = null

    private class Spring(val to: Float, val rate: Float, val exact: Boolean)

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
    private var warmed = 0f

    val held: Boolean
        get() = backing || drag?.onPaper == true

    val seeking: Boolean
        get() = spring != null

    val folding: Boolean
        get() = m != if (mode == PianoRollMode.Roll) 1f else 0f

    val atStart: Boolean
        get() =
            mode == PianoRollMode.Article &&
                !warming &&
                !resumed &&
                m == 0f &&
                pos == -RollLead &&
                scroll == 0f

    val settled: Boolean
        get() =
            drag == null &&
                !warming &&
                !backing &&
                spring == null &&
                !playing &&
                speed == 0f &&
                scrollSpeed == 0f &&
                morphSpeed == 0f &&
                !folding &&
                pauseIcon == 0f &&
                pos >= -RollLead &&
                pos <= score.total

    fun layout(next: RollLayout) {
        if (next === layout) return
        // The voice's score brings a new layout too, and must not take the paper from a finger.
        if (next.stage != layout?.stage) drag = null
        layout = next
        scroll = scroll.coerceIn(0f, next.articleHeight)
        frame++
    }

    fun listen() {
        val layout = layout ?: return
        if (mode == PianoRollMode.Roll) return
        if (warming) {
            warming = false
            frame++
            return
        }
        warmed = 0f
        // A page still folding back shows its slots already, so it turns round with them.
        if (m <= 0f && voice.preparing) {
            warming = true
            frame++
        } else {
            open(layout)
        }
    }

    private val atEnd: Boolean
        get() = pos >= score.total - .7f

    val listenLeft: Float
        get() {
            val next = voice.score ?: score
            val from = if (next === score) pos else score.carry(pos, next)
            return next.total - from.coerceAtLeast(0f)
        }

    private fun open(layout: RollLayout) {
        if (m <= 0f) {
            takeVoiceScore()
            if (atEnd) {
                pos = -RollLead
            } else if (placeOutOfView(layout)) {
                layout.firstSentenceBelow(scroll)?.let { pos = score.words[it.first].start - .5f }
            }
            speed = 0f
        } else if (atEnd) {
            seek(-.6f, RewindAllRate)
        }
        mode = PianoRollMode.Roll
        playing = true
        drag = null
        scrollSpeed = 0f
        if (reducedMotion) m = 1f
        word = score.wordAt(pos)
        voice.opened()
        frame++
        emit(PianoRollEvent.Listening(score.sentenceText(word)))
    }

    private fun takeVoiceScore() {
        val next = voice.score ?: return
        if (next === score) return
        pos = score.carry(pos, next)
        score = next
        word = next.wordAt(pos)
    }

    private fun warmUp(dt: Float) {
        if (!warming) return
        val layout = layout ?: return
        warmed += dt
        val late = voice.preparing
        if (late && warmed < WarmUpSeconds) return
        warming = false
        open(layout)
        if (late) voice.missed()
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
        voice.rest()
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
        if (mode != PianoRollMode.Roll) {
            if (!on) warming = false
            return
        }
        if (on && pos >= score.total - .05f) seek(-.6f, RewindAllRate)
        playing = on
        if (!on) voice.rest()
        frame++
        emit(
            if (on) PianoRollEvent.Playing
            else PianoRollEvent.Paused(score.sentenceText(score.wordAt(pos))),
        )
    }

    // The app is no longer in the foreground.
    fun leave() {
        if (playing || warming) toggle(false)
    }

    fun rewind() {
        if (mode != PianoRollMode.Roll) return
        seek((spring?.to ?: pos) - RewindSeconds, SeekRate)
        emit(PianoRollEvent.Rewound)
    }

    fun stepWord(by: Int) {
        val at = spring?.to ?: pos
        val from = if (at < score.words[0].start) -1 else score.wordAt(at)
        seekWord(from + by)
    }

    fun seekWord(word: Int) {
        if (mode != PianoRollMode.Roll) return
        val next = word.coerceIn(0, score.words.lastIndex)
        if (playing) toggle(false)
        val aim = score.words[next]
        seek(aim.start + min(.04f, (aim.end - aim.start) / 2), KeyRate, exact = true)
    }

    // A screen reader scrolls the article without a finger.
    fun scrollPage(by: Float) {
        val layout = layout ?: return
        if (mode != PianoRollMode.Article) return
        scrollSpeed = 0f
        scroll = (scroll + by).coerceIn(0f, layout.articleHeight)
        frame++
    }

    private fun seek(to: Float, rate: Float, exact: Boolean = false) {
        voice.hush()
        spring = Spring(to.coerceIn(-RollLead, score.total), rate, exact)
        frame++
    }

    fun pointerDown(x: Float, y: Float, time: Long) {
        val stage = layout?.stage ?: return
        if (drag != null) return
        if (mode == PianoRollMode.Article) {
            if (y <= stage.top || y >= stage.height - stage.insetBottom) return
            scrollSpeed = 0f
            drag = Drag(onPaper = false, y, scroll, time, wasGliding = false, playing)
        } else {
            if (y <= stage.paperTop - 20 || y >= stage.paperBottom + 20) return
            if (stage.wide && x >= stage.cardLeft) return
            voice.hush()
            spring = null
            drag = Drag(onPaper = true, y, pos, time, wasGliding = abs(speed) > FastRoll, playing)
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
            speed = 0f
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
        voice.rest()
        warming = false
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
        warmUp(dt)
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
        voice.frame(dt)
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
        if (held) return
        val spring = spring
        if (spring != null) {
            speed += (spring.rate * spring.rate * (spring.to - pos) - 2 * spring.rate * speed) * h
            pos += speed * h
            // A word can be shorter than the spring's last stretch and the glide after it.
            val near = if (spring.exact) .002f else .06f
            val slow = if (spring.exact) .05f else 1f
            if (abs(spring.to - pos) < near && abs(speed) < slow) {
                if (spring.exact) {
                    pos = spring.to
                    speed = 0f
                }
                this.spring = null
            }
            return
        }
        val runs = playing && mode == PianoRollMode.Roll
        val target = if (runs) smooth(.9f, 1f, m) else 0f
        speed =
            voice.pace?.takeIf { runs }
                ?: lerp(speed, target, 1 - exp(-h * if (abs(speed) > FastRoll) 2.6f else 6f))
        if (!runs && abs(speed) < .004f) speed = 0f
        pos += speed * h
        if (pos < -RollLead) springBack(-RollLead, h)
        if (pos >= score.total && speed >= 0 && playing) {
            playing = false
            voice.rest()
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
        const val WarmUpSeconds = 4f
    }
}

internal enum class VoiceStatus {
    Off,
    Preparing,
    Ready,
    Missing,
}

// Its first sample is the start of the blank leader and its last one the end of the roll.
internal class SpokenRoll(val score: RollScore, val pcm: VoicePcm, val marked: Int)

internal fun spokenRoll(paragraphs: List<String>, clips: List<SpokenSentence>): SpokenRoll {
    val score = RollScore.voiced(paragraphs, clips)
    val marked =
        clips.indices.sumOf { i ->
            clips[i].words(score.sentenceText(score.sentences[i].first)).marked
        }
    val pcm = stitch(clips, sentenceStarts(clips, score.pauses()), RollLead, score.total)
    return SpokenRoll(score, pcm, marked)
}

// The paper is the clock a listener sees, so the voice joins it muted, is
// heard from the next word that starts while the two agree, and from there on the paper follows.
@Stable
internal class PianoRollVoice(
    private val state: PianoRollState,
    private val paragraphs: List<String>,
    private val renderer: SpeechRenderer,
    private val focus: VoiceFocus,
    private val scope: CoroutineScope,
    private val recording: Boolean = false,
    kept: SpokenRoll? = null,
    private val work: CoroutineContext = Dispatchers.Default,
    private val log: (String) -> Unit = { Logger.withTag("SoundPlayer").i(it) },
) : RollVoice {
    private enum class Phase {
        Silent,
        Joining,
        Aligned,
        Speaking,
        Finished,
    }

    // Outlives this run: the next one can be given it as kept.
    var spoken by mutableStateOf(kept)
        private set

    var player: VoicePlayer? = null
        set(value) {
            hush()
            watchHeadphones(false)
            field?.onInterrupted = {}
            field = value
            value?.onInterrupted = ::interrupted
        }

    private var soundOn by mutableStateOf(false)
    private var rendering by mutableStateOf(false)

    private var gaveUp by mutableStateOf(false)
    private var render: Job? = null
    private var released = false

    private var phase = Phase.Silent
    private var focused = false
    private var clock = 0.0
    private var asked = 0.0
    private var tries = 0
    private var running = false
    private var unstamped = false
    private var watching = false
    private var lead = 0f
    private var startDelay = FirstStartDelay
    private var volume = 0f
    private val stalls = mutableListOf<Double>()
    private val drift = DriftLog()

    override var pace: Float? = null
        private set

    override val score: RollScore?
        get() = if (recording) null else spoken?.score

    override val preparing: Boolean
        get() = soundOn && rendering

    val status: VoiceStatus
        get() =
            when {
                recording -> VoiceStatus.Missing
                !soundOn -> VoiceStatus.Off
                state.warming -> VoiceStatus.Preparing
                state.mode == PianoRollMode.Roll ->
                    if (!gaveUp && score === state.score) VoiceStatus.Ready else VoiceStatus.Missing
                spoken != null -> VoiceStatus.Ready
                rendering -> VoiceStatus.Preparing
                else -> VoiceStatus.Missing
            }

    fun attach() {
        state.voice = this
        focus.onLost = ::focusLost
    }

    fun sound(on: Boolean) {
        if (on == soundOn || released) return
        soundOn = on
        if (on) {
            if (spoken == null && !recording) startRender()
        } else {
            render?.cancel()
            rendering = false
            rest()
        }
    }

    private fun startRender() {
        val before = render
        rendering = true
        render = scope.launch {
            // Closing the renderer for the last render must not close it for this one.
            before?.join()
            try {
                val started = TimeSource.Monotonic.markNow()
                val plain = RollScore.estimated(paragraphs)
                val clips = renderer.render(plain.sentences.map { plain.sentenceText(it.first) })
                ensureActive()
                if (clips != null) {
                    val voice = withContext(work) { spokenRoll(paragraphs, clips) }
                    spoken = voice
                    val seconds = (voice.score.total * 10).roundToInt() / 10f
                    log(
                        "voice ready: ${voice.marked}/${voice.score.words.size} words, " +
                            "$seconds s, rendered in ${started.elapsedNow().inWholeMilliseconds} ms",
                    )
                }
                rendering = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                rendering = false
                missing(e.message ?: e.toString())
            } finally {
                renderer.close()
            }
        }
    }

    fun release() {
        if (released) return
        rest()
        released = true
        rendering = false
        render?.cancel()
        player?.release()
        player = null
        focus.onLost = {}
        // The next run is on screen before this one is let go, and may have taken the state over.
        if (state.voice === this) state.voice = RollVoice.Silent
    }

    override fun opened() {
        gaveUp = false
        unstamped = false
        stalls.clear()
    }

    override fun missed() = missing("it was not ready in time")

    override fun hush() {
        if (phase == Phase.Silent) return
        phase = Phase.Silent
        pace = null
        volume = 0f
        player?.setVolume(0f)
        player?.pause()
    }

    override fun rest() {
        hush()
        watchHeadphones(false)
        if (focused) {
            focused = false
            focus.release()
        }
        drift.take()?.let { (p95, most) -> log("voice drift p95 $p95 ms, max $most ms") }
    }

    // Asked as a word starts, which is where a voice in step may come in.
    override fun speaks(word: Int): Boolean {
        if (phase == Phase.Aligned) {
            phase = Phase.Speaking
            log(
                "voice joined: clock ${if (player?.stamped == true) "stamped" else "not stamped"}, " +
                    "start delay ${(startDelay * 1000).roundToInt()} ms, plays $tries",
            )
        }
        return phase == Phase.Speaking
    }

    // Also before the voice has joined and while a finger holds the paper, or it would come back on
    // the speaker.
    private fun interrupted() {
        if (state.playing) state.toggle(false)
    }

    // Without focus nothing of this listening is heard, so a late word from the system changes
    // nothing. A screen reader takes the focus with every touch, and could not be used beside the
    // voice if that rested the roll.
    private fun focusLost(mayDuck: Boolean) {
        if (mayDuck && focus.screenReader) return
        if (focused) interrupted()
    }

    private fun watchHeadphones(on: Boolean) {
        if (on == watching) return
        watching = on
        player?.watchHeadphones(on)
    }

    private fun missing(cause: String) = log("voice missing: $cause")

    private fun giveUp(cause: String) {
        gaveUp = true
        rest()
        missing(cause)
    }

    override fun frame(dt: Float) {
        clock += dt
        val player = player ?: return
        watchHeadphones(state.playing)
        when (phase) {
            Phase.Silent -> if (mayJoin()) join(player)
            Phase.Joining,
            Phase.Aligned,
            Phase.Speaking -> follow(player, dt)
            Phase.Finished -> Unit
        }
    }

    private fun mayJoin(): Boolean =
        soundOn &&
            !gaveUp &&
            score === state.score &&
            state.playing &&
            !state.held &&
            !state.seeking &&
            abs(state.speed - 1) < .03f &&
            beforeLastWord()

    // After its start there is no word left for the voice to come in on.
    private fun beforeLastWord(): Boolean = state.pos < state.score.words.last().start

    private fun join(player: VoicePlayer) {
        if (!focused) {
            focused = focus.request()
            if (!focused) return giveUp("the audio focus was refused")
        }
        tries = 0
        seek(player)
    }

    private fun seek(player: VoicePlayer) {
        phase = Phase.Joining
        pace = null
        tries++
        running = false
        asked = clock
        lead = startDelay
        player.setVolume(0f)
        player.play(state.pos + RollLead + lead)
    }

    private fun follow(player: VoicePlayer, dt: Float) {
        val at = player.position
        if (at == null) {
            when {
                !beforeLastWord() -> {
                    phase = Phase.Finished
                    pace = null
                }
                running -> stalled()
                clock - asked >= ClockSeconds -> giveUp("the clock did not start")
            }
            return
        }
        if (phase != Phase.Speaking && !player.stamped && !unstamped) {
            if (clock - asked < ClockSeconds) return
            // This phone may never stamp its clock. Being off by the output's delay beats silence.
            unstamped = true
        }
        val error = at - RollLead - state.pos
        if (phase == Phase.Speaking) {
            drift.add(error)
            if (abs(error) > FarOut) return stalled()
            volume = min(1f, volume + dt / FadeSeconds)
            player.setVolume(volume)
        } else {
            val again = abs(error) > InStep && tries < 2
            if (!running || again) startDelay = max(0f, lead - error)
            if (again) return seek(player)
            phase = if (abs(error) <= InStep) Phase.Aligned else Phase.Joining
        }
        running = true
        pace = 1 + (4 * error).coerceIn(-.06f, .06f)
    }

    private fun stalled() {
        hush()
        stalls.removeAll { clock - it >= StallWindow }
        stalls += clock
        if (stalls.size >= 3) giveUp("it fell out of step three times")
    }

    private companion object {
        const val FirstStartDelay = .1f
        const val InStep = .04f
        const val FarOut = .12f
        const val FadeSeconds = .02f
        const val ClockSeconds = 1.0
        const val StallWindow = 10.0
    }
}

private class DriftLog {
    private val counts = IntArray(1000)
    private var frames = 0

    fun add(error: Float) {
        counts[min(counts.lastIndex, (abs(error) * 1000).roundToInt())]++
        frames++
    }

    fun take(): Pair<Int, Int>? {
        if (frames == 0) return null
        var seen = 0
        val p95 =
            counts.indices.first { i ->
                seen += counts[i]
                seen >= frames * .95f
            }
        val most = counts.indexOfLast { it > 0 }
        counts.fill(0)
        frames = 0
        return p95 to most
    }
}
