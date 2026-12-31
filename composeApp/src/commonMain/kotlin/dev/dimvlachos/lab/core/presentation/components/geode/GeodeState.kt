package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class GeodePhase {
    Closed,
    Tracing,
    Checking,
    Open,
    Lifted,
}

internal enum class GeodeGesture {
    Trace,
    Press,
    Push,
    Grab,
    Light,
    Spread,
}

internal enum class GeodeSound {
    Tick,
    Knock,
    Crack,
    Shut,
    Thud,
    Lift,
    Drop,
}

internal sealed interface GeodeLine {
    data object Pebble : GeodeLine

    data object Opened : GeodeLine

    data object Closed : GeodeLine

    data class Photo(val index: Int) : GeodeLine

    data object PutBack : GeodeLine
}

internal sealed interface GeodeEvent {
    data class Sound(val sound: GeodeSound) : GeodeEvent

    data object Haptic : GeodeEvent

    data class Spoken(val line: GeodeLine) : GeodeEvent
}

// Seam units of thumb travel, the share of the area's height a half travels, and the dp of spread
// that open the stone all the way.
private const val TraceNeed = 1.25f
private const val PullShare = .40f
private const val SpreadDp = 165f
private const val LightDp = 130f

private const val Crack = .035f
// How far open a shut stone has to be taken to open: on letting go, or under two fingers.
private const val OpensShut = .28f
private const val PushedBack = .02f
private const val ShortStep = 1f / 60f

private const val TapDp = 10f
private const val MoveDp = 9f
private const val StillDp = 8f
private const val PutBackDp = 40f
private const val SlopDp = 6f
private const val Fast = .9f
private const val StaleMillis = 90L
private const val SubStep = 1f / 120f
private const val LongestStep = .15f
private const val WanderEnd = 10f

// One finger's or two fingers' doing. level is where a held stone should be, velocity how fast it
// moves there, in full travels a second.
private class Touch(
    kind: GeodeGesture?,
    val id: Long,
    var from: Offset,
    val wasOpen: Boolean,
    var level: Float,
    val start: Float,
    var time: Long,
    val side: Float,
    val light: GeodeLight,
    var velocity: Float = 0f,
    var seam: Float = 0f,
    var progress: Float = 0f,
    var far: Float = 0f,
    val spread: Float = 0f,
    val traces: Boolean = true,
    // Two fingers that set out on a shut stone: until the unlock says yes they only crack it.
    val fromShut: Boolean = false,
    asked: Boolean = false,
) {
    var kind by mutableStateOf(kind)

    // One ask a touch, whatever the answer.
    var asked by mutableStateOf(asked)

    // Set while the stone eases from the crack to where the fingers have got to.
    var catching = false

    // The furthest open the fingers have had it: under this, letting go has pushed it back.
    var peak = level
}

