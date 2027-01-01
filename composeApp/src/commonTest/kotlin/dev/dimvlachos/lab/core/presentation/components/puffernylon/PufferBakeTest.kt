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
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val Wide = 320f
private const val Tall = 480f
private const val Frame = 1f / 60f

private val small = pufferPattern(Wide, Tall)
private val smallMaps by lazy { pufferMaps(small) }

// Runs what it is handed only when asked, so that a bake can be left half done.
private class Held : CoroutineDispatcher() {
    private val queue = ArrayDeque<Runnable>()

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
        lit.painter.draw(canvas, lit, fade, fade, pressure, shares, 0f, .32f, PufferFingers())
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
    fun theRestOfTheSongOnShowIsBakedBeforeTheOtherSongs() {
        val later = pufferLaterPieces(2)

        assertEquals(
            listOf(
                PufferLevel.Low to 2,
                PufferLevel.High to 2,
                PufferLevel.Full to 0,
                PufferLevel.Low to 0,
                PufferLevel.High to 0,
                PufferLevel.Full to 1,
                PufferLevel.Low to 1,
                PufferLevel.High to 1,
            ),
            later.map { it.level to it.song },
        )
        assertTrue(later.all { it.chambers == AllChambers })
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
        val all = lit(pufferFirstPieces(0, .5f) + pufferLaterPieces(0))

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

        val all = lit(pufferFirstPieces(0, .5f) + pufferLaterPieces(0))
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
        val all = lit(pufferFirstPieces(0, .5f) + pufferLaterPieces(0))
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
        jacket.advance(Frame, state.air, state.song)

        state.activate(PufferControl.Next, pattern)
        repeat(90) {
            state.advance(Frame, pattern)
            jacket.advance(Frame, state.air, state.song)
        }
        assertEquals(1f, jacket.shares.of[0])

        held.runAll()
        jacket.advance(Frame, state.air, state.song)
        assertTrue(jacket.shares.of[1] > .05f && jacket.shares.of[1] < .5f)
        jacket.close()
    }

    @Test
    fun aDroppedStageLeavesNothing() {
        val held = Held()
        val jacket = PufferJacket(held)
        jacket.fit()
        val old = assertNotNull(jacket.wanted)
        held.runUntil { old.lit != null }
        jacket.advance(Frame, PufferAir(.5f), 0)
        val published = old.lit

        jacket.fit(width = Tall, height = Wide)
        assertNull(jacket.shown)
        held.runAll()

        assertTrue(old.lit === published)
        jacket.advance(Frame, PufferAir(.5f), 0)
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
    fun theThemeChangesOnlyWhenTheNewPicturesAreReady() {
        val held = Held()
        val jacket = PufferJacket(held)
        val air = PufferAir(.5f)
        jacket.fit()
        held.runAll()
        jacket.advance(Frame, air, 0)
        assertEquals(false, jacket.shown?.dark)

        jacket.fit(dark = true)
        val dark = assertNotNull(jacket.wanted)
        held.runUntil { dark.lit != null }
        jacket.advance(Frame, air, 0)
        assertEquals(false, jacket.shown?.dark)
        assertNull(jacket.shown?.lit?.get(PufferLevel.Full, 1))
        assertNotNull(jacket.shown?.lit?.get(PufferLevel.High, 0))

        jacket.fit(dark = false)
        held.runAll()
        jacket.advance(Frame, air, 0)
        assertEquals(false, jacket.shown?.dark)
        assertNotNull(jacket.shown?.lit?.get(PufferLevel.High, 1))

        jacket.fit(dark = true)
        held.runAll()
        jacket.advance(Frame, air, 0)
        assertEquals(true, jacket.shown?.dark)
        jacket.close()
    }

    @Test
    fun theJacketFadesInAndThenRests() {
        val held = Held()
        val jacket = PufferJacket(held)
        val air = PufferAir(.5f)
        jacket.fit()
        assertTrue(!jacket.advance(Frame, air, 0))
        held.runAll()

        var frames = 0
        while (jacket.advance(Frame, air, 0)) frames++

        assertEquals(1f, jacket.appear)
        assertTrue(frames in 17..20, "$frames")
        jacket.close()
    }
}
