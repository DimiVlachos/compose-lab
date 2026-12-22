package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.platform.keepSystemGesturesOff
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingColors
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingPigments as Pigments
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.charcoalrubbing_all_up
import dev.dimvlachos.lab.resources.charcoalrubbing_copied
import dev.dimvlachos.lab.resources.charcoalrubbing_copy_text
import dev.dimvlachos.lab.resources.charcoalrubbing_edit_kept
import dev.dimvlachos.lab.resources.charcoalrubbing_field
import dev.dimvlachos.lab.resources.charcoalrubbing_lift
import dev.dimvlachos.lab.resources.charcoalrubbing_lines_up
import dev.dimvlachos.lab.resources.charcoalrubbing_notes
import dev.dimvlachos.lab.resources.charcoalrubbing_photo
import dev.dimvlachos.lab.resources.charcoalrubbing_put_away
import dev.dimvlachos.lab.resources.charcoalrubbing_reading
import dev.dimvlachos.lab.resources.charcoalrubbing_rub_all
import dev.dimvlachos.lab.resources.charcoalrubbing_rub_hint
import dev.dimvlachos.lab.resources.charcoalrubbing_rubbing
import dev.dimvlachos.lab.resources.charcoalrubbing_said_all_read
import dev.dimvlachos.lab.resources.charcoalrubbing_said_copied
import dev.dimvlachos.lab.resources.charcoalrubbing_said_draped
import dev.dimvlachos.lab.resources.charcoalrubbing_said_nothing
import dev.dimvlachos.lab.resources.charcoalrubbing_said_put_away
import dev.dimvlachos.lab.resources.charcoalrubbing_said_read
import dev.dimvlachos.lab.resources.charcoalrubbing_said_words_back
import dev.dimvlachos.lab.resources.charcoalrubbing_undo
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal class CharcoalRubbingPageContent(
    val title: String,
    val date: String,
    val opening: String,
    val closing: String,
    val caption: String,
    val plaque: List<String>,
)

internal class NoteStage(
    val width: Float,
    val height: Float,
    private val keyboard: () -> Float,
    titleLine: Float,
    dateLine: Float,
    private val line: Float,
) {
    val wide = isWideStage(width.dp, height.dp)
    private val tall = height >= 660f
    private val toolsRoom = if (tall && !wide) 76f else 0f
    val tools: Float
        get() = if (keyboard() > 0f) 0f else toolsRoom

    private val column = if (wide) (width * .4f).coerceAtLeast(width - 420f) else 0f
    private val columnLeft = min(column, width / 2)

    val textLeft = columnLeft + 18f
    val textWidth = width - textLeft - 18f
    val titleY =
        when {
            wide -> 44f
            tall -> 48f
            else -> 42f
        }
    val dateY = titleY + titleLine + 1f

    val photo: Rect =
        if (wide) {
            val across = columnLeft - 24f
            val down = max(MIN_PHOTO, min(across * .86f, height - WIDE_TOP - 12f))
            Rect(16f, WIDE_TOP, 16f + across, WIDE_TOP + down)
        } else {
            val top = dateY + dateLine + if (tall) 18f else 13f
            val below = 7f + 44f + 24f + 4 * line + 24f + if (tall) 10f else 20f
            val across = width - 32f
            val down = max(MIN_PHOTO, min(across * .86f, height - toolsRoom - below - top))
            Rect(16f, top, 16f + across, top + down)
        }

    val zoom = minOf(1f, photo.width / 300f, photo.height / 180f)
    val sheet = Size(photo.width / zoom + 10f, photo.height / zoom + 11f)
    val sheetLeft = photo.left - 5f * zoom
    val sheetTop = photo.top - 5f * zoom

    val rowLeft = textLeft
    val rowWidth = width - rowLeft - 16f
    val rowTop = if (wide) dateY + dateLine + 4f else photo.bottom + 7f
    val bodyTop = rowTop + 44f

    val slide: Float
        get() {
            val up = keyboard()
            return if (up > 0f) max(0f, bodyTop + 3 * line + 8f - (height - up)) else 0f
        }

    val viewport: Float
        get() {
            val up = keyboard()
            val foot =
                when {
                    up > 0f -> up
                    wide -> 8f
                    else -> toolsRoom + if (tall) 1f else 14f
                }
            return max(0f, height - foot + slide - bodyTop)
        }

    private companion object {
        const val MIN_PHOTO = 96f

        // Under the header, with room for the paper rolled up at rest.
        const val WIDE_TOP = 57f
    }
}

internal class NoteType(
    val measurer: TextMeasurer,
    val style: TextStyle,
    val density: Density,
    val cap: Float,
)

internal class Arrival(
    val letter: PlaqueChar,
    val leave: Float,
    val target: LetterTarget,
    val inView: Boolean,
)

// Letter targets are in pixels, from the row's own top.
private class RowShape(val height: Int, val letters: List<LetterTarget>)

private class MeasuredRow(val row: NoteRow, val top: Int, val shape: RowShape)

internal class Landing(val viewport: Int, val scroll: Int, val words: List<List<Arrival>>)

private class Frozen(val charcoal: SheetCharcoal, val leaving: LeavingWords?)

internal class CharcoalRubbingArtwork(
    val relief: CharcoalRubbingRelief,
    val photo: ImageBitmap,
    val atlas: CharcoalRubbingAtlas,
    val stick: ImageBitmap,
    val warm: SheetFill,
    val scale: Float,
)

private class Dressed(
    val relief: CharcoalRubbingRelief,
    val colors: CharcoalRubbingColors,
    val paper: CharcoalRubbingPaper,
)

