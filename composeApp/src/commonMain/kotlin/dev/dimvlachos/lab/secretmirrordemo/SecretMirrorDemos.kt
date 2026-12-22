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
import dev.dimvlachos.lab.core.presentation.components.secretmirror.MirrorAccount
import dev.dimvlachos.lab.core.presentation.components.secretmirror.MirrorWords
import dev.dimvlachos.lab.core.presentation.components.secretmirror.SecretMirrorPainter
import dev.dimvlachos.lab.core.presentation.components.secretmirror.SecretMirrorState
import dev.dimvlachos.lab.core.presentation.components.secretmirror.bakeMirrorArtwork
import dev.dimvlachos.lab.core.presentation.components.secretmirror.mirrorLayout
import dev.dimvlachos.lab.core.presentation.components.secretmirror.setMirrorText
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_secretmirror
import dev.dimvlachos.lab.resources.demo_secretmirror_description
import dev.dimvlachos.lab.resources.ic_demo_secretmirror
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlinx.coroutines.Dispatchers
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

private val Accounts =
    listOf(
        MirrorAccount(
            "Everyday Checking",
            "CHECKING",
            "$4,218.36",
            "4,218 dollars and 36 cents",
            "Fernway Market",
            "−$62",
            listOf(.3f, .42f, .36f, .6f, .5f, .72f, .66f, .85f),
            owed = false,
        ),
        MirrorAccount(
            "Rainy Day Savings",
            "SAVINGS",
            "$18,940.07",
            "18,940 dollars and 7 cents",
            "Interest",
            "+$31",
            listOf(.2f, .28f, .34f, .45f, .52f, .6f, .74f, .86f),
            owed = false,
        ),
        MirrorAccount(
            "Travel Card",
            "TRAVEL",
            "$736.80",
            "736 dollars and 80 cents",
            "Birch Motel",
            "−$118",
            listOf(.7f, .55f, .62f, .4f, .48f, .3f, .42f, .25f),
            owed = true,
        ),
    )

private val Words =
    MirrorWords(
        "Accounts",
        "Ridgeline Credit Union",
        "Stand the mirror on a ring",
        listOf("Transfer", "Pay a bill", "Deposit"),
        listOf("Accounts", "Cards", "Activity", "Profile"),
    )

@Composable
private fun StandingMirror(state: DemoState) {
    val colors = if (LabTheme.isDark) SecretMirrorColors.Dark else SecretMirrorColors.Light
    val density = LocalDensity.current.density
    val family =
        FontFamily(
            Font(Res.font.instrument_sans_medium, weight = FontWeight.Medium),
            Font(Res.font.instrument_sans_bold, weight = FontWeight.Bold),
        )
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
            val mirror =
                remember(layout) {
                    SecretMirrorState().apply {
                        reducedMotion = true
                        layout(layout)
                        sendTo(0)
                    }
                }
            val painter by
                produceState<SecretMirrorPainter?>(null, layout, colors, density, family) {
                    val text =
                        withContext(ShelfTextBakers) {
                            setMirrorText(
                                measurer,
                                family,
                                Accounts,
                                Words,
                                colors,
                                layout,
                                density,
                            )
                        }
                    val art =
                        withContext(Dispatchers.Default) {
                            bakeMirrorArtwork(layout, colors, text.blocks, text.labels)
                        }
                    value = SecretMirrorPainter(art, text)
                }
            Canvas(Modifier.fillMaxSize()) {
                painter?.run { draw(layout, mirror.progress, mirror.pose(), mirror.glint) }
            }
        }
    }
}
