package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

internal enum class GlassTab {
    Home,
    Explore,
    Saved,
    You,
}

internal enum class GlassCopy {
    Title,
    Name,
    Place,
    CaughtUp,
    SavedTitle,
    SavedAuthor,
    NothingSaved,
    SavedHint,
    ProfileName,
    ProfileBio,
    PhotoCount,
    Followers,
    DoorTitle,
    DoorLine,
    Row,
}

internal enum class GlassMark {
    Avatar,
    Like,
    More,
    Face,
}

internal fun interface GlassMeasure {
    fun height(copy: GlassCopy, index: Int, width: Float): Float
}

internal class GlassInsets(val left: Float = 0f, val right: Float = 0f, val bottom: Float = 0f)

internal class PhotoPlace(val photo: Int, val rect: Rect, val crop: Float)

internal class WordPlace(val copy: GlassCopy, val photo: Int, val rect: Rect)

internal class MarkPlace(val mark: GlassMark, val photo: Int, val rect: Rect)

internal class GlassPage(
    val height: Float,
    val photos: List<PhotoPlace>,
    val words: List<WordPlace> = emptyList(),
    val marks: List<MarkPlace> = emptyList(),
)

internal data class RibbedGlassLayout(
    val width: Float,
    val height: Float,
    val wide: Boolean,
    val top: Rect,
    val title: Rect,
    val me: Rect,
    val bar: Rect,
    val tabs: List<Rect>,
    val door: Rect,
    val doorOverBars: Boolean,
    val doorTitle: Rect,
    val doorLine: Rect,
    val close: Rect,
    val rows: List<Rect>,
    val rowPad: Float,
    val rowGap: Float,
    val doorContent: Float,
    val grip: Float,
    val pages: List<GlassPage>,
)

internal const val GlassPageGap = 12f

private const val TopHeight = 52f
private const val BarHeight = 64f
private const val BarSide = 12f
private const val BarFoot = 18f
private const val OverSystemBar = 6f
private const val DoorLeft = 26f
private const val DoorUnderTop = 14f
private const val DoorOverBar = 14f
private const val RowHeight = 50f
private const val CloseTop = 10f
private const val CloseSize = 44f
private const val UnderClose = 4f
private const val UnderRows = 10f
private const val ShortestDoor = CloseTop + CloseSize + UnderClose + RowHeight + UnderRows
private const val WideBar = 276f
private const val WideDoor = 340f
// Narrower than this, as in split screen, the tab bar and the door can't stand side by side.
private const val WideFrom = 640f
private const val Gap = 3f
internal const val RowIcon = 24f

private const val Unwrapped = 10_000f

private fun rect(left: Float, top: Float, width: Float, height: Float) =
    Rect(left, top, left + width, top + height)

private class Sheet(
    val width: Float,
    val height: Float,
    val wide: Boolean,
    val insets: GlassInsets,
    val measure: GlassMeasure,
) {
    // A taller system bar lifts the tab bar, so a page ends that much higher.
    val foot = max(BarFoot, insets.bottom + OverSystemBar)
    val lift = foot - BarFoot

    fun words(copy: GlassCopy, photo: Int, left: Float, top: Float, width: Float): WordPlace =
        WordPlace(copy, photo, rect(left, top, width, measure.height(copy, photo, width)))
}

