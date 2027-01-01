package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal const val CameraDistance = 780f
internal const val PagePad = 5f

internal const val HoleAcross = .6f

internal const val TopBarHeight = 44f
internal const val TitleLine = 30f
internal const val TextLine = 21f
internal const val FootHeight = 48f

// The page's print ignores the font size; the lines around it stop following it here.
internal const val MaxFontScale = 1.3f

internal const val LampEdge = 7f

private const val Peek = 1.25f
private const val TallPeek = 1.6f
private const val Bend = .035f

// Where a bend folds back on itself the two roots meet, and rounding can take them as none.
private const val Grazing = 1e-5f
private const val Side = 18f
private const val TextEnd = 12f
private const val StatusBar = 28f
private const val WideMargin = 10f
private const val WidestPage = 520f
private const val Pi = PI.toFloat()

internal fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

// Every set has five marks, so that one set can move into another.
internal enum class FoldSet(
    val creases: FloatArray,
    val marks: FloatArray,
    val punchRow: Int,
    val stackWeeks: Float,
) {
    Weekly(
        floatArrayOf(0f, 1f, 2f, 3f, 4f, 5f, 6f),
        floatArrayOf(1f, 2f, 3f, 4f, 5f),
        0,
        1f,
    ),
    TwoWeeksFirst(
        floatArrayOf(0f, 1.5f, 3.5f, 5.5f, 6f),
        floatArrayOf(1.5f, 1.5f, 3.5f, 3.5f, 5.5f),
        0,
        1.5f,
    ),
    TwoWeeksSecond(
        floatArrayOf(0f, 1f, 2.5f, 4.5f, 6f),
        floatArrayOf(1f, 2.5f, 2.5f, 4.5f, 4.5f),
        1,
        1.5f,
    );

    val everyOther: Boolean
        get() = this != Weekly

    val firstFold: Int
        get() = if (this == TwoWeeksSecond) 1 else 0

    val tailRow: Float
        get() = creases[creases.size - 2]

    companion object {
        // Every other week counts from the event's own week.
        fun of(everyOther: Boolean, eventWeek: Int): FoldSet =
            when {
                !everyOther -> Weekly
                eventWeek % 2 == 1 -> TwoWeeksSecond
                else -> TwoWeeksFirst
            }
    }
}

