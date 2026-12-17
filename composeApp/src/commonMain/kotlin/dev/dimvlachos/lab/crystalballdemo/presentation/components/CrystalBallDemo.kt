package dev.dimvlachos.lab.crystalballdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallPainter
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallSearch
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallSounds
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallText
import dev.dimvlachos.lab.core.presentation.components.crystalball.EventItem
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.CrystalBallScreenColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.crystalballdemo.CrystalBallHand
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.crystalball_chip_free
import dev.dimvlachos.lab.resources.crystalball_chip_kids
import dev.dimvlachos.lab.resources.crystalball_chip_tonight
import dev.dimvlachos.lab.resources.crystalball_chip_weekend
import dev.dimvlachos.lab.resources.crystalball_clear
import dev.dimvlachos.lab.resources.crystalball_cleared
import dev.dimvlachos.lab.resources.crystalball_count
import dev.dimvlachos.lab.resources.crystalball_event_1
import dev.dimvlachos.lab.resources.crystalball_event_1_time
import dev.dimvlachos.lab.resources.crystalball_event_1_where
import dev.dimvlachos.lab.resources.crystalball_event_2
import dev.dimvlachos.lab.resources.crystalball_event_2_time
import dev.dimvlachos.lab.resources.crystalball_event_2_where
import dev.dimvlachos.lab.resources.crystalball_event_3
import dev.dimvlachos.lab.resources.crystalball_event_3_time
import dev.dimvlachos.lab.resources.crystalball_event_3_where
import dev.dimvlachos.lab.resources.crystalball_initials
import dev.dimvlachos.lab.resources.crystalball_label
import dev.dimvlachos.lab.resources.crystalball_near
import dev.dimvlachos.lab.resources.crystalball_no_suggestions
import dev.dimvlachos.lab.resources.crystalball_nothing
import dev.dimvlachos.lab.resources.crystalball_picked
import dev.dimvlachos.lab.resources.crystalball_placeholder
import dev.dimvlachos.lab.resources.crystalball_suggestions
import dev.dimvlachos.lab.resources.crystalball_sweep
import dev.dimvlachos.lab.resources.crystalball_title
import dev.dimvlachos.lab.resources.crystalball_where
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal val LarkspurEvents =
    listOf(
        EventItem("Haunted hayride", "Brightwater Farm · tonight 7 PM"),
        EventItem("Haunted house on Route 9", "The Old Mill · until midnight"),
        EventItem("Haunted history walk", "Larkspur Historical Society"),
        EventItem("Harvest moon concert", "Larkspur Commons bandstand"),
        EventItem("Hot cider tasting", "Copper Kettle Cider House"),
        EventItem("Pumpkin carving night", "Maple Street Library"),
        EventItem("Pumpkin patch & hay maze", "Wren Hill Orchard"),
        EventItem("Pie contest", "First Church Hall · 5 PM"),
        EventItem("Costume parade", "Main Street · 6 PM"),
        EventItem("Candy crawl", "Downtown shops · 4 to 6 PM"),
        EventItem("Corn maze by flashlight", "Hollister Acres"),
        EventItem("Ghost tour by lantern", "Old Town Green · 8 PM"),
        EventItem("Graveyard stories", "St. Brigid's churchyard"),
        EventItem("Spooky story hour", "Maple Street Library · kids"),
        EventItem("Scarecrow festival", "Larkspur Commons"),
        EventItem("Trick-or-treat trail", "Pine Ridge Park"),
        EventItem("Witch's brew bake sale", "Elm Street School"),
        EventItem("Moonlight movie night", "Riverside Lawn · bring a blanket"),
        EventItem("Bonfire & s'mores", "Lake Tamsin Beach"),
        EventItem("Cider donuts", "Copper Kettle Cider House"),
    )

@Composable
internal fun rememberCrystalBall(): CrystalBallState {
    val scope = rememberCoroutineScope()
    val field = rememberTextFieldState()
    return remember(scope, field) { CrystalBallState(LarkspurEvents, field, scope) }
}

// Watch starts the demo afresh; the ball's baked sprites are kept, so a new run doesn't flash
// while they are drawn again.
private object KeptBall {
    val painter = CrystalBallPainter()
}

