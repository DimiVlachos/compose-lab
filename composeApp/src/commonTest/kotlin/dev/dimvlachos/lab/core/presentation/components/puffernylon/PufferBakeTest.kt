package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val Wide = 320f
private const val Tall = 480f
private const val Frame = 1f / 60f

private val small = pufferPattern(Wide, Tall)
private val smallMaps by lazy { pufferMaps(small) }

// Runs what it is handed only when asked, so that a bake or a job can be left half done.
internal class Held : CoroutineDispatcher() {
    private val queue = ArrayDeque<Runnable>()

    val waiting: Int
        get() = queue.size

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        queue.addLast(block)
    }

    fun runUntil(done: () -> Boolean) {
        while (!done() && queue.isNotEmpty()) queue.removeFirst().run()
    }

    fun runAll() = runUntil { false }
}

private fun bits(vararg chambers: Int) = chambers.fold(0) { mask, id -> mask or (1 shl id) }

private fun PufferJacket.fit(dark: Boolean = false, width: Float = Wide, height: Float = Tall) =
    fit(width, height, 1f, dark, song = 0, volume = .5f)

private val everyPiece = pufferPieces(0, EverySong or overfull(EverySong))

class PufferBakeTest {
    init {
        registerComposeGraphics()
    }

    private val atlas by lazy {
        SpritePen(imageBitmapOf(pufferAtlas(), PufferAtlasWidth, PufferAtlasHeight))
    }

    private suspend fun lit(
        pieces: List<PufferPiece>,
        colors: PufferNylonColors = PufferNylonColors.Light,
    ): PufferLit {
        val first = pufferFirstPieces(0, .5f)
        val heights = FloatArray(smallMaps.width * smallMaps.height)
        var lit = PufferLit(PufferJacketPainter(smallMaps, colors, atlas), 0, first)
        for (piece in pieces) {
            lit =
                lit.with(
                    piece.level,
                    piece.song,
                    bakePufferPicture(smallMaps, heights, piece, 0, colors),
                )
        }
        return lit
    }

