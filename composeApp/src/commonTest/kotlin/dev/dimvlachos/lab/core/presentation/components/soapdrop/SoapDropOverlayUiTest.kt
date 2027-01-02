package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val HidePhoto = "Photo of a still mountain lake at dawn. Hide controls"
private const val ShowPhoto = "Photo of a still mountain lake at dawn. Show controls"

// What a system gesture does on Android: the press ends with an up that is already consumed. The
// test input's own cancel sends nothing on every host.
private fun Modifier.takesTheFinger(taken: () -> Boolean) =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (taken()) event.changes.forEach { it.consume() }
            }
        }
    }

// Which of the overlay's composables run their bodies.
@OptIn(InternalComposeTracingApi::class)
private class Composed : CompositionTracer {
    private val names = mutableListOf<String>()

    override fun isTraceInProgress() = true

    override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
        if ("(SoapDropOverlay.kt:" in info) {
            names += info.substringBefore(" (").substringAfter("soapdrop.")
        }
    }

    override fun traceEventEnd() = Unit

    fun take(): List<String> = names.toList().also { names.clear() }
}

private class Host : LifecycleOwner {
    val registry =
        LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }

    override val lifecycle: Lifecycle
        get() = registry
}

@OptIn(ExperimentalTestApi::class)
class SoapDropOverlayUiTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private fun ComposeUiTest.stage(
        width: Int = 360,
        height: Int = 602,
        fontScale: Float = 1f,
        taken: () -> Boolean = { false },
        pictures: SoapPictures? = null,
        host: LifecycleOwner? = null,
        onSound: (SoapSound) -> Unit = {},
    ): SoapDropState {
        val state = SoapDropState()
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalLifecycleOwner provides (host ?: LocalLifecycleOwner.current),
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(width.dp, height.dp).takesTheFinger(taken)) {
                        SoapDropOverlay(
                            state,
                            WindowInsets(0),
                            Modifier.fillMaxSize(),
                            onSound = onSound,
                            pictures = pictures ?: rememberSoapPictures(),
                            reducedMotion = false,
                        )
                    }
                }
            }
        }
        pass(500)
        return state
    }

    private fun ComposeUiTest.pass(millis: Long) {
        mainClock.advanceTimeBy(millis)
        waitForIdle()
    }

    private fun ComposeUiTest.touch(x: Float, y: Float) {
        onRoot().performTouchInput { click(Offset(x, y)) }
        pass(50)
    }

    private fun SoapDropState.centre(index: Int) =
        pieces[index].let { Offset(it.x + it.bobX, it.y + it.bobY) }

    private fun ComposeUiTest.touch(state: SoapDropState, index: Int) =
        state.centre(index).let { touch(it.x, it.y) }

    private val SoapDropState.away
        get() = pieces.filter {
            it.present && (it.parked || hypot(it.x - it.homeX, it.y - it.homeY) > .5f)
        }

    @Test
    fun `a tap on the photo hides the controls and the next brings them home`() = runComposeUiTest {
        val state = stage()

        touch(180f, 250f)
        assertTrue(state.hidden)
        pass(2000)
        assertTrue(state.pieces.filter { it.present }.all { it.parked })
        onNodeWithContentDescription(ShowPhoto).assertExists()

        touch(180f, 250f)
        assertFalse(state.hidden)
        pass(3000)
        assertTrue(state.away.isEmpty(), "${state.away.map { it.index }}")
        onNodeWithContentDescription(HidePhoto).assertExists()
    }

    @Test
    fun `Like and Save toggle and the count follows`() = runComposeUiTest {
        val state = stage()

        touch(state, SoapPieces.Like)
        touch(state, SoapPieces.Save)
        pass(600)
        assertFalse(state.hidden)
        onNodeWithContentDescription("Like, 129 likes").assertIsOn()
        onNodeWithContentDescription("Save").assertIsOn()

        touch(state, SoapPieces.Like)
        touch(state, SoapPieces.Save)
        pass(600)
        onNodeWithContentDescription("Like, 128 likes").assertIsOff()
        onNodeWithContentDescription("Save").assertIsOff()
    }

    @Test
    fun `a button flying home works where it is drawn`() = runComposeUiTest {
        val state = stage()
        touch(180f, 250f)
        pass(2000)
        touch(180f, 250f)

        val like = state.pieces[SoapPieces.Like]
        var waited = 0
        // Until it is back on the stage, where a finger can reach it.
        while ((like.parked || like.y > 595f || like.x < 5f) && waited < 2000) {
            pass(16)
            waited += 16
        }
        assertTrue(hypot(like.x - like.homeX, like.y - like.homeY) > 10f)
        touch(state, SoapPieces.Like)

        assertTrue(state.liked)
        assertFalse(state.hidden)
    }

    // Hides, brings back and waits until Like is on the stage again, still far from home.
    private fun ComposeUiTest.likeOnItsWayHome(state: SoapDropState): FloatingPiece {
        touch(180f, 250f)
        pass(2000)
        touch(180f, 250f)
        val like = state.pieces[SoapPieces.Like]
        var waited = 0
        while ((like.parked || like.y > 595f || like.x < 5f) && waited < 2000) {
            pass(16)
            waited += 16
        }
        return like
    }

    @Test
    fun `a button that flies out from under a still finger is still pressed`() = runComposeUiTest {
        val state = stage()
        val like = likeOnItsWayHome(state)
        val at = state.centre(SoapPieces.Like)

        onRoot().performTouchInput { down(at) }
        pass(160)
        val gone = state.centre(SoapPieces.Like) - at
        assertTrue(
            abs(gone.x) > like.width / 2f || abs(gone.y) > like.height / 2f,
            "Like only moved by $gone",
        )
        onRoot().performTouchInput { up() }
        pass(50)

        assertTrue(state.liked)
        assertFalse(state.hidden)
        assertNull(state.pressed)
    }

    @Test
    fun `a finger that leaves the button gives the press up`() = runComposeUiTest {
        val state = stage()
        val at = state.centre(SoapPieces.Like)

        onRoot().performTouchInput { down(at) }
        pass(50)
        onRoot().performTouchInput { moveTo(at - Offset(0f, 120f)) }
        pass(50)
        assertNull(state.pressed)
        onRoot().performTouchInput {
            moveTo(at)
            up()
        }
        pass(50)

        assertFalse(state.liked)
        assertFalse(state.hidden)

        onRoot().performTouchInput {
            down(at)
            moveTo(at + Offset(6f, 6f))
            up()
        }
        pass(50)
        assertTrue(state.liked)
    }

    @Test
    fun `a press the system takes over neither hides nor shows`() = runComposeUiTest {
        var taken = false
        val state = stage(taken = { taken })
        fun swipedAway(x: Float, y: Float) {
            onRoot().performTouchInput { down(Offset(x, y)) }
            pass(100)
            taken = true
            onRoot().performTouchInput { up() }
            pass(100)
            taken = false
        }

        swipedAway(120f, 300f)
        assertFalse(state.hidden)
        assertTrue(state.holes.all { !it.opening && it.x == 120f && it.y == 300f })
        pass(3000)
        assertTrue(state.holes.isEmpty() && state.away.isEmpty())

        touch(180f, 250f)
        pass(2000)
        swipedAway(120f, 300f)
        assertTrue(state.hidden)
    }

    @Test
    fun `a touch at the edge drops the soap when the finger lifts`() = runComposeUiTest {
        val state = stage()
        listOf(8f, 352f).forEachIndexed { turn, x ->
            onRoot().performTouchInput { down(Offset(x, 300f)) }
            pass(500)
            assertEquals(turn, state.toggles)
            onRoot().performTouchInput {
                moveTo(Offset(150f, 260f))
                up()
            }
            pass(50)
            assertEquals(turn + 1, state.toggles)
            assertTrue(state.holes.any { it.x == 150f && it.y == 260f })
            pass(2000)
        }
    }

    @Test
    fun `a back swipe from the edge leaves the film alone`() = runComposeUiTest {
        var taken = false
        val sounds = mutableListOf<SoapSound>()
        val state = stage(taken = { taken }, onSound = { sounds += it })

        listOf(8f, 352f).forEach { x ->
            onRoot().performTouchInput { down(Offset(x, 300f)) }
            pass(100)
            taken = true
            onRoot().performTouchInput { up() }
            pass(100)
            taken = false
        }

        assertEquals(0, state.toggles)
        assertTrue(sounds.isEmpty())
    }

    @Test
    fun `a pause with a finger waiting at the edge drops nothing`() = runComposeUiTest {
        val host = Host()
        val sounds = mutableListOf<SoapSound>()
        val state = stage(host = host, onSound = { sounds += it })

        onRoot().performTouchInput { down(Offset(8f, 300f)) }
        pass(100)
        runOnIdle { host.registry.currentState = Lifecycle.State.STARTED }
        pass(100)
        runOnIdle { host.registry.currentState = Lifecycle.State.RESUMED }
        onRoot().performTouchInput { up() }
        pass(100)

        assertEquals(0, state.toggles)
        assertTrue(sounds.isEmpty())
    }

    @Test
    fun `a press the system takes over does not press a button`() = runComposeUiTest {
        var taken = false
        val state = stage(taken = { taken })

        onRoot().performTouchInput { down(state.centre(SoapPieces.Like)) }
        pass(100)
        taken = true
        onRoot().performTouchInput { up() }
        pass(100)

        assertFalse(state.liked)
        assertFalse(state.hidden)
        assertNull(state.pressed)
    }

    @OptIn(InternalComposeTracingApi::class)
    @Test
    fun `a Like and a hide and a show compose nothing`() {
        val composed = Composed()
        Composer.setTracer(composed)
        try {
            runComposeUiTest {
                val state = stage()
                assertTrue("Stage" in composed.take())

                touch(state, SoapPieces.Like)
                pass(600)
                onNodeWithContentDescription("Like, 129 likes").assertIsOn()
                assertEquals(emptyList(), composed.take(), "a Like")

                for ((touched, hidden) in listOf("a hide" to true, "a show" to false)) {
                    touch(180f, 250f)
                    pass(3000)
                    val does = if (hidden) "Show controls" else "Hide controls"
                    onNodeWithContentDescription(does, substring = true).assertExists()
                    assertEquals(emptyList(), composed.take(), touched)
                }
            }
        } finally {
            Composer.setTracer(null)
        }
    }

    @Test
    fun `a picture that fails to load leaves the film and the controls working`() =
        runComposeUiTest {
            val state = stage(pictures = SoapPictures { error("no picture") })
            pass(500)

            touch(180f, 250f)

            assertTrue(state.hidden)
        }

    @Test
    fun `a touch on a word reaches the photo`() = runComposeUiTest {
        val state = stage()

        touch(state, SoapPieces.TitleFirst)

        assertTrue(state.hidden)
    }

    @Test
    fun `a screen reader goes from the top row to the photo then the words then the buttons`() =
        runComposeUiTest {
            stage()

            val inOrder =
                onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.TraversalIndex))
                    .fetchSemanticsNodes()
                    .sortedBy { it.config[SemanticsProperties.TraversalIndex] }
                    .map { it.config[SemanticsProperties.ContentDescription].single() }

            assertEquals(
                listOf(
                    "Back",
                    "Glacier, Montana",
                    "HDR",
                    "More options",
                    HidePhoto,
                    "Nora Whitfield, 6:12 AM",
                    "Bowman Lake",
                    "No wind for an hour. You could count the stones all the way to the far shore.",
                    "Like, 128 likes",
                    "Comments, 14",
                    "Save",
                    "Share",
                ),
                inOrder,
            )
            onNodeWithContentDescription("Bowman Lake")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        }

    @Test
    fun `hidden pieces leave the screen reader and the keyboard and focus goes to the photo`() =
        runComposeUiTest {
            val state = stage()
            val hidden = SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility)
            onNodeWithContentDescription("Like, 128 likes")
                .performSemanticsAction(SemanticsActions.RequestFocus)
            pass(50)
            onNodeWithContentDescription("Like, 128 likes").assertIsFocused()

            onNodeWithContentDescription(HidePhoto).performSemanticsAction(SemanticsActions.OnClick)
            pass(200)

            assertTrue(state.hidden)
            onNodeWithContentDescription(ShowPhoto).assertIsFocused()
            onNodeWithContentDescription("Controls hidden").assertExists()
            for (label in listOf("Back", "HDR", "Bowman Lake", "Like, 128 likes", "Share")) {
                onNodeWithContentDescription(label).assert(hidden)
            }
            onNodeWithContentDescription("Like, 128 likes")
                .performSemanticsAction(SemanticsActions.RequestFocus)
            pass(50)
            onNodeWithContentDescription("Like, 128 likes").assertIsNotFocused()

            onNodeWithContentDescription(ShowPhoto).performSemanticsAction(SemanticsActions.OnClick)
            pass(200)
            onNodeWithContentDescription("Controls shown").assertExists()
            assertTrue(
                onNodeWithContentDescription("Back")
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsProperties.HideFromAccessibility) == null,
            )
        }

    private fun ComposeUiTest.focus(label: String) {
        onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.RequestFocus)
        pass(50)
    }

    private fun ComposeUiTest.key(label: String, down: Boolean) {
        onNodeWithContentDescription(label).performKeyInput {
            if (down) keyDown(Key.Enter) else keyUp(Key.Enter)
        }
        pass(50)
    }

    @Test
    fun `a key held on a button is let go when the focus leaves it`() = runComposeUiTest {
        val state = stage()
        focus("Like, 128 likes")
        key("Like, 128 likes", down = true)
        assertEquals(SoapButton.Like, state.pressed)

        focus(HidePhoto)

        assertNull(state.pressed)
        focus("Like, 128 likes")
        key("Like, 128 likes", down = false)
        assertFalse(state.liked)
    }

    @Test
    fun `the photo does not drop on a key it never saw pressed`() = runComposeUiTest {
        val state = stage()
        focus("Like, 128 likes")
        key("Like, 128 likes", down = true)
        focus(HidePhoto)

        key(HidePhoto, down = false)
        assertFalse(state.hidden)

        key(HidePhoto, down = true)
        key(HidePhoto, down = false)
        assertTrue(state.hidden)
    }

    @Test
    fun `a pause with a finger on the photo takes the drop back without a sound`() =
        runComposeUiTest {
            val host = Host()
            val sounds = mutableListOf<SoapSound>()
            val state = stage(host = host, onSound = { sounds += it })

            onRoot().performTouchInput { down(Offset(120f, 300f)) }
            pass(100)
            runOnIdle { host.registry.currentState = Lifecycle.State.STARTED }
            pass(100)
            assertFalse(state.hidden)
            runOnIdle { host.registry.currentState = Lifecycle.State.RESUMED }
            pass(3000)

            assertTrue(state.holes.isEmpty())
            assertEquals(listOf(SoapSound.Drop), sounds)
        }

    private fun fits(width: Int, height: Int, fontScale: Float) =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = stage(width, height, fontScale)
            val boxes =
                state.pieces
                    .filter { it.present }
                    .map {
                        it.index to
                            androidx.compose.ui.geometry.Rect(
                                it.homeX - it.width / 2f,
                                it.homeY - it.height / 2f,
                                it.homeX + it.width / 2f,
                                it.homeY + it.height / 2f,
                            )
                    }
            val at = "$width x $height at $fontScale"
            boxes.forEach { (index, box) ->
                assertTrue(
                    box.left >= -.5f &&
                        box.top >= -.5f &&
                        box.right <= width + .5f &&
                        box.bottom <= height + .5f,
                    "$at: piece $index at $box is cut off",
                )
            }
            for (i in boxes.indices) {
                for (j in i + 1 until boxes.size) {
                    val over = boxes[i].second.intersect(boxes[j].second)
                    assertFalse(
                        over.width > 1f && over.height > 1f,
                        "$at: pieces ${boxes[i].first} and ${boxes[j].first} overlap by $over",
                    )
                }
            }
        }

    @Test
    fun `nothing is cut off or overlaps on a small phone`() {
        fits(320, 480, 1f)
        fits(360, 602, 1f)
    }

    @Test
    fun `nothing is cut off or overlaps on a phone on its side`() {
        fits(780, 270, 1f)
        fits(780, 270, 2f)
    }

    @Test
    fun `nothing is cut off or overlaps with the largest words`() {
        fits(320, 480, 2f)
        fits(360, 602, 2f)
    }

    @Test
    fun `on a short stage the largest words stay clear of the top row`() {
        fits(640, 270, 2f)
    }

    @Test
    fun `the name stays on one line however large the words`() = runComposeUiTest {
        val state = stage(320, 480, 2f)

        val words =
            listOf(SoapPieces.FirstName, SoapPieces.LastName, SoapPieces.Time)
                .map { state.pieces[it] }
                .filter { it.present }

        assertTrue(words.isNotEmpty())
        assertEquals(1, words.map { it.homeY }.distinct().size, "${words.map { it.homeY }}")
    }

    private fun placeAndHdr(width: Int, fontScale: Float): Pair<Float, Boolean> {
        var seen = 0f to false
        runComposeUiTest {
            val state = stage(width, 602, fontScale)
            seen = state.pieces[SoapPieces.Place].width to state.pieces[SoapPieces.Hdr].present
        }
        return seen
    }

    @Test
    fun `HDR gives way before the place name is cut`() {
        val (whole, badgeThere) = placeAndHdr(800, 1.3f)
        val (narrow, badgeKept) = placeAndHdr(340, 1.3f)

        assertTrue(badgeThere)
        assertEquals(whole, narrow, "the place name is cut")
        assertFalse(badgeKept)
    }

    @Test
    fun `nothing asks for a frame 10 s after the last touch`() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = stage()
            touch(180f, 250f)
            pass(2000)
            touch(180f, 250f)
            pass(10_000)

            val frame = state.frame
            pass(1000)

            assertEquals(frame, state.frame)
            assertTrue(state.settled)
        }
}
