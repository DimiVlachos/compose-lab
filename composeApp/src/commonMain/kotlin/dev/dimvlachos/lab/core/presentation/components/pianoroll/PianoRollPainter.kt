package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.Pattern2D
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.ui.PianoRollCaseColors as Case
import dev.dimvlachos.lab.core.presentation.ui.PianoRollColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.newsreader_regular
import dev.dimvlachos.lab.resources.newsreader_semibold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.Font

private const val Serif = "serif"
private const val Sans = "sans"

private const val BarHeight = 22f
private const val BarBox = BarHeight + 12
private const val FibreHeight = 512f
private const val SpoolHeight = 40f
private const val FadeHeight = 130f
private const val CaptionLine = 23f
// A word that has only just started to fill would otherwise show as a dot.
private const val LeastUnderline = .5f
// How far a finger can pull the paper past its end.
private const val PastEndSeconds = 4
private const val LayoutsAFrame = 4
private const val HoleValues = 6
private const val LetterValues = 5
internal const val PillWidth = 148f
private const val PillIcon = 26f
private const val PillText = 43f
private const val PillPadding = 26f

@Composable
internal fun rememberPianoRollFonts(): Map<String, FontFamily> {
    val serif =
        FontFamily(
            Font(Res.font.newsreader_regular, FontWeight.Normal),
            Font(Res.font.newsreader_semibold, FontWeight.SemiBold),
        )
    val sans =
        FontFamily(
            Font(Res.font.instrument_sans_medium, FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, FontWeight.Bold),
        )
    return remember(serif, sans) { mapOf(Serif to serif, Sans to sans) }
}

@Immutable
internal data class RollHead(val kicker: String, val title: List<String>, val byline: String)

@Immutable
internal data class RollLabels(
    val header: String,
    val done: String,
    val rewindSeconds: String,
    val timeOf: String,
    val warming: String,
)

internal class RollFrame(
    val m: Float,
    val pos: Float,
    val scroll: Float,
    val pauseIcon: Float,
    val resumed: Boolean,
    val pill: String,
    val voice: String,
    val warming: Float = 0f,
    val listenLeft: Float? = null,
)

internal class RollFont(val size: Float, weight: Int, family: String) {
    val css = "$weight ${size}px $family"
}

internal class RollGlyphs(
    val layout: TextLayoutResult,
    val centres: FloatArray,
    val letters: List<TextLayoutResult>,
)

// Sizes are in dp, not sp: the drawn page keeps the prototype's proportions.
internal class RollType(
    measurer: TextMeasurer,
    fonts: Map<String, FontFamily>,
    val density: Float,
    val stage: RollStage,
    val head: RollHead,
    words: List<String>,
) {
    private val pen =
        Canvas2D.create(1, 1).also {
            it.textMeasurer = measurer
            it.fonts = fonts
            it.textResolution = density
        }
    private val cache = HashMap<RollFont, HashMap<String, TextLayoutResult>>()
    private val glyphs = HashMap<String, RollGlyphs>()

    val word = RollFont(stage.fontSize, 400, Serif)
    val caption = RollFont(16f, 500, Sans)
    val header = RollFont(15f, 600, Sans)
    val time = RollFont(12f, 500, Sans)
    val rewind = RollFont(10f, 650, Sans)
    val pill = RollFont(15.5f, 600, Sans)
    val pillTime = RollFont(12.5f, 500, Sans)
    val kicker = RollFont(12f, 600, Sans)
    val title = RollFont(min(35f, stage.articleWidth * .092f), 600, Serif)
    val byline = RollFont(13f, 500, Sans)

    val wordCount = words.size
    val letterCount = words.sumOf { it.length }

    // Held apart from the cache, which the main thread fills while the sprites bake off it.
    val kickerLine = layout(kicker, head.kicker)
    val titleLines = head.title.map { layout(title, it) }
    val bylineLine = layout(byline, head.byline)

    init {
        words.forEach {
            word(it)
            layout(caption, it)
        }
    }

    val cached: Int
        get() = cache.values.sumOf { it.size }

    fun layout(font: RollFont, text: String): TextLayoutResult =
        cache
            .getOrPut(font) { HashMap() }
            .getOrPut(text) {
                pen.font = font.css
                pen.layoutText(text)
            }

    fun width(layout: TextLayoutResult): Float = layout.multiParagraph.getLineWidth(0) / density

    fun word(text: String): RollGlyphs =
        glyphs.getOrPut(text) {
            val laid = layout(word, text)
            RollGlyphs(
                laid,
                FloatArray(text.length) { laid.getBoundingBox(it).center.x / density },
                text.map { layout(word, it.toString()) },
            )
        }

    private var laidOut: RollLayout? = null

    // The last one is kept, so the voice's can be made before the tap that brings its score in.
    fun layout(score: RollScore): RollLayout =
        laidOut?.takeIf { it.score === score }
            ?: rollLayout(score, stage, { textWidth(word, it) }, { textWidth(caption, it) }).also {
                laidOut = it
            }

    // A lone space is trailing white space, which a line's width may leave out.
    private fun textWidth(font: RollFont, text: String): Float =
        if (text == " ") layout(font, text).getBoundingBox(0).width / density
        else width(layout(font, text))
}

