@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Divides a frame at 60, 90 and 120 Hz alike, so a piece is in the same place at each.
private const val Substep = 1f / 360f
private const val WakeEvery = 1f / 120f
private const val LongestFrame = .1f
private const val MostHoles = 3
internal const val DropHeight = .42f

internal object SoapPieces {
    const val Back = 0
    const val Place = 1
    const val Hdr = 2
    const val More = 3
    const val Avatar = 4
    const val FirstName = 5
    const val LastName = 6
    const val Time = 7
    const val TitleFirst = 8
    const val TitleLast = 9
    const val Caption = 10
    const val CaptionWords = 17
    const val Like = 27
    const val Comments = 28
    const val Save = 29
    const val Share = 30
    const val Count = 31

    fun isChip(index: Int) = index <= Avatar || index >= Like

    fun mass(index: Int) =
        when (index) {
            Back,
            More -> 1f
            Place -> .6f
            Hdr -> .45f
            Avatar -> .55f
            TitleFirst -> .5f
            TitleLast -> .45f
            Like -> 1.15f
            Comments -> 1.05f
            Save,
            Share -> .95f
            else -> .3f
        }
}

internal enum class SoapButton(val piece: Int) {
    Back(SoapPieces.Back),
    More(SoapPieces.More),
    Like(SoapPieces.Like),
    Comments(SoapPieces.Comments),
    Save(SoapPieces.Save),
    Share(SoapPieces.Share),
}

internal enum class SoapSound {
    Drop,
    Wash,
    Plip,
}

internal class SoapHole(val x: Float, val y: Float, val reach: Float) {
    var radius = 5f
    var strength = 0f
    var opening = true
    var time = 0f
    var speed = 0f
    val duration = .30f + reach * .00016f
}

internal class FloatingPiece(val index: Int, val mass: Float, val chip: Boolean) {
    var present = false
    var width = 0f
    var height = 0f
    var homeX = 0f
    var homeY = 0f
    var x = 0f
    var y = 0f
    var speedX = 0f
    var speedY = 0f
    var angle = 0f
    var turning = 0f
    var bobX = 0f
    var bobY = 0f
    var dip = 0f
    var dipSpeed = 0f
    var wakeX = 0f
    var wakeY = 0f
    var parked = false
    var leaving = false
    var waiting = false

    val reach
        get() = hypot(width, height) / 2f

    val atHome
        get() = x == homeX && y == homeY && angle == 0f

    private val stiffness = 46f - 24f * min(1f, mass)
    private val spin =
        (if (random(index) < .5f) -1f else 1f) *
            mix(1.4f, 6f, random(index + 50)) *
            (1.35f - mass * .85f)

    fun flee(hole: SoapHole, h: Float) {
        var dx = x - hole.x
        var dy = y - hole.y
        var length = hypot(dx, dy)
        if (length < 3f) {
            val turn = random(index + 7) * 6.283f
            dx = cos(turn)
            dy = sin(turn)
            length = 1f
        }
        val pace = max(hole.reach / hole.duration * .96f, 950f)
        val ease = 1f - exp(-stiffness * h)
        speedX += (dx / length * pace - speedX) * ease
        speedY += (dy / length * pace - speedY) * ease
        turning += (spin - turning) * (1f - exp(-h * 9f))
    }

    fun spring(h: Float, frequency: Float, damping: Float) {
        val arrived =
            abs(x - homeX) < .05f &&
                abs(y - homeY) < .05f &&
                abs(angle) < .001f &&
                hypot(speedX, speedY) < .6f &&
                abs(turning) < .01f
        if (arrived) {
            rest()
            return
        }
        speedX += (frequency * frequency * (homeX - x) - 2f * damping * frequency * speedX) * h
        speedY += (frequency * frequency * (homeY - y) - 2f * damping * frequency * speedY) * h
        turning += (frequency * frequency * -angle - 2f * damping * frequency * turning) * h
    }

