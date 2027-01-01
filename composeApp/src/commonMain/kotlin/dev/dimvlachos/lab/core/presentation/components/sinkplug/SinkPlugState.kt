package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextRange
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val Longest = 1f / 120f
private const val OutSeconds = .86f
private const val InSeconds = .86f
private const val PlugStiffness = 21f
private const val LetterStiffness = 24f
private const val PullsOut = 7f
private const val GoesIn = 4f
private const val Away = 12f
private const val Slop = 5f
private const val TapTravel = 12f
private const val NearDrain = 17f
private const val DropSeconds = .2f
private const val FadeSeconds = .26f
private const val HintSeconds = .16f
internal const val RingSeconds = .5f

// The widest single letter reaches about this far from its middle at the largest text size.
private const val LetterReach = 15f

// Whether one of the two is the other with a run of characters put in. A Hangul syllable takes in
// each new letter as another character altogether, so any two of those count.
private fun sameGrown(a: String, b: String): Boolean {
    val short = if (a.length < b.length) a else b
    val long = if (a.length < b.length) b else a
    if (short.isEmpty()) return false
    val head = short.commonPrefixWith(long).length
    val tail = short.commonSuffixWith(long).length
    return head + tail >= short.length || hangul(a[0]) && hangul(b[0])
}

private fun hangul(character: Char): Boolean =
    when (character.code) {
        in 0x1100..0x11FF,
        in 0x3130..0x318F,
        in 0xA960..0xA97F,
        in 0xAC00..0xD7FF -> true
        else -> false
    }

internal class Piece(val text: String, val start: Int, val end: Int, val rtl: Boolean = false)

internal class Floating(var piece: Piece, var home: Offset, var drop: Float, var delay: Float) {
    var x = home.x
    var speed = 0f
    var batch: Batch? = null
    var flies = true
    var gone = 0f
    var seed = 0
    var spare = 0f

    // Where it last was on its path, for the wake it leaves.
    var atX = Float.NaN
    var atY = Float.NaN
}

internal class Batch(
    val letters: List<Floating>,
    val text: String,
    var selection: TextRange,
    var fieldScroll: Int,
    var q: Float,
    var returning: Boolean,
) {
    var speed = 0f
    var scroll = 0f
    var scrollSpeed = 0f

    // Below 0 when some letter was already part way down as the batch was made.
    val floor = min(0f, letters.minOfOrNull { it.delay } ?: 0f)
}

internal enum class PlugPlace {
    Seated,
    Held,
    Parked,
    Hovering,
}

internal enum class SinkPlugSound {
    Pop,
    Seat,
    Drop,
    Gurgle,
}

internal sealed interface SinkPlugNews {
    data object Emptied : SinkPlugNews

    data class Cleared(val text: String) : SinkPlugNews

    data class Back(val text: String) : SinkPlugNews
}

internal interface SinkPlugText {
    val text: String
    val selection: TextRange
    val scroll: Int

    fun clear()

    fun restore(text: String, selection: TextRange, scroll: Int)
}

private class Press(val id: Long, val x: Float, val y: Float, val atDrain: Boolean)

private class Drag(
    var x: Float,
    var y: Float,
    var offsetX: Float,
    var offsetY: Float,
    // Has been far enough from the drain that coming back to it puts the plug in.
    var left: Boolean,
    // Has been at the drain, so that moving off it pulls the plug.
    var pulls: Boolean,
)

