package dev.dimvlachos.lab.underdrawingdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingSaid
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingState
import dev.dimvlachos.lab.underdrawingdemo.UnderDrawingDemos
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class UnderDrawingDemoUiTest {
    @Test
    fun theFeedDrawsInAndSaysSo() = runComposeUiTest {
        val feed = UnderDrawingState(random = Random(7))
        mainClock.autoAdvance = false
        setContent { Phone { UnderDrawingDemo(DemoState(), feed, reducedMotion = false) } }
        advance(1_000)
        assertTrue(feed.busy)
        onNodeWithTag("live").assertContentDescriptionEquals("Loading weekend ideas")
        advance(8_000)
        assertTrue(feed.loaded)
        onNodeWithTag("live").assertContentDescriptionEquals("6 posts loaded")
        onNodeWithTag("feed").assertContentDescriptionEquals("Weekend ideas")
        onNodeWithContentDescription("Maren Brooks, Asheville, NC · 2h", substring = true)
            .assertExists()
    }

    @Test
    fun theFeedIsBusyOnlyWhileLoading() = runComposeUiTest {
        val feed = UnderDrawingState(random = Random(7))
        mainClock.autoAdvance = false
        setContent { Phone { UnderDrawingDemo(DemoState(), feed, reducedMotion = false) } }
        advance(1_000)
        onNodeWithTag("feed")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Loading weekend ideas",
                ),
            )
        advance(8_000)
        assertTrue(feed.loaded)
        onNodeWithTag("feed")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test
    fun aPostsLabelScrollsWithTheFeed() = runComposeUiTest {
        val feed = UnderDrawingState(random = Random(7))
        mainClock.autoAdvance = false
        setContent { Phone { UnderDrawingDemo(DemoState(), feed, reducedMotion = false) } }
        advance(9_000)
        val post = onNodeWithContentDescription("Dev Okafor", substring = true)
        val before = post.getBoundsInRoot().top
        onNodeWithTag("feed").performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, 40f * density.density)
        }
        advance(100)
        assertEquals(40f, feed.scroll, .01f)
        assertEquals(before.value - 40f, post.getBoundsInRoot().top.value, 1f)
    }

    @Test fun theLastPostsWaitBelowTheFoldOnATallPhone() = theLastPostsWaitBelowTheFold(412, 820)

    @Test fun theLastPostsWaitBelowTheFoldOnASmallPhone() = theLastPostsWaitBelowTheFold(360, 588)

    private fun theLastPostsWaitBelowTheFold(width: Int, height: Int) = runComposeUiTest {
        val feed = UnderDrawingState(random = Random(7))
        mainClock.autoAdvance = false
        setContent {
            Phone(width, height) { UnderDrawingDemo(DemoState(), feed, reducedMotion = false) }
        }
        advance(1_000)
        val fold = onNodeWithTag("feed").getBoundsInRoot().bottom
        val last = onNodeWithContentDescription("Cal Whitaker", substring = true)
        assertTrue(
            last.getUnclippedBoundsInRoot().top > fold,
            "${last.getUnclippedBoundsInRoot()} below $fold",
        )
        assertTrue(feed.maxScroll > 200f, "${feed.maxScroll}")
        onNodeWithTag("feed").performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, feed.maxScroll * density.density)
        }
        advance(100)
        assertTrue(
            last.getUnclippedBoundsInRoot().bottom <= fold,
            "${last.getUnclippedBoundsInRoot()} above $fold",
        )
    }

    @Test
    fun theButtonAndAFullPullRefreshIt() = runComposeUiTest {
        val feed = UnderDrawingState(random = Random(7))
        mainClock.autoAdvance = false
        setContent { Phone { UnderDrawingDemo(DemoState(), feed, reducedMotion = false) } }
        advance(9_000)
        onNodeWithTag("refresh").performSemanticsAction(SemanticsActions.OnClick)
        advance(100)
        assertTrue(feed.backing)
        onNodeWithTag("live").assertContentDescriptionEquals("Refreshing")
        advance(10_000)
        assertTrue(feed.loaded)
        val d = density.density
        onNodeWithTag("feed").performTouchInput {
            down(Offset(200f * d, 300f * d))
            for (k in 1..6) moveTo(Offset(200f * d, (300f + 40f * k) * d))
            up()
        }
        advance(100)
        assertTrue(feed.backing)
        advance(10_000)
        assertTrue(feed.loaded)
    }

    @Test
    fun theScriptScrollsPullsThroughTheTopAndTapsTheButton() = runComposeUiTest {
        val state = DemoState()
        val feed = UnderDrawingState(random = Random(7))
        lateinit var scope: CoroutineScope
        mainClock.autoAdvance = false
        setContent {
            scope = rememberCoroutineScope()
            Phone { UnderDrawingDemo(state, feed, reducedMotion = false) }
        }
        scope.launch { state.tapControl(UnderDrawingDemos.Scroll) }
        var most = 0f
        repeat(28) {
            advance(500)
            most = maxOf(most, feed.scroll)
        }
        assertTrue(
            feed.maxScroll > 0f && most >= feed.maxScroll * .8f,
            "$most of ${feed.maxScroll}",
        )
        scope.launch { state.tapControl(UnderDrawingDemos.Pull) }
        var refreshed = false
        repeat(12) {
            advance(500)
            refreshed = refreshed || feed.said == UnderDrawingSaid.Refreshing
        }
        assertTrue(refreshed)
        assertEquals(0f, feed.scroll)
        advance(9_000)
        assertTrue(feed.loaded)
        scope.launch { state.tapControl(UnderDrawingDemos.Button) }
        refreshed = false
        repeat(10) {
            advance(500)
            refreshed = refreshed || feed.backing
        }
        assertTrue(refreshed)
        scope.launch { state.resetFeed() }
        advance(10_000)
        assertTrue(feed.loaded)
        assertEquals(0f, feed.scroll)
        assertEquals(0f, feed.pull)
    }

    @Test
    fun theScriptScrollsHalfAScreenOnASmallPhone() = runComposeUiTest {
        val state = DemoState()
        val feed = UnderDrawingState(random = Random(7))
        lateinit var scope: CoroutineScope
        mainClock.autoAdvance = false
        setContent {
            scope = rememberCoroutineScope()
            Phone(360, 588) { UnderDrawingDemo(state, feed, reducedMotion = false) }
        }
        scope.launch { state.tapControl(UnderDrawingDemos.Scroll) }
        var most = 0f
        repeat(28) {
            advance(500)
            most = maxOf(most, feed.scroll)
        }
        assertTrue(most > feed.height * .5f, "$most of ${feed.height}")
    }

    @Test
    fun withReducedMotionThePostsLandAtOnce() = runComposeUiTest {
        val feed = UnderDrawingState(random = Random(7))
        mainClock.autoAdvance = false
        setContent { Phone { UnderDrawingDemo(DemoState(), feed, reducedMotion = true) } }
        advance(200)
        assertTrue(feed.loaded)
        assertFalse(feed.busy)
        onNodeWithTag("live").assertContentDescriptionEquals("6 posts loaded")
    }

    private fun ComposeUiTest.advance(ms: Long) {
        var left = ms
        while (left > 0) {
            mainClock.advanceTimeBy(minOf(100L, left))
            left -= 100
        }
        mainClock.advanceTimeByFrame()
    }

    @Composable
    private fun Phone(width: Int = 412, height: Int = 820, content: @Composable () -> Unit) {
        Box(Modifier.size(width.dp, height.dp)) { content() }
    }
}
