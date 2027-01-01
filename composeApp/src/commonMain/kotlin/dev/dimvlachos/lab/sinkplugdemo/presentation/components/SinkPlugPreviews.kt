package dev.dimvlachos.lab.sinkplugdemo.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugPainter
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugSprites
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugState
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugText
import dev.dimvlachos.lab.core.presentation.components.sinkplug.bakeSinkPlug
import dev.dimvlachos.lab.core.presentation.components.sinkplug.follow
import dev.dimvlachos.lab.core.presentation.components.sinkplug.sinkPlugPlaceholder
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import dev.dimvlachos.lab.resources.sinkplug_placeholder
import dev.dimvlachos.lab.sinkplugdemo.PaintColors
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

private const val FieldWidth = 379f

private class Typed(override var text: String) : SinkPlugText {
    override var selection = TextRange(text.length)
    override val scroll = 0

    override fun clear() {
        text = ""
        selection = TextRange.Zero
    }

    override fun restore(text: String, selection: TextRange, scroll: Int) {
        this.text = text
        this.selection = selection
    }
}

@Composable
private fun SinkPlugBoard(colors: SinkPlugColors) {
    CompositionLocalProvider(LocalPixelShaders provides false) {
        Column(
            Modifier.fillMaxSize().background(colors.screen).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(44.dp),
        ) {
            Spacer(Modifier)
            for (level in listOf(0f, .25f, .6f, 1f)) SinkPlugPosed(colors, level)
        }
    }
}

@Composable
private fun SinkPlugPosed(colors: SinkPlugColors, level: Float) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current.density
    val bold = FontFamily(Font(Res.font.instrument_sans_bold, FontWeight.Bold))
    val medium = FontFamily(Font(Res.font.instrument_sans_medium, FontWeight.Medium))
    val letters =
        TextStyle(
            color = colors.letter,
            fontFamily = bold,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
        )
    val words = TextStyle(fontFamily = medium, fontWeight = FontWeight.Medium, fontSize = 18.sp)
    val sprites =
        remember(letters, density) {
            SinkPlugSprites(
                measurer,
                letters,
                Density(density),
                lip = colors.letterLip,
                shade = if (colors.night) .48f else .30f,
                rim = colors.letterRim,
            )
        }
    val painter =
        remember(sprites) {
            SinkPlugPainter(bakeSinkPlug(FieldWidth, density, colors), colors, sprites)
        }
    val state =
        remember(letters, density) {
            val field = Typed("sea glass")
            val state = SinkPlugState(field)
            fun lay() {
                val layout =
                    measurer.measure(
                        field.text,
                        letters,
                        softWrap = false,
                        maxLines = 1,
                        density = Density(density),
                    )
                state.follow(layout, density, quiet = true)
            }
            state.resize(FieldWidth)
            lay()
            if (level > 0f) {
                state.toggle()
                lay()
                while (state.level < level) state.step(1f / 120f)
                // Dry, the plug has time to come to rest beside the drain.
                if (level >= 1f) repeat(240) { state.step(1f / 120f) }
            }
            state
        }
    val searchColors = stringResource(Res.string.sinkplug_placeholder)
    val placeholder =
        remember(words, density, searchColors) {
            sinkPlugPlaceholder(
                measurer,
                searchColors,
                words,
                colors,
                state.geometry,
                painter.pictures.scale,
                sprites.baseline,
            )
        }
    Spacer(
        Modifier.fillMaxWidth().height(60.dp).drawBehind {
            with(painter) {
                drawBelow(state, placeholder, if (level >= 1f) 1f else 0f)
                drawAbove(state)
            }
        },
    )
}

@Preview(widthDp = 411, heightDp = 480)
@Composable
private fun SinkPlugLightPreview() = SinkPlugBoard(SinkPlugColors.Light)

@Preview(widthDp = 411, heightDp = 480)
@Composable
private fun SinkPlugDarkPreview() = SinkPlugBoard(SinkPlugColors.Dark)

@Preview(widthDp = 411, heightDp = 430)
@Composable
private fun PaintResultsLightPreview() = PaintResultsBoard(SinkPlugColors.Light)

@Preview(widthDp = 411, heightDp = 430)
@Composable
private fun PaintResultsDarkPreview() = PaintResultsBoard(SinkPlugColors.Dark)

@Composable
private fun PaintResultsBoard(colors: SinkPlugColors) {
    val matching = remember { mutableStateOf(PaintColors.matching(SearchAtFirst)) }
    PaintResults(
        matching,
        colors,
        reducedMotion = true,
        Modifier.fillMaxSize().background(colors.screen),
    )
}
