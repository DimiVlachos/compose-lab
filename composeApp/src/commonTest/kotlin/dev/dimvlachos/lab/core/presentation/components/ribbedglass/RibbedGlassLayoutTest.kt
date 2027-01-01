package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.ui.geometry.Rect
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.resources.Res
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.ExperimentalResourceApi

private val Stages = listOf(411f to 803f, 360f to 588f, 411f to 731f, 640f to 270f)
private val Scales = listOf(1f, 2f)
private val Saved = listOf(GlassShot.Lake, GlassShot.Pool, GlassShot.Canyon, GlassShot.Beach)

// A stand-in for the text measurer: the prototype's type sizes and longest words, wrapped by an
// average glyph width.
private fun measureAt(scale: Float) = GlassMeasure { copy, _, width ->
    val (size, line, text) =
        when (copy) {
            GlassCopy.Title -> Triple(25f, 40f, "Overlook")
            GlassCopy.Name -> Triple(15f, 21f, "Hannah Whitlock")
            GlassCopy.Place -> Triple(13f, 18f, "Mount Vernon, Washington")
            GlassCopy.CaughtUp -> Triple(14f, 20f, "You are all caught up")
            GlassCopy.SavedTitle -> Triple(14f, 20f, "Last light on the ridge")
            GlassCopy.SavedAuthor -> Triple(13f, 18f, "Rosa Delgado")
            GlassCopy.NothingSaved -> Triple(18f, 25f, "Nothing saved yet")
            GlassCopy.SavedHint -> Triple(14f, 20f, "Photos you save will show up here.")
            GlassCopy.ProfileName -> Triple(22f, 28f, "June Alder")
            GlassCopy.ProfileBio -> Triple(14f, 20f, "Cold mornings, long drives. Bend, Oregon")
            GlassCopy.PhotoCount -> Triple(14f, 20f, "148 photos")
            GlassCopy.Followers -> Triple(14f, 20f, "2,310 followers")
            GlassCopy.DoorTitle -> Triple(22f, 27f, "Saturday market haul")
            GlassCopy.DoorLine -> Triple(14f, 20f, "Rosa Delgado, Ojai")
            GlassCopy.Row -> Triple(16f, 22f, "Reported, thank you")
        }
    val grown = if (copy == GlassCopy.Title) min(scale, 1.5f) else scale
    line * grown * ceil(text.length * size * grown * .52f / width).coerceAtLeast(1f)
}

private fun layoutOf(
    width: Float,
    height: Float,
    scale: Float = 1f,
    saved: List<GlassShot> = Saved,
    insets: GlassInsets = GlassInsets(),
) = ribbedGlassLayout(width, height, insets, saved.map { it.ordinal }, measureAt(scale))

private class Named(val name: String, val rect: Rect)

private fun assertApart(things: List<Named>, where: String) {
    for ((i, a) in things.withIndex()) {
        for (b in things.drop(i + 1)) {
            val over = a.rect.intersect(b.rect)
            assertTrue(
                over.width <= .01f || over.height <= .01f,
                "$where: ${a.name} ${a.rect} overlaps ${b.name} ${b.rect}",
            )
        }
    }
}

private fun assertInside(things: List<Named>, bounds: Rect, where: String) {
    for (thing in things) {
        val r = thing.rect
        assertTrue(r.width > 0f && r.height > 0f, "$where: ${thing.name} is empty: $r")
        assertTrue(
            r.left >= bounds.left - .01f &&
                r.top >= bounds.top - .01f &&
                r.right <= bounds.right + .01f &&
                r.bottom <= bounds.bottom + .01f,
            "$where: ${thing.name} $r leaves $bounds",
        )
    }
}

private fun everyCase(check: (RibbedGlassLayout, String) -> Unit) {
    for ((width, height) in Stages) {
        for (scale in Scales) {
            for (saved in listOf(Saved, emptyList())) {
                val where = "${width.toInt()}x${height.toInt()} at $scale, ${saved.size} saved"
                check(layoutOf(width, height, scale, saved), where)
            }
        }
    }
}

@OptIn(ExperimentalResourceApi::class)
class RibbedGlassLayoutTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun allNinePhotosDecodeAtTheirSizes() = runTest {
        val photos = loadRibbedGlassPhotos()
        val small = setOf(GlassShot.Canyon, GlassShot.Rain, GlassShot.Aurora)

