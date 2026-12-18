package dev.dimvlachos.lab.cloudsteamdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import dev.dimvlachos.lab.cloudsteamdemo.CloudSteamHand
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudPhase
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamArtwork
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamLibrary
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamPlaces
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamScreenText
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamSounds
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamState
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamText
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.CloudSteamScreenColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.cloudsteam_all_safe_said
import dev.dimvlachos.lab.resources.cloudsteam_back_up
import dev.dimvlachos.lab.resources.cloudsteam_backed_sub
import dev.dimvlachos.lab.resources.cloudsteam_backed_title
import dev.dimvlachos.lab.resources.cloudsteam_backed_up_said
import dev.dimvlachos.lab.resources.cloudsteam_backing_sub
import dev.dimvlachos.lab.resources.cloudsteam_backing_title
import dev.dimvlachos.lab.resources.cloudsteam_backing_up_said
import dev.dimvlachos.lab.resources.cloudsteam_cloud_backing
import dev.dimvlachos.lab.resources.cloudsteam_cloud_empty
import dev.dimvlachos.lab.resources.cloudsteam_cloud_freeing
import dev.dimvlachos.lab.resources.cloudsteam_cloud_idle
import dev.dimvlachos.lab.resources.cloudsteam_cloud_restoring
import dev.dimvlachos.lab.resources.cloudsteam_cloud_safe
import dev.dimvlachos.lab.resources.cloudsteam_empty_sub
import dev.dimvlachos.lab.resources.cloudsteam_empty_title
import dev.dimvlachos.lab.resources.cloudsteam_free_up
import dev.dimvlachos.lab.resources.cloudsteam_freed_said
import dev.dimvlachos.lab.resources.cloudsteam_freeing_sub
import dev.dimvlachos.lab.resources.cloudsteam_freeing_title
import dev.dimvlachos.lab.resources.cloudsteam_grid
import dev.dimvlachos.lab.resources.cloudsteam_idle_sub
import dev.dimvlachos.lab.resources.cloudsteam_idle_title
import dev.dimvlachos.lab.resources.cloudsteam_initials
import dev.dimvlachos.lab.resources.cloudsteam_restore
import dev.dimvlachos.lab.resources.cloudsteam_restored_said
import dev.dimvlachos.lab.resources.cloudsteam_restored_sub
import dev.dimvlachos.lab.resources.cloudsteam_restored_title
import dev.dimvlachos.lab.resources.cloudsteam_restoring_said
import dev.dimvlachos.lab.resources.cloudsteam_restoring_sub
import dev.dimvlachos.lab.resources.cloudsteam_restoring_title
import dev.dimvlachos.lab.resources.cloudsteam_start_over
import dev.dimvlachos.lab.resources.cloudsteam_started_over_said
import dev.dimvlachos.lab.resources.cloudsteam_tab_albums
import dev.dimvlachos.lab.resources.cloudsteam_tab_for_you
import dev.dimvlachos.lab.resources.cloudsteam_tab_library
import dev.dimvlachos.lab.resources.cloudsteam_tab_search
import dev.dimvlachos.lab.resources.cloudsteam_time
import dev.dimvlachos.lab.resources.cloudsteam_title
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun rememberCloudSteam(): CloudSteamState = remember {
    KeptCloud.take() ?: CloudSteamState().also { KeptCloud.keep(it) }
}

// Watch starts the demo afresh, and painting 24 photos again would leave the grid blank for a few
// frames: a flash. So the next run takes over the library and its paintings, back at the start.
private object KeptCloud {
    private var state: CloudSteamState? = null
    val artwork = CloudSteamArtwork()

    fun take(): CloudSteamState? {
        val kept = state ?: return null
        if (kept.phase != CloudPhase.Idle || kept.pressed) kept.reset()
        return kept
    }

    fun keep(state: CloudSteamState) {
        this.state = state
    }
}

