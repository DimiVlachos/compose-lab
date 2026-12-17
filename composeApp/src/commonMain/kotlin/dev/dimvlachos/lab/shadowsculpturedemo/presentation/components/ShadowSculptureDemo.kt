package dev.dimvlachos.lab.shadowsculpturedemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.LaunchPhase
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureLaunch
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureSounds
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureState
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureText
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.ShadowSculptureScreenColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.shadowsculpture_app_camera
import dev.dimvlachos.lab.resources.shadowsculpture_app_clock
import dev.dimvlachos.lab.resources.shadowsculpture_app_maps
import dev.dimvlachos.lab.resources.shadowsculpture_app_music
import dev.dimvlachos.lab.resources.shadowsculpture_app_notes
import dev.dimvlachos.lab.resources.shadowsculpture_app_photos
import dev.dimvlachos.lab.resources.shadowsculpture_app_porchlight
import dev.dimvlachos.lab.resources.shadowsculpture_app_weather
import dev.dimvlachos.lab.resources.shadowsculpture_chip_lost_found
import dev.dimvlachos.lab.resources.shadowsculpture_chip_yard_sales
import dev.dimvlachos.lab.resources.shadowsculpture_clock
import dev.dimvlachos.lab.resources.shadowsculpture_day
import dev.dimvlachos.lab.resources.shadowsculpture_event
import dev.dimvlachos.lab.resources.shadowsculpture_event_sub
import dev.dimvlachos.lab.resources.shadowsculpture_events_count
import dev.dimvlachos.lab.resources.shadowsculpture_events_label
import dev.dimvlachos.lab.resources.shadowsculpture_from_neighbors
import dev.dimvlachos.lab.resources.shadowsculpture_go_home
import dev.dimvlachos.lab.resources.shadowsculpture_greeting
import dev.dimvlachos.lab.resources.shadowsculpture_initials_a
import dev.dimvlachos.lab.resources.shadowsculpture_initials_b
import dev.dimvlachos.lab.resources.shadowsculpture_neighbors_count
import dev.dimvlachos.lab.resources.shadowsculpture_neighbors_label
import dev.dimvlachos.lab.resources.shadowsculpture_notice
import dev.dimvlachos.lab.resources.shadowsculpture_notice_sub
import dev.dimvlachos.lab.resources.shadowsculpture_open
import dev.dimvlachos.lab.resources.shadowsculpture_post
import dev.dimvlachos.lab.resources.shadowsculpture_post_short
import dev.dimvlachos.lab.resources.shadowsculpture_poster
import dev.dimvlachos.lab.resources.shadowsculpture_poster_place
import dev.dimvlachos.lab.resources.shadowsculpture_ready
import dev.dimvlachos.lab.resources.shadowsculpture_search
import dev.dimvlachos.lab.resources.shadowsculpture_tab_events
import dev.dimvlachos.lab.resources.shadowsculpture_tab_home
import dev.dimvlachos.lab.resources.shadowsculpture_tab_inbox
import dev.dimvlachos.lab.resources.shadowsculpture_tab_map
import dev.dimvlachos.lab.resources.shadowsculpture_this_week
import dev.dimvlachos.lab.resources.shadowsculpture_title
import dev.dimvlachos.lab.resources.shadowsculpture_weekday
import dev.dimvlachos.lab.shadowsculpturedemo.ShadowSculptureHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun rememberShadowSculpture(): ShadowSculptureState = remember {
    KeptLaunch.take() ?: ShadowSculptureState().also { KeptLaunch.keep(it) }
}

// Watch starts the demo afresh; the next run takes over the launch, back on the Home screen, as
// the sand mandala's does.
private object KeptLaunch {
    private var state: ShadowSculptureState? = null

    fun take(): ShadowSculptureState? {
        val kept = state ?: return null
        if (kept.phase != LaunchPhase.Home) kept.reset()
        return kept
    }

    fun keep(state: ShadowSculptureState) {
        this.state = state
    }
}

