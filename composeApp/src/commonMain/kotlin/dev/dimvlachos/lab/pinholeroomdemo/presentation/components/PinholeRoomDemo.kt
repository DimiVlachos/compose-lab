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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.camera.CameraAccess
import dev.dimvlachos.lab.core.camera.MirrorCamera
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeAccess
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeAction
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeFind
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeGate
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoom
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomSounds
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomState
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeRoomText
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeSource
import dev.dimvlachos.lab.core.presentation.components.pinholeroom.PinholeStreet
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PinholeRoomColors
import dev.dimvlachos.lab.pinholeroomdemo.PinholeRoomHand
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.pinholeroom_allow
import dev.dimvlachos.lab.resources.pinholeroom_blocked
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
import dev.dimvlachos.lab.resources.pinholeroom_spoken_street
import dev.dimvlachos.lab.resources.pinholeroom_stopped
import dev.dimvlachos.lab.resources.pinholeroom_tap_to_turn_off
import dev.dimvlachos.lab.resources.pinholeroom_title
import dev.dimvlachos.lab.resources.pinholeroom_tree_detail
import dev.dimvlachos.lab.resources.pinholeroom_tree_match
import dev.dimvlachos.lab.resources.pinholeroom_tree_name
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

private val log = Logger.withTag("PinholeRoom")

// Watch starts the demo afresh, and painting the street again would leave the wall without it for
// its first moments. So the next run takes over the paint, and nothing else.
private object KeptStreet {
    val street = PinholeStreet()
}

private class KeptCamera {
    var camera: MirrorCamera? = null
}

private fun CameraAccess.stands() =
    when (this) {
        CameraAccess.Unavailable -> PinholeAccess.Unavailable
        is CameraAccess.Granted -> PinholeAccess.Granted
        is CameraAccess.Askable -> PinholeAccess.Askable
        is CameraAccess.Blocked -> PinholeAccess.Blocked
    }

@Composable
private fun rememberRoomCamera(room: PinholeRoomState, access: CameraAccess): MirrorCamera? {
    SideEffect {
        val stands = access.stands()
        if (room.access != stands) room.access(stands)
    }
    // Kept once granted: a grant taken away leaves a frame still to be forgotten.
    val kept = remember { KeptCamera() }
    (access as? CameraAccess.Granted)?.let { kept.camera = it.camera }
    val camera = kept.camera ?: return null
    KeptOutOfRecents(room, camera)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(room, camera, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            room.resumed()
            // The latest only, so one run has ended before the next starts.
            snapshotFlow { room.cameraWanted }
                .collectLatest { wanted ->
                    if (wanted) {
                        show(camera, room)
                    } else {
                        // A live picture still fading out keeps its frame until it has gone.
                        snapshotFlow {
                            room.source == PinholeSource.Street || room.picture == 0f
                        }
                            .first { it }
                        camera.forget()
                    }
                }
        }
    }
    return camera
}

@Composable
private fun KeptOutOfRecents(room: PinholeRoomState, camera: MirrorCamera) {
    val live by remember(room, camera) { derivedStateOf { room.cameraWanted || camera.showing } }
    if (!live) return
    DisposableEffect(camera) {
        camera.keepOutOfRecents(true)
        onDispose { camera.keepOutOfRecents(false) }
    }
}

private suspend fun show(camera: MirrorCamera, room: PinholeRoomState) = coroutineScope {
    launch {
        snapshotFlow { camera.showing }.first { it }
        room.firstFrame()
        // Only from here: a dropout left over from an earlier run says nothing about this one.
        snapshotFlow { camera.droppedOut }.collect(room::dropout)
    }
    try {
        camera.run()
    } catch (e: CancellationException) {
        // The room gives up on a camera by no longer wanting it, which ends this run.
        if (room.cameraFailed) log.w { "no frame from the camera in time, so the street is drawn" }
        throw e
    } catch (e: Exception) {
        log.w(e) { "the camera failed, so the street is drawn from here on" }
        room.fail()
    }
}

@Composable
private fun rememberCameraAsk(room: PinholeRoomState, access: CameraAccess): () -> Unit {
    val current by rememberUpdatedState(access)
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<Job?>(null) }
    return ask@{
        // Leaving with a finger down ends its press only after the launcher is gone.
        if (!scope.isActive) return@ask
        // Only with the cover waiting ajar: never over a street already on show.
        if (asking?.isActive == true || room.gate != PinholeGate.Ajar) return@ask
        // Undispatched: the dialog is asked for within the tap itself.
        asking =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                val asked = current as? CameraAccess.Askable ?: return@launch
                asked.ask()
                snapshotFlow { current }.first { it !== asked }
                // Still askable, the answer was no. Refused for good comes as its own access.
                if (current is CameraAccess.Askable) room.refused()
            }
    }
}

@Composable
private fun pinholeRoomText(): PinholeRoomText {
    val blocked = stringResource(Res.string.pinholeroom_blocked)
    val refused = stringResource(Res.string.pinholeroom_spoken_refused)
    return PinholeRoomText(
        brand = stringResource(Res.string.pinholeroom_brand),
        place = stringResource(Res.string.pinholeroom_place),
        title = stringResource(Res.string.pinholeroom_title),
        body = stringResource(Res.string.pinholeroom_body),
        off = stringResource(Res.string.pinholeroom_off),
        blocked = blocked,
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
        spokenStreet = stringResource(Res.string.pinholeroom_spoken_street),
        spokenCovered = stringResource(Res.string.pinholeroom_spoken_covered),
        spokenOff = stringResource(Res.string.pinholeroom_spoken_off),
        spokenRefused = refused,
        spokenBlocked = blocked,
        spokenStopped = stringResource(Res.string.pinholeroom_stopped),
    )
}

@Composable
internal fun PinholeRoomDemo(
    state: DemoState,
    cameraAccess: @Composable (enabled: Boolean) -> CameraAccess,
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

    // Never while recorded: a clip shows only the drawn street. Watched, the room is told there
    // is no camera either, but where it stands is kept at hand for the touch that ends the tour.
    val standing = cameraAccess(!state.recording)
    val access = if (state.replay) CameraAccess.Unavailable else standing
    val camera = rememberRoomCamera(room, access)
    val ask = rememberCameraAsk(room, standing)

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
            live = camera?.mirror,
            action =
                if (access is CameraAccess.Blocked) PinholeAction.Settings else PinholeAction.Allow,
            onOpenRequest = ask,
            onNotNow = {},
            onOpenSettings = { (access as? CameraAccess.Blocked)?.openSettings?.invoke() },
            modifier = Modifier.fillMaxSize(),
            // The room reaches the screen's foot and keeps its controls above the bar there.
            bottomInset = insets.asPaddingValues().calculateBottomPadding(),
            reducedMotion = reducedMotion,
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
                // This touch may open the room before a composition has said where the camera
                // stands: the screen ends the tour before the room sees the finger.
                room.access(standing.stands())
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