internal fun ribbedGlassLayout(
    width: Float,
    height: Float,
    insets: GlassInsets,
    saved: List<Int>,
    measure: GlassMeasure,
): RibbedGlassLayout {
    val wide = width >= WideFrom && isWideStage(width.dp, height.dp)
    val sheet = Sheet(width, height, wide, insets, measure)
    val me = rect(width - insets.right - 56f, 2f, 44f, 44f)
    val titleLeft = insets.left + 20f
    val titleWidth = me.left - 8f - titleLeft
    val titleHeight = min(measure.height(GlassCopy.Title, 0, titleWidth), TopHeight)
    val titleTop = max(0f, (TopHeight - titleHeight) / 2f - 2f)

    val barWidth = if (wide) WideBar else width - insets.left - insets.right - 2 * BarSide
    val bar = rect(insets.left + BarSide, height - sheet.foot - BarHeight, barWidth, BarHeight)
    val tabs = List(4) { rect(bar.left + it * bar.width / 4, bar.top + 3f, bar.width / 4, 61f) }

    val doorLeft = if (wide) width - insets.right - WideDoor else insets.left + DoorLeft
    val doorTop = TopHeight + DoorUnderTop
    val barFoot = height - sheet.foot
    val doorFoot = if (wide) barFoot else bar.top - DoorOverBar
    // A stage too short for a door between the bars has it over them.
    val doorOverBars = doorFoot - doorTop < ShortestDoor
    val door =
        if (doorOverBars) {
            val foot = max(0f, barFoot)
            Rect(doorLeft, (foot - ShortestDoor).coerceIn(0f, doorTop), width, foot)
        } else {
            Rect(doorLeft, doorTop, width, doorFoot)
        }
    val content = door.width - insets.right
    val close = rect(content - 54f, CloseTop, CloseSize, CloseSize)
    val titleSpan = close.left - 24f
    val doorTitle = rect(24f, 20f, titleSpan, measure.height(GlassCopy.DoorTitle, 0, titleSpan))
    val doorLine =
        rect(
            24f,
            doorTitle.bottom + 2f,
            titleSpan,
            measure.height(GlassCopy.DoorLine, 0, titleSpan),
        )

    // Beside the tab bar there is room for two rows of two, not for four.
    val columns = if (wide) 2 else 1
    val rowWidth = (content - 20f) / columns
    val rowPad = if (wide) 8f else 16f
    val rowGap = if (wide) 10f else 14f
    val labelWidth = rowWidth - 2 * rowPad - RowIcon - rowGap
    val lines =
        (0 until 4 step columns).map { first ->
            (first until first + columns).maxOf {
                max(RowHeight, measure.height(GlassCopy.Row, it, labelWidth) + 6f)
            }
        }
    val stack = lines.sum()
    val headerBottom = max(doorLine.bottom, close.bottom)
    val rowsTop = max(door.height - UnderRows - stack, headerBottom + UnderClose)
    val rows =
        List(4) { i ->
            val line = i / columns
            rect(
                8f + (i % columns) * rowWidth,
                rowsTop + lines.take(line).sum(),
                rowWidth,
                lines[line],
            )
        }
    val doorContent = max(door.height, rowsTop + stack + UnderRows)
    val header = max(82f, headerBottom + 13f)
    val free = door.height - header - (stack + 12f)
    val grip = door.top + if (free >= 60f) header + free / 2 else door.height / 2

    return RibbedGlassLayout(
        width = width,
        height = height,
        wide = wide,
        top = Rect(0f, 0f, width, TopHeight),
        title = rect(titleLeft, titleTop, titleWidth, titleHeight),
        me = me,
        bar = bar,
        tabs = tabs,
        door = door,
        doorOverBars = doorOverBars,
        doorTitle = doorTitle,
        doorLine = doorLine,
        close = close,
        rows = rows,
        rowPad = rowPad,
        rowGap = rowGap,
        doorContent = doorContent,
        grip = grip,
        pages = listOf(sheet.home(), sheet.explore(), sheet.saved(saved), sheet.you()),
    )
}

internal fun RibbedGlassLayout.withSaved(
    saved: List<Int>,
    insets: GlassInsets,
    measure: GlassMeasure,
): RibbedGlassLayout {
    val page = Sheet(width, height, wide, insets, measure).saved(saved)
    return copy(
        pages = GlassTab.entries.map { if (it == GlassTab.Saved) page else pages[it.ordinal] },
    )
}