// Everything that moves: how far the stone is open, how far a photo is lifted, the light and the
// gestures that drive them. unlock is asked each time the stone is to open from closed, and no
// photo is decoded before it says yes.
@Stable
internal class GeodeState(
    private val scope: CoroutineScope,
    private val unlock: suspend () -> Boolean,
    private val loadPhotos: suspend () -> GeodePhotos?,
    private val loadPhoto: suspend (Int) -> ImageBitmap?,
    var emit: (GeodeEvent) -> Unit = {},
) {
    var layout: GeodeLayout? = null
    var dp = 1f
    var reducedMotion = false

    // False until the stone's pictures are read: a trace counts, but the opening waits.
    var ready by mutableStateOf(true)

    var open by mutableFloatStateOf(0f)
        private set

    var lift by mutableFloatStateOf(0f)
        private set

    var rock by mutableFloatStateOf(0f)
        private set

    var light by mutableStateOf(GeodeLight.Rest)
        private set

    var trace by mutableStateOf(GeodeTrace())
        private set

    // The crystal that is out or on its way, -1 with none.
    var selected by mutableIntStateOf(-1)
        private set

    var photos by mutableStateOf<GeodePhotos?>(null)
        private set

    // How far the crystals have lit up since their photos were ready.
    var photoShare by mutableFloatStateOf(0f)
        private set

    var full by mutableStateOf<ImageBitmap?>(null)
        private set

    // The crystals have their pictures: the atlas, or without shaders the faces themselves.
    var photosReady by mutableStateOf(false)
        private set

    // The unlock has said yes, and the stone has not been shut tight since.
    var unlocked by mutableStateOf(false)
        private set

    // False where the crystals' pictures are already in the faces, so no atlas is to be decoded.
    var drawsAtlas = true

    // Called when a photo is dropped, for whatever draws them to let go of theirs.
    var onForget: () -> Unit = {}

    // Where the stone and the photo are headed.
    var opened by mutableStateOf(false)
        private set

    var lifted by mutableStateOf(false)
        private set

    var moving by mutableStateOf(false)
        private set

    private var checking by mutableStateOf(false)
    private var touch by mutableStateOf<Touch?>(null)

    val phase: GeodePhase
        get() =
            when {
                lifted -> GeodePhase.Lifted
                opened -> GeodePhase.Open
                checking -> GeodePhase.Checking
                touch?.let { it.kind == GeodeGesture.Trace && !it.asked } == true ->
                    GeodePhase.Tracing
                else -> GeodePhase.Closed
            }

    val gesture: GeodeGesture?
        get() = touch?.kind

    // How far down the stage a finger that moves the halves set out from, null with none.
    val pushAt: Float?
        get() =
            touch?.takeIf { it.kind == GeodeGesture.Push || it.kind == GeodeGesture.Grab }?.from?.y

    private var openSpeed = 0f
    private var liftSpeed = 0f
    private var rockSpeed = 0f
    private var clock = 0f
    private var shutAt = -1f
    private var age = 9f
    private var seamAt = 0f
    private var seamFrom = 0f
    private var lightTo = GeodeLight.Rest
    private var lightNow = GeodeLight.Rest
    private var tiltInput = 0f
    private var tilt = 0f
    private var backLevel: Float? = null
    private var checkingLevel = 0f
    private val pointers = LinkedHashMap<Long, Offset>()
    private var unlocking: Job? = null
    private var loading: Job? = null
    private var fetching: Job? = null
    private var opening = 0
    private var shortSteps = 0
    private var wide: Boolean? = null
    private val decoding = Mutex()

    private fun pose(layout: GeodeLayout) = geodePose(open, layout, rock)

    private fun seamUnits(at: Offset): Float {
        val layout = layout ?: return 0f
        val pose = pose(layout)
        val off = at - pose.center
        return ((cos(pose.tilt) * off.x + sin(pose.tilt) * off.y) / pose.unit).coerceIn(
            -1.14f,
            1.14f,
        )
    }

    private fun onStone(at: Offset): Boolean {
        val layout = layout ?: return false
        return pose(layout).tile.inflate(4f * dp).contains(at)
    }

    // True when the pointer is the stone's from now on. traces is false where a drag belongs to
    // the system, by the screen's side edges.
    fun down(id: Long, at: Offset, millis: Long, traces: Boolean = true): Boolean {
        val layout = layout ?: return false
        pointers[id] = at
        val on = onStone(at)
        if (pointers.size == 2 && (on || onStone(pointers.values.first()))) {
            startSpread(millis)
            return true
        }
        if (pointers.size > 1) return touch != null
        if (!on) return false
        wake()
        if (opened || open > .06f) {
            val kind = if (open > .97f || lift > .02f) GeodeGesture.Press else GeodeGesture.Grab
            touch =
                Touch(
                    kind = kind,
                    id = id,
                    from = at,
                    wasOpen = opened,
                    level = open,
                    start = open,
                    time = millis,
                    side = if (at.y < pose(layout).center.y) 1f else -1f,
                    light = lightTo,
                )
            if (kind == GeodeGesture.Grab) openSpeed = 0f
            return true
        }
        // A press while the unlock is being asked leaves the ring and the seam as they are.
        if (checking) {
            touch =
                Touch(
                    kind = GeodeGesture.Trace,
                    id = id,
                    from = at,
                    wasOpen = false,
                    level = open,
                    start = open,
                    time = millis,
                    side = 0f,
                    light = lightTo,
                    asked = true,
                )
            return true
        }
        val seam = seamUnits(at)
        seamAt = seam
        seamFrom = seam
        trace = GeodeTrace(finger = at)
        touch =
            Touch(
                kind = GeodeGesture.Trace,
                id = id,
                from = at,
                wasOpen = false,
                level = open,
                start = open,
                time = millis,
                side = 0f,
                light = lightTo,
                seam = seam,
                traces = traces,
            )
        return true
    }

    private fun startSpread(millis: Long) {
        if (touch?.kind == null && touch != null) return
        wake()
        val (first, second) = pointers.values.toList()
        if (lifted || lift > .3f) {
            putBack()
            done()
            return
        }
        touch =
            Touch(
                kind = GeodeGesture.Spread,
                id = -1,
                from = first,
                wasOpen = opened,
                level = open,
                start = open,
                time = millis,
                side = 0f,
                light = lightTo,
                spread = (second - first).getDistance(),
                fromShut = !opened && open <= .06f,
                asked = checking || touch?.asked == true,
            )
    }

    // The fingers still down do nothing more.
    private fun done() {
        touch = Touch(null, -1, Offset.Zero, opened, open, open, 0L, 0f, lightTo)
    }

    fun move(id: Long, at: Offset, millis: Long) {
        if (id !in pointers) return
        pointers[id] = at
        val touch = touch ?: return
        val layout = layout ?: return
        wake()
        if (touch.kind == GeodeGesture.Spread) {
            if (pointers.size < 2) return
            val (first, second) = pointers.values.toList()
            val apart = (second - first).getDistance()
            steer(touch, (touch.start + (apart - touch.spread) / (SpreadDp * dp)), millis)
            if (touch.fromShut && !touch.asked && !opened) {
                touch.progress = (touch.level / OpensShut).coerceIn(0f, 1f)
                if (touch.progress >= 1f) requestOpen(Crack)
            }
            return
        }
        if (touch.id != id) return
        val moved = at - touch.from
        when (touch.kind) {
            GeodeGesture.Trace -> {
                if (opened || checking || touch.asked) return
                touch.far = maxOf(touch.far, moved.getDistance())
                if (!touch.traces) return
                touch.seam = seamUnits(at)
                trace = trace.copy(finger = at)
                val share = abs(touch.seam - seamFrom) / TraceNeed
                if (floor(share * 7f) > floor(touch.progress * 7f)) sound(GeodeSound.Tick)
                touch.progress = share.coerceIn(0f, 1f)
                if (touch.progress >= 1f) requestOpen(Crack)
            }
            GeodeGesture.Press -> {
                if (moved.getDistance() < MoveDp * dp) return
                if (lifted || lift > .02f) {
                    if (lifted && moved.y > PutBackDp * dp) {
                        putBack()
                        touch.kind = null
                    }
                    return
                }
                touch.kind =
                    if (moved.y * touch.side > abs(moved.x) * .9f) GeodeGesture.Push
                    else GeodeGesture.Light
                touch.from = at
                touch.time = millis
            }
            GeodeGesture.Push,
            GeodeGesture.Grab ->
                steer(
                    touch,
                    touch.start - moved.y * touch.side / (layout.area.height * PullShare),
                    millis,
                )
            GeodeGesture.Light -> {
                val span = LightDp * dp
                lightTo =
                    GeodeLight(
                        (touch.light.x + moved.x / span).coerceIn(-1.15f, 1.15f),
                        (touch.light.y - moved.y / span).coerceIn(-1f, 1f),
                    )
                age = 9f
            }
            GeodeGesture.Spread,
            null -> Unit
        }
    }

    private fun steer(touch: Touch, level: Float, millis: Long) {
        val to = level.coerceIn(0f, 1f)
        val seconds = maxOf(8L, millis - touch.time) / 1000f
        val share = minOf(1f, seconds / .05f)
        touch.velocity += ((to - touch.level) / seconds - touch.velocity) * share
        touch.time = millis
        touch.level = to
        touch.peak = maxOf(touch.peak, to)
    }

    // Where the fingers leave the stone to go: a fast enough flick decides, else where it is.
    private fun letGo(touch: Touch, millis: Long) {
        val speed = if (millis - touch.time < StaleMillis) touch.velocity else 0f
        val level = touch.level
        val to =
            when {
                speed > Fast -> true
                speed < -Fast -> false
                touch.wasOpen -> level > .72f
                else -> level > OpensShut
            }
        if (to && opened && !touch.wasOpen) return
        // Refused: this touch has had its ask.
        if (to && !opened && !checking && touch.asked) return
        if (to != opened) {
            if (to) requestOpen(if (touch.fromShut) Crack else level) else close()
        } else if (!to) {
            // Pushed shut while the unlock is still being asked: it is not wanted any more.
            if (checking && level < touch.peak - PushedBack) stopOpening()
            if (open > .03f) sound(GeodeSound.Shut)
        }
    }

    fun up(id: Long, at: Offset, millis: Long) {
        if (pointers.remove(id) == null) return
        val touch = touch ?: return
        wake()
        if (touch.kind == GeodeGesture.Spread) {
            if (pointers.isEmpty()) this.touch = null else done()
            letGo(touch, millis)
            return
        }
        if (touch.kind == null) {
            if (pointers.isEmpty()) this.touch = null
            return
        }
        if (touch.id != id) return
        this.touch = null
        val tap = (at - touch.from).getDistance() < TapDp * dp
        when (touch.kind) {
            GeodeGesture.Trace -> if (!opened && !touch.asked && touch.far < StillDp * dp) knock()
            GeodeGesture.Press ->
                if (tap) {
                    val layout = layout ?: return
                    val pose = pose(layout)
                    when {
                        lifted -> putBack()
                        lift > .02f -> show(selected)
                        else -> {
                            val crystal = pose.crystalAt(at, SlopDp * dp / pose.unit)
                            if (crystal >= 0) show(crystal)
                        }
                    }
                }
            GeodeGesture.Push -> letGo(touch, millis)
            // A tap on a moving stone only stopped it for that long.
            GeodeGesture.Grab -> if (!tap) letGo(touch, millis)
            GeodeGesture.Light,
            GeodeGesture.Spread,
            null -> Unit
        }
    }

    // The system took the pointer: what it was doing is left where it can settle by itself.
    fun cancel(id: Long) {
        val at = pointers[id] ?: return
        val touch = touch
        if (touch != null) {
            if (touch.kind == GeodeGesture.Press) this.touch = null
            if (touch.kind == GeodeGesture.Trace) touch.far = Float.MAX_VALUE
            touch.velocity = 0f
        }
        up(id, at, Long.MAX_VALUE / 2)
    }

    fun knock() {
        if (!reducedMotion) rockSpeed += 1.1f
        sound(GeodeSound.Knock)
        say(GeodeLine.Pebble)
        wake()
    }

    // The same as a finished trace, for a screen reader or a keyboard.
    fun openByClick() {
        if (opened || checking) return
        seamAt = -1.1f
        seamFrom = -1.1f
        requestOpen(open)
    }

    private fun requestOpen(holdAt: Float) {
        if (opened || checking) return
        wake()
        touch?.asked = true
        checking = true
        checkingLevel = holdAt
        val number = ++opening
        unlocking = scope.launch {
            try {
                val allowed = unlock()
                if (allowed) snapshotFlow { ready }.first { it }
                if (number != opening) return@launch
                checking = false
                if (allowed) crack(number) else knock()
            } finally {
                // An unlock that throws must not leave the stone asking for ever.
                if (number == opening) {
                    checking = false
                    wake()
                }
            }
        }
    }

    private fun crack(number: Int) {
        opened = true
        unlocked = true
        shortSteps = 2
        touch?.let { it.catching = it.kind == GeodeGesture.Spread && it.fromShut }
        age = 0f
        sound(GeodeSound.Crack)
        emit(GeodeEvent.Haptic)
        say(GeodeLine.Opened)
        if (photosReady) return
        if (!drawsAtlas) {
            photosReady = true
            return
        }
        loading = scope.launch {
            val loaded = decoding.withLock { loadPhotos() }
            if (number == opening) {
                photos = loaded
                photosReady = loaded != null
                wake()
            }
        }
    }

    fun close() {
        putBack()
        if (checking) stopOpening()
        if (!opened) return
        opened = false
        backLevel = null
        opening++
        loading?.cancel()
        sound(GeodeSound.Shut)
        say(GeodeLine.Closed)
        wake()
    }

    private fun stopOpening() {
        opening++
        unlocking?.cancel()
        checking = false
        wake()
    }

    fun show(crystal: Int) {
        if (!opened || !photosReady || crystal !in 0 until GeodeShape.crystals.size) return
        if (lift > .06f && selected != crystal) return
        if (selected != crystal) {
            lift = 0f
            liftSpeed = 0f
            forgetFull()
        }
        selected = crystal
        lifted = true
        sound(GeodeSound.Lift)
        say(GeodeLine.Photo(crystal))
        wake()
        if (full != null) return
        fetching?.cancel()
        val number = opening
        fetching = scope.launch {
            val loaded = decoding.withLock { loadPhoto(crystal) }
            if (number == opening && selected == crystal) {
                full = loaded
                wake()
            }
        }
    }

    fun putBack() {
        if (!lifted) return
        lifted = false
        sound(GeodeSound.Drop)
        say(GeodeLine.PutBack)
        wake()
    }

    // The system's back gesture, which shuts an open stone as far as it has come.
    fun backProgress(progress: Float) {
        if (!opened || lifted) return
        backLevel = 1f - progress.coerceIn(0f, 1f)
        wake()
    }

    fun backCancelled() {
        backLevel = null
        wake()
    }

    fun backCompleted() {
        backLevel = null
        if (lifted) putBack() else close()
    }

    // Sideways only, from -1 to 1.
    fun tiltTo(sideways: Float) {
        tiltInput = sideways.coerceIn(-1f, 1f)
        if (opened) wake()
    }

    // Turned between tall and wide the stone shuts at once: the two lay it out differently.
    fun stage(wide: Boolean): Boolean {
        val turned = this.wide != null && this.wide != wide
        this.wide = wide
        if (turned) pause()
        return turned
    }

    private fun forgetPhotos() {
        photos = null
        photosReady = false
        photoShare = 0f
        forgetFull()
    }

    private fun forgetFull() {
        full = null
        onForget()
    }

    // Shut at once and forget the photos: the app has left the front.
    fun pause() {
        opening++
        unlocking?.cancel()
        loading?.cancel()
        fetching?.cancel()
        checking = false
        pointers.clear()
        touch = null
        backLevel = null
        opened = false
        lifted = false
        open = 0f
        lift = 0f
        rock = 0f
        openSpeed = 0f
        liftSpeed = 0f
        rockSpeed = 0f
        selected = -1
        unlocked = false
        shortSteps = 0
        forgetPhotos()
        trace = GeodeTrace()
        lightTo = GeodeLight.Rest
        lightNow = GeodeLight.Rest
        light = GeodeLight.Rest
        tilt = 0f
        age = 9f
        moving = false
    }

    private fun sound(sound: GeodeSound) = emit(GeodeEvent.Sound(sound))

    private fun say(line: GeodeLine) = emit(GeodeEvent.Spoken(line))

    private fun wake() {
        moving = true
    }

    fun step(seconds: Float) {
        var left = seconds.coerceIn(0f, LongestStep)
        // The crack's first frames do the most work, and a spring given all their time would jump.
        if (shortSteps > 0 && left > 0f) {
            left = minOf(left, ShortStep)
            shortSteps--
        }
        while (left > 1e-6f) {
            val h = minOf(left, SubStep)
            left -= h
            advance(h)
        }
    }

    private fun advance(h: Float) {
        clock += h
        val touch = touch
        val kind = touch?.kind
        val tracing = kind == GeodeGesture.Trace && !touch.asked && !opened && !checking
        val back = backLevel
        val target: Float
        val stiffness: Float
        when {
            kind == GeodeGesture.Spread && touch.fromShut && !opened -> {
                target =
                    when {
                        checking -> checkingLevel
                        touch.asked -> 0f
                        else -> Crack * smoothStep(.45f, 1f, touch.progress)
                    }
                stiffness = 12f
            }
            kind == GeodeGesture.Push ||
                kind == GeodeGesture.Grab ||
                kind == GeodeGesture.Spread -> {
                target = touch.level
                stiffness = if (touch.catching) 12f else 30f
            }
            back != null -> {
                target = back
                stiffness = 30f
            }
            checking -> {
                target = checkingLevel
                stiffness = 12f
            }
            tracing -> {
                target = Crack * smoothStep(.45f, 1f, touch!!.progress)
                stiffness = 12f
            }
            else -> {
                target = if (opened) 1f else 0f
                stiffness = if (opened) 5.7f else 6.6f
            }
        }
        val was = open
        var settled = true
        if (reducedMotion) {
            open = target
            openSpeed = 0f
        } else {
            val (at, speed) = spring(open, openSpeed, target, stiffness, h)
            open = at.coerceIn(0f, 1.03f)
            openSpeed = speed
            settled = at == target && speed == 0f
        }
        if (touch?.catching == true && abs(open - target) < .02f) touch.catching = false
        if (was > .02f && open <= .02f && !opened && kind != GeodeGesture.Trace) {
            if (clock - shutAt > .4f) {
                shutAt = clock
                sound(GeodeSound.Thud)
                if (!reducedMotion) rockSpeed += .5f
            }
        }
        // Shut tight, the pictures are forgotten until the next unlock.
        if (unlocked && !opened && !checking && kind == null && open == 0f) {
            unlocked = false
            forgetPhotos()
        }
        if (liftStep(h)) settled = false
        if (seamStep(h, touch, tracing)) settled = false
        if (rockStep(h)) settled = false
        if (lightStep(h, kind)) settled = false
        if (photosReady && photoShare < 1f) {
            photoShare = if (reducedMotion) 1f else minOf(1f, photoShare + h / .3f)
            settled = false
        }
        moving = !settled || touch != null || back != null
    }

    // A critically damped spring over h seconds, snapping when it has all but arrived.
    private fun spring(
        x: Float,
        speed: Float,
        target: Float,
        stiffness: Float,
        h: Float,
    ): Pair<Float, Float> {
        val a = x - target
        val e = exp(-stiffness * h)
        val b = speed + stiffness * a
        val at = target + (a + b * h) * e
        val now = (speed - stiffness * b * h) * e
        return if (abs(at - target) < 4e-4f && abs(now) < 4e-3f) target to 0f else at to now
    }

    private fun liftStep(h: Float): Boolean {
        val target = if (lifted) 1f else 0f
        if (reducedMotion) {
            lift = target
            liftSpeed = 0f
        } else {
            val (at, speed) = spring(lift, liftSpeed, target, 6.8f, h)
            lift = at.coerceIn(0f, 1.02f)
            liftSpeed = speed
        }
        if (!lifted && lift == 0f && selected >= 0) {
            selected = -1
            forgetFull()
            fetching?.cancel()
        }
        return lift != target || liftSpeed != 0f
    }

    // The seam's light and the print follow the thumb, and drain when it lets go.
    private fun seamStep(h: Float, touch: Touch?, tracing: Boolean): Boolean {
        val now = trace
        var glow = now.glow
        var print = now.print
        var printGlow = now.printGlow
        if (tracing || checking) {
            val to = if (tracing) touch!!.seam else seamAt
            seamAt += (to - seamAt) * (1f - exp(-h * 26f))
            glow += (1f - glow) * (1f - exp(-h * 14f))
            printGlow += (1f - printGlow) * (1f - exp(-h * 12f))
            print = minOf(1f, maxOf(print + h / .32f, touch?.progress ?: 1f))
            if (glow > .996f) glow = 1f
            if (printGlow > .996f) printGlow = 1f
        } else {
            glow *= exp(-h * if (opened) 2.2f else 7f)
            printGlow *= exp(-h * 7f)
            if (glow < .004f) glow = 0f
            if (printGlow < .004f) {
                printGlow = 0f
                print = 0f
            }
        }
        trace =
            if (glow == 0f && printGlow == 0f && !tracing && !checking) {
                GeodeTrace()
            } else {
                now.copy(
                    from = minOf(seamFrom, seamAt),
                    to = maxOf(seamFrom, seamAt),
                    glow = glow,
                    print = print,
                    printGlow = printGlow,
                )
            }
        // While the unlock is asked the ring only has to come up: then it holds, and nothing moves.
        if (checking) return glow < 1f || printGlow < 1f || print < 1f
        return !tracing && (glow > 0f || printGlow > 0f)
    }

    private fun rockStep(h: Float): Boolean {
        if (reducedMotion) {
            rock = 0f
            rockSpeed = 0f
            return false
        }
        if (rock == 0f && rockSpeed == 0f) return false
        rockSpeed += (-260f * rock - 13f * rockSpeed) * h
        var at = rock + rockSpeed * h * .16f
        if (abs(at) < 3e-4f && abs(rockSpeed) < 4e-3f) {
            at = 0f
            rockSpeed = 0f
        }
        rock = at
        return at != 0f || rockSpeed != 0f
    }

    // The light wanders for a little after opening, then rests.
    private fun lightStep(h: Float, kind: GeodeGesture?): Boolean {
        age += h
        val wandering = opened && !reducedMotion && kind != GeodeGesture.Light && age < WanderEnd
        val drift =
            if (wandering) {
                .20f * smoothStep(0f, 1.2f, age) * (1f - smoothStep(5f, WanderEnd, age))
            } else {
                0f
            }
        val x = lightTo.x + drift * sin(age * .8f)
        val y = lightTo.y + drift * .6f * sin(age * .62f + 1f)
        val k = if (reducedMotion) 1f else 1f - exp(-h * 5.5f)
        var nowX = lightNow.x + (x - lightNow.x) * k
        var nowY = lightNow.y + (y - lightNow.y) * k
        if (abs(x - nowX) + abs(y - nowY) < 2e-4f) {
            nowX = x
            nowY = y
        }
        lightNow = GeodeLight(nowX, nowY)
        val lean = if (opened && !reducedMotion) tiltInput * .8f else 0f
        tilt += (lean - tilt) * (1f - exp(-h * 6f))
        if (abs(lean - tilt) < 1e-4f) tilt = lean
        light = GeodeLight((nowX + tilt).coerceIn(-1.3f, 1.3f), nowY)
        return wandering || nowX != x || nowY != y || tilt != lean
    }
}
