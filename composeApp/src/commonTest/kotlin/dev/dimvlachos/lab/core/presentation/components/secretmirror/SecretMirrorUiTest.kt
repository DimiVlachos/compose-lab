package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.compose.runtime.RecomposeScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.tooling.CompositionObserver
import androidx.compose.runtime.tooling.ObservableComposition
import androidx.compose.runtime.tooling.setObserver
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Checking = "Everyday Checking, 4,218 dollars and 36 cents"
private const val Savings = "Rainy Day Savings, 18,940 dollars and 7 cents"
private const val Travel = "Travel Card, 736 dollars and 80 cents owed"

private val Secrets = listOf("4,218", "18,940", "736", "$62", "$31", "$118", "dollars")

// A lambda prints as its address and hash, whose digits can spell a balance.
private val Address = Regex("(0x|@)[0-9a-f]+")

private val Accounts =
    listOf(
        account("Everyday Checking", "4,218.36", "4,218 dollars and 36 cents", "−$62"),
        account("Rainy Day Savings", "18,940.07", "18,940 dollars and 7 cents", "+$31"),
        account("Travel Card", "736.80", "736 dollars and 80 cents", "−$118", owed = true),
    )

private fun account(
    name: String,
    amount: String,
    spoken: String,
    last: String,
    owed: Boolean = false,
) =
    MirrorAccount(
        name,
        name.substringAfterLast(' '),
        "$$amount",
        spoken,
        "Fernway Market",
        last,
        listOf(.3f, .6f, .5f, .8f),
        owed,
    )

@OptIn(ExperimentalComposeRuntimeApi::class)
private class ScopeCounter : CompositionObserver {
    var entered = 0

    override fun onBeginComposition(composition: ObservableComposition) = Unit

    override fun onScopeEnter(scope: RecomposeScope) {
        entered++
    }

    override fun onReadInScope(scope: RecomposeScope, value: Any) = Unit

    override fun onScopeExit(scope: RecomposeScope) = Unit

    override fun onEndComposition(composition: ObservableComposition) = Unit

    override fun onScopeInvalidated(scope: RecomposeScope, value: Any?) = Unit

    override fun onScopeDisposed(scope: RecomposeScope) = Unit
}

// Counts every scope of the whole composition it is called in, from the next recomposition on.
@OptIn(ExperimentalComposeRuntimeApi::class)
@Composable
private fun Count(scopes: ScopeCounter) {
    val composition = currentComposer.composition
    DisposableEffect(composition) {
        val handle = composition.setObserver(scopes)
        onDispose { handle?.dispose() }
    }
}

@OptIn(ExperimentalTestApi::class)
class SecretMirrorUiTest {
    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private fun ComposeUiTest.stage(
        hidden: Boolean = true,
        owner: Owner = Owner(),
        beside: @Composable () -> Unit = {},
    ) =
        SecretMirrorState(hidden).also { state ->
            setContent {
                CompositionLocalProvider(
                    LocalDensity provides Density(1f),
                    LocalLifecycleOwner provides owner,
                ) {
                    Box(Modifier.size(402.dp, 760.dp)) {
                        SecretMirrorAccounts(state, Accounts, "Ridgeline Credit Union")
                    }
                    beside()
                }
            }
            waitUntil(timeoutMillis = 30_000) { state.ready }
            waitForIdle()
        }

    private fun ComposeUiTest.told(): Set<String> {
        val said =
            onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .joinToString("\n") { node -> node.config.joinToString { "${it.value}" } }
                .replace(Address, "")
        return Secrets.filter { it in said }.toSet()
    }

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun ComposeUiTest.assertSaid(text: String) {
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertTextEquals(text)
    }

    private fun ComposeUiTest.read(name: String) {
        press("Read $name with the mirror")
        waitForIdle()
    }

