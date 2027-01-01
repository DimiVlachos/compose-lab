package dev.dimvlachos.lab.bedsheetdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.dimvlachos.lab.bedsheetdemo.BedsheetHand
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetSheet
import dev.dimvlachos.lab.core.presentation.components.bedsheet.BedsheetState
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.isWideStage
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.bedsheet_canceled
import dev.dimvlachos.lab.resources.bedsheet_guests_many
import dev.dimvlachos.lab.resources.bedsheet_guests_one
import dev.dimvlachos.lab.resources.bedsheet_reserved_for
import dev.dimvlachos.lab.resources.gelasio_regular
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

private val BedsheetSounds = setOf(Sound.BedsheetLow, Sound.BedsheetHigh)

// The prototype's wind: louder with the hem's speed and with the air caught under the cloth.
private const val FastHem = 2200f
private const val BySpeed = .8f
private const val ByAir = .18f

@Composable
internal fun BedsheetDemo(
    state: DemoState,
    room: BedsheetRoom = rememberBedsheetRoom(),
    sounds: SoundPlayer = rememberSoundPlayer(BedsheetSounds),
) {
    LaunchedEffect(room) { room.loadPhotos() }
    val hand = remember(room) { BedsheetHand(room.sheet) }
    // The script's steps take turns: each waits for the cloth.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by a finger: the rest of the tour stays off.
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
    val takeOver by rememberUpdatedState {
        hand.stop()
        if (state.replay) state.endReplay()
    }
    // Out of the app a tour ends as under a real finger, or it would play on holding nothing.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state.replay) takeOver() }
    Wind(room.sheet, sounds)

    val dark = LabTheme.isDark
    val colors = if (dark) BedsheetColors.Dark else BedsheetColors.Light
    val touch = LabTheme.colors.touch
    val insets = demoInsets(state)
    val foot = insets.asPaddingValues().calculateBottomPadding()
    val fonts = roomFonts()
    var said by remember { mutableStateOf("") }
    val change = announced(room) { said = it }

    Box(
        Modifier.fillMaxSize()
            .background(colors.page)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().pointerInput(hand) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    takeOver()
                }
            },
        ) {
            val wide = isWideStage(maxWidth, maxHeight)
            val spread = ((maxHeight.value - 588f) / 160f).coerceIn(0f, 1f)
            BedsheetSheet(
                state = room.sheet,
                colors = colors,
                loom = room.loom,
                look = { room.booking.now },
                foot = foot,
                stopAt = room.lines::stop,
                page = { RoomPage(room, colors, fonts, dark, wide, foot) },
            ) {
                ReserveForm(room.booking, change, fonts, wide, spread)
            }
            Canvas(Modifier.fillMaxSize()) {
                val alpha = hand.shown
                if (alpha <= 0f) return@Canvas
                val at = hand.at * density
                val pressed = if (hand.down) .82f else 1f
                scale(pressed, pressed, pivot = at) { drawTouch(touch, at, alpha) }
            }
            Box(
                Modifier.size(1.dp).semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = said
                },
            )
        }
    }
}

@Composable
private fun roomFonts(): RoomFonts {
    val medium = Font(Res.font.instrument_sans_medium, FontWeight.Medium)
    val bold = Font(Res.font.instrument_sans_bold, FontWeight.Bold)
    val serif = Font(Res.font.gelasio_regular)
    return remember(medium, bold, serif) { RoomFonts(FontFamily(medium, bold), FontFamily(serif)) }
}

// Has the words for every booking at hand, or each pick would compose the whole demo again.
@Composable
private fun announced(
    room: BedsheetRoom,
    say: (String) -> Unit,
): ((Booking) -> Booking) -> Unit {
    val stays = Stays.map { "${stringResource(it.name)}, ${it.price}" }
    val guests =
        Booking.Guests.associateWith {
            if (it == 1) stringResource(Res.string.bedsheet_guests_one)
            else stringResource(Res.string.bedsheet_guests_many, it)
        }
    val reserved = Stays.map {
        stringResource(Res.string.bedsheet_reserved_for, stringResource(it.short))
    }
    val canceled = stringResource(Res.string.bedsheet_canceled)
    return remember(room, say, stays, guests, reserved, canceled) {
        { change ->
            val was = room.booking.now
            val next = change(was)
            if (next != was) {
                room.booking.now = next
                say(
                    when {
                        next.stay != was.stay -> stays[next.stay]
                        next.guests != was.guests -> guests.getValue(next.guests)
                        next.reserved -> reserved[next.stay]
                        else -> canceled
                    },
                )
            }
        }
    }
}

@Composable
private fun Wind(sheet: BedsheetState, sounds: SoundPlayer) {
    LaunchedEffect(sheet, sounds) {
        snapshotFlow { sheet.moving }
            .collectLatest { moving ->
                if (!moving) return@collectLatest
                val low = sounds.loop(Sound.BedsheetLow, 0f)
                val high = sounds.loop(Sound.BedsheetHigh, 0f)
                try {
                    while (true) {
                        withFrameNanos {}
                        val speed = min(1f, abs(sheet.hemV) / FastHem)
                        val loud = min(1f, speed * BySpeed + sheet.air * ByAir)
                        low.setVolume(loud * (1f - speed))
                        high.setVolume(loud * speed)
                    }
                } finally {
                    low.stop()
                    high.stop()
                }
            }
    }
}

@Preview(widthDp = 411, heightDp = 812)
@Composable
private fun BedsheetDemoLightPreview() = BedsheetDemoPreview(dark = false)

@Preview(widthDp = 411, heightDp = 812)
@Composable
private fun BedsheetDemoDarkPreview() = BedsheetDemoPreview(dark = true)

// The host that renders previews has no SoundPool.
@Composable
private fun BedsheetDemoPreview(dark: Boolean) {
    val room = remember { BedsheetRoom() }
    LabTheme(darkTheme = dark) { BedsheetDemo(DemoState(), room, SilentSoundPlayer) }
}
