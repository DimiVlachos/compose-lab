package dev.dimvlachos.lab.puffernylondemo.presentation.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferControl
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferPlayer
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferPlayerState
import dev.dimvlachos.lab.core.presentation.components.puffernylon.pufferPattern
import dev.dimvlachos.lab.core.presentation.ui.LabTheme

private const val Frame = 1f / 60f
private const val SettledFrames = 300

@Composable
private fun Player(dark: Boolean, skips: Int = 0) {
    val density = LocalDensity.current
    LabTheme(darkTheme = dark) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = constraints.maxWidth / density.density
            val height = constraints.maxHeight / density.density
            val state =
                remember(width, height) {
                    val pattern = pufferPattern(width, height, density.fontScale)
                    PufferPlayerState().also { state ->
                        repeat(skips) { state.activate(PufferControl.Next, pattern) }
                        if (skips > 0) repeat(SettledFrames) { state.advance(Frame, pattern) }
                    }
                }
            PufferPlayer(state)
        }
    }
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayerPreview() {
    Player(dark = false)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayerDarkPreview() {
    Player(dark = true)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayerSongTwoPreview() {
    Player(dark = false, skips = 1)
}

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun PufferPlayerSongTwoDarkPreview() {
    Player(dark = true, skips = 1)
}

@Preview(widthDp = 625, heightDp = 270)
@Composable
private fun PufferPlayerWidePreview() {
    Player(dark = false)
}

@Preview(widthDp = 625, heightDp = 270)
@Composable
private fun PufferPlayerWideDarkPreview() {
    Player(dark = true)
}

@Preview(widthDp = 360, heightDp = 588, fontScale = 2f)
@Composable
private fun PufferPlayerLargeTextPreview() {
    Player(dark = false)
}
