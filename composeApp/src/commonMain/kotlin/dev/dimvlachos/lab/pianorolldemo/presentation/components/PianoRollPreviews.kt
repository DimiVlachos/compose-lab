package dev.dimvlachos.lab.pianorolldemo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollPainter
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollFrame
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollHead
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollLabels
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollLead
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollScore
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollStage
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollType
import dev.dimvlachos.lab.core.presentation.components.pianoroll.bakeRollSprites
import dev.dimvlachos.lab.core.presentation.components.pianoroll.rememberPianoRollFonts
import dev.dimvlachos.lab.core.presentation.ui.PianoRollColors
import dev.dimvlachos.lab.pianorolldemo.PianoRollArticle

private enum class Pose {
    Article,
    Morph,
    Playing,
    Rewound,
    Resumed,
    Warming,
}

@Composable
private fun RollPreview(pose: Pose, colors: PianoRollColors) {
    val density = LocalDensity.current.density
    val measurer = rememberTextMeasurer()
    val fonts = rememberPianoRollFonts()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stage = RollStage(maxWidth.value, maxHeight.value)
        val score = remember { RollScore.estimated(PianoRollArticle.Paragraphs) }
        val type =
            remember(stage, density, fonts) {
                val head =
                    RollHead(
                        PianoRollArticle.Kicker,
                        PianoRollArticle.Title,
                        PianoRollArticle.Byline,
                    )
                RollType(measurer, fonts, density, stage, head, score.words.map { it.text })
            }
        val layout = remember(type) { type.layout(score) }
        val painter =
            remember(type, colors) {
                val labels =
                    RollLabels(
                        "Lamplight Reader",
                        "Done",
                        "10",
                        "%1\$s of %2\$s",
                        "Warming up the voice",
                    )
                PianoRollPainter(type, labels, colors, bakeRollSprites(type, colors))
            }
        val reached = score.words.first { it.text == "another," }.let { (it.start + it.end) / 2 }
        val frame =
            when (pose) {
                Pose.Article -> RollFrame(0f, -RollLead, 0f, 0f, false, "Listen", "Notes")
                Pose.Morph -> RollFrame(.5f, -RollLead, 0f, 1f, false, "Listen", "Notes")
                Pose.Playing -> RollFrame(1f, reached, 0f, 1f, false, "Listen", "Notes")
                Pose.Rewound -> RollFrame(1f, reached - 2, 0f, 0f, false, "Listen", "Notes")
                Pose.Resumed -> RollFrame(0f, reached, 0f, 0f, true, "Resume", "Notes")
                Pose.Warming ->
                    RollFrame(0f, -RollLead, 0f, 0f, false, "Listen", "Notes", warming = 1f)
            }
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas {
                painter.draw(
                    Canvas2D(it, size.width.toInt(), size.height.toInt()),
                    layout,
                    frame,
                )
            }
        }
    }
}

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun ArticlePreview() = RollPreview(Pose.Article, PianoRollColors.Light)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun ArticleDarkPreview() = RollPreview(Pose.Article, PianoRollColors.Dark)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun MorphPreview() = RollPreview(Pose.Morph, PianoRollColors.Light)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun MorphDarkPreview() = RollPreview(Pose.Morph, PianoRollColors.Dark)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun RollPlayingPreview() = RollPreview(Pose.Playing, PianoRollColors.Light)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun RollPlayingDarkPreview() = RollPreview(Pose.Playing, PianoRollColors.Dark)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun RollRewoundPreview() = RollPreview(Pose.Rewound, PianoRollColors.Light)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun ArticleResumedPreview() = RollPreview(Pose.Resumed, PianoRollColors.Light)

@Preview(widthDp = 427, heightDp = 844)
@Composable
private fun ArticleWarmingPreview() = RollPreview(Pose.Warming, PianoRollColors.Light)

@Preview(widthDp = 850, heightDp = 360)
@Composable
private fun WideArticlePreview() = RollPreview(Pose.Article, PianoRollColors.Light)

@Preview(widthDp = 850, heightDp = 360)
@Composable
private fun WideMorphPreview() = RollPreview(Pose.Morph, PianoRollColors.Light)

@Preview(widthDp = 850, heightDp = 270)
@Composable
private fun WideRollPreview() = RollPreview(Pose.Playing, PianoRollColors.Light)

@Preview(widthDp = 850, heightDp = 270)
@Composable
private fun WideRollDarkPreview() = RollPreview(Pose.Playing, PianoRollColors.Dark)