// Call on the main thread; what it returns belongs on a background one.
private fun prepareArtwork(
    texts: List<String>,
    measurer: TextMeasurer,
    plaqueFont: FontFamily,
    noteFont: FontFamily,
    sheet: Size,
    scale: Float,
): () -> CharcoalRubbingArtwork {
    val plaque = bakePlaque(texts, measurer, plaqueFont, sheet, scale)
    val chars = texts.joinToString("").filterNot { it == ' ' }.toSet()
    val atlas = prepareAtlas(chars, measurer, plaqueFont, noteFont)
    return {
        val relief = CharcoalRubbingRelief(plaque)
        CharcoalRubbingArtwork(
            relief = relief,
            photo = bakePhoto(relief),
            atlas = atlas(),
            stick = bakeStick(),
            warm = SheetFill(bakeSprite(Pigments.Warm)),
            scale = scale,
        )
    }
}

@Stable
internal class CharcoalRubbingNoteState(val content: CharcoalRubbingPageContent) :
    CharcoalRubbingPage {
    val note = CharcoalRubbingNoteText()
    val sheet = CharcoalRubbingState(content.plaque.size, this)
    val scroll = ScrollState(0)

    var art by mutableStateOf<CharcoalRubbingArtwork?>(null)
        private set

    private var dressed by mutableStateOf<Dressed?>(null)

    var rows by mutableStateOf<List<NoteRow>?>(null)
        private set

    // The rows that just stopped moving: unseen, but still holding their room for a few frames.
    private var leftover by mutableStateOf<List<NoteRow>?>(null)

    // Derived, so that the landing, where the rows only change hands, composes nothing.
    val composedRows by derivedStateOf { rows ?: leftover }

    private var hasBlock by mutableStateOf(false)

    val showsBlock: Boolean
        get() = rows == null && hasBlock

    val givesBlockRoom: Boolean
        get() = composedRows == null && hasBlock

    val grown by derivedStateOf {
        sheet.frame
        smooth(.04f, .55f, sheet.p)
    }

    var opensBlock by mutableStateOf(false)
        private set

    // What the field shows while its own text is still the old one.
    private var arriving by mutableStateOf<String?>(null)
    private var unwritten: List<NoteRow>? = null

    val shownText = OutputTransformation { arriving?.let { replace(0, length, it) } }

    private var holdsBack by mutableStateOf(false)

    val takesBack: Boolean
        get() = sheet.takesBack || holdsBack

    private var uncleaned = false
    private var peeled = 0f

    var stops by mutableIntStateOf(0)
        private set

    var stage: NoteStage? = null
        private set

    private var type: NoteType? = null
    private var from = 0
    private var to: Int? = null
    private var pendingScroll by mutableStateOf<Int?>(null)
    private val shapes = mutableMapOf<String, RowShape>()
    private var measured: List<MeasuredRow>? = null
    private var landing: Landing? = null
    private var frozen: Frozen? = null

    var onArt: (() -> Unit)? = null

    val ready: Boolean
        get() = art != null && paper() != null

    fun paper(): CharcoalRubbingPaper? = dressed?.takeIf { it.relief === art?.relief }?.paper

    fun dressedFor(colors: CharcoalRubbingColors): Boolean =
        dressed?.let { it.relief === art?.relief && it.colors === colors } == true

    fun dress(
        artwork: CharcoalRubbingArtwork,
        colors: CharcoalRubbingColors,
        paper: CharcoalRubbingPaper,
    ) {
        dressed = Dressed(artwork.relief, colors, paper)
    }

    fun place(stage: NoteStage, type: NoteType) {
        if (stage !== this.stage || type !== this.type) {
            shapes.clear()
            forgetRows()
        }
        this.stage = stage
        this.type = type
        layoutSheet()
    }

    // The art and its paper come together, so the photo is never drawn with one and not the other.
    fun install(
        artwork: CharcoalRubbingArtwork,
        colors: CharcoalRubbingColors,
        paper: CharcoalRubbingPaper,
    ) {
        artwork.relief.restore(content.plaque.indices.filter(sheet::isRead))
        art = artwork
        dress(artwork, colors, paper)
        frozen = null
        forgetRows()
        layoutSheet()
        sheet.artChanged()
        onArt?.also { onArt = null }?.invoke()
    }

    fun releaseArt() {
        art = null
        dressed = null
        frozen = null
        forgetRows()
    }

    private fun forgetRows() {
        measured = null
        landing = null
    }

    private fun layoutSheet() {
        val stage = stage ?: return
        val relief = art?.relief ?: return
        if (relief.plaque.size != stage.sheet) return
        sheet.layout(stage.sheet.width, stage.sheet.height, relief.lines.map { it.box })
    }

    override fun dab(x: Float, y: Float, directionX: Float, directionY: Float, press: Float) {
        wipeClean()
        art?.relief?.dab(x, y, directionX, directionY, press)
    }

    override fun darkLines(): List<Int> {
        wipeClean()
        return art?.relief?.darkLines().orEmpty()
    }

    override fun clean() {
        uncleaned = true
        frozen = null
        stops++
    }

    private fun wipeClean() {
        if (!uncleaned) return
        uncleaned = false
        art?.relief?.clean()
    }

    override fun freeze(offFlat: Boolean, taken: List<Int>) {
        if (!offFlat) {
            frozen = null
            return
        }
        if (frozen != null) return
        wipeClean()
        val relief = art?.relief?.takeIf { it.hasCharcoal } ?: return
        washCharcoal(relief)
        frozen =
            if (taken.isEmpty()) {
                Frozen(SheetCharcoal(relief.still()), null)
            } else {
                val (kept, gone) = relief.split(taken)
                Frozen(
                    SheetCharcoal(kept, gone),
                    LeavingWords(relief.lines, relief.plaque.size, taken),
                )
            }
    }

    private fun washCharcoal(relief: CharcoalRubbingRelief) {
        content.plaque.indices.forEach { relief.wash(it, sheet.wash(it)) }
    }

    override fun take(lines: List<Int>): FloatArray {
        val relief = art?.relief ?: return FloatArray(0)
        write()
        from = scroll.value
        to = null
        pendingScroll = null
        opensBlock = false
        peeled = 0f
        rows = note.rows() + lines.map { NoteRow(relief.lines[it].text, it) }
        frozen = null
        forgetRows()
        return leavesOf(lines)
    }

    override fun land() {
        val moving = rows ?: return
        pendingScroll = landing()?.scroll
        arriving = textOf(moving)
        unwritten = moving
        hasBlock = true
        holdsBack = true
        stopRows()
    }

    private fun textOf(rows: List<NoteRow>) = rows.joinToString("\n") { it.text }

    private fun write() {
        note.land(unwritten ?: return)
        unwritten = null
        arriving = null
    }

    private fun stopRows() {
        leftover = rows.takeUnless { sheet.reducedMotion }
        rows = null
        forgetRows()
        stops++
    }

    // The frame that lands the words only swaps what is drawn. The rest follows here, a piece a
    // frame, because all of it in one frame made that frame late.
    suspend fun catchUp() {
        withFrameNanos { write() }
        withFrameNanos { leftover = null }
        withFrameNanos { opensBlock = showsBlock }
        withFrameNanos { holdsBack = false }
        withFrameNanos { wipeClean() }
    }

    override fun unland(): CharcoalRubbingReturn {
        write()
        val back = note.takeBack()
        opensBlock = false
        peeled = 1f
        rows = back.rows
        from = 0
        to = scroll.value
        pendingScroll = null
        back.wiped.forEach { art?.relief?.wipe(it) }
        frozen = null
        forgetRows()
        val used = back.rows.mapNotNull { it.line }
        return CharcoalRubbingReturn(used, leavesOf(used), back.wiped.size, back.wiped)
    }

    override fun drop() {
        if (rows != null) pendingScroll = from
        frozen = null
        arriving = null
        stopRows()
        hasBlock = note.field.text.isNotEmpty()
    }

    override fun hasText(): Boolean = note.field.text.isNotEmpty()

    override fun reset() {
        write()
        note.takeBack()
        rows = null
        leftover = null
        hasBlock = note.field.text.isNotEmpty()
        opensBlock = hasBlock
        holdsBack = false
        uncleaned = false
        art?.relief?.clean()
        frozen = null
        forgetRows()
        pendingScroll = 0
    }

    private fun leavesOf(lines: List<Int>): FloatArray {
        val relief = art?.relief ?: return FloatArray(0)
        val all = letterLeaves(relief.lines, relief.plaque.size)
        return lines.flatMap { all[it].asList() }.toFloatArray()
    }

    // On the way to landing the hidden field lays out the text it is about to show.
    private fun layOutAhead() {
        val moving = rows ?: return
        val p = sheet.p
        if (p < .5f) arriving = null
        else if (p > .6f && p > peeled && arriving == null) arriving = textOf(moving)
        peeled = p
    }

    suspend fun follow() {
        layOutAhead()
        val settled = pendingScroll
        if (settled != null) {
            // A frame's callbacks run before its layout, so the second sees the block that landed.
            repeat(2) { withFrameNanos {} }
            pendingScroll = null
            scroll.scrollTo(settled)
        } else if (rows != null && sheet.p > 0f && sheet.p < 1f) {
            val end = landing() ?: return
            scroll.scrollTo((from + (end.scroll - from) * grown).roundToInt())
        }
    }

    // Lays out one row that a lift would need, and is false once there is none left.
    fun measureNext(): Boolean {
        val wanted = listOf(content.opening) + content.plaque + note.rows().map { it.text }
        shapes.keys.retainAll(wanted.toSet())
        val next = wanted.firstOrNull { it !in shapes } ?: return false
        return shape(next) != null
    }

    private fun shape(text: String): RowShape? {
        shapes[text]?.let {
            return it
        }
        val stage = stage ?: return null
        val type = type ?: return null
        val (width, left) =
            with(type.density) { stage.textWidth.dp.roundToPx() to stage.textLeft.dp.roundToPx() }
        val layout =
            type.measurer.measure(
                text = text,
                style = type.style,
                constraints = Constraints(minWidth = width, maxWidth = width),
                density = type.density,
            )
        val letters =
            if (text in content.plaque) {
                rowTargets(type.measurer, layout, Offset(left.toFloat(), 0f), type.cap)
            } else {
                emptyList()
            }
        return RowShape(layout.size.height, letters).also { shapes[text] = it }
    }

    private fun measureRows(): List<MeasuredRow>? {
        val rows = rows ?: return null
        var y = shape(content.opening)?.height ?: return null
        return rows.map { row ->
            val shape = shape(row.text) ?: return null
            MeasuredRow(row, y, shape).also { y += shape.height }
        }
    }

    fun landing(): Landing? {
        val stage = stage ?: return null
        val type = type ?: return null
        val relief = art?.relief ?: return null
        val density = type.density.density
        val (viewport, bodyTop) =
            with(type.density) { stage.viewport.dp.roundToPx() to stage.bodyTop.dp.roundToPx() }
        landing?.let { if (it.viewport == viewport) return it }
        val rows = measured ?: measureRows()?.also { measured = it } ?: return null
        val last = rows.lastOrNull { it.row.line != null }
        val end =
            to
                ?: if (last == null) {
                    from
                } else {
                    max(from, (last.top + last.shape.height + 6 * density - viewport).roundToInt())
                }
        val leaves = letterLeaves(relief.lines, relief.plaque.size)
        val words = rows.flatMap { measured ->
            val line = measured.row.line ?: return@flatMap emptyList()
            val top = measured.top - end
            val inView = top >= -density && top + measured.shape.height <= viewport + density
            val of = wordsOf(measured.row.text)
            measured.shape.letters
                .mapIndexed { c, target ->
                    of[c] to
                        Arrival(
                            letter = relief.lines[line].chars[c],
                            leave = leaves[line][c],
                            target =
                                LetterTarget(
                                    x = (target.x / density - stage.sheetLeft) / stage.zoom,
                                    baseline =
                                        ((bodyTop + top + target.baseline) / density -
                                            stage.sheetTop) / stage.zoom,
                                    cap = target.cap / density / stage.zoom,
                                ),
                            inView = inView,
                        )
                }
                .groupBy({ it.first }, { it.second })
                .values
        }
        return Landing(viewport, end, words).also { landing = it }
    }

    private fun charcoal(relief: CharcoalRubbingRelief): SheetCharcoal? {
        if (sheet.u < 1f || sheet.p > 0f) return frozen?.charcoal
        wipeClean()
        if (!relief.hasCharcoal) return null
        washCharcoal(relief)
        return SheetCharcoal(relief.commit(), live = true)
    }

    // [frame] is the stage's sheet: art baked for another size is stretched to it until the new
    // art is ready, so a resize leaves no part of the photo empty.
    fun DrawScope.drawOnSheet(colors: CharcoalRubbingColors, fade: Float, frame: Size) {
        val art = art ?: return
        val paper = paper() ?: return
        val relief = art.relief
        val size = relief.plaque.size
        val p = sheet.p
        withTransform(
            {
                scale(frame.width / size.width, frame.height / size.height, Offset.Zero)
            },
        ) {
            drawBaked(art.photo, art.scale, alpha = fade)
            val charcoal = charcoal(relief)
            faded(fade, size) {
                drawRubbingSheet(
                    pose = sheetPose(sheet.u, p, sheet.curl, size),
                    sheet = size,
                    p = p,
                    scale = art.scale,
                    lines = relief.lines,
                    washes = sheet::wash,
                    charcoal = charcoal,
                    leaving = frozen?.leaving,
                    paper = paper,
                    warm = art.warm,
                )
            }
            drawStick(art.stick, sheet.stickX, sheet.stickY, sheet.stickAngle, sheet.stick)
        }
        if (rows == null || p <= 0f) return
        val words =
            landing()?.words.orEmpty().mapNotNull { word ->
                word
                    .mapNotNull { arrival ->
                        flight(arrival.letter, arrival.leave, arrival.target, p)?.let {
                            if (arrival.inView) it else it.copy(visible = 1 - smooth(.8f, 1f, it.q))
                        }
                    }
                    .ifEmpty { null }
            }
        drawFlyingWords(words, art.atlas, photoRect(frame), paper.slip, paper.patch, colors)
    }
}

