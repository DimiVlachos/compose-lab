@file:OptIn(ExperimentalTestApi::class)

package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

private const val Stage = "stage"
private val Upright = DpSize(411.dp, 891.dp)
private val Sizes = listOf(Upright, DpSize(320.dp, 480.dp), DpSize(640.dp, 270.dp))
private const val FirstSong = "First Snow, Duluth, Marlow Pines"
private val Names =
    listOf(
        "Like this song",
        FirstSong,
        "Song position",
        "Previous song",
        "Play",
        "Next song",
        "Volume down",
        "Volume",
        "Volume up",
    )

class PufferPlayerUiTest {
    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private data class Note(val high: Boolean, val rate: Float, val volume: Float)

    private class Shown(dispatcher: CoroutineDispatcher) {
        val state = PufferPlayerState()
        val jacket =
            PufferJacket(dispatcher) { maps, scope ->
                PufferTouched(maps, scope, nanos = { 0L })
            }
        val owner = Owner()
        var size by mutableStateOf(Upright)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var present by mutableStateOf(true)
        var dark by mutableStateOf(false)
        val sounds = mutableListOf<PufferSound>()
        val notes = mutableListOf<Note>()
        var insets by mutableStateOf(WindowInsets(0))
        var touches = 0

        fun centre(control: PufferControl): Offset =
            pufferPattern(size.width.value, size.height.value).bounds(control).center
    }

