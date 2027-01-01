package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.DeferredTargetAnimation
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.roundToInt

private const val RollMs = 420

private val RollEasing = Easing { ease(it) }

// One turn of the two lines: [front] comes up from below while the other leaves from [leftFrom].
private class Turn(
    val lines: List<String>,
    val front: Int,
    val leftFrom: Float,
    val rolled: Animatable<Float, AnimationVector1D>,
)

private class Turns {
    private var last: Turn? = null

    fun next(text: String, reduced: Boolean): Turn {
        val was = last
        if (was != null && was.lines[was.front] == text) return was
        val turn =
            if (was == null) {
                Turn(listOf(text, ""), 0, -1f, Animatable(1f))
            } else {
                val front = 1 - was.front
                Turn(
                    List(2) { if (it == front) text else was.lines[it] },
                    front,
                    // One still on its way in goes on from where it has got to.
                    if (reduced) -1f else Snapshot.withoutReadObservation { 1f - was.rolled.value },
                    Animatable(if (reduced) 1f else 0f),
                )
            }
        last = turn
        return turn
    }
}

// Two lines that stay in the tree and take turns, so that a new text makes no new node.
@Composable
internal fun Rolling(
    text: String,
    style: TextStyle,
    reduced: Boolean,
    modifier: Modifier = Modifier,
    sizes: Map<String, TextUnit> = emptyMap(),
) {
    val turns = remember { Turns() }
    val turn = remember(text) { turns.next(text, reduced) }
    LaunchedEffect(turn) { turn.rolled.animateTo(1f, tween(RollMs, easing = RollEasing)) }
    val settled by remember(turn) { derivedStateOf { turn.rolled.value >= 1f } }
    val size = remember { DeferredTargetAnimation(IntSize.VectorConverter) }
    val scope = rememberCoroutineScope()
    Layout(
        content = {
            // The one leaving first, as a screen reader is to meet them.
            for (i in intArrayOf(1 - turn.front, turn.front)) {
                key(i) {
                    BasicText(
                        turn.lines[i],
                        if (settled && i != turn.front) Modifier.clearAndSetSemantics {}
                        else Modifier,
                        style = sizes[turn.lines[i]]?.let { style.copy(fontSize = it) } ?: style,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        modifier = modifier.clipToBounds(),
    ) { measurables, constraints ->
        val (leaving, coming) =
            measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val now =
            size.updateTarget(
                IntSize(coming.width, coming.height),
                scope,
                spring(
                    stiffness = Spring.StiffnessMediumLow,
                    visibilityThreshold = IntSize.VisibilityThreshold,
                ),
            )
        layout(constraints.constrainWidth(now.width), constraints.constrainHeight(now.height)) {
            val t = turn.rolled.value
            leaving.placeWithLayer(0, (lerp(turn.leftFrom, -1f, t) * leaving.height).roundToInt())
            coming.placeWithLayer(0, ((1f - t) * coming.height).roundToInt())
        }
    }
}