    fun rest() {
        x = homeX
        y = homeY
        angle = 0f
        speedX = 0f
        speedY = 0f
        turning = 0f
        wakeX = x
        wakeY = y
    }

    // Returns come from the nearest edge, so the way home is always short.
    fun park(stageWidth: Float, stageHeight: Float) {
        var dx = homeX - stageWidth / 2f
        var dy = (homeY - stageHeight * DropHeight) * 1.25f
        val length = hypot(dx, dy).takeIf { it > 0f } ?: 1f
        dx /= length
        dy /= length
        val margin = reach + 16f
        var distance = 1e9f
        if (dx != 0f)
            distance = min(distance, ((if (dx > 0f) stageWidth + margin else -margin) - homeX) / dx)
        if (dy != 0f)
            distance =
                min(distance, ((if (dy > 0f) stageHeight + margin else -margin) - homeY) / dy)
        x = homeX + dx * distance
        y = homeY + dy * distance
        speedX = 0f
        speedY = 0f
        turning = 0f
        angle = angle.coerceIn(-.7f, .7f)
        wakeX = x
        wakeY = y
        parked = true
    }
}

// By index: these run every frame, where an iterator would be garbage.
private inline fun <T> List<T>.each(action: (T) -> Unit) {
    for (i in indices) action(this[i])
}

private inline fun <T> List<T>.every(test: (T) -> Boolean): Boolean {
    for (i in indices) if (!test(this[i])) return false
    return true
}

private fun random(seed: Int): Float {
    val value = kotlin.math.sin(seed * 91.7 + 13.3) * 43758.545
    return (value - floor(value)).toFloat()
}

private fun mix(from: Float, to: Float, amount: Float) = from + (to - from) * amount

