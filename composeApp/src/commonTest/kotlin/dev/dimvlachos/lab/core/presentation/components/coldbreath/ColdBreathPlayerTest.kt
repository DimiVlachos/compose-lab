package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// A cold film with its loop running over a scene, as the player has them.
@OptIn(ExperimentalTestApi::class)
private class Porch(
    val test: ComposeUiTest,
    val state: ColdBreathState,
    val scene: ColdBreathScene,
    val bare: ColdBreathScene,
) {
    fun play() {
        test.runOnUiThread { state.togglePlay() }
        test.mainClock.advanceTimeBy(2_000)
    }

    fun drawn(of: ColdBreathScene): IntArray {
        val image = ImageBitmap(of.film.width.toInt(), of.film.height.toInt())
        of.draw(
            Canvas(image),
            density = 1f,
            air = null,
            word = null,
            cold = state.cold,
            position = state.position,
            figures = state.figures,
            still = false,
        )
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun onAPorch(check: Porch.() -> Unit) = runComposeUiTest {
    mainClock.autoAdvance = false
    val state = ColdBreathState(position = 0f, captions = true)
    var looped by mutableStateOf<ColdBreathScene?>(null)
    var read: ColdBreathPictures? = null
    lateinit var measurer: TextMeasurer
    lateinit var font: FontFamily
    setContent {
        measurer = rememberTextMeasurer()
        font = coldBreathFont()
        LaunchedEffect(Unit) {
            read = readColdBreathPictures(wide = false, EmptyCoroutineContext)
        }
        looped?.let { Loop(state, it) }
    }
    waitUntil { read != null }
    val film = ColdBreathFilm(320f, 300f, measure = captionMeasure(measurer, font))
    val painter = ColdBreathAtlasPainter(film, measurer, font)
    while (painter.paintNext()) Unit
    val atlas = painter.bake()
    fun scene() =
        ColdBreathScene(film) { measurer.captionLayout(it.text, font, film.captionSize) }
            .apply {
                painting = ColdBreathPainting(film, checkNotNull(read))
                letter(atlas)
            }
    val porch = Porch(this, state, scene(), scene())
    looped = porch.scene
    mainClock.advanceTimeBy(100)
    porch.check()
}

class ColdBreathPlayerTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun theLoopBreathesIntoTheSceneAndASeekClearsTheAir() = onAPorch {
        play()

        assertFalse(scene.vapour.boxIsEmpty)
        val clear = drawn(bare)
        assertFalse(drawn(scene).contentEquals(clear), "no breath is drawn")

        test.runOnUiThread { state.seek(state.position) }

        assertTrue(scene.vapour.boxIsEmpty)
        assertContentEquals(clear, drawn(scene))
    }

    @Test
    fun aPausedFilmThatWarmsLeavesNoBreathBehind() = onAPorch {
        play()
        test.runOnUiThread { state.togglePlay() }
        test.mainClock.advanceTimeBy(1_000)
        assertFalse(scene.vapour.boxIsEmpty)

        test.runOnUiThread { state.toggleCaptions() }
        test.mainClock.advanceTimeBy(5_000)

        assertEquals(0f, state.cold)
        assertTrue(scene.vapour.boxIsEmpty)
    }

    @Test
    fun withMotionReducedTheBreathIsLetGo() = onAPorch {
        play()
        assertFalse(scene.vapour.boxIsEmpty)

        test.runOnUiThread { state.reducedMotion = true }
        test.mainClock.advanceTimeBy(500)

        assertTrue(scene.vapour.boxIsEmpty)
    }

    @Test
    fun eachSpeakerMurmursInTheirOwnVoice() {
        val voices =
            ColdBreathScript.syllables
                .groupBy { it.speaker }
                .mapValues { (_, said) -> said.map { murmur(it).first }.toSet() }

        assertEquals(
            setOf(Sound.ColdBreathHer1, Sound.ColdBreathHer2, Sound.ColdBreathHer3),
            voices[Speaker.Her],
        )
        assertEquals(
            setOf(Sound.ColdBreathHim1, Sound.ColdBreathHim2, Sound.ColdBreathHim3),
            voices[Speaker.Him],
        )
    }
}