internal class RollSprites(
    val head: ImageBitmap,
    val case: ImageBitmap,
    val lamp: ImageBitmap,
    val fibre: ImageBitmap,
    val shade: ImageBitmap,
    val bar: ImageBitmap,
    val spool: ImageBitmap,
    val knob: ImageBitmap,
    val glow: ImageBitmap,
    val fade: ImageBitmap,
)

internal fun bakeRollSprites(type: RollType, colors: PianoRollColors): RollSprites {
    val stage = type.stage
    val d = type.density
    val pane = stage.paneWidth
    val paper = stage.paperRight - stage.paperLeft
    return RollSprites(
        head = sprite(stage.articleWidth, stage.headHeight, d) { head(type, colors) },
        case = sprite(stage.width, stage.height, d) { case(stage) },
        lamp = sprite(stage.width, stage.height, d) { lamp(stage) },
        fibre = sprite(paper, FibreHeight, d) { fibre(paper, colors) },
        shade =
            sprite(paper, stage.paperBottom - stage.paperTop, d) { shade(stage, paper, colors) },
        bar = sprite(pane - 16, BarBox, d) { bar(stage, pane - 16, colors) },
        spool = sprite(paper, SpoolHeight, d) { spool(paper, colors) },
        knob = sprite(24f, 50f, d) { knob() },
        glow = sprite(120f, 120f, d) { glow() },
        fade = sprite(8f, FadeHeight, d) { fade(colors) },
    )
}

private val RollStage.paneWidth: Float
    get() = if (wide) cardLeft else width

private fun sprite(w: Float, h: Float, density: Float, paint: Canvas2D.() -> Unit): ImageBitmap {
    val c =
        Canvas2D.create(
            (w * density).roundToInt().coerceAtLeast(1),
            (h * density).roundToInt().coerceAtLeast(1),
        )
    c.textResolution = density
    c.scale(density, density)
    c.paint()
    return c.bitmap.also {
        it.freeze()
        // Sent to the GPU now, not on the frame that first draws it.
        it.prepareToDraw()
    }
}

// The prototype's generator, so the grain and the fibres fall where they do there.
private fun seeded(seed: Int): () -> Float {
    var s = seed.toLong()
    return {
        s = (s * 16807) % 2147483647
        (s / 2147483647.0).toFloat()
    }
}

private fun Color.at(alpha: Float): Color = copy(alpha = alpha.coerceIn(0f, 1f))

private fun mix(a: Color, b: Color, t: Float) =
    Color(lerp(a.red, b.red, t), lerp(a.green, b.green, t), lerp(a.blue, b.blue, t))

private fun Canvas2D.box(x: Float, y: Float, w: Float, h: Float, r: Float) {
    beginPath()
    roundRect(x, y, w, h, r)
}

private fun Canvas2D.circle(x: Float, y: Float, r: Float) {
    beginPath()
    arc(x, y, r, 0f, TAU)
    fill()
}

private fun Canvas2D.paintRect(style: Any, x: Float, y: Float, w: Float, h: Float) {
    fillStyle = style
    fillRect(x, y, w, h)
}

private fun Canvas2D.vertical(y0: Float, y1: Float, vararg stops: Pair<Float, Color>) =
    createLinearGradient(0f, y0, 0f, y1).apply {
        stops.forEach { addColorStop(it.first, it.second) }
    }

private fun Canvas2D.across(x0: Float, x1: Float, vararg stops: Pair<Float, Color>) =
    createLinearGradient(x0, 0f, x1, 0f).apply {
        stops.forEach { addColorStop(it.first, it.second) }
    }

private fun Canvas2D.round(x: Float, y: Float, r: Float, vararg stops: Pair<Float, Color>) =
    createRadialGradient(x, y, 0f, x, y, r).apply {
        stops.forEach { addColorStop(it.first, it.second) }
    }

// The browser's "middle" is the middle of the letters' em square, not of the line box.
private fun middle(layout: TextLayoutResult, size: Float): Float =
    size * (2 * layout.firstBaseline - layout.size.height) / (2 * layout.size.height)

private fun Canvas2D.write(
    type: RollType,
    font: RollFont,
    text: String,
    x: Float,
    y: Float,
    align: String = "left",
    alphabetic: Boolean = false,
) {
    val layout = type.layout(font, text)
    textAlign = align
    fillText(layout, x, if (alphabetic) y else y + middle(layout, font.size))
}

private fun Canvas2D.head(type: RollType, colors: PianoRollColors) {
    fillStyle = colors.accent
    fillText(type.kickerLine, 22f, 26f)
    fillStyle = colors.ink
    val size = type.title.size
    type.titleLines.forEachIndexed { i, line -> fillText(line, 22f, 62 + i * size * 1.04f) }
    fillStyle = colors.muted
    fillText(type.bylineLine, 22f, 62 + size * 1.04f + 28)
}

