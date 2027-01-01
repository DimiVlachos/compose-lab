package dev.dimvlachos.lab.punchedcalendardemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.CalendarSound
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PunchedCalendarRepeat
import dev.dimvlachos.lab.core.presentation.components.punchedcalendar.PunchedCalendarState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.punchedcalendardemo.PunchedCalendarEvent
import dev.dimvlachos.lab.punchedcalendardemo.PunchedCalendarHand
import kotlin.coroutines.cancellation.CancellationException

private fun CalendarSound.clip(): Sound =
    when (this) {
        CalendarSound.Fold -> Sound.PunchedCalendarFold
        CalendarSound.Open -> Sound.PunchedCalendarOpen
        CalendarSound.Grab -> Sound.PunchedCalendarGrab
        CalendarSound.Stack -> Sound.PunchedCalendarStack
        CalendarSound.Cut -> Sound.PunchedCalendarCut
        CalendarSound.Tick -> Sound.PunchedCalendarTick
        CalendarSound.Pat -> Sound.PunchedCalendarPat
        CalendarSound.Pick -> Sound.PunchedCalendarPick
    }

private val Clips = CalendarSound.entries.map { it.clip() }.toSet()

@Composable
internal fun PunchedCalendarDemo(
    state: DemoState,
    page: PunchedCalendarState = remember { PunchedCalendarState(PunchedCalendarEvent.Date) },
) {
    val hand = remember(page, state) { PunchedCalendarHand(page, state) }
    val player = rememberSoundPlayer(Clips)
    SideEffect { page.onSound = { player.play(it.clip()) } }
    DisposableEffect(state, hand) {
        state.setControlTapHandler {
            // Taken over by a touch, a key or a screen reader: the tour stays off.
            if (!state.replay && !state.recording) return@setControlTapHandler
            try {
                hand.play()
            } catch (e: CancellationException) {
                hand.stop()
                throw e
            }
        }
        onDispose { state.setControlTapHandler(null) }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize()) {
        PunchedCalendarRepeat(
            page,
            PunchedCalendarEvent.Title,
            PunchedCalendarEvent.Time,
            Modifier.fillMaxSize(),
            insets = demoInsets(state),
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
            },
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