internal class CalendarStage(
    val width: Float,
    val height: Float,
    val insetLeft: Float = 0f,
    val insetRight: Float = 0f,
    val insetBottom: Float = 0f,
    fontScale: Float = 1f,
) {
    val fontScale = min(fontScale, MaxFontScale)
    val wide = isWideStage(width.dp, height.dp)

    // The prototype's room to spare, on a screen that has a status bar above this stage.
    private val roomy = if (wide) 0f else ((height + StatusBar - 588) / 200).coerceIn(0f, 1f)
    private val wideText = (width * .38f).coerceIn(300f, 360f)

    val textLeft = insetLeft + Side
    val textRight = if (wide) insetLeft + wideText - 6 else width - insetRight - TextEnd

    val topBarTop = 4 + 8 * roomy
    val titleTop = topBarTop + TopBarHeight + 4 * roomy
    val whenTop = titleTop + TitleLine * this.fontScale + 1
    val ruleTop = whenTop + (TextLine + 1) * this.fontScale

    private val footGap = if (wide) max(12f, insetBottom + 4) else max(28f, insetBottom + 8)
    val footTop = height - footGap - (FootHeight - 2) - 6 * roomy
    val hintTop = footTop + 2 - (TextLine + 9) * this.fontScale - 4 * roomy

    val header = if (wide) 36f else 47 + 9 * roomy
    val ledgeHeight = if (wide) 26f else 36f

    private val areaLeft = insetLeft + wideText + 12
    private val areaRight = width - insetRight - Side
    val pageWidth =
        if (wide) min(areaRight - areaLeft, WidestPage)
        else width - insetLeft - insetRight - 2 * Side
    val pageLeft = if (wide) areaLeft + (areaRight - areaLeft - pageWidth) / 2 else insetLeft + Side
    val cellWidth = (pageWidth - 2 * PagePad) / January2027.Days

    private val below = ruleTop + TextLine * this.fontScale + 14 + 6 * roomy
    private val above = hintTop - 12
    private val room =
        if (wide) height - insetBottom - 2 * WideMargin - header - ledgeHeight
        else above - below - header - ledgeHeight

    val week = (room / January2027.Weeks).coerceIn(if (wide) 29f else 34f, 68f)
    val top =
        if (wide) WideMargin + max(0f, room - January2027.Weeks * week) * .5f
        else below + max(0f, room - 6 - January2027.Weeks * week) * .45f
    val y0 = top + header
    val bottom = y0 + January2027.Weeks * week
    val ledge = bottom + ledgeHeight

    val lampLeft = pageLeft - LampEdge
    val lampTop = top - LampEdge
    val lampRight = pageLeft + pageWidth + LampEdge
    val lampBottom = ledge + LampEdge

    val cx = pageLeft + pageWidth / 2
    val cy = y0 + week * 1.6f
    val holeRadius = (min(cellWidth, week) * .225f).coerceIn(8f, 12.5f)
    val dotRadius = holeRadius - .7f

    fun colX(day: Int): Float = pageLeft + PagePad + (day + HoleAcross) * cellWidth

    fun colAt(x: Float): Int =
        floor((x - pageLeft - PagePad) / cellWidth).toInt().coerceIn(0, January2027.Days - 1)

    fun cellAt(x: Float, y: Float): CalendarCell? {
        val row = floor((y - y0) / week).toInt()
        return if (row in 0 until January2027.Weeks) CalendarCell(row, colAt(x)) else null
    }

    // A finger this far beside the page still takes hold of it.
    val sheetLeft = pageLeft - Side
    val sheetRight = pageLeft + pageWidth + Side

    fun onSheet(x: Float, y: Float): Boolean =
        y > top - 8 && y < ledge + 10 && x > sheetLeft && x < sheetRight

    fun stackTop(set: FoldSet): Float = y0 + week * set.punchRow

    fun stackBottom(set: FoldSet): Float = stackTop(set) + week * set.stackWeeks

    fun onStack(set: FoldSet, y: Float): Boolean {
        val top = stackTop(set)
        // Above a stack that starts on the second week is the flat first one, which isn't on it.
        val slack = if (set.punchRow == 0) 10f else 0f
        return y > top - slack && y < max(stackBottom(set), top + 44) + 8
    }

    fun toolY(set: FoldSet, y: Float): Float {
        val middle = y0 + week * (set.punchRow + .5f)
        return middle + (y - middle).coerceIn(-week * .06f, week * .06f)
    }
}

internal class FoldPanel {
    var index = 0
    var foldIndex = 0
    var angle = 0f
    var length = 0f
    var from = 0f
    var to = 0f
    var y = 0f
    var z = 0f
    var dy = 0f
    var dz = 0f
    var peek = 0f
    var bow = 0f
}

internal class Projected {
    var x = 0f
    var y = 0f
    var w = 1f
    var angle = 0f
    var panel = 0
}

internal class PaperHit {
    var row = 0f
    var x = 0f
    var edge = 0f
    var w = 1f
}

internal fun CalendarStage.project(x: Float, y: Float, z: Float, peek: Float, out: Projected) {
    val w = (CameraDistance + z) / CameraDistance
    out.x = cx + (x - cx) / w
    out.y = cy + (y - cy) / w + peek
    out.w = w
}

internal class FoldedPage {
    private val panels = Array(January2027.Weeks) { FoldPanel() }
    private val scratch = Projected()
    lateinit var stage: CalendarStage
        private set

    var foldSet = FoldSet.Weekly
        private set

    var f = 0f
        private set

    var size = 0
        private set

    operator fun get(index: Int): FoldPanel = panels[index]

