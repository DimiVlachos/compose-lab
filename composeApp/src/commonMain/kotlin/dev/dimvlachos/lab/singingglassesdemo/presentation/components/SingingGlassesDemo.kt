package dev.dimvlachos.lab.singingglassesdemo.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.platform.rememberReducedMotion
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassesState
import dev.dimvlachos.lab.core.presentation.components.singingglasses.KeptGlasses
import dev.dimvlachos.lab.core.presentation.components.singingglasses.SingingGlasses
import dev.dimvlachos.lab.core.presentation.components.singingglasses.StageFadeMs
import dev.dimvlachos.lab.core.presentation.components.singingglasses.songEnvelopes
import dev.dimvlachos.lab.core.presentation.components.touch.drawTouch
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SingingGlassesColors
import dev.dimvlachos.lab.singingglassesdemo.SingingGlassesDemos
import dev.dimvlachos.lab.singingglassesdemo.SingingGlassesHand
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Watch starts the demo afresh, and baking the glasses and rendering the song again would leave
// them missing for its first moments. So the next run takes over what is already made.
internal val KeptAcrossRuns = KeptGlasses()

@Composable
internal fun SingingGlassesDemo(
    state: DemoState,
    glasses: GlassesState = remember { GlassesState(::songEnvelopes) },
    reducedMotion: Boolean = rememberReducedMotion(),
    insets: WindowInsets = demoInsets(state),
) {
    val hand = remember(glasses) { SingingGlassesHand(glasses) { KeptAcrossRuns.art != null } }
    // The script's steps take turns: each waits for the water before it.
    val turn = remember { Mutex() }
    DisposableEffect(state, hand) {
        // The tour taps Play itself, so it starts in silence, as a clip must.
        fun rest() {
            if (glasses.playing) glasses.togglePlay()
        }
        if (state.replay || state.recording) rest()
        var rehearsed = false
        state.setControlTapHandler { control ->
            turn.withLock {
                // Taken over by a touch, a key or a screen reader: the rest of the tour stays off.
                if (!state.replay && !state.recording) return@withLock
                try {
                    hand.play(control)
                } catch (e: CancellationException) {
                    hand.stop()
                    throw e
                }
                // A recording plays the script twice and keeps the second.
                if (state.recording && !rehearsed && control == SingingGlassesDemos.Warm) {
                    rehearsed = true
                    rest()
                }
            }
        }
        onDispose { state.setControlTapHandler(null) }
    }
    LaunchedEffect(state.replay) { if (!state.replay) hand.stop() }

    val colors = if (LabTheme.isDark) SingingGlassesColors.Dark else SingingGlassesColors.Light
    val touch = LabTheme.colors.touch
    val art = KeptAcrossRuns.art
    val sceneAlpha by animateFloatAsState(if (art != null) 1f else 0f, tween(StageFadeMs))
    Box(
        Modifier.fillMaxSize()
            // Under the system bars and beside a cutout, the sky and the table go on. Not under the
            // glasses' own stage, which hides them: it would cost the GPU another whole stage.
            .drawWithCache {
                val horizon = glasses.layout?.let { (it.tableY - 4) * density } ?: size.height
                val sky =
                    Brush.verticalGradient(
                        *colors.sky.toTypedArray(),
                        startY = 0f,
                        endY = horizon,
                    )
                val table =
                    Brush.verticalGradient(colors.table, startY = horizon, endY = size.height)
                val left = insets.getLeft(this, layoutDirection).toFloat()
                val right = size.width - insets.getRight(this, layoutDirection)
                val foot = size.height - insets.getBottom(this)
                val strips =
                    listOf(
                            Rect(0f, 0f, left, size.height),
                            Rect(right, 0f, size.width, size.height),
                            Rect(left, foot, right, size.height),
                        )
                        .filterNot { it.isEmpty }
                val stage = Rect(left, insets.getTop(this).toFloat(), right, foot)
                onDrawBehind {
                    for (strip in strips) {
                        val sill = horizon.coerceIn(strip.top, strip.bottom)
                        drawRect(sky, strip.topLeft, Size(strip.width, sill - strip.top))
                        drawRect(
                            table,
                            Offset(strip.left, sill),
                            Size(strip.width, strip.bottom - sill),
                        )
                        if (art != null) drawMirrored(art.scene, stage, strip, sceneAlpha)
                    }
                }
            }
            .windowInsetsPadding(insets),
    ) {
        SingingGlasses(
            glasses,
            Modifier.fillMaxSize(),
            kept = KeptAcrossRuns,
            reducedMotion = reducedMotion,
            onTouch = {
                hand.stop()
                if (state.replay) state.endReplay()
            },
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

// The scene goes on past the stage as its own mirror image, so its hills and table have no edge.
private fun DrawScope.drawMirrored(scene: ImageBitmap, stage: Rect, strip: Rect, alpha: Float) {
    if (stage.isEmpty) return
    val x = if (strip.right <= stage.left) stage.left else stage.right
    val beside = strip.right <= stage.left || strip.left >= stage.right
    fun paint(flipX: Boolean, flipY: Boolean) {
        val pivot = Offset(x, stage.bottom)
        scale(if (flipX) -1f else 1f, if (flipY) -1f else 1f, pivot) {
            translate(stage.left, stage.top) {
                scale(stage.width / scene.width, stage.height / scene.height, Offset.Zero) {
                    drawImage(scene, alpha = alpha)
                }
            }
        }
    }
    clipRect(strip.left, stage.top, strip.right, min(strip.bottom, stage.bottom)) {
        paint(flipX = beside, flipY = false)
    }
    clipRect(strip.left, stage.bottom, strip.right, strip.bottom) {
        paint(flipX = beside, flipY = true)
    }
}
