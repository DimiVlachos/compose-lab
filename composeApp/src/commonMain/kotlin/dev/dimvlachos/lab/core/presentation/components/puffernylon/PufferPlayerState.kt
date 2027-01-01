package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt

private val SongSeconds = intArrayOf(222, 251, 198)

private const val OpeningSeconds = 71f
private const val OpeningVolume = .5f
private const val LongestStep = 1f / 120f
private const val LongestFrame = .15f
private const val IconSeconds = .72f
private const val NameSeconds = .75f
private const val PokeSeconds = .13f
private const val PokeStrength = .8f
// Previous goes back to the start of a song this far in, and to the song before it otherwise.
private const val RewindAfter = 4f
// A screen reader that stands on the position reads out every change of it.
private const val ToldEvery = 15

internal enum class PufferSound {
    Press,
    Refill,
    Wave,
    Rustle,
}

internal sealed interface PufferNews {
    data class Playing(val song: Int) : PufferNews

    data object Paused : PufferNews

    data class Song(val song: Int) : PufferNews

    data object BackToStart : PufferNews

    data class Volume(val percent: Int) : PufferNews

    data class Position(val seconds: Int) : PufferNews

    data object Liked : PufferNews

    data object LikeRemoved : PufferNews
}

private class Press(val pointer: Long, val control: PufferControl?, val finger: Int)

internal class PufferPlayerState {
    var sound: (PufferSound) -> Unit = {}
    var reducedMotion = false

    val air = PufferAir(OpeningVolume)
    val fingers = PufferFingers()

    var playing by mutableStateOf(false)
        private set

    var song by mutableIntStateOf(0)
        private set

    var position by mutableFloatStateOf(OpeningSeconds)
        private set

    // The position as a screen reader has it: in steps while a song plays, at once when it is
    // moved.
    var toldSecond by mutableIntStateOf(OpeningSeconds.toInt())
        private set

    var volume by mutableFloatStateOf(OpeningVolume)
        private set

    var news by mutableStateOf<PufferNews?>(null)
        private set

    // From the triangle at 0 to the two bars at 1.
    var iconAt by mutableFloatStateOf(0f)
        private set

    var heart by mutableFloatStateOf(0f)
        private set

    // How far the label's strip of names has run, a name to a whole number.
    var nameAt by mutableFloatStateOf(0f)
        private set

    // Counts what reaches it from outside, so that a loop asleep knows to wake.
    var stirred by mutableIntStateOf(0)
        private set

    private var likes by mutableIntStateOf(0)
    private val names = NameStrip()
    private var press: Press? = null
    private var seeking = false
    // Where the thread is gliding back to, or -1.
    private var rewindTo = -1f
    private var poke = -1
    private var pokeLeft = 0f

    val liked: Boolean
        get() = likes and (1 shl song) != 0

    val length: Int
        get() = SongSeconds[song]

    val held: Boolean
        get() = press != null

    val holding: PufferControl?
        get() = press?.control

    fun down(pointer: Long, x: Float, y: Float, pattern: PufferPattern): Boolean {
        if (press != null) return false
        val control = pattern.controlAt(x, y)
        val strength =
            when (control) {
                PufferControl.Volume,
                PufferControl.Seek -> .5f
                PufferControl.VolumeDown,
                PufferControl.VolumeUp -> .7f
                else -> 1f
            }
        press = Press(pointer, control, fingers.touch(x, y, strength, pattern.chamberAt(x, y)))
        stirred++
        sound(PufferSound.Press)
        if (control == PufferControl.Volume) volume = pattern.volumeAt(x)
        if (control == PufferControl.Seek) {
            seeking = true
            follow(pattern.seekAt(x) * length)
        }
        return true
    }

