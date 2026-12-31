package dev.dimvlachos.lab.sunprintdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.sunprint.SunPrintPhase
import dev.dimvlachos.lab.core.presentation.components.sunprint.SunPrintStage
import dev.dimvlachos.lab.core.presentation.components.sunprint.SunPrintState
import dev.dimvlachos.lab.core.presentation.components.sunprint.ease
import dev.dimvlachos.lab.core.presentation.components.sunprint.lerp
import dev.dimvlachos.lab.core.presentation.components.sunprint.shareAsImageButton
import kotlinx.coroutines.delay

/** The finger that plays the prototype's tour, through the same input a real one uses. */
@Stable
internal class SunPrintHand(private val print: SunPrintState, private val tour: DemoState) {
    var at by mutableStateOf(Offset.Zero)
        private set

    var shown by mutableFloatStateOf(0f)
        private set

    var down by mutableStateOf(false)
        private set

    private var pressing = false
    private var frameMillis = 0L

    // Set when a real finger takes over: the steps still running do nothing more.
    private var stopped = false

    private val over: Boolean
        get() = stopped || (!tour.replay && !tour.recording)

    suspend fun play() {
        stopped = false
        val stage = print.stage ?: return
        if (over || print.phase != SunPrintPhase.Chat) return
        if (!(pick(stage) && expose(stage) && rinse(stage) && pullAway(stage))) abandon()
    }

    fun stop() {
        stopped = true
        lift(lost = true)
        down = false
        shown = 0f
    }

    // Ends Watch rather than leaving it running over a demo that did not follow.
    private fun abandon() {
        if (over) return
        stop()
        tour.endReplay()
    }

    private suspend fun pick(stage: SunPrintStage): Boolean {
        rest(StartMs)
        at = Offset(stage.width * .7f, stage.height * .75f)
        show()
        move(grab("quote", stage), ToHoldMs)
        press()
        rest(HoldMs)
        lift()
        rest(AfterHoldMs)
        for (id in listOf("fern", "wall")) {
            bringUp(id, stage)
            move(grab(id, stage), ToMessageMs)
            press()
            rest(TapMs)
            lift()
            rest(AfterTapMs)
        }
        if (over || print.phase != SunPrintPhase.Select) return over
        move(stage.shareAsImageButton(), ToButtonMs)
        tapButton()
        return until { print.laying.x > .97f }
    }

    private suspend fun expose(stage: SunPrintStage): Boolean {
        if (over) return true
        val from = stage.sunAt(0f)
        val to = stage.sunAt(1f)
        fun across(sun: Float) = Offset(lerp(from.x, to.x, sun), stage.sunAt(sun).y)
        move(from, ToSunMs)
        press()
        rest(ButtonMs)
        move(across(.62f), NoonMs)
        rest(TurnMs)
        move(across(.26f), BackMs)
        rest(TurnMs)
        move(to, AcrossMs)
        rest(TurnMs)
        lift()
        rest(AfterSunMs)
        return until { print.ready }
    }

    private suspend fun rinse(stage: SunPrintStage): Boolean {
        if (over) return true
        val top = stage.sky + 40f
        move(Offset(stage.width * .5f, top), ToWaterMs)
        press()
        rest(GripMs)
        move(Offset(stage.width * .52f, top + stage.paperHeight * .6f), PourMs)
        lift()
        hide()
        if (!until { print.phase == SunPrintPhase.Print && print.card.x > .995f }) return false
        rest(AdmireMs)
        return true
    }

    private suspend fun pullAway(stage: SunPrintStage): Boolean {
        if (over) return true
        val from = Offset(stage.width * .5f, stage.height * .35f)
        at = from
        show()
        rest(ShowMs)
        press()
        rest(ButtonMs)
        move(from + Offset(0f, stage.height * .36f), PullMs)
        lift()
        rest(TurnMs)
        hide()
        if (!until { print.phase == SunPrintPhase.Chat && print.laying.x == 0f }) return false
        rest(EndMs)
        return true
    }

    // A little in from the middle, to the side the words start.
    private fun grab(id: String, stage: SunPrintStage): Offset {
        val item = print.items.first { it.message.id == id }
        val pose = print.pose(item)
        return Offset(pose.x + if (item.mine) 20f else 40f, pose.y.coerceAtLeast(stage.head + 1f))
    }

    // On a low stage the chat starts with the older messages out of sight.
    private suspend fun bringUp(id: String, stage: SunPrintStage) {
        val item = print.items.first { it.message.id == id }
        val top = stage.head + 8f + item.size.height / 2f
        val short = top - print.pose(item).y
        if (short <= 0f) return
        var done = 0f
        animate(ToMessageMs) {
            val next = short * ease(it)
            print.scrollBy(done - next)
            done = next
        }
    }

    private suspend fun press() {
        if (over) return
        val now = withFrameNanos { it } / 1_000_000
        if (over) return
        frameMillis = now
        down = true
        pressing = true
        print.down(at.x, at.y, now)
    }

    private fun lift(lost: Boolean = false) {
        if (!pressing) return
        pressing = false
        down = false
        print.up(at.x, at.y, frameMillis, lost)
    }

    private suspend fun tapButton() {
        if (over) return
        down = true
        delay(ButtonMs)
        down = false
        if (!over) print.main()
    }

    private suspend fun rest(ms: Long) {
        if (over) return
        // Frame time runs on through the rest, so a finger lifted after it has come to a stop.
        delay(ms)
        if (!over && pressing) frameMillis = withFrameNanos { it } / 1_000_000
    }

    private suspend fun until(reached: () -> Boolean): Boolean {
        var waited = 0L
        while (!over && !reached()) {
            if (waited >= PatienceMs) return false
            delay(PollMs)
            waited += PollMs
        }
        return true
    }

    private suspend fun show() {
        animate(ShowMs) { shown = it }
    }

    private suspend fun hide() {
        val from = shown
        animate(ShowMs) { shown = from * (1f - it) }
    }

    private suspend fun move(to: Offset, ms: Long) {
        val from = at
        animate(ms) {
            val p = ease(it)
            at = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
            if (pressing) print.move(at.x, at.y, frameMillis)
        }
    }

    private suspend fun animate(ms: Long, frame: (Float) -> Unit) {
        if (over) return
        val start = withFrameNanos { it }
        var p = 0f
        while (p < 1f && !over) {
            withFrameNanos { now ->
                frameMillis = now / 1_000_000
                p = ((now - start) / 1e6f / ms).coerceIn(0f, 1f)
            }
            if (!over) frame(p)
        }
    }

    // The prototype's own times.
    private companion object {
        const val StartMs = 1200L
        const val ShowMs = 250L
        const val ToHoldMs = 700L
        const val HoldMs = 560L
        const val AfterHoldMs = 350L
        const val ToMessageMs = 480L
        const val TapMs = 110L
        const val AfterTapMs = 160L
        const val ToButtonMs = 520L
        const val ButtonMs = 140L
        const val ToSunMs = 600L
        const val NoonMs = 1900L
        const val TurnMs = 150L
        const val BackMs = 1100L
        const val AcrossMs = 2100L
        const val AfterSunMs = 450L
        const val ToWaterMs = 550L
        const val GripMs = 120L
        const val PourMs = 1700L
        const val AdmireMs = 1500L
        const val PullMs = 1300L
        const val EndMs = 300L
        const val PatienceMs = 20_000L
        const val PollMs = 50L
    }
}
