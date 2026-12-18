package dev.dimvlachos.lab.underdrawingdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.platform.rememberSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.components.underdrawing.PostArt
import dev.dimvlachos.lab.core.presentation.components.underdrawing.PostKind
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingFeed
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingPost
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingSounds
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingState
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingText
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.UnderDrawingArt
import dev.dimvlachos.lab.core.presentation.ui.UnderDrawingColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.underdrawing_feed
import dev.dimvlachos.lab.resources.underdrawing_loaded
import dev.dimvlachos.lab.resources.underdrawing_loading
import dev.dimvlachos.lab.resources.underdrawing_post_0_body
import dev.dimvlachos.lab.resources.underdrawing_post_0_meta
import dev.dimvlachos.lab.resources.underdrawing_post_0_name
import dev.dimvlachos.lab.resources.underdrawing_post_0_place
import dev.dimvlachos.lab.resources.underdrawing_post_0_title
import dev.dimvlachos.lab.resources.underdrawing_post_1_meta
import dev.dimvlachos.lab.resources.underdrawing_post_1_name
import dev.dimvlachos.lab.resources.underdrawing_post_1_place
import dev.dimvlachos.lab.resources.underdrawing_post_1_title
import dev.dimvlachos.lab.resources.underdrawing_post_2_meta
import dev.dimvlachos.lab.resources.underdrawing_post_2_name
import dev.dimvlachos.lab.resources.underdrawing_post_2_place
import dev.dimvlachos.lab.resources.underdrawing_post_2_title
import dev.dimvlachos.lab.resources.underdrawing_post_3_meta
import dev.dimvlachos.lab.resources.underdrawing_post_3_name
import dev.dimvlachos.lab.resources.underdrawing_post_3_place
import dev.dimvlachos.lab.resources.underdrawing_post_3_title
import dev.dimvlachos.lab.resources.underdrawing_post_4_meta
import dev.dimvlachos.lab.resources.underdrawing_post_4_name
import dev.dimvlachos.lab.resources.underdrawing_post_4_place
import dev.dimvlachos.lab.resources.underdrawing_post_4_title
import dev.dimvlachos.lab.resources.underdrawing_post_5_meta
import dev.dimvlachos.lab.resources.underdrawing_post_5_name
import dev.dimvlachos.lab.resources.underdrawing_post_5_place
import dev.dimvlachos.lab.resources.underdrawing_post_5_title
import dev.dimvlachos.lab.resources.underdrawing_refresh
import dev.dimvlachos.lab.resources.underdrawing_refreshing
import dev.dimvlachos.lab.resources.underdrawing_subtitle
import dev.dimvlachos.lab.resources.underdrawing_tab_explore
import dev.dimvlachos.lab.resources.underdrawing_tab_saved
import dev.dimvlachos.lab.resources.underdrawing_tab_trips
import dev.dimvlachos.lab.resources.underdrawing_tab_you
import dev.dimvlachos.lab.resources.underdrawing_title
import dev.dimvlachos.lab.underdrawingdemo.UnderDrawingHand
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun UnderDrawingDemo(
    state: DemoState,
    feed: UnderDrawingState = remember { UnderDrawingState() },
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val sounds = rememberSoundPlayer(UnderDrawingSounds)
    val posts = rememberPosts()
    val text =
        UnderDrawingText(
            title = stringResource(Res.string.underdrawing_title),
            subtitle = stringResource(Res.string.underdrawing_subtitle),
            refresh = stringResource(Res.string.underdrawing_refresh),
            feed = stringResource(Res.string.underdrawing_feed),
            loading = stringResource(Res.string.underdrawing_loading),
            refreshing = stringResource(Res.string.underdrawing_refreshing),
            loaded = pluralStringResource(Res.plurals.underdrawing_loaded, posts.size, posts.size),
            tabs =
                listOf(
                    stringResource(Res.string.underdrawing_tab_explore),
                    stringResource(Res.string.underdrawing_tab_saved),
                    stringResource(Res.string.underdrawing_tab_trips),
                    stringResource(Res.string.underdrawing_tab_you),
                ),
        )
    val density = LocalDensity.current.density
    val places = remember { arrayOfNulls<LayoutCoordinates>(3) }
    fun boxOf(i: Int): Rect? {
        val root = places[0]?.takeIf { it.isAttached } ?: return null
        val p = places[i]?.takeIf { it.isAttached } ?: return null
        val at = root.localPositionOf(p, Offset.Zero) / density
        return Rect(
            at,
            androidx.compose.ui.geometry.Size(p.size.width / density, p.size.height / density),
        )
    }
    val hand =
        remember(feed) {
            UnderDrawingHand(feed, feed = { boxOf(1) }, button = { boxOf(2)?.center })
        }
    // The script's steps take turns, as the prototype awaits each: on a slow device a step that
    // runs late holds the next one back rather than running alongside it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        suspend fun step(block: suspend () -> Unit) {
            try {
                turn.withLock { block() }
            } catch (e: CancellationException) {
                hand.stop()
                throw e
            }
        }
        state.setControlTapHandler { control -> step { hand.play(control) } }
        state.setFeedResetHandler { step { hand.settle() } }
        onDispose {
            state.setControlTapHandler(null)
            state.setFeedResetHandler(null)
        }
    }
    // A script the user takes over leaves no fingertip and no drag behind.
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }
    val takeOver = {
        hand.stop()
        if (state.replay) state.endReplay()
    }
    val colors = if (LabTheme.isDark) UnderDrawingColors.Dark else UnderDrawingColors.Light
    val touch = LabTheme.colors.touch
    Box(Modifier.fillMaxSize().onGloballyPositioned { places[0] = it }) {
        UnderDrawingFeed(
            feed,
            posts,
            text,
            colors,
            reducedMotion,
            sounds,
            Modifier.fillMaxSize().windowInsetsPadding(demoInsets(state)).onGloballyPositioned {
                places[1] = it
            },
            onTouch = takeOver,
            onButtonPlaced = { places[2] = it },
        )
        Canvas(Modifier.fillMaxSize()) {
            val a = hand.shown
            if (a <= 0f) return@Canvas
            val at = hand.at * density
            val k = if (hand.down) .82f else 1f
            scale(k, k, pivot = at) { drawTouch(touch, at, a) }
        }
    }
}