private fun Sheet.home(): GlassPage {
    val shots =
        listOf(
            GlassShot.Citrus,
            GlassShot.Tulips,
            GlassShot.Pool,
            GlassShot.Balloons,
            GlassShot.Beach,
        )
    val columns = if (wide) 2 else 1
    val cell = (width - (columns - 1) * Gap) / columns
    val photoHeight = round(cell * 1.05f)
    val photos = ArrayList<PhotoPlace>()
    val words = ArrayList<WordPlace>()
    val marks = ArrayList<MarkPlace>()
    var y = 0f
    for (row in shots.chunked(columns)) {
        val caption = y + photoHeight
        var captionHeight = 64f
        row.forEachIndexed { column, shot ->
            val photo = shot.ordinal
            val x = column * (cell + Gap)
            val left = x + if (column == 0) insets.left else 0f
            val right = x + cell - if (column == columns - 1) insets.right else 0f
            val crop =
                when (shot) {
                    GlassShot.Tulips -> 1f
                    GlassShot.Pool -> .4f
                    else -> 0f
                }
            photos += PhotoPlace(photo, rect(x, y, cell, photoHeight), crop)
            marks += MarkPlace(GlassMark.Avatar, photo, rect(left + 16f, caption + 14f, 36f, 36f))
            marks += MarkPlace(GlassMark.Like, photo, rect(right - 103f, caption + 9f, 46f, 46f))
            marks += MarkPlace(GlassMark.More, photo, rect(right - 55f, caption + 9f, 46f, 46f))
            val textLeft = left + 62f
            val textWidth = right - 107f - textLeft
            val name = words(GlassCopy.Name, photo, textLeft, caption + 12f, textWidth)
            val place = words(GlassCopy.Place, photo, textLeft, name.rect.bottom, textWidth)
            words += name
            words += place
            captionHeight = max(captionHeight, place.rect.bottom - caption + 13f)
        }
        y = caption + captionHeight
    }
    val end =
        words(
            GlassCopy.CaughtUp,
            0,
            insets.left + 16f,
            y + 22f,
            width - insets.left - insets.right - 32f,
        )
    words += end
    return GlassPage(max(y + 150f, end.rect.bottom + 100f) + lift, photos, words, marks)
}

private fun Sheet.explore(): GlassPage {
    val a = round((width - Gap) * .64f)
    val b = width - Gap - a
    val photos = ArrayList<PhotoPlace>()
    fun place(shot: GlassShot, x: Float, y: Float, w: Float, h: Float, crop: Float = .5f) {
        photos += PhotoPlace(shot.ordinal, rect(x, y, w, h), crop)
    }
    var y = 0f
    var h = round(width * 1.02f)
    var upper = round(h * .55f)
    place(GlassShot.Balloons, 0f, y, a, h, .1f)
    place(GlassShot.Rain, a + Gap, y, b, upper)
    place(GlassShot.Pool, a + Gap, y + upper + Gap, b, h - upper - Gap)
    y += h + Gap
    h = round(width * .58f)
    place(GlassShot.Beach, 0f, y, width, h, .55f)
    y += h + Gap
    h = round(width * .9f)
    upper = round(h * .5f)
    place(GlassShot.Citrus, 0f, y, b, upper)
    place(GlassShot.Canyon, 0f, y + upper + Gap, b, h - upper - Gap)
    place(GlassShot.Aurora, b + Gap, y, a, h, .8f)
    y += h + Gap
    h = round(width * .7f)
    place(GlassShot.Lake, 0f, y, a, h, .6f)
    place(GlassShot.Tulips, a + Gap, y, b, h, .9f)
    return GlassPage(max(height, y + h + 96f + lift), photos)
}