private fun Canvas2D.case(stage: RollStage) {
    val w = stage.width
    val h = stage.height
    val centre = stage.paneWidth / 2
    paintRect(Case.walnut, 0f, 0f, w, h)
    val r = seeded(11)
    repeat(260) {
        val x = r() * w
        val light = r() < .5f
        strokeStyle =
            if (light) Case.grainLight.at(.05f + r() * .13f)
            else Case.grainDark.at(.08f + r() * .18f)
        lineWidth = .5f + r() * 1.5f
        beginPath()
        moveTo(x, 0f)
        val c1 = x + r() * 10 - 5
        val c2 = x + r() * 14 - 7
        val end = x + r() * 8 - 4
        bezierCurveTo(c1, h * .3f, c2, h * .7f, end, h)
        stroke()
    }
    val edges =
        listOf(
            stage.paperLeft - 20 to stage.paperLeft + 2,
            stage.paperRight + 20 to stage.paperRight - 2,
        )
    for ((x0, x1) in edges) {
        paintRect(
            across(x0, x1, 0f to Case.shadow.at(0f), 1f to Case.shadow.at(.65f)),
            min(x0, x1),
            0f,
            22f,
            h,
        )
    }
    paintRect(
        vertical(
            stage.top,
            stage.paperBottom + 23,
            0f to Case.shadow.at(.55f),
            .14f to Case.shadow.at(.05f),
            .86f to Case.shadow.at(.1f),
            1f to Case.shadow.at(.6f),
        ),
        0f,
        0f,
        w,
        h,
    )
    val warmth =
        createRadialGradient(centre, stage.bar, 10f, centre, stage.bar, stage.paneWidth * .75f)
    warmth.addColorStop(0f, Case.warmth.at(.32f))
    warmth.addColorStop(1f, Case.warmthEdge.at(0f))
    paintRect(warmth, 0f, 0f, w, h)
}

private fun Canvas2D.lamp(stage: RollStage) {
    val w = stage.width
    val bar = stage.bar
    paintRect(Case.lampBack, 0f, 0f, w, stage.height)
    paintRect(
        vertical(
            stage.paperTop,
            bar,
            0f to Case.lampTop,
            .55f to Case.lampMiddle,
            1f to Case.lampAtBar,
        ),
        0f,
        0f,
        w,
        bar,
    )
    paintRect(
        vertical(bar, bar + 60, 0f to Case.lampUnderBar, 1f to Case.lampFoot),
        0f,
        bar,
        w,
        60f,
    )
    paintRect(
        round(
            stage.paneWidth / 2,
            bar - 14,
            stage.paneWidth * .6f,
            0f to Case.lampCore.at(.75f),
            1f to Case.lampHalo.at(0f),
        ),
        0f,
        0f,
        w,
        stage.height,
    )
}

private fun Canvas2D.fibre(width: Float, colors: PianoRollColors) {
    val r = seeded(5)
    repeat(900) {
        strokeStyle = if (r() < .5f) colors.fibreLight else colors.fibreDark
        lineWidth = .5f + r() * .6f
        val x = r() * width
        val y = 6 + r() * 500
        val angle = r() * 6.3f
        val length = 2 + r() * 7
        beginPath()
        moveTo(x, y)
        lineTo(x + cos(angle) * length, (y + sin(angle) * length).coerceIn(0f, FibreHeight))
        stroke()
    }
    paintRect(colors.guide, 8f, 0f, .8f, FibreHeight)
    paintRect(colors.guide, width - 8.8f, 0f, .8f, FibreHeight)
}

private fun Canvas2D.shade(stage: RollStage, width: Float, colors: PianoRollColors) {
    val h = stage.paperBottom - stage.paperTop
    val bar = stage.bar - stage.paperTop
    val strength = colors.bendStrength
    val clear = colors.bend.at(0f)
    fun at(y: Float, color: Color) = (y / h).coerceIn(0f, 1f) to color
    paintRect(
        vertical(
            0f,
            h,
            at(14f, colors.bend.at(strength * 1.5f)),
            at(48f, clear),
            at(bar - 44, Case.crestLight.at(0f)),
            at(bar - 22, Case.crestLight.at(colors.crest)),
            at(bar - 11, colors.bend.at(strength * .7f)),
            at(bar + 11, colors.bend.at(strength * 1.7f)),
            at(bar + 28, clear),
            at(h - 46, clear),
            at(h - 14, colors.bend.at(strength * 1.4f)),
        ),
        0f,
        0f,
        width,
        h,
    )
    val side = colors.bend.at(strength * .6f)
    paintRect(
        across(0f, width, 0f to side, .04f to clear, .96f to clear, 1f to side),
        0f,
        0f,
        width,
        h,
    )
}

