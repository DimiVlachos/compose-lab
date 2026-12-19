@file:OptIn(InternalComposeUiApi::class)

package dev.dimvlachos.lab.core.presentation.canvas2d

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.registerSkikoComposeImplementation

internal actual fun registerComposeGraphics() = registerSkikoComposeImplementation()