// The roll reaches past the sheet, so the layer it fades in does too.
private fun DrawScope.faded(alpha: Float, sheet: Size, draw: DrawScope.() -> Unit) {
    if (alpha >= 1f) {
        draw()
        return
    }
    drawIntoCanvas { canvas ->
        canvas.saveLayer(sheet.toRect().inflate(24f), Paint().apply { this.alpha = alpha })
        draw()
        canvas.restore()
    }
}

@Composable
internal fun rememberCharcoalRubbingNoteState(
    content: CharcoalRubbingPageContent,
): CharcoalRubbingNoteState = remember { CharcoalRubbingNoteState(content) }

private data class NoteWords(
    val copy: String,
    val rubAll: String,
    val rubbing: String,
    val lift: String,
    val undo: String,
    val rubHint: String,
    val reading: String,
    val linesUp: List<String>,
    val allUp: String,
    val copied: List<String>,
    val editKept: List<String>,
    val draped: String,
    val wordsBack: String,
    val putAway: String,
    val allRead: String,
    val read: List<String>,
    val nothing: String,
    val saidCopied: List<String>,
) {
    fun button(action: RubbingAction): String =
        when (action) {
            RubbingAction.CopyText -> copy
            RubbingAction.RubAll -> rubAll
            RubbingAction.Rubbing -> rubbing
            RubbingAction.Lift -> lift
            RubbingAction.Undo -> undo
        }

    fun status(status: RubbingStatus, caption: String): String =
        when (status) {
            RubbingStatus.Photo -> caption
            RubbingStatus.RubHint -> rubHint
            RubbingStatus.Reading -> reading
            is RubbingStatus.LinesUp -> linesUp[status.count - 1]
            RubbingStatus.AllUp -> allUp
            is RubbingStatus.Copied -> copied[status.count - 1]
            is RubbingStatus.EditKept -> editKept[status.count - 1]
        }

    fun said(event: RubbingEvent): String? =
        when (event) {
            RubbingEvent.Draped -> draped
            RubbingEvent.WordsBack -> wordsBack
            RubbingEvent.PutAway -> putAway
            RubbingEvent.AllRead -> allRead
            is RubbingEvent.Read -> read[event.line]
            RubbingEvent.NothingCopied -> nothing
            is RubbingEvent.Copied -> saidCopied[event.count - 1]
            is RubbingEvent.EditKept -> editKept[event.count - 1]
            RubbingEvent.Paper,
            RubbingEvent.Done,
            is RubbingEvent.Tick -> null
        }
}

