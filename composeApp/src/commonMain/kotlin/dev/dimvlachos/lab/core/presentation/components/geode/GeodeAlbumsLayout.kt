package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

internal const val GeodeCells = 6
internal const val GeodePebbleCell = 3
internal const val GeodeLabelHeight = 40f
internal const val GeodeTabHeight = 72f

private const val Gap = 12f
private const val SideRoom = 16f
private const val TitleShare = .28f

// An open stone's height in units, halves, lips and all.
private const val OpenHeight = 3.25f

// All in dp but stone and photo, which are in px. A wide stage puts the title in a column at the
// left, has no tabs and lays a lifted photo's caption beside it.
internal class GeodeAlbumsLayout(
    val wide: Boolean,
    val titleWidth: Float,
    val cells: List<Rect>,
    val area: Rect,
    val photo: Rect,
    val caption: Rect,
    val stone: GeodeLayout,
)

internal fun geodeAlbumsLayout(width: Float, height: Float, dp: Float): GeodeAlbumsLayout {
    val wide = width > height
    val titleWidth = if (wide) (width * TitleShare).coerceIn(96f, 168f) else width
    val columns = if (wide) 3 else 2
    val rows = GeodeCells / columns
    val area =
        if (wide) Rect(titleWidth, 8f, width - 8f, height - 8f)
        else Rect(8f, 104f, width - 8f, height - GeodeTabHeight - 8f)
    val left = if (wide) titleWidth else SideRoom
    val right = if (wide) width - 12f else width - SideRoom
    val cellWidth = (right - left - Gap * (columns - 1)) / columns
    val room = (area.height - 6f) / rows - GeodeLabelHeight
    val cellHeight = minOf(room, cellWidth * 1.12f).coerceAtLeast(24f)
    val top =
        if (wide) area.top + (area.height - rows * (cellHeight + GeodeLabelHeight)) / 2f
        else area.top + 4f
    val cells =
        List(GeodeCells) {
            Rect(
                Offset(
                    left + it % columns * (cellWidth + Gap),
                    top + it / columns * (cellHeight + GeodeLabelHeight),
                ),
                Size(cellWidth, cellHeight),
            )
        }
    val photo: Rect
    val caption: Rect
    if (wide) {
        val words = minOf(160f, area.width * .4f)
        val tall = minOf(area.height - 16f, (area.width - words - 24f) * 1.25f)
        val across = tall * .8f
        val from = area.center.x - (across + Gap + words) / 2f
        photo = Rect(Offset(from, area.center.y - tall / 2f), Size(across, tall))
        caption = Rect(photo.right + Gap, photo.top, photo.right + Gap + words, photo.bottom)
    } else {
        photo = geodeLiftRect(area, 1f)
        caption = Rect(area.left, photo.bottom + Gap, area.right, photo.bottom + Gap + 50f)
    }
    val cell = cells[GeodePebbleCell]
    val stone =
        GeodeLayout(
            cell = cell * dp,
            area = area * dp,
            restUnit = geodeRestUnit(cell.size) * dp,
            openUnit = minOf(geodeOpenUnit(area.width * dp, dp), area.height * dp / OpenHeight),
            cellRadius = 14f * dp,
            areaRadius = 24f * dp,
        )
    return GeodeAlbumsLayout(wide, titleWidth, cells, area, photo * dp, caption, stone)
}

// Android leaves an app no more than this much of an edge to keep from its own gestures.
private const val KeepOffTall = 200f

// What the system's back swipe stays off, in dp: the pebble's cell while it is shut, and while a
// finger pushes a half, a band of the stone about where it set out.
internal fun GeodeAlbumsLayout.keepOff(closed: Boolean, pushAt: Float?): Rect? {
    if (pushAt == null) return if (closed) cells[GeodePebbleCell] else null
    val top =
        (pushAt - KeepOffTall / 2f).coerceIn(area.top, maxOf(area.top, area.bottom - KeepOffTall))
    return Rect(area.left, top, area.right, minOf(area.bottom, top + KeepOffTall))
}

internal operator fun Rect.times(by: Float): Rect =
    Rect(left * by, top * by, right * by, bottom * by)