@Composable
internal fun CloudSteamDemo(
    state: DemoState,
    library: CloudSteamState = rememberCloudSteam(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(CloudSteamSounds)
    SideEffect { library.reducedMotion = reducedMotion }
    val places = remember { CloudSteamPlaces() }
    val hand = remember(library) { CloudSteamHand(library, places) }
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
        state.setControlTapHandler { control -> turn.withLock { step { hand.play(control) } } }
        // Back to the start if a stopped run left the library anywhere else, so the clip loops.
        state.setFeedResetHandler {
            turn.withLock {
                hand.stop()
                if (library.phase != CloudPhase.Idle) library.reset()
            }
        }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val colors = if (LabTheme.isDark) CloudSteamScreenColors.Dark else CloudSteamScreenColors.Light
    val text = cloudSteamText()
    val stable = remember(text) { text }
    val touch = LabTheme.colors.touch
    val density = LocalDensity.current
    Box(
        Modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(demoInsets(state))
            .onSizeChanged {
                hand.screenW = it.width / density.density
                hand.screenH = it.height / density.density
            },
    ) {
        CloudSteamLibrary(
            library,
            stable,
            colors,
            sounds,
            modifier = Modifier.fillMaxSize(),
            artwork = KeptCloud.artwork,
            places = places,
            onTouch = { hand.stop() },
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

@Composable
private fun cloudSteamText() =
    CloudSteamScreenText(
        strip =
            CloudSteamText(
                idleTitle = stringResource(Res.string.cloudsteam_idle_title),
                idleSub = stringResource(Res.string.cloudsteam_idle_sub),
                backingTitle = stringResource(Res.string.cloudsteam_backing_title),
                backingSub = stringResource(Res.string.cloudsteam_backing_sub),
                backedTitle = stringResource(Res.string.cloudsteam_backed_title),
                backedSub = stringResource(Res.string.cloudsteam_backed_sub),
                freeingTitle = stringResource(Res.string.cloudsteam_freeing_title),
                freeingSub = stringResource(Res.string.cloudsteam_freeing_sub),
                emptyTitle = stringResource(Res.string.cloudsteam_empty_title),
                emptySub = stringResource(Res.string.cloudsteam_empty_sub),
                restoringTitle = stringResource(Res.string.cloudsteam_restoring_title),
                restoringSub = stringResource(Res.string.cloudsteam_restoring_sub),
                restoredTitle = stringResource(Res.string.cloudsteam_restored_title),
                restoredSub = stringResource(Res.string.cloudsteam_restored_sub),
                cloudIdle = stringResource(Res.string.cloudsteam_cloud_idle),
                cloudBacking = stringResource(Res.string.cloudsteam_cloud_backing),
                cloudSafe = stringResource(Res.string.cloudsteam_cloud_safe),
                cloudFreeing = stringResource(Res.string.cloudsteam_cloud_freeing),
                cloudEmpty = stringResource(Res.string.cloudsteam_cloud_empty),
                cloudRestoring = stringResource(Res.string.cloudsteam_cloud_restoring),
            ),
        time = stringResource(Res.string.cloudsteam_time),
        title = stringResource(Res.string.cloudsteam_title),
        initials = stringResource(Res.string.cloudsteam_initials),
        grid = stringResource(Res.string.cloudsteam_grid),
        backUp = stringResource(Res.string.cloudsteam_back_up),
        freeUp = stringResource(Res.string.cloudsteam_free_up),
        restore = stringResource(Res.string.cloudsteam_restore),
        startOver = stringResource(Res.string.cloudsteam_start_over),
        tabs =
            listOf(
                stringResource(Res.string.cloudsteam_tab_library),
                stringResource(Res.string.cloudsteam_tab_for_you),
                stringResource(Res.string.cloudsteam_tab_albums),
                stringResource(Res.string.cloudsteam_tab_search),
            ),
        backingUp = stringResource(Res.string.cloudsteam_backing_up_said),
        backedUp = stringResource(Res.string.cloudsteam_backed_up_said),
        freed = stringResource(Res.string.cloudsteam_freed_said),
        restoring = stringResource(Res.string.cloudsteam_restoring_said),
        restored = stringResource(Res.string.cloudsteam_restored_said),
        allSafe = stringResource(Res.string.cloudsteam_all_safe_said),
        startedOver = stringResource(Res.string.cloudsteam_started_over_said),
    )