private fun Canvas2D.bar(stage: RollStage, width: Float, colors: PianoRollColors) {
    fillStyle = colors.barShadow
    for (i in 6 downTo 1) {
        box(4f, 3f + i, width - 8, BarHeight + i * .6f, 6f)
        fill()
    }
    fillStyle = vertical(0f, BarHeight, *Case.brass.toTypedArray())
    box(0f, 0f, width, BarHeight, 5f)
    fill()
    save()
    clip()
    val r = seeded(3)
    repeat(160) {
        fillStyle = if (r() < .5f) Case.brushLight else Case.brushDark
        val x = r() * width - 30
        val y = r() * BarHeight
        fillRect(x, y, 30 + r() * 90, .6f)
    }
    paintRect(Case.brassShine, 3f, .7f, width - 6, .8f)
    restore()
    for (column in 0 until stage.columns) {
        val x = stage.columnX(column) - 8
        val y = BarHeight / 2
        fillStyle = Case.holeRim
        circle(x, y + .8f, 2.5f)
        fillStyle = Case.hole
        circle(x, y, 2.3f)
    }
    for (x in listOf(12f, width - 12)) {
        val screw = createRadialGradient(x - 1.5f, 9f, 0f, x, 11f, 5.5f)
        screw.addColorStop(0f, Case.screwLight)
        screw.addColorStop(1f, Case.screwDark)
        fillStyle = screw
        circle(x, 11f, 5f)
        strokeStyle = Case.screwSlot
        lineWidth = 1.2f
        beginPath()
        moveTo(x - 3, 13f)
        lineTo(x + 3, 9f)
        stroke()
    }
}

private fun Canvas2D.spool(width: Float, colors: PianoRollColors) {
    paintRect(colors.paper, 0f, 0f, width, SpoolHeight)
    val r = seeded(9)
    val shade = colors.spoolShade
    paintRect(
        vertical(
            0f,
            SpoolHeight,
            0f to shade.at(.85f),
            .1f to shade.at(.5f),
            .28f to shade.at(.1f),
            .42f to shade.at(0f),
            .6f to shade.at(.12f),
            .82f to shade.at(.5f),
            1f to shade.at(.92f),
        ),
        0f,
        0f,
        width,
        SpoolHeight,
    )
    val clear = Case.sheen.at(0f)
    paintRect(
        vertical(8f, 24f, 0f to clear, .5f to Case.sheen.at(colors.spoolSheen), 1f to clear),
        0f,
        8f,
        width,
        16f,
    )
    for (end in 0..1) {
        for (k in 0 until 9) {
            val w = 1 + r() * 1.6f
            val x = if (end == 1) width - k * 1.5f - w else k * 1.5f
            paintRect(shade.at(.34f - k * .03f), x, 0f, .7f, SpoolHeight)
        }
    }
    repeat(90) {
        fillStyle = if (r() < .5f) colors.fibreLight else colors.fibreDark
        val x = r() * width
        val y = r() * SpoolHeight
        fillRect(x, y, 2 + r() * 8, .6f)
    }
}

private fun Canvas2D.knob() {
    fillStyle = vertical(0f, 50f, *Case.knob.toTypedArray())
    box(12f, 0f, 12f, 50f, 4f)
    fill()
    fillStyle =
        vertical(
            15f,
            35f,
            0f to Case.knobCapTop,
            .35f to Case.knobCapShine,
            1f to Case.knobCapFoot,
        )
    box(0f, 15f, 13f, 20f, 4f)
    fill()
}

private fun Canvas2D.glow() {
    paintRect(round(60f, 60f, 60f, *Case.glow.toTypedArray()), 0f, 0f, 120f, 120f)
}

private fun Canvas2D.fade(colors: PianoRollColors) {
    val bg = colors.background
    paintRect(
        vertical(0f, FadeHeight, 0f to bg.at(0f), .6f to bg.at(.94f), 1f to bg),
        0f,
        0f,
        8f,
        FadeHeight,
    )
}

internal fun warmPillWidth(type: RollType, label: String): Float =
    min(
        max(PillWidth, PillText + PillPadding + type.width(type.layout(type.pill, label))),
        type.stage.width - 32,
    )

