package dev.dimvlachos.lab.core.presentation.components.coldbreath

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

internal enum class Speaker {
    Her,
    Him,
}

internal class SpokenWord(
    val id: Int,
    val text: String,
    val line: Int,
    val place: Int,
    val speaker: Speaker,
    val start: Float,
    val syllables: Int,
) {
    val end: Float = start + (syllables - 1) * SyllableStep + SyllableSeconds
}

internal class SpokenLine(
    val words: List<SpokenWord>,
    val speaker: Speaker,
    val start: Float,
    val end: Float,
)

internal class Syllable(
    val start: Float,
    val speaker: Speaker,
    val index: Int,
    val strength: Float,
    val endsLine: Boolean,
    val asks: Boolean,
)

private const val SyllableStep = .19f
private const val SyllableSeconds = .25f

private val Lines =
    listOf(
        "Smell that? Snow by morning.",
        "You said that last week.",
        "I was early, not wrong.",
        "The lake is still open.",
        "Give it one more night.",
        "Then I owe you a pie.",
        "Apple, with good cheddar.",
        "My mother's recipe, then.",
        "She made it on this porch.",
        "Every first snow, yes.",
        "So put the kettle on.",
        "Listen. It has started.",
    )

private val LongerWords =
    mapOf(
        "early" to 2,
        "morning" to 2,
        "open" to 2,
        "apple" to 2,
        "cheddar" to 2,
        "recipe" to 3,
        "every" to 2,
        "kettle" to 2,
        "listen" to 2,
        "started" to 2,
        "mother's" to 2,
    )

internal object ColdBreathScript {
    val lines: List<SpokenLine>
    val words: List<SpokenWord>
    val syllables: List<Syllable>
    val duration: Float

    init {
        val allLines = ArrayList<SpokenLine>()
        val allWords = ArrayList<SpokenWord>()
        val allSyllables = ArrayList<Syllable>()
        var time = .7
        Lines.forEachIndexed { line, text ->
            val speaker = if (line % 2 == 0) Speaker.Her else Speaker.Him
            val from = time
            val parts = text.split(' ')
            val spoken = parts.mapIndexed { place, part ->
                val bare = part.filterNot { it == '.' || it == ',' || it == '?' }
                val count = LongerWords[bare.lowercase()] ?: 1
                val id = allWords.size
                val word = SpokenWord(id, part, line, place, speaker, time.toFloat(), count)
                val last = place == parts.lastIndex
                repeat(count) { index ->
                    allSyllables +=
                        Syllable(
                            start = (time + index * .19).toFloat(),
                            speaker = speaker,
                            index = index,
                            strength = .7f + .3f * ((id * 7 + index * 3) % 5) / 4f,
                            endsLine = last,
                            asks = '?' in part,
                        )
                }
                allWords += word
                val pause =
                    when {
                        ',' in part -> .16
                        !last && ('.' in part || '?' in part) -> .42
                        else -> 0.0
                    }
                time += .43 + (count - 1) * .17 + pause
                word
            }
            allLines += SpokenLine(spoken, speaker, from.toFloat(), time.toFloat())
            time += .85
        }
        lines = allLines
        words = allWords
        syllables = allSyllables
        duration = (time + 1.6).toFloat()
    }

    fun mouthOpen(speaker: Speaker, position: Float): Float {
        var open = 0f
        for (at in syllables.indices) {
            val syllable = syllables[at]
            if (syllable.start >= position) break
            if (syllable.speaker != speaker) continue
            val part = (position - syllable.start) / SyllableSeconds
            if (part < 1f) open = max(open, sin(PI.toFloat() * part.pow(.8f)) * syllable.strength)
        }
        return open
    }

    fun snow(cold: Float, position: Float): Float {
        val from = lines.last().start
        return smooth(.3f, 1f, cold) *
            smooth(from + 1.2f, from + 3f, position) *
            (1f - smooth(duration - .9f, duration, position))
    }
}

internal class HeadPlace(
    val originX: Float,
    val originY: Float,
    val face: Float,
    val facing: Float,
)

