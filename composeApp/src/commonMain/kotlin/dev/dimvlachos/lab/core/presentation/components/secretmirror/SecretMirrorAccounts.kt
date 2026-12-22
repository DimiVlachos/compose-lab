package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.bookshelf.shelf.ShelfTextBakers
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.secretmirror_account
import dev.dimvlachos.lab.resources.secretmirror_account_owed
import dev.dimvlachos.lab.resources.secretmirror_deposit
import dev.dimvlachos.lab.resources.secretmirror_hide
import dev.dimvlachos.lab.resources.secretmirror_hint
import dev.dimvlachos.lab.resources.secretmirror_mirror
import dev.dimvlachos.lab.resources.secretmirror_pay
import dev.dimvlachos.lab.resources.secretmirror_put_away
import dev.dimvlachos.lab.resources.secretmirror_read
import dev.dimvlachos.lab.resources.secretmirror_said_hidden
import dev.dimvlachos.lab.resources.secretmirror_said_put_away
import dev.dimvlachos.lab.resources.secretmirror_said_shown
import dev.dimvlachos.lab.resources.secretmirror_show
import dev.dimvlachos.lab.resources.secretmirror_tab_accounts
import dev.dimvlachos.lab.resources.secretmirror_tab_activity
import dev.dimvlachos.lab.resources.secretmirror_tab_cards
import dev.dimvlachos.lab.resources.secretmirror_tab_profile
import dev.dimvlachos.lab.resources.secretmirror_title
import dev.dimvlachos.lab.resources.secretmirror_transfer
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

internal val SecretMirrorSounds =
    setOf(
        Sound.SecretMirrorFall,
        Sound.SecretMirrorRise,
        Sound.SecretMirrorGrab,
        Sound.SecretMirrorSet,
        Sound.SecretMirrorNear,
    )

internal data class MirrorBakeKey(
    val layout: MirrorLayout,
    val dark: Boolean,
    val density: Float,
    val accounts: List<MirrorAccount>,
    val words: MirrorWords,
)

internal class MirrorBake(val key: MirrorBakeKey, val painter: SecretMirrorPainter)

/**
 * Three accounts whose balances an eye button hides, each then read by standing a mirror on its
 * ring.
 */
@Composable
public fun SecretMirrorAccounts(
    accounts: List<MirrorAccount>,
    bankName: String,
    modifier: Modifier = Modifier,
) {
    SecretMirrorAccounts(remember { SecretMirrorState() }, accounts, bankName, modifier)
}