    private fun drawn(
        lit: PufferLit,
        pressure: FloatArray,
        shares: FloatArray,
        fade: Float = 0f,
    ): IntArray {
        val image = ImageBitmap((Wide * 2).toInt(), (Tall * 2).toInt())
        val canvas = Canvas(image)
        canvas.scale(2f, 2f)
        lit.painter.draw(
            canvas,
            lit,
            fade,
            FloatArray(Songs) { fade },
            pressure,
            shares,
            0f,
            .32f,
            PufferFingers(),
            null,
            0,
        )
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    @Test
    fun mapsBuiltInStripsEqualMapsBuiltWhole() = runTest {
        for (pattern in listOf(small, pufferPattern(640f, 270f))) {
            val whole = pufferMaps(pattern)
            val strips =
                withContext(Dispatchers.Default.limitedParallelism(3)) {
                    bakePufferMaps(pattern, ReliefScale)
                }

            assertContentEquals(whole.base, strips.base)
            assertContentEquals(whole.pleats, strips.pleats)
            assertContentEquals(whole.creases, strips.creases)
            assertContentEquals(whole.pucker, strips.pucker)
            assertContentEquals(whole.seam, strips.seam)
            assertContentEquals(whole.chamber, strips.chamber)
            assertContentEquals(whole.coarseNoise, strips.coarseNoise)
            assertContentEquals(whole.fineNoise, strips.fineNoise)
            assertContentEquals(whole.grain, strips.grain)
        }
    }

    @Test
    fun theFirstPictureAsksForTheOtherPressuresOnlyWhereRestNeedsThem() {
        val first = pufferFirstPieces(1, .5f)

        assertEquals(
            listOf(PufferLevel.Full, PufferLevel.Low, PufferLevel.High),
            first.map { it.level },
        )
        assertTrue(first.all { it.song == 1 })
        assertEquals(AllChambers, first[0].chambers)
        val volume = PufferChamberId.Volume
        assertEquals(
            bits(
                PufferChamberId.Yoke,
                PufferChamberId.Label,
                volume + 4,
                volume + 5,
                volume + 6,
                volume + 7,
            ),
            first[1].chambers,
        )
        assertEquals(bits(volume, volume + 1, volume + 2, volume + 3), first[2].chambers)
        assertEquals(
            listOf(PufferLevel.Full, PufferLevel.Low),
            pufferFirstPieces(0, 0f).map { it.level },
        )
    }

    @Test
    fun whatIsAskedForIsBakedFromTheSongOnShowOn() {
        val pieces = pufferPieces(2, EverySong or overfull(bits(2)))

        assertEquals(
            listOf(
                PufferLevel.Full to 2,
                PufferLevel.Low to 2,
                PufferLevel.High to 2,
                PufferLevel.Full to 0,
                PufferLevel.Low to 0,
                PufferLevel.Full to 1,
                PufferLevel.Low to 1,
            ),
            pieces.map { it.level to it.song },
        )
        assertTrue(pieces.all { it.chambers == AllChambers })
    }

    @Test
    fun aCoverPictureHoldsEveryPieceOfTheCover() {
        for (pattern in listOf(small, pufferPattern(891f, 340f))) {
            val region = pufferCoverRegion(pattern, ReliefScale)
            val quads = pattern.quads
            for (at in quads.indices step QuadStride) {
                val chamber = quads[at + 6].toInt()
                if (chamber !in PufferChamberId.Sky until PufferChamberId.Label) continue
                assertTrue(quads[at + 1] * ReliefScale <= region.width)
                assertTrue(minOf(quads[at + 2], quads[at + 3]) * ReliefScale >= region.top)
                assertTrue(
                    maxOf(quads[at + 4], quads[at + 5]) * ReliefScale <= region.top + region.height,
                )
            }
        }
    }

    @Test
    fun drawnAtRestTheFirstPictureEqualsTheFinishedSet() = runTest {
        val pressure = PufferAir(.5f).pressure
        val shares = PufferShares().also { it.showOnly(0) }.of
        val first = lit(pufferFirstPieces(0, .5f))
        val all = lit(pufferFirstPieces(0, .5f) + everyPiece)

        assertContentEquals(drawn(all, pressure, shares, fade = 1f), drawn(first, pressure, shares))
    }

    @Test
    fun noChannelOfPictureAtlasOrCornerPasses255() = runTest {
        val pixels = pufferAtlas()
        assertEquals(936 * 122, pixels.size)
        assertEquals(255, pixels.maxOf { it ushr 24 })
        assertEquals(255, pixels.maxOf { it shr 16 and 255 })
        assertTrue(
            pixels.all { it and 255 == it shr 8 and 255 && it and 255 == it shr 16 and 255 },
        )

        val all = lit(pufferFirstPieces(0, .5f) + everyPiece)
        val painter = all.painter
        val shares = FloatArray(PufferShares().of.size)
        for (cover in 0 until shares.size / Songs) {
            shares[cover * Songs] = .2f
            shares[cover * Songs + 1] = .3f
            shares[cover * Songs + 2] = .5f
        }
        for (air in listOf(.13f, .5f, 1f, 1.15f, 1.3f)) {
            drawn(all, FloatArray(PufferChamberId.Count) { air }, shares, fade = 1f)
            for (tints in painter.pictureTints) {
                assertTrue(tints.all { it == 0 || it and 0xFFFFFF == 0xFFFFFF })
            }
        }
        assertEquals(0xFFFFF8EA.toInt(), painter.stitchTints.last())

        val dark = lit(emptyList(), PufferNylonColors.Dark).painter
        drawn(PufferLit(dark, 0, pufferFirstPieces(0, .5f)), PufferAir(.5f).pressure, shares)
        val kept = 0xF6 * 0.92879f
        assertTrue(abs((dark.stitchTints.last() shr 16 and 255) - kept) <= 1f)
    }

    @Test
    fun theDyesOfTheCoverEndWithTheirOwnShares() = runTest {
        val all = lit(pufferFirstPieces(0, .5f) + everyPiece)
        val want = floatArrayOf(.2f, .3f, .5f)
        val shares = FloatArray(PufferShares().of.size) { want[it % Songs] }
        val quads = small.quads
        val sky =
            (quads.indices step QuadStride).first {
                quads[it + 6].toInt() == PufferChamberId.Sky
            } / QuadStride

        drawn(all, FloatArray(PufferChamberId.Count) { 1f }, shares, fade = 1f)

        var left = 1f
        for (song in Songs - 1 downTo 0) {
            val tint = all.painter.pictureTints[PufferLevel.Full * Songs + song][sky * 4]
            val covers = (tint ushr 24) / 255f
            assertTrue(abs(left * covers - want[song]) < 2f / 255f, "$song")
            left *= 1f - covers
        }
    }

    @Test
    fun aSongWhosePictureIsMissingWaitsThenMovesAtTheWaveRate() {
        val air = PufferAir(.5f)
        val shares = PufferShares().also { it.showOnly(0) }
        air.showSong(1)

        repeat(60) { shares.advance(Frame, air, ready = bits(0)) }
        assertEquals(1f, shares.of[0])
        assertEquals(0f, shares.of[1])

        assertTrue(shares.advance(Frame, air, ready = bits(0, 1)))
        assertTrue(abs(shares.of[1] - .11f) < .01f, "${shares.of[1]}")
        repeat(120) { shares.advance(Frame, air, ready = bits(0, 1)) }
        assertEquals(1f, shares.of[1])
        assertEquals(0f, shares.of[0])
    }

    @Test
    fun nextBeforeItsPictureIsBakedWaitsForIt() {
        val held = Held()
        val jacket = PufferJacket(held)
        val state = PufferPlayerState()
        val pattern = jacket.fit()
        val set = assertNotNull(jacket.wanted)
        held.runUntil { set.lit != null }
        jacket.advance(Frame, state)

        state.activate(PufferControl.Next, pattern)
        repeat(90) {
            state.advance(Frame, pattern)
            jacket.advance(Frame, state)
        }
        assertEquals(1f, jacket.shares.of[0])

        held.runAll()
        jacket.advance(Frame, state)
        assertTrue(jacket.shares.of[1] > .05f && jacket.shares.of[1] < .5f)
        jacket.close()
    }

    // The pictures alone, without the cloth a finger has creased.
    private fun pictures(jacket: PufferJacket, state: PufferPlayerState): IntArray {
        val image = ImageBitmap(Wide.toInt(), Tall.toInt())
        val set = assertNotNull(jacket.shown)
        val lit = assertNotNull(set.lit)
        lit.painter.draw(
            Canvas(image),
            lit,
            set.lowIn,
            set.highIn,
            state.air.pressure,
            jacket.shares.of,
            state.iconAt,
            .32f,
            PufferFingers(),
            null,
            state.song,
        )
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    private fun farthest(a: IntArray, b: IntArray): Int =
        a.indices.maxOf { i ->
            listOf(0, 8, 16).maxOf { abs((a[i] shr it and 255) - (b[i] shr it and 255)) }
        }

    @Test
    fun anOverfullCoverIsBakedOnlyForASongThatIsShown() {
        val held = Held()
        val jacket = PufferJacket(held)
        val state = PufferPlayerState()
        val pattern = jacket.fit()
        fun settle(frames: Int) =
            repeat(frames) {
                held.runAll()
                state.advance(Frame, pattern)
                jacket.advance(Frame, state)
            }
        fun there(level: Int, song: Int) = jacket.shown?.lit?.whole(level, song) == true
        settle(30)
        for (song in 0 until Songs) {
            assertTrue(there(PufferLevel.Full, song) && there(PufferLevel.Low, song))
            assertEquals(song == 0, there(PufferLevel.High, song), "$song")
        }

        state.activate(PufferControl.Next, pattern)
        settle(4)
        assertTrue(there(PufferLevel.High, 1))
        assertTrue(!there(PufferLevel.High, 2))
        jacket.close()
    }

    @Test
    fun anOverfullCoverFadesInWhenItIsReady() {
        val held = Held()
        val jacket = PufferJacket(held) { maps, scope -> PufferTouched(maps, scope, { 0L }) }
        val state = PufferPlayerState()
        val pattern = jacket.fit()
        fun frames(count: Int) =
            repeat(count) {
                state.advance(Frame, pattern)
                jacket.advance(Frame, state)
            }
        held.runAll()
        frames(30)
        held.runAll()
        state.activate(PufferControl.Next, pattern)
        frames(120)
        // A finger on the sun swells the cloth round it.
        state.down(0, 210f, 130f, pattern)
        frames(120)
        assertTrue(state.air.pressure[PufferChamberId.Sky] > 1.05f)
        assertEquals(false, jacket.shown?.lit?.whole(PufferLevel.High, 1))
        val without = pictures(jacket, state)

        held.runAll()
        assertEquals(true, jacket.shown?.lit?.whole(PufferLevel.High, 1))
        var before = without
        repeat(30) {
            frames(1)
            val now = pictures(jacket, state)
            assertTrue(farthest(before, now) <= 6, "$it: ${farthest(before, now)}")
            before = now
        }
        assertTrue(farthest(without, before) > 12, "${farthest(without, before)}")
        jacket.close()
    }

    @Test
    fun aThemeOnItsWayOutKeepsLittleMoreThanOnePicture() {
        val held = Held()
        val jacket = PufferJacket(held)
        val state = PufferPlayerState()
        val pattern = jacket.fit()
        repeat(30) {
            held.runAll()
            state.advance(Frame, pattern)
            jacket.advance(Frame, state)
        }
        val light = pictures(jacket, state)
        jacket.fit(dark = true)
        val dark = assertNotNull(jacket.wanted)
        held.runUntil { dark.lit != null }
        repeat(20) {
            jacket.advance(Frame, state)
            assertTrue(farthest(light, pictures(jacket, state)) <= 1, "$it")
        }

        assertEquals(false, jacket.shown?.dark)
        val lit = assertNotNull(jacket.shown?.lit)
        var pixels = 0
        for (level in 0 until PufferLevel.Count) {
            for (song in 0 until Songs) {
                lit[level, song]?.image?.let { pixels += it.width * it.height }
            }
        }
        val one = smallMaps.width * smallMaps.height
        assertTrue(pixels < one * 7 / 4, "$pixels of $one")

        jacket.fit(dark = false)
        repeat(40) {
            held.runAll()
            jacket.advance(Frame, state)
            assertTrue(farthest(light, pictures(jacket, state)) <= 1, "$it, on the way back")
        }
        val back = assertNotNull(jacket.shown)
        assertEquals(1f, back.lowIn)
        assertEquals(EverySong or overfull(bits(0)), back.lit?.held)
        jacket.close()
    }

    @Test
    fun aSongOnceThinnedStillWaitsForItsLowPictureLater() = runTest {
        val all = lit(pufferFirstPieces(0, .5f) + everyPiece)
        val full = assertNotNull(all[PufferLevel.Full, 1])
        val low = assertNotNull(all[PufferLevel.Low, 1])
        val thin = all.keeping(bits(0, 1), all.firstLow, all.firstHigh).thin(smallMaps)
        assertEquals(bits(0, 1), thin.songs)

        val whole =
            thin
                .with(PufferLevel.Low, 1, low)
                .with(PufferLevel.Low, 0, assertNotNull(all[PufferLevel.Low, 0]))
        val again = whole.keeping(bits(0), all.firstLow, all.firstHigh)
        assertEquals(bits(0), again.with(PufferLevel.Full, 1, full).songs)
    }

    @Test
    fun aDroppedStageLeavesNothing() {
        val held = Held()
        val jacket = PufferJacket(held)
        jacket.fit()
        val old = assertNotNull(jacket.wanted)
        held.runUntil { old.lit != null }
        jacket.advance(Frame, PufferPlayerState())

        jacket.fit(width = Tall, height = Wide)
        assertNull(jacket.shown)
        held.runAll()

        assertNull(old.lit)
        jacket.advance(Frame, PufferPlayerState())
        assertEquals(Tall, jacket.shown?.pattern?.width)

        jacket.fit()
        val next = assertNotNull(jacket.wanted)
        jacket.close()
        held.runAll()

        assertNull(next.lit)
        assertNull(jacket.shown)
        assertNull(jacket.wanted)
    }

    @Test
    fun aSetLetGoTakesNoMorePictures() {
        val held = Held()
        val jacket = PufferJacket(held)
        jacket.fit()
        val old = assertNotNull(jacket.wanted)
        held.runUntil { old.lit != null }
        // What a worker would still be holding when the set is dropped.
        val late = old.lit

        jacket.fit(dark = true)
        old.lit = late

        assertNull(old.lit)
        jacket.close()
    }

    @Test
    fun aStageTooShortForItsRowsStillBakesEverySong() {
        for ((width, height) in listOf(270f to 280f, 300f to 200f, 100f to 100f)) {
            for (textScale in listOf(1f, 2f)) {
                val at = "$width x $height at $textScale"
                val held = Held()
                val jacket =
                    PufferJacket(held) { maps, scope -> PufferTouched(maps, scope, { 0L }) }
                val state = PufferPlayerState()
                var dark = false
                fun fit() = jacket.fit(width, height, textScale, dark, state.song, state.volume)
                val pattern = fit()
                val region = pufferCoverRegion(pattern, ReliefScale)
                assertTrue(region.width >= 1 && region.height >= 1, at)
                fun settle() =
                    repeat(60) {
                        held.runAll()
                        state.advance(Frame, pattern)
                        jacket.advance(Frame, state)
                    }
                settle()
                for (turn in 0 until Songs) {
                    state.activate(PufferControl.Next, pattern)
                    settle()
                    val lit = assertNotNull(jacket.shown?.lit, at)
                    assertTrue(lit.whole(PufferLevel.High, state.song), "$at: song ${state.song}")
                }
                assertEquals(EverySong, jacket.shown?.lit?.held?.and(EverySong), at)
                dark = true
                fit()
                settle()
                assertEquals(true, jacket.shown?.dark, at)
                jacket.close()
            }
        }
    }

    @Test
    fun theThemeChangesOnlyWhenTheNewPicturesAreReady() {
        val held = Held()
        val jacket = PufferJacket(held)
        val state = PufferPlayerState()
        jacket.fit()
        held.runAll()
        jacket.advance(Frame, state)
        assertEquals(false, jacket.shown?.dark)

        jacket.fit(dark = true)
        val dark = assertNotNull(jacket.wanted)
        held.runUntil { dark.lit != null }
        jacket.advance(Frame, state)
        assertEquals(false, jacket.shown?.dark)
        assertNull(jacket.shown?.lit?.get(PufferLevel.Full, 1))
        assertNotNull(jacket.shown?.lit?.get(PufferLevel.High, 0))

        jacket.fit(dark = false)
        held.runAll()
        jacket.advance(Frame, state)
        assertEquals(false, jacket.shown?.dark)
        assertNotNull(jacket.shown?.lit?.get(PufferLevel.Low, 1))

        jacket.fit(dark = true)
        repeat(8) {
            held.runAll()
            jacket.advance(Frame, state)
        }
        assertEquals(true, jacket.shown?.dark)
        jacket.close()
    }

    @Test
    fun theJacketFadesInAndThenRests() {
        val held = Held()
        val jacket = PufferJacket(held)
        val state = PufferPlayerState()
        jacket.fit()
        assertTrue(!jacket.advance(Frame, state))
        held.runAll()

        var frames = 0
        while (jacket.advance(Frame, state)) {
            held.runAll()
            frames++
        }

        assertEquals(1f, jacket.appear)
        assertTrue(frames in 17..20, "$frames")
        jacket.close()
    }
}
