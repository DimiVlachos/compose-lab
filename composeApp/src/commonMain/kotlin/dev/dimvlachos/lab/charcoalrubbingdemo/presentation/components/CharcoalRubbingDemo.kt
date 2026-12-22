package dev.dimvlachos.lab.charcoalrubbingdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.charcoalrubbingdemo.CharcoalRubbingHand
import dev.dimvlachos.lab.charcoalrubbingdemo.CharcoalRubbingTravelNote
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.CharcoalRubbingNote
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.CharcoalRubbingNoteState
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.RubbingEvent
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Watch starts the demo afresh, but what was typed stays and so does the baked art: the next run
// takes the note over, with the copied lines that weren't edited taken back out. The old run leaves
// after the new one has taken it, so only the latest run lets it go.
private object KeptNote {
    private var note: CharcoalRubbingNoteState? = null
    private var holder: Any? = null

    fun take(replay: Boolean, by: Any): CharcoalRubbingNoteState {
        holder = by
        return (if (replay) note?.also { it.sheet.reset() } else null)
            ?: CharcoalRubbingNoteState(CharcoalRubbingTravelNote).also { note = it }
    }

    fun leave(by: Any) {
        if (holder !== by) return
        note?.releaseArt()
        note = null
        holder = null
    }
}

@Composable
internal fun rememberCharcoalRubbingNote(state: DemoState): CharcoalRubbingNoteState {
    val run = remember { Any() }
    val note = remember { KeptNote.take(state.replay, run) }
    DisposableEffect(run) { onDispose { KeptNote.leave(run) } }
    return note
}

@Composable
internal fun CharcoalRubbingDemo(
    state: DemoState,
    note: CharcoalRubbingNoteState = rememberCharcoalRubbingNote(state),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(CharcoalRubbingSounds)
    val focus = LocalFocusManager.current
    val hand = remember(note, focus) { CharcoalRubbingHand(note) { focus.clearFocus() } }
    // The script's moves take turns: each waits for the sheet before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        suspend fun step(block: suspend () -> Unit) {
            try {
                block()
            } catch (e: CancellationException) {
                hand.stop()
                throw e
            }
        }
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by back, a key or a screen reader: the rest of the tour stays off.
                if (!state.replay && !state.recording) return@withLock
                step { hand.play(control) }
            }
        }
        onDispose { state.setControlTapHandler(null) }
    }
    LaunchedEffect(state, hand) {
        snapshotFlow { state.replay }.drop(1).collect { if (!it) hand.stop() }
    }

    val hiss = remember(sounds) { sounds.loop(Sound.CharcoalRub, 0f) }
    DisposableEffect(hiss) { onDispose { hiss.stop() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(note, hiss, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                snapshotFlow { note.sheet.frame }
                    .collect { hiss.setVolume((note.sheet.hiss / FastestHiss).coerceIn(0f, 1f)) }
            } finally {
                hiss.setVolume(0f)
            }
        }
    }

    val colors = if (LabTheme.isDark) CharcoalRubbingColors.Dark else CharcoalRubbingColors.Light
    val touch = LabTheme.colors.touch
    // The note moves above the keyboard by itself, and counts from the navigation bar's top, so
    // that bar's room is kept while the keyboard covers it.
    val bar =
        if (state.recording) WindowInsets(0)
        else WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
    Box(
        Modifier.fillMaxSize()
            .background(colors.page)
            .windowInsetsPadding(demoInsets(state).exclude(WindowInsets.ime).union(bar)),
    ) {
        CharcoalRubbingNote(
            note,
            colors,
            Modifier.fillMaxSize(),
            reducedMotion = reducedMotion,
            onEvent = { sounds.play(it) },
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
            },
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

private fun SoundPlayer.play(event: RubbingEvent) {
    when (event) {
        RubbingEvent.Paper -> play(Sound.CharcoalPaper)
        is RubbingEvent.Read -> play(ReadTones[event.line % ReadTones.size])
        // The rate carries each letter's own pitch, as in the prototype.
        is RubbingEvent.Tick ->
            play(Sound.CharcoalTick, rate = (TickHz + event.letter * 97 % 500) / TickHz)
        RubbingEvent.Done -> play(Sound.CharcoalDone)
        else -> Unit
    }
}

private val ReadTones =
    listOf(Sound.CharcoalRead1, Sound.CharcoalRead2, Sound.CharcoalRead3, Sound.CharcoalRead4)

private val CharcoalRubbingSounds =
    ReadTones.toSet() +
        Sound.CharcoalPaper +
        Sound.CharcoalTick +
        Sound.CharcoalDone +
        Sound.CharcoalRub

private const val TickHz = 1300f
private const val FastestHiss = 1.4f