@Composable
private fun noteWords(plaque: List<String>): NoteWords {
    val counts = 1..plaque.size
    val words =
        NoteWords(
            copy = stringResource(Res.string.charcoalrubbing_copy_text),
            rubAll = stringResource(Res.string.charcoalrubbing_rub_all),
            rubbing = stringResource(Res.string.charcoalrubbing_rubbing),
            lift = stringResource(Res.string.charcoalrubbing_lift),
            undo = stringResource(Res.string.charcoalrubbing_undo),
            rubHint = stringResource(Res.string.charcoalrubbing_rub_hint),
            reading = stringResource(Res.string.charcoalrubbing_reading),
            linesUp =
                counts.map { stringResource(Res.string.charcoalrubbing_lines_up, it, plaque.size) },
            allUp = stringResource(Res.string.charcoalrubbing_all_up),
            copied =
                counts.map { pluralStringResource(Res.plurals.charcoalrubbing_copied, it, it) },
            editKept =
                counts.map { pluralStringResource(Res.plurals.charcoalrubbing_edit_kept, it, it) },
            draped = stringResource(Res.string.charcoalrubbing_said_draped),
            wordsBack = stringResource(Res.string.charcoalrubbing_said_words_back),
            putAway = stringResource(Res.string.charcoalrubbing_said_put_away),
            allRead = stringResource(Res.string.charcoalrubbing_said_all_read),
            read = plaque.map { stringResource(Res.string.charcoalrubbing_said_read, it) },
            nothing = stringResource(Res.string.charcoalrubbing_said_nothing),
            saidCopied =
                counts.map {
                    pluralStringResource(Res.plurals.charcoalrubbing_said_copied, it, it)
                },
        )
    return remember(words) { words }
}

