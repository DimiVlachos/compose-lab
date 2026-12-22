package dev.dimvlachos.lab.secretmirrordemo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.demoInsets
import dev.dimvlachos.lab.core.demo.demoScript
import dev.dimvlachos.lab.core.presentation.components.bookshelf.shelf.ShelfTextBakers
import dev.dimvlachos.lab.core.presentation.components.secretmirror.BakeBorder
import dev.dimvlachos.lab.core.presentation.components.secretmirror.MeshBatch
import dev.dimvlachos.lab.core.presentation.components.secretmirror.MirrorBodyMesh
import dev.dimvlachos.lab.core.presentation.components.secretmirror.SecretMirrorArtwork
import dev.dimvlachos.lab.core.presentation.components.secretmirror.bakeArtwork
import dev.dimvlachos.lab.core.presentation.components.secretmirror.bakeTextMask
import dev.dimvlachos.lab.core.presentation.components.secretmirror.drawCard
import dev.dimvlachos.lab.core.presentation.components.secretmirror.drawReflection
import dev.dimvlachos.lab.core.presentation.components.secretmirror.mirrorLayout
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_secretmirror
import dev.dimvlachos.lab.resources.demo_secretmirror_description
import dev.dimvlachos.lab.resources.ic_demo_secretmirror
import dev.dimvlachos.lab.resources.instrument_sans_bold
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font

internal object SecretMirrorDemos {
    val all =
        listOf(
            Demo(
                "secretmirror.reveal",
                Res.string.demo_secretmirror,
                demoScript {},
                description = Res.string.demo_secretmirror_description,
                icon = Res.drawable.ic_demo_secretmirror,
                tags = setOf(DemoTag.Gesture, DemoTag.Canvas, DemoTag.Text),
                tall = true,
            ) {
                StandingMirror(it)
            },
        )
}

@Composable
private fun StandingMirror(state: DemoState) {
    val colors = if (LabTheme.isDark) SecretMirrorColors.Dark else SecretMirrorColors.Light
    val density = LocalDensity.current.density
    val family = FontFamily(Font(Res.font.instrument_sans_bold, weight = FontWeight.Bold))
    val resolver = LocalFontFamilyResolver.current
    val measurer =
        remember(resolver) {
            TextMeasurer(resolver, Density(1f), LayoutDirection.Ltr, cacheSize = 0)
        }
    Box(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(demoInsets(state)),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val layout =
                remember(maxWidth, maxHeight) { mirrorLayout(maxWidth.value, maxHeight.value) }
            val art by
                produceState<SecretMirrorArtwork?>(null, layout, colors, density, family) {
                    value =
                        withContext(ShelfTextBakers) {
                            bakeArtwork(layout, colors, density) { ink ->
                                bakeTextMask(
                                    measurer,
                                    family,
                                    "Everyday Checking",
                                    "$4,218.36",
                                    "Fernway Market  −$62",
                                    layout.r,
                                    minOf(density, 3f),
                                    ink,
                                )
                            }
                        }
                }
            val brass =
                remember(art) {
                    art?.let { MeshBatch(it.reflected, it.scale, BakeBorder.toFloat()) }
                }
            val body = remember { MirrorBodyMesh() }
            Canvas(Modifier.fillMaxSize()) {
                val baked = art ?: return@Canvas
                drawCard(baked, layout.card)
                val foot = layout.rings[0]
                body.shape(foot, layout.r, foot, layout.r, layout.card.topLeft, 1f / density)
                brass?.let { drawReflection(it, body) }
            }
        }
    }
}