    fun move(pointer: Long, x: Float, y: Float, pattern: PufferPattern) {
        val press = press?.takeIf { it.pointer == pointer } ?: return
        stirred++
        fingers.move(press.finger, x, y, pattern.chamberAt(x, y))
        if (press.control == PufferControl.Volume) volume = pattern.volumeAt(x)
        if (press.control == PufferControl.Seek) follow(pattern.seekAt(x) * length)
    }

    fun up(pointer: Long, x: Float, y: Float, pattern: PufferPattern) {
        val press = press?.takeIf { it.pointer == pointer } ?: return
        release(press)
        when (val control = press.control) {
            PufferControl.Volume -> tellVolume()
            PufferControl.Seek -> news = PufferNews.Position(position.toInt())
            null -> {}
            else -> if (pattern.controlAt(x, y) == control) act(control)
        }
    }

    fun cancel() {
        release(press ?: return)
    }

    // A screen reader's or a key's press still dents its chamber.
    fun activate(control: PufferControl, pattern: PufferPattern) {
        stirred++
        val chamber =
            when (control) {
                PufferControl.Play -> PufferChamberId.Play
                PufferControl.Previous -> PufferChamberId.Previous
                PufferControl.Next -> PufferChamberId.Next
                PufferControl.VolumeDown -> PufferChamberId.VolumeDown
                PufferControl.VolumeUp -> PufferChamberId.VolumeUp
                else -> null
            }
        if (chamber != null) {
            if (poke >= 0) fingers.lift(poke)
            val x = pattern.centres[chamber * 2]
            val y = pattern.centres[chamber * 2 + 1]
            poke = fingers.touch(x, y, PokeStrength, chamber)
            pokeLeft = PokeSeconds
        }
        act(control)
    }

    fun turnVolume(value: Float) {
        stirred++
        volume = value.coerceIn(0f, 1f)
        tellVolume()
    }

    fun seekTo(seconds: Float) {
        stirred++
        follow(seconds)
    }

    fun glideBack(seconds: Float) {
        stirred++
        rewind(seconds)
    }

    // Back to how it opens, silently; the cloth and the label's strip make their own way there.
    fun reset() {
        stirred++
        press?.let { fingers.lift(it.finger) }
        press = null
        if (poke >= 0) fingers.lift(poke)
        poke = -1
        pokeLeft = 0f
        seeking = false
        rewindTo = -1f
        playing = false
        position = OpeningSeconds
        toldSecond = position.toInt()
        volume = OpeningVolume
        likes = 0
        news = null
        val back =
            when (song) {
                1 -> -1
                2 -> 1
                else -> 0
            }
        song = 0
        if (back != 0) {
            if (reducedMotion) {
                names.jump(back)
                air.showSong(0)
            } else {
                names.slide(back)
            }
            nameAt = names.at
        }
    }

    // True while anything is still on its way, so the frame loop can sleep otherwise.
    fun advance(dt: Float, pattern: PufferPattern): Boolean {
        var left = dt.coerceIn(0f, LongestFrame)
        var moving = false
        while (left > 1e-6f) {
            val h = min(left, LongestStep)
            moving = step(h, pattern)
            left -= h
        }
        return moving
    }

    private fun step(h: Float, pattern: PufferPattern): Boolean {
        if (pokeLeft > 0f) {
            pokeLeft -= h
            if (pokeLeft <= 0f) {
                fingers.lift(poke)
                poke = -1
            }
        }
        val iconTo = if (playing) 1f else 0f
        iconAt = (iconAt + (if (playing) h else -h) / IconSeconds).coerceIn(0f, 1f)
        val heartTo = if (liked) 1f else 0f
        var shown = heart + (heartTo - heart) * (1 - exp(-h * 14))
        if (abs(heartTo - shown) < .001f) shown = heartTo
        heart = shown
        names.advance(h)
        nameAt = names.at
        if (rewindTo >= 0f) {
            position += (rewindTo - position) * (1 - exp(-h * 7))
            if (abs(position - rewindTo) < .3f) {
                position = rewindTo
                rewindTo = -1f
            }
        } else if (playing && !seeking) {
            position += h
            if (position >= length) skip(1)
            else if (position - toldSecond >= ToldEvery) toldSecond = position.toInt()
        }
        fingers.advance(h, reducedMotion)
        val air = air.advance(h, pattern, fingers, volume, song, playing, reducedMotion)
        return air ||
            playing ||
            press != null ||
            !fingers.settled ||
            names.sliding ||
            rewindTo >= 0f ||
            heart != heartTo ||
            iconAt != iconTo
    }

