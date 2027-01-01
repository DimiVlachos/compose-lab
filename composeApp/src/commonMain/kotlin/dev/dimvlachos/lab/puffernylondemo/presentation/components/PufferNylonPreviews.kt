package dev.dimvlachos.lab.puffernylondemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferControl
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferJacket
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferPlayerState
import dev.dimvlachos.lab.core.presentation.components.puffernylon.drawPufferJacket
import kotlinx.coroutines.Dispatchers

private enum class PufferMoment {
    Rest,
    SongTwo,
}

private const val Frame = 1f / 60f
// Long enough for a wave to cross and the cloth to fill again.
private const val SettleFrames = 360

@Composable
private fun Still(moment: PufferMoment, dark: Boolean) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth / density.density
        val height = constraints.maxHeight / density.density
        val posed =
            remember(moment, width, height) {
                val state = PufferPlayerState()
                // Baked within the frame, as a preview has no other.
                val jacket = PufferJacket(Dispatchers.Unconfined)
                val pattern =
                    jacket.fit(width, height, density.fontScale, dark, state.song, state.volume)
                jacket.advance(Frame, state.air, state.song)
                if (moment == PufferMoment.SongTwo) state.activate(PufferControl.Next, pattern)
                repeat(SettleFrames) {
                    state.advance(Frame, pattern)
                    jacket.advance(Frame, state.air, state.song)
                }
                jacket to state
            }
        Canvas(Modifier.fillMaxSize()) { drawPufferJacket(posed.first, posed.second) }
    }
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferRestPreview() {
    Still(PufferMoment.Rest, dark = false)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferRestDarkPreview() {
    Still(PufferMoment.Rest, dark = true)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferSongTwoPreview() {
    Still(PufferMoment.SongTwo, dark = false)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferSongTwoDarkPreview() {
    Still(PufferMoment.SongTwo, dark = true)
}