private fun Sheet.saved(saved: List<Int>): GlassPage {
    if (saved.isEmpty()) {
        val span = width - insets.left - insets.right - 32f
        val left = insets.left + 16f
        val none = words(GlassCopy.NothingSaved, 0, left, min(220f, height * .3f), span)
        val top = max(none.rect.top + 30f, none.rect.bottom + 5f)
        val hint = words(GlassCopy.SavedHint, 0, left, top, span)
        val page = max(height, hint.rect.bottom + 90f + lift)
        return GlassPage(page, emptyList(), listOf(none, hint))
    }
    val w = (width - Gap) / 2
    val y = floatArrayOf(0f, 0f)
    val photos = ArrayList<PhotoPlace>()
    val words = ArrayList<WordPlace>()
    saved.forEachIndexed { i, photo ->
        val column = i % 2
        val x = column * (w + Gap)
        val h = round(w * if (i == 0 || i == 3) 1.5f else 1.25f) + if (i < 2) 40f else 0f
        photos += PhotoPlace(photo, rect(x, y[column], w, h), .5f)
        val textLeft = x + 12f + if (column == 0) insets.left else 0f
        val textWidth = x + w - 12f - textLeft - if (column == 1) insets.right else 0f
        val title = words(GlassCopy.SavedTitle, photo, textLeft, y[column] + h + 9f, textWidth)
        val author = words(GlassCopy.SavedAuthor, photo, textLeft, title.rect.bottom, textWidth)
        words += title
        words += author
        y[column] += h + max(60f, author.rect.bottom - title.rect.top + 22f)
    }
    return GlassPage(max(height, max(y[0], y[1]) + 90f + lift), photos, words)
}

private fun Sheet.you(): GlassPage {
    val cover = round(width * .74f)
    val left = insets.left + 16f
    val span = width - insets.left - insets.right - 32f
    val photos = ArrayList<PhotoPlace>()
    photos += PhotoPlace(GlassShot.Lake.ordinal, rect(0f, 0f, width, cover), .52f)
    val marks =
        listOf(
            MarkPlace(GlassMark.Face, GlassShot.Lake.ordinal, rect(left, cover - 38f, 76f, 76f)),
        )

    fun fits(copy: GlassCopy, w: Float) =
        measure.height(copy, 0, w) <= measure.height(copy, 0, Unwrapped)
    val countLeft = insets.left + 112f
    val followersLeft = insets.left + 198f
    val followersWidth = width - insets.right - 8f - followersLeft
    val beside =
        fits(GlassCopy.PhotoCount, followersLeft - countLeft - 4f) &&
            fits(GlassCopy.Followers, followersWidth)
    val count =
        words(
            GlassCopy.PhotoCount,
            0,
            countLeft,
            cover + 10f,
            if (beside) followersLeft - countLeft - 4f else width - insets.right - 8f - countLeft,
        )
    val followers =
        if (beside) {
            words(GlassCopy.Followers, 0, followersLeft, cover + 10f, followersWidth)
        } else {
            words(GlassCopy.Followers, 0, countLeft, count.rect.bottom, count.rect.width)
        }
    val nameTop = max(cover + 46f, followers.rect.bottom + 16f)
    val name = words(GlassCopy.ProfileName, 0, left, nameTop, span)
    val bio = words(GlassCopy.ProfileBio, 0, left, name.rect.bottom + 3f, span)

    val top = max(nameTop + 68f, bio.rect.bottom + 17f)
    val w = (width - Gap) / 2
    val h = round(w * 1.1f)
    listOf(GlassShot.Aurora, GlassShot.Canyon, GlassShot.Beach, GlassShot.Balloons)
        .forEachIndexed { i, shot ->
            val crop = if (shot == GlassShot.Aurora) .9f else .3f
            val at = rect((i % 2) * (w + Gap), top + (i / 2) * (h + Gap), w, h)
            photos += PhotoPlace(shot.ordinal, at, crop)
        }
    val page = max(height, top + 2 * h + 100f + lift)
    return GlassPage(page, photos, listOf(count, followers, name, bio), marks)
}
