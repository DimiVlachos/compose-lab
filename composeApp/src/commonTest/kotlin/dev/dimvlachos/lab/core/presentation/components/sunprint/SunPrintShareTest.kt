package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

private const val Share = "Share the print"
private const val Busy = "Getting the picture ready"
private const val Failed = "Couldn’t share the picture. Try again"
private const val Messages =
    "June: Pressed fern\n" +
        "You: It’s beautiful. Keep one small thing\n" +
        "June: Okay, that is going on my wall"

private class FakeSharing : PictureSharing {
    override val folder = FakeFolder()
    val pictures = mutableListOf<SharedPicture>()
    val opened = mutableListOf<String>()
    var closed: () -> Unit = {}
    var hold: CompletableDeferred<Unit>? = null
    var broken = false

    override suspend fun encode(picture: SharedPicture): ByteArray {
        hold?.await()
        pictures += picture
        return byteArrayOf(1, 2, 3)
    }

    override fun open(name: String, closed: () -> Unit) {
        check(!broken) { "no sheet" }
        opened += name
        this.closed = closed
    }
}

private class Screen : LifecycleOwner {
    override val lifecycle = LifecycleRegistry.createUnsafe(this)

    init {
        lifecycle.currentState = Lifecycle.State.RESUMED
    }
}

