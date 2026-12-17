package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

// A chat's own content colours (a month's photo tint, a photo's sky) come as 0xRRGGBB, opaque.
internal fun treeRingRgb(rgb: Int): Color = Color(0xFF000000 or rgb.toLong())