@Composable
internal fun CharcoalRubbingNote(
    state: CharcoalRubbingNoteState,
    colors: CharcoalRubbingColors,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotion(),
    onEvent: (RubbingEvent) -> Unit = {},
    onTouch: () -> Unit = {},
    keyboardInsets: WindowInsets = WindowInsets.ime,
) {
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val measurer =
        remember(resolver, density) {
            TextMeasurer(resolver, density, LayoutDirection.Ltr, cacheSize = 0)
        }
    val plaqueFont = plaqueFont()
    val noteFont = noteFont()
    val sans =
        FontFamily(
            Font(Res.font.instrument_sans_medium, FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, FontWeight.Bold),
        )
    val bodyStyle =
        TextStyle(
            fontFamily = noteFont,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            // A row on its own has to stand as tall as the same line inside the field.
            lineHeightStyle =
                LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            fontFeatureSettings = "\"liga\" 0, \"kern\" 0",
        )
    val type =
        remember(measurer, noteFont) {
            val cap =
                capRatio(measurer, noteFont, FontWeight.Medium) *
                    with(density) { bodyStyle.fontSize.toPx() }
            NoteType(measurer, bodyStyle, density, cap)
        }
    val words = noteWords(state.content.plaque)
    val focus = LocalFocusManager.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    SideEffect { state.sheet.reducedMotion = reducedMotion }

    var said by remember { mutableStateOf("") }
    val latestWords = rememberUpdatedState(words)
    val latestListener = rememberUpdatedState(onEvent)
    val latestTouch = rememberUpdatedState(onTouch)
    DisposableEffect(state) {
        state.sheet.onEvent = { event ->
            latestWords.value.said(event)?.let { said = it }
            latestListener.value(event)
        }
        onDispose {
            state.sheet.onEvent = {}
            state.sheet.endScripted()
        }
    }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (!state.sheet.busy) {
                    val seen = state.sheet.frame
                    snapshotFlow { state.sheet.frame }.first { it != seen }
                    last = 0L
                }
                withFrameNanos { now ->
                    val step = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.15f)
                    last = now
                    state.sheet.advance(step)
                }
            }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.sheet.frame to (state.rows == null) }.collect { state.follow() }
    }
    LaunchedEffect(state) { snapshotFlow { state.stops }.collectLatest { state.catchUp() } }

    BackRollsThePaperUp(state) { latestTouch.value() }

    // A platform may hand out new insets on a recomposition, which must not make a new stage.
    val latestKeyboard = rememberUpdatedState(keyboardInsets)
    val latestNavigation = rememberUpdatedState(WindowInsets.navigationBars)
    // Read in layout and draw, so the keyboard's animation recomposes and re-measures nothing.
    val keyboard =
        remember(density) {
            {
                val up =
                    latestKeyboard.value.getBottom(density) -
                        latestNavigation.value.getBottom(density)
                max(0, up) / density.density
            }
        }
    BoxWithConstraints(
        modifier.background(colors.page).testTag("charcoal-stage").onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown) latestTouch.value()
            false
        },
    ) {
        val titleLine = with(density) { 28.sp.toDp().value }
        val dateLine = with(density) { 16.sp.toDp().value }
        val line = with(density) { bodyStyle.lineHeight.toDp().value }
        val stage =
            remember(maxWidth, maxHeight, keyboard, density) {
                NoteStage(maxWidth.value, maxHeight.value, keyboard, titleLine, dateLine, line)
            }
        val latestStage = rememberUpdatedState(stage)
        val scale = min(density.density, 2f)
        SideEffect { state.place(stage, type) }
        // A row a frame, ahead of the lift: laid out together they made its first frame late.
        LaunchedEffect(state, stage, type) {
            snapshotFlow {
                if (state.sheet.mode == RubbingMode.Draped) state.note.field.text.toString()
                else null
            }
                .collectLatest {
                    do {
                        val more = withFrameNanos { state.measureNext() }
                    } while (more)
                }
        }

        if (LocalInspectionMode.current) {
            // A preview draws one frame, so its art is baked in it.
            remember(stage, colors) {
                state.place(stage, type)
                val artwork =
                    prepareArtwork(
                        state.content.plaque,
                        measurer,
                        plaqueFont,
                        noteFont,
                        stage.sheet,
                        scale,
                    )()
                state.install(artwork, colors, bakeSheetPaper(artwork.relief, colors))
            }
        } else {
            val latestColors = rememberUpdatedState(colors)
            LaunchedEffect(state, stage.sheet, scale) {
                val kept = state.art
                if (kept != null && kept.relief.plaque.size == stage.sheet && kept.scale == scale) {
                    return@LaunchedEffect
                }
                val bake =
                    prepareArtwork(
                        state.content.plaque,
                        measurer,
                        plaqueFont,
                        noteFont,
                        stage.sheet,
                        scale,
                    )
                val tint = latestColors.value
                val (artwork, paper) =
                    withContext(Dispatchers.Default) {
                        val artwork = bake()
                        artwork to bakeSheetPaper(artwork.relief, tint)
                    }
                state.install(artwork, tint, paper)
            }
            val art = state.art
            LaunchedEffect(state, art, colors) {
                if (art == null || state.dressedFor(colors)) return@LaunchedEffect
                val paper = withContext(Dispatchers.Default) { bakeSheetPaper(art.relief, colors) }
                state.dress(art, colors, paper)
            }
        }
        val fade = remember { Animatable(if (state.ready) 1f else 0f) }
        LaunchedEffect(state.ready) { if (state.ready) fade.animateTo(1f, tween(200)) }
        val inspection = LocalInspectionMode.current

        Box(
            Modifier.fillMaxSize()
                .pointerInput(state) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        latestTouch.value()
                    }
                }
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        // Taken as they are at the touch: the page slides as the keyboard leaves.
                        val at = latestStage.value
                        val slid = at.slide
                        fun x(position: Offset) =
                            (position.x / density.density - at.sheetLeft) / at.zoom
                        fun y(position: Offset) =
                            (position.y / density.density + slid - at.sheetTop) / at.zoom
                        val id = down.id.value.toInt()
                        val taken =
                            state.sheet.press(
                                x(down.position),
                                y(down.position),
                                id,
                                down.uptimeMillis,
                            )
                        if (!taken) return@awaitEachGesture
                        focus.clearFocus()
                        down.consume()
                        var released = false
                        try {
                            while (!released) {
                                val change =
                                    awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                        ?: break
                                // The lift is no move: one would cut the speed the finger left at.
                                if (change.pressed) {
                                    state.sheet.drag(
                                        x(change.position),
                                        y(change.position),
                                        id,
                                        change.uptimeMillis,
                                    )
                                } else {
                                    state.sheet.release(id, change.uptimeMillis)
                                    released = true
                                }
                                change.consume()
                            }
                        } finally {
                            if (!released) state.sheet.release(id, null)
                        }
                    }
                },
        ) {
            val slide = Modifier.offset { IntOffset(0, -stage.slide.dp.roundToPx()) }
            Box(Modifier.fillMaxSize().then(slide)) {
                BasicText(
                    state.content.title,
                    Modifier.offset(stage.textLeft.dp, stage.titleY.dp)
                        .width(stage.textWidth.dp)
                        .semantics { heading() },
                    style =
                        TextStyle(
                            fontFamily = sans,
                            fontWeight = FontWeight.Bold,
                            fontSize = 23.sp,
                            lineHeight = 28.sp,
                            letterSpacing = (-.01).em,
                        ),
                    color = { colors.ink },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    state.content.date,
                    Modifier.offset(stage.textLeft.dp, stage.dateY.dp),
                    style =
                        TextStyle(fontFamily = noteFont, fontSize = 12.5.sp, lineHeight = 16.sp),
                    color = { colors.muted },
                    maxLines = 1,
                )
                val photo = stringResource(Res.string.charcoalrubbing_photo)
                Box(
                    Modifier.offset(stage.photo.left.dp, stage.photo.top.dp)
                        .size(stage.photo.width.dp, stage.photo.height.dp)
                        .testTag("charcoal-photo")
                        .semantics {
                            contentDescription = photo
                            role = Role.Image
                        },
                )
                RubbingBand(state, stage)
                Row(
                    Modifier.offset(stage.rowLeft.dp, (stage.rowTop - 2f).dp)
                        .size(stage.rowWidth.dp, 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusLine(state, words, colors, noteFont, Modifier.weight(1f))
                    ActionButton(state, words, colors, sans) { latestTouch.value() }
                }
                Box(
                    Modifier.offset(stage.textLeft.dp, stage.bodyTop.dp)
                        .width(stage.textWidth.dp)
                        .viewport(stage)
                        .testTag("charcoal-body")
                        .clipToBounds(),
                ) {
                    Body(state, colors, bodyStyle) { latestTouch.value() }
                }
                Canvas(Modifier.fillMaxSize()) {
                    state.sheet.frame
                    val shown = if (inspection) 1f else fade.value
                    val pixels = this.density
                    translate(stage.sheetLeft * pixels, stage.sheetTop * pixels) {
                        withTransform(
                            { scale(pixels * stage.zoom, pixels * stage.zoom, Offset.Zero) },
                        ) {
                            if (shown < 1f) drawPlate(stage.sheet)
                            with(state) { drawOnSheet(colors, shown, stage.sheet) }
                        }
                    }
                }
            }
            Header(state, colors, sans) {
                latestTouch.value()
                focus.clearFocus()
                state.sheet.putAway()
            }
            val tools by remember(stage) { derivedStateOf { stage.tools > 0f } }
            if (tools) {
                Tools(colors, Modifier.align(Alignment.BottomCenter))
            }
            Box(
                Modifier.size(1.dp).testTag("charcoal-said").semantics {
                    liveRegion = LiveRegionMode.Polite
                    if (said.isNotEmpty()) contentDescription = said
                },
            )
        }
    }
}

