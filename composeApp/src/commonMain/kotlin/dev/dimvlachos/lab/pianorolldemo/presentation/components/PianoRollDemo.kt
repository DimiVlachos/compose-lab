package dev.dimvlachos.lab.pianorolldemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.speech.SpeechRenderer
import dev.dimvlachos.lab.core.platform.speech.rememberSpeechRenderer
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollEvent
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollKept
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollListen
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollState
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollHead
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollScore
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.pianorolldemo.PianoRollArticle
import dev.dimvlachos.lab.pianorolldemo.PianoRollDemos
import dev.dimvlachos.lab.pianorolldemo.PianoRollHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Head =
    RollHead(PianoRollArticle.Kicker, PianoRollArticle.Title, PianoRollArticle.Byline)

// Watch starts the demo afresh, and rendering the voice again would leave it playing notes.
private val KeptRoll = PianoRollKept()

@Composable
internal fun PianoRollDemo(
    state: DemoState,
    roll: PianoRollState = remember {
        PianoRollState(RollScore.estimated(PianoRollArticle.Paragraphs))
    },
    reducedMotion: Boolean = rememberReducedMotion(),
    kept: PianoRollKept = KeptRoll,
    renderer: SpeechRenderer = rememberSpeechRenderer(),
) {
    val hand = remember(roll, state) { PianoRollHand(roll, state) }
    // The script's steps take turns: each waits for the one before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        var rehearsed = false
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by a touch, a key or a screen reader: the rest of the tour stays off.
                if (!state.replay && !state.recording) return@withLock
                try {
                    hand.play(control)
                } catch (e: CancellationException) {
                    hand.stop()
                    throw e
                }
                // A recording plays the script twice and keeps the second, which must not open on
                // the first one's end.
                if (state.recording && !rehearsed && control == PianoRollDemos.Done) {
                    rehearsed = true
                    roll.reset()
                }
            }
        }
        state.setFeedResetHandler {
            turn.withLock {
                hand.stop()
                if (!roll.atStart) roll.reset()
            }
        }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        PianoRollListen(
            roll,
            Head,
            PianoRollArticle.Paragraphs,
            Modifier.fillMaxSize(),
            insets = demoInsets(state),
            recording = state.recording,
            reducedMotion = reducedMotion,
            kept = kept,
            renderer = renderer,
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
            },
            // Put to rest by the phone or by leaving: the roll is the user's now.
            onEvent = { if (it is PianoRollEvent.Paused && !hand.pausing) state.endReplay() },
        )
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * this.density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
