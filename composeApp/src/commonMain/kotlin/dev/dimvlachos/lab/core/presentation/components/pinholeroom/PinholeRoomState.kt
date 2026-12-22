package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

internal enum class PinholeSource {
    Street,
    Live,
}

internal enum class PinholeGate {
    Free,
    Ajar,
    FirstFrame,
}

internal enum class PinholeAccess {
    Unavailable,
    Granted,
    Askable,
    Blocked,
}

internal enum class PinholeWords {
    Ask,
    Refused,
    Settings,
    Stopped,
}

internal enum class PinholeSpoken {
    LettingIn,
    On,
    Covered,
    Off,
    Refused,
    Blocked,
    Stopped,
}

internal sealed interface PinholeEvent {
    data object Grab : PinholeEvent

    data object Thumb : PinholeEvent

    data object Turn : PinholeEvent

    data object Found : PinholeEvent

    data object Shut : PinholeEvent

    data class Say(val words: PinholeSpoken) : PinholeEvent
}

private const val Ajar = .3f
private const val AwaitingFrame = .75f
private const val GatePull = 2.25f
private const val CloseRate = 2.1f
private const val ReopenRate = 1.5f
private const val HurryRate = 3f
private const val TapMillis = 280L
private const val TapDp = 7f
private const val PictureSeconds = .39f
private const val ReleaseSeconds = .3f
private const val FrameSeconds = 4f
private const val IdleSeconds = 20f
private const val StopSeconds = 1f
private const val WakeSeconds = .5f
private const val CyclistHalf = 30f

// Distances are in dp.
@Stable
internal class PinholeRoomState {
    var reducedMotion = false
    var onEvent: ((PinholeEvent) -> Unit)? = null

    var tau by mutableFloatStateOf(0f)
        private set

    var velocity = 0f
        private set

    var dir by mutableIntStateOf(0)
        private set

    var rate = 1f
        private set

    var thumbShade by mutableFloatStateOf(0f)
        private set

    var thumbCover by mutableFloatStateOf(0f)
        private set

    var leak by mutableFloatStateOf(1f)
        private set

    var words by mutableStateOf(PinholeWords.Ask)
        private set

    // Still fading out while words is Ask.
    var otherWords by mutableStateOf(PinholeWords.Refused)
        private set

    var deniedText by mutableFloatStateOf(0f)
        private set

    var streetTime by mutableFloatStateOf(0f)
        private set

    // Not snapshot state: only the frame loop reads it, as it steps.
    val streetPace: Float
        get() = clockSpeed

    var access by mutableStateOf(PinholeAccess.Unavailable)
        private set

    var source by mutableStateOf(PinholeSource.Street)
        private set

    var cameraFailed by mutableStateOf(false)
        private set

    var droppedOut by mutableStateOf(false)
        private set

    var cameraWanted by mutableStateOf(false)
        private set

    var layout by mutableStateOf<PinholeLayout?>(null)

    // Calls from outside bump this to wake a sleeping loop.
    var wake by mutableIntStateOf(0)
        private set

    private var hadFrame by mutableStateOf(false)
    private var pictureIn by mutableFloatStateOf(0f)
    private var drag: Drag? = null
    private var thumbSince: Long? = null
    private var locked = false
    private var stayOff = false
    private var darkFor = 0f
    private var waited = 0f
    private var idle = 0f
    private var stopping = false
    private var clockSpeed = 1f
    private var stageWidth = 360f
    private var stageHeight = 640f
    private var said: PinholeSpoken? = null

    private class Drag(
        val x: Float,
        val openAtStart: Float,
        val tauAtStart: Float,
        val was: Int,
        var time: Long,
    ) {
        var moved = 0f
        var speed = 0f
        var open = openAtStart
    }

    val cover: Float
        get() = pinholeCover(tau, thumbCover)

    val light: Float
        get() = pinholeLight(tau, cover, thumbShade)

    val pictureReady: Boolean
        get() = source == PinholeSource.Street || (hadFrame && !droppedOut)

    val picture: Float
        get() = pinholeSmooth(0f, 1f, pictureIn)

    val gate: PinholeGate
        get() =
            when {
                source != PinholeSource.Live || cameraFailed -> PinholeGate.Free
                access == PinholeAccess.Askable -> PinholeGate.Ajar
                access == PinholeAccess.Granted && !hadFrame -> PinholeGate.FirstFrame
                else -> PinholeGate.Free
            }

    val denied: Boolean
        get() = words == PinholeWords.Refused || words == PinholeWords.Settings

    val isOn: Boolean
        get() = gate != PinholeGate.Ajar && (dir > 0 || (dir == 0 && tau >= PinholeTimeline.End))

