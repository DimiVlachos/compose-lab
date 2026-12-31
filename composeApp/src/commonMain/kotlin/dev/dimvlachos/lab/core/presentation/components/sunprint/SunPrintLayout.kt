package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal const val FernAspect = 1.32f

internal const val SunReady = .62f

internal const val ArtPad = 16f

private const val BodySize = 15.5f

// Words smaller than this would not print well, so a full sheet takes no more messages.
private const val SmallestPrinted = 10.8f
private const val LargestScale = 1.24f
private const val ChatGap = 7f

internal enum class PrintPicture {
    Fern,
}

internal data class PrintMessage(
    val id: String,
    val author: String,
    val mine: Boolean,
    val text: String?,
    val picture: PrintPicture? = null,
)

// In the paper's own dp.
internal data class Placed(val x: Float, val y: Float, val scale: Float, val rotation: Float)

internal data class BlockSize(val width: Float, val height: Float)

// [height] above the paper, [film] how far turned to clear film, [away] how far gone from the chat.
internal data class MessagePose(
    val x: Float,
    val y: Float,
    val scale: Float,
    val rotation: Float,
    val height: Float,
    val reveal: Float,
    val visible: Boolean,
    val film: Float,
    val away: Float,
)

internal fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun ease(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

internal fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// The prototype's header, with 6 dp more above it to clear the shadow of the bar it stands under.
internal const val HeadTop = 6f
private const val Head = 58f

// [head] grows with large text, and everything under it moves down as much.
internal data class SunPrintStage(val width: Float, val height: Float, val head: Float = Head) {
    private val grown = head - Head

    val headMiddle: Float = 20f + HeadTop + grown / 2f
    val wide: Boolean = isWideStage(width.dp, height.dp)

    val column: Float = if (wide) (width * .19f).coerceIn(132f, 148f) else 0f

    val bar: Float = if (wide) 0f else 84f
    val sky: Float = (if (wide) 62f else 114f) + grown
    val printHead: Float = (if (wide) 62f else 64f) + grown
    val paperWidth: Float = width - column
    val paperHeight: Float = height - sky - bar
    val trackLeft: Float = if (wide) (width * .44f).coerceIn(290f, 330f) else 56f
    val trackRight: Float = width - 56f
    private val sunLow = (if (wide) 44f else 89f) + grown
    private val sunArc = if (wide) 8f else 18f

    fun sunAt(sun: Float): Offset =
        Offset(lerp(trackLeft, trackRight, sun), sunLow - sunArc * sin(PI.toFloat() * sun))
}

internal data class Sheet(val x: Float, val y: Float, val scale: Float, val off: Float) {
    fun screenX(paperX: Float, stage: SunPrintStage): Float =
        x + (paperX - stage.paperWidth / 2f) * scale

    fun screenY(paperY: Float, stage: SunPrintStage): Float =
        y + off + (paperY - stage.paperHeight / 2f) * scale
}

internal fun sheetAt(stage: SunPrintStage, card: Float, pulled: Float): Sheet {
    val c = ease(card)
    return Sheet(
        x = stage.paperWidth / 2f,
        y =
            lerp(
                stage.sky + stage.paperHeight / 2f,
                stage.printHead + (stage.height - stage.bar - stage.printHead) / 2f,
                c,
            ),
        scale = lerp(1f, .92f, c),
        off = pulled * (stage.height - stage.printHead + 10f),
    )
}

internal fun headHeight(stage: SunPrintStage, laid: Float, card: Float): Float =
    lerp(stage.head, lerp(stage.sky, stage.printHead, ease(card)), ease(laid))

internal data class SunPose(val x: Float, val y: Float, val radius: Float, val open: Float)

// The sun is also the contact's picture in the chat.
internal fun sunPose(
    stage: SunPrintStage,
    sun: Float,
    laid: Float,
    card: Float,
    nudge: Float,
): SunPose {
    val e = ease(laid)
    val c = ease(card)
    val a = stage.sunAt(sun)
    val x = lerp(a.x, stage.width - 42f, c)
    val y = lerp(a.y, stage.headMiddle + 1f, c)
    // It goes home over the top of the title, not through it.
    val lift = 40f * sin(PI.toFloat() * kotlin.math.sqrt(e)) * ((x - 90f) / 120f).coerceIn(0f, 1f)
    val radius =
        lerp(19f, lerp(21f, 14f, c), e) * (1f + .16f * sin(nudge * PI.toFloat() * 2f) * nudge)
    return SunPose(lerp(64f, x, e), lerp(stage.headMiddle, y, e) - lift, radius, e)
}

// [index] counts from 1, the date label being 0.
internal data class SheetBlock(
    val index: Int,
    val width: Float,
    val height: Float,
    val fern: Boolean,
    val mine: Boolean,
)

internal fun pinned(index: Int): Float = (index * 7 % 5 - 2) / 2f

private class Room(
    val across: Float,
    val down: Float,
    val scale: Float,
    val textHeight: Float,
    val gap: Float,
    val fernColumn: Float,
)

private fun room(stage: SunPrintStage, list: List<SheetBlock>): Room {
    val across = stage.paperWidth - 56f
    val down = stage.paperHeight - 76f
    val fern = list.any { it.fern }
    val text = list.filter { !it.fern }
    val widest = max(1f, text.maxOfOrNull { it.width } ?: 1f)
    val textHeight = text.fold(0f) { sum, it -> sum + it.height }
    val gap = if (list.size > 4) 9f else 14f
    if (stage.wide && fern && text.isNotEmpty()) {
        val fernColumn = min(across * .42f, down * FernAspect)
        val scale =
            minOf(
                LargestScale,
                (across - fernColumn - 16f) / widest,
                (down - gap * (text.size - 1)) / max(1f, textHeight),
            )
        return Room(across, down, max(.05f, scale), textHeight, gap, fernColumn)
    }
    val fernLeast = if (fern) min(150f, down * .4f) * (if (text.size > 3) .62f else 1f) else 0f
    val scale =
        minOf(
            LargestScale,
            across / widest,
            (down - gap * (list.size - 1) - fernLeast) / max(1f, textHeight),
        )
    return Room(across, down, max(.05f, scale), textHeight, gap, 0f)
}

internal fun fits(stage: SunPrintStage, list: List<SheetBlock>): Boolean =
    list.all { it.fern } || BodySize * room(stage, list).scale >= SmallestPrinted

internal fun compose(stage: SunPrintStage, list: List<SheetBlock>): Map<Int, Placed> {
    if (list.isEmpty()) return emptyMap()
    val room = room(stage, list)
    val placed = mutableMapOf<Int, Placed>()
    var column = list
    var left = 28f
    var across = room.across
    if (room.fernColumn > 0f) {
        val fern = list.first { it.fern }
        val fernHeight = min(room.down, room.fernColumn / FernAspect)
        placed[fern.index] =
            place(
                fern,
                28f + room.fernColumn / 2f,
                stage.paperHeight / 2f,
                fernHeight / fern.height,
            )
        column = list.filter { !it.fern }
        left = 28f + room.fernColumn + 16f
        across = room.across - room.fernColumn - 16f
    }
    val fern = column.firstOrNull { it.fern }
    val fernHeight =
        if (fern != null) {
            max(
                0f,
                min(
                    room.down - room.textHeight * room.scale - room.gap * (column.size - 1),
                    across * .98f / FernAspect,
                ),
            )
        } else {
            0f
        }
    val used = (if (column.any { !it.fern }) room.textHeight * room.scale else 0f) + fernHeight
    val gap = if (column.size > 1) min(30f, (room.down - used) / (column.size - 1)) else 0f
    var y = (stage.paperHeight - used - gap * (column.size - 1)) / 2f
    for (m in column) {
        val scale = if (m.fern) fernHeight / m.height else room.scale
        val h = m.height * scale
        val slack = across - m.width * scale
        val u =
            when {
                column.size == 1 -> .5f
                m.fern -> .5f
                m.mine -> .94f
                else -> .06f
            }
        val x = left + m.width * scale / 2f + slack * (u + pinned(m.index) * .05f).coerceIn(0f, 1f)
        placed[m.index] = place(m, x, y + h / 2f, scale)
        y += h + gap
    }
    return placed
}

private fun place(m: SheetBlock, x: Float, y: Float, scale: Float): Placed {
    val way = if (m.fern) 1f else if (m.mine) -1f else 1f
    return Placed(x, y, scale, way * (.012f + .008f * abs(pinned(m.index))))
}

internal class ChatPlaces(
    // The date label first, then each message.
    val rows: FloatArray,
    val fern: BlockSize,
    val overflow: Float,
)

internal fun placeChat(
    stage: SunPrintStage,
    label: BlockSize,
    sizes: List<BlockSize>,
    fernAt: Int,
): ChatPlaces {
    val room = stage.height - stage.bar - 10f - stage.head - 8f
    var rest = 0f
    for (i in sizes.indices) if (i > fernAt) rest += sizes[i].height + ChatGap
    val fernHeight =
        (room - rest - 4f)
            .coerceAtMost((stage.height * .255f).coerceIn(118f, 240f))
            .coerceAtLeast(118f)
    val fern = BlockSize(fernHeight * FernAspect, fernHeight)
    val rows = FloatArray(sizes.size + 1)
    var y = stage.height - stage.bar - 12f
    for (i in sizes.lastIndex downTo 0) {
        val h = if (i == fernAt) fern.height else sizes[i].height
        rows[i + 1] = y - h / 2f
        y -= h + ChatGap
    }
    rows[0] = y - label.height / 2f
    y -= label.height
    return ChatPlaces(rows, fern, max(0f, stage.head + 10f - y - 6f))
}

// Above the sheet at 0, well past its foot at 1.
internal fun frontAt(rinse: Float, paperHeight: Float): Float = -62f + rinse * (paperHeight + 262f)

internal class Story(
    val stage: SunPrintStage,
    val laid: Float,
    val picking: Float,
    val rinse: Float,
    val card: Float,
    val pulled: Float,
    val time: Float,
    val scroll: Float,
    val count: Int,
) {
    val sheet: Sheet = sheetAt(stage, card, pulled)

    val front: Float = frontAt(rinse, stage.paperHeight)
}

internal class Look(
    val index: Int,
    val size: BlockSize,
    val row: Float,
    val mine: Boolean,
    val fern: Boolean,
    val selected: Boolean,
    val check: Float,
    val press: Float,
    val placed: Placed?,
    val out: Boolean,
    val outBy: Float,
    val side: Int,
    val dx: Float,
    val dy: Float,
)

private fun flight(story: Story, index: Int): Float =
    ease((story.laid * 1.22f - index.toFloat() / story.count * .22f).coerceIn(0f, 1f))

internal fun labelPose(story: Story, size: BlockSize, row: Float): MessagePose {
    val e = flight(story, 0)
    val x = story.stage.paperWidth / 2f
    return MessagePose(
        x = x,
        y = lerp(row + story.scroll, story.stage.head - 40f, e),
        scale = 1f,
        rotation = 0f,
        height = 0f,
        reveal = 1f,
        visible = size.width > 0f,
        film = 0f,
        away = e,
    )
}

// One continuous function of the state, so that nothing ever jumps.
internal fun poseOf(story: Story, m: Look): MessagePose {
    val stage = story.stage
    val e = flight(story, m.index)
    val picking = ease(story.picking)
    val w = m.size.width
    val h = m.size.height
    val chatX = if (m.mine) stage.paperWidth - 14f - w / 2f else 14f + picking * 32f + w / 2f
    val chatY = m.row + story.scroll
    val chatScale = (1f - .035f * m.press) * (1f + .015f * m.check * picking)
    val way = if (m.side != 0) m.side else if (m.mine) 1 else -1
    val offX = if (way > 0) stage.width + w / 2f + 46f else -w / 2f - 46f
    var x = lerp(chatX, offX, e)
    var y = lerp(chatY, chatY + 26f, e)
    var scale = chatScale
    var rotation = way * .13f * e
    var height = sin(PI.toFloat() * e) * .5f
    var reveal = 1f
    var visible = true
    val b = m.placed
    if (m.selected && b != null) {
        val s = story.sheet
        val half = h * b.scale / 2f
        var px = b.x
        var py = b.y
        var turn = b.rotation
        var lift = .1f
        if (story.rinse < 1f && story.rinse > 0f) {
            val f = smooth(py - half - 14f, py + half * .6f + 34f, story.front)
            val lead = pinned(m.index) * 16f
            py = lerp(py, max(py, story.front + lead + 6f), f)
            px += f * pinned(m.index) * 26f + sin(story.time * 1.9f + m.index) * 3f * f
            turn += f * (pinned(m.index) * .11f + sin(story.time * 1.5f + m.index * 2) * .025f)
            lift += f * .34f
        }
        val peel = s.off * (1f - smooth(.09f, .30f, story.pulled))
        val onX = s.screenX(px, stage)
        val onY = s.y + peel + (py - stage.paperHeight / 2f) * s.scale
        val onScale = b.scale * s.scale
        val u = ease(m.outBy)
        val lx = lerp(chatX, onX, e)
        val ly = lerp(chatY, onY, e)
        val lk = lerp(chatScale, onScale, e)
        val lr = lerp(0f, turn, e)
        val lz = lift * e + sin(PI.toFloat() * e) * .6f
        val carried = min(1f, hypot(m.dx, m.dy) / 40f)
        x = lerp(lx, x, u) + m.dx
        y = lerp(ly, y, u) + m.dy
        scale = lerp(lk, scale, u)
        rotation = lerp(lr, rotation, u) + m.dx.coerceIn(-140f, 140f) * .0011f
        height = lerp(lz, height, u) + carried * .5f * (1f - u)
        if (story.rinse >= 1f) {
            reveal = if (story.pulled > 0f) smooth(0f, .12f, story.pulled) * 1.0001f else 0f
            visible = story.pulled > 0f || m.out
            if (m.out) reveal = 1f
        }
    }
    val film = if (m.fern || !m.selected) 0f else e * (1f - story.pulled)
    return MessagePose(x, y, scale, rotation, height, reveal, visible, film, e)
}