@Composable
internal fun SecretMirrorAccounts(
    state: SecretMirrorState,
    accounts: List<MirrorAccount>,
    bankName: String,
    modifier: Modifier = Modifier,
    sounds: SoundPlayer = rememberSoundPlayer(SecretMirrorSounds),
    onTouch: () -> Unit = {},
) {
    require(accounts.size == 3) { "The card has three rings" }
    val colors = if (LabTheme.isDark) SecretMirrorColors.Dark else SecretMirrorColors.Light
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val words =
        MirrorWords(
            stringResource(Res.string.secretmirror_title),
            bankName,
            stringResource(Res.string.secretmirror_hint),
            listOf(
                stringResource(Res.string.secretmirror_transfer),
                stringResource(Res.string.secretmirror_pay),
                stringResource(Res.string.secretmirror_deposit),
            ),
            listOf(
                stringResource(Res.string.secretmirror_tab_accounts),
                stringResource(Res.string.secretmirror_tab_cards),
                stringResource(Res.string.secretmirror_tab_activity),
                stringResource(Res.string.secretmirror_tab_profile),
            ),
        )

    var notice by remember { mutableStateOf("") }
    Listen(state, sounds) { notice = it }
    // Only on leaving the front: a Watch disposes this screen too, and there the mirror moves home.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        state.leave()
        notice = ""
    }
    // A notice from before a reading is not said again when the mirror leaves the ring.
    LaunchedEffect(state) {
        snapshotFlow { state.reading }.collect { if (it != null) notice = "" }
    }

    val reducedMotion = rememberReducedMotion()
    SideEffect { state.reducedMotion = reducedMotion }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (!state.moving) {
                    snapshotFlow { state.moving }.first { it }
                    last = 0L
                }
                withFrameNanos { now ->
                    // The first frame moves nothing, so a stall can't jump the mirror.
                    state.step(if (last == 0L) 0f else (now - last) / 1e9f)
                    last = now
                }
            }
        }
    }
    val still = rememberBakes(state, accounts, words, colors, density)

    val spoken = accounts.map {
        val line =
            if (it.owed) Res.string.secretmirror_account_owed else Res.string.secretmirror_account
        stringResource(line, it.name, it.spokenAmount)
    }
    val touched by rememberUpdatedState(onTouch)
    Box(
        modifier
            .background(colors.background)
            .onSizeChanged {
                if (it.width > 0 && it.height > 0) {
                    state.layout(mirrorLayout(it.width / density, it.height / density))
                }
            }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touched()
                    val id = down.id
                    val at = down.position / this.density
                    if (!state.down(at.x, at.y, id.value, down.uptimeMillis)) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    try {
                        while (true) {
                            val change =
                                awaitPointerEvent().changes.firstOrNull { it.id == id } ?: break
                            if (change.isConsumed) break
                            val to = change.position / this.density
                            state.move(to.x, to.y, id.value, change.uptimeMillis)
                            if (change.changedToUp()) {
                                state.up(to.x, to.y, id.value, change.uptimeMillis)
                                change.consume()
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        state.cancel(id.value)
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val layout = state.layout ?: return@Canvas
            val painter = still?.invoke(layout) ?: state.bake?.painter ?: return@Canvas
            with(painter) { draw(layout, state.progress, state.pose(), state.glint) }
        }
        state.layout?.let { Nodes(state, it, accounts, spoken, words.title) { touched() } }
        // Not a text composable: that would compose and measure again on the frame the mirror
        // lands.
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                text = AnnotatedString(state.reading?.let { spoken[it] } ?: notice)
            },
        )
    }
}

@Composable
private fun Listen(state: SecretMirrorState, sounds: SoundPlayer, say: (String) -> Unit) {
    val hidden by rememberUpdatedState(stringResource(Res.string.secretmirror_said_hidden))
    val shown by rememberUpdatedState(stringResource(Res.string.secretmirror_said_shown))
    val putAway by rememberUpdatedState(stringResource(Res.string.secretmirror_said_put_away))
    val said by rememberUpdatedState(say)
    DisposableEffect(state, sounds) {
        val listener: (MirrorEvent) -> Unit = { event ->
            when (event) {
                MirrorEvent.Hidden -> {
                    sounds.play(Sound.SecretMirrorFall)
                    said(hidden)
                }
                MirrorEvent.Shown -> {
                    sounds.play(Sound.SecretMirrorRise)
                    said(shown)
                }
                MirrorEvent.PutAway -> said(putAway)
                MirrorEvent.Grabbed -> sounds.play(Sound.SecretMirrorGrab)
                MirrorEvent.Near -> sounds.play(Sound.SecretMirrorNear)
                MirrorEvent.SetDown -> sounds.play(Sound.SecretMirrorSet)
            }
        }
        state.onEvent = listener
        onDispose { if (state.onEvent === listener) state.onEvent = null }
    }
}

// Until a new bake lands, the one before it is drawn stretched. A preview is a single frame, which
// can't wait for another thread, so there it gets a bake to run as it draws.
@Composable
private fun rememberBakes(
    state: SecretMirrorState,
    accounts: List<MirrorAccount>,
    words: MirrorWords,
    colors: SecretMirrorColors,
    density: Float,
): ((MirrorLayout) -> SecretMirrorPainter)? {
    val family =
        FontFamily(
            Font(Res.font.instrument_sans_medium, weight = FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, weight = FontWeight.Bold),
        )
    val resolver = LocalFontFamilyResolver.current
    val measurer =
        remember(resolver) {
            TextMeasurer(resolver, Density(1f), LayoutDirection.Ltr, cacheSize = 0)
        }
    remember(state) { state.apply { dropBakeUnless(colors.dark) } }
    val key = state.layout?.let { MirrorBakeKey(it, colors.dark, density, accounts, words) }
    LaunchedEffect(state, key) {
        if (key == null || state.bake?.key == key) return@LaunchedEffect
        val text =
            withContext(ShelfTextBakers) {
                setMirrorText(
                    measurer,
                    family,
                    key.accounts,
                    key.words,
                    colors,
                    key.layout,
                    key.density,
                )
            }
        val art =
            withContext(Dispatchers.Default) {
                bakeMirrorArtwork(key.layout, colors, text.blocks, text.labels)
            }
        state.bake = MirrorBake(key, SecretMirrorPainter(art, text))
        state.ready = true
    }
    if (!LocalInspectionMode.current) return null
    return { layout ->
        val text = setMirrorText(measurer, family, accounts, words, colors, layout, density)
        SecretMirrorPainter(
            bakeMirrorArtwork(layout, colors, text.blocks, text.labels),
            text,
        )
    }
}

