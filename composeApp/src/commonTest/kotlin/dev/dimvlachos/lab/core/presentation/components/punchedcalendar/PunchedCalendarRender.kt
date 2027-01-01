package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.ui.PunchedCalendarColors

internal val Small = CalendarStage(280f, 560f)
internal const val SurfaceWidth = 280
internal const val SurfaceHeight = 480

internal val PrintedWords =
    PageText("January", "2027", listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"))

// Nothing printed or lit on this paper has red, which tells it from the lamp.
internal val BluePaper =
    PunchedCalendarColors(
        background = Color.Black,
        ink = Color.Blue,
        muted = Color.Blue,
        segment = Color.Blue,
        segmentMuted = Color.Blue,
        selected = Color.Blue,
        paper = Color.Blue,
        print = Color.Blue,
        faint = Color.Blue,
        red = Color.Blue,
        dark = false,
    )

internal val WhitePaper =
    PunchedCalendarColors(
        background = Color.Black,
        ink = Color.Black,
        muted = Color.Black,
        segment = Color.Black,
        segmentMuted = Color.Black,
        selected = Color.Black,
        paper = Color.White,
        print = Color.Black,
        faint = Color.Black,
        red = Color.Black,
        dark = false,
    )

internal fun red(pixel: Int) = pixel shr 16 and 255

internal fun green(pixel: Int) = pixel shr 8 and 255

internal fun blue(pixel: Int) = pixel and 255

internal fun IntArray.at(x: Float, y: Float): Int = this[y.toInt() * SurfaceWidth + x.toInt()]

@OptIn(ExperimentalTestApi::class)
internal fun withPrint(check: (measurer: TextMeasurer, fonts: PunchedCalendarFonts) -> Unit) =
    runComposeUiTest {
        lateinit var measurer: TextMeasurer
        lateinit var fonts: PunchedCalendarFonts
        setContent {
            measurer = rememberTextMeasurer()
            fonts = punchedCalendarFonts()
        }
        waitForIdle()
        check(measurer, fonts)
    }

internal fun rendered(
    width: Int = SurfaceWidth,
    height: Int = SurfaceHeight,
    scale: Float = 1f,
    draw: DrawScope.() -> Unit,
): IntArray {
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        Density(1f),
        LayoutDirection.Ltr,
        Canvas(bitmap),
        Size(width.toFloat(), height.toFloat()),
    ) {
        drawRect(Color.Black)
        drawContext.transform.scale(scale, scale, Offset.Zero)
        draw()
    }
    return IntArray(width * height).also { bitmap.readPixels(it) }
}

internal fun pose(stage: CalendarStage, f: Float, set: FoldSet = FoldSet.Weekly): PageScene {
    val scene = PageScene()
    scene.f = f
    scene.foldSet = set
    set.marks.copyInto(scene.marks)
    scene.lamp = 0f
    scene.ringDrawn = 0f
    scene.refold(stage)
    return scene
}

internal fun PageScene.punchOpen(
    stage: CalendarStage,
    week: Int,
    day: Int,
    v: Float = .5f,
): PunchedHole {
    val cell = CalendarCell(week, day)
    val hole = PunchedHole(cell, v, PaperDot(cell.index), foldSet)
    hole.open = 1f
    hole.dot.place = DotPlace.In
    holes[cell.index] = hole
    refold(stage)
    return hole
}
