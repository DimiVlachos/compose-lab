package dev.dimvlachos.lab.puffernylondemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferControl
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferJacket
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferPattern
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferPlayerState
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferTouched
import dev.dimvlachos.lab.core.presentation.components.puffernylon.drawPufferJacket
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers

private const val Frame = 1f / 60f

// A jacket that has been played with, at the moment to look at.
private class Posed(width: Float, height: Float, textScale: Float, dark: Boolean) {
    val state = PufferPlayerState()
    // Baked and lit within the frame, as a preview has no other, and with no clock to hold it back.
    val jacket =
        PufferJacket(Dispatchers.Unconfined) { maps, scope ->
            PufferTouched(maps, scope, nanos = { 0L })
        }
    private val pattern: PufferPattern =
        jacket.fit(width, height, textScale, dark, state.song, state.volume)
    private var x = 0f
    private var y = 0f

    fun wait(seconds: Float) {
        repeat((seconds / Frame).roundToInt()) {
            state.advance(Frame, pattern)
            jacket.advance(Frame, state)
        }
    }

    fun down(x: Float, y: Float) {
        this.x = x
        this.y = y
        state.down(0, x, y, pattern)
    }

    fun move(x: Float, y: Float, seconds: Float) {
        val frames = (seconds / Frame).roundToInt()
        val fromX = this.x
        val fromY = this.y
        for (i in 1..frames) {
            this.x = lerp(fromX, x, i / frames.toFloat())
            this.y = lerp(fromY, y, i / frames.toFloat())
            state.move(0, this.x, this.y, pattern)
            wait(Frame)
        }
    }

    fun up() = state.up(0, x, y, pattern)

    fun press(control: PufferControl) = state.activate(control, pattern)
}

@Composable
private fun Still(dark: Boolean, pose: Posed.() -> Unit) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth / density.density
        val height = constraints.maxHeight / density.density
        val posed =
            remember(width, height) {
                Posed(width, height, density.fontScale, dark).apply {
                    wait(.5f)
                    pose()
                }
            }
        Canvas(Modifier.fillMaxSize()) { drawPufferJacket(posed.jacket, posed.state) }
    }
}

private val rest: Posed.() -> Unit = {}

private val playHeld: Posed.() -> Unit = {
    down(205f, 660f)
    wait(.5f)
}

private val playMorph: Posed.() -> Unit = {
    playHeld()
    up()
    wait(.33f)
}

private val playing: Posed.() -> Unit = {
    playMorph()
    wait(1.5f)
}

private val volumeFull: Posed.() -> Unit = {
    down(205f, 800f)
    move(352f, 800f, .5f)
    wait(.3f)
}

private val coverTrail: Posed.() -> Unit = {
    down(80f, 260f)
    move(300f, 210f, .7f)
    wait(.1f)
}

private val coverHealing: Posed.() -> Unit = {
    coverTrail()
    up()
    wait(.7f)
}

private val skipMid: Posed.() -> Unit = {
    press(PufferControl.Next)
    wait(.62f)
}

private val swipeThenNext: Posed.() -> Unit = {
    down(70f, 240f)
    move(330f, 300f, .5f)
    up()
    wait(.2f)
    skipMid()
}

private val songTwo: Posed.() -> Unit = {
    skipMid()
    wait(4f)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferRestPreview() {
    Still(dark = false, rest)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferRestDarkPreview() {
    Still(dark = true, rest)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayHeldPreview() {
    Still(dark = false, playHeld)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayHeldDarkPreview() {
    Still(dark = true, playHeld)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayMorphPreview() {
    Still(dark = false, playMorph)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayMorphDarkPreview() {
    Still(dark = true, playMorph)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayingPreview() {
    Still(dark = false, playing)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayingDarkPreview() {
    Still(dark = true, playing)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferVolumeFullPreview() {
    Still(dark = false, volumeFull)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferVolumeFullDarkPreview() {
    Still(dark = true, volumeFull)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferCoverTrailPreview() {
    Still(dark = false, coverTrail)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferCoverTrailDarkPreview() {
    Still(dark = true, coverTrail)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferCoverHealingPreview() {
    Still(dark = false, coverHealing)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferCoverHealingDarkPreview() {
    Still(dark = true, coverHealing)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferSkipMidPreview() {
    Still(dark = false, skipMid)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferSkipMidDarkPreview() {
    Still(dark = true, skipMid)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferSwipeThenNextPreview() {
    Still(dark = false, swipeThenNext)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferSwipeThenNextDarkPreview() {
    Still(dark = true, swipeThenNext)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferSongTwoPreview() {
    Still(dark = false, songTwo)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferSongTwoDarkPreview() {
    Still(dark = true, songTwo)
}
