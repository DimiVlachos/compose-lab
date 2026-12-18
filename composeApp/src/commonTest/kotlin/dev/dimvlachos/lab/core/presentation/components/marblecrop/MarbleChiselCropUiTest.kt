package dev.dimvlachos.lab.core.presentation.components.marblecrop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MarbleChiselCropUiTest {
    @Test
    fun aWideStageSetsTheStoneLeftOfTheControls() = runComposeUiTest {
        val (crop, places) = crop(800.dp, 360.dp)
        val stoneEnds = crop.slab.x + crop.slab.w
        for ((aspect, at) in places.aspects) {
            assertTrue(at.x > stoneEnds, "$aspect at $at, the stone ends at $stoneEnds")
        }
        assertTrue(places.undo.x > stoneEnds && places.reset.x > stoneEnds)
        assertTrue(crop.photo.h > 200f, "${crop.photo}")
    }

    @Test
    fun aTinyStageLaysOutWithNoNegativeSize() = runComposeUiTest {
        val (crop, _) = crop(56.dp, 56.dp)
        for (box in listOf(crop.photo, crop.slab)) assertTrue(box.w >= 0f && box.h >= 0f, "$box")
    }

    @Test
    fun aThumbRestingOnTheStoneDoesNotStopAChisel() = runComposeUiTest {
        val (crop, _) = crop(360.dp, 760.dp)
        mainClock.autoAdvance = false
        val p = crop.photo
        val b = crop.handle(Chisel.B)
        onNodeWithContentDescription(PhotoLabel, substring = true).performTouchInput {
            fun at(x: Float, y: Float) =
                Offset((x - crop.stage.x).dp.toPx(), (y - crop.stage.y).dp.toPx())
            down(1, at(p.x + p.w / 2, p.y + p.h / 2))
            down(0, at(b.x, b.y))
            repeat(8) { moveBy(0, Offset(0f, -8.dp.toPx())) }
            up(0)
            up(1)
        }
        assertTrue(crop.crop.b < .95f, "${crop.crop}")
        assertTrue(crop.held == null)
    }

    @Test
    fun atLargeTextEveryAspectChipCanBeReached() = runComposeUiTest {
        crop(360.dp, 760.dp, fontScale = 2f)
        onNodeWithText("16:9").performScrollTo().assertIsDisplayed()
    }

    private fun ComposeUiTest.crop(
        width: Dp,
        height: Dp,
        fontScale: Float = 1f,
    ): Pair<MarbleCropState, MarbleCropPlaces> {
        val crop = MarbleCropState(Random(3))
        val places = MarbleCropPlaces()
        setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                Box(Modifier.size(width, height)) {
                    MarbleChiselCrop(crop, SilentSoundPlayer, Modifier.fillMaxSize(), places)
                }
            }
        }
        waitForIdle()
        return crop to places
    }

    private companion object {
        const val PhotoLabel = "Photo of Cape Alder Light"
    }
}