    @Test
    fun itOpensHiddenAndTellsNoBalance() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.size(402.dp, 760.dp)) {
                    SecretMirrorAccounts(Accounts, "Ridgeline Credit Union")
                }
            }
        }
        waitForIdle()

        assertEquals(emptySet(), told())
        onNodeWithContentDescription("Show balances").assertExists()
        for (account in Accounts) {
            onNodeWithContentDescription("Read ${account.name} with the mirror").assertExists()
        }
        onNodeWithContentDescription("Mirror. Choose a ring to read an account").assertExists()
        onNodeWithContentDescription("Accounts")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun aBalanceLeavesAtTheHideTapAndAllComeBackAtTheShowTap() = runComposeUiTest {
        val state = stage(hidden = false)
        for (spoken in listOf(Checking, Savings, Travel)) {
            onNodeWithContentDescription(spoken).assertExists()
        }

        mainClock.autoAdvance = false
        press("Hide balances")
        mainClock.advanceTimeByFrame()
        assertEquals(emptySet(), told(), "at the tap")

        mainClock.advanceTimeBy(1_200)
        assertTrue(state.progress in .2f..(.8f), "half way: ${state.progress}")
        assertEquals(emptySet(), told(), "half way")

        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(1f, state.progress)
        assertEquals(emptySet(), told(), "hidden")
        assertSaid("Balances hidden. Stand the mirror on a ring to read one")

        mainClock.autoAdvance = false
        press("Show balances")
        mainClock.advanceTimeByFrame()
        for (spoken in listOf(Checking, Savings, Travel)) {
            onNodeWithContentDescription(spoken).assertExists()
        }
        assertSaid("Balances shown")
    }

    @Test
    fun onlyTheRingUnderTheMirrorIsToldAsItIsDragged() = runComposeUiTest {
        val state = stage()
        val layout = state.layout!!
        // Taken 10 dp above the parked foot, which is 25 dp of the full-sized mirror.
        val from = layout.park - Offset(0f, 10f)
        fun finger(foot: Offset) = foot - Offset(0f, 25f)
        fun dragTo(foot: Offset) {
            onRoot().performTouchInput { moveTo(finger(foot)) }
            waitForIdle()
        }

        onRoot().performTouchInput { down(from) }
        dragTo(layout.rings[0])
        assertEquals(setOf("4,218", "dollars"), told())
        onNodeWithContentDescription(Checking).assertExists()
        assertSaid(Checking)

        dragTo((layout.rings[0] + layout.rings[1]) / 2f)
        assertEquals(emptySet(), told(), "slid off a ring")

        dragTo(layout.rings[1])
        assertEquals(setOf("18,940", "dollars"), told())
        assertSaid(Savings)

        dragTo((layout.rings[1] + layout.rings[2]) / 2f)
        assertEquals(emptySet(), told(), "between rings")

        dragTo(layout.rings[2])
        onRoot().performTouchInput {
            advanceEventTime(200)
            up()
        }
        waitForIdle()
        assertEquals(setOf("736", "dollars"), told())
        assertSaid(Travel)
    }

    @Test
    fun theRingsAndTheMirrorWorkByTheirClickActions() = runComposeUiTest {
        stage()

        read("Everyday Checking")
        assertSaid(Checking)
        press("Put the mirror away")
        waitForIdle()
        assertEquals(emptySet(), told(), "after putting it away")
        assertSaid("Mirror put away. Balances are private")

        read("Everyday Checking")
        assertSaid(Checking)
        onNodeWithContentDescription("Read Everyday Checking with the mirror").assertDoesNotExist()

        read("Travel Card")
        assertSaid(Travel)
        assertEquals(setOf("736", "dollars"), told())
    }

    @Test
    fun reachingAndLeavingARingRecomposesNothing() = runComposeUiTest {
        val scopes = ScopeCounter()
        val state = stage { Count(scopes) }
        val layout = state.layout!!
        fun assertStill(moment: String) {
            waitForIdle()
            assertEquals(0, scopes.entered, moment)
        }
        fun dragTo(foot: Offset) {
            onRoot().performTouchInput { moveTo(foot - Offset(0f, 25f)) }
        }
        scopes.entered = 0

        onRoot().performTouchInput { down(layout.park - Offset(0f, 10f)) }
        dragTo(layout.rings[0])
        assertStill("on the first ring")
        assertSaid(Checking)

        dragTo((layout.rings[0] + layout.rings[1]) / 2f)
        assertStill("between rings")
        assertSaid("")

        dragTo(layout.rings[1] + Offset(0f, 30f))
        onRoot().performTouchInput {
            advanceEventTime(200)
            up()
        }
        assertStill("let go and landed")
        assertSaid(Savings)

        press("Put the mirror away")
        assertStill("put away")
        assertSaid("Mirror put away. Balances are private")

        press("Show balances")
        waitForIdle()
        assertTrue(scopes.entered > 0, "the counter sees a recomposition")
    }

    // Watch, back and a reopen keep the bake, and the phone may have changed theme since.
    @Test
    fun aFreshOpenNeverDrawsABakeOfTheOtherTheme() = runComposeUiTest {
        val state = SecretMirrorState()
        var dark by mutableStateOf(false)
        var open by mutableStateOf(true)
        // The theme of the bake there to be drawn, as each composition leaves it.
        val drawn = mutableListOf<Boolean?>()
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                val now = dark
                if (open) {
                    LabTheme(darkTheme = now) {
                        Box(Modifier.size(402.dp, 760.dp)) {
                            SecretMirrorAccounts(state, Accounts, "Ridgeline Credit Union")
                        }
                        SideEffect { if (now == dark) drawn += state.bake?.key?.dark }
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 30_000) { state.ready }
        open = false
        waitForIdle()

        runOnIdle {
            drawn.clear()
            dark = true
            open = true
        }
        waitUntil(timeoutMillis = 30_000) { state.bake?.key?.dark == true }
        assertEquals(null, drawn.first(), "the light bake on a dark open")

        runOnIdle {
            drawn.clear()
            dark = false
        }
        waitUntil(timeoutMillis = 30_000) { state.bake?.key?.dark == false }
        assertEquals(true, drawn.first(), "a live change keeps the old picture")
    }

    @Test
    fun leavingTheFrontTakesTheMirrorOffItsRing() = runComposeUiTest {
        val owner = Owner()
        val state = stage(owner = owner)
        read("Rainy Day Savings")
        assertEquals(setOf("18,940", "dollars"), told())

        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        waitForIdle()

        assertEquals(null, state.reading)
        assertEquals(MirrorPlace.Parked, state.place)
        assertEquals(state.layout!!.park, state.mirror)
        assertEquals(emptySet(), told())
        assertSaid("")
    }
}
