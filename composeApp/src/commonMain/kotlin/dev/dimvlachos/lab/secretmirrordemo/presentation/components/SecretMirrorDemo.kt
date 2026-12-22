package dev.dimvlachos.lab.secretmirrordemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.secretmirror.MirrorAccount
import dev.dimvlachos.lab.core.presentation.components.secretmirror.SecretMirrorAccounts
import dev.dimvlachos.lab.core.presentation.components.secretmirror.SecretMirrorSounds
import dev.dimvlachos.lab.core.presentation.components.secretmirror.SecretMirrorState
import dev.dimvlachos.lab.core.presentation.components.secretmirror.mirrorLayout
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.secretmirror_bank
import dev.dimvlachos.lab.resources.secretmirror_checking
import dev.dimvlachos.lab.resources.secretmirror_checking_amount
import dev.dimvlachos.lab.resources.secretmirror_checking_last
import dev.dimvlachos.lab.resources.secretmirror_checking_place
import dev.dimvlachos.lab.resources.secretmirror_checking_short
import dev.dimvlachos.lab.resources.secretmirror_checking_spoken
import dev.dimvlachos.lab.resources.secretmirror_savings
import dev.dimvlachos.lab.resources.secretmirror_savings_amount
import dev.dimvlachos.lab.resources.secretmirror_savings_last
import dev.dimvlachos.lab.resources.secretmirror_savings_place
import dev.dimvlachos.lab.resources.secretmirror_savings_short
import dev.dimvlachos.lab.resources.secretmirror_savings_spoken
import dev.dimvlachos.lab.resources.secretmirror_travel
import dev.dimvlachos.lab.resources.secretmirror_travel_amount
import dev.dimvlachos.lab.resources.secretmirror_travel_last
import dev.dimvlachos.lab.resources.secretmirror_travel_place
import dev.dimvlachos.lab.resources.secretmirror_travel_short
import dev.dimvlachos.lab.resources.secretmirror_travel_spoken
import dev.dimvlachos.lab.secretmirrordemo.SecretMirrorHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun rememberSecretMirror(state: DemoState): SecretMirrorState = remember {
    KeptMirror.take(recording = state.recording, replay = state.replay)
}

// Watch starts the demo afresh, and baking the ink again would leave the page blank for its first
// moments. So the next run takes over the state and its bake. Only Watch takes it as it stands:
// every other open hides the list again.
private object KeptMirror {
    private var kept: SecretMirrorState? = null

    fun take(recording: Boolean, replay: Boolean): SecretMirrorState {
        val state = kept
        // The script's first move hides the list, so a tour starts on it.
        if (state == null) {
            return SecretMirrorState(hidden = !recording && !replay).also { kept = it }
        }
        if (!replay) state.reset(hidden = !recording)
        return state
    }
}

@Composable
private fun accounts(): List<MirrorAccount> =
    listOf(
        MirrorAccount(
            stringResource(Res.string.secretmirror_checking),
            stringResource(Res.string.secretmirror_checking_short),
            stringResource(Res.string.secretmirror_checking_amount),
            stringResource(Res.string.secretmirror_checking_spoken),
            stringResource(Res.string.secretmirror_checking_place),
            stringResource(Res.string.secretmirror_checking_last),
            listOf(.3f, .42f, .36f, .6f, .5f, .72f, .66f, .85f),
            owed = false,
        ),
        MirrorAccount(
            stringResource(Res.string.secretmirror_savings),
            stringResource(Res.string.secretmirror_savings_short),
            stringResource(Res.string.secretmirror_savings_amount),
            stringResource(Res.string.secretmirror_savings_spoken),
            stringResource(Res.string.secretmirror_savings_place),
            stringResource(Res.string.secretmirror_savings_last),
            listOf(.2f, .28f, .34f, .45f, .52f, .6f, .74f, .86f),
            owed = false,
        ),
        MirrorAccount(
            stringResource(Res.string.secretmirror_travel),
            stringResource(Res.string.secretmirror_travel_short),
            stringResource(Res.string.secretmirror_travel_amount),
            stringResource(Res.string.secretmirror_travel_spoken),
            stringResource(Res.string.secretmirror_travel_place),
            stringResource(Res.string.secretmirror_travel_last),
            listOf(.7f, .55f, .62f, .4f, .48f, .3f, .42f, .25f),
            owed = true,
        ),
    )

@Composable
internal fun SecretMirrorDemo(
    state: DemoState,
    mirror: SecretMirrorState = rememberSecretMirror(state),
    sounds: SoundPlayer = rememberSoundPlayer(SecretMirrorSounds),
) {
    val hand = remember(mirror) { SecretMirrorHand(mirror) }
    // The script's steps take turns: each waits for the ink before it.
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
    // A tour starts from the list, so a hidden one stands up first.
    LaunchedEffect(mirror) { if (state.replay) mirror.turnTo(false) }
    val takeOver = {
        hand.stop()
        if (state.replay) state.endReplay()
    }
    // Out of the app a tour ends as under a real finger, or it would play on holding nothing.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state.replay) takeOver() }

    val colors = if (LabTheme.isDark) SecretMirrorColors.Dark else SecretMirrorColors.Light
    val touch = LabTheme.colors.touch
    val density = LocalDensity.current.density
    Box(
        Modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(demoInsets(state))
            .onSizeChanged {
                hand.screenW = it.width / density
                hand.screenH = it.height / density
            },
    ) {
        SecretMirrorAccounts(
            mirror,
            accounts(),
            stringResource(Res.string.secretmirror_bank),
            Modifier.fillMaxSize(),
            sounds = sounds,
            onTouch = takeOver,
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

@Preview
@Composable
private fun SecretMirrorDemoDarkPreview() = SecretMirrorDemoPreview(dark = true)

@Preview
@Composable
private fun SecretMirrorDemoLightPreview() = SecretMirrorDemoPreview(dark = false)

@Preview
@Composable
private fun SecretMirrorDemoShownPreview() =
    SecretMirrorDemoPreview(dark = false) { SecretMirrorState(hidden = false) }

// A preview is one frame, so these two are moved there before it.
@Preview
@Composable
private fun SecretMirrorDemoOnRingPreview() =
    SecretMirrorDemoPreview(dark = false) {
        SecretMirrorState().apply {
            reducedMotion = true
            // Any size will do: the screen's own moves the mirror to its own ring.
            layout(mirrorLayout(427f, 844f))
            sendTo(0)
        }
    }

@Preview
@Composable
private fun SecretMirrorDemoHidingPreview() =
    SecretMirrorDemoPreview(dark = false) {
        SecretMirrorState(hidden = false).apply {
            toggle()
            ready = true
            while (progress < .45f) step(1f / 60f)
            // The host runs frames of its own, and only a ready mirror moves in them.
            ready = false
        }
    }

// The host that renders previews has no SoundPool, and each preview needs a mirror of its own.
@Composable
private fun SecretMirrorDemoPreview(
    dark: Boolean,
    mirrorFor: () -> SecretMirrorState = { SecretMirrorState() },
) {
    val mirror = remember { mirrorFor() }
    LabTheme(darkTheme = dark) { SecretMirrorDemo(DemoState(), mirror, SilentSoundPlayer) }
}