@Composable
private fun BackRollsThePaperUp(state: CharcoalRubbingNoteState, onTouch: () -> Unit) {
    val latestTouch = rememberUpdatedState(onTouch)
    val back = rememberNavigationEventState(NavigationEventInfo.None)
    val takesBack by remember(state) { derivedStateOf { state.takesBack } }
    NavigationBackHandler(
        state = back,
        isBackEnabled = takesBack,
        onBackCancelled = { state.sheet.backCancelled() },
        onBackCompleted = {
            latestTouch.value()
            state.sheet.backCompleted()
        },
    )
    LaunchedEffect(state, back) {
        snapshotFlow {
            (back.transitionState as? NavigationEventTransitionState.InProgress)
                ?.latestEvent
                ?.progress
        }
            .filterNotNull()
            .collect {
                latestTouch.value()
                state.sheet.backProgressed(it)
            }
    }
}

// Follows a value some frames late, so that one change of the sheet is not all composed at once.
@Composable
private fun <T> trailing(
    sheet: CharcoalRubbingState,
    frames: Int,
    value: CharcoalRubbingState.() -> T,
): State<T> {
    val shown = remember(sheet) { mutableStateOf(sheet.value()) }
    LaunchedEffect(shown) {
        snapshotFlow { sheet.value() }
            .collectLatest {
                repeat(frames) { withFrameNanos {} }
                shown.value = it
            }
    }
    return shown
}