    val dragging: Boolean
        get() = drag != null

    val thumbHeld: Boolean
        get() = thumbSince != null

    val canDrag: Boolean
        get() = !locked && tau < 1f && thumbCover < .5f

    val canPress: Boolean
        get() = tau >= 1f || thumbCover >= .5f

    val settled: Boolean
        get() {
            if (dir != 0 && !(reducedMotion && tau == limit())) return false
            val thumb = thumbHeld
            if (thumbShade != if (thumb) 1f else 0f) return false
            val coverMoves =
                when {
                    thumb -> thumbCover != 1f
                    tau >= 1f || dir <= 0 -> thumbCover != 0f
                    else -> false
                }
            if (coverMoves) return false
            if (leak != if (denied) 0f else 1f) return false
            if (deniedText != if (words == PinholeWords.Ask) 0f else 1f) return false
            if (tau > 0f && pictureIn != if (pictureReady) 1f else 0f) return false
            if (cameraWanted && (tau == 0f || !hadFrame)) return false
            return !clockRuns() || (stopping && clockSpeed == 0f)
        }

    fun stage(width: Float, height: Float) {
        woken()
        stageWidth = width
        stageHeight = height
    }

    fun step(seconds: Float) {
        val h = seconds
        idle += h
        val thumb = thumbHeld
        // In a dark room the shade stays until the cover is back, or the hole would light up.
        val shaded = thumb || (tau == 0f && dir <= 0 && thumbCover > 0f)
        thumbShade = toward(thumbShade, if (shaded) 1f else 0f, h, .16f)
        thumbCover =
            when {
                thumb -> if (tau >= 1f) 1f else toward(thumbCover, 1f, h, .1f)
                tau >= 1f -> 0f
                dir <= 0 -> toward(thumbCover, 0f, h, .18f)
                else -> thumbCover
            }
        leak = toward(leak, if (denied) 0f else 1f, h, .3f)
        deniedText =
            (deniedText + (if (words != PinholeWords.Ask) h else -h) / .6f).coerceIn(0f, 1f)
        if (drag == null) move(h)
        if (tau > 0f) {
            pictureIn = approach(pictureIn, if (pictureReady) 1f else 0f, h / PictureSeconds)
        } else {
            darkFor += h
        }
        if (cameraWanted && !hadFrame) {
            waited += h
            if (waited >= FrameSeconds) latchFailure()
        }
        runClock(h)
        sync()
    }

    fun dragStart(x: Float, timeMillis: Long): Boolean {
        woken()
        if (drag != null || thumbHeld || !canDrag) return false
        stayOff = false
        if (tau == 0f) chooseSource()
        drag = Drag(x, cover, tau, dir, timeMillis)
        if (!reducedMotion) {
            dir = 0
            velocity = 0f
            thumbCover = 0f
            emit(PinholeEvent.Grab)
        }
        return true
    }

    fun dragTo(x: Float, timeMillis: Long) {
        woken()
        val d = drag ?: return
        d.moved = max(d.moved, abs(x - d.x))
        d.open = (d.openAtStart + (x - d.x) / PinholeSizes.Slide).coerceIn(0f, 1f)
        // The cover doesn't follow the finger, but where it was let go still counts.
        if (reducedMotion) return
        val next = pinholeTauUnder(d.open)
        val dt = max(8L, timeMillis - d.time) / 1000f
        d.speed = lerp(d.speed, ((next - tau) / dt).coerceIn(-4f, 4f), min(1f, dt / .05f))
        d.time = timeMillis
        moveTau(next)
        sync()
    }

    fun dragEnd(timeMillis: Long, cancelled: Boolean = false): Boolean {
        woken()
        val d = drag ?: return false
        drag = null
        val speed = if (timeMillis - d.time < 90) d.speed else 0f
        velocity = speed
        val opens =
            !cancelled &&
                if (d.moved < TapDp) d.was != 0 || d.tauAtStart < .5f
                else (d.open > .5f && speed > -.8f) || speed > .9f
        if (opens) return open()
        close()
        return false
    }

    fun thumbDown(timeMillis: Long): Boolean {
        woken()
        if (locked || drag != null || thumbHeld || !canPress) return false
        thumbSince = timeMillis
        emit(PinholeEvent.Thumb)
        startClosing()
        if (reducedMotion) {
            thumbShade = 1f
            thumbCover = 1f
        }
        sync()
        return true
    }

    fun thumbUp(timeMillis: Long, cancelled: Boolean = false): Boolean {
        woken()
        val since = thumbSince ?: return false
        thumbSince = null
        // The system took the finger off a dark room: the camera waits for the user's own lift.
        if (cancelled && tau == 0f) {
            leaveShut()
            return false
        }
        if (timeMillis - since < TapMillis && !cancelled) {
            close()
            return false
        }
        return open(ReopenRate)
    }

