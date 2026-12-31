package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density

internal val SeedArticle =
    LeafArticle(
        kicker = "In the garden",
        title = listOf("Saving Seeds", "for Next Spring"),
        dek =
            "A jar of beans from your own garden costs nothing, and it already knows your weather.",
        byline = "By June Hartwell   ·   10 min read",
        minutes = 10,
        sections =
            listOf(
                LeafSection(
                    "Start with beans",
                    listOf(
                        "Beans forgive almost everything. Each flower pollinates itself before it " +
                            "opens, so the seed in the pod will grow into the same plant you " +
                            "picked it from.",
                        "Peas, lettuce and tomatoes are nearly as easy. Leave squash and corn for " +
                            "a later year. They cross with whatever the neighbors are growing.",
                    ),
                ),
                LeafSection(
                    "Let it ripen",
                    listOf(
                        "A seed is not ready when the vegetable is. Pick your two best plants in " +
                            "July, tie a ribbon on each, and stop eating from them.",
                        "Bean pods should turn tan and rattle. Lettuce has to bolt, bloom and go " +
                            "to fluff. A tomato is ready a little past the point where you would " +
                            "want it in a sandwich.",
                    ),
                ),
                LeafSection(
                    "Wet and dry seeds",
                    listOf(
                        "Dry seeds come in pods, husks and heads. Rub them loose over a bowl, " +
                            "then pour them from one bowl to another in front of a fan. The chaff " +
                            "blows off and the seed drops.",
                        "Wet seeds sit in pulp. Scoop them into a glass of water and leave it on " +
                            "the counter for three days. The good ones sink. Rinse those in a " +
                            "sieve.",
                    ),
                ),
                LeafSection(
                    "Dry them slowly",
                    listOf(
                        "Spread the seeds on a plate, one layer deep, out of the sun. Paper " +
                            "towels stick, so use a coffee filter or a window screen.",
                        "Give them two weeks and stir them when you walk past. A dry bean will " +
                            "not take the mark of a thumbnail. If it dents, wait another week.",
                    ),
                ),
                LeafSection(
                    "Label everything",
                    listOf(
                        "You will not remember. Write the name, the year and the place on the " +
                            "envelope before the seed goes in, because in February every brown " +
                            "speck looks the same.",
                        "Ruth Amsden, who runs the seed shelf at the Harlow, Vermont library, " +
                            "adds one line about the plant itself. Tall. Slow to start. Survived " +
                            "the June hail. Those notes are what people read first when they " +
                            "come in to borrow.",
                    ),
                ),
                LeafSection(
                    "Swap in winter",
                    listOf(
                        "Keep the envelopes in a jar with a tight lid, somewhere cool that stays " +
                            "the same all year. A closet on a north wall is better than a " +
                            "garage. Beans last three or four years this way, and tomatoes can " +
                            "last six.",
                        "Then give some away. Harlow holds its swap on the last Saturday in " +
                            "January, with two long tables and a pot of soup. People arrive with " +
                            "one kind of bean and go home with nine.",
                        "It is also the best insurance there is. If a late frost takes your row, " +
                            "somebody across town still has the seed, and they will remember " +
                            "where it came from.",
                    ),
                ),
            ),
    )

internal class LeafSize(
    val width: Float,
    val height: Float,
    val fontScale: Float = 1f,
    val wide: Boolean = false,
) {
    override fun toString(): String = "$width x $height at font scale $fontScale"
}

@OptIn(ExperimentalTestApi::class)
internal fun leafShapes(sizes: List<LeafSize>): List<LeafVeinsShape> {
    val shapes = mutableListOf<LeafVeinsShape>()
    runComposeUiTest {
        var measurers = emptyList<Pair<LeafSize, TextMeasurer>>()
        var fonts: LeafFonts? = null
        setContent {
            fonts = leafFonts()
            measurers = sizes.map { size ->
                var measurer: TextMeasurer? = null
                CompositionLocalProvider(LocalDensity provides Density(1f, size.fontScale)) {
                    measurer = rememberTextMeasurer()
                }
                size to measurer!!
            }
        }
        waitForIdle()
        runOnIdle {
            for ((size, measurer) in measurers) {
                val density = Density(1f, size.fontScale)
                val page =
                    layLeafPage(SeedArticle, measurer, fonts!!, density, size.width, size.wide)
                shapes +=
                    LeafVeinsShape(
                        LeafStage(size.width, size.height, wide = size.wide),
                        page,
                        size.fontScale,
                    )
            }
        }
    }
    return shapes
}