// Inline: on some phones a small function in a hot loop stays interpreted all process long.
internal inline fun soapRamp(from: Float, to: Float, value: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal class SoapSpring {
    var value by mutableFloatStateOf(0f)
        private set

    private var speed = 0f

    fun isAt(goal: Float) = value == goal && speed == 0f

    fun jump(goal: Float) {
        value = goal
        speed = 0f
    }

    fun step(goal: Float, h: Float) {
        if (isAt(goal)) return
        speed += (420f * (goal - value) - 27f * speed) * h
        value += speed * h
        if (abs(value - goal) < .002f && abs(speed) < .03f) jump(goal)
    }
}

internal class SoapDropState {
    val pieces =
        List(SoapPieces.Count) { FloatingPiece(it, SoapPieces.mass(it), SoapPieces.isChip(it)) }

    private val openHoles = ArrayList<SoapHole>(MostHoles + 1)
    val holes: List<SoapHole>
        get() = openHoles

    var water: SoapWater? = null
        private set

    var width = 0f
        private set

    var height = 0f
        private set

    var hidden by mutableStateOf(false)
        private set

    var liked by mutableStateOf(false)
        private set

    var saved by mutableStateOf(false)
        private set

    // Read while drawing, so that a step redraws.
    var frame by mutableIntStateOf(0)
        private set

    // Counts what may have set something moving, for the frame loop to wake on.
    var wake by mutableIntStateOf(0)
        private set

    var pressed: SoapButton? = null
        private set

    var film = 1f
        private set

    var bob = 1f
        private set

    var time = 0f
        private set

    var roll by mutableFloatStateOf(0f)
        private set

    var toggles = 0
        private set

    var flyingAtToggle = 0
        private set

    private val like = SoapSpring()
    private val save = SoapSpring()
    val likeAmount
        get() = like.value

    val saveAmount
        get() = save.value

    var onSound: (SoapSound) -> Unit = {}

    var reducedMotion = false
        set(value) {
            if (field == value) return
            field = value
            settleInPlace()
        }

    private var calm = 0f
    private var sinceWake = 0f
    private var touched: Offset? = null
    private var waiting = false
    private var silent = false

    val pieceAlpha
        get() = if (reducedMotion) soapRamp(0f, 1f, film) else 1f

    val flying
        get() = pieces.count { it.present && !it.parked && !it.atHome }

    // Leaves out the water and the bob, which may still be moving.
    val still: Boolean
        get() {
            if (reducedMotion) return film == filmGoal
            return openHoles.every {
                it.opening && it.radius >= it.reach && it.strength < .002f
            } && pieces.every { !it.present || it.parked || it.atHome }
        }

    val settled: Boolean
        get() =
            still &&
                water?.moving != true &&
                bob == 0f &&
                bobGoal == 0f &&
                pieces.every { it.dip == dipGoal(it) && it.dipSpeed == 0f } &&
                like.isAt(goal(liked)) &&
                save.isAt(goal(saved)) &&
                roll == goal(liked)

    private val filmGoal
        get() = if (hidden) 0f else 1f

    private val bobGoal
        get() = if (reducedMotion || hidden) 0f else 1f - soapRamp(5f, 9f, calm)

    private fun goal(on: Boolean) = if (on) 1f else 0f

    private fun dipGoal(piece: FloatingPiece) =
        if (!reducedMotion && pressed?.piece == piece.index) 1f else 0f

    fun layout(width: Float, height: Float, homes: List<Rect?>) {
        val resized = width != this.width || height != this.height
        this.width = width
        this.height = height
        if (resized) {
            water = SoapWater(width, height)
            refitHoles()
        }
        pieces.forEach { piece ->
            val home = homes.getOrNull(piece.index)
            if (home == null) {
                piece.present = false
                return@forEach
            }
            val offsetX = if (piece.present) piece.x - piece.homeX else 0f
            val offsetY = if (piece.present) piece.y - piece.homeY else 0f
            piece.width = home.width
            piece.height = home.height
            piece.homeX = home.center.x
            piece.homeY = home.center.y
            piece.x = piece.homeX + offsetX
            piece.y = piece.homeY + offsetY
            piece.wakeX = piece.x
            piece.wakeY = piece.y
            if (piece.parked || (!piece.present && hidden && !reducedMotion))
                piece.park(width, height)
            piece.present = true
        }
        redraw()
    }

    private fun refitHoles() {
        openHoles.indices.forEach { i ->
            val old = openHoles[i]
            val x = old.x.coerceIn(0f, width)
            val y = old.y.coerceIn(0f, height)
            openHoles[i] =
                SoapHole(x, y, cover(x, y)).also {
                    it.radius = if (old.radius >= old.reach) it.reach else min(old.radius, it.reach)
                    it.strength = old.strength
                    it.opening = old.opening
                    it.time = old.time
                    it.speed = old.speed
                }
        }
    }

    private fun settleInPlace() {
        openHoles.clear()
        water?.calm()
        // With motion on, the holes clear the film and its own amount stays full.
        film = if (reducedMotion) filmGoal else 1f
        bob = 0f
        pieces.forEach {
            it.rest()
            it.bobX = 0f
            it.bobY = 0f
            it.dip = 0f
            it.dipSpeed = 0f
            it.parked = false
            it.leaving = false
            it.waiting = false
        }
        if (hidden && !reducedMotion) {
            pieces.forEach { if (it.present) it.park(width, height) }
            openHoles += fullHole(width / 2f, height * DropHeight)
        }
        redraw()
    }

    fun toggle(x: Float, y: Float, silently: Boolean = false) {
        val atX = x.coerceIn(0f, width)
        val atY = y.coerceIn(0f, height)
        flyingAtToggle = flying
        toggles++
        hidden = !hidden
        calm = 0f
        silent = silently
        if (!reducedMotion) {
            if (hidden) drop(atX, atY) else wash(atX, atY)
            if (!silent) onSound(if (hidden) SoapSound.Drop else SoapSound.Wash)
        }
        wake++
    }

    // A keyboard or a screen reader has no point to touch.
    fun toggleAtMiddle() = toggle(width / 2f, height * DropHeight)

    // The soap starts as the finger lands, so [cancel] takes it back if the system claims the
    // gesture.
    fun touch(x: Float, y: Float) {
        waiting = false
        toggle(x, y)
        touched = Offset(x, y)
    }

    // A touch at the screen's edge may be the start of a back swipe, so it drops its soap only once
    // the finger lifts.
    fun waitForLift() {
        waiting = true
    }

    fun lift(x: Float, y: Float) {
        if (waiting) toggle(x, y)
        waiting = false
        touched = null
    }

    // [silently] also keeps quiet about the last hole closing.
    fun cancel(silently: Boolean = false) {
        release()
        waiting = false
        val point = touched ?: return
        touched = null
        toggle(point.x, point.y, silently)
    }

    private fun drop(x: Float, y: Float) {
        if (openHoles.size >= MostHoles) openHoles.removeAt(0)
        openHoles += SoapHole(x, y, cover(x, y))
        water?.splat(x, y, 9f, -.9f)
        pieces.forEach {
            it.leaving = false
            it.waiting = false
        }
    }

    private fun wash(x: Float, y: Float) {
        // A fully open hole has no edge in sight, so it can close on the new touch.
        if (openHoles.all { it.radius >= it.reach }) {
            openHoles.clear()
            openHoles += fullHole(x, y)
        }
        openHoles.forEach {
            it.opening = false
            it.speed = 0f
        }
        pieces.forEach {
            it.leaving = false
            it.waiting = it.parked
            if (it.parked) it.park(width, height)
        }
    }

    private fun fullHole(x: Float, y: Float) =
        SoapHole(x, y, cover(x, y)).also { it.radius = it.reach }

    private fun cover(x: Float, y: Float) = hypot(max(x, width - x), max(y, height - y)) + 70f

    fun press(button: SoapButton) {
        waiting = false
        calm = 0f
        pressed = button
        pushWater(button, -.8f)
        wake++
    }

    fun release() {
        val button = pressed ?: return
        pressed = null
        pushWater(button, .6f)
        wake++
    }

    private fun pushWater(button: SoapButton, amount: Float) {
        if (reducedMotion) return
        val piece = pieces[button.piece]
        water?.splat(piece.x, piece.y, 17f, amount)
    }

    fun toggleLike() {
        liked = !liked
        wake++
    }

    fun toggleSave() {
        saved = !saved
        wake++
    }

    fun advance(seconds: Float) {
        var left = seconds.coerceIn(0f, LongestFrame)
        val moved = left > 1e-6f
        while (left > 1e-6f) {
            val h = min(left, Substep)
            left -= h
            step(h, left)
        }
        if (moved && !reducedMotion) rock()
        redraw()
    }

    private fun redraw() {
        frame++
    }

    private fun step(h: Float, after: Float) {
        time += h
        calm += h
        if (reducedMotion) {
            film = (film + (filmGoal - film).coerceIn(-h / .2f, h / .2f)).coerceIn(0f, 1f)
        } else {
            water?.advance(h, hidden, after)
            stepHoles(h)
        }
        val goal = bobGoal
        bob = if (abs(goal - bob) <= h / .6f) goal else bob + if (goal > bob) h / .6f else -h / .6f
        pieces.each { if (it.present) stepPiece(it, h) }
        sinceWake += h
        if (sinceWake >= WakeEvery - 1e-5f) {
            sinceWake = 0f
            if (!reducedMotion) pieces.each { if (it.present) wake(it) }
        }
        stepMarks(h)
    }

    private fun stepHoles(h: Float) {
        openHoles.each {
            if (it.opening) {
                it.time += h
                it.radius =
                    max(it.radius, min(it.reach, 5f + it.reach * (it.time / it.duration).pow(.9f)))
            } else {
                it.speed = min(it.speed + h * 5200f, 240f + it.radius * 3.9f)
                it.radius -= it.speed * h
                if (it.radius <= 0f) {
                    it.radius = 0f
                    water?.splat(it.x, it.y, 11f, .5f)
                }
            }
            val strength =
                if (it.opening) {
                    1f - soapRamp(.86f, 1f, it.radius / it.reach)
                } else {
                    soapRamp(0f, 46f, it.radius) * .8f
                }
            it.strength += (strength - it.strength) * (1f - exp(-h * 30f))
        }
        val closed = openHoles.removeAll { it.radius <= 0f } && openHoles.isEmpty()
        if (closed && !hidden && !silent) onSound(SoapSound.Plip)
    }

    private fun rock() {
        pieces.each { piece ->
            if (!piece.present) return@each
            val amount = bob * if (piece.chip) 1f else .6f
            val phase = piece.homeX * .009f + piece.homeY * .013f
            piece.bobX = amount * .7f * sin(time * 1.05f + phase)
            piece.bobY = amount * 1.2f * sin(time * 1.32f + phase * 1.3f)
        }
    }

    private fun stepPiece(piece: FloatingPiece, h: Float) {
        if (!reducedMotion) move(piece, h)
        val dip = dipGoal(piece)
        if (piece.dip != dip || piece.dipSpeed != 0f) {
            piece.dipSpeed += (520f * (dip - piece.dip) - 30f * piece.dipSpeed) * h
            piece.dip += piece.dipSpeed * h
            if (abs(piece.dip - dip) < .002f && abs(piece.dipSpeed) < .02f) {
                piece.dip = dip
                piece.dipSpeed = 0f
            }
        }
    }

    private fun move(piece: FloatingPiece, h: Float) {
        if (hidden && !piece.parked) {
            scatter(piece, h)
        } else if (!hidden) {
            if (piece.waiting) {
                val hole = openHoles.firstOrNull()
                if (
                    hole == null ||
                        hole.radius < hypot(piece.homeX - hole.x, piece.homeY - hole.y) + 120f
                ) {
                    piece.waiting = false
                    piece.parked = false
                }
            }
            if (!piece.waiting) {
                piece.parked = false
                piece.spring(h, 13.5f - 3.5f * min(1f, piece.mass), .8f)
            }
        }
        if (!piece.parked) {
            piece.x += piece.speedX * h
            piece.y += piece.speedY * h
            piece.angle += piece.turning * h
        }
    }

    private fun scatter(piece: FloatingPiece, h: Float) {
        var closest: SoapHole? = null
        var gap = 1e9f
        openHoles.each {
            if (!it.opening) return@each
            val distance = hypot(piece.x - it.x, piece.y - it.y) - it.radius
            if (distance < gap) {
                gap = distance
                closest = it
            }
        }
        val hole = closest
        if (hole != null && gap < min(18f, piece.height * .5f)) piece.leaving = true
        if (hole == null || !piece.leaving) {
            piece.spring(h, 12f, .8f)
            return
        }
        piece.flee(hole, h)
        val margin = piece.reach + 10f
        if (
            piece.x < -margin ||
                piece.x > width + margin ||
                piece.y < -margin ||
                piece.y > height + margin
        ) {
            piece.parked = true
            piece.speedX = 0f
            piece.speedY = 0f
            piece.turning = 0f
        }
    }

    private fun wake(piece: FloatingPiece) {
        val fromX = piece.wakeX
        val fromY = piece.wakeY
        piece.wakeX = piece.x
        piece.wakeY = piece.y
        val moved = hypot(piece.x - fromX, piece.y - fromY)
        if (moved <= .25f) return
        val radius = (piece.height * .42f).coerceIn(6f, 17f)
        val amount = (.22f + .42f * min(1.1f, piece.mass)) * min(1f, moved / 5f)
        water?.splat(piece.x, piece.y, radius, amount)
        water?.splat(
            fromX - (piece.x - fromX) * .6f,
            fromY - (piece.y - fromY) * .6f,
            radius,
            -amount,
        )
    }

    private fun stepMarks(h: Float) {
        if (reducedMotion) {
            like.jump(goal(liked))
            save.jump(goal(saved))
            roll = goal(liked)
            return
        }
        like.step(goal(liked), h)
        save.step(goal(saved), h)
        val count = goal(liked)
        roll = if (liked) min(count, roll + h / .3f) else max(count, roll - h / .3f)
    }
}
