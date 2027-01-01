package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer

private const val RollMillis = 500

private class RollWord(val text: String, val layout: TextLayoutResult) {
    var fromX = 0f
    var fromY = 0f
    var toX = 0f
    var toY = 0f
    var leaving = false

    fun x(at: Float): Float = lerp(fromX, toX, at)

    fun y(at: Float): Float = lerp(fromY, toY, at)
}

private class Roll {
    var words = emptyList<RollWord>()
        private set

    private var sentence: String? = null
    var changes = 0
        private set

    var progress by mutableFloatStateOf(1f)

    fun set(
        next: String,
        style: TextStyle,
        measurer: TextMeasurer,
        width: Float,
        line: Float,
        centered: Boolean,
        moves: Boolean,
    ): Int {
        val parts = next.split(' ').filter { it.isNotEmpty() }
        fun measure(text: String, at: TextStyle) =
            measurer.measure(text, at, softWrap = false, maxLines = 1)

        fun total(at: TextStyle): Float = measure(next, at).size.width.toFloat()

        // A sentence too long for its line shrinks until it fits.
        val long = total(style)
        val fitted =
            if (long <= width) style
            else style.copy(fontSize = style.fontSize * (width / long * .98f))
        val space = measure("a a", fitted).size.width.toFloat() - measure("aa", fitted).size.width
        val layouts = parts.map { measure(it, fitted) }
        val across = layouts.sumOf { it.size.width } + space * (parts.size - 1)
        var x = if (centered) (width - across) / 2 else 0f

        val roll = moves && sentence != null && sentence != next
        val eased = ease(progress)
        val shown = words.filter { !it.leaving }
        var from = 0
        val taken = mutableSetOf<Int>()
        val coming = parts.mapIndexed { i, part ->
            val word = RollWord(part, layouts[i])
            val kept = (from until shown.size).firstOrNull { shown[it].text == part }
            if (kept != null) {
                from = kept + 1
                taken += kept
                word.fromX = shown[kept].x(eased)
                word.fromY = shown[kept].y(eased)
            } else {
                word.fromX = x
                word.fromY = line * 1.15f
            }
            word.toX = x
            x += layouts[i].size.width + space
            word
        }
        val going =
            shown
                .filterIndexed { i, _ -> i !in taken }
                .onEach {
                    it.fromX = it.x(eased)
                    it.fromY = it.y(eased)
                    it.toX = it.fromX
                    it.toY = -line * 1.15f
                    it.leaving = true
                }
        words = if (roll) coming + going else coming
        sentence = next
        progress = if (roll) 0f else 1f
        return ++changes
    }
}

@Composable
internal fun RollingLine(
    text: String,
    style: TextStyle,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.semantics { this.text = AnnotatedString(text) }) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val roll = remember { Roll() }
        val change =
            remember(text, style, width, height, density, measurer) {
                roll.set(text, style, measurer, width, height, centered, !reducedMotion)
            }
        LaunchedEffect(change) {
            if (roll.progress < 1) {
                animate(0f, 1f, animationSpec = tween(RollMillis)) { value, _ ->
                    roll.progress = value
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val at = ease(roll.progress)
            clipRect {
                for (word in roll.words) {
                    if (word.leaving && at >= 1) continue
                    drawText(word.layout, topLeft = Offset(word.x(at), word.y(at)))
                }
            }
        }
    }
}