private fun clock(time: Float): String {
    val seconds = max(0, time.roundToInt())
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

private fun RollLabels.timeOf(time: Float, total: Float): String =
    timeOf.replace("%1\$s", clock(time)).replace("%2\$s", clock(total))

// Lazy, so that the measuring can be spread over frames.
internal fun RollType.playerTexts(
    labels: RollLabels,
    voices: List<String>,
    total: Float,
): Sequence<TextLayoutResult> = sequence {
    yield(layout(rewind, labels.rewindSeconds))
    yield(layout(header, labels.done))
    for (voice in voices) yield(layout(time, voice))
    // A flick reaches a new second every frame, and no frame may measure text.
    for (second in 0..total.roundToInt() + PastEndSeconds) {
        val at = second.toFloat()
        yield(layout(pillTime, clock(at)))
        yield(layout(time, labels.timeOf(at, total)))
    }
}

internal suspend fun RollType.measureAhead(texts: Sequence<TextLayoutResult>, may: () -> Boolean) {
    var from = cached
    suspend fun nextFrame() {
        do withFrameNanos {} while (!may())
        from = cached
    }
    nextFrame()
    val left = texts.iterator()
    while (left.hasNext()) {
        left.next()
        if (cached - from >= LayoutsAFrame) nextFrame()
    }
}

internal class PianoRollPainter(
    private val type: RollType,
    private val labels: RollLabels,
    private val colors: PianoRollColors,
    private val sprites: RollSprites,
) {
    private val lamp = Pattern2D(sprites.lamp)

    // The batches are sized for the first article: a longer one swapped in is drawn in several.
    private val holes = FloatArray(type.letterCount * HoleValues)
    private var holeCount = 0

    private val loose = FloatArray(type.letterCount * LetterValues)
    private val looseLetters = arrayOfNulls<TextLayoutResult>(type.letterCount)
    private var looseCount = 0

    private val whole = arrayOfNulls<TextLayoutResult>(type.wordCount)
    private val wholeAt = FloatArray(type.wordCount * 2)
    private var wholeCount = 0

    fun draw(c: Canvas2D, layout: RollLayout, frame: RollFrame) {
        val stage = layout.stage
        val m = easeInOut(clamp01(frame.m))
        c.save()
        c.scale(type.density, type.density)
        c.textResolution = type.density
        c.paintRect(colors.background, 0f, 0f, stage.width, stage.height)
        page(c, layout, frame, m)
        if (m < 1) {
            c.globalAlpha = 1 - m
            c.drawImage(
                sprites.fade,
                0f,
                stage.height - FadeHeight,
                stage.width,
                FadeHeight,
            )
            c.globalAlpha = 1f
        }
        if (m > 0) machine(c, layout, frame, m)
        player(c, layout, frame, m)
        chrome(c, stage)
        c.restore()
    }

    private fun page(c: Canvas2D, layout: RollLayout, frame: RollFrame, m: Float) {
        val stage = layout.stage
        val pos = frame.pos
        val left = lerp(0f, stage.paperLeft, m)
        val right = lerp(stage.width, stage.paperRight, m)
        val top = lerp(stage.top, stage.paperTop, m)
        val bottom = lerp(stage.height, stage.paperBottom, m)
        if (m > 0) c.drawImage(sprites.case, 0f, 0f, stage.width, stage.height)
        c.save()
        c.beginPath()
        c.rect(left, top, right - left, bottom - top)
        c.clip()
        c.paintRect(
            mix(colors.background, colors.paper, m),
            left,
            top,
            right - left,
            bottom - top,
        )
        if (m > 0) {
            c.globalAlpha = m
            var y = top + (-pos * RollPace).mod(FibreHeight) - FibreHeight
            while (y < bottom) {
                c.drawImage(sprites.fibre, left, y, right - left, FibreHeight)
                y += FibreHeight
            }
            c.globalAlpha = 1f
        }
        title(c, stage, frame, m, top)
        words(c, layout, frame, m, top, bottom)
        if (holeCount > 0) slots(c)
        letters(c)
        if (m > 0) {
            c.globalAlpha = m
            c.drawImage(sprites.shade, left, top, right - left, bottom - top)
            c.globalAlpha = 1f
        }
        c.restore()
    }

    private fun title(
        c: Canvas2D,
        stage: RollStage,
        frame: RollFrame,
        m: Float,
        paperTop: Float,
    ) {
        val scale = lerp(1f, .74f, m)
        val leader = stage.bar + (-RollLead - frame.pos) * RollPace - 16 - stage.headHeight * .74f
        val y = lerp(stage.top - frame.scroll, leader, m)
        val x = lerp(stage.articleLeft, stage.paperLeft - 4, m)
        if (y + stage.headHeight * scale > paperTop) {
            c.drawImage(
                sprites.head,
                x,
                y,
                stage.articleWidth * scale,
                stage.headHeight * scale,
            )
        }
    }

    private fun words(
        c: Canvas2D,
        layout: RollLayout,
        frame: RollFrame,
        m: Float,
        top: Float,
        bottom: Float,
    ) {
        val stage = layout.stage
        val current = layout.score.wordAt(frame.pos)
        val marked = frame.resumed && frame.pos > 0
        holeCount = 0
        looseCount = 0
        wholeCount = 0
        for (word in layout.score.words) {
            val pose = layout.pose(word.index, frame.m, frame.pos, frame.scroll)
            val half = slotHalf(word)
            if (pose.y + half < top - 20 || pose.y - half > bottom + 20) continue
            val width = layout.places[word.index].width
            if (marked && word.index == current && m < 1) {
                wholeWords(c)
                c.globalAlpha = (1 - smooth(0f, .5f, pose.u)) * colors.mark
                c.fillStyle = Case.mark
                c.box(pose.x - width / 2 - 4, pose.y - 13, width + 8, 24f, 6f)
                c.fill()
                c.globalAlpha = 1f
            }
            val glyphs = type.word(word.text)
            val first = punched(pose.rollY - half + half / word.letters - stage.bar)
            if (first * pose.u <= 0) {
                if (wholeCount == whole.size) wholeWords(c)
                whole[wholeCount] = glyphs.layout
                wholeAt[wholeCount * 2] = pose.x
                wholeAt[wholeCount * 2 + 1] = pose.y + middle(glyphs.layout, type.word.size)
                wholeCount++
                continue
            }
            val step = 2 * half / word.letters
            for (j in word.text.indices) {
                val hole = letterHole(word, j)
                val offset = holeOffset(word, hole)
                val gone = punched(pose.rollY + offset - stage.bar) * pose.u
                val target = pose.y + offset * pose.u
                if (j == hole && gone > .45f) {
                    if (holeCount * HoleValues == holes.size) slots(c)
                    addHole(
                        pose.holeX,
                        target,
                        holeOpen(gone),
                        step,
                        pose.y - half * pose.u,
                        pose.y + half * pose.u,
                    )
                }
                if (gone < 1) {
                    if (looseCount == looseLetters.size) letters(c)
                    addLetter(
                        glyphs.letters[j],
                        pose.x - width / 2 + glyphs.centres[j],
                        pose.y,
                        pose.holeX,
                        target,
                        gone,
                    )
                }
            }
        }
        wholeWords(c)
    }

    // Together, as each fillText of its own puts another matrix on the canvas.
    private fun wholeWords(c: Canvas2D) {
        if (wholeCount == 0) return
        val scale = 1 / type.density
        c.drawUnder { canvas ->
            for (n in 0 until wholeCount) {
                val layout = whole[n] ?: continue
                canvas.save()
                canvas.translate(
                    wholeAt[n * 2] - type.width(layout) / 2,
                    wholeAt[n * 2 + 1] - layout.firstBaseline / type.density,
                )
                canvas.scale(scale, scale)
                layout.multiParagraph.paint(canvas, colors.ink)
                canvas.restore()
            }
        }
        wholeCount = 0
    }

    private fun addHole(
        x: Float,
        y: Float,
        open: Float,
        step: Float,
        top: Float,
        bottom: Float,
    ) {
        val i = holeCount++ * HoleValues
        holes[i] = x
        holes[i + 1] = y
        holes[i + 2] = open
        holes[i + 3] = step
        holes[i + 4] = top
        holes[i + 5] = bottom
    }

    private fun addLetter(
        layout: TextLayoutResult,
        x: Float,
        y: Float,
        toX: Float,
        toY: Float,
        gone: Float,
    ) {
        looseLetters[looseCount] = layout
        val i = looseCount++ * LetterValues
        loose[i] = x
        loose[i + 1] = y
        loose[i + 2] = toX
        loose[i + 3] = toY
        loose[i + 4] = gone
    }

    private fun slots(c: Canvas2D) {
        for (n in 0 until holeCount) {
            val i = n * HoleValues
            c.globalAlpha = holes[i + 2] * colors.holeGlow
            c.drawImage(sprites.glow, holes[i] - 20, holes[i + 1] - 20, 40f, 40f)
        }
        c.globalAlpha = 1f
        // In pixels, so the lamp stays put behind the paper while a slot moves over it.
        c.save()
        c.scale(1 / type.density, 1 / type.density)
        slotPath(c, 0f, 1f, 1.2f)
        c.fillStyle = colors.lip
        c.fill()
        slotPath(c, 0f, 0f, 0f)
        c.fillStyle = colors.holeEdge
        c.fill()
        slotPath(c, .35f, .8f, -1f)
        c.fillStyle = lamp
        c.fill()
        c.restore()
        holeCount = 0
    }

    private fun slotPath(c: Canvas2D, dx: Float, dy: Float, grow: Float) {
        val d = type.density
        c.beginPath()
        for (n in 0 until holeCount) {
            val i = n * HoleValues
            val shape =
                holeShape(
                    holes[i + 1],
                    holes[i + 2],
                    holes[i + 3],
                    holes[i + 4],
                    holes[i + 5],
                    grow,
                ) ?: continue
            if (shape.width <= 0) continue
            c.roundRect(
                (holes[i] - shape.width / 2 + dx) * d,
                (shape.top + dy) * d,
                shape.width * d,
                (shape.bottom - shape.top) * d,
                5 * d,
            )
        }
    }

    private fun letters(c: Canvas2D) {
        val d = type.density
        val size = type.word.size
        c.drawUnder { canvas ->
            for (n in 0 until looseCount) {
                val i = n * LetterValues
                val layout = looseLetters[n] ?: continue
                val gone = loose[i + 4]
                val eased = soft(gone)
                val scale = letterScale(gone) / d
                canvas.save()
                canvas.translate(
                    lerp(loose[i], loose[i + 2], eased),
                    lerp(loose[i + 1], loose[i + 3], eased),
                )
                canvas.scale(scale, scale)
                canvas.translate(
                    -layout.multiParagraph.getLineWidth(0) / 2,
                    middle(layout, size) * d - layout.firstBaseline,
                )
                layout.multiParagraph.paint(canvas, colors.ink.at(letterAlpha(gone)))
                canvas.restore()
            }
        }
        looseCount = 0
    }

    private fun machine(c: Canvas2D, layout: RollLayout, frame: RollFrame, m: Float) {
        val stage = layout.stage
        val score = layout.score
        val pos = frame.pos
        val centre = stage.paneWidth / 2
        val half = (stage.paneWidth - 16) * smooth(.15f, .95f, frame.m) / 2
        if (half > 1) {
            val source = half * type.density
            val bar = sprites.bar
            val height = bar.height.toFloat()
            val y = stage.bar - BarHeight / 2
            c.drawImage(bar, 0f, 0f, source, height, centre - half, y, half, BarBox)
            c.drawImage(bar, bar.width - source, 0f, source, height, centre, y, half, BarBox)
        }
        val at = score.wordAt(pos)
        val word = score.words[at]
        val lit =
            smooth(word.start - .03f, word.start + .05f, pos) *
                (1 - smooth(word.end - .03f, word.end + .05f, pos)) *
                smooth(.85f, 1f, frame.m)
        if (lit > .01f) {
            val x = layout.places[at].holeX
            c.globalAlpha = lit
            c.drawImage(sprites.glow, x - 46, stage.bar - 46, 92f, 92f)
            c.fillStyle = Case.litHole
            c.circle(x, stage.bar, 2.7f)
            c.globalAlpha = 1f
        }
        val wound = clamp01(pos / score.total)
        val angle = pos * RollPace / 17
        spool(c, stage, lerp(stage.top - 40, stage.paperTop, m), 10 + 8 * wound, angle)
        spool(c, stage, lerp(stage.height + 40, stage.paperBottom, m), 18 - 8 * wound, angle)
    }

    private fun spool(
        c: Canvas2D,
        stage: RollStage,
        y: Float,
        radius: Float,
        angle: Float,
    ) {
        c.drawImage(
            sprites.spool,
            stage.paperLeft,
            y - radius,
            stage.paperRight - stage.paperLeft,
            radius * 2,
        )
        for (side in listOf(-1f, 1f)) {
            c.save()
            c.translate(if (side < 0) stage.paperLeft else stage.paperRight, y)
            c.scale(-side, 1f)
            c.drawImage(sprites.knob, -23f, -23f, 24f, 46f)
            for (k in 0 until 6) {
                val a = -angle + k * PI.toFloat() / 3
                val facing = cos(a)
                if (facing > 0) {
                    c.globalAlpha = facing * .55f
                    c.paintRect(Case.knobNotch, -10.5f, sin(a) * 21 - .7f, 11f, 1.4f)
                    c.fillRect(-22f, sin(a) * 8 - .5f, 9f, 1f)
                }
            }
            c.restore()
        }
    }

    private fun player(c: Canvas2D, layout: RollLayout, frame: RollFrame, m: Float) {
        val stage = layout.stage
        val total = layout.score.total
        if (m > 0) {
            val y = lerp(stage.height + 6, stage.cardTop, m)
            val dy = y - stage.cardTop
            c.fillStyle = Case.cardShadow
            c.box(stage.cardLeft, y - 2, stage.width - stage.cardLeft, stage.height, 22f)
            c.fill()
            c.fillStyle = colors.card
            c.box(stage.cardLeft, y, stage.width - stage.cardLeft, stage.height, 22f)
            c.fill()
            c.fillStyle = colors.muted
            c.write(type, type.time, labels.timeOf(frame.pos, total), stage.captionLeft, y + 19)
            c.write(
                type,
                type.time,
                frame.voice,
                stage.cardLeft + stage.cardWidth - 22,
                y + 19,
                "right",
            )
            caption(c, layout, frame.pos, dy)
            buttons(c, stage, stage.controlsY + dy)
        }
        pill(c, stage, frame, total, m)
    }

    private fun caption(c: Canvas2D, layout: RollLayout, pos: Float, dy: Float) {
        val stage = layout.stage
        val words = layout.score.words
        val i = layout.score.wordAt(pos)
        val line = layout.captionLineAt(pos)
        val three = stage.captionLines == 3
        val lead = if (three) 1f else .35f
        for (k in max(0, i - 40) until min(words.size, i + 40)) {
            val word = words[k]
            val place = layout.places[k]
            val l = place.captionLine - line
            val visible =
                1 -
                    smooth(
                        if (three) 1.05f else .75f,
                        if (three) 1.75f else 1.45f,
                        abs(l - if (three) 0f else .5f),
                    )
            if (visible <= 0) continue
            val on = smooth(word.start - .06f, word.start + .1f, pos)
            val y = stage.captionTop + dy + 10 + (l + lead) * CaptionLine
            val here = word.sentence == words[i].sentence
            val unread = .5f * lerp(if (here) 1f else .55f, 1f, on)
            val x = stage.captionLeft + place.captionX
            c.globalAlpha = visible * lerp(unread, if (here) 1f else .5f, on)
            c.fillStyle = colors.ink
            c.write(type, type.caption, word.text, x, y)
            val filled = captionFill(word, pos)
            val underline =
                if (place.captionWidth * filled >= LeastUnderline) {
                    visible * (1 - smooth(word.end, word.end + .25f, pos))
                } else {
                    0f
                }
            if (underline > 0) {
                c.globalAlpha = underline
                c.fillStyle = Case.underline
                c.box(x, y + 10, max(2f, place.captionWidth * filled), 2.4f, 1.2f)
                c.fill()
            }
        }
        c.globalAlpha = 1f
    }

    private fun buttons(c: Canvas2D, stage: RollStage, y: Float) {
        val x = stage.rewindX
        c.strokeStyle = colors.ink
        c.fillStyle = colors.ink
        c.lineWidth = 1.8f
        c.lineCap = "round"
        c.lineJoin = "round"
        c.beginPath()
        c.arc(x, y + 1, 12.5f, -PI.toFloat() * .5f, PI.toFloat() * 1.22f)
        c.stroke()
        c.beginPath()
        c.moveTo(x + 4.5f, y - 16)
        c.lineTo(x - .5f, y - 11.6f)
        c.lineTo(x + 4.5f, y - 7)
        c.stroke()
        c.write(type, type.rewind, labels.rewindSeconds, x, y + 1.8f, "center")
        c.box(stage.doneX - 35, y - 19, 70f, 38f, 19f)
        c.strokeStyle = colors.line
        c.lineWidth = 1.5f
        c.stroke()
        c.write(type, type.header, labels.done, stage.doneX, y + .5f, "center")
    }

    private fun pill(c: Canvas2D, stage: RollStage, frame: RollFrame, total: Float, m: Float) {
        val open = lerp(PillWidth, warmPillWidth(type, labels.warming), frame.warming)
        val width = lerp(open, 54f, m)
        val height = lerp(48f, 54f, m)
        val x = lerp(stage.listenX, stage.playX, m)
        val y = stage.controlsY
        c.box(x - width / 2, y - height / 2, width, height, height / 2)
        c.fillStyle = colors.accent
        c.fill()
        c.save()
        c.clip()
        c.fillStyle = colors.accentInk
        val icon = x - lerp(open / 2 - PillIcon, 0f, m)
        val t = frame.pauseIcon
        // The play triangle is cut into two four-point halves, so each can turn into a pause bar.
        morph(c, icon, y, t, PlayLeft, PauseLeft)
        morph(c, icon, y, t, PlayRight, PauseRight)
        if (m < 1)
            pillLabels(c, frame, total, 1 - smooth(0f, .75f, m), icon + PillText - PillIcon, y)
        c.restore()
    }

    private fun pillLabels(
        c: Canvas2D,
        frame: RollFrame,
        total: Float,
        shown: Float,
        x: Float,
        y: Float,
    ) {
        val idle = shown * (1 - smooth(0f, .5f, frame.warming))
        if (idle > 0) {
            c.globalAlpha = idle
            c.write(type, type.pill, frame.pill, x, y + .5f)
            val labelWidth = type.width(type.layout(type.pill, frame.pill))
            c.globalAlpha = idle * .72f
            val left = clock(frame.listenLeft ?: (total - max(0f, frame.pos)))
            c.write(type, type.pillTime, left, x + 7 + labelWidth, y + 1)
        }
        val waiting = shown * smooth(.5f, 1f, frame.warming)
        if (waiting > 0) {
            c.globalAlpha = waiting
            c.write(type, type.pill, labels.warming, x, y + .5f)
        }
    }

    private fun morph(
        c: Canvas2D,
        x: Float,
        y: Float,
        t: Float,
        from: FloatArray,
        to: FloatArray,
    ) {
        c.beginPath()
        for (i in from.indices step 2) {
            val px = x + lerp(from[i], to[i], t)
            val py = y + lerp(from[i + 1], to[i + 1], t)
            if (i == 0) c.moveTo(px, py) else c.lineTo(px, py)
        }
        c.fill()
    }

    private fun chrome(c: Canvas2D, stage: RollStage) {
        val top = stage.top
        c.paintRect(colors.background, 0f, 0f, stage.width, top)
        c.paintRect(colors.line, 0f, top - 1, stage.width, 1f)
        c.fillStyle = colors.ink
        c.strokeStyle = colors.ink
        c.write(
            type,
            type.header,
            labels.header,
            stage.width / 2,
            top - 17,
            "center",
            alphabetic = true,
        )
        val right = stage.width - stage.insetRight
        c.lineWidth = 1.7f
        c.lineCap = "round"
        c.lineJoin = "round"
        c.beginPath()
        c.moveTo(right - 37, top - 30)
        c.lineTo(right - 25, top - 30)
        c.lineTo(right - 25, top - 14)
        c.lineTo(right - 31, top - 18.5f)
        c.lineTo(right - 37, top - 14)
        c.closePath()
        c.stroke()
    }

    private companion object {
        val PlayLeft = floatArrayOf(-5.5f, -8.5f, 1.2f, -4.3f, 1.2f, 4.3f, -5.5f, 8.5f)
        val PauseLeft = floatArrayOf(-6.5f, -8f, -2f, -8f, -2f, 8f, -6.5f, 8f)
        val PlayRight = floatArrayOf(1f, -4.4f, 8f, 0f, 8f, 0f, 1f, 4.4f)
        val PauseRight = floatArrayOf(2f, -8f, 6.5f, -8f, 6.5f, 8f, 2f, 8f)
    }
}
