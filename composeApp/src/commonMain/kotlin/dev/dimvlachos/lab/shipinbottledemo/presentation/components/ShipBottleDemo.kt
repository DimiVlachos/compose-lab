package dev.dimvlachos.lab.shipinbottledemo.presentation.components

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
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleReader
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleSounds
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleState
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipBottleText
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipPhase
import dev.dimvlachos.lab.core.presentation.components.shipinbottle.ShipPlaces
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.ShipBottleColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.shipinbottle_app
import dev.dimvlachos.lab.resources.shipinbottle_bottle
import dev.dimvlachos.lab.resources.shipinbottle_bottled_said
import dev.dimvlachos.lab.resources.shipinbottle_byline
import dev.dimvlachos.lab.resources.shipinbottle_cancelled_said
import dev.dimvlachos.lab.resources.shipinbottle_cape_time
import dev.dimvlachos.lab.resources.shipinbottle_cape_title
import dev.dimvlachos.lab.resources.shipinbottle_caption
import dev.dimvlachos.lab.resources.shipinbottle_dek
import dev.dimvlachos.lab.resources.shipinbottle_hero
import dev.dimvlachos.lab.resources.shipinbottle_hint_body
import dev.dimvlachos.lab.resources.shipinbottle_hint_title
import dev.dimvlachos.lab.resources.shipinbottle_kicker
import dev.dimvlachos.lab.resources.shipinbottle_library
import dev.dimvlachos.lab.resources.shipinbottle_offline
import dev.dimvlachos.lab.resources.shipinbottle_offline_copy
import dev.dimvlachos.lab.resources.shipinbottle_para_1
import dev.dimvlachos.lab.resources.shipinbottle_para_2
import dev.dimvlachos.lab.resources.shipinbottle_para_3
import dev.dimvlachos.lab.resources.shipinbottle_para_4
import dev.dimvlachos.lab.resources.shipinbottle_para_5
import dev.dimvlachos.lab.resources.shipinbottle_para_6
import dev.dimvlachos.lab.resources.shipinbottle_pull
import dev.dimvlachos.lab.resources.shipinbottle_quote
import dev.dimvlachos.lab.resources.shipinbottle_removed_said
import dev.dimvlachos.lab.resources.shipinbottle_running_head
import dev.dimvlachos.lab.resources.shipinbottle_salt_time
import dev.dimvlachos.lab.resources.shipinbottle_salt_title
import dev.dimvlachos.lab.resources.shipinbottle_save
import dev.dimvlachos.lab.resources.shipinbottle_saved_action
import dev.dimvlachos.lab.resources.shipinbottle_saved_one
import dev.dimvlachos.lab.resources.shipinbottle_saved_said
import dev.dimvlachos.lab.resources.shipinbottle_saved_two
import dev.dimvlachos.lab.resources.shipinbottle_saving
import dev.dimvlachos.lab.resources.shipinbottle_saving_action
import dev.dimvlachos.lab.resources.shipinbottle_shelf
import dev.dimvlachos.lab.resources.shipinbottle_tag
import dev.dimvlachos.lab.resources.shipinbottle_title
import dev.dimvlachos.lab.shipinbottledemo.ShipBottleHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource

@Composable internal fun rememberShipBottle(): ShipBottleState = remember { KeptShip.take() }

// Watch starts the demo afresh; the next run takes over the ship already made, back at its
// article, so nothing is built again behind the first frames.
private object KeptShip {
    private var state: ShipBottleState? = null

    fun take(): ShipBottleState {
        val kept = state ?: ShipBottleState().also { state = it }
        kept.reset()
        return kept
    }
}

@Composable
internal fun rememberShipBottleText(): ShipBottleText =
    ShipBottleText(
        library = stringResource(Res.string.shipinbottle_library),
        app = stringResource(Res.string.shipinbottle_app),
        save = stringResource(Res.string.shipinbottle_save),
        saving = stringResource(Res.string.shipinbottle_saving),
        offline = stringResource(Res.string.shipinbottle_offline),
        savingAction = stringResource(Res.string.shipinbottle_saving_action),
        savedAction = stringResource(Res.string.shipinbottle_saved_action),
        kicker = stringResource(Res.string.shipinbottle_kicker),
        title = stringResource(Res.string.shipinbottle_title),
        dek = stringResource(Res.string.shipinbottle_dek),
        byline = stringResource(Res.string.shipinbottle_byline),
        offlineCopy = stringResource(Res.string.shipinbottle_offline_copy),
        heroDescription = stringResource(Res.string.shipinbottle_hero),
        caption = stringResource(Res.string.shipinbottle_caption),
        paragraphs =
            listOf(
                stringResource(Res.string.shipinbottle_para_1),
                stringResource(Res.string.shipinbottle_para_2),
                stringResource(Res.string.shipinbottle_para_3),
                stringResource(Res.string.shipinbottle_para_4),
                stringResource(Res.string.shipinbottle_para_5),
                stringResource(Res.string.shipinbottle_para_6),
            ),
        quote = stringResource(Res.string.shipinbottle_quote),
        hintTitle = stringResource(Res.string.shipinbottle_hint_title),
        hintBody = stringResource(Res.string.shipinbottle_hint_body),
        shelf = stringResource(Res.string.shipinbottle_shelf),
        savedOne = stringResource(Res.string.shipinbottle_saved_one),
        savedTwo = stringResource(Res.string.shipinbottle_saved_two),
        bottle = stringResource(Res.string.shipinbottle_bottle),
        tag = stringResource(Res.string.shipinbottle_tag),
        runningHead = stringResource(Res.string.shipinbottle_running_head),
        pull = stringResource(Res.string.shipinbottle_pull),
        saltTitle = stringResource(Res.string.shipinbottle_salt_title),
        saltTime = stringResource(Res.string.shipinbottle_salt_time),
        capeTitle = stringResource(Res.string.shipinbottle_cape_title),
        capeTime = stringResource(Res.string.shipinbottle_cape_time),
        bottled = stringResource(Res.string.shipinbottle_bottled_said),
        saved = stringResource(Res.string.shipinbottle_saved_said),
        removed = stringResource(Res.string.shipinbottle_removed_said),
        cancelled = stringResource(Res.string.shipinbottle_cancelled_said),
    )

@Composable
internal fun ShipBottleDemo(
    state: DemoState,
    ship: ShipBottleState = rememberShipBottle(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(ShipBottleSounds)
    val places = remember { ShipPlaces() }
    val hand = remember(ship) { ShipBottleHand(ship, places) }
    // The script's moves take turns: each waits for the ship before it.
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
        // Back at the article if a stopped run left the ship anywhere else, so the clip loops; a
        // save the user made is theirs.
        state.setFeedResetHandler {
            turn.withLock {
                hand.stop()
                if (ship.phase != ShipPhase.Article) ship.resetUnlessTouched()
            }
        }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val text = rememberShipBottleText()
    val stableText = remember(text.title, text.save, text.bottled, text.paragraphs) { text }
    val colors = if (LabTheme.isDark) ShipBottleColors.Dark else ShipBottleColors.Light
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
        ShipBottleReader(
            ship,
            stableText,
            Modifier.fillMaxSize(),
            reducedMotion = reducedMotion,
            places = places,
            sounds = sounds,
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