    private fun ComposeUiTest.player(
        size: DpSize = Upright,
        fontScale: Float = 1f,
        dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    ): Shown {
        registerComposeGraphics()
        val shown = Shown(dispatcher)
        shown.size = size
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalLayoutDirection provides shown.direction,
                LocalLifecycleOwner provides shown.owner,
            ) {
                LabTheme(darkTheme = shown.dark) {
                    Box(Modifier.requiredSize(shown.size).testTag(Stage)) {
                        if (shown.present) {
                            PufferPlayer(
                                shown.state,
                                Modifier.fillMaxSize(),
                                shown.jacket,
                                reducedMotion = false,
                                onSound = { shown.sounds += it },
                                onNote = { high, rate, volume ->
                                    shown.notes += Note(high, rate, volume)
                                },
                                onTouch = { shown.touches++ },
                                insets = shown.insets,
                            )
                        }
                    }
                }
            }
        }
        waitForIdle()
        return shown
    }

    private fun ComposeUiTest.node(name: String): SemanticsNodeInteraction =
        onNodeWithContentDescription(name)

    // A playing song never lets the clock rest, so a test that plays drives it by hand.
    private fun ComposeUiTest.byHand() {
        mainClock.autoAdvance = false
    }

    private fun ComposeUiTest.pass(ms: Long = 100) {
        mainClock.advanceTimeBy(ms)
        waitForIdle()
    }

    private fun ComposeUiTest.click(name: String) {
        node(name).performSemanticsAction(SemanticsActions.OnClick)
        pass()
    }

    private fun ComposeUiTest.set(name: String, value: Float) {
        node(name).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        pass()
    }

    private fun SemanticsNodeInteraction.bounds(): Rect = fetchSemanticsNode().boundsInRoot

    private fun SemanticsNodeInteraction.order(): Float =
        fetchSemanticsNode().config[SemanticsProperties.TraversalIndex]

    private fun SemanticsNodeInteraction.described(): String? =
        fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    private fun SemanticsNodeInteraction.range(): ProgressBarRangeInfo =
        fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]

    private val live = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)

    private fun ComposeUiTest.said(): String =
        onNode(live).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }

    private fun ComposeUiTest.textLayout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult,
        ) {
            it(results)
        }
        return results.single()
    }

    @Test
    fun nothingIsSewnOutsideTheJacket() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player(DpSize(640.dp, 300.dp))
            shown.insets = WindowInsets(20, 0, 20, 30)
            waitForIdle()
            val image = onNodeWithTag(Stage).captureToImage()
            val pixels = image.toPixelMap()
            val bare = pixels[2, 298]
            val sewn =
                (0 until 300).sumOf { y ->
                    (0 until 640).count { x ->
                        (y >= 270 || x < 20 || x >= 620) && pixels[x, y] != bare
                    }
                }
            assertEquals(0, sewn, "pixels drawn on the bare margin")
        }

    @Test
    fun theControlsAreReadInOrderAndNoneLiesOnAnother() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            for (size in Sizes) {
                shown.size = size
                waitForIdle()
                val title = onNodeWithText("Cold Weather Mix")
                assertTrue(
                    title.fetchSemanticsNode().config.contains(SemanticsProperties.Heading),
                )
                val nodes = listOf(title) + Names.map { node(it) }
                val order = nodes.map { it.order() }
                assertEquals(order.sorted().distinct(), order, "$size")
                val bounds = nodes.map { it.bounds() }
                for (i in bounds.indices) {
                    for (j in i + 1 until bounds.size) {
                        val shared = bounds[i].intersect(bounds[j])
                        assertTrue(
                            shared.width <= 0f || shared.height <= 0f,
                            "$size: $i and $j share $shared",
                        )
                    }
                }
                for (rect in bounds.drop(1)) {
                    assertTrue(rect.width >= 48f && rect.height >= 48f, "$size: $rect")
                }
            }
        }

    @Test
    fun theControlsSayWhatTheyAreAndHowTheyStand() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            player()
            byHand()
            for (name in Names - FirstSong - "Song position" - "Volume") {
                val role = node(name).fetchSemanticsNode().config[SemanticsProperties.Role]
                assertEquals(Role.Button, role, name)
            }
            assertEquals("1:11 of 3:42", node("Song position").described())
            assertEquals(ProgressBarRangeInfo(71f, 0f..222f), node("Song position").range())
            assertEquals(ProgressBarRangeInfo(50f, 0f..100f), node("Volume").range())
            node("Like this song").assertIsOff()
            click("Like this song")
            node("Like this song").assertIsOn()
            click("Play")
            node("Pause").fetchSemanticsNode()
            set("Volume", 0f)
            node("Volume down").assertIsNotEnabled()
            node("Volume up").assertIsEnabled()
            set("Volume", 100f)
            node("Volume down").assertIsEnabled()
            node("Volume up").assertIsNotEnabled()
        }

    @Test
    fun eachChangeIsSaidPolitely() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            player()
            byHand()
            val region = onNode(live).fetchSemanticsNode().config[SemanticsProperties.LiveRegion]
            assertEquals(LiveRegionMode.Polite, region)
            assertEquals("", said())
            click("Play")
            assertEquals("Playing First Snow, Duluth", said())
            click("Pause")
            assertEquals("Paused", said())
            click("Previous song")
            assertEquals("Back to the start", said())
            click("Next song")
            assertEquals("Long Way to Taos, June Abernathy", said())
            node("Long Way to Taos, June Abernathy").fetchSemanticsNode()
            click("Like this song")
            assertEquals("Liked", said())
            click("Like this song")
            assertEquals("Like removed", said())
            click("Volume up")
            assertEquals("Volume 63 percent", said())
            click("Volume down")
            assertEquals("Volume 50 percent", said())
            set("Song position", 100f)
            assertEquals("1:40 of 4:11", node("Song position").described())
        }

    @Test
    fun theKeysTurnTheVolumeAndMoveAlongTheSong() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            fun press(name: String, key: Key) {
                node(name).performKeyInput { pressKey(key) }
                waitForIdle()
            }
            node("Volume").requestFocus()
            val volumes =
                listOf(
                    Key.DirectionRight to .5625f,
                    Key.DirectionUp to .625f,
                    Key.DirectionLeft to .5625f,
                    Key.DirectionDown to .5f,
                    Key.PageUp to .625f,
                    Key.PageDown to .5f,
                    Key.MoveHome to 0f,
                    Key.MoveEnd to 1f,
                )
            for ((key, volume) in volumes) {
                press("Volume", key)
                assertEquals(volume, shown.state.volume, "$key")
            }
            node("Song position").requestFocus()
            val positions =
                listOf(
                    Key.DirectionRight to 76f,
                    Key.DirectionLeft to 71f,
                    Key.PageUp to 81f,
                    Key.PageDown to 71f,
                    Key.MoveHome to 0f,
                    Key.MoveEnd to 221f,
                )
            for ((key, position) in positions) {
                press("Song position", key)
                assertEquals(position, shown.state.position, "$key")
            }
        }

    @Test
    fun aKeyPressesOnlyOnTheWayUpOfItsOwnWayDown() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            node("Next song").requestFocus()
            node("Next song").performKeyInput { keyDown(Key.Enter) }
            pass()
            assertEquals(0, shown.state.song)
            node("Play").requestFocus()
            node("Play").performKeyInput { keyUp(Key.Enter) }
            pass()
            assertFalse(shown.state.playing)
            assertEquals(0, shown.state.song)
            node("Play").performKeyInput { pressKey(Key.Spacebar) }
            pass()
            assertTrue(shown.state.playing)
        }

    @Test
    fun theMiddleOfADirectionPadPresses() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            node("Play").requestFocus()
            node("Play").performKeyInput { pressKey(Key.DirectionCenter) }
            pass()
            assertTrue(shown.state.playing)
        }

    @Test
    fun aKeyHeldWhileTheAppGoesAwayIsForgotten() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            node("Next song").requestFocus()
            node("Next song").performKeyInput { keyDown(Key.Enter) }
            pass()
            val lifecycle = shown.owner.lifecycle
            runOnIdle { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
            pass()
            runOnIdle { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
            pass()
            node("Next song").performKeyInput { keyUp(Key.Enter) }
            pass()
            assertEquals(0, shown.state.song)
        }

    @Test
    fun theTimeIsNotReadOutEverySecond() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player(DpSize(320.dp, 480.dp))
            byHand()
            click("Play")
            pass(3000)
            assertTrue(shown.state.position > 73f)
            assertEquals("1:11 of 3:42", node("Song position").described())
            assertEquals(71f, node("Song position").range().current)
            set("Song position", 100f)
            assertEquals("1:40 of 3:42", node("Song position").described())
            pass(2000)
            click("Pause")
            assertEquals("1:42 of 3:42", node("Song position").described())
            click("Play")
            click("Next song")
            assertEquals("0:00 of 4:11", node("Song position").described())
        }

    private fun ComposeUiTest.picture(): IntArray {
        val image = onNodeWithTag(Stage).captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    // A tile lit again may be off by a level or two.
    private fun same(a: IntArray, b: IntArray): Boolean =
        a.indices.all { i ->
            abs((a[i] and 255) - (b[i] and 255)) <= 3 &&
                abs((a[i] shr 8 and 255) - (b[i] shr 8 and 255)) <= 3 &&
                abs((a[i] shr 16 and 255) - (b[i] shr 16 and 255)) <= 3
        }

    @Test
    fun aThemeChangeTurnsClothTextAndLabelInTheSameFrame() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val held = Held()
            val shown = player(DpSize(320.dp, 480.dp), dispatcher = held)
            byHand()
            fun frame(bakes: Boolean) {
                if (bakes) runOnIdle { held.runAll() }
                mainClock.advanceTimeByFrame()
                waitForIdle()
            }
            repeat(40) { frame(bakes = true) }
            val light = picture()

            shown.dark = true
            val between = mutableListOf<IntArray>()
            repeat(6) {
                frame(bakes = false)
                between += picture()
            }
            repeat(30) {
                frame(bakes = true)
                between += picture()
            }
            val dark = picture()

            assertEquals(true, shown.jacket.shown?.dark)
            assertFalse(same(light, dark))
            val turned = between.indexOfFirst { !same(light, it) }
            assertTrue(turned >= 6, "something turned in frame $turned")
            for (i in turned until between.size) assertTrue(same(dark, between[i]), "frame $i")
        }

    @Test
    fun turningThePhoneDuringAThemeChangeShowsNoHalfTurnedFrame() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val held = Held()
            val shown = player(DpSize(320.dp, 480.dp), dispatcher = held)
            byHand()
            fun frame() {
                mainClock.advanceTimeByFrame()
                waitForIdle()
            }
            repeat(40) {
                runOnIdle { held.runAll() }
                frame()
            }
            shown.dark = true
            repeat(3) { frame() }
            shown.size = DpSize(480.dp, 320.dp)
            frame()
            val turned = picture()
            repeat(3) { frame() }

            assertTrue(same(turned, picture()), "the first frame turned in two goes")
        }

    @Test
    fun aScreenReadersStepGoesFromWhereTheSongIs() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player(DpSize(320.dp, 480.dp))
            byHand()
            click("Play")
            fun step(way: Int) {
                pass(14_000)
                val range = node("Song position").range()
                val by = way * (range.range.endInclusive - range.range.start) / 20
                val before = shown.state.position
                assertTrue(before - range.current > 10f, "the told position has fallen behind")
                node("Song position").performSemanticsAction(SemanticsActions.SetProgress) {
                    it(range.current + by)
                }
                waitForIdle()
                assertEquals(before + by, shown.state.position, .2f, "a step of $by")
            }
            step(1)
            step(-1)
            pass(14_000)
            node("Song position").performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
            waitForIdle()
            assertEquals(30f, shown.state.position, .2f)
        }

    @Test
    fun onlyAFingerBesideTheCoverSinksTheLabel() {
        val pattern = pufferPattern(640f, 270f)
        fun near(x: Float): Float {
            val state = PufferPlayerState()
            state.down(0, x, (pattern.labelTop + pattern.seekTop) / 2, pattern)
            state.advance(1f / 60f, pattern)
            return pattern.fingersOnLabel(state.fingers)
        }
        assertEquals(0f, near(pattern.coverWidth / 2))
        assertTrue(near(pattern.label.center.x) > 0f)
    }

    @Test
    fun aStageTooShortForItsRowsIsStillSewn() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player(DpSize(270.dp, 280.dp), fontScale = 2f)
            byHand()
            for (size in
                listOf(DpSize(270.dp, 280.dp), DpSize(300.dp, 200.dp), DpSize(100.dp, 100.dp))) {
                shown.size = size
                pass(500)
                click("Next song")
                pass(1500)
                assertEquals(size.width.value, shown.jacket.shown?.pattern?.width, "$size")
                picture()
            }
        }

    @Test
    fun beforeTheFirstPictureTheColoursAreOfTheThemeToCome() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player(DpSize(320.dp, 480.dp), dispatcher = Held())
            byHand()
            shown.dark = true
            mainClock.advanceTimeByFrame()
            waitForIdle()
            val now = picture()
            val label = pufferPattern(320f, 480f).label
            // Clear of the label's words, its folded ends and its woven lines.
            val tape = now[(label.top + 7).toInt() * 320 + (label.left + 22).toInt()]
            val tapes = listOf(PufferNylonColors.Light, PufferNylonColors.Dark).map { it.tape }
            fun far(other: Int) = abs((tape shr 8 and 255) - (other shr 8 and 255))
            assertTrue(far(tapes[1].toArgb()) < far(tapes[0].toArgb()))
            assertEquals(PufferNylonColors.Dark.app.toArgb(), now[2 * 320 + 2])
        }

    @Test
    fun aTouchPressesTheControlItBeganOn() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            val stage = onNodeWithTag(Stage)
            stage.performTouchInput { down(shown.centre(PufferControl.Next)) }
            pass()
            assertEquals(listOf(PufferSound.Press), shown.sounds)
            assertEquals(1, shown.touches)
            stage.performTouchInput { up() }
            pass()
            assertEquals(1, shown.state.song)
            assertEquals(
                listOf(PufferSound.Press, PufferSound.Refill, PufferSound.Wave),
                shown.sounds,
            )
            stage.performTouchInput {
                down(shown.centre(PufferControl.Next))
                moveTo(shown.centre(PufferControl.Play), delayMillis = 100)
                up()
            }
            pass()
            assertEquals(1, shown.state.song)
            assertFalse(shown.state.playing)
        }

    @Test
    fun aSecondFingerNeitherStealsNorEndsAPress() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            val stage = onNodeWithTag(Stage)
            stage.performTouchInput {
                down(0, shown.centre(PufferControl.Play))
                down(1, shown.centre(PufferControl.Next))
                up(1)
            }
            pass()
            assertTrue(shown.state.held)
            assertEquals(0, shown.state.song)
            assertFalse(shown.state.playing)
            stage.performTouchInput { up(0) }
            pass()
            assertTrue(shown.state.playing)
        }

    @Test
    fun keysAndAScreenReaderLeaveAHeldControlAlone() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            val stage = onNodeWithTag(Stage)
            stage.performTouchInput { down(shown.centre(PufferControl.Play)) }
            pass()
            click("Play")
            node("Play").requestFocus()
            node("Play").performKeyInput { pressKey(Key.Enter) }
            pass()
            assertFalse(shown.state.playing)
            stage.performTouchInput { up() }
            pass()
            assertTrue(shown.state.playing)

            stage.performTouchInput { down(shown.centre(PufferControl.Volume)) }
            pass()
            val under = shown.state.volume
            set("Volume", 100f)
            node("Volume").requestFocus()
            node("Volume").performKeyInput { pressKey(Key.MoveHome) }
            pass()
            assertEquals(under, shown.state.volume)
            click("Next song")
            assertEquals(1, shown.state.song)
            stage.performTouchInput { up() }
        }

    @Test
    fun notesComeWhileASongPlaysAndAtNoOtherTime() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            fun semitones(n: Int) = 2f.pow(n / 12f)
            pass(1000)
            assertEquals(emptyList(), shown.notes)
            click("Play")
            pass(900)
            assertEquals(
                listOf(
                    Note(high = false, rate = 1f, volume = .5f),
                    Note(high = false, rate = semitones(7), volume = .5f),
                    Note(high = true, rate = semitones(4), volume = .5f),
                ),
                shown.notes,
            )
            click("Pause")
            shown.notes.clear()
            pass(2000)
            assertEquals(emptyList(), shown.notes)
            click("Play")
            assertEquals(listOf(Note(true, semitones(2), .5f)), shown.notes)
            set("Volume", 0f)
            shown.notes.clear()
            pass(1000)
            assertEquals(emptyList(), shown.notes)
        }

    @Test
    fun leavingWithAFingerDownIsSilent() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            click("Play")
            onNodeWithTag(Stage).performTouchInput { down(shown.centre(PufferControl.Next)) }
            pass()
            shown.sounds.clear()
            shown.present = false
            pass()
            shown.notes.clear()
            pass(2000)
            assertEquals(emptyList(), shown.notes)
            // The system takes the press away as the control goes, which lets the air back.
            assertTrue(shown.sounds.all { it == PufferSound.Refill }, "${shown.sounds}")
            assertFalse(shown.state.held)
        }

    @Test
    fun outOfTheAppAPressLetsGoInSilenceAndTheTuneWaits() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            byHand()
            click("Play")
            val stage = onNodeWithTag(Stage)
            stage.performTouchInput { down(shown.centre(PufferControl.Next)) }
            pass()
            shown.sounds.clear()
            runOnIdle { shown.owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
            pass()
            assertFalse(shown.state.held)
            assertEquals(emptyList(), shown.sounds)
            shown.notes.clear()
            val position = shown.state.position
            pass(2000)
            assertEquals(emptyList(), shown.notes)
            assertEquals(position, shown.state.position)
            stage.performTouchInput { up() }
            runOnIdle { shown.owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
            pass(500)
            assertTrue(shown.state.playing)
            assertEquals(0, shown.state.song)
            assertTrue(shown.notes.isNotEmpty())
            assertTrue(shown.state.position > position)
        }

    @Test
    fun aSizeTooSmallToSewIsLeftBare() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            player(DpSize(80.dp, 80.dp))
            onNodeWithContentDescription("Play").assertDoesNotExist()
        }

    @Test
    fun largeTextClipsNothing() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player(fontScale = 2f)
            for (size in Sizes + DpSize(640.dp, 236.dp) + DpSize(640.dp, 180.dp)) {
                shown.size = size
                waitForIdle()
                val label = node(FirstSong).bounds()
                val title = onNodeWithText("Cold Weather Mix").bounds()
                val stage = onNodeWithTag(Stage).bounds()
                assertTrue(title.top >= stage.top && title.bottom <= label.top, "$size: $title")
                val texts =
                    listOf(
                        "Cold Weather Mix",
                        "First Snow, Duluth",
                        "Marlow Pines",
                        "Long Way to Taos",
                        "June Abernathy",
                        "Porch Light",
                        "The Ferry Hands",
                    )
                for (text in texts) {
                    val layout = textLayout(text)
                    // A one line text's layout result claims the whole room it was offered,
                    // so the line's own end is what says whether it was cut.
                    assertFalse(layout.didOverflowHeight, "$size: $text")
                    assertTrue(
                        layout.getLineRight(0) <= layout.layoutInput.constraints.maxWidth + .5f,
                        "$size: $text runs to ${layout.getLineRight(0)}",
                    )
                }
                for (text in texts.drop(1)) {
                    val width = textLayout(text).size.width
                    assertTrue(width <= label.width - 32f + 1f, "$size: $text is $width")
                }
                for (text in texts.subList(1, 3)) {
                    val rect = onNodeWithText(text, useUnmergedTree = true).bounds()
                    assertTrue(
                        rect.top >= label.top && rect.bottom <= label.bottom + 1f,
                        "$size: $text at $rect in $label",
                    )
                }
            }
        }

    @Test
    fun itIsLaidOutTheSameRightToLeft() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = player()
            val before = Names.map { node(it).bounds() }
            shown.direction = LayoutDirection.Rtl
            waitForIdle()
            assertEquals(before, Names.map { node(it).bounds() })
            assertNull(node("Play").described())
        }
}