@Composable
private fun RubbingBand(state: CharcoalRubbingNoteState, stage: NoteStage) {
    val down by trailing(state.sheet, 4) { canPutAway }
    if (!down) return
    val lines = state.art?.relief?.lines ?: return
    val top = stage.sheetTop + lines.first().box.top * stage.zoom
    val bottom = stage.sheetTop + lines.last().box.bottom * stage.zoom
    Box(
        Modifier.offset(stage.sheetLeft.dp, top.dp)
            .size((stage.sheet.width * stage.zoom).dp, (bottom - top).dp)
            .keepSystemGesturesOff(),
    )
}

@Composable
private fun StatusLine(
    state: CharcoalRubbingNoteState,
    words: NoteWords,
    colors: CharcoalRubbingColors,
    font: FontFamily,
    modifier: Modifier,
) {
    val status by trailing(state.sheet, 2) { status }
    BasicText(
        words.status(status, state.content.caption),
        modifier.testTag("charcoal-status"),
        style = TextStyle(fontFamily = font, fontSize = 13.sp),
        color = { colors.muted },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ActionButton(
    state: CharcoalRubbingNoteState,
    words: NoteWords,
    colors: CharcoalRubbingColors,
    font: FontFamily,
    onTouch: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val action by trailing(state.sheet, 3) { action }
    PillButton(
        label = words.button(action),
        enabled = state.ready,
        font = font,
        colors = colors,
        modifier = Modifier.testTag("charcoal-action"),
    ) {
        onTouch()
        focus.clearFocus()
        state.sheet.act()
    }
}

private fun Modifier.viewport(stage: NoteStage): Modifier = layout { measurable, constraints ->
    val height = stage.viewport.dp.roundToPx()
    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(placeable.width, height) { placeable.place(0, 0) }
}

@Composable
private fun Body(
    state: CharcoalRubbingNoteState,
    colors: CharcoalRubbingColors,
    style: TextStyle,
    onFocus: () -> Unit,
) {
    Page(state) {
        BasicText(
            state.content.opening,
            Modifier.fillMaxWidth(),
            style = style,
            color = { colors.ink },
        )
        Box {
            MovingRows(state, colors, style)
            Block(state) { Field(state, colors, style, onFocus) }
        }
        BasicText(
            state.content.closing,
            Modifier.fillMaxWidth(),
            style = style,
            color = { colors.ink },
        )
    }
}

@Composable
private fun Page(state: CharcoalRubbingNoteState, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(state.scroll, enabled = state.composedRows == null),
    ) {
        content()
    }
}

@Composable
private fun MovingRows(
    state: CharcoalRubbingNoteState,
    colors: CharcoalRubbingColors,
    style: TextStyle,
) {
    val rows = state.composedRows ?: return
    Column(Modifier.graphicsLayer { alpha = if (state.rows == null) 0f else 1f }) {
        for (row in rows) {
            BasicText(
                row.text,
                Modifier.fillMaxWidth()
                    .testTag("charcoal-row")
                    .then(if (row.line != null) Modifier.opening(state) else Modifier),
                style = style,
                color = { colors.ink },
            )
        }
    }
}

// The field is composed, laid out and drawn before the words land, and waits out of the clipped
// page's sight and touch: any of that in the landing frame made it late. Landing only moves it in.
@Composable
private fun Block(state: CharcoalRubbingNoteState, content: @Composable () -> Unit) {
    val open = state.opensBlock
    Box(
        Modifier.then(if (open) Modifier else Modifier.clearAndSetSemantics {})
            .focusProperties { canFocus = open }
            .layout { measurable, constraints ->
                val field = measurable.measure(constraints)
                layout(field.width, if (state.givesBlockRoom) field.height else 0) {
                    field.place(0, 0)
                }
            }
            .graphicsLayer { translationX = if (state.showsBlock) 0f else 2 * size.width },
    ) {
        content()
    }
}

@Composable
private fun Field(
    state: CharcoalRubbingNoteState,
    colors: CharcoalRubbingColors,
    style: TextStyle,
    onFocus: () -> Unit,
) {
    val label = stringResource(Res.string.charcoalrubbing_field)
    BasicTextField(
        state = state.note.field,
        modifier =
            Modifier.fillMaxWidth()
                .testTag("charcoal-field")
                .onFocusChanged { if (it.isFocused) onFocus() }
                .semantics { contentDescription = label },
        inputTransformation = state.note,
        outputTransformation = state.shownText,
        textStyle = style.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.accent),
    )
}

