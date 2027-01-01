package dev.dimvlachos.lab.fridgedoordemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorImages
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorMenu
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorSounds
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeDoorState
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.MaxAngle
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.FridgeDoorColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.fridgedoordemo.FridgeDoorContent
import dev.dimvlachos.lab.fridgedoordemo.FridgeDoorHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
internal fun rememberFridgeDoorImages(): FridgeDoorImages {
    val run = remember { KeptPictures.take() }
    DisposableEffect(run) { onDispose { KeptPictures.release(run) } }
    return run.images
}

// Watch starts the demo afresh, and the pictures would be made again, so the next run takes them
// over, with a fresh door. Watch disposes the old run just as leaving does, but only after the new
// one has taken them, so the one that lets them go is the last to have taken them.
private object KeptPictures {
    class Run(val images: FridgeDoorImages, val number: Int)

    private var kept: FridgeDoorImages? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: FridgeDoorImages().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}

@Composable
internal fun FridgeDoorDemo(
    state: DemoState,
    door: FridgeDoorState = remember { FridgeDoorState() },
    images: FridgeDoorImages = rememberFridgeDoorImages(),
    sounds: SoundPlayer = rememberSoundPlayer(FridgeDoorSounds),
) {
    val ticks = remember { mutableStateListOf<Pair<Int, Int>>() }
    val hand = remember(door) { FridgeDoorHand(door, ticks::clear) }
    // The script's steps take turns: each waits for the door before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by a finger or a screen reader: the rest of the tour stays off.
                if (!state.replay && !state.recording) return@withLock
                try {
                    hand.play(control)
                } catch (e: CancellationException) {
                    hand.stop()
                    throw e
                }
            }
        }
        onDispose { state.setControlTapHandler(null) }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }
    val takeOver = {
        hand.stop()
        if (state.replay) state.endReplay()
    }
    // Out of the app a tour ends as under a real finger, or it would play on holding nothing.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state.replay) takeOver() }

    val colors = if (LabTheme.isDark) FridgeDoorColors.Dark else FridgeDoorColors.Light
    val touch = LabTheme.colors.touch
    val insets = demoInsets(state)
    val foot = insets.asPaddingValues().calculateBottomPadding()
    // The fridge runs on to the foot of the screen and covers all it is given, so the page's
    // colour is painted only beside it.
    Box(
        Modifier.fillMaxSize()
            .drawBehind {
                val left = insets.getLeft(this, layoutDirection).toFloat()
                val right = insets.getRight(this, layoutDirection).toFloat()
                if (left > 0f) drawRect(colors.app, size = Size(left, size.height))
                if (right > 0f) {
                    drawRect(colors.app, Offset(size.width - right, 0f), Size(right, size.height))
                }
            }
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
    ) {
        FridgeDoorMenu(
            state = door,
            household = FridgeDoorContent.household,
            pages = FridgeDoorContent.pages,
            notes =
                FridgeDoorContent.notes { page ->
                    FridgeDoorContent.pages[page].rows.size - ticks.count { it.first == page }
                },
            ticked = { page, row -> (page to row) in ticks },
            onTick = { page, row -> if (!ticks.remove(page to row)) ticks.add(page to row) },
            modifier = Modifier.fillMaxSize(),
            images = images,
            sounds = sounds,
            bottomInset = foot,
            onTouch = takeOver,
        )
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}

private const val HalfWay = 44f

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorShutLightPreview() = FridgeDoorPreview(dark = false, angle = 0f)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorShutDarkPreview() = FridgeDoorPreview(dark = true, angle = 0f)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorShoppingPreview() = FridgeDoorPreview(dark = false, angle = 0f, page = 2)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorHalfLightPreview() = FridgeDoorPreview(dark = false, angle = HalfWay)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorHalfDarkPreview() = FridgeDoorPreview(dark = true, angle = HalfWay)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorOpenLightPreview() = FridgeDoorPreview(dark = false, angle = MaxAngle)

@Preview(widthDp = 411, heightDp = 790)
@Composable
private fun FridgeDoorOpenDarkPreview() = FridgeDoorPreview(dark = true, angle = MaxAngle)

@Preview(widthDp = 780, heightDp = 270)
@Composable
private fun FridgeDoorWideOpenPreview() = FridgeDoorPreview(dark = false, angle = MaxAngle)

@Composable
private fun FridgeDoorPreview(dark: Boolean, angle: Float, page: Int = 0) {
    val door = remember {
        FridgeDoorState().apply {
            if (page != 0) {
                reducedMotion = true
                choose(page)
            }
            pose(angle)
        }
    }
    LabTheme(darkTheme = dark) {
        FridgeDoorMenu(
            state = door,
            household = FridgeDoorContent.household,
            pages = FridgeDoorContent.pages,
            notes = FridgeDoorContent.notes { FridgeDoorContent.pages[it].rows.size },
            ticked = { _, _ -> false },
            onTick = { _, _ -> },
        )
    }
}