// The canvas has no semantics of its own. A balance is in these nodes only while the list is shown,
// or while the mirror stands on its ring. Where the mirror is, is read inside the semantics, so
// moving it recomposes nothing.
@Composable
private fun Nodes(
    state: SecretMirrorState,
    layout: MirrorLayout,
    accounts: List<MirrorAccount>,
    spoken: List<String>,
    title: String,
    // A screen reader's action takes over from a tour as a finger does.
    onTouch: () -> Unit,
) {
    val baseline = layout.titleBaseline
    Box(
        Modifier.area(Rect(18f, baseline - 20f, 150f, baseline + 8f)).semantics {
            heading()
            contentDescription = title
        },
    )
    val eye =
        stringResource(
            if (state.hidden) Res.string.secretmirror_show else Res.string.secretmirror_hide,
        )
    Box(
        Modifier.area(Rect(layout.eye, 24f)).semantics {
            role = Role.Button
            contentDescription = eye
            onClick {
                onTouch()
                state.toggle()
                true
            }
        },
    )
    if (!state.hidden) {
        spoken.forEachIndexed { i, line ->
            val top = layout.card.top + layout.rowHeight * i
            val row = Rect(layout.card.left, top, layout.card.right, top + layout.rowHeight)
            Box(Modifier.area(row).semantics { contentDescription = line })
        }
        return
    }
    layout.rings.forEachIndexed { i, ring ->
        val half = Offset(layout.r, layout.r * MirrorOptics.Squash)
        val read = stringResource(Res.string.secretmirror_read, accounts[i].name)
        Box(
            Modifier.area(Rect(ring - half, ring + half)).semantics {
                if (state.reading == i) {
                    contentDescription = spoken[i]
                } else {
                    role = Role.Button
                    contentDescription = read
                    onClick {
                        onTouch()
                        state.sendTo(i)
                        true
                    }
                }
            },
        )
    }
    val parked = stringResource(Res.string.secretmirror_mirror)
    val out = stringResource(Res.string.secretmirror_put_away)
    Box(
        Modifier.mirrorArea(state, layout).semantics {
            role = Role.Button
            contentDescription = if (state.place == MirrorPlace.Parked) parked else out
            onClick {
                onTouch()
                state.putAway()
                true
            }
        },
    )
}

private fun Modifier.area(area: Rect): Modifier =
    absoluteOffset(area.left.dp, area.top.dp).size(area.width.dp, area.height.dp)

// The mirror is read in layout, so dragging it recomposes nothing.
private fun Modifier.mirrorArea(state: SecretMirrorState, layout: MirrorLayout): Modifier =
    layout { measurable, _ ->
        val pose = state.pose()
        val r = layout.r * pose.scale
        val width = max(48f, 2f * r).dp.toPx()
        val above = (MirrorOptics.Height + MirrorOptics.Squash) * r
        val height = max(48f, above + MirrorOptics.Squash * r).dp.toPx()
        val placeable =
            measurable.measure(Constraints.fixed(width.roundToInt(), height.roundToInt()))
        val middle = pose.foot.y + (MirrorOptics.Squash * r - above) / 2f
        layout(0, 0) {
            placeable.place(
                (pose.foot.x.dp.toPx() - width / 2f).roundToInt(),
                (middle.dp.toPx() - height / 2f).roundToInt(),
            )
        }
    }
