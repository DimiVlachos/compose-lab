package dev.dimvlachos.lab.treeringdemo.presentation.components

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
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingChat
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingPlaces
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingSounds
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingState
import dev.dimvlachos.lab.core.presentation.components.treering.TreeRingText
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.TreeRingScreenColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.treering_active
import dev.dimvlachos.lab.resources.treering_back
import dev.dimvlachos.lab.resources.treering_calendar
import dev.dimvlachos.lab.resources.treering_hint_1
import dev.dimvlachos.lab.resources.treering_hint_2
import dev.dimvlachos.lab.resources.treering_hint_3
import dev.dimvlachos.lab.resources.treering_hint_wide_1
import dev.dimvlachos.lab.resources.treering_hint_wide_2
import dev.dimvlachos.lab.resources.treering_hint_wide_3
import dev.dimvlachos.lab.resources.treering_hint_wide_4
import dev.dimvlachos.lab.resources.treering_jumped
import dev.dimvlachos.lab.resources.treering_message
import dev.dimvlachos.lab.resources.treering_messages
import dev.dimvlachos.lab.resources.treering_month_1
import dev.dimvlachos.lab.resources.treering_month_10
import dev.dimvlachos.lab.resources.treering_month_11
import dev.dimvlachos.lab.resources.treering_month_12
import dev.dimvlachos.lab.resources.treering_month_2
import dev.dimvlachos.lab.resources.treering_month_3
import dev.dimvlachos.lab.resources.treering_month_4
import dev.dimvlachos.lab.resources.treering_month_5
import dev.dimvlachos.lab.resources.treering_month_6
import dev.dimvlachos.lab.resources.treering_month_7
import dev.dimvlachos.lab.resources.treering_month_8
import dev.dimvlachos.lab.resources.treering_month_9
import dev.dimvlachos.lab.resources.treering_month_year
import dev.dimvlachos.lab.resources.treering_opened
import dev.dimvlachos.lab.resources.treering_photos
import dev.dimvlachos.lab.resources.treering_preview_who
import dev.dimvlachos.lab.resources.treering_ring_button
import dev.dimvlachos.lab.resources.treering_stats
import dev.dimvlachos.lab.resources.treering_stats_here
import dev.dimvlachos.lab.resources.treering_you
import dev.dimvlachos.lab.treeringdemo.TreeRingConversation
import dev.dimvlachos.lab.treeringdemo.TreeRingHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun rememberTreeRing(): TreeRingState = remember {
    KeptRings.take() ?: TreeRingState(TreeRingConversation.months).also { KeptRings.keep(it) }
}

// Watch starts the demo afresh, and drawing the wood again would leave the slice missing for its
// first moments. So the next run takes over the state and its wood, back in the chat at its end.
private object KeptRings {
    private var state: TreeRingState? = null

    fun take(): TreeRingState? = state?.also { it.reset() }

    fun keep(state: TreeRingState) {
        this.state = state
    }
}

@Composable
private fun treeRingText(): TreeRingText {
    val c = TreeRingConversation
    val months = c.months
    val names =
        listOf(
            stringResource(Res.string.treering_month_1),
            stringResource(Res.string.treering_month_2),
            stringResource(Res.string.treering_month_3),
            stringResource(Res.string.treering_month_4),
            stringResource(Res.string.treering_month_5),
            stringResource(Res.string.treering_month_6),
            stringResource(Res.string.treering_month_7),
            stringResource(Res.string.treering_month_8),
            stringResource(Res.string.treering_month_9),
            stringResource(Res.string.treering_month_10),
            stringResource(Res.string.treering_month_11),
            stringResource(Res.string.treering_month_12),
        )
    val you = stringResource(Res.string.treering_you)
    val monthName = months.map {
        stringResource(Res.string.treering_month_year, names[it.month - 1], it.year)
    }
    val messages = months.map {
        pluralStringResource(Res.plurals.treering_messages, it.count, it.count)
    }
    val photos = months.map {
        pluralStringResource(Res.plurals.treering_photos, it.photos, it.photos)
    }
    val stats =
        months.indices.map { stringResource(Res.string.treering_stats, messages[it], photos[it]) }
    val firsts = months.mapIndexed { i, m ->
        val of = c.messages.filter { it.year == m.year && it.month == m.month }
        val first = of.firstOrNull { it.photo == null } ?: of.first()
        // The prototype's made-up day of the month for the preview.
        stringResource(
            Res.string.treering_preview_who,
            if (first.fromMe) you else c.FirstName,
            names[m.month - 1].take(3),
            3 + (i * 7) % 24,
        )
    }
    return TreeRingText(
        contact = c.Contact,
        initial = c.Initial,
        active = stringResource(Res.string.treering_active),
        back = stringResource(Res.string.treering_back),
        calendar = stringResource(Res.string.treering_calendar),
        message = stringResource(Res.string.treering_message),
        hint =
            listOf(
                stringResource(Res.string.treering_hint_1),
                stringResource(Res.string.treering_hint_2),
                stringResource(Res.string.treering_hint_3, c.FirstName),
            ),
        hintWide =
            listOf(
                stringResource(Res.string.treering_hint_wide_1),
                stringResource(Res.string.treering_hint_wide_2),
                stringResource(Res.string.treering_hint_wide_3),
                stringResource(Res.string.treering_hint_wide_4),
            ),
        monthName = monthName,
        monthStats = stats,
        monthStatsHere = stats.map { stringResource(Res.string.treering_stats_here, it) },
        ringButton =
            months.indices.map {
                stringResource(Res.string.treering_ring_button, monthName[it], messages[it])
            },
        previewWho = firsts,
        opened = monthName.map { stringResource(Res.string.treering_opened, months.size, it) },
        jumped = monthName.map { stringResource(Res.string.treering_jumped, it) },
    )
}

@Composable
internal fun TreeRingDemo(
    state: DemoState,
    rings: TreeRingState = rememberTreeRing(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(TreeRingSounds)
    SideEffect { rings.reducedMotion = reducedMotion }
    val places = remember { TreeRingPlaces() }
    val hand = remember(rings) { TreeRingHand(rings, places) }
    // The script's steps take turns: each waits for the slice before it.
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

    val colors = if (LabTheme.isDark) TreeRingScreenColors.Dark else TreeRingScreenColors.Light
    val text = treeRingText()
    val stableText = remember(text.monthName, text.hint, text.calendar) { text }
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
        TreeRingChat(
            rings,
            TreeRingConversation.messages,
            stableText,
            colors,
            sounds,
            Modifier.fillMaxSize(),
            places = places,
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