private fun Modifier.opening(state: CharcoalRubbingNoteState): Modifier =
    layout { measurable, constraints ->
        val row = measurable.measure(constraints)
        val height = (row.height * state.grown).roundToInt()
        layout(row.width, height) { row.place(0, 0) }
    }
    .drawWithContent {}

@Composable
private fun PillButton(
    label: String,
    enabled: Boolean,
    font: FontFamily,
    colors: CharcoalRubbingColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .height(48.dp)
            .widthIn(min = 48.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            Modifier.background(
                    if (pressed) lerp(colors.chip, colors.accent, .14f) else colors.chip,
                    RoundedCornerShape(16.dp),
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
            style =
                TextStyle(
                    fontFamily = font,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                ),
            color = { colors.accent },
            maxLines = 1,
        )
    }
}

@Composable
private fun Header(
    state: CharcoalRubbingNoteState,
    colors: CharcoalRubbingColors,
    font: FontFamily,
    onPutAway: () -> Unit,
) {
    val style = TextStyle(fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    val away = state.sheet.canPutAway
    val shown by animateFloatAsState(if (away) 1f else 0f, tween(300))
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(Modifier.fillMaxWidth().height(44.dp).background(colors.page)) {
        BasicText(
            stringResource(Res.string.charcoalrubbing_notes),
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp).clearAndSetSemantics {},
            style = style,
            color = { colors.accent },
        )
        Box(
            Modifier.align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .requiredHeight(48.dp)
                .widthIn(min = 48.dp)
                .graphicsLayer { alpha = shown }
                .then(
                    if (away) {
                        Modifier.testTag("charcoal-away")
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Button,
                                onClick = onPutAway,
                            )
                    } else {
                        Modifier.clearAndSetSemantics {}
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                stringResource(Res.string.charcoalrubbing_put_away),
                Modifier.background(
                        if (pressed) colors.chip else colors.page,
                        RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                style = style,
                color = { colors.accent },
            )
        }
    }
}

private val ToolPaths =
    listOf(
        "M4 6l1.5 1.5L8 5M4 12.5L5.5 14 8 11.5M4 19l1.5 1.5L8 18M12 6.5h8M12 13h8M12 19.5h8",
        "M4 8h3l2-3h6l2 3h3v11H4zM15 13a3 3 0 1 1-6 0a3 3 0 1 1 6 0z",
        "M5 19l1-4L16 5l3 3L9 18zM14 7l3 3",
        "M19 12v7H5V5h7M10 14l1-3 8-8 2 2-8 8z",
    )

@Composable
private fun Tools(colors: CharcoalRubbingColors, modifier: Modifier) {
    val paths = remember { ToolPaths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.fillMaxWidth().height(76.dp).background(colors.page)) {
        drawRect(colors.line, size = Size(size.width, 1.dp.toPx()))
        val icon = 24.dp.toPx()
        val side = 30.dp.toPx()
        val gap = (size.width - 2 * side - paths.size * icon) / (paths.size - 1)
        val top = 1.dp.toPx() + (size.height - 1.dp.toPx() - 28.dp.toPx() - icon) / 2
        paths.forEachIndexed { i, path ->
            translate(side + i * (icon + gap), top) {
                val dp = this@Canvas.density
                withTransform({ scale(dp, dp, Offset.Zero) }) {
                    drawPath(
                        path,
                        colors.accent,
                        style = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawPlate(sheet: Size) {
    val photo = photoRect(sheet)
    drawRoundRect(Pigments.StonePlate, photo.topLeft, photo.size, CornerRadius(13f, 13f))
    val plate = photo.deflate(15f)
    drawRoundRect(Pigments.BronzePlate, plate.topLeft, plate.size, CornerRadius(8f, 8f))
}

private val PreviewContent =
    CharcoalRubbingPageContent(
        title = "Vermont, day three",
        date = "Saturday, October 10",
        opening = "On the east railing, under the maple:",
        closing = "Ask June if she has the old photo.",
        caption = "Photo · 2:14 PM",
        plaque =
            listOf("WREN MILL BRIDGE", "LAID BY HAND, 1887", "IT HAS OUTLASTED", "ELEVEN FLOODS"),
    )

private enum class Shown {
    Rest,
    Rubbed,
    Copied,
}

@Composable
private fun NotePreview(shown: Shown, colors: CharcoalRubbingColors) {
    val state = remember {
        CharcoalRubbingNoteState(PreviewContent).also { state ->
            state.onArt = {
                if (shown != Shown.Rest) {
                    state.sheet.reducedMotion = true
                    state.sheet.drape()
                    state.sheet.rubAll()
                    state.sheet.advance(.1f)
                    if (shown == Shown.Copied) state.sheet.lift()
                }
            }
        }
    }
    CharcoalRubbingNote(state, colors, Modifier.fillMaxSize(), reducedMotion = true)
}

@Preview(widthDp = 412, heightDp = 780)
@Composable
private fun RestingNotePreview() {
    NotePreview(Shown.Rest, CharcoalRubbingColors.Light)
}

@Preview(widthDp = 412, heightDp = 780)
@Composable
private fun CopiedNoteDarkPreview() {
    NotePreview(Shown.Copied, CharcoalRubbingColors.Dark)
}

@Preview(widthDp = 800, heightDp = 360)
@Composable
private fun WideRubbedNotePreview() {
    NotePreview(Shown.Rubbed, CharcoalRubbingColors.Light)
}

@Preview(widthDp = 320, heightDp = 270)
@Composable
private fun SmallCopiedNotePreview() {
    NotePreview(Shown.Copied, CharcoalRubbingColors.Light)
}
