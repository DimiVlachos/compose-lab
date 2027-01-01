package dev.dimvlachos.lab.waterglassdemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.components.waterglass.Place
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassPainter
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassRoute
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassState
import dev.dimvlachos.lab.core.presentation.components.waterglass.bakeWaterGlass
import dev.dimvlachos.lab.core.presentation.components.waterglass.glassPlan
import dev.dimvlachos.lab.core.presentation.components.waterglass.layoutRow
import dev.dimvlachos.lab.core.presentation.components.waterglass.paintRow
import dev.dimvlachos.lab.core.presentation.components.waterglass.rememberWaterGlassFont
import dev.dimvlachos.lab.core.presentation.components.waterglass.traceTableLight
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

@Composable
private fun PosedGlass(q: Float, dark: Boolean, tilt: Float = 0f) {
    val colors = if (dark) WaterGlassColors.Dark else WaterGlassColors.Light
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val font = rememberWaterGlassFont()
    LabTheme(darkTheme = dark) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth.value
            val plan = glassPlan(width, 803f)
            val painter =
                remember(plan, font, colors) {
                    val pieces =
                        layoutRow(
                            plan,
                            Place("Boston", "BOS Logan"),
                            Place("Denver", "DEN Intl"),
                            measurer,
                            density,
                            TextStyle(fontFamily = font, fontWeight = FontWeight.Bold),
                            TextStyle(fontFamily = font, fontWeight = FontWeight.Medium),
                        )
                    val row = paintRow(pieces, plan, density, colors.ink, colors.muted)
                    // The preview renders one frame, so the bake has to be done in it.
                    val art = runBlocking {
                        val light = traceTableLight(Dispatchers.Default)
                        bakeWaterGlass(
                            plan,
                            width,
                            density.density,
                            colors,
                            light,
                            Dispatchers.Default,
                        )
                    }
                    WaterGlassPainter(plan, width, density.density, colors, art, row)
                }
            Canvas(Modifier.fillMaxSize()) {
                with(painter) {
                    paint(q, tilt, ripple = 0f, phase = 0f, reveal = 1f)
                    drawShadow()
                }
            }
        }
    }
}

@Preview(widthDp = 411, heightDp = 315)
@Composable
private fun RestPreview() = PosedGlass(0f, dark = false)

@Preview(widthDp = 411, heightDp = 315)
@Composable
private fun RestDarkPreview() = PosedGlass(0f, dark = true)

@Preview(widthDp = 411, heightDp = 315)
@Composable
private fun QuarterPreview() = PosedGlass(.25f, dark = false)

@Preview(widthDp = 411, heightDp = 315)
@Composable
private fun QuarterDarkPreview() = PosedGlass(.25f, dark = true)

@Preview(widthDp = 411, heightDp = 315)
@Composable
private fun HalfPreview() = PosedGlass(.5f, dark = false)

@Preview(widthDp = 411, heightDp = 315)
@Composable
private fun MostDarkPreview() = PosedGlass(.75f, dark = true)

@Preview(widthDp = 411, heightDp = 315)
@Composable
private fun SloshingPreview() = PosedGlass(.5f, dark = false, tilt = .13f)

// The host that renders previews has no SoundPool.
@Composable
private fun PosedDemo(dark: Boolean) {
    LabTheme(darkTheme = dark) { WaterGlassDemo(DemoState(), sounds = SilentSoundPlayer) }
}

@Preview(widthDp = 411, heightDp = 780)
@Composable
private fun DemoPreview() = PosedDemo(dark = false)

@Preview(widthDp = 411, heightDp = 780)
@Composable
private fun DemoDarkPreview() = PosedDemo(dark = true)

@Preview(widthDp = 780, heightDp = 360)
@Composable
private fun DemoWidePreview() = PosedDemo(dark = false)

@Preview(widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun DemoLargeTextPreview() = PosedDemo(dark = false)

@Preview(widthDp = 360, heightDp = 300)
@Composable
private fun RoutePreview() {
    LabTheme(darkTheme = false) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            WaterGlassRoute(
                remember { WaterGlassState() },
                Place("Boston", "BOS Logan"),
                Place("Denver", "DEN Intl"),
                glassPlan(maxWidth.value, 803f),
                wide = false,
                Modifier.fillMaxSize(),
            )
        }
    }
}