    fun fold(stage: CalendarStage, f: Float, set: FoldSet): FoldedPage {
        this.stage = stage
        this.foldSet = set
        this.f = f
        val phi = Pi * f
        val lean = phi / 2 * (1 - smooth(.4f, 1f, f))
        val peek = Peek * smooth(.75f, 1f, f) * if (set.everyOther) TallPeek else 1f
        val creases = set.creases
        var y = stage.y0
        var z = 0f
        size = creases.size - 1
        for (i in 0 until size) {
            val fold = i - set.firstFold
            val odd = fold > 0 && fold % 2 == 1
            val panel = panels[i]
            panel.index = i
            panel.foldIndex = max(fold, -1)
            panel.angle = if (fold < 0) 0f else if (odd) phi - lean else -lean
            panel.length = (creases[i + 1] - creases[i]) * stage.week
            panel.from = creases[i]
            panel.to = creases[i + 1]
            panel.y = y
            panel.z = z
            panel.dy = panel.length * cos(panel.angle)
            panel.dz = panel.length * sin(panel.angle)
            panel.peek = max(fold, 0) * peek
            panel.bow = if (fold < 0) 0f else (if (odd) -1 else 1) * Bend * panel.length * sin(phi)
            y += panel.dy
            z += panel.dz
        }
        return this
    }

    fun panelAt(row: Float): FoldPanel {
        for (i in 0 until size) if (row <= panels[i].to) return panels[i]
        return panels[size - 1]
    }

    fun onPaper(x: Float, row: Float, out: Projected): Projected {
        val panel = panelAt(row)
        val t = (row - panel.from) / (panel.to - panel.from)
        stage.project(x, panel.y + panel.dy * t, panel.z + panel.dz * t, panel.peek, out)
        out.angle = panel.angle
        out.panel = panel.index
        return out
    }

    fun screenY(row: Float): Float = onPaper(stage.cx, row, scratch).y

    fun hit(panel: FoldPanel, sx: Float, sy: Float, out: PaperHit): Boolean {
        val s = sy - panel.peek - stage.cy
        val t =
            (s * (1 + panel.z / CameraDistance) - (panel.y - stage.cy)) /
                (panel.dy - s * panel.dz / CameraDistance)
        if (!(t > 0 && t < 1)) return false
        found(panel, sx, t, panel.z + panel.dz * t, out)
        return true
    }

    // Solves the bend as the sheet shader does, so the two agree.
    fun sight(panel: FoldPanel, sx: Float, sy: Float, out: PaperHit): Boolean {
        val s = sy - panel.peek - stage.cy
        val sinA = sin(panel.angle)
        val cosA = cos(panel.angle)
        val k = 4 * panel.bow * (s * cosA / CameraDistance + sinA)
        val a = -k
        val b = k + s * panel.dz / CameraDistance - panel.dy
        val c = s * (1 + panel.z / CameraDistance) - (panel.y - stage.cy)
        val disc = b * b - 4 * a * c
        if (disc < -Grazing * b * b) return false
        // The form that subtracts nothing from its like: the other loses everything near a = 0.
        val sum = -b - (if (b < 0) -1f else 1f) * sqrt(max(disc, 0f))
        var t = Float.NaN
        var z = Float.MAX_VALUE
        fun offer(root: Float) {
            if (!(root >= 0 && root <= 1)) return
            val depth = panel.z + panel.dz * root + cosA * panel.bow * 4 * root * (1 - root)
            if (depth < z) {
                z = depth
                t = root
            }
        }
        offer(2 * c / sum)
        if (abs(a) > 1e-6f) offer(sum / (2 * a))
        if (t.isNaN()) return false
        found(panel, sx, t, z, out)
        return true
    }

    private fun found(panel: FoldPanel, sx: Float, t: Float, z: Float, out: PaperHit) {
        out.w = 1 + z / CameraDistance
        out.row = lerp(panel.from, panel.to, t)
        out.x = stage.cx + (sx - stage.cx) * out.w
        out.edge = min(t, 1 - t) * panel.length
    }
}