@Composable
internal fun CrystalBallDemo(
    state: DemoState,
    ball: CrystalBallState = rememberCrystalBall(),
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(CrystalBallSounds)
    SideEffect { ball.reducedMotion = reducedMotion }
    val hand = remember(ball, sounds) { CrystalBallHand(ball, sounds) }
    // The script's moves take turns: each waits for the ball before it.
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
        onDispose { state.setControlTapHandler(null) }
    }
    LaunchedEffect(state, hand) {
        snapshotFlow { state.replay }.drop(1).collect { if (!it) hand.stop() }
    }

    val colors =
        if (LabTheme.isDark) CrystalBallScreenColors.Dark else CrystalBallScreenColors.Light
    val counts = (1..4).map { pluralStringResource(Res.plurals.crystalball_count, it, it) }
    val text =
        CrystalBallText(
            label = stringResource(Res.string.crystalball_label),
            placeholder = stringResource(Res.string.crystalball_placeholder),
            clear = stringResource(Res.string.crystalball_clear),
            suggestions = stringResource(Res.string.crystalball_suggestions),
            sweepHint = stringResource(Res.string.crystalball_sweep),
            nothing = stringResource(Res.string.crystalball_nothing),
            count = { n -> counts[(n - 1).coerceIn(0, counts.lastIndex)] },
            noSuggestions = stringResource(Res.string.crystalball_no_suggestions),
            picked = { title -> stringResource(Res.string.crystalball_picked, title) },
            cleared = stringResource(Res.string.crystalball_cleared),
        )
    val touch = LabTheme.colors.touch
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    Box(
        Modifier.fillMaxSize()
            .background(colors.background)
            // The search makes room for the keyboard itself, under its panel only.
            .windowInsetsPadding(demoInsets(state).exclude(WindowInsets.ime))
            .onSizeChanged {
                hand.screenW = it.width / density.density
                hand.screenH = it.height / density.density
            },
    ) {
        CrystalBallSearch(
            ball,
            text,
            colors,
            modifier = Modifier.fillMaxSize(),
            sounds = sounds,
            painter = KeptBall.painter,
            onTouch = { hand.stop() },
            header = { Header(colors) },
        ) {
            Tonight(
                colors,
                Modifier.pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } },
            )
        }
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
private fun Header(colors: CrystalBallScreenColors) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                stringResource(Res.string.crystalball_where),
                style = TextStyle(fontSize = 12.5.sp),
                color = { colors.muted },
                maxLines = 1,
            )
            BasicText(
                stringResource(Res.string.crystalball_title),
                Modifier.padding(top = 2.dp).semantics { heading() },
                style =
                    TextStyle(
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 1.15.em,
                        letterSpacing = (-.012).em,
                    ),
                color = { colors.ink },
                maxLines = 1,
            )
        }
        Box(
            Modifier.size(36.dp)
                .background(
                    Brush.linearGradient(
                        listOf(
                            CrystalBallScreenColors.Avatar.first,
                            CrystalBallScreenColors.Avatar.second,
                        ),
                    ),
                    CircleShape,
                )
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                stringResource(Res.string.crystalball_initials),
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = { Color.White },
            )
        }
    }
}

@Composable
private fun Tonight(colors: CrystalBallScreenColors, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 2.dp).clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (chip in
                listOf(
                    Res.string.crystalball_chip_tonight,
                    Res.string.crystalball_chip_weekend,
                    Res.string.crystalball_chip_free,
                    Res.string.crystalball_chip_kids,
                )) BasicText(
                stringResource(chip),
                Modifier.background(colors.card, ChipShape)
                    .hairline(colors.line, 999f)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = TextStyle(fontSize = 12.5.sp),
                color = { colors.ink },
                maxLines = 1,
            )
        }
        BasicText(
            stringResource(Res.string.crystalball_near).uppercase(),
            Modifier.padding(start = 4.dp).semantics { heading() },
            style = TextStyle(fontSize = 11.5.sp, letterSpacing = .08.em),
            color = { colors.muted },
        )
        Card(
            colors,
            CrystalBallScreenColors.PumpkinArt,
            PumpkinPath,
            Res.string.crystalball_event_1,
            Res.string.crystalball_event_1_where,
            Res.string.crystalball_event_1_time,
        )
        Card(
            colors,
            CrystalBallScreenColors.LanternArt,
            LanternPath,
            Res.string.crystalball_event_2,
            Res.string.crystalball_event_2_where,
            Res.string.crystalball_event_2_time,
        )
        Card(
            colors,
            CrystalBallScreenColors.BonfireArt,
            BonfirePath,
            Res.string.crystalball_event_3,
            Res.string.crystalball_event_3_where,
            Res.string.crystalball_event_3_time,
        )
    }
}

@Composable
private fun Card(
    colors: CrystalBallScreenColors,
    art: Pair<Color, Color>,
    icon: String,
    title: StringResource,
    where: StringResource,
    time: StringResource,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(colors.card, CardShape)
            .hairline(colors.line, 16f)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val path = remember(icon) { PathParser().parsePathString(icon).toPath() }
        Canvas(
            Modifier.size(52.dp)
                .background(Brush.linearGradient(listOf(art.first, art.second)), ArtShape)
                .clearAndSetSemantics {},
        ) {
            val s = 26.dp.toPx() / 26f
            val o = (size.width - 26.dp.toPx()) / 2
            translate(o, o) {
                scale(s, s, pivot = Offset.Zero) {
                    drawPath(
                        path,
                        Color.White.copy(alpha = .92f),
                        style = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                stringResource(title),
                style =
                    TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 1.25.em,
                    ),
                color = { colors.ink },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                stringResource(where),
                style = TextStyle(fontSize = 12.5.sp),
                color = { colors.muted },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicText(
            stringResource(time),
            style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            color = { colors.accent },
            maxLines = 1,
        )
    }
}

private fun Modifier.hairline(color: Color, radius: Float) = drawBehind {
    val w = 1.dp.toPx()
    val r = minOf(radius.dp.toPx(), size.height / 2)
    drawRoundRect(
        color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(r),
        style = Stroke(w),
    )
}

private val ChipShape = RoundedCornerShape(50)
private val CardShape = RoundedCornerShape(16.dp)
private val ArtShape = RoundedCornerShape(12.dp)
private const val PumpkinPath =
    "M13 7c-6 0-9 3.6-9 8.2S7.5 23 13 23s9-3.2 9-7.8S19 7 13 7zM13 7c0-2 1-3.4 2.6-4M8.5 14l2 1.6M17.5 14l-2 1.6M9.5 18.5c2.2 1.2 4.8 1.2 7 0"
private const val LanternPath = "M9 21V10a4 4 0 0 1 8 0v11M6 21h14M13 6V3M11 3h4M11 14h4"
private const val BonfirePath = "M5 20h16M8 20l2-9h6l2 9M11 11c0-2 .6-3.4 2-5 1.4 1.6 2 3 2 5"