    fun open(rate: Float = 1f): Boolean {
        woken()
        if (locked) return false
        if (access == PinholeAccess.Blocked) {
            showWords(PinholeWords.Settings)
            sayAgain(PinholeSpoken.Blocked)
            startClosing()
            sync()
            return true
        }
        showWords(PinholeWords.Ask)
        stayOff = false
        if (tau == 0f) chooseSource()
        dir = 1
        this.rate = rate
        if (reducedMotion) {
            thumbShade = 0f
            thumbCover = 0f
            jump()
        }
        if (tau < PinholeTimeline.End) say(PinholeSpoken.LettingIn)
        sync()
        return true
    }

    fun close() {
        woken()
        if (locked) return
        startClosing()
        sync()
    }

    fun toggle(): Boolean {
        if (!isOn) return open()
        close()
        return false
    }

    fun hurry() {
        woken()
        if (!locked && dir > 0) rate = HurryRate
    }

    fun refused() {
        woken()
        if (locked) return
        drag = null
        val forGood = access == PinholeAccess.Blocked
        showWords(if (forGood) PinholeWords.Settings else PinholeWords.Refused)
        if (tau > 0f || dir > 0) startClosing()
        sayAgain(if (forGood) PinholeSpoken.Blocked else PinholeSpoken.Refused)
        sync()
    }

    // Nothing is asked here: only the user's own touch may bring up the camera's dialog.
    fun tourStopped() {
        woken()
        if (drag != null) {
            drag = null
            velocity = 0f
            if (cover > .5f) open() else close()
        } else if (thumbHeld) {
            thumbSince = null
            if (tau > 0f) open(ReopenRate) else leaveShut()
        }
    }

    private fun leaveShut() {
        if (reducedMotion) {
            thumbShade = 0f
            thumbCover = 0f
        }
        say(spokenShut())
    }

    fun access(value: PinholeAccess) {
        woken()
        val previous = access
        access = value
        val lost = previous == PinholeAccess.Granted && value != PinholeAccess.Granted
        if (lost && source == PinholeSource.Live && (tau > 0f || dir > 0 || dragging)) {
            pictureIn = 0f
            drag = null
            thumbSince = null
            startClosing()
        }
        // Back from settings with it turned on: the usual words, the room shut until touched.
        if (previous == PinholeAccess.Blocked && value != previous) showWords(PinholeWords.Ask)
        if (value == PinholeAccess.Blocked && previous != PinholeAccess.Blocked) {
            showWords(PinholeWords.Settings)
            say(PinholeSpoken.Blocked)
            if (tau > 0f || dir > 0) startClosing()
        }
        sync()
    }

    // A closing caught by leaving the screen finishes without the camera being started again.
    fun resumed() {
        woken()
        if (dir < 0 || (dir == 0 && tau == 0f && !dragging)) stayOff = true
        sync()
    }

    fun firstFrame() {
        woken()
        if (cameraWanted) hadFrame = true
    }

    fun dropout(out: Boolean) {
        woken()
        val back = droppedOut && !out
        droppedOut = out && cameraWanted
        // An opening that ended during the dropout kept quiet about the camera.
        if (back && dir == 0 && tau >= PinholeTimeline.End) say(PinholeSpoken.On)
    }

    fun fail() {
        woken()
        latchFailure()
        sync()
    }

    private fun latchFailure() {
        if (cameraFailed) return
        cameraFailed = true
        if (source != PinholeSource.Live) return
        if (!hadFrame || tau == 0f) {
            source = PinholeSource.Street
            return
        }
        showWords(PinholeWords.Stopped)
        say(PinholeSpoken.Stopped)
        drag = null
        thumbSince = null
        locked = true
        startClosing()
    }

    private fun woken() {
        idle = 0f
        stopping = false
        wake++
    }

    private fun chooseSource() {
        source =
            if (access == PinholeAccess.Unavailable || cameraFailed) PinholeSource.Street
            else PinholeSource.Live
    }

    private fun limit(): Float =
        when (gate) {
            PinholeGate.Free -> PinholeTimeline.End
            PinholeGate.Ajar -> Ajar
            PinholeGate.FirstFrame -> AwaitingFrame
        }