@Composable
internal fun rememberShadowSculptureText(): ShadowSculptureText {
    val apps =
        listOf(
            stringResource(Res.string.shadowsculpture_app_weather),
            stringResource(Res.string.shadowsculpture_app_notes),
            stringResource(Res.string.shadowsculpture_app_camera),
            stringResource(Res.string.shadowsculpture_app_photos),
            stringResource(Res.string.shadowsculpture_app_clock),
            stringResource(Res.string.shadowsculpture_app_porchlight),
            stringResource(Res.string.shadowsculpture_app_maps),
            stringResource(Res.string.shadowsculpture_app_music),
        )
    val chips =
        listOf(
            stringResource(Res.string.shadowsculpture_chip_yard_sales),
            stringResource(Res.string.shadowsculpture_chip_lost_found),
        )
    val tabs =
        listOf(
            stringResource(Res.string.shadowsculpture_tab_home),
            stringResource(Res.string.shadowsculpture_tab_events),
            stringResource(Res.string.shadowsculpture_tab_map),
            stringResource(Res.string.shadowsculpture_tab_inbox),
        )
    val initials =
        listOf(
            stringResource(Res.string.shadowsculpture_initials_a),
            stringResource(Res.string.shadowsculpture_initials_b),
        )
    val text =
        ShadowSculptureText(
            clock = stringResource(Res.string.shadowsculpture_clock),
            apps = apps,
            title = stringResource(Res.string.shadowsculpture_title),
            greeting = stringResource(Res.string.shadowsculpture_greeting),
            search = stringResource(Res.string.shadowsculpture_search),
            chips = chips,
            weekday = stringResource(Res.string.shadowsculpture_weekday),
            day = stringResource(Res.string.shadowsculpture_day),
            event = stringResource(Res.string.shadowsculpture_event),
            eventSub = stringResource(Res.string.shadowsculpture_event_sub),
            eventsCount = stringResource(Res.string.shadowsculpture_events_count),
            eventsLabel = stringResource(Res.string.shadowsculpture_events_label),
            neighborsCount = stringResource(Res.string.shadowsculpture_neighbors_count),
            neighborsLabel = stringResource(Res.string.shadowsculpture_neighbors_label),
            notice = stringResource(Res.string.shadowsculpture_notice),
            noticeSub = stringResource(Res.string.shadowsculpture_notice_sub),
            thisWeek = stringResource(Res.string.shadowsculpture_this_week),
            fromNeighbors = stringResource(Res.string.shadowsculpture_from_neighbors),
            poster = stringResource(Res.string.shadowsculpture_poster),
            posterPlace = stringResource(Res.string.shadowsculpture_poster_place),
            post = stringResource(Res.string.shadowsculpture_post),
            postShort = stringResource(Res.string.shadowsculpture_post_short),
            tabs = tabs,
            initials = initials,
            ready = stringResource(Res.string.shadowsculpture_ready),
            open = stringResource(Res.string.shadowsculpture_open),
            goHome = stringResource(Res.string.shadowsculpture_go_home),
        )
    return remember(text.apps, text.title, text.post, text.tabs, text.ready, text.event) { text }
}

@Composable
internal fun ShadowSculptureDemo(
    state: DemoState,
    launch: ShadowSculptureState = rememberShadowSculpture(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    SideEffect { launch.reducedMotion = reducedMotion }
    val sounds = rememberSoundPlayer(ShadowSculptureSounds)
    val hand = remember(launch) { ShadowSculptureHand(launch) }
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
        // Back to the Home screen if a stopped run left the launch anywhere else, so the clip
        // loops.
        state.setFeedResetHandler {
            turn.withLock {
                hand.stop()
                if (launch.phase != LaunchPhase.Home) launch.reset()
            }
        }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val colors =
        if (LabTheme.isDark) ShadowSculptureScreenColors.Dark else ShadowSculptureScreenColors.Light
    val text = rememberShadowSculptureText()
    val touch = LabTheme.colors.touch
    val navInset =
        if (state.recording) 0.dp
        else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    ShadowSculptureLaunch(
        launch,
        text,
        colors,
        modifier =
            Modifier.fillMaxSize()
                .windowInsetsPadding(demoInsets(state).only(WindowInsetsSides.Horizontal)),
        sounds = sounds,
        navInset = navInset,
        onTouch = { hand.stop() },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}