@OptIn(ExperimentalTestApi::class)
class SunPrintShareTest {
    private fun ComposeUiTest.printed(
        sharing: FakeSharing,
        dark: Boolean = false,
        screen: Screen = Screen(),
    ): SunPrintState {
        val state = testState(SunPrintStage(400f, 760f))
        state.printed()
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) { onDispose {} }
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalPixelShaders provides false,
                LocalLifecycleOwner provides screen,
            ) {
                LabTheme(darkTheme = dark) {
                    Box(Modifier.size(400.dp, 760.dp)) {
                        SunPrintChat(
                            state,
                            contact = "June Alder",
                            status = "Active 5 min ago",
                            initials = "JA",
                            date = "Saturday 10:24 AM",
                            sharing = sharing,
                        )
                    }
                }
            }
        }
        waitForIdle()
        assertEquals(SunPrintPhase.Print, state.phase)
        return state
    }

    private fun ComposeUiTest.share() {
        onNodeWithContentDescription(Share).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.opened(sharing: FakeSharing, count: Int) {
        waitUntil(timeoutMillis = 30_000) { sharing.opened.size == count }
        waitForIdle()
    }

    private fun ComposeUiTest.baked(sharing: FakeSharing): SharedPicture {
        waitUntil(timeoutMillis = 30_000) { sharing.pictures.isNotEmpty() }
        return sharing.pictures.first()
    }

    @Test
    fun thePictureIsTheWholeSheetOpaqueWithItsMessagesAndTheSameInDark() {
        lateinit var light: SharedPicture
        runComposeUiTest {
            val sharing = FakeSharing()
            val state = printed(sharing)
            light = baked(sharing)
            val stage = state.stage!!
            assertEquals(ceil(stage.paperWidth * 3f).toInt(), light.width)
            assertEquals(ceil(stage.paperHeight * 3f).toInt(), light.height)
            assertEquals(light.width * light.height, light.pixels.size)
            assertTrue(light.pixels.all { it ushr 24 == 255 }, "not opaque")
            // Bare paper out to the corners, and blue where the coat took the sun.
            for (corner in listOf(0, light.width - 1, light.pixels.size - 1)) {
                assertTrue(light.pixels[corner].bright(), "a corner is not paper")
            }
            for (item in state.items.filter { it.selected }) {
                val placed = item.placed!!
                val x = (placed.x * 3f).toInt()
                val y = (placed.y * 3f).toInt()
                var white = 0
                var blue = 0
                for (j in y - 30..y + 30) {
                    for (i in x - 150..x + 150) {
                        val pixel = light.pixels[j * light.width + i]
                        if (pixel.bright()) white++
                        if (pixel.blue()) blue++
                    }
                }
                assertTrue(white > 100, "${item.message.id} did not print: $white")
                assertTrue(blue > 100, "${item.message.id} has no blue round it: $blue")
            }
        }
        runComposeUiTest {
            val sharing = FakeSharing()
            printed(sharing, dark = true)
            assertContentEquals(light.pixels, baked(sharing).pixels)
        }
    }

    @Test
    fun thePrintOnScreenListsItsMessages() = runComposeUiTest {
        printed(FakeSharing())
        onNodeWithContentDescription(Messages).assertExists()
    }

    @Test
    fun oneSheetAtATime() = runComposeUiTest {
        val sharing = FakeSharing()
        printed(sharing)
        baked(sharing)
        share()
        opened(sharing, 1)
        share()
        assertEquals(1, sharing.opened.size)
        assertContentEquals(byteArrayOf(1, 2, 3), sharing.folder.files[sharing.opened.first()])

        runOnIdle { sharing.closed() }
        share()
        opened(sharing, 2)
        assertNotEquals(sharing.opened[0], sharing.opened[1])
    }

    @Test
    fun anEarlyTapShowsItIsBusyAndSharesWhenThePictureIsReady() = runComposeUiTest {
        val sharing = FakeSharing().apply { hold = CompletableDeferred() }
        printed(sharing)
        share()
        onNodeWithContentDescription(Share)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, Busy))
        share()
        assertTrue(sharing.opened.isEmpty())

        sharing.hold!!.complete(Unit)
        opened(sharing, 1)
        onNodeWithContentDescription(Share)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test
    fun pullingThePrintAwayDropsThePicture() = runComposeUiTest {
        val sharing = FakeSharing().apply { hold = CompletableDeferred() }
        val state = printed(sharing)
        share()
        onNodeWithContentDescription("Back to the chat").performClick()
        waitUntil(timeoutMillis = 30_000) { state.phase == SunPrintPhase.Chat }
        sharing.hold!!.complete(Unit)
        waitForIdle()
        assertTrue(sharing.opened.isEmpty())
        assertTrue(sharing.folder.files.isEmpty())
    }

    @Test
    fun aShareWaitingForItsPictureOpensOnceTheScreenIsBack() = runComposeUiTest {
        val screen = Screen()
        val sharing = FakeSharing().apply { hold = CompletableDeferred() }
        printed(sharing, screen = screen)
        share()
        runOnIdle { screen.lifecycle.currentState = Lifecycle.State.CREATED }
        sharing.hold!!.complete(Unit)
        baked(sharing)
        waitForIdle()
        assertTrue(sharing.opened.isEmpty(), "the sheet opened behind the screen")

        runOnIdle { screen.lifecycle.currentState = Lifecycle.State.RESUMED }
        opened(sharing, 1)
    }

    @Test
    fun aShareWaitingForTheScreenIsDroppedWithThePrint() = runComposeUiTest {
        val screen = Screen()
        val sharing = FakeSharing().apply { hold = CompletableDeferred() }
        val state = printed(sharing, screen = screen)
        share()
        runOnIdle { screen.lifecycle.currentState = Lifecycle.State.CREATED }
        sharing.hold!!.complete(Unit)
        baked(sharing)
        runOnIdle { state.goBack() }
        waitForIdle()

        runOnIdle { screen.lifecycle.currentState = Lifecycle.State.RESUMED }
        waitUntil(timeoutMillis = 30_000) { state.phase == SunPrintPhase.Chat }
        waitForIdle()
        assertTrue(sharing.opened.isEmpty())
    }

    @Test
    fun aFailureSaysSoAndFreesTheButton() = runComposeUiTest {
        val sharing = FakeSharing().apply { broken = true }
        printed(sharing)
        baked(sharing)
        share()
        val live = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)
        waitUntil(timeoutMillis = 30_000) {
            onNode(live).fetchSemanticsNode().config.getOrElse(
                SemanticsProperties.ContentDescription,
            ) {
                listOf()
            } == listOf(Failed)
        }
        onNode(live).assertContentDescriptionEquals(Failed)

        sharing.broken = false
        share()
        opened(sharing, 1)
    }

    private fun Int.bright(): Boolean =
        (this shr 16 and 255) > 190 && (this shr 8 and 255) > 190 && (this and 255) > 190

    private fun Int.blue(): Boolean = (this and 255) > (this shr 16 and 255) + 40
}
