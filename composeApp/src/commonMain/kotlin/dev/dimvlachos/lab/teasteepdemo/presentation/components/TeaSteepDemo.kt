package dev.dimvlachos.lab.teasteepdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.geode.GeodePreviewFiles
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaInput
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSound
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSteepPictures
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSteepState
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSteepWarmth
import dev.dimvlachos.lab.core.presentation.components.teasteep.readTeaSteepPictures
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.teasteepdemo.TeaSteepHand
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal val TeaSteepSounds =
    setOf(Sound.TeaSteepDip, Sound.TeaSteepSqueeze, Sound.TeaSteepDrop, Sound.TeaSteepDrip)

private val TeaSound.clip: Sound
    get() =
        when (this) {
            TeaSound.Dip -> Sound.TeaSteepDip
            TeaSound.Squeeze -> Sound.TeaSteepSqueeze
            TeaSound.Drop -> Sound.TeaSteepDrop
            TeaSound.Drip -> Sound.TeaSteepDrip
        }

@Stable
private class Shelf {
    var pictures: TeaSteepPictures? by mutableStateOf(null)
}

// Watch starts the demo afresh, and the pictures would be read again, so the next run takes them
// over. Watch disposes the old run just as leaving does, but only after the new one has taken
// them, so the one that lets them go is the last to have taken them.
private object KeptPictures {
    class Run(val shelf: Shelf, val number: Int)

    private var kept: Shelf? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: Shelf().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}

@Composable
internal fun rememberTeaSteepPictures(
    read: suspend () -> TeaSteepPictures? = { readTeaSteepPictures() },
): TeaSteepPictures? {
    val run = remember { KeptPictures.take() }
    DisposableEffect(run) { onDispose { KeptPictures.release(run) } }
    LaunchedEffect(run) { if (run.shelf.pictures == null) run.shelf.pictures = read() }
    return run.shelf.pictures
}

@Composable
internal fun TeaSteepDemo(
    state: DemoState,
    tea: TeaSteepState = remember { TeaSteepState() },
    pictures: TeaSteepPictures? = rememberTeaSteepPictures(),
    sounds: SoundPlayer = rememberSoundPlayer(TeaSteepSounds),
) {
    val hand = remember(tea) { TeaSteepHand(tea) }
    // The script's steps take turns: each waits for the tea before it.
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
    DisposableEffect(tea, sounds) {
        tea.onSound = { sounds.play(it.clip) }
        onDispose { tea.onSound = null }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }
    val takeOver = {
        hand.stop()
        if (state.replay) state.endReplay()
    }
    // Out of the app a tour ends as under a real finger, or it would play on holding nothing.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state.replay) takeOver() }

    val touch = LabTheme.colors.touch
    // The tea covers the whole stage; only what is to be read or touched keeps clear of the
    // system's bars.
    val insets = demoInsets(state)
    val density = LocalDensity.current
    val left = with(density) { insets.getLeft(this, LayoutDirection.Ltr).toDp() }
    val right = with(density) { insets.getRight(this, LayoutDirection.Ltr).toDp() }
    val bottom = with(density) { insets.getBottom(this).toDp() }
    Box(Modifier.fillMaxSize()) {
        TeaSteepWarmth(
            state = tea,
            pictures = pictures,
            endInset = right,
            onTouch = takeOver,
        ) {
            LakeArticle(tea, pictures?.lake, left, right, bottom)
        }
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * this.density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}

@Preview(widthDp = 411, heightDp = 811)
@Composable
private fun TeaSteepLightPreview() = TeaSteepPreview(dark = false, warmth = 0)

@Preview(widthDp = 411, heightDp = 811)
@Composable
private fun TeaSteepDarkPreview() = TeaSteepPreview(dark = true, warmth = 0)

@Preview(widthDp = 411, heightDp = 811)
@Composable
private fun TeaSteepWarmLightPreview() = TeaSteepPreview(dark = false, warmth = 31)

@Preview(widthDp = 411, heightDp = 811)
@Composable
private fun TeaSteepWarmDarkPreview() = TeaSteepPreview(dark = true, warmth = 31)

@Preview(widthDp = 640, heightDp = 270)
@Composable
private fun TeaSteepWidePreview() =
    TeaSteepPreview(dark = false, warmth = 43, width = 640, height = 270)

@Preview(widthDp = 360, heightDp = 690, fontScale = 2f)
@Composable
private fun TeaSteepLargeLettersPreview() =
    TeaSteepPreview(dark = false, warmth = 31, width = 360, height = 690)

@Composable
private fun TeaSteepPreview(dark: Boolean, warmth: Int, width: Int = 411, height: Int = 811) {
    val tea = remember {
        TeaSteepState().apply {
            size(width.toFloat(), height.toFloat())
            if (warmth > 0) {
                changeWarmth(warmth)
                val input = TeaInput()
                var frames = 1200
                while (!settled && frames-- > 0) {
                    step(1f / 60f)
                    take(input)
                }
            }
        }
    }
    GeodePreviewFiles()
    // A preview draws one frame, so the pictures are read in it.
    val inspecting = LocalInspectionMode.current
    val pictures = remember {
        var read: TeaSteepPictures? = null
        if (inspecting) {
            CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
                read = readTeaSteepPictures(EmptyCoroutineContext)
            }
        }
        read
    }
    LabTheme(darkTheme = dark) {
        TeaSteepDemo(
            state = DemoState(),
            tea = tea,
            pictures = pictures,
            sounds = SilentSoundPlayer,
        )
    }
}