internal class ColdBreathFilm(
    val width: Float,
    val height: Float,
    textScale: Float = 1f,
    measure: (text: String, size: Float) -> Float,
) {
    val faceSize: Float = min(width * .215f, height * .235f)
    val hangSize: Float = min(27f, width * .07f)
    val captionSize: Float
    val captionBase: Float = height - 20f
    val heads: List<HeadPlace> =
        listOf(
            HeadPlace(
                originX = width * .285f - .455f * faceSize,
                originY = height * .485f - .7f * faceSize,
                face = faceSize,
                facing = 1f,
            ),
            HeadPlace(
                originX = width * .715f + .455f * faceSize * 1.05f,
                originY = height * .465f - .7f * faceSize * 1.05f,
                face = faceSize * 1.05f,
                facing = -1f,
            ),
        )

    private val script = ColdBreathScript
    private val widths = FloatArray(script.words.size)
    private val lineStarts = FloatArray(script.words.size)

    init {
        for (word in script.words) widths[word.id] = measure(word.text, hangSize)
        val space = measure(" ", hangSize)
        val lineWidths =
            script.lines.map { line ->
                var total = space * (line.words.size - 1)
                for (word in line.words) total += widths[word.id]
                total
            }
        val base = min(20f, width * .0515f)
        val fits = (width - 32f) * hangSize / lineWidths.max()
        captionSize =
            if (textScale <= 1f) base * textScale else min(base * textScale, max(base, fits))
        val shrink = captionSize / hangSize
        script.lines.forEachIndexed { index, line ->
            var x =
                if (line.speaker == Speaker.Him) width - 18f - lineWidths[index] * shrink else 18f
            for (word in line.words) {
                lineStarts[word.id] = x
                x += (widths[word.id] + space) * shrink
            }
        }
    }

    private val row = captionSize * 1.42f

    fun wordWidth(word: SpokenWord): Float = widths[word.id]

    fun captionWidth(line: Int): Float {
        val last = script.lines[line].words.last()
        val first = script.lines[line].words.first()
        return lineStarts[last.id] + widths[last.id] * captionSize / hangSize - lineStarts[first.id]
    }

    fun poseOf(
        word: SpokenWord,
        position: Float,
        into: WordPose,
        still: Boolean = false,
    ): Boolean {
        val age = position - word.start
        if (age < 0f) return false
        val roll = rollOf(word.line, position)
        val pushedOut = smooth(1.02f, 1.75f, roll)
        val filmEnd = smooth(script.duration - 1.5f, script.duration - .5f, position)
        val gone = max(pushedOut, filmEnd)
        if (gone >= 1f) return false

        val shrink = captionSize / hangSize
        val rowX = lineStarts[word.id]
        val rowY = captionBase - row + min(roll, 1f) * row + max(0f, roll - 1f) * 7f
        into.gone = gone
        into.age = age
        into.row = roll
        into.alpha = 1f - .2f * smooth(.2f, 1f, roll)
        if (still) {
            into.x = rowX
            into.y = rowY
            into.scaleX = shrink
            into.scaleY = shrink
            into.forming = 1f
            into.settled = 1f
            into.flight = 1f
            return true
        }

        val head = heads[word.speaker.ordinal]
        val mouthX = head.originX + head.facing * .47f * head.face
        val mouthY = head.originY + .7f * head.face
        val formed = 1f - (1f - (age / Form).coerceIn(0f, 1f)).pow(2.4f)
        val fall = ((age - Hold) / Fall).coerceIn(0f, 1f)
        val falling = fall * fall * (3f - 2f * fall)
        val drifting = ease(((age - Hold) / (Fall * .84f)).coerceIn(0f, 1f))
        // The next word needs the air, so it pushes this one down a line.
        var push = 0f
        val line = script.lines[word.line].words
        for (next in word.place + 1 until line.size) {
            push += smooth(-.04f, .3f, position - line[next].start)
        }
        val wide = widths[word.id]
        val near = mouthX + head.facing * width * .056f
        val hangX = if (head.facing > 0f) near else near - wide
        val hangY = mouthY + hangSize * .1f + push * hangSize * 1.08f
        val size = lerp(1f, shrink, falling)
        val grow = lerp(.16f, 1f, formed)
        val leaving = lerp(mouthX, near, formed)
        val formingX = if (head.facing > 0f) leaving else leaving - wide * grow
        val sway = sin(fall * PI.toFloat()) * head.facing * 5f

        into.x = lerp(if (formed < 1f) formingX else hangX, rowX, drifting) + sway
        into.y = lerp(hangY, rowY, falling)
        into.scaleX = size * grow
        into.scaleY = size * lerp(.3f, 1f, formed)
        into.forming = smooth(.02f, Form, age)
        into.settled = smooth(Hold + Fall - .02f, Hold + Fall + .16f, age)
        into.flight = falling
        return true
    }

    private fun rollOf(line: Int, position: Float): Float {
        var roll = 0f
        for (later in line + 1 until min(script.lines.size, line + 4)) {
            roll += ease(((position - script.lines[later].start - .15f) / .75f).coerceIn(0f, 1f))
        }
        return roll
    }
}

private const val Form = .36f
private const val Hold = .52f
private const val Fall = 1.35f

// x and y are the left end of the baseline; the scales are against ColdBreathFilm.hangSize.
internal class WordPose {
    var x = 0f
    var y = 0f
    var scaleX = 0f
    var scaleY = 0f
    var forming = 0f
    var alpha = 0f
    var settled = 0f
    var flight = 0f
    var gone = 0f
    var age = 0f
    var row = 0f
}

internal fun lerp(from: Float, to: Float, part: Float): Float = from + (to - from) * part

internal fun smooth(from: Float, to: Float, value: Float): Float {
    val part = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return part * part * (3f - 2f * part)
}

internal fun ease(part: Float): Float =
    if (part < .5f) 4f * part * part * part else 1f - (-2f * part + 2f).pow(3) / 2f