        assertEquals(9, photos.size)
        for (shot in GlassShot.entries) {
            val size = if (shot in small) 640 to 800 else 900 to 1125
            val photo = photos[shot.ordinal]
            assertEquals(size, photo.width to photo.height, shot.name)
        }
        val bytes = GlassShot.entries.sumOf { Res.readBytes(it.path).size }
        assertTrue(bytes <= 1_200_000, "$bytes bytes")
    }

    @Test
    fun theBarsAndTheDoorNeverOverlapOrLeaveTheStage() = everyCase { at, where ->
        val stage = Rect(0f, 0f, at.width, at.height)
        val bars =
            listOf(Named("top bar", at.top), Named("tab bar", at.bar), Named("door", at.door))

        assertInside(bars, stage, where)
        assertApart(bars, where)
        val top = listOf(Named("title", at.title), Named("avatar", at.me))
        assertInside(top, at.top, where)
        assertApart(top, where)
    }

    @Test
    fun theTabsFitTheirBarAndAreEasyToHit() = everyCase { at, where ->
        val tabs = at.tabs.mapIndexed { i, rect -> Named("tab $i", rect) }

        assertEquals(4, tabs.size)
        assertInside(tabs, at.bar, where)
        assertApart(tabs, where)
        for (tab in at.tabs) assertTrue(tab.width >= 44f && tab.height >= 44f, "$where: $tab")
    }

    @Test
    fun theDoorsContentIsLaidOutWithoutOverlap() = everyCase { at, where ->
        val content =
            listOf(
                Named("title", at.doorTitle),
                Named("line", at.doorLine),
                Named("close", at.close),
            ) + at.rows.mapIndexed { i, rect -> Named("row $i", rect) }

        assertEquals(4, at.rows.size)
        assertInside(content, Rect(0f, 0f, at.door.width, at.doorContent), where)
        assertApart(content, where)
        for (row in at.rows + at.close) {
            assertTrue(row.width >= 44f && row.height >= 44f, "$where: $row")
        }
    }

    @Test
    fun atTheNormalTextSizeTheDoorHoldsEverythingWithoutScrolling() {
        for ((width, height) in Stages) {
            val at = layoutOf(width, height)

            assertEquals(at.door.height, at.doorContent, "${width.toInt()}x${height.toInt()}")
        }
    }

    @Test
    fun everyPagesPhotosAndCaptionsStayApartAndOnTheStage() = everyCase { at, where ->
        assertEquals(GlassTab.entries.size, at.pages.size)
        for (tab in GlassTab.entries) {
            val page = at.pages[tab.ordinal]
            val photos = page.photos.mapIndexed { i, it -> Named("photo $i", it.rect) }
            val words = page.words.mapIndexed { i, it -> Named("${it.copy} $i", it.rect) }
            val marks =
                page.marks.mapIndexed { i, it -> Named("${it.mark} $i", it.rect) to it.mark }
            val here = "$where, $tab"
            val whole = Rect(0f, 0f, at.width, page.height)

            assertInside(photos + words + marks.map { it.first }, whole, here)
            assertApart(photos + words, here)
            // The profile's face sits over the foot of its cover.
            val onPage = marks.filter { it.second != GlassMark.Face }.map { it.first }
            assertApart(photos + words + onPage, here)
            assertApart(words + marks.map { it.first }, here)
            assertTrue(page.height >= at.height, "$here: ${page.height}")
        }
    }

    @Test
    fun theLastThingOnAPageScrollsClearOfTheTabBar() = everyCase { at, where ->
        for (tab in GlassTab.entries) {
            val page = at.pages[tab.ordinal]
            val foot =
                (page.photos.map { it.rect } + page.words.map { it.rect }).maxOf { it.bottom }
            val scrolled = foot - (page.height - at.height)

            assertTrue(scrolled <= at.bar.top + .01f, "$where, $tab: $scrolled under ${at.bar}")
        }
    }

    @Test
    fun atTheReferenceSizeItIsThePrototypesGeometry() {
        val at = layoutOf(411f, 803f)

        assertEquals(Rect(0f, 0f, 411f, 52f), at.top)
        assertEquals(Rect(20f, 4f, 347f, 44f), at.title)
        assertEquals(Rect(355f, 2f, 399f, 46f), at.me)
        assertEquals(Rect(12f, 721f, 399f, 785f), at.bar)
        assertEquals(Rect(26f, 66f, 411f, 707f), at.door)
        assertEquals(Rect(8f, 431f, 373f, 481f), at.rows[0])
        assertEquals(321.5f, at.grip)
        val home = at.pages[GlassTab.Home.ordinal]
        assertEquals(Rect(0f, 0f, 411f, 432f), home.photos[0].rect)
        assertEquals(Rect(0f, 496f, 411f, 928f), home.photos[1].rect)
        assertEquals(1f, home.photos[1].crop)
        val explore = at.pages[GlassTab.Explore.ordinal]
        assertEquals(Rect(0f, 0f, 261f, 419f), explore.photos[0].rect)
    }

    @Test
    fun theBarClearsTheSystemsAndTheControlsKeepOffTheSides() {
        val at = layoutOf(411f, 803f, insets = GlassInsets(left = 20f, right = 30f, bottom = 48f))

        assertEquals(803f - 54f, at.bar.bottom)
        assertEquals(32f, at.bar.left)
        assertEquals(411f - 42f, at.bar.right)
        assertEquals(46f, at.door.left)
        assertEquals(411f, at.door.right)
        assertTrue(at.close.right + at.door.left <= 381f)
        val home = at.pages[GlassTab.Home.ordinal]
        assertEquals(0f, home.photos[0].rect.left)
        assertEquals(411f, home.photos[0].rect.right)
        assertTrue(home.words.all { it.rect.left >= 20f && it.rect.right <= 381f })
    }

    // Split screen: wider than tall, with no room for the door beside the tab bar.
    @Test
    fun aStageTooNarrowForBothSideBySideKeepsTheNarrowLayout() {
        for ((width, height) in listOf(411f to 380f, 600f to 400f, 639f to 300f)) {
            val where = "${width.toInt()}x${height.toInt()}"
            val at = layoutOf(width, height)

            assertTrue(!at.wide, "$where is wide")
            assertApart(listOf(Named("tab bar", at.bar), Named("door", at.door)), where)
        }
    }

    @Test
    fun aWideStageHasTwoColumnsAndTheDoorBesideTheTabBar() {
        val at = layoutOf(640f, 270f)

        assertEquals(Rect(12f, 188f, 288f, 252f), at.bar)
        assertEquals(Rect(300f, 66f, 640f, 252f), at.door)
        assertEquals(at.rows[0].top, at.rows[1].top)
        assertEquals(at.rows[2].top, at.rows[3].top)
        assertTrue(at.rows[2].top >= at.rows[0].bottom)
        val home = at.pages[GlassTab.Home.ordinal].photos
        assertEquals(home[0].rect.top, home[1].rect.top)
        assertTrue(home[1].rect.left > home[0].rect.right)
    }

    @Test
    fun aVeryShortStageKeepsADoorWithRoomForItsCrossAndARow() {
        for (height in 60..300 step 5) {
            for (width in listOf(360f, 411f, 640f, 800f)) {
                for (scale in Scales) {
                    for (bottom in listOf(0f, 48f)) {
                        val stage = height.toFloat()
                        val at =
                            layoutOf(width, stage, scale, insets = GlassInsets(bottom = bottom))
                        val where = "${width.toInt()}x$height at $scale over $bottom"
                        val foot = stage - max(18f, bottom + 6f)

                        val useful = 118f
                        assertTrue(at.door.height >= min(useful, foot), "$where: ${at.door}")
                        assertTrue(
                            at.door.top >= 0f && at.door.bottom <= foot,
                            "$where: ${at.door}",
                        )
                        if (!at.doorOverBars) {
                            assertApart(
                                listOf(Named("tab bar", at.bar), Named("door", at.door)),
                                where,
                            )
                        }
                        val content =
                            listOf(Named("close", at.close)) +
                                at.rows.mapIndexed { i, rect -> Named("row $i", rect) }
                        assertInside(content, Rect(0f, 0f, at.door.width, at.doorContent), where)
                        assertApart(content, where)
                    }
                }
            }
        }
    }

    @Test
    fun anotherListOfSavedPhotosLaysOutTheSavedPageAlone() {
        val measured = ArrayList<GlassCopy>()
        val measure = GlassMeasure { copy, photo, width ->
            measured += copy
            measureAt(1f).height(copy, photo, width)
        }
        val before = ribbedGlassLayout(411f, 803f, GlassInsets(), emptyList(), measure)
        measured.clear()

        val after = before.withSaved(Saved.map { it.ordinal }, GlassInsets(), measure)

        assertEquals(setOf(GlassCopy.SavedTitle, GlassCopy.SavedAuthor), measured.toSet())
        for (tab in GlassTab.entries - GlassTab.Saved) {
            assertSame(before.pages[tab.ordinal], after.pages[tab.ordinal])
        }
        assertEquals(
            layoutOf(411f, 803f).pages[GlassTab.Saved.ordinal].photos.map { it.rect },
            after.pages[GlassTab.Saved.ordinal].photos.map { it.rect },
        )
    }
}