@Stable
internal class SinkPlugState(
    private val field: SinkPlugText,
    private val onSound: (SinkPlugSound) -> Unit = {},
) {
    var geometry = SinkPlugGeometry(0f)
        private set

    var waves = SinkPlugWaves(0f)
        private set

    var reducedMotion = false

    var scroll = 0f

    var letters: List<Floating> = emptyList()
        private set

    val dying = mutableListOf<Floating>()
    val batches = mutableListOf<Batch>()
    val outgrown = mutableListOf<Piece>()

    // The water: 0 full, 1 dry.
    var level = 0f
        private set

    var whirl = 0f
        private set

    var spin = 0f
        private set

    var film = 0f
        private set

    // The clock of the drifting light, which slows to a stop once nothing has happened for a while.
    var time = 0f
        private set

    var plug = Offset.Zero
        private set

    var lift = 0f
        private set

    var place = PlugPlace.Seated
        private set

    var ringAt = Offset.Zero
        private set

    var ringAge = RingSeconds
        private set

    var picture by mutableIntStateOf(0)
        private set

    var news by mutableStateOf<SinkPlugNews?>(null)
        private set

    var laid = false
        private set

    var hint = 0f
        private set

    // The plug is pulled and the text cleared. Typing puts it back, though the plug itself waits.
    var pulled by mutableStateOf(false)
        private set

    private var remembered by mutableStateOf<Batch?>(null)

    val rememberedText: String?
        get() = remembered?.text

    val canBringBack: Boolean
        get() = remembered != null

    val settled: Boolean
        get() = calm == 0f && wantedCalm() == 0f && !busy()

    private var levelSpeed = 0f

    val flow: Float
        get() = abs(levelSpeed)

    private var calm = 1f
    private var idle = 0f
    private var waveTime = 0f
    private var seeds = 0
    private var speedX = 0f
    private var speedY = 0f
    private var overDrain = false
    private var press: Press? = null
    private var drag: Drag? = null
    private val point = PathPoint()

    fun resize(width: Float) {
        if (width == geometry.width) return
        geometry = SinkPlugGeometry(width)
        waves = SinkPlugWaves(width)
        if (drag == null) seat(targetX(), targetY())
        changed()
    }

    // [x] holds the pieces' middles. [quiet] ones are there already rather than dropping in.
    fun sync(
        pieces: List<Piece>,
        x: FloatArray,
        quiet: Boolean = false,
        wide: FloatArray? = null,
    ) {
        laid = true
        if (quiet && pieces.isEmpty() && batches.isEmpty()) hint = 1f
        val old = letters
        var head = 0
        while (head < old.size && head < pieces.size && old[head].piece.text == pieces[head].text) {
            head++
        }
        var tail = 0
        while (
            tail < old.size - head &&
                tail < pieces.size - head &&
                old[old.size - 1 - tail].piece.text == pieces[pieces.size - 1 - tail].text
        ) {
            tail++
        }
        val grown =
            if (head < old.size - tail && head < pieces.size - tail) {
                old[head].takeIf { sameGrown(it.piece.text, pieces[head].text) }
            } else {
                null
            }
        val kept = if (grown == null) 0 else 1
        val written = grown != null && longer(pieces[head].text, grown.piece.text)
        var moved = old.size != pieces.size
        val next =
            List(pieces.size) { i ->
                val home = Offset(x[i], 0f)
                val same =
                    when {
                        i < head -> old[i]
                        i >= pieces.size - tail -> old[old.size - pieces.size + i]
                        i == head -> grown
                        else -> null
                    }
                val letter =
                    if (same != null) {
                        if (same === grown || same.piece.rtl != pieces[i].rtl) {
                            outgrown += same.piece
                            moved = true
                        }
                        // The new part of a word is there at once, and the old part stays put.
                        if (same === grown) same.x += home.x - same.home.x
                        if (same.home != home) moved = true
                        same.piece = pieces[i]
                        same.home = home
                        if (reducedMotion) same.x = home.x
                        same
                    } else {
                        moved = true
                        val wait = if (quiet || reducedMotion) 1f else -min((i - head) * .25f, 2f)
                        Floating(pieces[i], home, drop = wait, delay = 0f).also {
                            it.seed = ++seeds
                        }
                    }
                if (wide != null) letter.spare = max(wide[i] / 2f - LetterReach, 0f)
                letter
            }
        if (!moved) return
        for (i in head + kept until old.size - tail) {
            if (!reducedMotion && level < .999f) dying += old[i]
        }
        val added = pieces.size - head - tail - kept
        letters = next
        if (added > 0 && pulled) typedIntoTheOpenDrain()
        if (!quiet && (added > 0 || written)) onSound(SinkPlugSound.Drop)
        wake()
    }

    // A Hangul syllable with another letter in it is a later character of the same length.
    private fun longer(text: String, than: String): Boolean =
        if (text.length == than.length) text > than else text.length > than.length

    fun toggle() {
        if (pulled) bringBack() else clear()
    }

    fun clear() {
        if (pulled) return
        val text = field.text
        val selection = field.selection
        val batch = if (text.isEmpty() && letters.isEmpty()) null else leaving(text, selection)
        pulled = true
        remembered = batch
        if (batch != null && batch !in batches) batches += batch
        letters = emptyList()
        if (drag == null) {
            place = PlugPlace.Parked
            overDrain = false
        }
        field.clear()
        news = if (text.isEmpty()) SinkPlugNews.Emptied else SinkPlugNews.Cleared(text)
        onSound(SinkPlugSound.Pop)
        if (!reducedMotion) waves.poke(geometry.drainX, geometry.drainY, 7f, -.3f)
        wake()
        if (reducedMotion) snap()
    }

    fun bringBack() {
        if (!pulled) return
        pulled = false
        val batch = remembered
        remembered = null
        news = batch?.text?.takeIf { it.isNotEmpty() }?.let(SinkPlugNews::Back)
        if (batch != null) {
            batch.returning = true
            letters = batch.letters.toList()
            field.restore(batch.text, batch.selection, batch.fieldScroll)
        }
        if (drag == null) release(overDrain = false)
        wake()
        if (reducedMotion) snap()
    }

    fun down(x: Float, y: Float, id: Long): Boolean {
        if (press != null) return false
        press = Press(id, x, y, atDrain())
        wake()
        return true
    }

    fun move(x: Float, y: Float, id: Long) {
        val press = press?.takeIf { it.id == id } ?: return
        if (drag == null && hypot(x - press.x, y - press.y) > Slop) {
            drag =
                Drag(
                    x,
                    y,
                    offsetX = plug.x - x,
                    offsetY = plug.y - y,
                    left = !press.atDrain,
                    pulls = press.atDrain,
                )
            place = PlugPlace.Held
            overDrain = false
        }
        drag?.let {
            it.x = x
            it.y = y
        }
        wake()
    }

    fun up(x: Float, y: Float, id: Long) {
        val press = press?.takeIf { it.id == id } ?: return
        val drag = drag
        this.press = null
        this.drag = null
        wake()
        if (drag == null) {
            toggle()
            return
        }
        // A few fast samples may end before the plug has caught up, so the finger's travel decides.
        val back = hypot(x - press.x, y - press.y) < TapTravel
        val onDrain = hypot(x - geometry.drainX, y - geometry.drainY) < NearDrain
        var pushedIn = false
        if (press.atDrain) {
            if (!pulled && !back && !drag.left) clear() else if (pulled && back) bringBack()
        } else if (pulled && (onDrain || press.x - x > TapTravel && abs(y - press.y) < 22f)) {
            bringBack()
            pushedIn = true
        }
        release(overDrain = !pulled && (pushedIn || onDrain || nearDrain()))
        if (reducedMotion) snap()
    }

    // A drag given up: the plug goes where the value says, and the value stays.
    fun cancel() {
        press = null
        if (drag == null) return
        drag = null
        release(overDrain = !pulled && nearDrain())
        wake()
        if (reducedMotion) snap()
    }

    fun wake() {
        idle = 0f
        changed()
    }

    fun step(seconds: Float) {
        var left = seconds.coerceIn(0f, .1f)
        while (left > 1e-6f) {
            val h = min(left, Longest)
            substep(h)
            left -= h
        }
        changed()
    }

    fun pose(letter: Floating, into: LetterPose) {
        val progress = progressOf(letter)
        geometry.letterPath(
            geometry.textStart + letter.x - scrollOf(letter),
            geometry.drainY,
            progress,
            point,
        )
        geometry.poseLetter(
            point,
            progress,
            letter.drop,
            letter.gone,
            time,
            letter.seed,
            wave = waves.heightAt(point.x, point.y),
            slope = waves.slopeAt(point.x, point.y),
            still = reducedMotion,
            into = into,
            spare = letter.spare,
        )
        if (letter.batch != null && !letter.flies) {
            into.alpha = 0f
            into.shadow = 0f
        }
    }

    // Those of a clearing that is coming back are the field's letters again.
    inline fun forEachLetter(draw: (Floating) -> Unit) {
        for (i in letters.indices) draw(letters[i])
        for (i in dying.indices) draw(dying[i])
        for (i in batches.indices) {
            val batch = batches[i]
            if (batch.returning) continue
            for (k in batch.letters.indices) draw(batch.letters[k])
        }
    }

    inline fun everyLetter(each: (Floating) -> Unit) {
        for (i in letters.indices) each(letters[i])
        for (i in dying.indices) each(dying[i])
        for (i in batches.indices) {
            for (k in batches[i].letters.indices) each(batches[i].letters[k])
        }
    }

    private fun wantedCalm(): Float = if (reducedMotion || level >= 1f) 0f else smooth(9f, 6f, idle)

    private fun changed() {
        picture++
    }

    private fun scrollOf(letter: Floating): Float = letter.batch?.scroll ?: scroll

    fun progressOf(letter: Floating): Float = letterProgress(letter.batch?.q ?: 0f, letter.delay)

    private fun leaving(text: String, selection: TextRange): Batch {
        val back = letters.firstOrNull()?.batch
        if (back != null && letters == back.letters && text == back.text) {
            back.returning = false
            back.selection = selection
            back.fieldScroll = field.scroll
            return back
        }
        // Nearest the drain goes first. A letter part way back keeps its place on its path.
        val inView = letters.filter { it.batch != null && it.flies || inView(it) }
        val stagger = if (inView.size > 1) min(Spread, (inView.size - 1) * .055f) else 0f
        val order = inView.sortedByDescending { it.home.x }
        for (letter in letters) {
            val from = letter.batch
            if (from != null) {
                letter.delay -= from.q
                letter.x += scroll - from.scroll
            } else {
                val rank = order.indexOf(letter)
                letter.flies = rank >= 0
                letter.delay = if (rank > 0) rank * stagger / (order.size - 1) else 0f
            }
        }
        val batch = Batch(letters, text, selection, field.scroll, q = 0f, returning = false)
        batch.scroll = scroll
        for (letter in letters) letter.batch = batch
        batches.removeAll { old -> old.returning && old.letters.none { it.batch === old } }
        return batch
    }

    private fun inView(letter: Floating): Boolean {
        val x = geometry.textStart + letter.home.x - scroll
        return x + letter.spare > 13f &&
            x - letter.spare < geometry.textStart + geometry.textWidth + 8f
    }

    // Something new was written while the plug was out: the water turns round at once, and the old
    // letters finish going down.
    private fun typedIntoTheOpenDrain() {
        pulled = false
        news = null
        remembered?.let { if (it.q >= 1f) batches.remove(it) }
        remembered = null
        if (drag == null) release(overDrain = false)
        if (reducedMotion) snap()
    }

    private fun atDrain(): Boolean =
        place == PlugPlace.Seated || place == PlugPlace.Hovering && overDrain

    private fun nearDrain(): Boolean =
        hypot(plug.x - geometry.drainX, plug.y - geometry.drainY) < NearDrain

    private fun release(overDrain: Boolean) {
        this.overDrain = overDrain
        place = if (pulled) PlugPlace.Parked else PlugPlace.Hovering
        seatIfReady()
    }

    // The plug goes in last: after every letter is out of the drain and the basin is full.
    private fun seatIfReady() {
        if (pulled || place != PlugPlace.Hovering || batches.isNotEmpty() || level > 0f) return
        place = PlugPlace.Seated
        overDrain = false
        onSound(SinkPlugSound.Seat)
    }

    private fun targetX(): Float =
        if (place == PlugPlace.Seated || overDrain) geometry.drainX else geometry.parkX

    private fun targetY(): Float =
        if (place == PlugPlace.Seated || overDrain) geometry.drainY else geometry.parkY

    private fun seat(x: Float, y: Float) {
        plug = Offset(x, y)
        speedX = 0f
        speedY = 0f
    }

    private fun snap() {
        level = if (pulled) 1f else 0f
        levelSpeed = 0f
        var i = 0
        while (i < batches.size) {
            val batch = batches[i]
            if (!batch.returning) {
                batch.q = 1f
                batch.speed = 0f
            }
            if (batch.returning || batch !== remembered) {
                if (batch.returning) land(batch)
                batches.removeAt(i)
            } else {
                i++
            }
        }
        dying.clear()
        whirl = 0f
        spin = 0f
        film = level
        hint = wantedHint()
        waves.still()
        ringAge = RingSeconds
        if (drag == null) {
            seatIfReady()
            seat(targetX(), targetY())
            lift = 0f
        }
        changed()
    }

    private fun land(batch: Batch) {
        for (letter in batch.letters) {
            if (letter.batch !== batch) continue
            letter.x += scroll - batch.scroll
            letter.batch = null
            letter.delay = 0f
            letter.flies = true
        }
    }

    private fun substep(h: Float) {
        time += h * calm
        movePlug(h)
        val far = hypot(plug.x - geometry.drainX, plug.y - geometry.drainY)
        // The wider the drain is open, the faster it runs.
        val open =
            if (place == PlugPlace.Hovering && overDrain) 1f
            else ((far - 3f) / 11f).coerceIn(.15f, 1f)
        moveBatches(h, open)
        moveWater(h, open)
        moveLetters(h)
        moveWaves(h)
        hint += (wantedHint() - hint).coerceIn(-h / HintSeconds, h / HintSeconds)
        if (reducedMotion) {
            snap()
        } else {
            seatIfReady()
        }
        if (busy()) idle = 0f else idle += h
        val wanted = wantedCalm()
        calm += (wanted - calm) * (1f - exp(-h * 3f))
        if (wanted == 0f && (reducedMotion || calm < .004f)) calm = 0f
    }

    private fun movePlug(h: Float) {
        val drag = drag
        val fromX = plug.x
        val fromY = plug.y
        if (drag != null) {
            var x = drag.x + drag.offsetX
            var y = drag.y + drag.offsetY
            val cx = x - geometry.anchorX
            val cy = y - geometry.anchorY
            val length = hypot(cx, cy)
            val most = ChainLength - 2f
            if (length > most) {
                val k = (most + 7f * (1f - exp(-(length - most) / 40f))) / length
                x = geometry.anchorX + cx * k
                y = geometry.anchorY + cy * k
            }
            val settle = exp(-h * 9f)
            drag.offsetX *= settle
            drag.offsetY *= settle
            val k = 1f - exp(-h * 45f)
            plug = Offset(fromX + (x - fromX) * k, fromY + (y - fromY) * k)
            speedX = (plug.x - fromX) / h
            speedY = (plug.y - fromY) / h
            val far = hypot(plug.x - geometry.drainX, plug.y - geometry.drainY)
            if (!pulled && drag.pulls && far > PullsOut) {
                drag.pulls = false
                clear()
            } else if (pulled && far < GoesIn && drag.left) {
                drag.left = false
                bringBack()
            }
            if (far > Away) drag.left = true
            if (far < GoesIn) drag.pulls = true
        } else {
            val x = targetX()
            val y = targetY()
            val w = PlugStiffness
            if (!reducedMotion) {
                speedX += (w * w * (x - fromX) - 1.64f * w * speedX) * h
                speedY += (w * w * (y - fromY) - 1.64f * w * speedY) * h
                plug = Offset(fromX + speedX * h, fromY + speedY * h)
            }
            val there = hypot(x - plug.x, y - plug.y) < .05f && hypot(speedX, speedY) < 2f
            if (reducedMotion || there) seat(x, y)
        }
        val fromDrain = hypot(plug.x - geometry.drainX, plug.y - geometry.drainY)
        val fromPark = hypot(plug.x - geometry.parkX, plug.y - geometry.parkY)
        val height =
            when {
                this.drag != null -> if (fromDrain > 2f) .9f else 0f
                place == PlugPlace.Hovering && overDrain -> .9f
                else -> (min(fromDrain, fromPark) / 11f).coerceIn(0f, 1f)
            }
        lift += (height - lift) * (1f - exp(-h * 26f))
        if (lift < .002f && height == 0f) lift = 0f
    }

    private fun moveBatches(h: Float, open: Float) {
        var i = 0
        while (i < batches.size) {
            val batch = batches[i]
            val returning = batch.returning
            val wanted =
                when {
                    returning && batch.q > batch.floor -> -refill(batch.q - batch.floor)
                    !returning && batch.q < 1f -> open / OutSeconds
                    else -> 0f
                }
            batch.speed += (wanted - batch.speed) * (1f - exp(-h * if (returning) 15f else 30f))
            batch.q = (batch.q + batch.speed * h).coerceIn(batch.floor, 1f)
            if (batch.q == if (returning) batch.floor else 1f) batch.speed = 0f
            if (returning) {
                val w = LetterStiffness
                batch.scrollSpeed +=
                    (w * w * (scroll - batch.scroll) - 2f * w * batch.scrollSpeed) * h
                batch.scroll += batch.scrollSpeed * h
            }
            val landed = returning && batch.q == batch.floor
            if (landed) land(batch)
            if (landed || !returning && batch.q >= 1f && batch !== remembered) {
                batches.removeAt(i)
            } else {
                i++
            }
        }
    }

    // The words show once nothing is written and no letter still floats over them.
    private fun wantedHint(): Float {
        if (letters.isNotEmpty()) return 0f
        for (i in batches.indices) {
            val batch = batches[i]
            if (batch.returning) continue
            for (k in batch.letters.indices) {
                val letter = batch.letters[k]
                if (letter.flies && progressOf(letter) < .5f) return 0f
            }
        }
        return 1f
    }

    private fun refill(left: Float): Float = (.22f + .78f * smooth(0f, .22f, left)) / InSeconds

    private fun moveWater(h: Float, open: Float) {
        val end = if (pulled) 1f else 0f
        val wanted =
            when {
                pulled -> if (level < 1f) open / OutSeconds else 0f
                level > 0f -> -refill(level)
                else -> 0f
            }
        levelSpeed += (wanted - levelSpeed) * (1f - exp(-h * if (pulled) 30f else 15f))
        val was = level
        level = (level + levelSpeed * h).coerceIn(0f, 1f)
        if (level == end) {
            levelSpeed = 0f
            if (was != level && level == 1f) onSound(SinkPlugSound.Gurgle)
        }

        val swirl =
            when {
                !pulled -> -.55f * smooth(0f, .25f, level) * smooth(1f, .9f, level)
                level >= 1f -> 0f
                else -> smooth(-.02f, .16f, level) * open
            }
        whirl += (swirl - whirl) * (1f - exp(-h * 15f))
        if (abs(whirl) < .002f && swirl == 0f) whirl = 0f
        spin = if (whirl == 0f) 0f else spin + h * whirl * (13f + 9f * smooth(.6f, 1f, level))
        film = (film + if (level > .5f) h * 4f else -h * 3f).coerceIn(0f, 1f)
    }

    private fun moveLetters(h: Float) {
        forEachLetter { moveLetter(it, h) }
        var i = 0
        while (i < dying.size) {
            val letter = dying[i]
            letter.gone = min(1f, letter.gone + h / FadeSeconds)
            if (letter.gone >= 1f) dying.removeAt(i) else i++
        }
    }

    private fun moveLetter(letter: Floating, h: Float) {
        val w = LetterStiffness
        letter.speed += (w * w * (letter.home.x - letter.x) - 2f * w * letter.speed) * h
        letter.x += letter.speed * h
        if (reducedMotion || abs(letter.home.x - letter.x) + abs(letter.speed) * .05f < .03f) {
            letter.x = letter.home.x
            letter.speed = 0f
        }
        if (letter.drop < 1f) {
            val was = letter.drop
            letter.drop = min(1f, letter.drop + h / DropSeconds)
            if (was < .85f && letter.drop >= .85f && level < .6f) {
                val at = geometry.textStart + letter.home.x - scrollOf(letter)
                waves.poke(at, geometry.drainY + 2f, 4.5f, -.34f)
                ringAt = Offset(at, geometry.drainY + 2f)
                ringAge = 0f
            }
        }
        if (reducedMotion || letter.batch != null && !letter.flies) return
        val progress = progressOf(letter)
        geometry.letterPath(
            geometry.textStart + letter.x - scrollOf(letter),
            geometry.drainY,
            progress,
            point,
        )
        val travelled = hypot(point.x - letter.atX, point.y - letter.atY)
        if (progress > 0f && progress < .9f && travelled > .2f) {
            waves.poke(point.x, point.y, 3.5f, -.011f * min(travelled, 5f))
        }
        letter.atX = point.x
        letter.atY = point.y
    }

    private fun moveWaves(h: Float) {
        if (ringAge < RingSeconds) ringAge = min(RingSeconds, ringAge + h)
        if (reducedMotion) return
        if (!pulled && level > .04f && level < .97f) {
            waves.poke(
                geometry.drainX + sin(time * 31f) * 7f,
                geometry.drainY + cos(time * 23f) * 6f,
                4f,
                .035f,
            )
        }
        if (drag != null) {
            val speed = min(hypot(speedX, speedY), 260f)
            waves.poke(plug.x, plug.y, 4f, -.0022f * speed / 60f * (1f - level))
        }
        waveTime += h
        while (waveTime >= Longest) {
            waveTime -= Longest
            waves.step()
        }
    }

    private fun busy(): Boolean {
        if (drag != null || waves.active || dying.isNotEmpty() || ringAge < RingSeconds) return true
        if (level != if (pulled) 1f else 0f) return true
        if (!pulled && place != PlugPlace.Seated) return true
        if (whirl != 0f || speedX != 0f || speedY != 0f) return true
        if (hint != wantedHint()) return true
        if (lift != 0f && !(place == PlugPlace.Hovering && overDrain)) return true
        for (i in batches.indices) if (batches[i].returning || batches[i].q < 1f) return true
        for (i in letters.indices) if (letters[i].drop < 1f || letters[i].speed != 0f) return true
        return false
    }
}
