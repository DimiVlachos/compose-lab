package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

internal const val RollPace = 92f
internal const val RollLead = 1.62f
internal const val RollNear = 56f
internal const val RollGone = 13f

private const val ShortStage = 640f
private const val HeaderHeight = 48f
private const val PaperSide = 34f
private const val PaperMargin = 12f
private const val ColumnStep = 8f
private const val ArticleMargin = 22f
private const val WideArticle = 560f
private const val WideRollShare = .58f

// The lit lip drawn round a slot: two slots closer than this read as one.
private const val SlotLip = 1.2f

internal fun clamp01(v: Float) = v.coerceIn(0f, 1f)

internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

internal fun soft(t: Float) = t * t * (3 - 2 * t)

internal fun smooth(a: Float, b: Float, x: Float) = soft(clamp01((x - a) / (b - a)))

internal fun easeInOut(t: Float) = if (t < .5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

// In dp. The controls keep clear of the insets; the paper does not.
@Immutable
internal data class RollStage(
    val width: Float,
    val height: Float,
    val insetLeft: Float = 0f,
    val insetRight: Float = 0f,
    val insetBottom: Float = 0f,
) {
    val wide = isWideStage(width.dp, height.dp)
    val short = height < ShortStage
    val top = HeaderHeight

    val paperLeft = PaperSide
    val paperRight = (if (wide) width * WideRollShare else width) - PaperSide
    val paperTop = top + 25

    val cardLeft = if (wide) width * WideRollShare else 0f
    val cardWidth = if (wide) width - insetRight - cardLeft else width
    val cardTop = if (wide) top else height - insetBottom - (if (short) 172 else 200)

    val paperBottom = (if (wide) height - insetBottom else cardTop) - 23
    val bar = floor(lerp(paperTop, paperBottom, .48f) + .5f)

    val captionLines = if (short) 2 else 3
    val captionLeft = cardLeft + 22
    val captionWidth = cardWidth - 44
    val captionTop = cardTop + if (short) 25 else 38

    val controlsY = height - insetBottom - 65
    val listenX = insetLeft + (width - insetLeft - insetRight) / 2
    val playX = cardLeft + cardWidth / 2
    val rewindX = cardLeft + 68
    val doneX = cardLeft + cardWidth - 75

    val columns = floor((paperRight - paperLeft - 34) / ColumnStep).toInt()

    val fontSize = if (short) 17f else 18f
    val lineHeight = 27f
    val headHeight = if (short) 140f else 146f

    private val safeWidth = width - insetLeft - insetRight
    val articleWidth = if (wide) min(safeWidth, WideArticle) else safeWidth
    val articleLeft = insetLeft + (safeWidth - articleWidth) / 2

    fun columnX(column: Int): Float =
        paperLeft + (paperRight - paperLeft) / 2 + (column - (columns - 1) / 2f) * ColumnStep
}

internal data class WordPlace(
    val width: Float,
    val articleX: Float,
    val articleY: Float,
    val column: Int,
    val holeX: Float,
    val printX: Float,
    val captionX: Float,
    val captionWidth: Float,
    val captionLine: Int,
)

internal data class WordPose(
    val x: Float,
    val y: Float,
    val holeX: Float,
    val rollY: Float,
    val u: Float,
)

@Immutable
internal class RollLayout(
    val score: RollScore,
    val stage: RollStage,
    val places: List<WordPlace>,
    val articleHeight: Float,
) {
    fun rollY(time: Float, pos: Float): Float = stage.bar + (time - pos) * RollPace

    fun homeX(word: Int): Float =
        places[word].let { stage.onPaper(stage.columnX(it.column), it.width) }

    fun pose(word: Int, m: Float, pos: Float, scroll: Float): WordPose {
        val place = places[word]
        val w = score.words[word]
        val rollY = rollY((w.start + w.end) / 2, pos)
        val articleY = place.articleY - scroll
        // Words far from the bar leave the article a little later.
        val lag = clamp01(abs(articleY - stage.bar) / stage.height) * .22f
        val u = easeInOut(clamp01(m * 1.22f - lag))
        return WordPose(
            x = lerp(place.articleX, place.printX, u),
            y = lerp(articleY, rollY, u),
            holeX = lerp(place.articleX, place.holeX, u),
            rollY = rollY,
            u = u,
        )
    }

    fun captionLineAt(pos: Float): Float {
        val i = score.wordAt(pos)
        val word = score.words[i]
        val next = min(i + 1, score.words.lastIndex)
        val move = smooth(word.end - .16f, max(word.end + .02f, score.words[next].start), pos)
        return lerp(places[i].captionLine.toFloat(), places[next].captionLine.toFloat(), move)
    }

    fun firstSentenceBelow(scroll: Float): RollSentence? =
        score.sentences.firstOrNull { places[it.first].articleY - scroll > stage.top + 10 }

    fun scrollFor(word: Int): Float =
        (places[word].articleY - stage.bar).coerceIn(0f, articleHeight)
}

private fun RollStage.onPaper(x: Float, width: Float): Float =
    x.coerceIn(paperLeft + PaperMargin + width / 2, paperRight - PaperMargin - width / 2)

internal fun rollLayout(
    score: RollScore,
    stage: RollStage,
    articleTextWidth: (String) -> Float,
    captionTextWidth: (String) -> Float,
): RollLayout {
    val words = score.words
    val widths = words.map { articleTextWidth(it.text) }
    val space = articleTextWidth(" ")

    val articleX = FloatArray(words.size)
    val articleY = FloatArray(words.size)
    val left = stage.articleLeft + ArticleMargin
    val right = stage.articleLeft + stage.articleWidth - ArticleMargin
    var x = left
    var y = stage.top + stage.headHeight + 14
    words.forEachIndexed { i, word ->
        if (i > 0 && word.paragraph != words[i - 1].paragraph) {
            x = left
            y += stage.lineHeight + 13
        } else if (x + widths[i] > right) {
            x = left
            y += stage.lineHeight
        }
        articleX[i] = x + widths[i] / 2
        articleY[i] = y
        x += widths[i] + space
    }

    val columns = slotColumns(score, stage)
    val printX = printPlaces(score, stage, widths, space, columns)

    val captionSpace = captionTextWidth(" ")
    var captionX = 0f
    var line = 0
    val places = words.mapIndexed { i, word ->
        val captionWidth = captionTextWidth(word.text)
        val newParagraph = i > 0 && word.paragraph != words[i - 1].paragraph
        if (i > 0 && (newParagraph || captionX + captionWidth > stage.captionWidth)) {
            captionX = 0f
            line++
        }
        val place =
            WordPlace(
                width = widths[i],
                articleX = articleX[i],
                articleY = articleY[i],
                column = columns[i],
                holeX = stage.columnX(columns[i]),
                printX = printX[i],
                captionX = captionX,
                captionWidth = captionWidth,
                captionLine = line,
            )
        captionX += captionWidth + captionSpace
        place
    }
    val articleHeight = max(0f, y + 120 + stage.insetBottom - stage.height)
    return RollLayout(score, stage, places, articleHeight)
}

// A hole keeps its pitch column, or takes the nearest one, right first, where it touches no slot.
private fun slotColumns(score: RollScore, stage: RollStage): IntArray {
    val ends = FloatArray(stage.columns) { Float.NEGATIVE_INFINITY }
    return IntArray(score.words.size) { i ->
        val word = score.words[i]
        val pitched = (word.pitch * (stage.columns - 1)).roundToInt()
        val column =
            (0 until stage.columns)
                .asSequence()
                .flatMap { sequenceOf(pitched + it, pitched - it) }
                .firstOrNull {
                    it in 0 until stage.columns && (word.start - ends[it]) * RollPace > SlotLip
                } ?: pitched
        ends[column] = word.end
        column
    }
}

// A printed word that would run into an earlier one moves sideways to the nearest free place.
private fun printPlaces(
    score: RollScore,
    stage: RollStage,
    widths: List<Float>,
    space: Float,
    columns: IntArray,
): FloatArray {
    val x = FloatArray(score.words.size)
    val middle = score.words.map { (it.start + it.end) / 2 * RollPace }
    for (i in x.indices) {
        val home = stage.onPaper(stage.columnX(columns[i]), widths[i])
        val taken =
            (i - 1 downTo 0)
                .asSequence()
                .takeWhile { middle[i] - middle[it] < stage.fontSize }
                .map {
                    val reach = (widths[i] + widths[it]) / 2 + space
                    x[it] - reach to x[it] + reach
                }
                .toList()
        x[i] =
            (listOf(home) + taken.flatMap { listOf(it.first, it.second) })
                .filter { at ->
                    at == stage.onPaper(at, widths[i]) &&
                        taken.none { at > it.first && at < it.second }
                }
                .minByOrNull { abs(it - home) } ?: home
    }
    return x
}

internal fun slotHalf(word: RollWord): Float = (word.end - word.start) * RollPace / 2

internal fun letterHole(word: RollWord, char: Int): Int = min(char, word.letters - 1)

internal fun holeOffset(word: RollWord, hole: Int): Float {
    val half = slotHalf(word)
    return -half + (hole + .5f) * 2 * half / word.letters
}

internal fun punched(distance: Float): Float =
    soft(clamp01((RollNear - distance) / (RollNear - RollGone)))

internal fun letterScale(punched: Float): Float = 1 - .72f * soft(punched)

internal fun letterAlpha(punched: Float): Float = 1 - smooth(.72f, 1f, punched)

internal fun holeOpen(punched: Float): Float = smooth(.45f, 1f, punched)

internal data class HoleShape(val width: Float, val top: Float, val bottom: Float)

internal fun holeShape(
    centre: Float,
    open: Float,
    step: Float,
    slotTop: Float,
    slotBottom: Float,
    grow: Float = 0f,
): HoleShape? {
    val half = (step / 2 + 6 * open * open) * open
    val top = max(centre - half, slotTop) - grow / 2
    val bottom = min(centre + half, slotBottom) + grow / 2
    return if (bottom > top) HoleShape(10 * open + grow, top, bottom) else null
}

internal fun captionFill(word: RollWord, pos: Float): Float =
    clamp01((pos - word.start) / (word.end - word.start))