// Near the open page the held row first dips, so only the rising side is searched.
internal fun solve(
    stage: CalendarStage,
    set: FoldSet,
    y: Float,
    row: Float,
    page: FoldedPage,
): Float {
    var low = 0f
    var high = 1f
    repeat(22) {
        val middle = (low + high) / 2
        if (page.fold(stage, middle, set).screenY(row) > y) low = middle else high = middle
    }
    return (low + high) / 2
}

internal inline fun punchThrough(
    stage: CalendarStage,
    set: FoldSet,
    y: Float,
    page: FoldedPage,
    layer: (row: Float) -> Unit,
) {
    // A short week leaves the print little room, so the hole goes a touch lower.
    val at = stage.toolY(set, y) + if (stage.week < 46) stage.week * .04f else 0f
    page.fold(stage, 1f, set)
    for (i in 0 until page.size) {
        val panel = page[i]
        val t = (at - panel.y) / panel.dy
        if (t <= 0 || t >= 1) continue
        layer(lerp(panel.from, panel.to, t))
    }
}

internal class HoleLight {
    var x = 0f
    var y = 0f
    var radius = 0f
    var strength = 0f
    var dx = 0f
    var dy = 0f
    var squash = 1f
    var panel = 0
    lateinit var hole: PunchedHole
}

internal class Lights {
    private val all = Array(January2027.Cells) { HoleLight() }
    var count = 0
        private set

    private val at = Projected()
    private val hit = PaperHit()

    operator fun get(index: Int): HoleLight = all[index]

    // How clear the paper is at a point of one layer: 1 in the middle of an open hole.
    private fun clearAt(
        stage: CalendarStage,
        holes: Array<PunchedHole?>,
        row: Float,
        x: Float,
    ): Float {
        val week = floor(row).toInt().coerceIn(0, January2027.Weeks - 1)
        val day = floor((x - stage.pageLeft - PagePad) / stage.cellWidth).toInt()
        if (day < 0 || day >= January2027.Days) return 0f
        val hole = holes[CalendarCell(week, day).index] ?: return 0f
        val away = hypot(x - stage.colX(day), (row - week - hole.v) * stage.week)
        val radius = stage.holeRadius
        return hole.openness * (1 - smooth(.55f * radius, 1.5f * radius, away))
    }

    fun find(page: FoldedPage, holes: Array<PunchedHole?>) {
        val stage = page.stage
        count = 0
        for (hole in holes) {
            hole ?: continue
            page.onPaper(stage.colX(hole.cell.day), hole.cell.week + hole.v, at)
            var strength = hole.openness + (1 - hole.openness) * .1f * hole.seam * hole.open
            for (i in 0 until page.size) {
                if (i == at.panel) continue
                if (!page.hit(page[i], at.x, at.y, hit)) continue
                val cover = smooth(0f, stage.week * .12f, hit.edge)
                strength *=
                    if (i < at.panel) 1 - cover
                    else 1 - cover * (1 - clearAt(stage, holes, hit.row, hit.x))
            }
            strength *= smooth(stage.y0 - 3, stage.y0 + 3, at.y)
            if (strength < .01f) continue
            val dx = at.x - (stage.cx + stage.pageWidth * .55f)
            val dy = at.y - (stage.top - stage.week * 6) + sin(at.angle) * stage.week * 3
            val length = hypot(dx, dy).takeIf { it > 0 } ?: 1f
            val light = all[count++]
            light.x = at.x
            light.y = at.y
            light.radius = stage.holeRadius / at.w
            light.strength = strength
            light.dx = dx / length
            light.dy = dy / length
            light.squash = abs(cos(at.angle))
            light.panel = at.panel
            light.hole = hole
        }
    }
}

internal fun lightsOf(page: FoldedPage, holes: Array<PunchedHole?>, out: Lights) =
    out.find(page, holes)
