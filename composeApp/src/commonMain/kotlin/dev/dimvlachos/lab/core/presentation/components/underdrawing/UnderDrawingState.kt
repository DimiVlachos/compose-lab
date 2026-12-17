package dev.dimvlachos.lab.core.presentation.components.underdrawing

import androidx.compose.runtime.Stable

internal enum class UnderDrawingEvent {
    Pencil,
    Nib,
    Wash,
    Erase,
    Tick,
}

internal enum class UnderDrawingSaid {
    None,
    Loading,
    Refreshing,
    Loaded,
}

internal enum class PostPhase {
    Sketching,
    Waiting,
    Inking,
    Flooding,
    Drying,
    Crisp,
    Backing,
}

@Stable
internal class UnderDrawingState {
    var reducedMotion = false
    var onEvent: ((UnderDrawingEvent) -> Unit)? = null
    val clock = 0f
    val textArrives = FloatArray(4)
    val photoArrives = FloatArray(4)
    val hatch = FloatArray(4)
    val backing = false
    val pull = 0f
    val pulling = false
    val scroll = 0f
    val velocity = 0f
    val maxScroll = 0f
    val awake = false
    val loaded = false
    val busy = true
    val said = UnderDrawingSaid.None

    fun layout(
        height: Float,
        top: Float,
        contentHeight: Float,
        inkSpans: FloatArray,
        hatchCounts: IntArray,
    ) = Unit

    fun start() = Unit

    fun step(dt: Float) = Unit

    fun down(x: Float, y: Float, atMs: Long) = Unit

    fun move(x: Float, y: Float, atMs: Long) = Unit

    fun up(x: Float, y: Float, atMs: Long) = Unit

    fun cancel() = Unit

    fun scrollBy(dy: Float) = false

    fun refresh() = Unit

    fun phase(i: Int) = PostPhase.Sketching

    fun sketch(i: Int) = 0f

    fun crisp(i: Int) = 0f

    internal companion object {
        const val SketchEnd = 0f
        const val PullThreshold = 64f
    }
}