    private fun follow(seconds: Float) {
        rewindTo = -1f
        position = seconds.coerceIn(0f, (length - 1).toFloat())
        toldSecond = position.toInt()
    }

    private fun rewind(seconds: Float) {
        rewindTo = seconds
        toldSecond = seconds.toInt()
    }

    private fun release(press: Press) {
        fingers.lift(press.finger)
        if (press.control == PufferControl.Seek) seeking = false
        this.press = null
        stirred++
        sound(PufferSound.Refill)
    }

    private fun act(control: PufferControl) {
        when (control) {
            PufferControl.Play -> play(!playing)
            PufferControl.Previous -> skip(-1)
            PufferControl.Next -> skip(1)
            PufferControl.VolumeDown -> stepVolume(-1)
            PufferControl.VolumeUp -> stepVolume(1)
            PufferControl.Like -> {
                likes = likes xor (1 shl song)
                news = if (liked) PufferNews.Liked else PufferNews.LikeRemoved
            }
            PufferControl.Seek,
            PufferControl.Volume -> {}
        }
    }

    private fun play(on: Boolean) {
        playing = on
        if (!on && rewindTo < 0f) toldSecond = position.toInt()
        if (reducedMotion) iconAt = if (on) 1f else 0f
        sound(PufferSound.Rustle)
        news = if (on) PufferNews.Playing(song) else PufferNews.Paused
    }

    private fun skip(way: Int) {
        if (way < 0 && position > RewindAfter && rewindTo < 0f) {
            rewind(0f)
            news = PufferNews.BackToStart
            if (!reducedMotion) air.startWave(way, .55f)
            sound(PufferSound.Wave)
            return
        }
        song = (song + way + Songs) % Songs
        rewind(0f)
        if (reducedMotion) {
            names.jump(way)
            air.showSong(song)
        } else {
            names.slide(way)
            air.startWave(way, 1f)
        }
        nameAt = names.at
        sound(PufferSound.Wave)
        news = PufferNews.Song(song)
    }

    private fun stepVolume(by: Int) {
        turnVolume((volume * VolumeChambers + by).roundToInt() / VolumeChambers.toFloat())
    }

    private fun tellVolume() {
        news = PufferNews.Volume((volume * 100).roundToInt())
    }
}

// The names pass on one strip, and each skip adds its own slide to the ones still running: a name
// joins behind the one arriving and nothing jumps.
private class NameStrip {
    private val ways = IntArray(Running)
    private val done = FloatArray(Running)
    private var count = 0
    private var arrived = 0

    val sliding: Boolean
        get() = count > 0

    val at: Float
        get() {
            var at = arrived.toFloat()
            for (i in 0 until count) at += ways[i] * easeInOut(done[i])
            return at
        }

    fun jump(way: Int) {
        arrived += way
    }

    fun slide(way: Int) {
        if (count == Running) drop()
        ways[count] = way
        done[count] = 0f
        count++
    }

    fun advance(h: Float) {
        for (i in 0 until count) done[i] = min(1f, done[i] + h / NameSeconds)
        while (count > 0 && done[0] >= 1f) drop()
    }

    private fun drop() {
        arrived += ways[0]
        ways.copyInto(ways, 0, 1, count)
        done.copyInto(done, 0, 1, count)
        count--
    }

    private companion object {
        const val Running = 12
    }
}