@Composable
private fun rememberPosts(): List<UnderDrawingPost> {
    val strings =
        listOf(
            stringResource(Res.string.underdrawing_post_0_name),
            stringResource(Res.string.underdrawing_post_0_place),
            stringResource(Res.string.underdrawing_post_0_title),
            stringResource(Res.string.underdrawing_post_0_body),
            stringResource(Res.string.underdrawing_post_0_meta),
            stringResource(Res.string.underdrawing_post_1_name),
            stringResource(Res.string.underdrawing_post_1_place),
            stringResource(Res.string.underdrawing_post_1_title),
            stringResource(Res.string.underdrawing_post_1_meta),
            stringResource(Res.string.underdrawing_post_2_name),
            stringResource(Res.string.underdrawing_post_2_place),
            stringResource(Res.string.underdrawing_post_2_title),
            stringResource(Res.string.underdrawing_post_2_meta),
            stringResource(Res.string.underdrawing_post_3_name),
            stringResource(Res.string.underdrawing_post_3_place),
            stringResource(Res.string.underdrawing_post_3_title),
            stringResource(Res.string.underdrawing_post_3_meta),
            stringResource(Res.string.underdrawing_post_4_name),
            stringResource(Res.string.underdrawing_post_4_place),
            stringResource(Res.string.underdrawing_post_4_title),
            stringResource(Res.string.underdrawing_post_4_meta),
            stringResource(Res.string.underdrawing_post_5_name),
            stringResource(Res.string.underdrawing_post_5_place),
            stringResource(Res.string.underdrawing_post_5_title),
            stringResource(Res.string.underdrawing_post_5_meta),
        )
    return remember(strings) {
        val a = UnderDrawingArt.Avatars
        val s = strings
        listOf(
            UnderDrawingPost(
                PostKind.Hero,
                "MB",
                a[0],
                s[0],
                s[1],
                s[2],
                s[3],
                s[4],
                PostArt.Ridge,
            ),
            UnderDrawingPost(PostKind.Row, "DO", a[1], s[5], s[6], s[7], null, s[8], PostArt.Lake),
            UnderDrawingPost(
                PostKind.Row,
                "JL",
                a[2],
                s[9],
                s[10],
                s[11],
                null,
                s[12],
                PostArt.Orchard,
            ),
            UnderDrawingPost(
                PostKind.Row,
                "TR",
                a[3],
                s[13],
                s[14],
                s[15],
                null,
                s[16],
                PostArt.Falls,
            ),
            UnderDrawingPost(
                PostKind.Row,
                "NP",
                a[4],
                s[17],
                s[18],
                s[19],
                null,
                s[20],
                PostArt.River,
            ),
            UnderDrawingPost(
                PostKind.Row,
                "CW",
                a[5],
                s[21],
                s[22],
                s[23],
                null,
                s[24],
                PostArt.Cabin,
            ),
        )
    }
}
