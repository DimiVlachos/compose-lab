package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertTrue

class MarbleCropColorsTest {
    @Test
    fun theScreensTextReads() {
        for ((name, colors) in Palettes) {
            assertContrast(colors.ink, colors.screen, 7f, "$name ink")
            assertContrast(colors.muted, colors.screen, 4.5f, "$name muted")
            assertContrast(colors.accent, colors.screen, 4.5f, "$name Done")
        }
    }

    @Test
    fun theAspectChipsRead() {
        for ((name, colors) in Palettes) {
            assertContrast(colors.ink, colors.chip, 4.5f, "$name chip")
            assertContrast(colors.screen, colors.ink, 4.5f, "$name lit chip")
        }
    }

    private fun assertContrast(front: Color, back: Color, minimum: Float, what: String) {
        val la = front.luminance()
        val lb = back.luminance()
        val ratio = (max(la, lb) + .05f) / (min(la, lb) + .05f)
        assertTrue(ratio >= minimum, "$what: $ratio, under $minimum")
    }

    private companion object {
        val Palettes = listOf("light" to MarbleCropColors.Light, "dark" to MarbleCropColors.Dark)
    }
}
