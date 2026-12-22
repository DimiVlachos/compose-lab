package dev.dimvlachos.lab.pinholeroomdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeAction
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeFind
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoom
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomSounds
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomState
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomText
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeStreet
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PinholeRoomColors
import dev.dimvlachos.lab.pinholeroomdemo.PinholeRoomHand
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.pinholeroom_allow
import dev.dimvlachos.lab.resources.pinholeroom_body
import dev.dimvlachos.lab.resources.pinholeroom_brand
import dev.dimvlachos.lab.resources.pinholeroom_find_birch
import dev.dimvlachos.lab.resources.pinholeroom_find_birch_day
import dev.dimvlachos.lab.resources.pinholeroom_find_ginkgo
import dev.dimvlachos.lab.resources.pinholeroom_find_ginkgo_day
import dev.dimvlachos.lab.resources.pinholeroom_find_oak
import dev.dimvlachos.lab.resources.pinholeroom_find_oak_day
import dev.dimvlachos.lab.resources.pinholeroom_finds
import dev.dimvlachos.lab.resources.pinholeroom_hold_to_cover
import dev.dimvlachos.lab.resources.pinholeroom_hole
import dev.dimvlachos.lab.resources.pinholeroom_live_detail
import dev.dimvlachos.lab.resources.pinholeroom_live_title
import dev.dimvlachos.lab.resources.pinholeroom_not_now
import dev.dimvlachos.lab.resources.pinholeroom_off
import dev.dimvlachos.lab.resources.pinholeroom_open_settings
import dev.dimvlachos.lab.resources.pinholeroom_place
import dev.dimvlachos.lab.resources.pinholeroom_spoken_covered
import dev.dimvlachos.lab.resources.pinholeroom_spoken_letting_in
import dev.dimvlachos.lab.resources.pinholeroom_spoken_off
import dev.dimvlachos.lab.resources.pinholeroom_spoken_on
import dev.dimvlachos.lab.resources.pinholeroom_spoken_refused
import dev.dimvlachos.lab.resources.pinholeroom_stopped
import dev.dimvlachos.lab.resources.pinholeroom_tap_to_turn_off
import dev.dimvlachos.lab.resources.pinholeroom_title
import dev.dimvlachos.lab.resources.pinholeroom_tree_detail
import dev.dimvlachos.lab.resources.pinholeroom_tree_match
import dev.dimvlachos.lab.resources.pinholeroom_tree_name
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

// Watch starts the demo afresh, and painting the street again would leave the wall without it for
// its first moments. So the next run takes over the paint, and nothing else.
private object KeptStreet {
    val street = PinholeStreet()
}

@Composable
private fun pinholeRoomText(): PinholeRoomText {
    val off = stringResource(Res.string.pinholeroom_off)
    val refused = stringResource(Res.string.pinholeroom_spoken_refused)
    return PinholeRoomText(
        brand = stringResource(Res.string.pinholeroom_brand),
        place = stringResource(Res.string.pinholeroom_place),
        title = stringResource(Res.string.pinholeroom_title),
        body = stringResource(Res.string.pinholeroom_body),
        off = off,
        // Not shown until the demo asks for a camera.
        blocked = off,
        stopped = stringResource(Res.string.pinholeroom_stopped),
        findsTitle = stringResource(Res.string.pinholeroom_finds),
        finds =
            listOf(
                PinholeFind(
                    stringResource(Res.string.pinholeroom_find_oak),
                    stringResource(Res.string.pinholeroom_find_oak_day),
                ),
                PinholeFind(
                    stringResource(Res.string.pinholeroom_find_ginkgo),
                    stringResource(Res.string.pinholeroom_find_ginkgo_day),
                ),
                PinholeFind(
                    stringResource(Res.string.pinholeroom_find_birch),
                    stringResource(Res.string.pinholeroom_find_birch_day),
                ),
            ),
        notNow = stringResource(Res.string.pinholeroom_not_now),
        allow = stringResource(Res.string.pinholeroom_allow),
        openSettings = stringResource(Res.string.pinholeroom_open_settings),
        hole = stringResource(Res.string.pinholeroom_hole),
        holdToCover = stringResource(Res.string.pinholeroom_hold_to_cover),
        tapToTurnOff = stringResource(Res.string.pinholeroom_tap_to_turn_off),
        treeName = stringResource(Res.string.pinholeroom_tree_name),
        treeDetail = stringResource(Res.string.pinholeroom_tree_detail),
        treeMatch = stringResource(Res.string.pinholeroom_tree_match),
        liveTitle = stringResource(Res.string.pinholeroom_live_title),
        liveDetail = stringResource(Res.string.pinholeroom_live_detail),
        spokenLettingIn = stringResource(Res.string.pinholeroom_spoken_letting_in),
        spokenOn = stringResource(Res.string.pinholeroom_spoken_on),
        spokenCovered = stringResource(Res.string.pinholeroom_spoken_covered),
        spokenOff = stringResource(Res.string.pinholeroom_spoken_off),
        spokenRefused = refused,
        spokenBlocked = refused,
        spokenStopped = stringResource(Res.string.pinholeroom_stopped),
    )
}

@Composable
internal fun PinholeRoomDemo(
    state: DemoState,
    room: PinholeRoomState = remember { PinholeRoomState() },
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(PinholeRoomSounds)
    val hand = remember(room) { PinholeRoomHand(room) }
    // The script's steps take turns: each waits for the room before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by back, a key or a screen reader: the rest of the tour stays off.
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

    val colors = if (LabTheme.isDark) PinholeRoomColors.Dark else PinholeRoomColors.Light
    val insets = demoInsets(state)
    val touch = LabTheme.colors.touch
    Box(
        Modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
    ) {
        PinholeRoom(
            state = room,
            street = KeptStreet.street,
            text = pinholeRoomText(),
            colors = colors,
            sounds = sounds,
            live = null,
            action = PinholeAction.Allow,
            onOpenRequest = {},
            onNotNow = {},
            onOpenSettings = {},
            modifier = Modifier.fillMaxSize(),
            // The room reaches the screen's foot and keeps its controls above the bar there.
            bottomInset = insets.asPaddingValues().calculateBottomPadding(),
            reducedMotion = reducedMotion,
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
            },
        )
        Canvas(Modifier.fillMaxSize()) {
            val shown = hand.shown
            if (shown <= 0f) return@Canvas
            val at = hand.at * density
            val size = if (hand.down) .82f else 1f
            scale(size, size, pivot = at) { drawTouch(touch, at, shown) }
        }
    }
}