    private fun move(h: Float) {
        if (dir == 0) {
            velocity = 0f
            return
        }
        if (reducedMotion) {
            jump()
            return
        }
        val limit = limit()
        val gated = dir > 0 && limit < PinholeTimeline.End
        // Towards a gate the pull slackens, so the room comes to rest there and leaves it gently.
        val target = if (gated) ((limit - tau) * GatePull).coerceIn(-rate, rate) else dir * rate
        velocity += (target - velocity) * (1 - exp(-h * 9))
        val previous = tau
        var next = previous + velocity * h
        if (next <= 0f && dir < 0) {
            moveTau(0f)
            arriveDark(previous)
            return
        }
        if (next >= PinholeTimeline.End && dir > 0) {
            moveTau(PinholeTimeline.End)
            arriveOpen()
            return
        }
        if (gated && abs(next - limit) < .002f && abs(velocity) < .02f) {
            next = limit
            velocity = 0f
        }
        moveTau(next.coerceIn(0f, PinholeTimeline.End))
        if (dir > 0 && previous < PinholeTimeline.TurnFrom && tau >= PinholeTimeline.TurnFrom) {
            emit(PinholeEvent.Turn)
        }
    }

    private fun jump() {
        velocity = 0f
        val previous = tau
        if (dir < 0) {
            moveTau(0f)
            arriveDark(previous)
        } else {
            moveTau(limit())
            if (tau >= PinholeTimeline.End) arriveOpen()
        }
    }

    private fun moveTau(value: Float) {
        if (value > 0f) {
            darkFor = 0f
            if (tau == 0f) pictureIn = if (pictureReady) 1f else 0f
        } else {
            pictureIn = 0f
        }
        tau = value
    }

    private fun startClosing() {
        dir = -1
        rate = CloseRate
        if (reducedMotion) {
            thumbShade = 0f
            thumbCover = 0f
            jump()
        }
    }

    private fun arriveDark(previous: Float) {
        dir = 0
        velocity = 0f
        locked = false
        if (thumbHeld) {
            say(PinholeSpoken.Covered)
        } else {
            say(spokenShut())
            if (previous > 0f && !reducedMotion) emit(PinholeEvent.Shut)
        }
    }

    private fun arriveOpen() {
        dir = 0
        velocity = 0f
        if (pictureReady) say(PinholeSpoken.On)
        if (!reducedMotion) emit(PinholeEvent.Found)
    }

    private fun spokenShut() =
        when (words) {
            PinholeWords.Ask -> PinholeSpoken.Off
            PinholeWords.Refused -> PinholeSpoken.Refused
            PinholeWords.Settings -> PinholeSpoken.Blocked
            PinholeWords.Stopped -> PinholeSpoken.Stopped
        }

    private fun sync() {
        val possible =
            source == PinholeSource.Live &&
                access == PinholeAccess.Granted &&
                !cameraFailed &&
                !stayOff
        val wanted = possible && (tau > 0f || (cameraWanted && darkFor < ReleaseSeconds))
        if (cameraWanted && !wanted) {
            hadFrame = false
            droppedOut = false
        }
        if (!wanted) waited = 0f
        cameraWanted = wanted
    }

    private fun clockRuns() =
        !reducedMotion && light > .002f && (source == PinholeSource.Street || pinholeGrow(tau) < 1f)

    private fun runClock(h: Float) {
        if (!clockRuns()) return
        val resting = dir == 0 && !dragging && !thumbHeld
        if (
            !stopping &&
                resting &&
                source == PinholeSource.Street &&
                idle >= IdleSeconds &&
                cyclistStaysOutOfSight()
        ) {
            stopping = true
        }
        clockSpeed =
            approach(
                clockSpeed,
                if (stopping) 0f else 1f,
                h / if (stopping) StopSeconds else WakeSeconds,
            )
        streetTime += h * clockSpeed
    }

    // Now and still when the clock has run down.
    private fun cyclistStaysOutOfSight(): Boolean {
        val outOfSight = stageWidth / pinholeStreetUnit(stageWidth, stageHeight) / 2 + CyclistHalf
        return listOf(0f, StopSeconds * .6f).all {
            abs(pinholeCyclistX(streetTime + it, stageWidth, stageHeight)) > outOfSight
        }
    }

    private fun showWords(value: PinholeWords) {
        words = value
        if (value != PinholeWords.Ask) otherWords = value
    }

    private fun say(words: PinholeSpoken) {
        if (said == words) return
        said = words
        emit(PinholeEvent.Say(words))
    }

    // For the answer to a new try, which may be the same as the last one.
    private fun sayAgain(words: PinholeSpoken) {
        said = null
        say(words)
    }

    private fun emit(event: PinholeEvent) {
        onEvent?.invoke(event)
    }

    private fun toward(value: Float, target: Float, h: Float, seconds: Float): Float {
        val next = value + (target - value) * (1 - exp(-h / seconds))
        return if (abs(next - target) < .002f) target else next
    }

    private fun approach(value: Float, target: Float, by: Float): Float =
        if (value < target) min(target, value + by) else max(target, value - by)
}
